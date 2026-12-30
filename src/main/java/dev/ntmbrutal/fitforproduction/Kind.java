package dev.ntmbrutal.fitforproduction;

import com.hbm.tileentity.machine.*;
import com.hbm.tileentity.machine.oil.TileEntityMachineRefinery;
import com.hbm.tileentity.machine.rbmk.BlockEntityRBMKRod;
import com.hbm.tileentity.machine.rbmk.BlockEntityRBMKRodReaSim;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/** The machines the mod looks at, grouped by the building they belong in. */
public enum Kind {
    FIREBOX(Group.BOILER_HOUSE, true, true, TileEntityFireboxBase.class),
    OIL_BURNER(Group.BOILER_HOUSE, true, true, TileEntityHeaterOilburner.class),
    WOOD_BURNER(Group.BOILER_HOUSE, true, true, TileEntityMachineWoodBurner.class),
    BOILER(Group.BOILER_HOUSE, false, false, TileEntityHeatBoiler.class, TileEntityHeatBoilerIndustrial.class),
    STEAM_ENGINE(Group.BOILER_HOUSE, false, false, TileEntityMachineSteamEngine.class),
    STIRLING(Group.BOILER_HOUSE, false, true, TileEntityStirling.class),
    DIESEL(Group.ENGINE_HOUSE, true, true, TileEntityMachineDiesel.class),
    ENGINE(Group.ENGINE_HOUSE, true, false, TileEntityMachineCombustionEngine.class, TileEntityMachineTurbineGas.class),
    WORKSHOP(Group.WORKSHOP, false, false, TileEntityMachineAssemblyMachine.class, TileEntityMachineAssemblyFactory.class,
            TileEntityMachineChemicalPlant.class, TileEntityMachineChemicalFactory.class, TileEntityMachinePUREX.class,
            TileEntityMachineRockMill.class, TileEntityMachinePrecAss.class, TileEntityMachineSuperComputer.class),
    TANK(Group.TANK_YARD, false, false, TileEntityMachineFluidTank.class),
    REFINERY(Group.TANK_YARD, false, false, TileEntityMachineRefinery.class),
    REACTOR(Group.REACTOR, false, false, TileEntityReactorZirnox.class, TileEntityPWRController.class, TileEntityWatz.class,
            TileEntityReactorResearch.class, BlockEntityRBMKRod.class, BlockEntityRBMKRodReaSim.class),
    TURBINE(Group.TURBINE_HALL, false, false, TileEntityMachineLargeTurbine.class, TileEntityMachineIndustrialTurbine.class,
            TileEntityChungus.class),
    COOLING_TOWER(Group.COOLING_TOWER, false, false, TileEntityTowerSmall.class, TileEntityTowerLarge.class);

    public enum Group {
        BOILER_HOUSE, ENGINE_HOUSE, WORKSHOP, TANK_YARD, REACTOR, TURBINE_HALL, COOLING_TOWER;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String key() {
            return "fitforproduction.group." + id();
        }
    }

    private static final Map<Class<?>, Optional<Kind>> BY_CLASS = new ConcurrentHashMap<>();

    public final Group group;
    /** Burns something, so it needs air. */
    public final boolean fire;
    /** Early and small: standing outside is fine for it. */
    public final boolean small;
    public final Class<?>[] classes;

    Kind(Group group, boolean fire, boolean small, Class<?>... classes) {
        this.group = group;
        this.fire = fire;
        this.small = small;
        this.classes = classes;
    }

    public static @Nullable Kind of(BlockEntity machine) {
        return BY_CLASS.computeIfAbsent(machine.getClass(), type -> {
            for (Kind kind : values()) for (Class<?> known : kind.classes) if (known.isAssignableFrom(type)) return Optional.of(kind);
            return Optional.empty();
        }).orElse(null);
    }
}
