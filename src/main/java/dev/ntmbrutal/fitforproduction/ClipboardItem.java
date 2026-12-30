package dev.ntmbrutal.fitforproduction;

import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.tileentity.network.TileEntityPylonBase;
import dev.ntmbrutal.fitforproduction.check.Inspection;
import dev.ntmbrutal.fitforproduction.check.Room;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Use it on a machine to read its report and see its room; use it in the air for the machines around. */
public final class ClipboardItem extends Item {

    private static final int SHOW_TICKS = 200;
    private static final DustParticleOptions ROOM = new DustParticleOptions(new Vector3f(0.3F, 0.8F, 1F), 1F);
    private static final DustParticleOptions PROBLEM = new DustParticleOptions(new Vector3f(1F, 0.2F, 0.1F), 1.2F);

    private record Shown(ServerLevel level, Machine machine, long until) {}

    private static final Map<UUID, Shown> SHOWN = new HashMap<>();

    public ClipboardItem(Properties properties) {
        super(properties);
    }

    /** Before the machine's own screen opens. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos core = MultiblockSurface.coreOfAny(level, context.getClickedPos());
        var entity = level.getBlockEntity(core == null ? context.getClickedPos() : core);
        if (entity instanceof TileEntityPylonBase pole) {
            if (level instanceof ServerLevel server && context.getPlayer() instanceof ServerPlayer player) {
                for (Component line : Report.of(server, pole)) player.sendSystemMessage(line);
                PowerLines.Lowest lowest = Factories.of(server).lines.lowest(server, pole);
                if (lowest != null) line(server, player, PROBLEM, lowest.at(), lowest.at().subtract(0D, lowest.height(), 0D));
            }
            return InteractionResult.SUCCESS;
        }
        if (entity == null || Kind.of(entity) == null) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server) || !(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        Factories factories = Factories.of(server);
        Machine machine = factories.at(entity.getBlockPos());
        if (machine == null || factories.look(server, machine, server.getGameTime()) == null) {
            player.sendSystemMessage(Component.translatable("fitforproduction.report.nothing", entity.getBlockState().getBlock().getName()));
            return InteractionResult.SUCCESS;
        }
        for (Component line : Report.of(server, machine)) player.sendSystemMessage(line);
        SHOWN.put(player.getUUID(), new Shown(server, machine, server.getGameTime() + SHOW_TICKS));
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel server) for (Component line : Report.around(server, player.blockPosition())) player.sendSystemMessage(line);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.fitforproduction.inspectors_clipboard.machine").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.fitforproduction.inspectors_clipboard.pole").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.fitforproduction.inspectors_clipboard.air").withStyle(ChatFormatting.GRAY));
    }

    static void forget(Player player) {
        SHOWN.remove(player.getUUID());
    }

    static void tick(ServerLevel level) {
        if (SHOWN.isEmpty() || level.getGameTime() % 10 != 0) return;
        SHOWN.entrySet().removeIf(entry -> entry.getValue().level == level && entry.getValue().until < level.getGameTime());
        SHOWN.forEach((id, shown) -> {
            if (shown.level == level && level.getPlayerByUUID(id) instanceof ServerPlayer player) draw(level, player, shown.machine);
        });
    }

    private static void draw(ServerLevel level, ServerPlayer player, Machine machine) {
        Inspection seen = machine.inspection;
        if (seen == null) return;
        Room room = seen.room();
        if (room != null && room.closed()) outline(level, player, room.bounds);
        Vec3 from = Vec3.atLowerCornerOf(new BlockPos(machine.box.minX(), machine.box.maxY() + 1, machine.box.minZ()))
                .add(machine.box.getXSpan() / 2D, 0.2D, machine.box.getZSpan() / 2D);
        for (Inspection.Result result : seen.results()) {
            if (result.at() == null) continue;
            Vec3 to = Vec3.atCenterOf(result.at());
            line(level, player, PROBLEM, from, to);
            level.sendParticles(player, PROBLEM, true, to.x, to.y, to.z, 6, 0.3D, 0.3D, 0.3D, 0D);
        }
    }

    private static void outline(ServerLevel level, ServerPlayer player, BoundingBox b) {
        double[] x = {b.minX(), b.maxX() + 1}, y = {b.minY(), b.maxY() + 1}, z = {b.minZ(), b.maxZ() + 1};
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
            line(level, player, ROOM, new Vec3(x[0], y[i], z[j]), new Vec3(x[1], y[i], z[j]));
            line(level, player, ROOM, new Vec3(x[i], y[0], z[j]), new Vec3(x[i], y[1], z[j]));
            line(level, player, ROOM, new Vec3(x[i], y[j], z[0]), new Vec3(x[i], y[j], z[1]));
        }
    }

    private static void line(ServerLevel level, ServerPlayer player, DustParticleOptions dust, Vec3 from, Vec3 to) {
        int steps = Math.min(64, Math.max(1, (int) (from.distanceTo(to) * 2)));
        for (int i = 0; i <= steps; i++) {
            Vec3 at = from.lerp(to, i / (double) steps);
            level.sendParticles(player, dust, true, at.x, at.y, at.z, 1, 0D, 0D, 0D, 0D);
        }
    }
}
