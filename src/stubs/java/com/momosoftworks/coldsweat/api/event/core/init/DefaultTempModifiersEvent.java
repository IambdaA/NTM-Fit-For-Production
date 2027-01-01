package com.momosoftworks.coldsweat.api.event.core.init;

import com.momosoftworks.coldsweat.api.temperature.modifier.TempModifier;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.api.util.placement.Placement;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;

public class DefaultTempModifiersEvent extends Event {
    public LivingEntity getEntity() {
        return null;
    }

    public void addModifier(Temperature.Trait trait, TempModifier modifier, Placement placement) {}
}
