package dev.ntmbrutal.fitforproduction.compat;

import com.momosoftworks.coldsweat.api.event.core.init.DefaultTempModifiersEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.TempModifierRegisterEvent;
import com.momosoftworks.coldsweat.api.temperature.modifier.TempModifier;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.api.util.placement.Matcher;
import com.momosoftworks.coldsweat.api.util.placement.Placement;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.entity.DummyPlayer;
import dev.ntmbrutal.fitforproduction.FitForProduction;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Cold Sweat integration. Only loaded when {@code cold_sweat} is installed.
 */
public final class ColdSweatCompat {

    private static boolean registered;

    private ColdSweatCompat() {}

    public static void register() {
        if (registered) return;
        registered = true;
        NeoForge.EVENT_BUS.addListener(ColdSweatCompat::onRegisterModifiers);
        NeoForge.EVENT_BUS.addListener(ColdSweatCompat::onDefaultModifiers);
        FitForProduction.LOG.info("Enabled Cold Sweat factory room thermal integration");
    }

    private static void onRegisterModifiers(TempModifierRegisterEvent event) {
        event.register(FitForProduction.id("factory_room"), FactoryRoomModifier::new);
    }

    private static void onDefaultModifiers(DefaultTempModifiersEvent event) {
        if (event.getEntity() instanceof Player && !(event.getEntity() instanceof DummyPlayer)) {
            event.addModifier(Temperature.Trait.WORLD, new FactoryRoomModifier(),
                    Placement.LAST.noDuplicates(Matcher.SAME_CLASS));
        }
    }

    public static final class FactoryRoomModifier extends TempModifier {

        public FactoryRoomModifier() {}

        @Override
        protected Function<Double, Double> calculate(LivingEntity entity, Temperature.Trait trait) {
            if (trait != Temperature.Trait.WORLD
                    || !(entity instanceof Player player)
                    || entity instanceof DummyPlayer
                    || !(player.level() instanceof ServerLevel level)) {
                return temp -> temp;
            }
            BlockPos eye = BlockPos.containing(player.getEyePosition());
            return temp -> {
                FactoryThermal.Reading reading = FactoryThermal.atPosition(level, eye);
                if (reading.deltaMc() == 0.0D) return temp;

                double next = temp + reading.deltaMc();
                if (reading.sealed() && !reading.trappedHeat() && !reading.containmentBreach() && !reading.fineRoom()) {
                    Double maxObj = ConfigSettings.MAX_TEMP.get();
                    if (maxObj != null && temp <= maxObj) {
                        return Math.min(next, maxObj);
                    }
                }
                return next;
            };
        }
    }
}
