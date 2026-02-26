package com.helscrates.client;

import com.google.gson.*;
import com.helscrates.api.RewardType;
import com.helscrates.api.RewardTypeRegistry;
import com.helscrates.config.CrateDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public final class ClientCrateData {
    private static final Gson GSON = new GsonBuilder().create();

    private static Map<String, CrateDefinition> crates = new HashMap<>();
    private static int revision = 0;

    // Defaults (match CratePreviewScreen look)
    private static final int DEF_PANEL_BASE     = 0xFF003A70;
    private static final int DEF_PANEL_INNER    = 0xE8003A70;
    private static final int DEF_BORDER_OUTER   = 0x806B9BD1;
    private static final int DEF_BORDER_INNER   = 0x66003A70;
    private static final int DEF_SCANLINE_RGB  = 0x006B9BD1;

    private ClientCrateData() {}

    public static void apply(String allCratesJson) {
        if (allCratesJson == null) return;

        try {
            JsonObject root = GSON.fromJson(allCratesJson, JsonObject.class);
            if (root == null) return;

            Map<String, CrateDefinition> map = new HashMap<>();

            for (String crateId : root.keySet()) {
                JsonElement el = root.get(crateId);
                if (el == null || !el.isJsonObject()) continue;
                map.put(crateId, parseCrateDefinition(crateId, el.getAsJsonObject()));
            }

            crates = new HashMap<>(map);
            revision++;

            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                mc.execute(() -> {
                    if (mc.screen instanceof CratePreviewScreen cps) cps.onCratesUpdated();
                    if (mc.screen instanceof CrateEditScreen ces) ces.onCratesUpdated();
                });
            }
        } catch (Exception e) {
            System.err.println("[HelsCrates] Failed to apply crate sync payload:");
            e.printStackTrace();
        }
    }

    private static CrateDefinition parseCrateDefinition(String crateId, JsonObject json) {
        String displayName = json.has("display_name") ? json.get("display_name").getAsString() : crateId;
        String animationType = json.has("animation_type") ? json.get("animation_type").getAsString() : "spin";

        List<RewardType> rewards = new ArrayList<>();
        if (json.has("rewards") && json.get("rewards").isJsonArray()) {
            JsonArray arr = json.getAsJsonArray("rewards");
            for (int i = 0; i < arr.size(); i++) {
                try {
                    JsonElement el = arr.get(i);
                    if (el == null || !el.isJsonObject()) continue;
                    rewards.add(RewardTypeRegistry.createReward(el.getAsJsonObject()));
                } catch (Exception ignored) {}
            }
        }

        int minRewards = 1;
        int maxRewards = 1;
        if (json.has("reward_count") && json.get("reward_count").isJsonObject()) {
            JsonObject rc = json.getAsJsonObject("reward_count");
            if (rc.has("min")) minRewards = rc.get("min").getAsInt();
            if (rc.has("max")) maxRewards = rc.get("max").getAsInt();
        }

        JsonObject keyItemConfig =
                (json.has("key_item") && json.get("key_item").isJsonObject())
                        ? json.getAsJsonObject("key_item")
                        : new JsonObject();

        JsonObject blockConfig =
                (json.has("block") && json.get("block").isJsonObject())
                        ? json.getAsJsonObject("block")
                        : new JsonObject();

        CrateDefinition def = new CrateDefinition(crateId, displayName, animationType, rewards, minRewards, maxRewards, keyItemConfig, blockConfig);

        // ✅ NEW: Parse gui theme from synced JSON
        if (json.has("gui") && json.get("gui").isJsonObject()) {
            CrateDefinition.GuiTheme theme = parseGuiTheme(json.getAsJsonObject("gui"));
            def.setGuiTheme(theme);
        }

        return def;
    }

    private static CrateDefinition.GuiTheme parseGuiTheme(JsonObject gui) {
        CrateDefinition.GuiTheme t = new CrateDefinition.GuiTheme();

        // texture key variants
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

    /**
     * Accepts:
     * - "0xFF112233", "#FF112233", "FF112233"
     * - "0x112233", "#112233", "112233" (assumes alpha FF)
     * - numeric JSON (int)
     */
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
                    if (s.length() == 6) s = "FF" + s; // assume alpha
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

    public static int getRevision() {
        return revision;
    }

    public static CrateDefinition get(String id) {
        return crates.get(id);
    }

    public static Map<String, CrateDefinition> getAll() {
        return Collections.unmodifiableMap(crates);
    }
}