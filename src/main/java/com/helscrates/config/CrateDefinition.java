package com.helscrates.config;

import com.helscrates.api.RewardType;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Random;

public class CrateDefinition {
    private final String crateId;
    private final String displayName;
    private final String animationType;
    private final List<RewardType> rewards;
    private final int minRewards;
    private final int maxRewards;
    private final JsonObject keyItemConfig;
    private final JsonObject blockConfig;
    
    public CrateDefinition(String crateId, String displayName, String animationType, 
                          List<RewardType> rewards, int minRewards, int maxRewards,
                          JsonObject keyItemConfig, JsonObject blockConfig) {
        this.crateId = crateId;
        this.displayName = displayName;
        this.animationType = animationType;
        this.rewards = rewards;
        this.minRewards = minRewards;
        this.maxRewards = maxRewards;
        this.keyItemConfig = keyItemConfig;
        this.blockConfig = blockConfig;
    }
    
    public String getCrateId() {
        return crateId;
    }
    
    public String getDisplayName() {
        return displayName;
    }
    
    public String getAnimationType() {
        return animationType;
    }
    
    public List<RewardType> getRewards() {
        return rewards;
    }
    
    public int getMinRewards() {
        return minRewards;
    }
    
    public int getMaxRewards() {
        return maxRewards;
    }
    
    public JsonObject getKeyItemConfig() {
        return keyItemConfig;
    }
    
    public JsonObject getBlockConfig() {
        return blockConfig;
    }
    
    public List<RewardType> rollRewards(Random random) {
        List<RewardType> result = new java.util.ArrayList<>();
        
        List<RewardType> guaranteed = rewards.stream()
            .filter(RewardType::isGuaranteed)
            .toList();
        result.addAll(guaranteed);
        
        List<RewardType> weighted = rewards.stream()
            .filter(r -> !r.isGuaranteed())
            .toList();
        
        if (weighted.isEmpty()) {
            return result;
        }
        
        int totalWeight = weighted.stream().mapToInt(RewardType::getWeight).sum();
        if (totalWeight <= 0) {
            return result;
        }
        
        int numRewards = minRewards + random.nextInt(Math.max(1, maxRewards - minRewards + 1));
        
        for (int i = 0; i < numRewards && !weighted.isEmpty(); i++) {
            int roll = random.nextInt(totalWeight);
            int currentWeight = 0;
            
            for (RewardType reward : weighted) {
                currentWeight += reward.getWeight();
                if (roll < currentWeight) {
                    result.add(reward);
                    break;
                }
            }
        }
        
        return result;
    }
}
