package com.helscrates.api;

import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;

public class RewardTypeRegistry {
    private static final Map<String, RewardTypeFactory> REWARD_TYPES = new HashMap<>();
    
    public interface RewardTypeFactory {
        RewardType create(JsonObject json);
    }
    
    public static void register(String typeId, RewardTypeFactory factory) {
        REWARD_TYPES.put(typeId.toLowerCase(), factory);
    }
    
    public static RewardType createReward(JsonObject json) {
        String type = json.has("type") ? json.get("type").getAsString().toLowerCase() : "item";
        RewardTypeFactory factory = REWARD_TYPES.get(type);
        if (factory == null) {
            throw new IllegalArgumentException("Unknown reward type: " + type);
        }
        return factory.create(json);
    }
    
    public static boolean hasType(String typeId) {
        return REWARD_TYPES.containsKey(typeId.toLowerCase());
    }
    
    public static void registerDefaultRewardTypes() {
        registerDefaultRewardTypes(null);
    }
    
    public static void registerDefaultRewardTypes(RewardTypeFactory itemFactory) {
        if (!hasType("item")) {
            register("item", com.helscrates.reward.ItemRewardType::new);
        }
        if (!hasType("command")) {
            register("command", com.helscrates.reward.CommandRewardType::new);
        }
        if (ModList.get().isLoaded("pixelmon")) {
            if (!hasType("pokemon")) {
                register("pokemon", com.helscrates.reward.PokemonRewardType::new);
            }
        } else {
            if (!hasType("pokemon")) {
                register("pokemon", com.helscrates.reward.PokemonRewardType::new);
            }
        }
    }
}
