package com.momosoftworks.coldsweat.config;

import com.momosoftworks.coldsweat.util.serialization.DynamicHolder;

public final class ConfigSettings {
    public static final DynamicHolder<Double> MIN_TEMP = new DynamicHolder<>();
    public static final DynamicHolder<Double> MAX_TEMP = new DynamicHolder<>();

    private ConfigSettings() {}
}
