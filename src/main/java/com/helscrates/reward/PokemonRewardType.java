package com.helscrates.reward;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.helscrates.api.RewardType;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.PokemonBuilder;
import com.pixelmonmod.pixelmon.api.pokemon.ability.Ability;
import com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies;
import com.pixelmonmod.pixelmon.api.pokemon.species.Species;
import com.pixelmonmod.pixelmon.api.pokemon.species.Stats;
import com.pixelmonmod.pixelmon.api.pokemon.species.abilities.Abilities;
import com.pixelmonmod.pixelmon.api.storage.StorageProxy;
import com.pixelmonmod.pixelmon.battles.attacks.Attack;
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
    private final String customName;
    private final JsonObject extraData;

    public PokemonRewardType(JsonObject json) {
        this.species = json.has("species") ? json.get("species").getAsString() : "pikachu";
        this.level = json.has("level") ? json.get("level").getAsInt() : 5;
        this.weight = json.has("weight") ? json.get("weight").getAsInt() : 1;
        this.guaranteed = json.has("guaranteed") && json.get("guaranteed").getAsBoolean();
        this.customName = json.has("display_name") ? json.get("display_name").getAsString() : null;
        this.extraData = json.has("data") ? json.getAsJsonObject("data") : new JsonObject();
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

        // Nickname (lenient)
        if (customName != null && !customName.isBlank()) {
            try { builder.nickname(customName); } catch (Exception ignored) {}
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

        // ✅ Ability (lenient + actually sticks): use ability SLOT, not RegistryValue.of(...)
        // PokemonBuilder#abilitySlot overrides the initialize algorithm. :contentReference[oaicite:2]{index=2}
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

        player.sendSystemMessage(Component.literal("You received " + getDisplayText() + "!"));
    }

    @Override
    public String getDisplayText() {
        String shinyText = (extraData.has("shiny") && extraData.get("shiny").isJsonPrimitive() && extraData.get("shiny").getAsBoolean())
                ? "Shiny " : "";
        return shinyText + species + " (Lv. " + level + ")";
    }

    @Override public int getWeight() { return weight; }
    @Override public boolean isGuaranteed() { return guaranteed; }

    private static void tryApplyAbilityBySlotLenient(PokemonBuilder builder, String speciesName, String abilityRaw) {
        // Lookup species from registry. :contentReference[oaicite:3]{index=3}
        Species sp;
        try {
            sp = PixelmonSpecies.fromName(speciesName).getValue().orElse(null);
        } catch (Exception e) {
            sp = null;
        }
        if (sp == null) return;

        // Use the first/default form’s ability table. Stats#getAbilities exists on modern API. :contentReference[oaicite:4]{index=4}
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

        // Normal abilities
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

        // Hidden ability (usually only one, slot index doesn’t matter much; we set slot=0 + usesHiddenAbility=true)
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
        // lenient: if not found, do nothing
    }

    private static String normalizeSpecies(String raw) {
        if (raw == null) return "pikachu";
        return raw.trim().toLowerCase();
    }

    private static String normalizeAbilityName(String raw) {
        // "Lightning Rod" / "lightning_rod" / "lightningrod" -> "lightningrod"
        if (raw == null) return "";
        return raw.trim().toLowerCase().replace(" ", "").replace("_", "").replace("-", "");
    }

    private static String safeString(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.isEmpty() ? null : s;
    }
}
