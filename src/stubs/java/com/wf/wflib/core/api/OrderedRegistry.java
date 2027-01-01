package com.wf.wflib.core.api;

import net.minecraft.resources.ResourceLocation;

public final class OrderedRegistry<V> {
    public synchronized V register(ResourceLocation id, int order, V value) {
        return value;
    }
}
