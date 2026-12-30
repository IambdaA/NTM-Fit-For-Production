package dev.ntmbrutal.fitforproduction.check;

import java.util.Locale;

/** What the mod looks for around a machine. */
public enum Check {
    WALLS, AIR, CHIMNEY, WALKWAY, FIREPROOF, CONTAINMENT, DISTANCE, SKY;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String key() {
        return "fitforproduction.check." + id();
    }
}
