package dev.ntmbrutal.fitforproduction.client;

import dev.ntmbrutal.fitforproduction.FitForProduction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** The settings screen, reached from the mod list. */
@Mod(value = FitForProduction.ID, dist = Dist.CLIENT)
public final class ClientSetup {
    public ClientSetup(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
