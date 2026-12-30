package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.hbm.tileentity.machine.TileEntityCondenser;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityCondenser.class)
abstract class CondenserMixin {

    /** How much steam a cooling tower condenses. */
    @ModifyExpressionValue(method = "serverTickCommon", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I", ordinal = 0))
    private int fitforproduction$cool(int amount) {
        double factor = Effects.cooling(this);
        return factor == 1D ? amount : (int) Math.ceil(amount * factor);
    }
}
