package dev.ntmbrutal.fitforproduction.compat;

import dev.ntmbrutal.fitforproduction.Factories;
import dev.ntmbrutal.fitforproduction.Kind;
import dev.ntmbrutal.fitforproduction.Machine;
import dev.ntmbrutal.fitforproduction.check.Check;
import dev.ntmbrutal.fitforproduction.check.Grade;
import dev.ntmbrutal.fitforproduction.check.Inspection;
import dev.ntmbrutal.fitforproduction.check.Room;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * Computes room thermal effects from Fit For Production's existing room sealing, ventilation, chimney,
 * containment, and grade checks. Has no optional-mod imports so it is always safe to call.
 */
public final class FactoryThermal {

    private static final double CONTAINMENT_RADIUS_SQ = 100.0D;
    private static final double EXPOSED_RADIUS_SQ = 64.0D;

    public record Reading(
            double deltaMc,
            boolean sealed,
            boolean trappedHeat,
            boolean containmentBreach,
            boolean insulatedContainment,
            boolean exposedDraft,
            int activeMachines,
            boolean fineRoom
    ) {}

    private FactoryThermal() {}

    private static boolean isThermalSource(Kind kind) {
        return kind.fire
                || kind == Kind.BOILER
                || kind == Kind.STEAM_ENGINE
                || kind == Kind.STIRLING
                || kind == Kind.TURBINE
                || kind == Kind.REACTOR;
    }

    public static Reading atPosition(ServerLevel level, BlockPos eyePos) {
        double delta = 0.0D;
        boolean sealed = false;
        boolean trappedHeat = false;
        boolean containmentBreach = false;
        boolean insulatedContainment = false;
        boolean exposedDraft = false;
        boolean fineRoom = false;
        int active = 0;

        for (Machine machine : Factories.of(level).near(eyePos, 2)) {
            Inspection seen = machine.inspection;
            if (seen == null || !isThermalSource(machine.kind)) continue;
            if (!level.isLoaded(machine.pos)) continue;
            BlockEntity be = level.getBlockEntity(machine.pos);
            if (be == null || !Machine.running(be)) continue;

            Room room = seen.room();
            double distSq = machine.pos.distSqr(eyePos);

            if (machine.kind == Kind.REACTOR) {
                if (room != null && room.contains(eyePos)) {
                    delta += 0.90D;
                    trappedHeat = true;
                    sealed = sealed || room.closed();
                    active++;
                } else if (seen.failedSafety(Check.CONTAINMENT) && distSq <= CONTAINMENT_RADIUS_SQ) {
                    delta += 0.90D;
                    containmentBreach = true;
                    active++;
                } else if (distSq <= CONTAINMENT_RADIUS_SQ) {
                    insulatedContainment = true;
                }
                continue;
            }

            if (room != null && room.closed() && room.contains(eyePos)) {
                sealed = true;
                active++;
                if (machine.bad() && (seen.failedSafety(Check.AIR) || seen.failedSafety(Check.CHIMNEY))) {
                    delta += 0.65D;
                    trappedHeat = true;
                } else if (seen.grade() == Grade.FINE) {
                    delta += 0.30D;
                    fineRoom = true;
                } else {
                    delta += 0.15D;
                }
            } else if ((room == null || !room.closed()) && distSq <= EXPOSED_RADIUS_SQ) {
                exposedDraft = true;
            }
        }

        if (trappedHeat || containmentBreach) {
            delta = Math.min(delta, 1.40D);
        } else if (sealed) {
            delta = Math.min(delta, fineRoom ? 0.60D : 0.35D);
        } else if (exposedDraft && active == 0) {
            delta = -0.15D;
        }

        return new Reading(delta, sealed, trappedHeat, containmentBreach, insulatedContainment, exposedDraft, active, fineRoom);
    }

    public static @Nullable Component clipboardLine(ServerLevel level, Machine machine) {
        Inspection seen = machine.inspection;
        if (seen == null || !isThermalSource(machine.kind)) return null;

        if (machine.kind == Kind.REACTOR) {
            if (seen.failedSafety(Check.CONTAINMENT)) {
                return Component.translatable("fitforproduction.thermal.breach").withStyle(ChatFormatting.RED);
            }
            return Component.translatable("fitforproduction.thermal.insulated").withStyle(ChatFormatting.AQUA);
        }

        Room room = seen.room();
        if (room == null || !room.closed()) {
            return Component.translatable("fitforproduction.thermal.drafty").withStyle(ChatFormatting.BLUE);
        }
        if (machine.bad() && (seen.failedSafety(Check.AIR) || seen.failedSafety(Check.CHIMNEY))) {
            return Component.translatable("fitforproduction.thermal.trapped").withStyle(ChatFormatting.GOLD);
        }
        if (seen.grade() == Grade.FINE) {
            return Component.translatable("fitforproduction.thermal.mild_leak").withStyle(ChatFormatting.YELLOW);
        }
        return Component.translatable("fitforproduction.thermal.vented").withStyle(ChatFormatting.GREEN);
    }
}
