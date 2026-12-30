package dev.ntmbrutal.fitforproduction;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;

import static net.minecraft.commands.Commands.literal;

/** {@code /fitforproduction report} for everyone, {@code /fitforproduction preset carrot|stick|both} for operators. */
final class Commands {

    private Commands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var preset = literal("preset").requires(source -> source.hasPermission(2));
        for (Config.Preset each : Config.Preset.values()) {
            preset.then(literal(each.name().toLowerCase(Locale.ROOT)).executes(context -> {
                Config.PRESET.set(each);
                Config.PRESET.save();
                context.getSource().sendSuccess(() -> Component.translatable("fitforproduction.command.preset", each.name().toLowerCase(Locale.ROOT)), true);
                return 1;
            }));
        }
        dispatcher.register(literal(FitForProduction.ID).then(preset).then(literal("report").executes(context -> {
            CommandSourceStack source = context.getSource();
            var lines = Report.around(source.getLevel(), BlockPos.containing(source.getPosition()));
            for (Component line : lines) source.sendSystemMessage(line);
            return lines.size();
        })));
    }
}
