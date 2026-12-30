package dev.ntmbrutal.fitforproduction.check;

import com.hbm.blocks.multiblock.MultiblockSurface;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/**
 * A closed room, or the hole that keeps a space from being one. Found by spreading through the air from a machine until
 * walls stop it. Under an open sky the spread ends at the first block that sees the sky, so being outdoors is cheap.
 */
public final class Room {

    /** More grate than this share of the walls, floor and roof is a cage, not a building. */
    public static final double MAX_VENT_SHARE = 0.25D;
    private static final int OUTSIDE_LIMIT = 2_000;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final long START = Long.MIN_VALUE;

    /** Every block of air inside, empty for a space that is not closed. */
    public final LongOpenHashSet cells;
    /** The walls, floor and roof, with whatever is built into them. */
    public final LongOpenHashSet shell;
    public final LongArrayList vents;
    public final BoundingBox bounds;
    /** Where it is open; null for a closed room. */
    public final @Nullable BlockPos hole;
    /** The space is bigger than the limit, so no single hole can be shown. */
    public final boolean tooBig;
    /** Set when a block of it changed. */
    public boolean stale;

    private Room(LongOpenHashSet cells, LongOpenHashSet shell, LongArrayList vents, BoundingBox bounds, @Nullable BlockPos hole, boolean tooBig) {
        this.cells = cells;
        this.shell = shell;
        this.vents = vents;
        this.bounds = bounds;
        this.hole = hole;
        this.tooBig = tooBig;
    }

    public boolean closed() {
        return hole == null && !tooBig;
    }

    public boolean contains(BlockPos pos) {
        return cells.contains(pos.asLong());
    }

    public boolean mostlyVents() {
        return vents.size() > shell.size() * MAX_VENT_SHARE;
    }

    /** What the spread may pass through. */
    @FunctionalInterface
    private interface Passage {
        boolean open(BlockPos pos, BlockState state);
    }

    /** Null when the space reaches a chunk that is not loaded: nothing can be said about it now. */
    public static @Nullable Room scan(Level level, BlockPos start, int limit) {
        LongOpenHashSet shell = new LongOpenHashSet();
        LongArrayList vents = new LongArrayList();
        Spread spread = new Spread(level, limit, (pos, state) -> {
            byte kind = Sealing.of(state);
            if (kind == Sealing.OPEN) return true;
            if (shell.add(pos.asLong()) && kind == Sealing.VENT) vents.add(pos.asLong());
            return false;
        });
        return switch (spread.run(start)) {
            case UNLOADED -> null;
            case CLOSED -> new Room(new LongOpenHashSet(spread.from.keySet()), shell, vents, spread.bounds(), null, false);
            case SKY -> new Room(new LongOpenHashSet(), new LongOpenHashSet(), new LongArrayList(), spread.bounds(), spread.hole(), false);
            case LIMIT -> new Room(new LongOpenHashSet(), new LongOpenHashSet(), new LongArrayList(), spread.bounds(), null, true);
        };
    }

    /** The outcome of following radiation out of a reactor: contained, or the first wall it gets through. */
    public record Containment(boolean contained, @Nullable BlockPos weakSpot, LongOpenHashSet reached) {}

    /** Spreads through everything NTM's radiation passes, ordinary walls included. Null when it reaches an unloaded chunk. */
    public static @Nullable Containment containment(Level level, BlockPos start, int limit) {
        Spread spread = new Spread(level, limit, (pos, state) -> !Sealing.stopsRadiation(level, pos, state));
        return switch (spread.run(start)) {
            case UNLOADED -> null;
            case CLOSED -> new Containment(true, null, new LongOpenHashSet(spread.from.keySet()));
            case SKY, LIMIT -> new Containment(false, spread.firstWallPassed(), new LongOpenHashSet(spread.from.keySet()));
        };
    }

    /** How many grates or windows lead outdoors, counted up to {@code wanted}. */
    public int freshVents(Level level, int wanted) {
        int fresh = 0;
        LongOpenHashSet outdoors = new LongOpenHashSet();
        LongOpenHashSet indoors = new LongOpenHashSet();
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (int i = 0; i < vents.size(); i++) {
            BlockPos vent = BlockPos.of(vents.getLong(i));
            for (Direction direction : DIRECTIONS) {
                next.setWithOffset(vent, direction);
                long key = next.asLong();
                if (cells.contains(key) || indoors.contains(key)) continue;
                if (!outdoors.contains(key)) {
                    if (!level.isLoaded(next) || Sealing.of(level.getBlockState(next)) == Sealing.SEAL) continue;
                    // Through a thick wall the air may pass a second grate or a shaft, but never the room itself.
                    Spread spread = new Spread(level, OUTSIDE_LIMIT, (pos, state) ->
                            !cells.contains(pos.asLong()) && Sealing.of(state) != Sealing.SEAL);
                    boolean sky = spread.run(next) == End.SKY;
                    (sky ? outdoors : indoors).addAll(spread.from.keySet());
                    if (!sky) continue;
                }
                fresh++;
                break;
            }
            if (fresh >= wanted) break;
        }
        return fresh;
    }

    private enum End { CLOSED, SKY, LIMIT, UNLOADED }

    /** One breadth-first spread. Remembers where each block was reached from, so the way out can be followed back. */
    private static final class Spread {
        private final Level level;
        private final int limit;
        private final Passage passage;
        private final boolean sky;
        private final Long2LongOpenHashMap from = new Long2LongOpenHashMap();
        private long end;
        private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        private int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        private @Nullable LevelChunk chunk;

        Spread(Level level, int limit, Passage passage) {
            this.level = level;
            this.limit = limit;
            this.passage = passage;
            this.sky = level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
        }

        End run(BlockPos start) {
            LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
            LongOpenHashSet refused = new LongOpenHashSet();
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            from.put(start.asLong(), START);
            queue.enqueue(start.asLong());
            while (!queue.isEmpty()) {
                long at = queue.dequeueLong();
                cursor.set(at);
                if (!chunkAt(cursor)) return End.UNLOADED;
                include(cursor);
                if (sky && chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, cursor.getX() & 15, cursor.getZ() & 15) < cursor.getY()) {
                    end = at;
                    return End.SKY;
                }
                if (from.size() > limit) {
                    end = at;
                    return End.LIMIT;
                }
                for (Direction direction : DIRECTIONS) {
                    long next = BlockPos.offset(at, direction);
                    if (from.containsKey(next) || refused.contains(next)) continue;
                    cursor.set(next);
                    if (level.isOutsideBuildHeight(cursor)) continue;
                    if (!chunkAt(cursor)) return End.UNLOADED;
                    if (passage.open(cursor, chunk.getBlockState(cursor))) {
                        from.put(next, at);
                        queue.enqueue(next);
                    } else {
                        refused.add(next);
                    }
                }
            }
            return End.CLOSED;
        }

        private boolean chunkAt(BlockPos pos) {
            int x = pos.getX() >> 4, z = pos.getZ() >> 4;
            if (chunk != null && chunk.getPos().x == x && chunk.getPos().z == z) return true;
            chunk = level.getChunkSource().getChunkNow(x, z);
            return chunk != null;
        }

        private void include(BlockPos pos) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        BoundingBox bounds() {
            return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
        }

        /**
         * The gap itself rather than the open air behind it. A gap in the roof is hemmed in on its sides above the place
         * the sky was seen from; a gap in a wall is hemmed in around the way that led out through it.
         */
        BlockPos hole() {
            BlockPos out = BlockPos.of(end);
            int roof = out.getY(), higher = 0;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, out.getX() + direction.getStepX(), out.getZ() + direction.getStepZ()) - 1;
                roof = Math.max(roof, top);
                if (top > out.getY()) higher++;
            }
            for (int y = out.getY() + 1; y <= roof; y++) if (sealedAround(out.atY(y), Direction.Axis.Y) >= 3) return out.atY(y);
            long at = end;
            for (int i = 0; i < 8 && from.get(at) != START; i++) {
                long before = from.get(at);
                BlockPos pos = BlockPos.of(before), next = BlockPos.of(at);
                Direction.Axis way = pos.getY() != next.getY() ? Direction.Axis.Y : pos.getX() != next.getX() ? Direction.Axis.X : Direction.Axis.Z;
                if (sealedAround(pos, way) >= 3) return pos;
                at = before;
            }
            return higher >= 3 ? out.atY(roof) : out;
        }

        private int sealedAround(BlockPos pos, Direction.Axis way) {
            int sealed = 0;
            for (Direction direction : DIRECTIONS) {
                if (direction.getAxis() == way) continue;
                BlockPos side = pos.relative(direction);
                if (level.isLoaded(side) && Sealing.of(level.getBlockState(side)) != Sealing.OPEN) sealed++;
            }
            return sealed;
        }

        /** The first ordinary block on the way out, which is the wall that let it through; the end itself if there was none. */
        BlockPos firstWallPassed() {
            BlockPos wall = BlockPos.of(end);
            for (long at = end; at != START; at = from.get(at)) {
                BlockPos pos = BlockPos.of(at);
                BlockState state = level.getBlockState(pos);
                if (Sealing.of(state) != Sealing.OPEN && !MultiblockSurface.isFoldedCell(state)
                        && MultiblockSurface.foldedCore(state) == null) wall = pos;
            }
            return wall;
        }
    }
}
