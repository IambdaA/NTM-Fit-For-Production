package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.hbm.tileentity.machine.TileEntityHeaterOilburner;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityHeaterOilburner.class)
abstract class OilburnerMixin {

    /** Heat from the fuel it burns. */
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Lcom/hbm/inventory/fluid/FluidCombustion;getFlammableEnergy(Lcom/hbm/inventory/fluid/FluidType;)J"))
    private static long fitforproduction$heat(long value, @Local(argsOnly = true) TileEntityHeaterOilburner machine) {
        return Effects.scale(value, Effects.output(machine));
    }
}
