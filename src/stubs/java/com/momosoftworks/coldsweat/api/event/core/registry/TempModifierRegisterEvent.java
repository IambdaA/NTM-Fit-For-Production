package com.momosoftworks.coldsweat.api.event.core.registry;

import com.momosoftworks.coldsweat.api.temperature.modifier.TempModifier;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

public class TempModifierRegisterEvent extends Event {
    public void register(ResourceLocation id, Supplier<TempModifier> factory) {}
}
