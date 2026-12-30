package dev.ntmbrutal.fitforproduction;

import dev.ntmbrutal.fitforproduction.check.Check;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/** What a grade does to a machine's numbers. Asked by the mixins while the machine works. */
public final class Effects {

    /** The share by which a proper building raises heat and power, and a bad one lowers it. */
    static final double OUTPUT_BONUS = 0.10D, OUTPUT_PENALTY = 0.15D, NO_AIR_PENALTY = 0.50D;
    static final double SPEED_BONUS = 0.15D, SPEED_PENALTY = 0.25D;
    static final double POWER_BONUS = 0.10D, POWER_PENALTY = 0.25D;
    static final double COOLING_PENALTY = 0.25D;
    /** However strong the dials, a machine never stops altogether. */
    private static final double LEAST = 0.05D;

    private Effects() {}

    private static @Nullable Machine graded(Object machine) {
        if (!(machine instanceof BlockEntity entity) || !Config.ready()) return null;
        Machine found = Factories.find(entity);
        return found == null || found.inspection == null ? null : found;
    }

    private static double factor(Object entity, @Nullable Machine machine, double bonus, double penalty) {
        if (machine == null) return 1D;
        if (machine.proper()) return Math.max(LEAST, 1D + bonus * Config.bonus());
        if (machine.penalized(((BlockEntity) entity).getLevel().getGameTime())) return Math.max(LEAST, 1D + penalty * Config.penalty());
        return 1D;
    }

    /** Heat of fires, power of engines, steam engines and turbines. */
    public static double output(Object entity) {
        Machine machine = graded(entity);
        if (machine == null) return 1D;
        double penalty = machine.kind.fire && machine.inspection.failedSafety(Check.AIR) ? NO_AIR_PENALTY : OUTPUT_PENALTY;
        double factor = factor(entity, machine, OUTPUT_BONUS, -penalty);
        if (machine.kind == Kind.TURBINE && machine.reactorBonus) factor += OUTPUT_BONUS * Config.bonus();
        return factor;
    }

    public static double speed(Object entity) {
        return factor(entity, graded(entity), SPEED_BONUS, -SPEED_PENALTY);
    }

    public static double powerUse(Object entity) {
        return factor(entity, graded(entity), -POWER_BONUS, POWER_PENALTY);
    }

    public static double cooling(Object entity) {
        return factor(entity, graded(entity), 0D, -COOLING_PENALTY);
    }

    public static int scale(int value, double factor) {
        return factor == 1D ? value : (int) Math.round(value * factor);
    }

    public static long scale(long value, double factor) {
        return factor == 1D ? value : Math.round(value * factor);
    }
}
