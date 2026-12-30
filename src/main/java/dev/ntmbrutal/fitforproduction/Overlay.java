package dev.ntmbrutal.fitforproduction;

import dev.golem.core.info.BlockInfo;
import dev.golem.core.info.Gauge;
import dev.ntmbrutal.fitforproduction.check.Inspection;
import java.util.function.Consumer;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The lines Jade shows on a machine, through Golem Core, which NTM's own lines use too. */
final class Overlay {

    private static final int RED = 0xFFD04030;

    private Overlay() {}

    static void register() {
        for (Kind kind : Kind.values()) for (Class<?> type : kind.classes) BlockInfo.gauges(type, Overlay::read);
    }

    private static void read(Object target, Consumer<Gauge> lines) {
        Machine machine = target instanceof BlockEntity entity ? Factories.find(entity) : null;
        if (machine == null || machine.inspection == null) return;
        Inspection seen = machine.inspection;
        Inspection.Result problem = seen.firstProblem();
        // One line has one label, so the grade and the first failed check share a translation key.
        String label = problem == null ? seen.grade().key() : seen.grade().key() + "." + problem.check().id();
        lines.accept(Gauge.of(label, seen.passed(), seen.results().size(), "", seen.grade().color, seen.grade().color));
        if (machine.smothered) lines.accept(Gauge.of("fitforproduction.overlay.smothered", 0, 1, "", RED, RED));
        int left = Accidents.ticksLeft(machine);
        if (left >= 0) lines.accept(Gauge.of("fitforproduction.overlay.accident", left / 20, Config.WARNING_MINUTES.get() * 60L, "s", RED, RED));
    }
}
