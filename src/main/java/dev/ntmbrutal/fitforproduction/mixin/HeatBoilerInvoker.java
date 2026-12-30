package dev.ntmbrutal.fitforproduction.mixin;

import com.hbm.tileentity.machine.TileEntityHeatBoiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TileEntityHeatBoiler.class)
public interface HeatBoilerInvoker {
    @Invoker("tryConvert")
    void fitforproduction$convert();
}
