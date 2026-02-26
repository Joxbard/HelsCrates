package com.helscrates.reward;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.helscrates.api.RewardType;
import com.mojang.brigadier.StringReader;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;

public class ItemRewardType implements RewardType {
    private final String itemId;
    private final int count;
    private final JsonObject components;
    private final int weight;
    private final boolean guaranteed;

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
            player.sendSystemMessage(Component.literal("[HelsCrates] Failed to create stack for id: " + itemId));
            return;
        }

        boolean fullyAdded = player.getInventory().add(stack);
        if (!fullyAdded && !stack.isEmpty()) {
            player.drop(stack, false);
        }
    }

    private ItemStack createItemStack(ServerPlayer player) {
        // ✅ Server path already supports bracket components (like /give)
        ItemStack parsed = parseItemString(player.level().registryAccess(), player.level().enabledFeatures(), itemId, count);
        if (!parsed.isEmpty()) {
            applyDisplayName(parsed, player.level().registryAccess());
            if (components != null) applyComponents(parsed, player.level().registryAccess());

            if (itemId.startsWith("pixelmon:") && pixelmonDataObj != null) {
                applyPixelmonData(parsed, player);
            }

            return parsed;
        }

        // Fallback: plain registry lookup (only for plain RL ids)
        ResourceLocation rl = ResourceLocation.tryParse(stripComponents(itemId));
        if (rl == null) return ItemStack.EMPTY;

        var itemRegistry = player.level().registryAccess().registryOrThrow(Registries.ITEM);
        var item = itemRegistry.get(rl);

        if (item == Items.AIR && !itemId.equals("minecraft:air")) {
            if (itemId.startsWith("pixelmon:")) return createPixelmonItemStack(player);
            return ItemStack.EMPTY;
        }

        ItemStack stack = new ItemStack(item, count);

        applyDisplayName(stack, player.level().registryAccess());
        if (components != null) applyComponents(stack, player.level().registryAccess());
        if (itemId.startsWith("pixelmon:") && pixelmonDataObj != null) applyPixelmonData(stack, player);

        return stack;
    }

    /**
     * Shared parser used by server + client preview.
     */
    private static ItemStack parseItemString(RegistryAccess access,
                                             net.minecraft.world.flag.FeatureFlagSet enabledFeatures,
                                             String raw,
                                             int count) {
        try {
            CommandBuildContext ctx = CommandBuildContext.simple(access, enabledFeatures);
            StringReader reader = new StringReader(raw);

            ItemParser parser = new ItemParser(ctx);
            ItemParser.ItemResult result = parser.parse(reader);

            // Reject trailing characters (like command parsing)
            if (reader.canRead()) return ItemStack.EMPTY;

            ItemInput input = new ItemInput(result.item(), result.components());
            return input.createItemStack(count, false);
        } catch (Exception ignored) {
            return ItemStack.EMPTY;
        }
    }

    /**
     * ✅ FIX: set BOTH ITEM_NAME and CUSTOM_NAME so it shows everywhere (Pixelmon + vanilla UIs).
     */
    private void applyDisplayName(ItemStack stack, RegistryAccess access) {
        if (customNameEl == null) return;

        Component name = null;
        try {
            if (customNameEl.isJsonObject() || customNameEl.isJsonArray()) {
                name = Component.Serializer.fromJson(customNameEl, access);
            } else {
                String s = customNameEl.getAsString();
                try {
                    name = Component.Serializer.fromJson(s, access);
                } catch (Exception ignored) {
                    name = Component.literal(s);
                }
                if (name == null) name = Component.literal(s);
            }
        } catch (Exception ignored) {}

        if (name == null) return;

        try { stack.set(DataComponents.ITEM_NAME, name); } catch (Exception ignored) {}
        try { stack.set(DataComponents.CUSTOM_NAME, name); } catch (Exception ignored) {}
    }

    private ItemStack createPixelmonItemStack(ServerPlayer player) {
        if (!ModList.get().isLoaded("pixelmon")) {
            player.sendSystemMessage(Component.literal("Pixelmon is not loaded! Cannot create item: " + itemId));
            return ItemStack.EMPTY;
        }

        try {
            Class<?> itemRegistryClass = Class.forName("com.pixelmonmod.pixelmon.items.PixelmonItems");
            String itemName = stripComponents(itemId).replace("pixelmon:", "").toUpperCase();

            try {
                java.lang.reflect.Field field = itemRegistryClass.getDeclaredField(itemName);
                Object itemObj = field.get(null);
                if (itemObj instanceof net.minecraft.world.item.Item pixelmonItem) {
                    ItemStack stack = new ItemStack(pixelmonItem, count);
                    applyDisplayName(stack, player.level().registryAccess());
                    if (pixelmonDataObj != null) applyPixelmonData(stack, player);
                    return stack;
                }
            } catch (NoSuchFieldException e) {
                Class<?> registryClass = Class.forName("com.pixelmonmod.pixelmon.registries.RegistryHelper");
                Object registry = registryClass.getMethod("getItemRegistry").invoke(null);
                Object itemObj = registry.getClass().getMethod("getValue", ResourceLocation.class)
                        .invoke(registry, ResourceLocation.tryParse(stripComponents(itemId)));

                if (itemObj instanceof net.minecraft.world.item.Item pixelmonItem) {
                    ItemStack stack = new ItemStack(pixelmonItem, count);
                    applyDisplayName(stack, player.level().registryAccess());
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
                Component c = Component.literal("Rare Candy");
                try { stack.set(DataComponents.ITEM_NAME, c); } catch (Exception ignored) {}
                try { stack.set(DataComponents.CUSTOM_NAME, c); } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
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
        } catch (Exception ignored) {}
    }

    private void applyComponents(ItemStack stack, RegistryAccess access) {
        if (components == null) return;

        for (String key : components.keySet()) {
            JsonElement value = components.get(key);
            try {
                if (ResourceLocation.tryParse(key) == null) continue;

                if (key.equals("minecraft:custom_name")) {
                    Component nameComponent = Component.Serializer.fromJson(value, access);
                    if (nameComponent != null) {
                        stack.set(DataComponents.CUSTOM_NAME, nameComponent);
                        stack.set(DataComponents.ITEM_NAME, nameComponent);
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    /**
     * ✅ Preview icon: now parses bracket-components on CLIENT too,
     * so pixelmon:poke_ball[...great_ball] becomes the real Great Ball in the GUI.
     */
    public ItemStack getIconStack() {
        int iconCount = Math.max(1, Math.min(this.count, 99));
        ItemStack s = buildPreviewStack(iconCount);
        return s.isEmpty() ? new ItemStack(Items.CHEST) : s;
    }

    @Override
    public String getDisplayText() {
        if (FMLEnvironment.dist.isClient()) {
            try {
                return getClientDisplayText();
            } catch (Throwable ignored) {}
        }
        return count + "x " + itemId;
    }

    @OnlyIn(Dist.CLIENT)
    private String getClientDisplayText() {
        ItemStack preview = buildPreviewStack(Math.max(1, this.count));
        if (preview.isEmpty()) return count + "x " + itemId;

        String name = preview.getHoverName().getString();
        if (name == null || name.isBlank()) name = itemId;
        return count + "x " + name;
    }

    private ItemStack buildPreviewStack(int stackCount) {
        // ✅ If id contains [components], parse it like /give on the client
        if (FMLEnvironment.dist.isClient() && itemId.indexOf('[') >= 0) {
            ItemStack parsed = tryParseClientItemString(itemId, stackCount);
            if (!parsed.isEmpty()) {
                RegistryAccess access = bestClientRegistryAccess();
                applyDisplayName(parsed, access);
                applyComponents(parsed, access);
                return parsed;
            }
        }

        // Fallback: plain RL for icons (strip brackets)
        ResourceLocation rl = ResourceLocation.tryParse(stripComponents(this.itemId));
        if (rl == null) return ItemStack.EMPTY;

        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR && !stripComponents(this.itemId).equals("minecraft:air")) return ItemStack.EMPTY;

        ItemStack stack = new ItemStack(item, stackCount);

        RegistryAccess access = bestClientRegistryAccess();
        applyDisplayName(stack, access);
        applyComponents(stack, access);

        return stack;
    }

    @OnlyIn(Dist.CLIENT)
    private static ItemStack tryParseClientItemString(String raw, int count) {
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.level == null) return ItemStack.EMPTY;

            RegistryAccess access = mc.level.registryAccess();
            var features = mc.level.enabledFeatures();

            return parseItemString(access, features, raw, count);
        } catch (Throwable ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static RegistryAccess bestClientRegistryAccess() {
        if (!FMLEnvironment.dist.isClient()) return RegistryAccess.EMPTY;
        try {
            return getClientRegistryAccess();
        } catch (Throwable ignored) {
            return RegistryAccess.EMPTY;
        }
    }

    @OnlyIn(Dist.CLIENT)
    private static RegistryAccess getClientRegistryAccess() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc != null && mc.level != null) return mc.level.registryAccess();
        return RegistryAccess.EMPTY;
    }

    private static String stripComponents(String raw) {
        if (raw == null) return null;
        int idx = raw.indexOf('[');
        return idx >= 0 ? raw.substring(0, idx) : raw;
    }

    @Override public int getWeight() { return weight; }
    @Override public boolean isGuaranteed() { return guaranteed; }
}