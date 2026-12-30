package dev.ntmbrutal.fitforproduction;

import dev.ntmbrutal.fitforproduction.check.Check;
import java.util.EnumMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Every dial. One file per server, sent to its players, also editable from the mod list. */
public final class Config {

    /** Which halves of the mod run at all; the other dials set how strong they are. */
    public enum Preset {
        CARROT(true, false), STICK(false, true), BOTH(true, true);

        public final boolean bonuses, penalties;

        Preset(boolean bonuses, boolean penalties) {
            this.bonuses = bonuses;
            this.penalties = penalties;
        }
    }

    /** What an accident may break. */
    public enum Accidents { OFF, MACHINE, BUILDING }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<Preset> PRESET;
    public static final ModConfigSpec.IntValue BONUS_STRENGTH, PENALTY_STRENGTH, WARNING_MINUTES, REPAIR_MINUTES, MAX_ROOM, SHOCK_STRENGTH;
    public static final ModConfigSpec.EnumValue<Accidents> ACCIDENTS;
    public static final ModConfigSpec.BooleanValue ACCIDENTS_WHILE_OFFLINE, SIREN, SHOCK_MOBS;
    private static final Map<Check, ModConfigSpec.BooleanValue> CHECKS = new EnumMap<>(Check.class);
    private static final Map<Kind.Group, ModConfigSpec.BooleanValue> GROUPS = new EnumMap<>(Kind.Group.class);

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        PRESET = b.comment("CARROT: only bonuses for proper buildings.",
                        "STICK: only penalties and accidents for bad ones.", "BOTH: all of it.")
                .translation(key("preset")).defineEnum("preset", Preset.BOTH);
        BONUS_STRENGTH = b.comment("Strength of the bonuses in percent. 100 is the normal amount, 0 turns them off.")
                .translation(key("bonusStrength")).defineInRange("bonusStrength", 100, 0, 300);
        PENALTY_STRENGTH = b.comment("Strength of the penalties in percent. 100 is the normal amount, 0 turns them off.")
                .translation(key("penaltyStrength")).defineInRange("penaltyStrength", 100, 0, 300);

        b.translation(key("accidents")).push("accidents");
        ACCIDENTS = b.comment("OFF: no accidents.", "MACHINE: an accident ruins the machine and hurts people, but breaks no blocks.",
                        "BUILDING: it also breaks blocks around the machine, never outside the land of the machine's owner.",
                        "BUILDING also lets a reactor meltdown break its owner's own claimed building, which FTB Chunks normally prevents.")
                .translation(key("accidentDamage")).defineEnum("damage", Accidents.MACHINE);
        WARNING_MINUTES = b.comment("Minutes between the first warning and the accident. Fixing the building stops it.")
                .translation(key("warningMinutes")).defineInRange("warningMinutes", 10, 0, 120);
        ACCIDENTS_WHILE_OFFLINE = b.comment("Whether warnings and accidents go on while nobody of the owner's team is online.")
                .translation(key("whileOffline")).define("whileOffline", false);
        SIREN = b.comment("Whether the last half of the warning sounds a siren.")
                .translation(key("siren")).define("siren", true);
        b.pop();

        b.comment("The wires a Cable Drum strings between poles. They shock only while they carry power, and never with the CARROT preset.")
                .translation(key("powerLines")).push("powerLines");
        SHOCK_STRENGTH = b.comment("Strength of a shock in percent. 100 is 2 hearts for one wire, 4 for three and 7 for four. 0 turns shocks off.")
                .translation(key("shockStrength")).defineInRange("shockStrength", 100, 0, 300);
        SHOCK_MOBS = b.comment("Whether animals and monsters get shocked too.")
                .translation(key("shockMobs")).define("shockMobs", false);
        b.pop();

        REPAIR_MINUTES = b.comment("Minutes to repair a building that was in order before penalties start again, for example after a raid.")
                .translation(key("repairMinutes")).defineInRange("repairMinutes", 10, 0, 60);
        MAX_ROOM = b.comment("The largest room, in blocks of air. Anything bigger counts as open.")
                .translation(key("maxRoom")).defineInRange("maxRoom", 40_000, 1_000, 200_000);

        b.comment("Checks that are off are skipped.").translation(key("checks")).push("checks");
        for (Check check : Check.values()) {
            CHECKS.put(check, b.translation(check.key()).define(check.id(), true));
        }
        b.pop();
        b.comment("Machines that are off are left exactly as NTM made them.").translation(key("machines")).push("machines");
        for (Kind.Group group : Kind.Group.values()) {
            GROUPS.put(group, b.translation(group.key()).define(group.id(), true));
        }
        b.pop();
        SPEC = b.build();
    }

    private Config() {}

    private static String key(String name) {
        return "fitforproduction.configuration." + name;
    }

    /** False between worlds, when there is no server file to read. */
    public static boolean ready() {
        return SPEC.isLoaded();
    }

    public static boolean on(Check check) {
        return CHECKS.get(check).get();
    }

    public static boolean on(Kind.Group group) {
        return GROUPS.get(group).get();
    }

    public static double bonus() {
        return PRESET.get().bonuses ? BONUS_STRENGTH.get() / 100D : 0D;
    }

    public static double penalty() {
        return PRESET.get().penalties ? PENALTY_STRENGTH.get() / 100D : 0D;
    }

    /** How hard power lines hit; 0 for not at all. */
    public static double shock() {
        return PRESET.get().penalties ? SHOCK_STRENGTH.get() / 100D : 0D;
    }

    public static Accidents accidents() {
        return PRESET.get().penalties ? ACCIDENTS.get() : Accidents.OFF;
    }
}
