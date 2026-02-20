package com.helscrates.item;

import com.helscrates.config.CrateDefinition;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Rarity;

import java.util.List;

public class CrateKeyItem extends Item {
    private final String crateId;
    private final CrateDefinition definition;
    
    public CrateKeyItem(String crateId, CrateDefinition definition) {
        super(createProperties(definition.getKeyItemConfig()));
        this.crateId = crateId;
        this.definition = definition;
    }
    
    private static Properties createProperties(JsonObject config) {
        Properties props = new Properties();
        if (config.has("max_stack_size")) {
            props.stacksTo(config.get("max_stack_size").getAsInt());
        } else {
            props.stacksTo(64);
        }
        if (config.has("rarity")) {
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
    
    public String getCrateId() {
        return crateId;
    }
    
    public CrateDefinition getDefinition() {
        return definition;
    }
    
    public ItemStack createStack() {
        ItemStack stack = new ItemStack(this);
        
        if (definition.getKeyItemConfig().has("custom_name")) {
            String name = definition.getKeyItemConfig().get("custom_name").getAsString();
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        } else {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(definition.getDisplayName() + " Key"));
        }
        
        if (definition.getKeyItemConfig().has("glow") && definition.getKeyItemConfig().get("glow").getAsBoolean()) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        
        return stack;
    }
    
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        
        tooltipComponents.add(Component.literal("Opens: " + definition.getDisplayName())
            .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.literal("Crate ID: " + crateId)
            .withStyle(ChatFormatting.DARK_GRAY));
        
        if (definition.getKeyItemConfig().has("description")) {
            String desc = definition.getKeyItemConfig().get("description").getAsString();
            tooltipComponents.add(Component.literal(desc).withStyle(ChatFormatting.ITALIC));
        }
    }
}
