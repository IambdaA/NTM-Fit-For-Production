package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.hbm.tileentity.machine.TileEntityMachineLargeTurbine;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityMachineLargeTurbine.class)
abstract class LargeTurbineMixin {

    /** Power from each portion of steam. */
    @ModifyExpressionValue(method = "convert", at = @At(value = "INVOKE", target = "Lcom/hbm/inventory/recipes/CoolingRecipes$CoolingRecipe;heatEnergy()I"))
    private int fitforproduction$power(int value) {
        return Effects.scale(value, Effects.output(this));
    }
}
