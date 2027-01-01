package dev.ntmbrutal.fitforproduction;

import com.hbm.api.environment.Environment;
import com.mojang.logging.LogUtils;
import dev.golem.core.hook.Verdict;
import dev.golem.core.world.BlockChanges;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

/** Machines from NTM Continuum work better in a proper building and worse, or dangerously, in a bad one. */
@Mod(FitForProduction.ID)
public final class FitForProduction {

    public static final String ID = "fitforproduction";
    /** Until 0.1.0 the mod was called Proper Factories. Worlds and settings from then carry over. */
    static final String OLD_ID = "properfactories";
    public static final Logger LOG = LogUtils.getLogger();

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredItem<ClipboardItem> CLIPBOARD =
            ITEMS.registerItem("inspectors_clipboard", ClipboardItem::new, new Item.Properties().stacksTo(1));

    public FitForProduction(IEventBus modBus, ModContainer container) {
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath(OLD_ID, "inspectors_clipboard"), id("inspectors_clipboard"));
        ITEMS.register(modBus);
        carryOverSettings();
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(CLIPBOARD);
        });

        // Only a fire that smothered in its own fumes is refused air. Everything else is left to the next listener,
        // which is NTM: Space where it is installed (see the load order in neoforge.mods.toml).
        Environment.BREATHING.register((level, pos, amount) ->
                level instanceof ServerLevel server && Factories.smothered(server, pos) ? Verdict.DENY : Verdict.PASS);
        BlockChanges.onChange(Factories::blockChanged);
        Overlay.register();
        NeoForge.EVENT_BUS.register(Events.class);
        if (ModList.get().isLoaded("cold_sweat")) {
            dev.ntmbrutal.fitforproduction.compat.ColdSweatCompat.register();
        }
        if (ModList.get().isLoaded("wflib")) {
            dev.ntmbrutal.fitforproduction.compat.WflibPdaCompat.register();
        }
    }

    private static void carryOverSettings() {
        Path before = FMLPaths.CONFIGDIR.get().resolve(OLD_ID + "-server.toml"), now = FMLPaths.CONFIGDIR.get().resolve(ID + "-server.toml");
        if (!Files.exists(before) || Files.exists(now)) return;
        try {
            Files.copy(before, now);
            LOG.info("Took over the settings from {}", before.getFileName());
        } catch (IOException e) {
            LOG.warn("Could not take over the settings from {}", before, e);
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    public static net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> blockTag(String path) {
        return net.minecraft.tags.TagKey.create(Registries.BLOCK, id(path));
    }
}
