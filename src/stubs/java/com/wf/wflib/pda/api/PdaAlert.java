package com.wf.wflib.pda.api;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class PdaAlert {
    public enum Tier {
        INFO, WARNING, CRITICAL
    }

    public static void send(ServerPlayer player, Component message, Tier tier) {}
}
