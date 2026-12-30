package dev.ntmbrutal.fitforproduction.check;

import java.util.Locale;

public enum Grade {
    /** Every check passes. */
    PROPER(0xFF4CAF50),
    /** The checks that matter for safety pass: NTM's own numbers. */
    FINE(0xFFE0B030),
    /** A safety check fails. */
    BAD(0xFFD04030);

    public final int color;

    Grade(int color) {
        this.color = color;
    }

    public String key() {
        return "fitforproduction.grade." + name().toLowerCase(Locale.ROOT);
    }
}
