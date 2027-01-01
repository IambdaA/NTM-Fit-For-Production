package com.momosoftworks.coldsweat.util.entity;

import net.minecraft.world.entity.player.Player;

public abstract class DummyPlayer extends Player {
    protected DummyPlayer() {
        super(null, null, 0F, null);
    }
}
