package dev.ntmbrutal.fitforproduction;

import dev.ntmbrutal.fitforproduction.compat.FtbChunksClaims;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import org.jspecify.annotations.Nullable;

/** Whose machine it is: the team that claimed the land, else the player who placed it, else whoever is near. */
public final class Owners {

    /** A claim: {@code team} is equal for land of the same team. */
    public record Claim(Object team, Predicate<UUID> member) {}

    @FunctionalInterface
    public interface Claims {
        @Nullable Claim at(ServerLevel level, BlockPos pos);
    }

    private static final double NEAR = 64D;
    static Claims claims = ModList.get().isLoaded("ftbchunks") ? Owners::fromFtbChunks : (level, pos) -> null;

    private Owners() {}

    private static @Nullable Claim fromFtbChunks(ServerLevel level, BlockPos pos) {
        try {
            return FtbChunksClaims.at(level, pos);
        } catch (LinkageError changed) {
            FitForProduction.LOG.error("This version of FTB Chunks cannot be asked about claims; machines belong to whoever placed them", changed);
            claims = (l, p) -> null;
            return null;
        }
    }

    static List<ServerPlayer> online(ServerLevel level, Machine machine) {
        Claim claim = claims.at(level, machine.pos);
        List<ServerPlayer> found = new ArrayList<>();
        if (claim != null) {
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) if (claim.member().test(player.getUUID())) found.add(player);
        } else if (machine.placer != null) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(machine.placer);
            if (player != null) found.add(player);
        } else {
            for (ServerPlayer player : level.players()) if (player.blockPosition().closerThan(machine.pos, NEAR)) found.add(player);
        }
        return found;
    }

    /** Whether both places belong to the same team, or to nobody. */
    static boolean sameLand(ServerLevel level, BlockPos a, BlockPos b) {
        Claim one = claims.at(level, a), other = claims.at(level, b);
        return one == null ? other == null : other != null && one.team().equals(other.team());
    }
}
