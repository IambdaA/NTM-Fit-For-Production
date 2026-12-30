package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.hbm.tileentity.machine.TileEntityMachineWoodBurner;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityMachineWoodBurner.class)
abstract class WoodBurnerMixin {

    /** Power from solid fuel. */
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "CONSTANT", args = "intValue=100"))
    private static int fitforproduction$solid(int value, @Local(argsOnly = true) TileEntityMachineWoodBurner machine) {
        return Effects.scale(value, Effects.output(machine));
    }

    /** Power from liquid fuel. */
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Lcom/hbm/inventory/fluid/FluidCombustion;getFlammableEnergy(Lcom/hbm/inventory/fluid/FluidType;)J"))
    private static long fitforproduction$liquid(long value, @Local(argsOnly = true) TileEntityMachineWoodBurner machine) {
        return Effects.scale(value, Effects.output(machine));
    }
}
