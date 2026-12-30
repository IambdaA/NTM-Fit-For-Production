package dev.ftb.mods.ftblibrary.math;
public record ChunkDimPos(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension, net.minecraft.world.level.ChunkPos chunkPos) {
    public ChunkDimPos(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) { this(level.dimension(), new net.minecraft.world.level.ChunkPos(pos)); }
}
