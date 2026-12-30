package dev.ntmbrutal.fitforproduction;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/**
 * FTB Chunks keeps every explosion from breaking claimed land, so a reactor can melt down in a claim and leave the hall
 * standing. With accidents set to break buildings, a meltdown breaks what its owner built, as far as the walls let the
 * blast through. The mod never starts one.
 */
final class Meltdowns {

    /** NTM's reactors blow with 12 and 15; anything weaker is not a meltdown. */
    private static final float MELTDOWN_RADIUS = 10F;
    private static final double REACH = 24D;

    private record Gone(ServerLevel level, BlockPos pos, long time) {}

    private static final List<Gone> GONE = new ArrayList<>();
    private static final Map<Explosion, List<BlockPos>> BEFORE = new IdentityHashMap<>();

    private Meltdowns() {}

    /** NTM removes the reactor first and sets off the blast in the same tick. */
    static void reactorGone(ServerLevel level, Machine reactor) {
        GONE.removeIf(gone -> gone.level == level && gone.time < level.getGameTime());
        GONE.add(new Gone(level, reactor.pos, level.getGameTime()));
    }

    private static BlockPos reactorOf(ServerLevel level, Explosion explosion) {
        BlockPos center = BlockPos.containing(explosion.center());
        for (Gone gone : GONE) {
            if (gone.level == level && gone.time == level.getGameTime() && gone.pos.closerThan(center, REACH)) return gone.pos;
        }
        for (Machine machine : Factories.of(level).near(center, 1)) {
            if (machine.kind == Kind.REACTOR && machine.pos.closerThan(center, REACH)) return machine.pos;
        }
        return null;
    }

    static void before(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Config.ready() || Config.accidents() != Config.Accidents.BUILDING) return;
        if (event.getExplosion().radius() < MELTDOWN_RADIUS || reactorOf(level, event.getExplosion()) == null) return;
        BEFORE.put(event.getExplosion(), List.copyOf(event.getAffectedBlocks()));
    }

    static void after(ExplosionEvent.Detonate event) {
        List<BlockPos> all = BEFORE.remove(event.getExplosion());
        if (all == null || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos reactor = reactorOf(level, event.getExplosion());
        if (reactor == null || Owners.claims.at(level, reactor) == null) return;
        var left = new java.util.HashSet<>(event.getAffectedBlocks());
        for (BlockPos pos : all) {
            if (!left.contains(pos) && Owners.sameLand(level, reactor, pos)) event.getAffectedBlocks().add(pos);
        }
    }
}
