package com.helscrates.item;

import com.google.gson.JsonObject;
import com.helscrates.client.ClientKeyCooldowns;
import com.helscrates.config.CrateDefinition;
import com.helscrates.config.CrateDefinitions;
import com.helscrates.network.KeyCooldownSyncPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public class CrateKeyItem extends Item {
    private final String crateId;
    private final int cooldownTicks;

    /**
     * NOTE:
     * - Properties are frozen at registration time.
     * - We pass the initial key config here for stack size/rarity only.
     * - Display name/tooltip pulls live definition via CrateDefinitions at runtime.
     */
    public CrateKeyItem(String crateId, JsonObject initialKeyItemConfig) {
        super(createProperties(initialKeyItemConfig));
        this.crateId = crateId;
        this.cooldownTicks = readCooldownTicks(initialKeyItemConfig);
    }

    // Optional convenience constructor if you’re migrating call sites.
    public CrateKeyItem(String crateId) {
        super(createProperties(null));
        this.crateId = crateId;
        this.cooldownTicks = 5 * 20;
    }

    private static Properties createProperties(JsonObject config) {
        Properties props = new Properties();

        if (config != null && config.has("max_stack_size")) {
            props.stacksTo(config.get("max_stack_size").getAsInt());
        } else {
            props.stacksTo(64);
        }

        if (config != null && config.has("rarity")) {
            String rarity = config.get("rarity").getAsString().toLowerCase();
            switch (rarity) {
                case "common" -> props.rarity(Rarity.COMMON);
                case "uncommon" -> props.rarity(Rarity.UNCOMMON);
                case "rare" -> props.rarity(Rarity.RARE);
                case "epic" -> props.rarity(Rarity.EPIC);
            }
        }

        return props;
    }

    private static int readCooldownTicks(JsonObject config) {
        if (config != null) {
            if (config.has("cooldown_ticks")) {
                return Math.max(0, config.get("cooldown_ticks").getAsInt());
            }
            if (config.has("cooldown_seconds")) {
                double seconds = config.get("cooldown_seconds").getAsDouble();
                return Math.max(0, (int) Math.round(seconds * 20.0));
            }
        }
        return 5 * 20;
    }

    public String getCrateId() {
        return crateId;
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    private CrateDefinition def() {
        return CrateDefinitions.get(crateId);
    }

    public ItemStack createStack() {
        ItemStack stack = new ItemStack(this);

        CrateDefinition def = def();
        JsonObject keyCfg = (def != null) ? def.getKeyItemConfig() : null;

        if (keyCfg != null && keyCfg.has("custom_name")) {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(keyCfg.get("custom_name").getAsString()));
        } else {
            String display = (def != null) ? def.getDisplayName() : crateId;
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(display + " Key"));
        }

        if (keyCfg != null && keyCfg.has("glow") && keyCfg.get("glow").getAsBoolean()) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }

        return stack;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (!level.isClientSide) {
            if (player.getCooldowns().isOnCooldown(this)) {
                return InteractionResultHolder.fail(stack);
            }

            if (cooldownTicks > 0) {
                player.getCooldowns().addCooldown(this, cooldownTicks);

                if (player instanceof ServerPlayer sp) {
                    ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(this);
                    PacketDistributor.sendToPlayer(sp, new KeyCooldownSyncPayload(itemId, cooldownTicks));
                }
            }
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);

        CrateDefinition def = def();
        String display = (def != null) ? def.getDisplayName() : crateId;

        tooltipComponents.add(Component.literal("Opens: " + display).withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.literal("Crate ID: " + crateId).withStyle(ChatFormatting.DARK_GRAY));

        if (cooldownTicks > 0) {
            tooltipComponents.add(
                    Component.literal(String.format("Cooldown: %.1fs", cooldownTicks / 20.0))
                            .withStyle(ChatFormatting.AQUA)
            );

            // client-only store (0 on server)
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(this);
            int remainingTicks = ClientKeyCooldowns.getRemainingTicks(itemId);

            if (remainingTicks > 0) {
                tooltipComponents.add(
                        Component.literal(String.format("Cooldown Remaining: %.1fs", remainingTicks / 20.0))
                                .withStyle(ChatFormatting.RED)
                );
            }
        }

        JsonObject keyCfg = (def != null) ? def.getKeyItemConfig() : null;
        if (keyCfg != null && keyCfg.has("description")) {
            tooltipComponents.add(
                    Component.literal(keyCfg.get("description").getAsString())
                            .withStyle(ChatFormatting.ITALIC)
            );
        }
    }
}