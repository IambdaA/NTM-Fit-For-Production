package dev.ntmbrutal.fitforproduction;

import dev.ntmbrutal.fitforproduction.check.Inspection;
import dev.ntmbrutal.fitforproduction.check.Room;
import dev.ntmbrutal.fitforproduction.check.Sealing;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.tileentity.network.TileEntityPylonBase;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/**
 * The machines and rooms of one level. A machine is looked at when it appears, when something near it changes and every
 * ten seconds; closed rooms are remembered until one of their blocks changes. Server thread only.
 */
public final class Factories {

    private static final int LOOK_EVERY = 200;
    /** A change nearby is looked at after this pause, so a player placing a row of blocks causes one look. */
    private static final int LOOK_AFTER_CHANGE = 20;
    private static final long BUDGET_NANOS = 2_000_000L;
    private static final double TURBINE_REACTOR_RANGE = 48D;

    private static final Map<ServerLevel, Factories> LEVELS = new IdentityHashMap<>();

    private final Long2ObjectOpenHashMap<Machine> machines = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<List<Machine>> byChunk = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<List<Room>> roomsByChunk = new Long2ObjectOpenHashMap<>();
    /** Places where a block entity may have appeared this tick. */
    private final LongOpenHashSet arrivals = new LongOpenHashSet();
    /** Arrivals beside a chunk that is not loaded yet. */
    private final LongOpenHashSet tooEarly = new LongOpenHashSet();
    /** An RBMK is a hundred machines in one containment, so what one of them found is kept until a block changes. */
    private final List<Room.Containment> containments = new ArrayList<>();
    private final ArrayDeque<Machine> waiting = new ArrayDeque<>();
    public final PowerLines lines = new PowerLines();

    private Factories() {}

    public static Factories of(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, l -> new Factories());
    }

    static void forget(ServerLevel level) {
        LEVELS.remove(level);
    }

    // What the machines ask, every tick

    public static @Nullable Machine find(BlockEntity entity) {
        if (!(entity.getLevel() instanceof ServerLevel level)) return null;
        Factories factories = LEVELS.get(level);
        return factories == null ? null : factories.machines.get(entity.getBlockPos().asLong());
    }

    public @Nullable Machine at(BlockPos core) {
        return machines.get(core.asLong());
    }

    static boolean smothered(ServerLevel level, BlockPos pos) {
        Factories factories = LEVELS.get(level);
        Machine machine = factories == null ? null : factories.machines.get(pos.asLong());
        return machine != null && machine.smothered;
    }

    // Keeping track

    void chunkLoaded(LevelChunk chunk) {
        for (BlockPos pos : chunk.getBlockEntities().keySet()) arrivals.add(pos.asLong());
    }

    void chunkUnloaded(ChunkPos chunk) {
        List<Machine> here = byChunk.remove(chunk.toLong());
        if (here != null) for (Machine machine : here) machines.remove(machine.pos.asLong());
        List<Room> rooms = roomsByChunk.get(chunk.toLong());
        if (rooms != null) for (Room room : List.copyOf(rooms)) drop(room);
    }

    static void blockChanged(ServerLevel level, BlockPos pos, BlockState before, BlockState after) {
        if (!Config.ready()) return;
        Factories factories = of(level);
        long key = pos.asLong();
        if (before.getBlock() != after.getBlock()) {
            if (factories.machines.containsKey(key)) factories.remove(level, key);
            if (after.hasBlockEntity()) factories.arrivals.add(key);
        }
        factories.containments.clear();
        boolean shape = Sealing.of(before) != Sealing.of(after);
        if (shape || before.getBlock() != after.getBlock()) factories.disturb(level, pos, shape);
    }

    private void disturb(ServerLevel level, BlockPos pos, boolean shape) {
        long key = pos.asLong();
        if (shape) {
            List<Room> rooms = roomsByChunk.get(ChunkPos.asLong(pos));
            if (rooms != null) for (Room room : List.copyOf(rooms)) {
                if (room.cells.contains(key) || room.shell.contains(key)) drop(room);
            }
        }
        long soon = level.getGameTime() + LOOK_AFTER_CHANGE;
        ChunkPos chunk = new ChunkPos(pos);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            List<Machine> here = byChunk.get(ChunkPos.asLong(chunk.x + x, chunk.z + z));
            if (here != null) for (int i = 0; i < here.size(); i++) here.get(i).nextLook = Math.min(here.get(i).nextLook, soon);
        }
    }

    private void remove(ServerLevel level, long key) {
        Machine machine = machines.remove(key);
        if (machine == null) return;
        List<Machine> here = byChunk.get(ChunkPos.asLong(machine.pos));
        if (here != null) here.remove(machine);
        Accidents.forget(level, machine);
        if (machine.kind == Kind.REACTOR) Meltdowns.reactorGone(level, machine);
    }

    private void drop(Room room) {
        room.stale = true;
        for (long chunk : chunksOf(room)) {
            List<Room> rooms = roomsByChunk.get(chunk);
            if (rooms != null && rooms.remove(room) && rooms.isEmpty()) roomsByChunk.remove(chunk);
        }
    }

    private static long[] chunksOf(Room room) {
        BoundingBox b = room.bounds;
        int x0 = b.minX() - 1 >> 4, x1 = b.maxX() + 1 >> 4, z0 = b.minZ() - 1 >> 4, z1 = b.maxZ() + 1 >> 4;
        long[] chunks = new long[(x1 - x0 + 1) * (z1 - z0 + 1)];
        int i = 0;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) chunks[i++] = ChunkPos.asLong(x, z);
        return chunks;
    }

    // Every tick

    void tick(ServerLevel level) {
        if (!Config.ready()) return;
        long now = level.getGameTime();
        if (now % 20 == 0) {
            arrivals.addAll(tooEarly);
            tooEarly.clear();
        }
        if (!arrivals.isEmpty()) {
            long[] came = arrivals.toLongArray();
            arrivals.clear();
            for (long key : came) arrive(level, BlockPos.of(key), now);
        }
        if (now % 5 == 0) {
            for (Machine machine : machines.values()) {
                if (machine.nextLook <= now) {
                    machine.nextLook = Long.MAX_VALUE;
                    waiting.add(machine);
                }
            }
        }
        long stop = System.nanoTime() + BUDGET_NANOS;
        while (!waiting.isEmpty()) {
            Machine machine = waiting.poll();
            if (machines.get(machine.pos.asLong()) != machine) continue;
            look(level, machine, now);
            // Spread over the seconds, so a loaded factory does not come up all at once.
            machine.nextLook = now + LOOK_EVERY + Math.floorMod(machine.pos.hashCode(), 40);
            if (System.nanoTime() > stop) break;
        }
        lines.tick(level, now);
        if (now % 20 == 0) for (Machine machine : List.copyOf(machines.values())) Accidents.second(level, this, machine, now);
    }

    void arrive(ServerLevel level, BlockPos pos, long now) {
        if (!level.isLoaded(pos) || machines.containsKey(pos.asLong())) return;
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof TileEntityPylonBase pole) lines.add(pole);
        Kind kind = entity == null ? null : Kind.of(entity);
        if (kind == null) return;
        if (!surroundingsLoaded(level, pos)) {
            tooEarly.add(pos.asLong());
            return;
        }
        Machine machine = new Machine(level, entity, kind);
        machine.nextLook = now + LOOK_AFTER_CHANGE;
        Accidents.restore(level, machine);
        machines.put(pos.asLong(), machine);
        byChunk.computeIfAbsent(ChunkPos.asLong(pos), k -> new ArrayList<>()).add(machine);
    }

    /** The mod reads blocks up to a chunk away and must never load a chunk for it. */
    private static boolean surroundingsLoaded(ServerLevel level, BlockPos pos) {
        return level.hasChunksAt(pos.getX() - 16, pos.getZ() - 16, pos.getX() + 16, pos.getZ() + 16);
    }

    /** Looks at one machine now. Null when it has no grade: switched off, nothing to check, or partly unloaded. */
    public @Nullable Inspection look(ServerLevel level, Machine machine, long now) {
        BlockEntity entity = level.getBlockEntity(machine.pos);
        if (entity == null || Kind.of(entity) != machine.kind) return null;
        if (!surroundingsLoaded(level, machine.pos)) return machine.inspection;
        if (!Config.on(machine.kind.group)) return machine.inspection = null;
        Inspection seen = Inspector.look(level, this, machine, entity);
        if (seen == null) return machine.inspection;
        if (seen.results().isEmpty()) return machine.inspection = null;
        boolean wasBad = machine.bad(), first = machine.inspection == null;
        machine.inspection = seen;
        machine.reactorBonus = machine.kind == Kind.TURBINE && properReactorNear(machine);
        if (!machine.bad()) {
            if (machine.okSince == Machine.NEVER) machine.okSince = now;
        } else if (!wasBad) {
            // Time to repair is for buildings that stood in order for as long as the repair may take.
            long repair = Config.REPAIR_MINUTES.get() * 1200L;
            boolean stoodWell = !first && machine.okSince != Machine.NEVER && now - machine.okSince >= repair;
            machine.penaltyFrom = stoodWell ? now + repair : now;
            machine.okSince = Machine.NEVER;
        }
        return seen;
    }

    // What the inspector asks

    /** The room a machine stands in: the closed space most of its sides open to, or the hole that keeps it open. */
    @Nullable Room roomOf(ServerLevel level, Machine machine) {
        List<BlockPos> around = machine.airAround(level);
        if (around.isEmpty()) return Room.scan(level, machine.pos, Config.MAX_ROOM.get());
        Room open = null;
        List<BlockPos> left = new ArrayList<>(around);
        int opens = 0;
        while (!left.isEmpty()) {
            BlockPos start = left.getFirst();
            Room room = known(start);
            if (room == null) {
                room = Room.scan(level, start, Config.MAX_ROOM.get());
                if (room == null) return null;
                if (room.closed()) for (long chunk : chunksOf(room)) roomsByChunk.computeIfAbsent(chunk, k -> new ArrayList<>()).add(room);
            }
            if (room.closed()) {
                int inside = 0;
                for (BlockPos pos : around) if (room.contains(pos)) inside++;
                if (inside * 2 >= around.size()) return room;
                left.removeIf(room::contains);
            } else {
                if (open == null) open = room;
                left.removeFirst();
                if (++opens >= 2) return open; // two sides lead out: no need to ask them all
            }
        }
        return open != null ? open : known(around.getFirst());
    }

    Room.@Nullable Containment containmentOf(ServerLevel level, BlockPos start) {
        for (Room.Containment found : containments) if (found.reached().contains(start.asLong())) return found;
        Room.Containment found = Room.containment(level, start, Config.MAX_ROOM.get());
        if (found != null) containments.add(found);
        return found;
    }

    private @Nullable Room known(BlockPos pos) {
        List<Room> rooms = roomsByChunk.get(ChunkPos.asLong(pos));
        if (rooms != null) for (Room room : rooms) if (room.contains(pos)) return room;
        return null;
    }

    List<Machine> firesIn(ServerLevel level, Room room) {
        List<Machine> fires = new ArrayList<>();
        for (long chunk : chunksOf(room)) {
            List<Machine> here = byChunk.get(chunk);
            if (here == null) continue;
            for (Machine machine : here) {
                if (!machine.kind.fire || !machine.box.intersects(room.bounds.inflatedBy(1))) continue;
                for (BlockPos air : machine.airAround(level)) {
                    if (room.contains(air)) {
                        fires.add(machine);
                        break;
                    }
                }
            }
        }
        return fires;
    }

    public List<Machine> near(BlockPos pos, int chunks) {
        List<Machine> found = new ArrayList<>();
        ChunkPos at = new ChunkPos(pos);
        for (int x = -chunks; x <= chunks; x++) for (int z = -chunks; z <= chunks; z++) {
            List<Machine> here = byChunk.get(ChunkPos.asLong(at.x + x, at.z + z));
            if (here != null) found.addAll(here);
        }
        return found;
    }

    /** The lowest of the machines stacked under this one, so a boiler on a firebox is reached from the firebox's floor. */
    Machine bottomOf(ServerLevel level, Machine machine) {
        Machine bottom = machine;
        for (int i = 0; i < 4; i++) {
            BlockPos core = MultiblockSurface.coreOfAny(level, bottom.pos.atY(bottom.box.minY() - 1));
            Machine below = core == null ? null : at(core);
            if (below == null) break;
            bottom = below;
        }
        return bottom;
    }

    static BoundingBox boxOf(ServerLevel level, BlockPos core) {
        return BoundingBox.encapsulatingPositions(MultiblockSurface.rigidStructureBlocks(level, core)).orElseGet(() -> new BoundingBox(core));
    }

    /** Whether a reactor in proper containment stands near enough to be the one feeding this turbine. */
    boolean properReactorNear(Machine turbine) {
        for (Machine other : near(turbine.pos, 3)) {
            if (other.kind == Kind.REACTOR && other.proper() && other.pos.closerThan(turbine.pos, TURBINE_REACTOR_RANGE)) return true;
        }
        return false;
    }

    public Collection<Machine> all() {
        return machines.values();
    }
}
