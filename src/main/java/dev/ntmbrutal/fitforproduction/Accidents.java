package dev.ntmbrutal.fitforproduction;

import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.handler.ArmorUtil;
import com.hbm.lib.ModDamageSources;
import com.hbm.tileentity.machine.TileEntityHeatBoiler;
import com.hbm.tileentity.machine.TileEntityHeatBoilerIndustrial;
import com.hbm.tileentity.machine.TileEntityMachineFluidTank;
import com.hbm.tileentity.machine.oil.TileEntityMachineRefinery;
import com.hbm.util.ArmorRegistry;
import dev.golem.core.world.Explosions;
import dev.ntmbrutal.fitforproduction.check.Check;
import dev.ntmbrutal.fitforproduction.check.Inspection;
import dev.ntmbrutal.fitforproduction.check.Room;
import dev.ntmbrutal.fitforproduction.mixin.HeatBoilerInvoker;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.ModList;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Warnings, and what happens when nobody listens. Uses the damage NTM's machines already know, so it repairs the NTM way. */
public final class Accidents {

    enum Danger {
        FUMES, BURST, LEAK;

        String key(String part) {
            return "fitforproduction." + part + "." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** How long fumes fill the room before the fire smothers. */
    static final int FUMES_TICKS = 1200;
    private static final int COUNTDOWN_TICKS = 1200;
    private static final int BLAST_RADIUS = 4;
    /** Reinforced walls and anything sturdier than bricks stand. */
    private static final float BLAST_STRENGTH = 7F;
    private static final ResourceLocation SIREN = ResourceLocation.fromNamespaceAndPath("hbm", "alarm.beep_siren");
    private static final DustParticleOptions YELLOW = new DustParticleOptions(new Vector3f(1F, 0.8F, 0.1F), 1.5F);

    private Accidents() {}

    static void restore(ServerLevel level, Machine machine) {
        WarningData.of(level).restore(machine);
    }

    static void forget(ServerLevel level, Machine machine) {
        WarningData.of(level).forget(machine);
    }

    /** Ticks left until the accident, or -1 when no warning runs. */
    public static int ticksLeft(Machine machine) {
        return machine.warned <= 0 || machine.smothered ? -1 : Math.max(0, Config.WARNING_MINUTES.get() * 1200 - machine.warned);
    }

    private static @Nullable Danger dangerOf(Machine machine) {
        Inspection seen = machine.inspection;
        if (seen == null || !machine.bad() || Config.accidents() == Config.Accidents.OFF) return null;
        if (machine.kind.fire) return seen.failedSafety(Check.AIR) ? Danger.FUMES : null;
        return switch (machine.kind) {
            case BOILER -> Danger.BURST;
            case TANK, REFINERY -> seen.failedSafety(Check.DISTANCE) ? Danger.LEAK : null;
            default -> null;
        };
    }

    /** Once a second for every machine. */
    static void second(ServerLevel level, Factories factories, Machine machine, long now) {
        Danger danger = dangerOf(machine);
        if (danger == null) {
            if (machine.warned == 0 && !machine.smothered) return;
            boolean alarmed = machine.warned * 2 >= Config.WARNING_MINUTES.get() * 1200;
            if (alarmed) tell(level, machine, Component.translatable("fitforproduction.warning.over", name(level, machine), Inspector.at(machine.pos))
                    .withStyle(ChatFormatting.GREEN), 0);
            machine.warned = machine.fuming = 0;
            machine.smothered = false;
            WarningData.of(level).save(machine);
            return;
        }
        if (machine.smothered || !machine.penalized(now)) return;
        BlockEntity entity = level.getBlockEntity(machine.pos);
        if (entity == null || !Machine.running(entity)) return;
        if (danger == Danger.LEAK) {
            Machine fire = Inspector.nearestFire(level, factories, machine);
            BlockEntity burning = fire == null ? null : level.getBlockEntity(fire.pos);
            if (burning == null || !Machine.running(burning)) return;
        }
        if (!Config.ACCIDENTS_WHILE_OFFLINE.get() && Owners.online(level, machine).isEmpty()) return;

        machine.warned += 20;
        WarningData.of(level).save(machine);
        int total = Config.WARNING_MINUTES.get() * 1200;
        if (machine.warned <= total) {
            warn(level, machine, danger, total - machine.warned, total);
            return;
        }
        switch (danger) {
            case FUMES -> fumes(level, machine);
            case BURST -> burst(level, machine, entity);
            case LEAK -> leak(level, machine, entity);
        }
    }

    private static void warn(ServerLevel level, Machine machine, Danger danger, int left, int total) {
        double x = (machine.box.minX() + machine.box.maxX() + 1) / 2D, z = (machine.box.minZ() + machine.box.maxZ() + 1) / 2D;
        level.sendParticles(YELLOW, x, machine.box.maxY() + 1.3D, z, 4, 0.4D, 0.1D, 0.4D, 0D);
        int half = total / 2;
        if (left > half) return;
        if (left > half - 20) {
            Component reason = machine.inspection.firstProblem().reason();
            tell(level, machine, Component.translatable(danger.key("warning"), name(level, machine), Inspector.at(machine.pos),
                    clock(left), reason).withStyle(ChatFormatting.RED), 1);
        }
        if (Config.SIREN.get() && left % 100 == 0) {
            SoundEvent siren = BuiltInRegistries.SOUND_EVENT.get(SIREN);
            if (siren != null) level.playSound(null, machine.pos, siren, SoundSource.BLOCKS, 1F, 1F);
        }
        if (left <= COUNTDOWN_TICKS) {
            Component line = Component.translatable(danger.key("countdown"), name(level, machine), left / 20).withStyle(ChatFormatting.RED);
            for (ServerPlayer player : level.players()) {
                if (player.blockPosition().closerThan(machine.pos, 32D)) player.displayClientMessage(line, true);
            }
        }
    }

    private static void fumes(ServerLevel level, Machine machine) {
        Room room = machine.inspection.room();
        if (room == null || !room.closed()) return;
        machine.fuming += 20;
        if (machine.fuming > FUMES_TICKS) {
            machine.smothered = true;
            machine.fuming = 0;
            WarningData.of(level).save(machine);
            tell(level, machine, Component.translatable("fitforproduction.accident.smothered", name(level, machine), Inspector.at(machine.pos))
                    .withStyle(ChatFormatting.RED), 2);
            return;
        }
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, AABB.of(room.bounds))) {
            if (!room.contains(BlockPos.containing(victim.getEyePosition())) && !room.contains(victim.blockPosition())) continue;
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, victim.getX(), victim.getEyeY(), victim.getZ(), 6, 1.5D, 0.5D, 1.5D, 0.005D);
            if (ArmorRegistry.hasAllProtection(victim, EquipmentSlot.HEAD, ArmorRegistry.HazardClass.GAS_MONOXIDE)) {
                ArmorUtil.damageGasMaskFilter(victim, 1);
            } else if (machine.fuming % 40 == 0) {
                victim.hurt(ModDamageSources.monoxide(level), 1F);
            }
        }
    }

    private static void burst(ServerLevel level, Machine machine, BlockEntity entity) {
        reset(level, machine);
        tell(level, machine, Component.translatable("fitforproduction.accident.burst", name(level, machine), Inspector.at(machine.pos))
                .withStyle(ChatFormatting.RED), 2);
        if (entity instanceof TileEntityHeatBoiler boiler) {
            // NTM's own burst: it happens when the steam has nowhere to go.
            boiler.tanks[1].setFill(boiler.tanks[1].getMaxFill());
            ((HeatBoilerInvoker) boiler).fitforproduction$convert();
        } else if (entity instanceof TileEntityHeatBoilerIndustrial boiler) {
            // This one has no burst state in NTM: it blows out everything it holds and has to start again.
            boiler.tanks[0].setFill(0);
            boiler.tanks[1].setFill(0);
            boiler.heat = 0;
            Explosions.explode(level, null, machine.pos.getX() + 0.5D, machine.pos.getY() + 2D, machine.pos.getZ() + 0.5D, 5F,
                    Level.ExplosionInteraction.NONE);
        }
        breakBuilding(level, machine);
    }

    private static void leak(ServerLevel level, Machine machine, BlockEntity entity) {
        reset(level, machine);
        tell(level, machine, Component.translatable("fitforproduction.accident.leak", name(level, machine), Inspector.at(machine.pos))
                .withStyle(ChatFormatting.RED), 2);
        if (entity instanceof TileEntityMachineFluidTank tank) tank.explode();
        else if (entity instanceof TileEntityMachineRefinery refinery) refinery.explode();
        breakBuilding(level, machine);
    }

    private static void reset(ServerLevel level, Machine machine) {
        machine.warned = 0;
        WarningData.of(level).save(machine);
    }

    /** Tears loose what is weak around the machine: never machines or anything that holds something, never another owner's land. */
    private static void breakBuilding(ServerLevel level, Machine machine) {
        if (Config.accidents() != Config.Accidents.BUILDING) return;
        BlockPos center = machine.box.getCenter();
        for (BlockPos pos : BlockPos.withinManhattan(center, machine.box.getXSpan() / 2 + BLAST_RADIUS,
                machine.box.getYSpan() / 2 + BLAST_RADIUS, machine.box.getZSpan() / 2 + BLAST_RADIUS)) {
            if (!level.isLoaded(pos) || machine.blocks.contains(pos.asLong())) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0F || !state.getFluidState().isEmpty()
                    || MultiblockSurface.isFoldedCell(state) || state.getBlock().getExplosionResistance() > BLAST_STRENGTH) continue;
            double distance = Math.sqrt(pos.distSqr(center));
            if (level.random.nextDouble() < distance / (machine.box.getXSpan() / 2D + BLAST_RADIUS + 1)) continue;
            if (Owners.sameLand(level, machine.pos, pos)) level.destroyBlock(pos.immutable(), true);
        }
    }

    /** Minutes and seconds. */
    static String clock(long ticks) {
        return String.format("%d:%02d", ticks / 1200, ticks / 20 % 60);
    }

    static Component name(ServerLevel level, Machine machine) {
        return level.getBlockState(machine.pos).getBlock().getName();
    }

    private static void tell(ServerLevel level, Machine machine, Component message, int severity) {
        boolean pda = ModList.get().isLoaded("wflib");
        List<ServerPlayer> players = Owners.online(level, machine);
        for (ServerPlayer player : players) {
            player.sendSystemMessage(message);
            if (pda) {
                dev.ntmbrutal.fitforproduction.compat.WflibPdaCompat.alert(player, message, severity);
            }
        }
    }
}
