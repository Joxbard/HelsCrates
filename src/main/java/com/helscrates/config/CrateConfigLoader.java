package com.helscrates.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.helscrates.HelsCrates;
import com.helscrates.api.RewardType;
import com.helscrates.api.RewardTypeRegistry;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public class CrateConfigLoader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Map<String, CrateDefinition> crateDefinitions = new HashMap<>();
    private static Path configPath;
    
    public static Map<String, CrateDefinition> loadCrateDefinitions() {
        Map<String, CrateDefinition> definitions = new HashMap<>();
        
        try {
            Path configDir = Paths.get("config", "helscrates");
            if (!Files.exists(configDir)) {
                Files.createDirectories(configDir);
            }
            
            configPath = configDir;
            
            Path cratesDir = configDir.resolve("crates");
            if (!Files.exists(cratesDir)) {
                Files.createDirectories(cratesDir);
                createDefaultCrateConfig(cratesDir);
            }
            
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(cratesDir, "*.json")) {
                for (Path file : stream) {
                    try {
                        String content = Files.readString(file);
                        JsonObject json = GSON.fromJson(content, JsonObject.class);
                        String crateId = file.getFileName().toString().replace(".json", "");
                        CrateDefinition definition = parseCrateDefinition(crateId, json);
                        definitions.put(crateId, definition);
                        LOGGER.info("Loaded crate definition: {}", crateId);
                    } catch (Exception e) {
                        LOGGER.error("Failed to load crate config: {}", file, e);
                    }
                }
            }
            
            if (definitions.isEmpty()) {
                LOGGER.warn("No crate definitions found, creating default crate");
                createDefaultCrateConfig(cratesDir);
                return loadCrateDefinitions();
            }
            
        } catch (Exception e) {
            LOGGER.error("Failed to load crate definitions", e);
        }
        
        crateDefinitions = definitions;
        return definitions;
    }
    
    public static void hotReload() {
        LOGGER.info("Hot reloading crate configurations...");
        loadCrateDefinitions();
    }
    
    private static void createDefaultCrateConfig(Path cratesDir) {
        String defaultConfig = """
{
  "display_name": "Common Crate",
  "animation_type": "spin",
  "key_item": {
    "custom_name": "Common Crate Key",
    "glow": true
  },
  "block": {
    "texture": "minecraft:block/chest",
    "light_level": 7
  },
  "rewards": [
    {
      "type": "item",
      "id": "minecraft:diamond",
      "count": 1,
      "weight": 50,
      "display_name": {"text":"Shiny Diamond","color":"aqua"}
    },
    {
      "type": "item",
      "id": "minecraft:gold_ingot",
      "count": 16,
      "weight": 100
    },
    {
      "type": "item",
      "id": "minecraft:iron_ingot",
      "count": 32,
      "weight": 150
    },
    {
      "type": "item",
      "id": "pixelmon:poke_ball",
      "count": 10,
      "weight": 80
    },
    {
      "type": "item",
      "id": "pixelmon:rare_candy",
      "count": 5,
      "weight": 30
    },
    {
      "type": "item",
      "id": "pixelmon:poke_ball[pixelmon:poke_ball=master_ball]",
      "count": 1,
      "weight": 150,
      "display_name": {"text":"Legendary Master Ball","color":"gold","bold":true}
    },
    {
      "type": "pokemon",
      "species": "Pikachu",
      "level": 5,
      "weight": 40,
      "data": {
        "shiny": false
      }
    },
    {
     "type": "pokemon",
      "species": "pikachu",
      "level": 25,
      "weight": 150,
      "data": {
        "palette": "christmas",
        "shiny": false,
        "ability": "lightningrod",
        "moves": ["Thunderbolt", "Volt Tackle", "Iron Tail", "Quick Attack"],
        "held_item": "minecraft:lightning_rod"
      }
    },
    {
      "type": "pokemon",
      "species": "Eevee",
      "level": 10,
      "weight": 15,
      "data": {
        "shiny": true
      }
    },
    {
      "type": "pokemon",
      "species": "Mewtwo",
      "level": 70,
      "weight": 2,
      "data": {
        "shiny": true
      }
    },
    {
      "type": "command",
      "command": "give %player% minecraft:diamond 5",
      "display": "5 Bonus Diamonds",
      "weight": 20
    },
    {
      "type": "command",
      "command": "experience add %player% 100 points",
      "display": "100 XP Points",
      "weight": 40
    }
  ],
  "reward_count": {
    "min": 1,
    "max": 3
  },
  "guaranteed_rewards": []
}
""";
        try {
            Files.writeString(cratesDir.resolve("common.json"), defaultConfig);
            LOGGER.info("Created default crate config: common.json");
        } catch (Exception e) {
            LOGGER.error("Failed to create default crate config", e);
        }
    }
    
    private static CrateDefinition parseCrateDefinition(String crateId, JsonObject json) {
        String displayName = json.has("display_name") ? json.get("display_name").getAsString() : crateId;
        String animationType = json.has("animation_type") ? json.get("animation_type").getAsString() : "spin";
        
        List<RewardType> rewards = new ArrayList<>();
        if (json.has("rewards")) {
            JsonArray rewardsArray = json.getAsJsonArray("rewards");
            for (int i = 0; i < rewardsArray.size(); i++) {
                try {
                    JsonObject rewardJson = rewardsArray.get(i).getAsJsonObject();
                    RewardType reward = RewardTypeRegistry.createReward(rewardJson);
                    rewards.add(reward);
                } catch (Exception e) {
                    LOGGER.warn("Failed to parse reward at index {} in crate {}", i, crateId, e);
                }
            }
        }
        
        int minRewards = 1;
        int maxRewards = 1;
        if (json.has("reward_count")) {
            JsonObject rewardCount = json.getAsJsonObject("reward_count");
            minRewards = rewardCount.has("min") ? rewardCount.get("min").getAsInt() : 1;
            maxRewards = rewardCount.has("max") ? rewardCount.get("max").getAsInt() : 1;
        }
        
        JsonObject keyItem = json.has("key_item") ? json.getAsJsonObject("key_item") : new JsonObject();
        JsonObject blockConfig = json.has("block") ? json.getAsJsonObject("block") : new JsonObject();
        
        return new CrateDefinition(crateId, displayName, animationType, rewards, minRewards, maxRewards, keyItem, blockConfig);
    }
    
    public static CrateDefinition getCrateDefinition(String crateId) {
        return crateDefinitions.get(crateId);
    }
    
    public static Map<String, CrateDefinition> getAllCrateDefinitions() {
        return new HashMap<>(crateDefinitions);
    }
    
    public static Path getConfigPath() {
        return configPath;
    }
}
