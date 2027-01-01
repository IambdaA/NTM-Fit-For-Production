package com.momosoftworks.coldsweat.api.temperature.modifier;

import com.momosoftworks.coldsweat.api.util.Temperature;
import java.util.function.Function;
import net.minecraft.world.entity.LivingEntity;

public abstract class TempModifier {
    public TempModifier() {}

    protected abstract Function<Double, Double> calculate(LivingEntity entity, Temperature.Trait trait);
}
