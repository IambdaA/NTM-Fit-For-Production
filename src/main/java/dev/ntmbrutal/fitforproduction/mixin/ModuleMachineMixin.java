package dev.ntmbrutal.fitforproduction.mixin;

import com.hbm.module.machine.ModuleMachineBase;
import dev.ntmbrutal.fitforproduction.Effects;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModuleMachineBase.class)
abstract class ModuleMachineMixin {

    @Shadow
    public abstract BlockEntity owner();

    /** Speed of assembly machines, chemical plants and the others that share this. */
    @ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double fitforproduction$speed(double speed) {
        return speed * Effects.speed(owner());
    }

    @ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double fitforproduction$power(double power) {
        return power * Effects.powerUse(owner());
    }
}
