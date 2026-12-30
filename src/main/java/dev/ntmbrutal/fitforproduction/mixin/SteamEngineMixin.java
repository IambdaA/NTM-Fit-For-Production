package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.hbm.tileentity.machine.TileEntityMachineSteamEngine;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityMachineSteamEngine.class)
abstract class SteamEngineMixin {

    /** Power from each portion of steam. */
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Lcom/hbm/inventory/recipes/CoolingRecipes$CoolingRecipe;heatEnergy()I"))
    private static int fitforproduction$power(int value, @Local(argsOnly = true) TileEntityMachineSteamEngine machine) {
        return Effects.scale(value, Effects.output(machine));
    }
}
