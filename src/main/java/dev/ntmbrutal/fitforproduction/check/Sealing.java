package dev.ntmbrutal.fitforproduction.check;

import com.hbm.blocks.machine.BlastDoor;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.interfaces.IRadResistantBlock;
import com.hbm.lib.HbmBlockTags;
import dev.ntmbrutal.fitforproduction.FitForProduction;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** What each block does to a room. */
public final class Sealing {

    /** Air goes through and so does the search: air, water, torches, carpets, ladders, leaves. */
    public static final byte OPEN = 0;
    /** Part of the wall, but lets fresh air in: grates, bars, fences, open trapdoors. */
    public static final byte VENT = 1;
    /** Part of the wall. Machines, pipes and doors count here, so a pipe through a wall is no hole. */
    public static final byte SEAL = 2;

    private static final TagKey<Block> VENTS = FitForProduction.blockTag("vents");
    private static final TagKey<Block> OPEN_AIR = FitForProduction.blockTag("open_air");
    private static final TagKey<Block> DOORS = FitForProduction.blockTag("doors");
    private static final double THIN = 3D / 16D;

    private static final Map<BlockState, Byte> CACHE = new ConcurrentHashMap<>();

    private Sealing() {}

    /** Tags may have changed. */
    public static void reset() {
        CACHE.clear();
    }

    public static byte of(BlockState state) {
        if (state.isAir()) return OPEN;
        Byte known = CACHE.get(state);
        if (known == null) CACHE.put(state, known = classify(state));
        return known;
    }

    private static byte classify(BlockState state) {
        Block block = state.getBlock();
        // A door is a door, whoever is walking through it.
        if (block instanceof DoorBlock || block instanceof BlastDoor || state.is(DOORS)) return SEAL;
        if (block instanceof TrapDoorBlock) return state.getValue(TrapDoorBlock.OPEN) ? VENT : SEAL;
        if (MultiblockSurface.foldedCore(state) != null || MultiblockSurface.isFoldedCell(state)) return SEAL;
        if (state.is(VENTS)) return VENT;
        if (state.is(OPEN_AIR)) return OPEN;
        VoxelShape shape;
        try {
            shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException needsLevel) {
            return SEAL;
        }
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= THIN ? OPEN : SEAL;
    }

    /** NTM's own rule for walls that hold radiation in: concrete bricks, ducrete, reinforced glass, closed blast doors. */
    public static boolean stopsRadiation(BlockGetter level, BlockPos pos, BlockState state) {
        return state.is(HbmBlockTags.RADIATION_RESISTANT)
                || state.getBlock() instanceof IRadResistantBlock wall && wall.isRadResistant(level, pos);
    }
}
