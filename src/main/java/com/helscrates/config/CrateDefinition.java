package com.helscrates.config;

import com.helscrates.api.RewardType;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class CrateDefinition {
    private final String crateId;
    private final String displayName;
    private final String animationType;

    // Weighted/normal rewards list (may also contain "guaranteed": true entries)
    private final List<RewardType> rewards;

    // Optional explicit guaranteed list (from config "guaranteed_rewards")
    private final List<RewardType> guaranteedRewards;

    private final int minRewards;
    private final int maxRewards;
    private final JsonObject keyItemConfig;
    private final JsonObject blockConfig;

    // Optional theme
    private GuiTheme guiTheme;

    public CrateDefinition(
            String crateId,
            String displayName,
            String animationType,
            List<RewardType> rewards,
            List<RewardType> guaranteedRewards,
            int minRewards,
            int maxRewards,
            JsonObject keyItemConfig,
            JsonObject blockConfig
    ) {
        this.crateId = crateId;
        this.displayName = displayName;
        this.animationType = animationType;

        // Defensive: never store null lists
        this.rewards = (rewards != null) ? rewards : Collections.emptyList();
        this.guaranteedRewards = (guaranteedRewards != null) ? guaranteedRewards : Collections.emptyList();

        // Defensive: clamp counts
        this.minRewards = Math.max(0, minRewards);
        this.maxRewards = Math.max(this.minRewards, maxRewards);

        this.keyItemConfig = keyItemConfig;
        this.blockConfig = blockConfig;
    }

    // Backwards-compatible constructor if you don’t want to update all call sites yet
    public CrateDefinition(
            String crateId,
            String displayName,
            String animationType,
            List<RewardType> rewards,
            int minRewards,
            int maxRewards,
            JsonObject keyItemConfig,
            JsonObject blockConfig
    ) {
        this(crateId, displayName, animationType, rewards, List.of(), minRewards, maxRewards, keyItemConfig, blockConfig);
    }

    public String getCrateId() { return crateId; }
    public String getDisplayName() { return displayName; }
    public String getAnimationType() { return animationType; }
    public List<RewardType> getRewards() { return rewards; }
    public List<RewardType> getGuaranteedRewards() { return guaranteedRewards; }
    public int getMinRewards() { return minRewards; }
    public int getMaxRewards() { return maxRewards; }
    public JsonObject getKeyItemConfig() { return keyItemConfig; }
    public JsonObject getBlockConfig() { return blockConfig; }

    public GuiTheme getGuiTheme() { return guiTheme; }
    public void setGuiTheme(GuiTheme guiTheme) { this.guiTheme = guiTheme; }

    /**
     * Rolls rewards:
     * - Includes guaranteed rewards (from both reward entries marked guaranteed and guaranteed_rewards list).
     * - minRewards/maxRewards represent TOTAL rewards (including guaranteed).
     * - Weighted rewards fill remaining slots.
     */
    public List<RewardType> rollRewards(Random random) {
        if (random == null) return List.of();

        List<RewardType> guaranteed = new ArrayList<>();
        List<RewardType> weighted = new ArrayList<>();

        // 1) explicit guaranteed_rewards
        for (RewardType r : guaranteedRewards) {
            if (r != null) guaranteed.add(r);
        }

        // 2) rewards[] entries that have guaranteed=true are ALSO guaranteed
        for (RewardType r : rewards) {
            if (r == null) continue;

            if (r.isGuaranteed()) {
                guaranteed.add(r);
            } else {
                int w = r.getWeight();
                if (w > 0) weighted.add(r);
            }
        }

        // Desired TOTAL count includes guaranteed
        int desiredTotal = minRewards + random.nextInt((maxRewards - minRewards) + 1);

        // Always include guaranteed
        List<RewardType> result = new ArrayList<>(guaranteed);

        // If guaranteed already fills/exceeds total, stop here
        int remaining = desiredTotal - guaranteed.size();
        if (remaining <= 0 || weighted.isEmpty()) {
            return result;
        }

        // If you ever want unique rolls per open, flip this:
        final boolean noDuplicates = false;

        // Precompute total weight once (recompute only if we remove for noDuplicates)
        int totalWeight = 0;
        for (RewardType r : weighted) totalWeight += r.getWeight();
        if (totalWeight <= 0) return result;

        for (int i = 0; i < remaining && !weighted.isEmpty(); i++) {
            int roll = random.nextInt(totalWeight);
            int current = 0;

            for (int idx = 0; idx < weighted.size(); idx++) {
                RewardType r = weighted.get(idx);
                current += r.getWeight();
                if (roll < current) {
                    result.add(r);

                    if (noDuplicates) {
                        // Remove and adjust totalWeight so the next roll is correct
                        totalWeight -= r.getWeight();
                        weighted.remove(idx);
                    }
                    break;
                }
            }

            if (totalWeight <= 0) break;
        }

        return result;
    }

    public static class GuiTheme {
        public ResourceLocation backgroundTexture;
        public boolean useScanlines = true;

        public int panelBaseColor;
        public int panelInnerColor;
        public int borderOuterColor;
        public int borderInnerColor;

        // RGB only, store as 0x00RRGGBB
        public int scanlineRgb;

        public GuiTheme() {}
    }
}