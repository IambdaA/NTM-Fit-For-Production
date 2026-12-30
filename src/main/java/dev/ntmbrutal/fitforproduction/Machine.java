package dev.ntmbrutal.fitforproduction;

import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.machine.*;
import com.hbm.tileentity.machine.oil.TileEntityMachineRefinery;
import com.hbm.inventory.fluid.FluidCombustion;
import dev.ntmbrutal.fitforproduction.check.Grade;
import dev.ntmbrutal.fitforproduction.check.Inspection;
import dev.ntmbrutal.fitforproduction.check.Sealing;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/** One NTM machine the mod keeps an eye on. */
public final class Machine {

    static final long NEVER = Long.MAX_VALUE;

    public final BlockPos pos;
    public final Kind kind;
    /** Its blocks, and the box around them. */
    public final LongOpenHashSet blocks = new LongOpenHashSet();
    public final BoundingBox box;
    public final @Nullable UUID placer;

    /** Null until the first look at it. */
    public @Nullable Inspection inspection;
    long nextLook;
    /** Game time since when it has been in order. */
    long okSince = NEVER;
    /** Penalties start at this game time: the time to repair after something broke. */
    long penaltyFrom;
    /** Ticks of warning already given. */
    int warned;
    /** Ticks its fumes have filled the room. */
    int fuming;
    boolean smothered;
    /** A reactor in proper containment stands near this turbine. */
    boolean reactorBonus;

    Machine(ServerLevel level, BlockEntity entity, Kind kind) {
        this.pos = entity.getBlockPos().immutable();
        this.kind = kind;
        this.placer = entity instanceof TileEntityLoadedBase base ? base.placer() : null;
        List<BlockPos> cells = MultiblockSurface.rigidStructureBlocks(level, pos);
        if (cells.isEmpty()) cells = List.of(pos);
        for (BlockPos cell : cells) blocks.add(cell.asLong());
        this.box = BoundingBox.encapsulatingPositions(cells).orElseThrow();
    }

    /** The air a person could stand in beside it: level with its two lowest layers, or all around when there is none. */
    public List<BlockPos> airAround(ServerLevel level) {
        List<BlockPos> low = new ArrayList<>();
        List<BlockPos> any = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        for (long cell : blocks) {
            for (Direction direction : Direction.values()) {
                long next = BlockPos.offset(cell, direction);
                if (blocks.contains(next) || !seen.add(next)) continue;
                BlockPos at = BlockPos.of(next);
                if (!level.isLoaded(at) || Sealing.of(level.getBlockState(at)) != Sealing.OPEN) continue;
                any.add(at);
                if (direction.getAxis().isHorizontal() && at.getY() <= box.minY() + 1) low.add(at);
            }
        }
        return low.isEmpty() ? any : low;
    }

    public boolean bad() {
        return inspection != null && inspection.grade() == Grade.BAD;
    }

    public boolean proper() {
        return inspection != null && inspection.grade() == Grade.PROPER;
    }

    public boolean penalized(long now) {
        return bad() && now >= penaltyFrom;
    }

    /** Whether it is doing the thing that makes a bad building dangerous. */
    public static boolean running(BlockEntity entity) {
        return switch (entity) {
            case TileEntityFireboxBase fire -> fire.burnTime > 0;
            case TileEntityHeaterOilburner burner -> burner.isOn && burner.tank.getFill() > 0;
            case TileEntityMachineWoodBurner burner -> burner.powerGen > 0;
            case TileEntityMachineDiesel diesel -> diesel.wasOn;
            case TileEntityMachineCombustionEngine engine -> engine.wasOn;
            case TileEntityMachineTurbineGas turbine -> turbine.state != 0;
            case TileEntityHeatBoiler boiler -> boiler.isOn && !boiler.hasExploded;
            case TileEntityHeatBoilerIndustrial boiler -> boiler.isOn;
            case TileEntityMachineFluidTank tank -> !tank.hasExploded && flammable(tank);
            case TileEntityMachineRefinery refinery -> !refinery.hasExploded;
            default -> false;
        };
    }

    public static boolean flammable(TileEntityMachineFluidTank tank) {
        return tank.tank.getFill() > 0 && FluidCombustion.isFlammable(tank.tank.getTankType());
    }
}
