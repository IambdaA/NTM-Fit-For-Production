package dev.ntmbrutal.fitforproduction.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.hbm.tileentity.machine.TileEntityMachineDiesel;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityMachineDiesel.class)
abstract class DieselMixin {

    /** Power from each portion of fuel. */
    @ModifyExpressionValue(method = "generate", at = @At(value = "INVOKE", target = "Lcom/hbm/tileentity/machine/TileEntityMachineDiesel;getHEFromFuel()J"))
    private long fitforproduction$power(long value) {
        return Effects.scale(value, Effects.output(this));
    }
}
