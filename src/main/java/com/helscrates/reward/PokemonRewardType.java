package com.helscrates.reward;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.helscrates.api.RewardType;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.PokemonBuilder;
import com.pixelmonmod.pixelmon.api.pokemon.ability.Ability;
import com.pixelmonmod.pixelmon.api.pokemon.species.Species;
import com.pixelmonmod.pixelmon.api.pokemon.species.Stats;
import com.pixelmonmod.pixelmon.api.pokemon.species.abilities.Abilities;
import com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies;
import com.pixelmonmod.pixelmon.api.storage.StorageProxy;
import com.pixelmonmod.pixelmon.battles.attacks.Attack;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

public class PokemonRewardType implements RewardType {

    private final String species;
    private final int level;
    private final int weight;
    private final boolean guaranteed;

    // ✅ store display_name safely as JSON element (string OR component JSON)
    private final JsonElement displayNameEl;

    private final JsonObject extraData;

    public PokemonRewardType(JsonObject json) {
        this.species = json.has("species") ? json.get("species").getAsString() : "pikachu";
        this.level = json.has("level") ? json.get("level").getAsInt() : 5;
        this.weight = json.has("weight") ? json.get("weight").getAsInt() : 1;
        this.guaranteed = json.has("guaranteed") && json.get("guaranteed").getAsBoolean();

        this.displayNameEl = json.has("display_name") ? json.get("display_name") : null;
        this.extraData = json.has("data") && json.get("data").isJsonObject() ? json.getAsJsonObject("data") : new JsonObject();
    }

    @Override
    public void grant(ServerPlayer player) {
        if (!ModList.get().isLoaded("pixelmon")) {
            player.sendSystemMessage(Component.literal("Pixelmon is not installed."));
            return;
        }

        try {
            spawnPokemon(player);
        } catch (Exception e) {
            e.printStackTrace();
            player.sendSystemMessage(Component.literal("Failed to give Pokémon: " + e.getMessage()));
        }
    }

    private void spawnPokemon(ServerPlayer player) {
        PokemonBuilder builder = PokemonBuilder.builder()
                .species(normalizeSpecies(species))
                .level(level);

        // Palette (lenient)
        if (extraData.has("palette") && extraData.get("palette").isJsonPrimitive()) {
            String palette = safeString(extraData.get("palette").getAsString());
            if (palette != null) {
                try { builder.palette(palette); } catch (Exception ignored) {}
            }
        }

        // Shiny (lenient)
        if (extraData.has("shiny")) {
            try {
                if (extraData.get("shiny").getAsBoolean()) builder.shiny(true);
            } catch (Exception ignored) {}
        }

        // ✅ Nickname: resolve display_name properly (string OR JSON component)
        String nick = resolveNickname(player.level().registryAccess());
        if (nick != null && !nick.isBlank()) {
            try { builder.nickname(nick); } catch (Exception ignored) {}
        }

        // Held item (lenient + safe parse)
        if (extraData.has("held_item") && extraData.get("held_item").isJsonPrimitive()) {
            String itemIdRaw = safeString(extraData.get("held_item").getAsString());
            if (itemIdRaw != null) {
                try {
                    ResourceLocation rl = ResourceLocation.tryParse(itemIdRaw);
                    if (rl != null) {
                        Item item = BuiltInRegistries.ITEM.get(rl);
                        if (item != Items.AIR) builder.heldItem(new ItemStack(item));
                    }
                } catch (Exception ignored) {}
            }
        }

        // Ability (lenient)
        if (extraData.has("ability") && extraData.get("ability").isJsonPrimitive()) {
            String abilityRaw = safeString(extraData.get("ability").getAsString());
            if (abilityRaw != null) {
                tryApplyAbilityBySlotLenient(builder, normalizeSpecies(species), abilityRaw);
            }
        }

        // Moves (lenient)
        if (extraData.has("moves") && extraData.get("moves").isJsonArray()) {
            JsonArray arr = extraData.getAsJsonArray("moves");
            int slot = 0;

            for (JsonElement el : arr) {
                if (slot >= 4) break;
                if (!el.isJsonPrimitive()) continue;

                String moveRaw = safeString(el.getAsString());
                if (moveRaw == null) continue;

                try {
                    builder.move(slot, new Attack(moveRaw));
                    slot++;
                } catch (Exception ignored) {}
            }
        }

        Pokemon pokemon = builder.build();

        try {
            StorageProxy.getPartyNow(player).add(pokemon);
        } catch (Exception e) {
            player.sendSystemMessage(Component.literal("Your party might be full — couldn't add the Pokémon."));
            return;
        }

        // ✅ show nickname in the receive message too
        player.sendSystemMessage(Component.literal("You received " + getDisplayText(player.level().registryAccess()) + "!"));
    }

    // ----------------------------
    // ✅ PREVIEW HELPERS
    // ----------------------------

    /** Used by CratePreviewScreen for shiny “pop”. */
    public boolean isShiny() {
        return extraData.has("shiny")
                && extraData.get("shiny").isJsonPrimitive()
                && safeBool(extraData.get("shiny"));
    }

    /**
     * ✅ Returns the Pixelmon sprite texture location for this reward.
     * CratePreviewScreen will blit() this texture directly.
     *
     * Note: Keep this method free of net.minecraft.client.* references
     * to avoid dedicated-server classloading issues.
     */
    public ResourceLocation getSpriteLocation() {
        if (!ModList.get().isLoaded("pixelmon")) return null;

        try {
            PokemonBuilder builder = PokemonBuilder.builder()
                    .species(normalizeSpecies(species))
                    .level(Math.max(1, level));

            // Palette (lenient)
            if (extraData.has("palette") && extraData.get("palette").isJsonPrimitive()) {
                String palette = safeString(extraData.get("palette").getAsString());
                if (palette != null) {
                    try { builder.palette(palette); } catch (Exception ignored) {}
                }
            }

            // Shiny (lenient)
            if (isShiny()) {
                try { builder.shiny(true); } catch (Exception ignored) {}
            }

            Pokemon p = builder.build();
            return p.getSprite();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Fallback icon as ItemStack (still used if sprite fails).
     */
    public ItemStack getIconStack() {
        if (!ModList.get().isLoaded("pixelmon")) {
            return new ItemStack(Items.NAME_TAG);
        }

        ItemStack s = tryItem("pixelmon:poke_ball");
        if (!s.isEmpty()) return s;

        return new ItemStack(Items.NAME_TAG);
    }

    private static ItemStack tryItem(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return ItemStack.EMPTY;

        Item item = BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR) return ItemStack.EMPTY;

        return new ItemStack(item, 1);
    }

    // ----------------------------
    // RewardType impl
    // ----------------------------

    /**
     * Used by GUI list. If you want nickname displayed in the preview list, this MUST use display_name.
     */
    @Override
    public String getDisplayText() {
        // We don't have RegistryAccess here (interface signature), so do best-effort.
        // This still supports plain-string display_name reliably.
        String nick = resolveNickname(RegistryAccess.EMPTY);
        return formatDisplayText(nick);
    }

    /**
     * ✅ Server-side accurate version (preferred for messages / anything with registry access).
     */
    public String getDisplayText(RegistryAccess access) {
        String nick = resolveNickname(access);
        return formatDisplayText(nick);
    }

    private String formatDisplayText(String nick) {
        String shinyText = isShiny() ? "Shiny " : "";

        if (nick != null && !nick.isBlank()) {
            // Nickname first (what you asked for)
            return shinyText + nick + " (Lv. " + level + ")";
        }

        // Fallback: species id prettified
        return shinyText + prettySpeciesName(species) + " (Lv. " + level + ")";
    }

    @Override public int getWeight() { return weight; }
    @Override public boolean isGuaranteed() { return guaranteed; }

    // ----------------------------
    // ✅ display_name parsing
    // ----------------------------

    /**
     * Supports:
     *  - "display_name": "Sparky"
     *  - "display_name": {"text":"Sparky","color":"gold"}
     *  - "display_name": [{"text":"Spark"},{"text":"y"}]
     */
    private String resolveNickname(RegistryAccess access) {
        if (displayNameEl == null) return null;

        try {
            if (displayNameEl.isJsonObject() || displayNameEl.isJsonArray()) {
                Component c = Component.Serializer.fromJson(displayNameEl, access);
                if (c != null) {
                    String s = c.getString();
                    return (s == null || s.isBlank()) ? null : s;
                }
                return null;
            }

            // primitive
            String raw = displayNameEl.getAsString();
            raw = safeString(raw);
            if (raw == null) return null;

            // If someone put a JSON string, try parsing it too
            try {
                Component c = Component.Serializer.fromJson(raw, access);
                if (c != null) {
                    String s = c.getString();
                    return (s == null || s.isBlank()) ? raw : s;
                }
            } catch (Exception ignored) {}

            return raw;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String prettySpeciesName(String raw) {
        if (raw == null) return "Pikachu";
        raw = raw.trim();
        if (raw.isEmpty()) return "Pikachu";

        // "mr_mime" -> "Mr Mime", "pikachu" -> "Pikachu"
        String cleaned = raw.replace(':', ' ').replace('_', ' ').replace('-', ' ').trim();
        String[] parts = cleaned.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1).toLowerCase());
            sb.append(' ');
        }
        String out = sb.toString().trim();
        return out.isEmpty() ? raw : out;
    }

    // ----------------------------
    // Ability helpers
    // ----------------------------

    private static void tryApplyAbilityBySlotLenient(PokemonBuilder builder, String speciesName, String abilityRaw) {
        Species sp;
        try {
            sp = PixelmonSpecies.fromName(speciesName).getValue().orElse(null);
        } catch (Exception e) {
            sp = null;
        }
        if (sp == null) return;

        Stats form;
        try {
            form = sp.getFirstForm();
        } catch (Exception e) {
            form = null;
        }
        if (form == null) return;

        Abilities abilities;
        try {
            abilities = form.getAbilities();
        } catch (Exception e) {
            abilities = null;
        }
        if (abilities == null) return;

        String want = normalizeAbilityName(abilityRaw);

        try {
            Ability[] normal = abilities.getAbilities();
            if (normal != null) {
                for (int i = 0; i < normal.length; i++) {
                    Ability a = normal[i];
                    if (a != null && normalizeAbilityName(a.getName()).equals(want)) {
                        try { builder.abilitySlot(i, false); } catch (Exception ignored) {}
                        return;
                    }
                }
            }
        } catch (Exception ignored) {}

        try {
            Ability[] hidden = abilities.getHiddenAbilities();
            if (hidden != null) {
                for (Ability a : hidden) {
                    if (a != null && normalizeAbilityName(a.getName()).equals(want)) {
                        try { builder.abilitySlot(0, true); } catch (Exception ignored) {}
                        return;
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    // ----------------------------
    // Normalizers / safe
    // ----------------------------

    private static String normalizeSpecies(String raw) {
        if (raw == null) return "pikachu";
        return raw.trim().toLowerCase();
    }

    private static String normalizeAbilityName(String raw) {
        if (raw == null) return "";
        return raw.trim().toLowerCase().replace(" ", "").replace("_", "").replace("-", "");
    }

    private static String safeString(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.isEmpty() ? null : s;
    }

    private static boolean safeBool(JsonElement el) {
        try { return el != null && el.isJsonPrimitive() && el.getAsBoolean(); }
        catch (Exception ignored) { return false; }
    }
}