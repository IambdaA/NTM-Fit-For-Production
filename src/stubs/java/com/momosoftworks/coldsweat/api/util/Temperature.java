package com.momosoftworks.coldsweat.api.util;

public class Temperature {
    public enum Trait {
        WORLD, CORE, BASE, BODY, RATE,
        FREEZING_POINT, BURNING_POINT,
        COLD_RESISTANCE, HEAT_RESISTANCE,
        COLD_DAMPENING, HEAT_DAMPENING
    }

    public enum Units {
        F, C, MC
    }

    public static double convert(double value, Units from, Units to, boolean absolute) {
        return value;
    }
}
