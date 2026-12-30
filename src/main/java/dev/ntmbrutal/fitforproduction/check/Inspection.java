package dev.ntmbrutal.fitforproduction.check;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The outcome of looking at one machine's building. */
public record Inspection(Grade grade, List<Result> results, @Nullable Room room) {

    /**
     * @param safety a failure makes the building bad, not just short of proper
     * @param reason what is wrong, for the player; null when the check passes
     * @param at     where it is wrong, if one place can be shown
     */
    public record Result(Check check, boolean ok, boolean safety, @Nullable Component reason, @Nullable BlockPos at) {}

    public static Inspection of(List<Result> results, @Nullable Room room) {
        Grade grade = Grade.PROPER;
        for (Result result : results) {
            if (result.ok()) continue;
            if (result.safety()) return new Inspection(Grade.BAD, results, room);
            grade = Grade.FINE;
        }
        return new Inspection(grade, results, room);
    }

    /** The failure to show first: safety before comfort. */
    public @Nullable Result firstProblem() {
        Result first = null;
        for (Result result : results) {
            if (result.ok()) continue;
            if (result.safety()) return result;
            if (first == null) first = result;
        }
        return first;
    }

    public boolean failedSafety(Check check) {
        for (Result result : results) if (result.check() == check && !result.ok() && result.safety()) return true;
        return false;
    }

    public int passed() {
        int passed = 0;
        for (Result result : results) if (result.ok()) passed++;
        return passed;
    }
}
