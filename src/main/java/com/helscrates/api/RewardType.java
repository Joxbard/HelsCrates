package com.helscrates.api;

import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;

public interface RewardType {
    void grant(ServerPlayer player);
    String getDisplayText();
    int getWeight();
    boolean isGuaranteed();
}
