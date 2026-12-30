package dev.ntmbrutal.fitforproduction.compat;

import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ntmbrutal.fitforproduction.Owners;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/** Touched only when FTB Chunks is installed. */
public final class FtbChunksClaims {
    private FtbChunksClaims() {}

    public static Owners.@Nullable Claim at(ServerLevel level, BlockPos pos) {
        if (!FTBChunksAPI.api().isManagerLoaded()) return null;
        ClaimedChunk chunk = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, pos));
        if (chunk == null) return null;
        ChunkTeamData team = chunk.getTeamData();
        return new Owners.Claim(team, team::isTeamMember);
    }
}
