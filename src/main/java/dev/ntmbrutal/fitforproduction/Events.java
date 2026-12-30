package dev.ntmbrutal.fitforproduction;

import dev.ntmbrutal.fitforproduction.check.Sealing;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

final class Events {

    private Events() {}

    @SubscribeEvent
    static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Factories.of(level).tick(level);
        ClipboardItem.tick(level);
    }

    @SubscribeEvent
    static void chunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) Factories.of(level).chunkLoaded(chunk);
    }

    @SubscribeEvent
    static void chunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) Factories.of(level).chunkUnloaded(event.getChunk().getPos());
    }

    @SubscribeEvent
    static void levelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) Factories.forget(level);
    }

    @SubscribeEvent
    static void tags(TagsUpdatedEvent event) {
        Sealing.reset();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void explosionBefore(ExplosionEvent.Detonate event) {
        Meltdowns.before(event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void explosionAfter(ExplosionEvent.Detonate event) {
        Meltdowns.after(event);
    }

    @SubscribeEvent
    static void commands(RegisterCommandsEvent event) {
        Commands.register(event.getDispatcher());
    }

    @SubscribeEvent
    static void playerLeft(PlayerEvent.PlayerLoggedOutEvent event) {
        ClipboardItem.forget(event.getEntity());
    }
}
