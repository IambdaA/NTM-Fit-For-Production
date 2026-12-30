package dev.ntmbrutal.fitforproduction;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.tileentity.TileEntityMachinePolluting;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.machine.*;
import com.hbm.uninos.PortNode;
import com.hbm.uninos.PortNodes;
import com.hbm.uninos.networkproviders.FluidNetProvider;
import dev.ntmbrutal.fitforproduction.check.Check;
import dev.ntmbrutal.fitforproduction.check.Inspection;
import dev.ntmbrutal.fitforproduction.check.Inspection.Result;
import dev.ntmbrutal.fitforproduction.check.Room;
import dev.ntmbrutal.fitforproduction.check.Sealing;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.fml.ModList;
import org.jspecify.annotations.Nullable;

/** Looks at one machine's surroundings and fills in its report. */
final class Inspector {

    static final int TANK_DISTANCE = 8;
    private static final int FIREPROOF_DISTANCE = 2;

    private final ServerLevel level;
    private final Factories factories;
    private final Machine machine;
    private final List<Result> results = new ArrayList<>();

    private Inspector(ServerLevel level, Factories factories, Machine machine) {
        this.level = level;
        this.factories = factories;
        this.machine = machine;
    }

    /** Null when part of the surroundings is not loaded, so nothing fair can be said. */
    static @Nullable Inspection look(ServerLevel level, Factories factories, Machine machine, BlockEntity entity) {
        return new Inspector(level, factories, machine).look(entity);
    }

    private @Nullable Inspection look(BlockEntity entity) {
        Kind kind = machine.kind;
        Room room = null;
        switch (kind) {
            case TANK -> {
                if (entity instanceof TileEntityMachineFluidTank tank && !Machine.flammable(tank)) return Inspection.of(List.of(), null);
                distanceToFire();
                walkway();
            }
            case REFINERY -> {
                distanceToFire();
                openSky(false);
                walkway();
            }
            case COOLING_TOWER -> openSky(true);
            default -> {
                room = factories.roomOf(level, machine);
                if (room == null) return null;
                walls(room, !kind.small);
                if (kind.fire || kind == Kind.BOILER) {
                    List<Machine> fires = room.closed() ? factories.firesIn(level, room) : List.of();
                    air(room, fires);
                    chimneys(room, kind.fire && !room.closed() ? List.of(machine) : fires, room.closed());
                }
                if (kind.fire) fireproof(!kind.small);
                if (kind == Kind.REACTOR && !containment()) return null;
                if (kind == Kind.WORKSHOP) noFireInside(room);
                walkway();
            }
        }
        return Inspection.of(List.copyOf(results), room);
    }

    private void pass(Check check, boolean safety) {
        if (Config.on(check)) results.add(new Result(check, true, safety, null, null));
    }

    private void fail(Check check, boolean safety, @Nullable BlockPos at, String reason, Object... args) {
        if (Config.on(check)) results.add(new Result(check, false, safety,
                Component.translatable("fitforproduction.problem." + reason, args), at));
    }

    private void walls(Room room, boolean safety) {
        if (room.tooBig) fail(Check.WALLS, safety, null, "too_big", Config.MAX_ROOM.get());
        else if (room.hole != null) fail(Check.WALLS, safety, room.hole, "hole", at(room.hole));
        else if (room.mostlyVents()) fail(Check.WALLS, safety, null, "cage");
        else pass(Check.WALLS, safety);
    }

    private void air(Room room, List<Machine> fires) {
        if (!earthAir(level) || !room.closed() || fires.isEmpty()) {
            pass(Check.AIR, true);
            return;
        }
        int fresh = room.freshVents(level, fires.size());
        if (fresh >= fires.size()) pass(Check.AIR, true);
        else fail(Check.AIR, true, null, "air", fires.size(), fresh);
    }

    /** NTM: Space decides about the air everywhere but on Earth; a dimension without a sky has no outdoors to breathe from. */
    static boolean earthAir(Level level) {
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling()
                && (level.dimension() == Level.OVERWORLD || !ModList.get().isLoaded("ntmspace"));
    }

    private void chimneys(Room room, List<Machine> fires, boolean safety) {
        for (Machine fire : fires) {
            if (!(level.getBlockEntity(fire.pos) instanceof TileEntityMachinePolluting polluting)) continue;
            TileEntityChimneyBase chimney = chimneyOf(polluting);
            if (chimney == null) {
                fail(Check.CHIMNEY, safety, fire.pos, "no_chimney");
                return;
            }
            BoundingBox tower = Factories.boxOf(level, chimney.getBlockPos());
            BlockPos top = chimney.getBlockPos().atY(tower.maxY());
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, top.getX(), top.getZ()) - 1 > top.getY()) {
                fail(Check.CHIMNEY, safety, top, "chimney_covered");
                return;
            }
            if (room.closed() && top.getY() <= room.bounds.maxY() + 1) {
                fail(Check.CHIMNEY, safety, top, "chimney_low");
                return;
            }
        }
        pass(Check.CHIMNEY, safety);
    }

    /** The smokestack NTM itself would send this machine's smoke to, through whatever pipes connect them. */
    private @Nullable TileEntityChimneyBase chimneyOf(TileEntityMachinePolluting polluting) {
        PortDef[] ports = switch (polluting) {
            case TileEntityFireboxBase m -> m.getPorts();
            case TileEntityHeaterOilburner m -> m.getPorts();
            case TileEntityMachineDiesel m -> m.getPorts();
            case TileEntityMachineCombustionEngine m -> m.getPorts();
            case TileEntityMachineTurbineGas m -> m.getPorts();
            default -> new PortDef[0];
        };
        for (FluidType smoke : new FluidType[] {Fluids.SMOKE, Fluids.SMOKE_LEADED, Fluids.SMOKE_POISON}) {
            for (PortDef port : ports) {
                for (BlockPos at : port.portPositions) {
                    PortNode node = PortNodes.getNode(level, at, FluidNetProvider.of(smoke));
                    if (node == null || node.net == null) continue;
                    for (PortNode other : node.net.ports) if (other.owner instanceof TileEntityChimneyBase chimney) return chimney;
                }
            }
        }
        return null;
    }

    private void fireproof(boolean safety) {
        for (BlockPos pos : BlockPos.betweenClosed(
                machine.box.minX() - FIREPROOF_DISTANCE, machine.box.minY() - 1, machine.box.minZ() - FIREPROOF_DISTANCE,
                machine.box.maxX() + FIREPROOF_DISTANCE, machine.box.maxY() + FIREPROOF_DISTANCE, machine.box.maxZ() + FIREPROOF_DISTANCE)) {
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.ignitedByLava() && Sealing.of(state) != Sealing.OPEN) {
                fail(Check.FIREPROOF, safety, pos.immutable(), "burnable", state.getBlock().getName(), at(pos));
                return;
            }
        }
        pass(Check.FIREPROOF, safety);
    }

    /** False when the way out of it reaches an unloaded chunk. */
    private boolean containment() {
        List<BlockPos> around = machine.airAround(level);
        Room.Containment found = factories.containmentOf(level, around.isEmpty() ? machine.pos : around.getFirst());
        if (found == null) return false;
        if (found.contained()) pass(Check.CONTAINMENT, true);
        else fail(Check.CONTAINMENT, true, found.weakSpot(), "leaks_radiation",
                level.getBlockState(found.weakSpot()).getBlock().getName(), at(found.weakSpot()));
        return true;
    }

    private void noFireInside(Room room) {
        List<Machine> fires = room.closed() ? factories.firesIn(level, room) : List.of();
        if (fires.isEmpty()) pass(Check.DISTANCE, false);
        else fail(Check.DISTANCE, false, fires.getFirst().pos, "fire_inside", at(fires.getFirst().pos));
    }

    private void distanceToFire() {
        Machine fire = nearestFire(level, factories, machine);
        if (fire == null) pass(Check.DISTANCE, true);
        else fail(Check.DISTANCE, true, fire.pos, "near_fire", TANK_DISTANCE, at(fire.pos));
    }

    /** A burner within reach of the tank and in plain view of it, or null. */
    static @Nullable Machine nearestFire(ServerLevel level, Factories factories, Machine tank) {
        for (Machine other : factories.near(tank.pos, 2)) {
            if (!other.kind.fire || gap(tank.box, other.box) > TANK_DISTANCE) continue;
            if (!wallBetween(level, tank, other)) return other;
        }
        return null;
    }

    private static int gap(BoundingBox a, BoundingBox b) {
        int x = Math.max(0, Math.max(a.minX() - b.maxX(), b.minX() - a.maxX()) - 1);
        int y = Math.max(0, Math.max(a.minY() - b.maxY(), b.minY() - a.maxY()) - 1);
        int z = Math.max(0, Math.max(a.minZ() - b.maxZ(), b.minZ() - a.maxZ()) - 1);
        return Math.max(x, Math.max(y, z));
    }

    /** Three lines at different heights must all meet something solid, so a single block does not count as a wall. */
    private static boolean wallBetween(ServerLevel level, Machine a, Machine b) {
        for (int up = 0; up < 3; up++) {
            double ay = Math.min(a.box.minY() + up, a.box.maxY()) + 0.5D, by = Math.min(b.box.minY() + up, b.box.maxY()) + 0.5D;
            double ax = (a.box.minX() + a.box.maxX() + 1) / 2D, az = (a.box.minZ() + a.box.maxZ() + 1) / 2D;
            double dx = (b.box.minX() + b.box.maxX() + 1) / 2D - ax, dy = by - ay, dz = (b.box.minZ() + b.box.maxZ() + 1) / 2D - az;
            int steps = Math.max(1, (int) (Math.sqrt(dx * dx + dy * dy + dz * dz) * 4));
            boolean wall = false;
            for (int i = 0; i <= steps && !wall; i++) {
                double t = i / (double) steps;
                BlockPos at = BlockPos.containing(ax + dx * t, ay + dy * t, az + dz * t);
                if (a.blocks.contains(at.asLong()) || b.blocks.contains(at.asLong()) || !level.isLoaded(at)) continue;
                BlockState state = level.getBlockState(at);
                wall = Sealing.of(state) == Sealing.SEAL && state.isCollisionShapeFullBlock(level, at);
            }
            if (!wall) return false;
        }
        return true;
    }

    private void openSky(boolean safety) {
        for (int x = machine.box.minX(); x <= machine.box.maxX(); x++) {
            for (int z = machine.box.minZ(); z <= machine.box.maxZ(); z++) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                if (top > machine.box.maxY()) {
                    BlockPos lid = new BlockPos(x, top, z);
                    fail(Check.SKY, safety, lid, "covered", level.getBlockState(lid).getBlock().getName(), at(lid));
                    return;
                }
            }
        }
        pass(Check.SKY, safety);
    }

    /** Someone has to be able to walk along one of the long sides. A quarter of it may be taken by pipes. */
    private void walkway() {
        BoundingBox box = factories.bottomOf(level, machine).box;
        int lengthX = box.getXSpan(), lengthZ = box.getZSpan();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            boolean alongX = side.getAxis() == Direction.Axis.Z;
            int length = alongX ? lengthX : lengthZ;
            if (length < Math.max(lengthX, lengthZ)) continue;
            int blocked = 0;
            for (int i = 0; i < length; i++) {
                int x = alongX ? box.minX() + i : side == Direction.EAST ? box.maxX() + 1 : box.minX() - 1;
                int z = !alongX ? box.minZ() + i : side == Direction.SOUTH ? box.maxZ() + 1 : box.minZ() - 1;
                BlockPos feet = new BlockPos(x, box.minY(), z);
                if (Sealing.of(level.getBlockState(feet)) != Sealing.OPEN || Sealing.of(level.getBlockState(feet.above())) != Sealing.OPEN) blocked++;
            }
            if (blocked <= length / 4) {
                pass(Check.WALKWAY, false);
                return;
            }
        }
        fail(Check.WALKWAY, false, machine.pos, "no_walkway");
    }

    static Component at(BlockPos pos) {
        return Component.literal(pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }
}
