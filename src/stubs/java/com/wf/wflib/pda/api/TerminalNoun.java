package com.wf.wflib.pda.api;

import com.wf.wflib.core.api.OrderedRegistry;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

public interface TerminalNoun {
    OrderedRegistry<TerminalNoun> NOUNS = new OrderedRegistry<>();

    String plural();
    String singular();
    String none();
    List<? extends Entry> entries(ServerPlayer player);

    interface Entry {
        String name();
        String line(ServerPlayer player);
        String rename(ServerPlayer player, String name);
    }
}
