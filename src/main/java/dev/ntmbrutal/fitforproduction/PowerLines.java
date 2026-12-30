package dev.ntmbrutal.fitforproduction;

import com.hbm.api.energymk2.CableData;
import com.hbm.api.energymk2.IEnergyProviderMK2;
import com.hbm.api.energymk2.PowerGraph;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.handler.ArmorUtil;
import com.hbm.lib.ModDamageSources;
import com.hbm.sound.ModSounds;
import com.hbm.tileentity.network.TileEntityPylonBase;
import com.hbm.uninos.graph.NodeNetwork;
import com.hbm.util.TeslaZap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The wires NTM's cable drum strings between poles, and what they do to somebody who gets too close while they carry
 * power. The lines are read from the poles themselves, so it does not matter which tool strung them.
 */
public final class PowerLines {

    /** What a kind of line does at full strength. More wires mean more voltage: it hurts more and jumps farther. */
    public enum Voltage {
        LOW(0.1D, 4F), MEDIUM(0.5D, 8F), HIGH(1D, 14F);

        /** Distance in blocks at which it reaches a body. */
        public final double reach;
        final float damage;

        Voltage(double reach, float damage) {
            this.reach = reach;
            this.damage = damage;
        }

        static Voltage of(TileEntityPylonBase pole) {
            return switch (pole.getConnectionType()) {
                case SINGLE -> LOW;
                case TRIPLE -> MEDIUM;
                case QUAD -> HIGH;
            };
        }
    }

    /** All wires between two poles, as the points NTM draws them through. */
    record Line(TileEntityPylonBase pole, Voltage voltage, List<Vec3[]> wires, AABB box) {}

    /** What a victim is near, kept for a few ticks. */
    private static final class Near {
        List<Line> lines = List.of();
        Vec3 last;
        long shocked = -SHOCK_EVERY;
    }

    /** NTM draws half a wire in ten pieces. */
    private static final int PIECES = 10;
    private static final int LOOK_EVERY = 10;
    /** Farther than anybody gets before the next look, Murky Wings at full sprint included. */
    private static final double LOOK_RANGE = 48D;
    /** A longer way in one tick was not flown. */
    private static final double TELEPORT = 8D;
    static final int SHOCK_EVERY = 20;
    private static final double SPARKS_RANGE = 2.5D;
    /** The highest pole and the deepest sag. */
    private static final double HEIGHT = 13D;

    private final Map<BlockPos, TileEntityPylonBase> poles = new HashMap<>();
    private final Map<UUID, Near> near = new HashMap<>();

    void add(TileEntityPylonBase pole) {
        poles.put(pole.getBlockPos().immutable(), pole);
    }

    void tick(ServerLevel level, long now) {
        if (now % LOOK_EVERY == 0) {
            poles.values().removeIf(pole -> pole.isRemoved() || pole.getLevel() != level);
            near.keySet().removeIf(id -> level.getEntity(id) == null);
        }
        if (poles.isEmpty() || Config.shock() <= 0D) return;
        for (ServerPlayer player : level.players()) {
            if (!player.isCreative() && !player.isSpectator()) check(level, player, now);
        }
        if (Config.SHOCK_MOBS.get() && now % LOOK_EVERY == 0) mobs(level, now);
    }

    void check(ServerLevel level, LivingEntity victim, long now) {
        Near state = near.computeIfAbsent(victim.getUUID(), id -> new Near());
        if ((now + victim.getId()) % LOOK_EVERY == 0 || state.last == null || state.last.distanceToSqr(victim.position()) > LOOK_RANGE * LOOK_RANGE) {
            state.lines = around(victim.getBoundingBox().inflate(LOOK_RANGE));
            state.last = victim.position();
        }
        Vec3 from = state.last;
        state.last = victim.position();
        if (state.lines.isEmpty() || !victim.isAlive()) return;

        // A fast flyer passes through a wire between two ticks, so the whole way is looked at.
        Vec3 way = from.distanceToSqr(victim.position()) > TELEPORT * TELEPORT ? Vec3.ZERO : from.subtract(victim.position());
        AABB body = victim.getBoundingBox(), swept = body.expandTowards(way);
        int steps = Math.max(1, (int) Math.ceil(way.length() / 0.5D));
        boolean sparks = victim instanceof ServerPlayer && now % 5 == 0;
        for (Line line : state.lines) {
            if (!line.box.intersects(swept.inflate(sparks ? SPARKS_RANGE : line.voltage.reach))) continue;
            Vec3 touched = null;
            for (int i = 0; i < steps && touched == null; i++) touched = reaches(level, line, body.move(way.scale(i / (double) steps)));
            if (touched != null) {
                if (now - state.shocked >= SHOCK_EVERY && live(level, line.pole) && shock(level, victim, line.voltage, touched)) state.shocked = now;
                return;
            }
            Vec3 close = sparks ? closest(line, body.inflate(SPARKS_RANGE)) : null;
            if (close != null && live(level, line.pole)) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, close.x, close.y, close.z, 2, 0.1D, 0.1D, 0.1D, 0.02D);
            }
        }
    }

    void mobs(ServerLevel level, long now) {
        for (TileEntityPylonBase pole : poles.values()) {
            for (Line line : linesOf(pole, false)) {
                for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, line.box.inflate(line.voltage.reach), mob -> !(mob instanceof Player))) {
                    Near state = near.computeIfAbsent(victim.getUUID(), id -> new Near());
                    if (now - state.shocked < SHOCK_EVERY) continue;
                    Vec3 touched = reaches(level, line, victim.getBoundingBox());
                    if (touched != null && live(level, pole) && shock(level, victim, line.voltage, touched)) state.shocked = now;
                }
            }
        }
    }

    private static boolean shock(ServerLevel level, LivingEntity victim, Voltage voltage, Vec3 at) {
        // A full metal suit leads the current around whoever wears it, as it does for NTM's Tesla coil.
        if (ArmorUtil.checkForFaraday(victim)) return false;
        if (!victim.hurt(ModDamageSources.electricity(level), (float) (voltage.damage * Config.shock()))) return false;
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), ModSounds.TESLA_ZAP.get(), SoundSource.BLOCKS, 1F, 1F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 20, 0.2D, 0.2D, 0.2D, 0.1D);
        Vec3 middle = victim.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, middle.x, middle.y, middle.z, 15, 0.3D, 0.5D, 0.3D, 0.1D);
        return true;
    }

    /** Where the line reaches a body, or null. A jump through a wall does not count. */
    private static @Nullable Vec3 reaches(ServerLevel level, Line line, AABB body) {
        Vec3 at = closest(line, body.inflate(line.voltage.reach));
        if (at == null || line.voltage == Voltage.LOW) return at;
        Vec3 skin = new Vec3(Math.clamp(at.x, body.minX, body.maxX), Math.clamp(at.y, body.minY, body.maxY), Math.clamp(at.z, body.minZ, body.maxZ));
        return TeslaZap.isObstructed(level, at.x, at.y, at.z, skin.x, skin.y, skin.z) ? null : at;
    }

    /** A point of the line inside the box, or null. */
    private static @Nullable Vec3 closest(Line line, AABB box) {
        if (!line.box.intersects(box)) return null;
        for (Vec3[] wire : line.wires) {
            for (int i = 1; i < wire.length; i++) {
                if (box.contains(wire[i - 1])) return wire[i - 1];
                Vec3 hit = box.clip(wire[i - 1], wire[i]).orElse(null);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    /** Whether something on the line's net has power to give, or gave some this tick. */
    public static boolean live(ServerLevel level, TileEntityPylonBase pole) {
        NodeNetwork<CableData> net = PowerGraph.get(level).networkAt(pole.getBlockPos().asLong());
        if (net == null) return false;
        if (net.tracker > 0L) return true;
        if (net.portNet == null) return false;
        for (Object each : net.portNet.providerEntries) {
            if (each instanceof IEnergyProviderMK2 provider && provider.getPowerAvailable() > 0L) return true;
        }
        return false;
    }

    private List<Line> around(AABB box) {
        List<Line> found = new ArrayList<>();
        for (TileEntityPylonBase pole : poles.values()) {
            for (BlockPos end : pole.getConnected()) {
                if (pole.getBlockPos().compareTo(end) > 0) continue; // the other pole has this line too
                AABB rough = new AABB(Vec3.atCenterOf(pole.getBlockPos()), Vec3.atCenterOf(end)).inflate(5D, HEIGHT, 5D);
                Line line = rough.intersects(box) ? line(pole, poles.get(end)) : null;
                if (line != null && line.box.intersects(box)) found.add(line);
            }
        }
        return found;
    }

    /** The lines of one pole; {@code all} also gives those the pole at the other end stands for. */
    List<Line> linesOf(TileEntityPylonBase pole, boolean all) {
        List<Line> found = new ArrayList<>();
        for (BlockPos end : pole.getConnected()) {
            Line line = all || pole.getBlockPos().compareTo(end) <= 0 ? line(pole, poles.get(end)) : null;
            if (line != null) found.add(line);
        }
        return found;
    }

    /** NTM's own drawing, {@code RenderPylonBase}, in numbers. Null while the other pole is not loaded. */
    private static @Nullable Line line(TileEntityPylonBase a, @Nullable TileEntityPylonBase b) {
        if (b == null || b.isRemoved()) return null;
        Vec3[] from = a.getMountPos(), to = b.getMountPos();
        int count = Math.min(from.length, to.length);
        int one = a.facingMeta(), other = b.facingMeta();
        boolean crossed = count == 4 && (one == 5 && other == 2 || one == 2 && other == 5);
        List<Vec3[]> wires = new ArrayList<>(count);
        AABB box = null;
        for (int i = 0; i < count; i++) {
            Vec3[] wire = wire(from[i].add(Vec3.atLowerCornerOf(a.getBlockPos())),
                    to[crossed ? (i + 2) % to.length : i].add(Vec3.atLowerCornerOf(b.getBlockPos())));
            wires.add(wire);
            for (Vec3 point : wire) box = box == null ? new AABB(point, point) : box.minmax(new AABB(point, point));
        }
        return box == null ? null : new Line(a, Voltage.of(a), wires, box);
    }

    static Vec3[] wire(Vec3 from, Vec3 to) {
        double hang = Math.min(from.distanceTo(to) / 2D / 15D, 2.5D);
        Vec3[] points = new Vec3[PIECES * 2 + 1];
        for (int i = 0; i < points.length; i++) {
            double inwards = Math.min(i, points.length - 1 - i) / (double) PIECES;
            points[i] = from.lerp(to, i / (PIECES * 2D)).subtract(0D, Math.sin(inwards * Math.PI / 2D) * hang, 0D);
        }
        return points;
    }

    // What the clipboard says

    /** The lowest place of a pole's wires over ground or a floor somebody could stand on. */
    record Lowest(Vec3 at, double height) {}

    @Nullable Lowest lowest(ServerLevel level, TileEntityPylonBase pole) {
        Lowest lowest = null;
        for (Line line : linesOf(pole, true)) {
            for (Vec3[] wire : line.wires) {
                for (Vec3 point : wire) {
                    double height = heightAt(level, point);
                    if (lowest == null || height < lowest.height) lowest = new Lowest(point, height);
                }
            }
        }
        return lowest;
    }

    private static double heightAt(ServerLevel level, Vec3 point) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(point).mutable();
        for (int i = 0; i < 24 && level.isLoaded(pos); i++, pos.move(0, -1, 0)) {
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            double top = shape.isEmpty() ? Double.NEGATIVE_INFINITY : pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (top == Double.NEGATIVE_INFINITY || top > point.y) continue;
            BlockPos core = MultiblockSurface.coreOfAny(level, pos);
            // where the wire hangs over its own pole
            return level.getBlockEntity(core == null ? pos : core) instanceof TileEntityPylonBase ? 24D : point.y - top;
        }
        return 24D;
    }

    /** Out of reach of somebody who jumps below it. */
    static double safeHeight(Voltage voltage) {
        return 1.8D + 1.25D + voltage.reach;
    }

    @Nullable TileEntityPylonBase poleAt(BlockPos pos) {
        return poles.get(pos);
    }
}
