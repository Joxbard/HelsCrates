package com.helscrates.client;

import com.helscrates.HelsCrates;
import com.helscrates.api.RewardType;
import com.helscrates.config.CrateDefinition;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class CratePreviewScreen extends Screen {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "textures/gui/crate_preview.png");
    private static final int BACKGROUND_WIDTH = 256;
    private static final int BACKGROUND_HEIGHT = 200;
    
    private final String crateId;
    private final CrateDefinition definition;
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private static final int REWARDS_PER_PAGE = 6;
    private static final int REWARD_ENTRY_HEIGHT = 18;
    private static final int BOTTOM_MARGIN = 60;
    
    public CratePreviewScreen(String crateId, CrateDefinition definition) {
        super(Component.literal(definition.getDisplayName() + " - Preview"));
        this.crateId = crateId;
        this.definition = definition;
    }
    
    @Override
    protected void init() {
        super.init();
        
        int centerX = (this.width - BACKGROUND_WIDTH) / 2;
        int centerY = (this.height - BACKGROUND_HEIGHT) / 2;
        int buttonY = centerY + BACKGROUND_HEIGHT + 5;
        
        this.addRenderableWidget(Button.builder(Component.literal("Close"), button -> this.onClose())
            .bounds(centerX + BACKGROUND_WIDTH / 2 - 50, buttonY, 100, 20)
            .build());
        
        List<RewardType> rewards = definition.getRewards();
        maxScroll = Math.max(0, rewards.size() - REWARDS_PER_PAGE);
    }
    
    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        int centerX = (this.width - BACKGROUND_WIDTH) / 2;
        int centerY = (this.height - BACKGROUND_HEIGHT) / 2;
        
        guiGraphics.blit(BACKGROUND, centerX, centerY, 0, 0, BACKGROUND_WIDTH, BACKGROUND_HEIGHT);
        
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, centerY + 8, 0xFFFFFF);
        
        guiGraphics.drawString(this.font, Component.literal("Possible Rewards:"), centerX + 10, centerY + 25, 0xAAAAAA, false);
        
        List<RewardType> rewards = definition.getRewards();
        int startY = centerY + 40;
        
        int totalWeight = rewards.stream()
            .filter(r -> !r.isGuaranteed())
            .mapToInt(RewardType::getWeight)
            .sum();
        
        for (int i = 0; i < REWARDS_PER_PAGE && (i + scrollOffset) < rewards.size(); i++) {
            RewardType reward = rewards.get(i + scrollOffset);
            String displayText = reward.getDisplayText();
            String chanceText;
            if (reward.isGuaranteed()) {
                chanceText = "100%";
            } else if (totalWeight > 0) {
                double chance = (reward.getWeight() * 100.0) / totalWeight;
                chanceText = String.format("%.1f%%", chance);
            } else {
                chanceText = "N/A";
            }
            String guaranteedText = reward.isGuaranteed() ? " [Guaranteed]" : "";
            
            int y = startY + (i * REWARD_ENTRY_HEIGHT);
            
            guiGraphics.drawString(this.font, "  " + displayText + guaranteedText, centerX + 15, y, 0xFFFFFF, false);
            guiGraphics.drawString(this.font, chanceText, centerX + 200, y, 0x88FF88, false);
        }
        
        if (rewards.size() > REWARDS_PER_PAGE) {
            String pageText = String.format("Page %d/%d", scrollOffset / REWARDS_PER_PAGE + 1, (rewards.size() - 1) / REWARDS_PER_PAGE + 1);
            guiGraphics.drawCenteredString(this.font, pageText, this.width / 2, centerY + BACKGROUND_HEIGHT - 45, 0xAAAAAA);
            
            guiGraphics.drawCenteredString(this.font, "Scroll to see more", this.width / 2, centerY + BACKGROUND_HEIGHT - 30, 0x888888);
        }
        
        guiGraphics.drawString(this.font, Component.literal("Min: " + definition.getMinRewards() + " | Max: " + definition.getMaxRewards()), 
            centerX + 10, centerY + BACKGROUND_HEIGHT - 15, 0xFFFF55, false);
        
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }
    
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            scrollOffset -= (int) scrollY;
            scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
    
    @Override
    public boolean isPauseScreen() {
        return false;
    }
    
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    
    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }
}
