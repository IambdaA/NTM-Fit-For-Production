package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.hbm.tileentity.machine.TileEntityMachineCombustionEngine;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityMachineCombustionEngine.class)
abstract class CombustionEngineMixin {

    /** Power from the fuel it burns. */
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Lcom/hbm/inventory/fluid/FluidCombustion$Combustible;energyPerBucket()J"))
    private static long fitforproduction$power(long value, @Local(argsOnly = true) TileEntityMachineCombustionEngine machine) {
        return Effects.scale(value, Effects.output(machine));
    }
}
