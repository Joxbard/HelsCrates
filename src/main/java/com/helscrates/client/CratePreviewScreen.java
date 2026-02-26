package com.helscrates.client;

import com.helscrates.HelsCrates;
import com.helscrates.api.RewardType;
import com.helscrates.config.CrateDefinition;
import com.helscrates.network.CrateRequestSyncPayload;
import com.helscrates.reward.ItemRewardType;
import com.helscrates.reward.PokemonRewardType;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class CratePreviewScreen extends Screen {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "textures/gui/crate_preview.png");

    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 200;

    private static final int POKE_RED = 0xFFFF3B3B;
    private static final int POKE_YELLOW = 0xFFFFCB05;
    private static final int POKE_DARK_BLUE = 0xFF003A70;
    private static final int POKE_WHITE = 0xFFF5F5F5;
    private static final int POKE_LIGHT_BLUE = 0xFF6B9BD1;
    private static final int POKE_GOLD = 0xFFFFD700;

    private static final int TEXT_MAIN = 0xFFFFFFFF;
    private static final int TEXT_SUB  = 0xFFFAFAFA;

    private static final int TEXT_STRIP = 0x26FFFFFF;
    private static final int TEXT_STRIP_HOVER = 0x35FFFFFF;

    private static final int ROW_BG = 0x78000000;
    private static final int ROW_BG_HOVER = 0xA0000000;

    private static final int ICON_BG_LIGHT = 0x14FFFFFF;
    private static final int ICON_BG_LIGHT_HOVER = 0x22FFFFFF;

    private static final int CHANCE_BRIGHTEN_MASK = 0x00303030;

    private static final int REWARDS_VISIBLE = 5;
    private static final int REWARD_ENTRY_HEIGHT = 24;

    private static final int ICON_SIZE = 16;
    private static final int ICON_PAD_LEFT = 6;
    private static final int ICON_TEXT_GAP = 6;

    private static final int POKEMON_SPRITE_TEX_SIZE = 32;
    private static final float POKEMON_SPRITE_SCALE = 1.35f;
    private static final int POKEMON_SPRITE_NUDGE_X = -1;
    private static final int POKEMON_SPRITE_NUDGE_Y = 0;

    private final String crateId;

    // ✅ server-authoritative source: ClientCrateData only
    private CrateDefinition definition;

    // ✅ Option A: track client cache revision
    private int lastCrateRevision = -1;

    // ✅ request sync once if cache isn't ready yet
    private boolean requestedSync = false;

    private float scrollPx = 0f;
    private float scrollTargetPx = 0f;
    private float maxScrollPx = 0f;

    private float anim = 0f;

    /** ✅ IMPORTANT: constructor takes ONLY crateId (no definition injection). */
    public CratePreviewScreen(String crateId) {
        super(Component.empty());
        this.crateId = crateId;
        this.definition = resolveDefinition();
        this.lastCrateRevision = ClientCrateData.getRevision();

        if (this.definition == null) {
            requestSyncOnce();
        }
    }

    private String normalizedId() {
        if (crateId == null) return "default";
        if (crateId.endsWith("_crate")) return crateId.substring(0, crateId.length() - "_crate".length());
        return crateId;
    }

    private CrateDefinition resolveDefinition() {
        String id = normalizedId();
        CrateDefinition d = ClientCrateData.get(id);
        if (d == null) d = ClientCrateData.get(crateId); // fallback if stored differently
        return d;
    }

    private void requestSyncOnce() {
        if (requestedSync) return;
        requestedSync = true;
        PacketDistributor.sendToServer(new CrateRequestSyncPayload());
    }

    /**
     * ✅ Called when ClientCrateData changes; refreshes this GUI.
     * Safe to call on client thread.
     */
    public void onCratesUpdated() {
        CrateDefinition updated = resolveDefinition();
        if (updated != null) {
            this.definition = updated;
        }

        recalcMaxScroll();
        this.clearWidgets();
        this.init();
    }

    @Override
    protected void init() {
        super.init();

        // Re-resolve from cache every init
        if (this.definition == null) {
            this.definition = resolveDefinition();
            if (this.definition == null) {
                requestSyncOnce();
            }
        }

        int centerX = (this.width - GUI_WIDTH) / 2;
        int centerY = (this.height - GUI_HEIGHT) / 2;

        this.addRenderableWidget(Button.builder(Component.literal("Close"), button -> this.onClose())
                .bounds(centerX + GUI_WIDTH / 2 - 50, centerY + GUI_HEIGHT + 6, 100, 20)
                .build());

        recalcMaxScroll();
    }

    private void recalcMaxScroll() {
        List<RewardType> rewards = (definition != null) ? definition.getRewards() : List.of();

        int listHeight = REWARDS_VISIBLE * REWARD_ENTRY_HEIGHT;
        int contentHeight = rewards.size() * REWARD_ENTRY_HEIGHT;
        maxScrollPx = Math.max(0, contentHeight - listHeight);

        scrollTargetPx = clamp(scrollTargetPx, 0, maxScrollPx);
        scrollPx = clamp(scrollPx, 0, maxScrollPx);
    }

    @Override
    public void tick() {
        super.tick();

        // If we still don't have data, keep trying once (in case GUI opened before login sync)
        if (this.definition == null) {
            requestSyncOnce();
        }

        // Option A: if cache updated, rebuild
        int rev = ClientCrateData.getRevision();
        if (rev != lastCrateRevision) {
            lastCrateRevision = rev;
            onCratesUpdated();
        }

        anim += 0.05f;
        if (anim > 360f) anim = 0f;

        float speed = 0.22f;
        scrollPx += (scrollTargetPx - scrollPx) * speed;
        if (Math.abs(scrollTargetPx - scrollPx) < 0.05f) scrollPx = scrollTargetPx;
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        int centerX = (this.width - GUI_WIDTH) / 2;
        int centerY = (this.height - GUI_HEIGHT) / 2;

        renderPanelBackground(gui, centerX, centerY);
        renderPokeballDecorations(gui, centerX, centerY);
        renderHeader(gui, centerX, centerY);

        if (definition == null) {
            gui.drawCenteredString(this.font, "Loading crates from server...", this.width / 2, centerY + 90, 0xFFFFFFFF);
        } else {
            renderRewardList(gui, centerX, centerY, mouseX, mouseY);
            renderFooter(gui, centerX, centerY);
        }

        super.render(gui, mouseX, mouseY, partialTick);
    }

    private void renderPanelBackground(GuiGraphics gui, int centerX, int centerY) {
        CrateDefinition.GuiTheme theme = getThemeOrDefault();

        // Base fill
        gui.fill(centerX, centerY, centerX + GUI_WIDTH, centerY + GUI_HEIGHT, theme.panelBaseColor);

        // If a background texture is provided, draw it.
        // Otherwise, keep your old framed look.
        if (theme.backgroundTexture != null) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            // Draw the texture stretched to the panel size
            gui.blit(
                    theme.backgroundTexture,
                    centerX, centerY,
                    0, 0,
                    GUI_WIDTH, GUI_HEIGHT,
                    GUI_WIDTH, GUI_HEIGHT
            );

            RenderSystem.disableBlend();
        } else {
            // Old "frame glow" effect, but use theme.scanlineRgb instead of hardcoded 0x6B9BD1
            int rgb = (theme.scanlineRgb & 0x00FFFFFF);

            for (int i = 0; i < 4; i++) {
                int shade = 0x0A + (i * 0x02);
                int color = (shade << 24) | rgb;
                gui.fill(centerX + i, centerY + i, centerX + GUI_WIDTH - i, centerY + GUI_HEIGHT - i, color);
            }

            gui.fill(centerX + 4, centerY + 4, centerX + GUI_WIDTH - 4, centerY + GUI_HEIGHT - 4, theme.panelInnerColor);
        }

        // Optional scanlines (theme-controlled)
        if (theme.useScanlines) {
            int rgb = (theme.scanlineRgb & 0x00FFFFFF);

            for (int y = 0; y < GUI_HEIGHT; y += 4) {
                int alpha = (int) (18 + 10 * Math.sin((y + anim * 50) * 0.05));
                int lineColor = (alpha << 24) | rgb;
                gui.fill(centerX + 8, centerY + y, centerX + GUI_WIDTH - 8, centerY + y + 1, lineColor);
            }
        }

        // Optional: panel border using theme colors
        drawGradientBorder(gui,
                centerX, centerY,
                centerX + GUI_WIDTH, centerY + GUI_HEIGHT,
                theme.borderOuterColor,
                theme.borderInnerColor
        );
    }

    private void renderPokeballDecorations(GuiGraphics gui, int centerX, int centerY) {
        int pulseAlpha = (int) (180 + 50 * Math.sin(anim * 2));
        int pulseColor = (pulseAlpha << 24) | 0xFFCB05;

        drawPokeballOutline(gui, centerX + 12, centerY + 12, 8, pulseColor);
        drawPokeballOutline(gui, centerX + GUI_WIDTH - 20, centerY + 12, 8, pulseColor);
        drawPokeballOutline(gui, centerX + 12, centerY + GUI_HEIGHT - 20, 8, pulseColor);
        drawPokeballOutline(gui, centerX + GUI_WIDTH - 20, centerY + GUI_HEIGHT - 20, 8, pulseColor);

        int glowAlpha = (int) (60 + 30 * Math.sin(anim * 3));
        int glowColor = (glowAlpha << 24) | 0xFF3B3B;

        gui.fill(centerX, centerY, centerX + 2, centerY + GUI_HEIGHT, glowColor);
        gui.fill(centerX + GUI_WIDTH - 2, centerY, centerX + GUI_WIDTH, centerY + GUI_HEIGHT, glowColor);
        gui.fill(centerX, centerY, centerX + GUI_WIDTH, centerY + 2, glowColor);
        gui.fill(centerX, centerY + GUI_HEIGHT - 2, centerX + GUI_WIDTH, centerY + GUI_HEIGHT, glowColor);
    }
    private CrateDefinition.GuiTheme getThemeOrDefault() {
        CrateDefinition.GuiTheme t = (definition != null) ? definition.getGuiTheme() : null;

        // Default theme matches your current hardcoded look
        CrateDefinition.GuiTheme def = new CrateDefinition.GuiTheme();
        def.panelBaseColor = POKE_DARK_BLUE;
        def.panelInnerColor = 0xE8003A70;
        def.borderOuterColor = 0x806B9BD1;
        def.borderInnerColor = 0x66003A70;
        def.scanlineRgb = 0x006B9BD1; // RGB only
        def.useScanlines = true;
        def.backgroundTexture = null;

        if (t == null) return def;

        // Merge: if loader didn’t set something, fall back
        if (t.panelBaseColor == 0) t.panelBaseColor = def.panelBaseColor;
        if (t.panelInnerColor == 0) t.panelInnerColor = def.panelInnerColor;
        if (t.borderOuterColor == 0) t.borderOuterColor = def.borderOuterColor;
        if (t.borderInnerColor == 0) t.borderInnerColor = def.borderInnerColor;
        if (t.scanlineRgb == 0) t.scanlineRgb = def.scanlineRgb;

        // useScanlines defaults true; if they explicitly set false it’ll already be false
        // backgroundTexture can be null (valid)

        return t;
    }
    private void drawPokeballOutline(GuiGraphics gui, int x, int y, int radius, int color) {
        for (int angle = 0; angle < 360; angle += 10) {
            double rad = Math.toRadians(angle);
            int px = (int) (x + radius * Math.cos(rad));
            int py = (int) (y + radius * Math.sin(rad));
            gui.fill(px, py, px + 2, py + 2, color);
        }

        int innerPulse = (int) (128 + 50 * Math.sin(anim * 4));
        int innerColor = (innerPulse << 24) | 0xFFFFFF;
        gui.fill(x - 2, y - 2, x + 2, y + 2, innerColor);
    }

    private void renderHeader(GuiGraphics gui, int centerX, int centerY) {
        String titleText = (definition != null) ? definition.getDisplayName() : normalizedId();

        int headerWidth = GUI_WIDTH - 20;
        int headerX = centerX + 10;
        int headerY = centerY + 8;

        gui.fill(headerX, headerY, headerX + headerWidth, headerY + 28, 0xCC000000);

        CrateDefinition.GuiTheme theme = getThemeOrDefault();

        int crateGlow = getCrateGlowColor(); // keep this for the title glow pulse / rarity vibe

// ✅ Theme-driven header border
        drawGradientBorder(gui,
                headerX, headerY,
                headerX + headerWidth, headerY + 28,
                theme.borderOuterColor,
                theme.borderInnerColor
        );

// ✅ Optional: add a thin rarity "accent" strip on top so you still feel rarity immediately
        gui.fill(headerX + 2, headerY + 2, headerX + headerWidth - 2, headerY + 4, crateGlow);

        int titleY = headerY + 6;
        int titleX = headerX + headerWidth / 2 - this.font.width(titleText) / 2;

        int glowAlpha = (int) (70 + 60 * Math.sin(anim * 2.2));

// Mix rarity RGB + theme scanline RGB (simple average)
        int rarityRgb = (crateGlow & 0x00FFFFFF);
        int themeRgb = (getThemeOrDefault().scanlineRgb & 0x00FFFFFF);

        int mixedRgb =
                (((rarityRgb >> 16) & 0xFF) + ((themeRgb >> 16) & 0xFF)) / 2 << 16 |
                        (((rarityRgb >> 8) & 0xFF) + ((themeRgb >> 8) & 0xFF)) / 2 << 8 |
                        (((rarityRgb) & 0xFF) + ((themeRgb) & 0xFF)) / 2;

        int glow = ((glowAlpha & 0xFF) << 24) | (mixedRgb & 0x00FFFFFF);

        gui.fill(titleX - 6, titleY - 2, titleX + this.font.width(titleText) + 6, titleY + 10, glow);

        gui.drawString(this.font, Component.literal(titleText), titleX, titleY, TEXT_MAIN, true);

        String subtitle = "~ Possible Rewards ~";
        int subtitleY = headerY + 18;
        gui.drawString(this.font, Component.literal(subtitle),
                headerX + headerWidth / 2 - this.font.width(subtitle) / 2,
                subtitleY,
                POKE_LIGHT_BLUE,
                true
        );

        int bob = (int) (Math.sin(anim * 2.0) * 2.0);
        int iconCX = headerX + 12;
        int iconCY = headerY + 14 + bob;
        drawPokeballIcon(gui, iconCX, iconCY, 7);
    }

    private void drawPokeballIcon(GuiGraphics gui, int cx, int cy, int r) {
        int pulseA = (int) (40 + 40 * Math.sin(anim * 3.0));
        int glow = (pulseA << 24) | 0xFFCB05;
        fillCircle(gui, cx, cy, r + 2, glow);

        fillCircleHalf(gui, cx, cy, r, POKE_RED, true);
        fillCircleHalf(gui, cx, cy, r, POKE_WHITE, false);

        gui.fill(cx - r, cy - 1, cx + r + 1, cy + 1, 0xFF111111);
        drawCircleOutline(gui, cx, cy, r, 0xFF111111);

        int btnPulse = (int) (150 + 60 * Math.sin(anim * 4.0));
        int btnGlow = (btnPulse << 24) | 0xFFFFFF;
        fillCircle(gui, cx, cy, 2, 0xFFDDDDDD);
        fillCircle(gui, cx, cy, 3, btnGlow);
        drawCircleOutline(gui, cx, cy, 3, 0xFF111111);
    }

    private void renderRewardList(GuiGraphics gui, int centerX, int centerY, int mouseX, int mouseY) {
        List<RewardType> rewards = (definition != null) ? definition.getRewards() : List.of();

        int listX = centerX + 12;
        int listY = centerY + 42;
        int listW = GUI_WIDTH - 24;
        int listH = REWARDS_VISIBLE * REWARD_ENTRY_HEIGHT;

        CrateDefinition.GuiTheme theme = getThemeOrDefault();

        drawGradientBorder(gui, listX - 1, listY - 1, listX + listW + 1, listY + listH + 1,
                theme.borderOuterColor, theme.borderInnerColor);

        int totalWeight = rewards.stream()
                .filter(r -> !r.isGuaranteed())
                .mapToInt(RewardType::getWeight)
                .sum();

        gui.enableScissor(listX, listY, listX + listW, listY + listH);

        int firstIndex = (int) Math.floor(scrollPx / REWARD_ENTRY_HEIGHT);
        int yOffsetPx = (int) (scrollPx - (firstIndex * REWARD_ENTRY_HEIGHT));

        RewardHover hovered = null;

        int renderCount = REWARDS_VISIBLE + 2;
        for (int i = 0; i < renderCount; i++) {
            int idx = firstIndex + i;
            if (idx < 0 || idx >= rewards.size()) continue;

            int y = listY + (i * REWARD_ENTRY_HEIGHT) - yOffsetPx;
            RewardType reward = rewards.get(idx);

            boolean isHover =
                    mouseX >= listX && mouseX <= listX + listW &&
                            mouseY >= y && mouseY <= y + (REWARD_ENTRY_HEIGHT - 2);

            renderRewardEntry(gui, listX, y, listW, reward, totalWeight, isHover);

            if (isHover) hovered = new RewardHover(reward, totalWeight);
        }

        gui.disableScissor();

        if (hovered != null) {
            List<FormattedCharSequence> lines = hovered.buildTooltipLines();
            gui.renderTooltip(this.font, lines, mouseX, mouseY);
        }

        renderScrollbar(gui, listX, listY, listW, listH, rewards.size());
    }

    private void renderRewardEntry(GuiGraphics gui, int x, int y, int width, RewardType reward, int totalWeight, boolean hovered) {
        int h = REWARD_ENTRY_HEIGHT - 2;

        int rarityColor = getRarityColor(reward, totalWeight);

        gui.fill(x, y, x + width, y + h, hovered ? ROW_BG_HOVER : ROW_BG);

        gui.fill(x, y, x + 3, y + h, rarityColor);
        CrateDefinition.GuiTheme theme = getThemeOrDefault();

        drawGradientBorder(gui,
                x, y,
                x + width, y + h,
                theme.borderOuterColor,
                theme.borderInnerColor
        );

        int iconX = x + ICON_PAD_LEFT;
        int iconY = y + (h - ICON_SIZE) / 2;

        boolean isPokemon = reward instanceof PokemonRewardType;
        boolean shinyPop = isPokemon && ((PokemonRewardType) reward).isShiny();

        int iconBg = hovered ? ICON_BG_LIGHT_HOVER : ICON_BG_LIGHT;

        if (shinyPop) {
            drawShinyIconPop(gui, iconX, iconY, ICON_SIZE, hovered);
            gui.fill(iconX - 2, iconY - 2, iconX + ICON_SIZE + 2, iconY + ICON_SIZE + 2, iconBg);
        } else {
            gui.fill(iconX - 2, iconY - 2, iconX + ICON_SIZE + 2, iconY + ICON_SIZE + 2, iconBg);
        }

        boolean drewSprite = false;

        if (reward instanceof PokemonRewardType pr) {
            ResourceLocation sprite = pr.getSpriteLocation();
            if (sprite != null) {
                drawCenteredSprite(gui, sprite, iconX, iconY, ICON_SIZE, POKEMON_SPRITE_TEX_SIZE,
                        POKEMON_SPRITE_SCALE, POKEMON_SPRITE_NUDGE_X, POKEMON_SPRITE_NUDGE_Y);
                drewSprite = true;
            }
        }

        if (!drewSprite) {
            ItemStack icon = resolveRewardIcon(reward);
            gui.renderItem(icon, iconX, iconY);
            gui.renderItemDecorations(this.font, icon, iconX, iconY);
        }

        int textX = iconX + ICON_SIZE + ICON_TEXT_GAP;
        int textY = y + 4;

        String chancePreview = "100.0%";
        int reservedChanceW = this.font.width(chancePreview) + 10;

        String displayText = reward.getDisplayText();
        int maxTextWidth = width - (textX - x) - reservedChanceW;
        if (this.font.width(displayText) > maxTextWidth) {
            displayText = this.font.plainSubstrByWidth(displayText, Math.max(0, maxTextWidth - 3)) + "...";
        }

        int stripX1 = textX - 2;
        int stripY1 = textY - 1;
        int stripX2 = x + width - reservedChanceW - 6;
        int stripY2 = textY + 10;

        int strip = hovered
                ? ((theme.scanlineRgb & 0x00FFFFFF) | 0x35000000)
                : ((theme.scanlineRgb & 0x00FFFFFF) | 0x26000000);

        gui.fill(stripX1, stripY1, stripX2, stripY2, strip);

        int nameColor = hovered ? TEXT_MAIN : TEXT_SUB;
        gui.drawString(this.font, Component.literal(displayText), textX, textY, nameColor, true);

        String chanceText;
        int chanceColor;

        if (reward.isGuaranteed()) {
            chanceText = "100%";
            chanceColor = POKE_GOLD;
        } else if (totalWeight > 0) {
            double chance = (reward.getWeight() * 100.0) / totalWeight;
            chanceText = String.format("%.1f%%", chance);
            chanceColor = getChanceColor(chance);
        } else {
            chanceText = "?";
            chanceColor = POKE_LIGHT_BLUE;
        }

        chanceColor = brighten(chanceColor, CHANCE_BRIGHTEN_MASK);

        int chanceX = x + width - this.font.width(chanceText) - 8;


        int pillBg = hovered
                ? ((theme.borderOuterColor & 0x00FFFFFF) | 0x30000000)
                : ((theme.borderInnerColor & 0x00FFFFFF) | 0x20000000);

        gui.fill(chanceX - 2, textY - 1, x + width - 4, textY + 10, pillBg);
        gui.drawString(this.font, Component.literal(chanceText), chanceX, textY, chanceColor, true);

        if (reward.isGuaranteed()) {
            gui.drawString(this.font, Component.literal("[!]"),
                    textX + this.font.width(displayText) + 4, textY, POKE_GOLD, true);
        }
    }

    private void drawCenteredSprite(GuiGraphics gui,
                                    ResourceLocation tex,
                                    int boxX,
                                    int boxY,
                                    int boxSize,
                                    int textureSize,
                                    float scale,
                                    int nudgeX,
                                    int nudgeY) {

        int drawSize = Math.max(8, Math.min(24, Math.round(boxSize * scale)));

        int x = boxX + (boxSize - drawSize) / 2 + nudgeX;
        int y = boxY + (boxSize - drawSize) / 2 + nudgeY;

        gui.pose().pushPose();
        gui.pose().translate(x, y, 0);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        float s = drawSize / (float) textureSize;
        gui.pose().scale(s, s, 1.0f);

        gui.blit(tex, 0, 0, 0, 0, textureSize, textureSize, textureSize, textureSize);

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        gui.pose().popPose();
    }

    private static int brighten(int argb, int rgbMask) {
        return (argb & 0xFF000000) | ((argb | rgbMask) & 0x00FFFFFF);
    }

    private void drawShinyIconPop(GuiGraphics gui, int iconX, int iconY, int size, boolean hovered) {
        gui.fill(iconX - 2, iconY - 2, iconX + size + 2, iconY + size + 2, hovered ? 0x50FFFFFF : 0x26000000);

        int pulse = (int) (120 + 80 * Math.sin(anim * 3.2));
        int glowA = Math.max(0, Math.min(255, pulse));
        int glow = (glowA << 24) | (POKE_GOLD & 0x00FFFFFF);

        gui.fill(iconX - 3, iconY - 3, iconX + size + 3, iconY - 2, glow);
        gui.fill(iconX - 3, iconY + size + 2, iconX + size + 3, iconY + size + 3, glow);
        gui.fill(iconX - 3, iconY - 2, iconX - 2, iconY + size + 2, glow);
        gui.fill(iconX + size + 2, iconY - 2, iconX + size + 3, iconY + size + 2, glow);

        int sparkleA = (int) (90 + 70 * Math.sin(anim * 5.0));
        int sparkle = (Math.max(0, Math.min(255, sparkleA)) << 24) | 0xFFFFFF;

        int sx = iconX + size - 2;
        int sy = iconY - 1;
        gui.fill(sx, sy, sx + 1, sy + 5, sparkle);
        gui.fill(sx - 2, sy + 2, sx + 3, sy + 3, sparkle);

        int sx2 = iconX - 1;
        int sy2 = iconY + size - 2;
        gui.fill(sx2, sy2, sx2 + 1, sy2 + 5, sparkle);
        gui.fill(sx2 - 2, sy2 + 2, sx2 + 3, sy2 + 3, sparkle);
    }

    private void renderScrollbar(GuiGraphics gui, int listX, int listY, int listW, int listH, int rewardCount) {
        int contentH = rewardCount * REWARD_ENTRY_HEIGHT;
        if (contentH <= listH) return;

        CrateDefinition.GuiTheme theme = getThemeOrDefault();

        int barX = listX + listW - 4;
        int barY = listY;
        int barW = 3;
        int barH = listH;

        // Track (theme inner border, darker)
        int track = (theme.borderInnerColor & 0x00FFFFFF) | 0x50000000;
        gui.fill(barX, barY, barX + barW, barY + barH, track);

        float ratio = listH / (float) contentH;
        int thumbH = Math.max(12, (int) (barH * ratio));

        float t = (maxScrollPx <= 0) ? 0 : (scrollPx / maxScrollPx);
        int thumbY = barY + (int) ((barH - thumbH) * t);

        // Animated thumb using theme scanline color
        int pulseA = (int) (120 + 60 * Math.sin(anim * 2.0));
        int thumb = (pulseA << 24) | (theme.scanlineRgb & 0x00FFFFFF);

        gui.fill(barX, thumbY, barX + barW, thumbY + thumbH, thumb);
    }

    private void renderFooter(GuiGraphics gui, int centerX, int centerY) {
        List<RewardType> rewards = (definition != null) ? definition.getRewards() : List.of();

        int footerY = centerY + GUI_HEIGHT - 50;

        int listH = REWARDS_VISIBLE * REWARD_ENTRY_HEIGHT;
        int totalPages = Math.max(1, (int) Math.ceil((rewards.size() * REWARD_ENTRY_HEIGHT) / (double) listH));
        int currentPage = Math.max(1, Math.min(totalPages, (int) Math.floor(scrollPx / listH) + 1));

        if (rewards.size() > REWARDS_VISIBLE) {
            String pageText = "Page " + currentPage + "/" + totalPages;
            gui.drawCenteredString(this.font, pageText, this.width / 2, footerY + 5, POKE_LIGHT_BLUE);

            int dotY = footerY + 18;
            int dotSpacing = 8;
            int dotStartX = centerX + GUI_WIDTH / 2 - (totalPages * dotSpacing) / 2;

            for (int i = 0; i < totalPages; i++) {
                int dotX = dotStartX + i * dotSpacing;
                boolean isActive = (i + 1) == currentPage;
                int dotColor = isActive ? POKE_YELLOW : 0x806B9BD1;
                gui.fill(dotX, dotY, dotX + 4, dotY + 4, dotColor);
            }
        }

        String rewardInfo = (definition != null)
                ? ("Rewards: " + definition.getMinRewards() + "-" + definition.getMaxRewards())
                : "Rewards: ?";
        gui.drawCenteredString(this.font, rewardInfo, this.width / 2, centerY + GUI_HEIGHT - 22, TEXT_MAIN);

        String totalInfo = "Total Possible: " + rewards.size() + " items";
        gui.drawCenteredString(this.font, totalInfo, this.width / 2, centerY + GUI_HEIGHT - 12, 0xFFDDDDDD);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (definition == null) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);

        if (scrollY != 0) {
            float step = 18f;
            scrollTargetPx -= (float) scrollY * step;
            scrollTargetPx = clamp(scrollTargetPx, 0, maxScrollPx);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        if (definition != null) {
            if (keyCode == GLFW.GLFW_KEY_DOWN) {
                scrollTargetPx = clamp(scrollTargetPx + 18f, 0, maxScrollPx);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_UP) {
                scrollTargetPx = clamp(scrollTargetPx - 18f, 0, maxScrollPx);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderTransparentBackground(guiGraphics);
    }

    private ItemStack resolveRewardIcon(RewardType reward) {
        if (reward instanceof ItemRewardType itemReward) {
            ItemStack s = itemReward.getIconStack();
            if (s != null && !s.isEmpty()) return s;
        }
        if (reward instanceof PokemonRewardType pokemonReward) {
            ItemStack s = pokemonReward.getIconStack();
            if (s != null && !s.isEmpty()) return s;
        }
        return new ItemStack(Items.CHEST);
    }

    private int getRarityColor(RewardType reward, int totalWeight) {
        if (reward.isGuaranteed()) return POKE_GOLD;
        if (totalWeight <= 0) return POKE_LIGHT_BLUE;

        double chance = (reward.getWeight() * 100.0) / totalWeight;

        if (chance >= 30) return 0xFF4CAF50;
        if (chance >= 15) return 0xFF2196F3;
        if (chance >= 5)  return 0xFF9C27B0;
        if (chance >= 1)  return 0xFFFF9800;
        return 0xFFFF3B3B;
    }

    private int getChanceColor(double chance) {
        if (chance >= 30) return 0xFF4CAF50;
        if (chance >= 15) return 0xFF2196F3;
        if (chance >= 5)  return 0xFF9C27B0;
        if (chance >= 1)  return 0xFFFF9800;
        return 0xFFFF3B3B;
    }

    private int getCrateGlowColor() {
        List<RewardType> rewards = (definition != null) ? definition.getRewards() : List.of();
        if (rewards.isEmpty()) return POKE_YELLOW;

        int totalWeight = rewards.stream()
                .filter(r -> !r.isGuaranteed())
                .mapToInt(RewardType::getWeight)
                .sum();

        if (rewards.stream().anyMatch(RewardType::isGuaranteed)) return POKE_GOLD;
        if (totalWeight <= 0) return POKE_YELLOW;

        double minChance = 100.0;
        RewardType rarest = null;

        for (RewardType r : rewards) {
            if (r.isGuaranteed()) continue;
            double c = (r.getWeight() * 100.0) / totalWeight;
            if (c < minChance) {
                minChance = c;
                rarest = r;
            }
        }

        if (rarest == null) return POKE_YELLOW;
        return getRarityColor(rarest, totalWeight);
    }

    private static class RewardHover {
        private final RewardType reward;
        private final int totalWeight;

        RewardHover(RewardType reward, int totalWeight) {
            this.reward = reward;
            this.totalWeight = totalWeight;
        }

        List<FormattedCharSequence> buildTooltipLines() {
            List<Component> raw = new ArrayList<>();
            raw.add(Component.literal(reward.getDisplayText()));

            if (reward.isGuaranteed()) {
                raw.add(Component.literal("Guaranteed: Yes"));
                raw.add(Component.literal("Chance: 100%"));
            } else {
                raw.add(Component.literal("Guaranteed: No"));
                raw.add(Component.literal("Weight: " + reward.getWeight()));
                if (totalWeight > 0) {
                    double chance = (reward.getWeight() * 100.0) / totalWeight;
                    raw.add(Component.literal(String.format("Chance: %.2f%%", chance)));
                } else {
                    raw.add(Component.literal("Chance: ?"));
                }
            }

            List<FormattedCharSequence> out = new ArrayList<>(raw.size());
            for (Component c : raw) out.add(c.getVisualOrderText());
            return out;
        }
    }

    private void drawGradientBorder(GuiGraphics gui, int x1, int y1, int x2, int y2, int colorOuter, int colorInner) {
        gui.fill(x1, y1, x2, y1 + 1, colorOuter);
        gui.fill(x1, y2 - 1, x2, y2, colorOuter);
        gui.fill(x1, y1, x1 + 1, y2, colorOuter);
        gui.fill(x2 - 1, y1, x2, y2, colorOuter);

        gui.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 2, colorInner);
        gui.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, colorInner);
        gui.fill(x1 + 1, y1 + 1, x1 + 2, y2 - 1, colorInner);
        gui.fill(x2 - 2, y1 + 1, x2 - 1, y2 - 1, colorInner);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private void drawCircleOutline(GuiGraphics gui, int cx, int cy, int r, int color) {
        for (int a = 0; a < 360; a += 10) {
            double rad = Math.toRadians(a);
            int x = (int) Math.round(cx + r * Math.cos(rad));
            int y = (int) Math.round(cy + r * Math.sin(rad));
            gui.fill(x, y, x + 1, y + 1, color);
        }
    }

    private void fillCircle(GuiGraphics gui, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.floor(Math.sqrt(r * r - dy * dy));
            gui.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private void fillCircleHalf(GuiGraphics gui, int cx, int cy, int r, int color, boolean top) {
        int yStart = top ? -r : 0;
        int yEnd = top ? 0 : r;

        for (int dy = yStart; dy <= yEnd; dy++) {
            int dx = (int) Math.floor(Math.sqrt(r * r - dy * dy));
            gui.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }
}