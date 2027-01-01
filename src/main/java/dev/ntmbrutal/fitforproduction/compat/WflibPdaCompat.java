package dev.ntmbrutal.fitforproduction.compat;

import com.wf.wflib.pda.api.Pda;
import com.wf.wflib.pda.api.PdaAlert;
import com.wf.wflib.pda.api.TerminalNoun;
import dev.ntmbrutal.fitforproduction.Factories;
import dev.ntmbrutal.fitforproduction.FitForProduction;
import dev.ntmbrutal.fitforproduction.Machine;
import dev.ntmbrutal.fitforproduction.check.Grade;
import dev.ntmbrutal.fitforproduction.check.Inspection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * WFLib PDA terminal and alert integration. Only loaded when {@code wflib} is installed.
 */
public final class WflibPdaCompat {

    private static final int MAX_ENTRIES = 20;
    private static boolean registered;

    private WflibPdaCompat() {}

    public static void register() {
        if (registered) return;
        registered = true;
        TerminalNoun.NOUNS.register(FitForProduction.id("factories"), 40, new FactoriesNoun());
        FitForProduction.LOG.info("Enabled WFLib PDA integration (terminal noun: factories, alerts)");
    }

    public static void alert(ServerPlayer player, Component message, int severity) {
        if (!Pda.carries(player)) return;
        PdaAlert.Tier tier = switch (severity) {
            case 2 -> PdaAlert.Tier.CRITICAL;
            case 1 -> PdaAlert.Tier.WARNING;
            default -> PdaAlert.Tier.INFO;
        };
        PdaAlert.send(player, message, tier);
    }

    private static int gradeOrder(Grade grade) {
        return switch (grade) {
            case BAD -> 0;
            case FINE -> 1;
            case PROPER -> 2;
        };
    }

    private static final class FactoriesNoun implements TerminalNoun {

        @Override
        public String plural() {
            return "factories";
        }

        @Override
        public String singular() {
            return "factory";
        }

        @Override
        public String none() {
            return "No tracked NTM machines nearby.";
        }

        @Override
        public List<? extends Entry> entries(ServerPlayer player) {
            ServerLevel level = player.serverLevel();
            BlockPos origin = player.blockPosition();
            List<Machine> list = new ArrayList<>();
            for (Machine m : Factories.of(level).near(origin, 6)) {
                if (m.inspection != null) list.add(m);
            }
            list.sort(Comparator.<Machine>comparingInt(m -> gradeOrder(m.inspection.grade()))
                    .thenComparingDouble(m -> m.pos.distSqr(origin)));
            if (list.size() > MAX_ENTRIES) {
                list = list.subList(0, MAX_ENTRIES);
            }
            List<Entry> out = new ArrayList<>(list.size());
            for (Machine m : list) {
                out.add(new MachineEntry(level, m));
            }
            return out;
        }
    }

    private record MachineEntry(ServerLevel level, Machine machine) implements TerminalNoun.Entry {

        @Override
        public String name() {
            return level.getBlockState(machine.pos).getBlock().getName().getString();
        }

        @Override
        public String line(ServerPlayer player) {
            Inspection seen = machine.inspection;
            String grade = seen != null ? seen.grade().name() : "UNKNOWN";
            String problem = "OK";
            if (seen != null) {
                Inspection.Result first = seen.firstProblem();
                if (first != null) {
                    problem = first.reason().getString();
                }
            }
            BlockPos p = machine.pos;
            return name() + " [" + grade + "] @ " + p.getX() + "," + p.getY() + "," + p.getZ() + " — " + problem;
        }

        @Override
        public String rename(ServerPlayer player, String name) {
            return "Machines cannot be renamed.";
        }
    }
}
