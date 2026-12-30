package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.hbm.tileentity.machine.TileEntityStirling;
import dev.ntmbrutal.fitforproduction.Effects;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityStirling.class)
abstract class StirlingMixin {

    /** Power from its heat. */
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "FIELD", target = "Lcom/hbm/tileentity/machine/TileEntityStirling;efficiency:D", opcode = Opcodes.GETSTATIC))
    private static double fitforproduction$power(double value, @Local(argsOnly = true) TileEntityStirling machine) {
        return value * Effects.output(machine);
    }
}
