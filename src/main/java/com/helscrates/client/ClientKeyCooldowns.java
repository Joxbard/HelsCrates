package com.helscrates.client;

import com.helscrates.network.KeyCooldownSyncPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientKeyCooldowns {
    private static final Map<ResourceLocation, Integer> REMAINING = new ConcurrentHashMap<>();

    private ClientKeyCooldowns() {}

    public static void onSync(KeyCooldownSyncPayload payload) {
        REMAINING.put(payload.itemId(), Math.max(0, payload.remainingTicks()));
    }

    public static int getRemainingTicks(ResourceLocation itemId) {
        return REMAINING.getOrDefault(itemId, 0);
    }

    public static void tickClient() {
        REMAINING.replaceAll((k, v) -> Math.max(0, v - 1));
        REMAINING.entrySet().removeIf(e -> e.getValue() <= 0);
    }
}