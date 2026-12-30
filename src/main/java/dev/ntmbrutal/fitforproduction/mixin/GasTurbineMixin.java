package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.hbm.tileentity.machine.TileEntityMachineTurbineGas;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityMachineTurbineGas.class)
abstract class GasTurbineMixin {

    /** The power it builds up to. */
    @ModifyExpressionValue(method = "makePower", at = @At(value = "INVOKE", target = "Lcom/hbm/inventory/fluid/FluidCombustion$Combustible;energyPerBucket()J"))
    private long fitforproduction$power(long value) {
        return Effects.scale(value, Effects.output(this));
    }
}
