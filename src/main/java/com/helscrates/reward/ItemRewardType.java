package com.helscrates.reward;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.helscrates.api.RewardType;
import com.mojang.brigadier.StringReader;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

public class ItemRewardType implements RewardType {
    private final String itemId;
    private final int count;
    private final JsonObject components;
    private final int weight;
    private final boolean guaranteed;

    // store JSON safely (don't stringify JSON with .toString())
    private final JsonElement customNameEl;
    private final JsonObject pixelmonDataObj;

    public ItemRewardType(JsonObject json) {
        this.itemId = json.has("id") ? json.get("id").getAsString() : "minecraft:stone";
        this.count = json.has("count") ? json.get("count").getAsInt() : 1;
        this.components = json.has("components") ? json.getAsJsonObject("components") : null;
        this.weight = json.has("weight") ? json.get("weight").getAsInt() : 1;
        this.guaranteed = json.has("guaranteed") && json.get("guaranteed").getAsBoolean();

        this.customNameEl = json.has("display_name") ? json.get("display_name") : null;
        this.pixelmonDataObj = (json.has("pixelmon_data") && json.get("pixelmon_data").isJsonObject())
                ? json.getAsJsonObject("pixelmon_data")
                : null;
    }

    @Override
    public void grant(ServerPlayer player) {
        ItemStack stack = createItemStack(player);

        if (stack.isEmpty()) {
            // Helpful debug. Remove once working.
            player.sendSystemMessage(Component.literal("[HelsCrates] Failed to create stack for id: " + itemId));
            return;
        }

        boolean fullyAdded = player.getInventory().add(stack);
        if (!fullyAdded && !stack.isEmpty()) {
            // If partial insert happened, drop remainder
            player.drop(stack, false);
        }
    }

    private ItemStack createItemStack(ServerPlayer player) {
        // ✅ ALWAYS try give-style parsing first.
        // Works for plain ids AND ids with [components]
        ItemStack parsed = parseItemString(player, itemId, count);
        if (!parsed.isEmpty()) {
            applyDisplayName(parsed, player);

            if (components != null) {
                applyComponents(parsed, player);
            }

            if (itemId.startsWith("pixelmon:") && pixelmonDataObj != null) {
                applyPixelmonData(parsed, player);
            }

            return parsed;
        }

        // --- Fallback: old plain registry path (only makes sense for plain RL ids) ---
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        if (rl == null) return ItemStack.EMPTY;

        var itemRegistry = player.level().registryAccess().registryOrThrow(Registries.ITEM);
        var item = itemRegistry.get(rl);

        if (item == Items.AIR && !itemId.equals("minecraft:air")) {
            if (itemId.startsWith("pixelmon:")) {
                return createPixelmonItemStack(player);
            }
            return ItemStack.EMPTY;
        }

        ItemStack stack = new ItemStack(item, count);

        applyDisplayName(stack, player);

        if (components != null) {
            applyComponents(stack, player);
        }

        if (itemId.startsWith("pixelmon:") && pixelmonDataObj != null) {
            applyPixelmonData(stack, player);
        }

        return stack;
    }

    /**
     * MC 1.21.1 parsing (same rules as /give), supports:
     *  - pixelmon:poke_ball[pixelmon:poke_ball=master_ball]
     *  - minecraft:diamond_sword[minecraft:enchantments={levels:{sharpness:5}}]
     *  - minecraft:stone
     */
    private ItemStack parseItemString(ServerPlayer player, String raw, int count) {
        try {
            CommandBuildContext ctx = CommandBuildContext.simple(
                    player.level().registryAccess(),
                    player.level().enabledFeatures()
            );

            StringReader reader = new StringReader(raw);

            // ✅ 1.21.1: instance parser
            ItemParser parser = new ItemParser(ctx);
            ItemParser.ItemResult result = parser.parse(reader);

            // Reject trailing characters (keeps consistent with command behavior)
            if (reader.canRead()) return ItemStack.EMPTY;

            ItemInput input = new ItemInput(result.item(), result.components());
            return input.createItemStack(count, false);
        } catch (Exception e) {
            // Helpful debug. Remove once working.
            player.sendSystemMessage(Component.literal("[HelsCrates] Item parse failed: " + raw + " -> " + e.getMessage()));
            return ItemStack.EMPTY;
        }
    }

    private void applyDisplayName(ItemStack stack, ServerPlayer player) {
        if (customNameEl == null) return;

        try {
            if (customNameEl.isJsonObject() || customNameEl.isJsonArray()) {
                Component c = Component.Serializer.fromJson(customNameEl, player.level().registryAccess());
                if (c != null) stack.set(DataComponents.CUSTOM_NAME, c);
                return;
            }

            String s = customNameEl.getAsString();
            try {
                Component c = Component.Serializer.fromJson(s, player.level().registryAccess());
                if (c != null) stack.set(DataComponents.CUSTOM_NAME, c);
                else stack.set(DataComponents.CUSTOM_NAME, Component.literal(s));
            } catch (Exception ignored) {
                stack.set(DataComponents.CUSTOM_NAME, Component.literal(s));
            }
        } catch (Exception ignored) {
        }
    }

    private ItemStack createPixelmonItemStack(ServerPlayer player) {
        if (!ModList.get().isLoaded("pixelmon")) {
            player.sendSystemMessage(Component.literal("Pixelmon is not loaded! Cannot create item: " + itemId));
            return ItemStack.EMPTY;
        }

        try {
            Class<?> itemRegistryClass = Class.forName("com.pixelmonmod.pixelmon.items.PixelmonItems");
            String itemName = itemId.replace("pixelmon:", "").toUpperCase();

            try {
                java.lang.reflect.Field field = itemRegistryClass.getDeclaredField(itemName);
                Object itemObj = field.get(null);
                if (itemObj instanceof net.minecraft.world.item.Item pixelmonItem) {
                    ItemStack stack = new ItemStack(pixelmonItem, count);
                    applyDisplayName(stack, player);
                    if (pixelmonDataObj != null) applyPixelmonData(stack, player);
                    return stack;
                }
            } catch (NoSuchFieldException e) {
                Class<?> registryClass = Class.forName("com.pixelmonmod.pixelmon.registries.RegistryHelper");
                Object registry = registryClass.getMethod("getItemRegistry").invoke(null);
                Object itemObj = registry.getClass().getMethod("getValue", ResourceLocation.class)
                        .invoke(registry, ResourceLocation.tryParse(itemId));

                if (itemObj instanceof net.minecraft.world.item.Item pixelmonItem) {
                    ItemStack stack = new ItemStack(pixelmonItem, count);
                    applyDisplayName(stack, player);
                    if (pixelmonDataObj != null) applyPixelmonData(stack, player);
                    return stack;
                }
            }
        } catch (Exception e) {
            player.sendSystemMessage(Component.literal("Failed to create Pixelmon item: " + e.getMessage()));
        }

        return ItemStack.EMPTY;
    }

    private void applyPixelmonData(ItemStack stack, ServerPlayer player) {
        if (pixelmonDataObj == null) return;

        try {
            JsonObject data = pixelmonDataObj;

            if (itemId.contains("poke_ball") || itemId.contains("ball")) {
                applyPokeballData(stack, data, player);
            } else if (itemId.contains("rare_candy")) {
                stack.set(DataComponents.CUSTOM_NAME, Component.literal("Rare Candy"));
            }
        } catch (Exception ignored) {
        }
    }

    private void applyPokeballData(ItemStack stack, JsonObject data, ServerPlayer player) {
        try {
            CompoundTag tag = new CompoundTag();

            if (data.has("pokemon")) {
                CompoundTag pixelmonTag = new CompoundTag();
                pixelmonTag.putString("Species", data.get("pokemon").getAsString());

                if (data.has("level")) pixelmonTag.putInt("Level", data.get("level").getAsInt());
                if (data.has("shiny") && data.get("shiny").getAsBoolean()) pixelmonTag.putBoolean("IsShiny", true);
                if (data.has("ability")) pixelmonTag.putString("Ability", data.get("ability").getAsString());

                tag.put("pixelmon", pixelmonTag);
            }

            // NOTE: This still doesn't apply to the stack; Pixelmon "filled ball" format is specific.
            // Master Ball should be done via id components: pixelmon:poke_ball[pixelmon:poke_ball=master_ball]
        } catch (Exception ignored) {
        }
    }

    private void applyComponents(ItemStack stack, ServerPlayer player) {
        if (components == null) return;

        for (String key : components.keySet()) {
            JsonElement value = components.get(key);
            try {
                if (ResourceLocation.tryParse(key) == null) continue;

                if (key.equals("minecraft:custom_name")) {
                    Component nameComponent = Component.Serializer.fromJson(value, player.level().registryAccess());
                    if (nameComponent != null) stack.set(DataComponents.CUSTOM_NAME, nameComponent);
                }
                // TODO lore, etc.
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public String getDisplayText() {
        return count + "x " + itemId;
    }

    @Override
    public int getWeight() {
        return weight;
    }

    @Override
    public boolean isGuaranteed() {
        return guaranteed;
    }
}
