package dev.ntmbrutal.fitforproduction;

import com.hbm.tileentity.network.TileEntityPylonBase;
import dev.ntmbrutal.fitforproduction.check.Grade;
import dev.ntmbrutal.fitforproduction.check.Inspection;
import dev.ntmbrutal.fitforproduction.compat.FactoryThermal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;

/** The clipboard's words. */
final class Report {

    private static final int MOST = 12;

    private Report() {}

    static List<Component> of(ServerLevel level, Machine machine) {
        Inspection seen = machine.inspection;
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("fitforproduction.report.machine", Accidents.name(level, machine), grade(seen.grade())));
        for (Inspection.Result result : seen.results()) {
            Component name = Component.translatable(result.check().key());
            lines.add(result.ok()
                    ? Component.literal(" ✔ ").withStyle(ChatFormatting.GREEN).append(name.copy().withStyle(ChatFormatting.GRAY))
                    : Component.literal(" ✘ ").withStyle(result.safety() ? ChatFormatting.RED : ChatFormatting.YELLOW)
                            .append(name.copy().withStyle(ChatFormatting.WHITE)).append(": ").append(result.reason()));
        }
        long wait = machine.penaltyFrom - level.getGameTime();
        if (machine.bad() && wait > 0) lines.add(Component.translatable("fitforproduction.report.repair", Accidents.clock(wait)).withStyle(ChatFormatting.YELLOW));
        if (machine.smothered) lines.add(Component.translatable("fitforproduction.report.smothered").withStyle(ChatFormatting.RED));
        int left = Accidents.ticksLeft(machine);
        if (left >= 0) lines.add(Component.translatable("fitforproduction.report.accident", Accidents.clock(left)).withStyle(ChatFormatting.RED));
        if (ModList.get().isLoaded("cold_sweat")) {
            Component thermal = FactoryThermal.clipboardLine(level, machine);
            if (thermal != null) lines.add(thermal);
        }
        return lines;
    }

    /** A pole of a power line: whether it is live, and whether its wires hang out of reach. */
    static List<Component> of(ServerLevel level, TileEntityPylonBase pole) {
        boolean live = PowerLines.live(level, pole);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("fitforproduction.line", pole.getBlockState().getBlock().getName(),
                Component.translatable(live ? "fitforproduction.line.live" : "fitforproduction.line.dead").withStyle(live ? ChatFormatting.YELLOW : ChatFormatting.GRAY)));
        PowerLines.Lowest lowest = Factories.of(level).lines.lowest(level, pole);
        if (lowest == null) return lines;
        double safe = PowerLines.safeHeight(PowerLines.Voltage.of(pole));
        boolean ok = lowest.height() >= safe;
        lines.add(Component.literal(ok ? " ✔ " : " ✘ ").withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED).append(Component.translatable(
                ok ? "fitforproduction.line.high" : "fitforproduction.line.low", String.format("%.1f", lowest.height()),
                Inspector.at(BlockPos.containing(lowest.at())), String.format("%.1f", safe)).withStyle(ChatFormatting.WHITE)));
        if (Config.shock() <= 0D) lines.add(Component.translatable("fitforproduction.line.off").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** How the machines near a place are doing, the bad ones by name. */
    static List<Component> around(ServerLevel level, BlockPos pos) {
        int[] count = new int[Grade.values().length];
        List<Machine> bad = new ArrayList<>();
        for (Machine machine : Factories.of(level).near(pos, 4)) {
            if (machine.inspection == null) continue;
            count[machine.inspection.grade().ordinal()]++;
            if (machine.bad()) bad.add(machine);
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("fitforproduction.report.around", count[0], count[1], count[2]));
        bad.sort(Comparator.comparingDouble(machine -> machine.pos.distSqr(pos)));
        for (Machine machine : bad.subList(0, Math.min(MOST, bad.size()))) {
            lines.add(Component.literal(" ✘ ").withStyle(ChatFormatting.RED)
                    .append(Component.translatable("fitforproduction.report.bad", Accidents.name(level, machine), Inspector.at(machine.pos),
                            machine.inspection.firstProblem().reason()).withStyle(ChatFormatting.WHITE)));
        }
        if (bad.size() > MOST) lines.add(Component.translatable("fitforproduction.report.more", bad.size() - MOST));
        return lines;
    }

    private static Component grade(Grade grade) {
        return Component.translatable(grade.key()).withStyle(style -> style.withColor(TextColor.fromRgb(grade.color & 0xFFFFFF)));
    }
}
