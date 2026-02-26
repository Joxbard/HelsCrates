package com.helscrates.config;

import com.google.gson.*;
import com.helscrates.api.RewardType;
import com.helscrates.api.RewardTypeRegistry;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

public class CrateConfigLoader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Map<String, CrateDefinition> crateDefinitions = new HashMap<>();
    private static Path configPath;

    // Defaults = your screen defaults (match CratePreviewScreen style)
    private static final int DEF_PANEL_BASE     = 0xFF003A70;
    private static final int DEF_PANEL_INNER    = 0xE8003A70;
    private static final int DEF_BORDER_OUTER   = 0x806B9BD1;
    private static final int DEF_BORDER_INNER   = 0x66003A70;
    private static final int DEF_SCANLINE_RGB   = 0x006B9BD1; // RGB-only

    // ✅ ID sanitizing (match HelsCrates)
    private static final Pattern NON_ID = Pattern.compile("[^a-z0-9_./-]");

    private static String sanitizeBaseId(String raw) {
        if (raw == null) return "default";

        String s = raw.toLowerCase(Locale.ROOT).trim();
        s = s.replace(' ', '_');
        s = NON_ID.matcher(s).replaceAll("_");
        s = s.replaceAll("_+", "_");
        s = s.replaceAll("^_+|_+$", "");
        if (s.isEmpty()) s = "default";

        if (s.endsWith("_crate")) s = s.substring(0, s.length() - "_crate".length());
        if (s.endsWith("_key")) s = s.substring(0, s.length() - "_key".length());

        return s.isEmpty() ? "default" : s;
    }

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
                        String rawId = file.getFileName().toString().replace(".json", "");
                        String baseId = sanitizeBaseId(rawId);

                        String content = Files.readString(file);
                        JsonObject json = GSON.fromJson(content, JsonObject.class);
                        if (json == null) {
                            LOGGER.warn("Crate file {} parsed to null JSON, skipping", file);
                            continue;
                        }

                        // ✅ IMPORTANT: parse using the sanitized id (server uses this id)
                        CrateDefinition definition = parseCrateDefinition(baseId, json);

                        // ✅ Store by sanitized id (so CrateDefinitions.get(crateId) works)
                        if (definitions.containsKey(baseId)) {
                            LOGGER.warn("Duplicate crate id after sanitizing: '{}' (file {}). Overwriting.", baseId, file);
                        }
                        definitions.put(baseId, definition);

                        LOGGER.info("Loaded crate definition: raw='{}' -> id='{}'", rawId, baseId);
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

    /** Keep for legacy callers, but it just reloads the in-memory map. */
    public static Map<String, CrateDefinition> hotReload() {
        LOGGER.info("Hot reloading crate configurations...");
        return loadCrateDefinitions();
    }

    // ---------------------------------------------------------
    // Default configs (unchanged)
    // ---------------------------------------------------------
    private static void createDefaultCrateConfig(Path cratesDir) {
        writeCrateConfig(cratesDir, "poke", """
{
  "display_name": "Poke Crate",
  "animation_type": "spin",
  "key_item": {
    "custom_name": "Poke Crate Key",
    "glow": true,
    "description": "Opens only the most Basic crate.",
    "rarity": "common",
    "cooldown_seconds": 7.5
  },
  "block": {
    "light_level": 5
  },
  "gui": {
    "backgroundTexture": "helscrates:textures/gui/backgrounds/poke.png",
    "useScanlines": true,
    "panelBaseColor": "0xFFB71C1C",
    "panelInnerColor": "0xE8FFFFFF",
    "borderOuterColor": "0x80D32F2F",
    "borderInnerColor": "0x66000000",
    "scanlineColor": "0xD32F2F"
  },
  "rewards": [
    {"type": "item", "id": "pixelmon:poke_ball", "count": 12, "weight": 140},
    {"type": "item", "id": "pixelmon:poke_ball[pixelmon:poke_ball=great_ball]", "count": 4, "display_name": "Great Ball", "weight": 90},
    {"type": "item", "id": "minecraft:iron_ingot", "count": 24, "weight": 110},
    {"type": "item", "id": "pixelmon:rare_candy", "count": 2, "weight": 55},
    {"type": "pokemon", "species": "Pidgey", "level": 8, "weight": 35},
    {"type": "pokemon", "species": "Bulbasaur", "level": 10, "weight": 18},
    {"type": "command", "command": "experience add %player% 50 points", "display": "50 XP", "weight": 70},
    {
      "type": "pokemon",
      "species": "charizard",
      "level": 50,
      "weight": 150,
      "guaranteed": false,
      "display_name": "Inferno King",
      "data": {
        "shiny": false,
        "palette": "zombie",
        "ability": "Blaze",
        "held_item": "minecraft:nether_star",
        "moves": ["Flamethrower","Air Slash","Dragon Claw","Roost"]
      }
    }
  ],
  "reward_count": {"min": 1, "max": 2},
  "guaranteed_rewards": []
}
""");

        writeCrateConfig(cratesDir, "great", """
{
  "display_name": "Great Crate",
  "animation_type": "spin",
  "key_item": {
    "custom_name": "Great Crate Key",
    "glow": true,
    "rarity": "uncommon",
    "description": "Opens only the Great crate.",
    "cooldown_seconds": 7.5
  },
  "block": {
    "light_level": 7
  },
  "gui": {
    "backgroundTexture": "helscrates:textures/gui/backgrounds/great.png",
    "useScanlines": true,
    "panelBaseColor": "0xFF0D47A1",
    "panelInnerColor": "0xE81565C0",
    "borderOuterColor": "0x8042A5F5",
    "borderInnerColor": "0x66000000",
    "scanlineColor": "0x1565C0"
  },
  "rewards": [
    {"type": "item", "id": "pixelmon:poke_ball[pixelmon:poke_ball=great_ball]", "count": 8, "display_name": "Great Ball", "weight": 120},
    {"type": "item", "id": "pixelmon:poke_ball[pixelmon:poke_ball=ultra_ball]", "count": 3, "display_name": "Ultra Ball", "weight": 75},
    {"type": "item", "id": "minecraft:gold_ingot", "count": 18, "weight": 85},
    {"type": "item", "id": "pixelmon:rare_candy", "count": 4, "weight": 65},
    {"type": "pokemon", "species": "Eevee", "level": 18, "weight": 28},
    {"type": "pokemon", "species": "Dratini", "level": 20, "weight": 10},
    {"type": "command", "command": "give %player% minecraft:emerald 6", "display": "6 Emeralds", "weight": 60}
  ],
  "reward_count": {"min": 1, "max": 3},
  "guaranteed_rewards": []
}
""");

        writeCrateConfig(cratesDir, "ultra", """
{
  "display_name": "Ultra Crate",
  "animation_type": "pulse",
  "key_item": {
    "custom_name": "Ultra Crate Key",
    "glow": true,
    "rarity": "rare",
    "description": "Opens only the Ultra crate.",
    "cooldown_seconds": 7.5
  },
  "block": {
    "light_level": 10
  },
  "gui": {
    "backgroundTexture": "helscrates:textures/gui/backgrounds/ultra.png",
    "useScanlines": true,
    "panelBaseColor": "0xFF1C1C1C",
    "panelInnerColor": "0xE8333333",
    "borderOuterColor": "0x80FFD600",
    "borderInnerColor": "0x66000000",
    "scanlineColor": "0xFFD600"
  },
  "rewards": [
    {"type": "item", "id": "pixelmon:poke_ball[pixelmon:poke_ball=ultra_ball]", "count": 10, "display_name": "Ultra Ball", "weight": 110},
    {"type": "item", "id": "pixelmon:poke_ball[pixelmon:poke_ball=master_ball]", "count": 1, "display_name": "Master Ball", "weight": 12},
    {"type": "item", "id": "minecraft:netherite_scrap", "count": 2, "weight": 35},
    {"type": "item", "id": "pixelmon:rare_candy", "count": 8, "weight": 75},
    {"type": "pokemon", "species": "Gible", "level": 28, "weight": 30},
    {"type": "pokemon", "species": "Lucario", "level": 32, "weight": 16},
    {"type": "command", "command": "experience add %player% 250 points", "display": "250 XP", "weight": 55}
  ],
  "reward_count": {"min": 2, "max": 3},
  "guaranteed_rewards": []
}
""");

        writeCrateConfig(cratesDir, "master", """
{
  "display_name": "Master Crate",
  "animation_type": "pulse",
  "key_item": {
    "custom_name": "Master Crate Key",
    "glow": true,
    "rarity": "epic",
    "description": "Opens only the Most Powerful crate.",
    "cooldown_seconds": 7.5
  },
  "block": {
    "light_level": 12
  },
  "gui": {
    "backgroundTexture": "helscrates:textures/gui/backgrounds/master.png",
    "useScanlines": true,
    "panelBaseColor": "0xFF4A148C",
    "panelInnerColor": "0xE87B1FA2",
    "borderOuterColor": "0x80F48FB1",
    "borderInnerColor": "0x66FFFFFF",
    "scanlineColor": "0xCE93D8"
  },
  "rewards": [
    {
      "type": "item",
      "id": "pixelmon:poke_ball[pixelmon:poke_ball=master_ball]",
      "count": 2,
      "display_name": {
        "text": "Twin Master Balls",
        "color": "light_purple",
        "bold": true
      },
      "weight": 35
    },
    {"type": "item", "id": "pixelmon:rare_candy", "count": 12, "weight": 65},
    {"type": "item", "id": "minecraft:nether_star", "count": 1, "weight": 18},
    {"type": "pokemon", "species": "Mewtwo", "level": 70, "weight": 6, "data": {"shiny": true}},
    {"type": "pokemon", "species": "Rayquaza", "level": 65, "weight": 4},
    {"type": "command", "command": "give %player% minecraft:totem_of_undying 1", "display": "Totem of Undying", "weight": 40},
    {"type": "command", "command": "experience add %player% 500 points", "display": "500 XP", "weight": 50}
  ],
  "reward_count": {"min": 2, "max": 4},
  "guaranteed_rewards": []
}
""");
    }

    private static void writeCrateConfig(Path cratesDir, String fileName, String jsonContent) {
        Path output = cratesDir.resolve(fileName + ".json");
        if (Files.exists(output)) return;

        try {
            Files.writeString(output, jsonContent);
            LOGGER.info("Created default crate config: {}", output.getFileName());
        } catch (Exception e) {
            LOGGER.error("Failed to create default crate config {}", output.getFileName(), e);
        }
    }

    // ✅ UPDATED: now parses guaranteed_rewards and passes it into CrateDefinition
    private static CrateDefinition parseCrateDefinition(String crateId, JsonObject json) {
        String displayName = json.has("display_name") ? json.get("display_name").getAsString() : crateId;
        String animationType = json.has("animation_type") ? json.get("animation_type").getAsString() : "spin";

        List<RewardType> rewards = new ArrayList<>();
        if (json.has("rewards") && json.get("rewards").isJsonArray()) {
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

        // ✅ NEW: guaranteed_rewards array
        List<RewardType> guaranteedRewards = new ArrayList<>();
        if (json.has("guaranteed_rewards") && json.get("guaranteed_rewards").isJsonArray()) {
            JsonArray guaranteedArray = json.getAsJsonArray("guaranteed_rewards");
            for (int i = 0; i < guaranteedArray.size(); i++) {
                try {
                    JsonObject rewardJson = guaranteedArray.get(i).getAsJsonObject();
                    RewardType reward = RewardTypeRegistry.createReward(rewardJson);
                    guaranteedRewards.add(reward);
                } catch (Exception e) {
                    LOGGER.warn("Failed to parse guaranteed reward at index {} in crate {}", i, crateId, e);
                }
            }
        }

        int minRewards = 1;
        int maxRewards = 1;
        if (json.has("reward_count") && json.get("reward_count").isJsonObject()) {
            JsonObject rewardCount = json.getAsJsonObject("reward_count");
            minRewards = rewardCount.has("min") ? rewardCount.get("min").getAsInt() : 1;
            maxRewards = rewardCount.has("max") ? rewardCount.get("max").getAsInt() : 1;
        }

        JsonObject keyItem = (json.has("key_item") && json.get("key_item").isJsonObject())
                ? json.getAsJsonObject("key_item")
                : new JsonObject();

        JsonObject blockConfig = (json.has("block") && json.get("block").isJsonObject())
                ? json.getAsJsonObject("block")
                : new JsonObject();

        CrateDefinition def = new CrateDefinition(
                crateId,
                displayName,
                animationType,
                rewards,
                guaranteedRewards,
                minRewards,
                maxRewards,
                keyItem,
                blockConfig
        );

        if (json.has("gui") && json.get("gui").isJsonObject()) {
            CrateDefinition.GuiTheme theme = parseGuiTheme(json.getAsJsonObject("gui"), crateId);
            def.setGuiTheme(theme);
        }

        return def;
    }

    private static CrateDefinition.GuiTheme parseGuiTheme(JsonObject gui, String crateId) {
        CrateDefinition.GuiTheme t = new CrateDefinition.GuiTheme();

        ResourceLocation bg = parseResourceLocation(gui, "backgroundTexture");
        if (bg == null) bg = parseResourceLocation(gui, "background_texture");
        t.backgroundTexture = bg;

        t.useScanlines = getBool(gui, "useScanlines", true);

        t.panelBaseColor   = parseColor(gui, "panelBaseColor", DEF_PANEL_BASE);
        t.panelInnerColor  = parseColor(gui, "panelInnerColor", DEF_PANEL_INNER);
        t.borderOuterColor = parseColor(gui, "borderOuterColor", DEF_BORDER_OUTER);
        t.borderInnerColor = parseColor(gui, "borderInnerColor", DEF_BORDER_INNER);

        int scan = parseColor(gui, "scanlineColor", DEF_SCANLINE_RGB);
        t.scanlineRgb = (scan & 0x00FFFFFF);

        if (t.backgroundTexture == null && (gui.has("backgroundTexture") || gui.has("background_texture"))) {
            LOGGER.warn("Crate {} gui.backgroundTexture could not be parsed: {}", crateId,
                    gui.has("backgroundTexture") ? gui.get("backgroundTexture") : gui.get("background_texture"));
        }

        return t;
    }

    private static boolean getBool(JsonObject obj, String key, boolean fallback) {
        if (obj == null || !obj.has(key)) return fallback;
        try {
            return obj.get(key).getAsBoolean();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static int parseColor(JsonObject obj, String key, int fallback) {
        if (obj == null || !obj.has(key)) return fallback;

        try {
            JsonElement el = obj.get(key);
            if (el == null || el.isJsonNull()) return fallback;

            if (el.isJsonPrimitive()) {
                JsonPrimitive p = el.getAsJsonPrimitive();

                if (p.isNumber()) return p.getAsInt();

                if (p.isString()) {
                    String s = p.getAsString().trim().replace("#", "");
                    if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
                    if (s.length() == 6) s = "FF" + s;

                    long v = Long.parseLong(s, 16);
                    return (int) v;
                }
            }
        } catch (Exception ignored) {}

        return fallback;
    }

    private static ResourceLocation parseResourceLocation(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return null;
        try {
            JsonElement el = obj.get(key);
            if (el == null || el.isJsonNull()) return null;
            String s = el.getAsString().trim();
            if (s.isEmpty()) return null;
            return ResourceLocation.parse(s);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static CrateDefinition getCrateDefinition(String crateId) {
        // crateId should be the SANITIZED base id now
        return crateDefinitions.get(crateId);
    }

    public static Map<String, CrateDefinition> getAllCrateDefinitions() {
        return new HashMap<>(crateDefinitions);
    }

    public static Path getConfigPath() {
        return configPath;
    }
}