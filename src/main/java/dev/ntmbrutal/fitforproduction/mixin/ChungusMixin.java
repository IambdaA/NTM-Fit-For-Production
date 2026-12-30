package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.hbm.tileentity.machine.TileEntityChungus;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityChungus.class)
abstract class ChungusMixin {

    /** Power from each portion of steam. */
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Lcom/hbm/inventory/recipes/CoolingRecipes$CoolingRecipe;heatEnergy()I"))
    private static int fitforproduction$power(int value, @Local(argsOnly = true) TileEntityChungus machine) {
        return Effects.scale(value, Effects.output(machine));
    }
}
