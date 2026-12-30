package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.hbm.tileentity.machine.TileEntityFireboxBase;
import dev.ntmbrutal.fitforproduction.Effects;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityFireboxBase.class)
abstract class FireboxMixin {

    /** Heat the fire adds each tick. */
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "FIELD", target = "Lcom/hbm/tileentity/machine/TileEntityFireboxBase;burnHeat:I", opcode = Opcodes.GETFIELD))
    private static int fitforproduction$heat(int value, @Local(argsOnly = true) TileEntityFireboxBase machine) {
        return Effects.scale(value, Effects.output(machine));
    }
}
