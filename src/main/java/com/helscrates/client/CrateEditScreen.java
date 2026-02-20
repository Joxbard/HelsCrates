package com.helscrates.client;

import com.helscrates.HelsCrates;
import com.helscrates.api.RewardType;
import com.helscrates.config.CrateDefinition;
import com.helscrates.network.CrateEditPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

public class CrateEditScreen extends Screen {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "textures/gui/crate_edit.png");
    private static final int BACKGROUND_WIDTH = 320;
    private static final int BACKGROUND_HEIGHT = 240;
    
    private final String crateId;
    private CrateDefinition definition;
    private EditBox displayNameBox;
    private EditBox minRewardsBox;
    private EditBox maxRewardsBox;
    private int rewardScrollOffset = 0;
    private List<RewardEntry> rewardEntries = new ArrayList<>();
    private static final int REWARDS_VISIBLE = 6;
    
    public CrateEditScreen(String crateId, CrateDefinition definition) {
        super(Component.literal("Edit Crate: " + crateId));
        this.crateId = crateId;
        this.definition = definition;
    }
    
    @Override
    protected void init() {
        super.init();
        
        int centerX = (this.width - BACKGROUND_WIDTH) / 2;
        int centerY = (this.height - BACKGROUND_HEIGHT) / 2;
        
        displayNameBox = new EditBox(this.font, centerX + 120, centerY + 25, 180, 20, Component.literal("Display Name"));
        displayNameBox.setValue(definition.getDisplayName());
        this.addRenderableWidget(displayNameBox);
        
        minRewardsBox = new EditBox(this.font, centerX + 120, centerY + 55, 50, 20, Component.literal("Min"));
        minRewardsBox.setValue(String.valueOf(definition.getMinRewards()));
        this.addRenderableWidget(minRewardsBox);
        
        maxRewardsBox = new EditBox(this.font, centerX + 200, centerY + 55, 50, 20, Component.literal("Max"));
        maxRewardsBox.setValue(String.valueOf(definition.getMaxRewards()));
        this.addRenderableWidget(maxRewardsBox);
        
        this.addRenderableWidget(Button.builder(Component.literal("Add Item Reward"), button -> addReward("item"))
            .bounds(centerX + 10, centerY + 85, 95, 20)
            .build());
        
        this.addRenderableWidget(Button.builder(Component.literal("Add Command Reward"), button -> addReward("command"))
            .bounds(centerX + 115, centerY + 85, 95, 20)
            .build());
        
        this.addRenderableWidget(Button.builder(Component.literal("Add Pokemon Reward"), button -> addReward("pokemon"))
            .bounds(centerX + 220, centerY + 85, 95, 20)
            .build());
        
        this.addRenderableWidget(Button.builder(Component.literal("Save"), button -> saveChanges())
            .bounds(centerX + 20, centerY + BACKGROUND_HEIGHT - 30, 80, 20)
            .build());
        
        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> this.onClose())
            .bounds(centerX + 120, centerY + BACKGROUND_HEIGHT - 30, 80, 20)
            .build());
        
        this.addRenderableWidget(Button.builder(Component.literal("Delete Selected"), button -> deleteSelectedReward())
            .bounds(centerX + 220, centerY + BACKGROUND_HEIGHT - 30, 80, 20)
            .build());
        
        loadRewardEntries();
    }
    
    private void loadRewardEntries() {
        rewardEntries.clear();
        for (RewardType reward : definition.getRewards()) {
            rewardEntries.add(new RewardEntry(reward));
        }
    }
    
    private void addReward(String type) {
        RewardEntry newEntry = new RewardEntry(type);
        rewardEntries.add(newEntry);
    }
    
    private void deleteSelectedReward() {
        for (int i = 0; i < rewardEntries.size(); i++) {
            if (rewardEntries.get(i).isSelected()) {
                rewardEntries.remove(i);
                break;
            }
        }
    }
    
    private void saveChanges() {
        String displayName = displayNameBox.getValue();
        int minRewards = parseSafeInt(minRewardsBox.getValue(), 1);
        int maxRewards = parseSafeInt(maxRewardsBox.getValue(), 3);
        
        StringBuilder configBuilder = new StringBuilder();
        configBuilder.append("{");
        configBuilder.append("\"display_name\":\"").append(displayName).append("\",");
        configBuilder.append("\"reward_count\":{\"min\":").append(minRewards).append(",\"max\":").append(maxRewards).append("},");
        configBuilder.append("\"rewards\":[");
        
        for (int i = 0; i < rewardEntries.size(); i++) {
            if (i > 0) configBuilder.append(",");
            configBuilder.append(rewardEntries.get(i).toJson());
        }
        
        configBuilder.append("]}");
        
        PacketDistributor.sendToServer(new CrateEditPayload(crateId, configBuilder.toString()));
        this.onClose();
    }
    
    private int parseSafeInt(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
    
    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        
        int centerX = (this.width - BACKGROUND_WIDTH) / 2;
        int centerY = (this.height - BACKGROUND_HEIGHT) / 2;
        
        guiGraphics.blit(BACKGROUND, centerX, centerY, 0, 0, BACKGROUND_WIDTH, BACKGROUND_HEIGHT);
        
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, centerY + 8, 0xFFFFFF);
        
        guiGraphics.drawString(this.font, Component.literal("Display Name:"), centerX + 15, centerY + 30, 0xAAAAAA, false);
        guiGraphics.drawString(this.font, Component.literal("Reward Count:"), centerX + 15, centerY + 60, 0xAAAAAA, false);
        guiGraphics.drawString(this.font, Component.literal("Min:"), centerX + 95, centerY + 60, 0xAAAAAA, false);
        guiGraphics.drawString(this.font, Component.literal("Max:"), centerX + 175, centerY + 60, 0xAAAAAA, false);
        
        guiGraphics.drawString(this.font, Component.literal("Rewards:"), centerX + 15, centerY + 75, 0xFFFF55, false);
        
        int rewardStartY = centerY + 110;
        for (int i = 0; i < REWARDS_VISIBLE && (i + rewardScrollOffset) < rewardEntries.size(); i++) {
            RewardEntry entry = rewardEntries.get(i + rewardScrollOffset);
            int y = rewardStartY + (i * 18);
            
            int bgColor = entry.isSelected() ? 0x800000FF : 0x80000000;
            guiGraphics.fill(centerX + 10, y, centerX + BACKGROUND_WIDTH - 10, y + 16, bgColor);
            guiGraphics.drawString(this.font, entry.getDisplayText(), centerX + 15, y + 3, 0xFFFFFF, false);
        }
        
        if (rewardEntries.size() > REWARDS_VISIBLE) {
            String pageText = String.format("%d/%d rewards", rewardScrollOffset + 1, rewardEntries.size());
            guiGraphics.drawCenteredString(this.font, pageText, this.width / 2, centerY + BACKGROUND_HEIGHT - 50, 0xAAAAAA);
        }
        
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }
    
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int centerX = (this.width - BACKGROUND_WIDTH) / 2;
        int centerY = (this.height - BACKGROUND_HEIGHT) / 2;
        int rewardStartY = centerY + 110;
        
        for (int i = 0; i < REWARDS_VISIBLE && (i + rewardScrollOffset) < rewardEntries.size(); i++) {
            int y = rewardStartY + (i * 18);
            if (mouseX >= centerX + 10 && mouseX <= centerX + BACKGROUND_WIDTH - 10 &&
                mouseY >= y && mouseY <= y + 16) {
                for (RewardEntry entry : rewardEntries) {
                    entry.setSelected(false);
                }
                rewardEntries.get(i + rewardScrollOffset).setSelected(true);
                return true;
            }
        }
        
        return super.mouseClicked(mouseX, mouseY, button);
    }
    
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxScroll = Math.max(0, rewardEntries.size() - REWARDS_VISIBLE);
        rewardScrollOffset -= (int) scrollY;
        rewardScrollOffset = Math.max(0, Math.min(rewardScrollOffset, maxScroll));
        return true;
    }
    
    @Override
    public boolean isPauseScreen() {
        return false;
    }
    
    private static class RewardEntry {
        private String type;
        private String data;
        private int weight;
        private boolean selected;
        private RewardType originalReward;
        
        public RewardEntry(RewardType reward) {
            this.originalReward = reward;
            this.type = "item";
            this.data = reward.getDisplayText();
            this.weight = reward.getWeight();
        }
        
        public RewardEntry(String type) {
            this.type = type;
            this.data = type.equals("item") ? "minecraft:stone" : 
                       type.equals("command") ? "say Hello" :
                       "Pikachu";
            this.weight = 1;
        }
        
        public String getDisplayText() {
            return String.format("[%s] %s (w:%d)", type, data, weight);
        }
        
        public boolean isSelected() { return selected; }
        public void setSelected(boolean selected) { this.selected = selected; }
        
        public String toJson() {
            if (originalReward != null) {
                return String.format("{\"type\":\"%s\",\"display\":\"%s\",\"weight\":%d}", type, data, weight);
            }
            
            if (type.equals("item")) {
                return String.format("{\"type\":\"item\",\"id\":\"%s\",\"count\":1,\"weight\":%d}", data, weight);
            } else if (type.equals("command")) {
                return String.format("{\"type\":\"command\",\"command\":\"%s\",\"display\":\"Command\",\"weight\":%d}", data, weight);
            } else if (type.equals("pokemon")) {
                return String.format("{\"type\":\"pokemon\",\"species\":\"%s\",\"level\":5,\"weight\":%d}", data, weight);
            }
            return "{}";
        }
    }
}
