package com.helscrates.block;

import com.helscrates.HelsCrates;
import com.helscrates.api.RewardType;
import com.helscrates.config.CrateDefinition;
import com.helscrates.config.CrateDefinitions;
import com.helscrates.item.CrateKeyItem;
import com.helscrates.network.KeyCooldownSyncPayload;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.util.List;
import java.util.Random;

public class CrateBlockEntity extends BlockEntity {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final String crateId;
    private ServerPlayer openingPlayer;
    private int openingTicks = 0;
    private List<RewardType> pendingRewards;
    private static final int OPENING_DURATION = 60;

    // track which key was used so cooldown is applied on SUCCESS
    private ResourceLocation openingKeyItemId;
    private int openingCooldownTicks;

    public CrateBlockEntity(String crateId, BlockPos pos, BlockState state) {
        super(HelsCrates.CRATE_BLOCK_ENTITY.get(), pos, state);
        this.crateId = crateId;
    }

    public String getCrateId() {
        return crateId;
    }

    public void startOpening(ServerPlayer player, CrateKeyItem keyItem) {
        this.openingPlayer = player;
        this.openingTicks = 0;

        // store key + cooldown for later (success-time)
        this.openingKeyItemId = BuiltInRegistries.ITEM.getKey(keyItem);
        this.openingCooldownTicks = Math.max(0, keyItem.getCooldownTicks());

        // ✅ LIVE lookup (supports hot reload)
        CrateDefinition definition = CrateDefinitions.get(crateId);
        if (definition == null) {
            LOGGER.warn("Crate '{}' has no live definition on server; cannot roll rewards.", crateId);
            this.pendingRewards = List.of();
            setChanged();
            return;
        }

        // ✅ Use java.util.Random (CrateDefinition expects this)
        // Prefer the level RNG when available, otherwise seed from stable-ish bits.
        long seed;
        if (this.level != null) {
            seed = this.level.random.nextLong()
                    ^ this.level.getGameTime()
                    ^ this.worldPosition.asLong()
                    ^ player.getUUID().getLeastSignificantBits();
        } else {
            seed = System.nanoTime()
                    ^ this.worldPosition.asLong()
                    ^ player.getUUID().getLeastSignificantBits();
        }

        this.pendingRewards = definition.rollRewards(new Random(seed));
        setChanged();
    }

    public void tick(Level level, BlockPos pos, BlockState state, CrateBlockEntity blockEntity) {
        if (openingPlayer == null || openingTicks < 0) return;

        openingTicks++;

        if (level instanceof ServerLevel serverLevel) {
            if (openingTicks % 5 == 0) {
                spawnParticles(serverLevel, pos);
            }

            if (openingTicks >= OPENING_DURATION) {
                completeOpening(level, pos, state);
            }
        }
    }

    private void spawnParticles(ServerLevel level, BlockPos pos) {
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 1.0;
        double z = pos.getZ() + 0.5;

        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 5, 0.3, 0.3, 0.3, 0.1);

        if (openingTicks > OPENING_DURATION / 2) {
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y, z, 3, 0.2, 0.2, 0.2, 0.05);
        }
    }

    private void completeOpening(Level level, BlockPos pos, BlockState state) {
        if (openingPlayer == null || pendingRewards == null) return;

        level.setBlockAndUpdate(pos, state.setValue(CrateBlock.OPENING, false));
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5f, 1.2f);

        openingPlayer.sendSystemMessage(
                Component.literal("=== ")
                        .append(Component.literal(getCrateDisplayName()).withStyle(style -> style.withColor(0xFFD700)))
                        .append(" Rewards ===")
        );

        if (pendingRewards.isEmpty()) {
            openingPlayer.sendSystemMessage(Component.literal("  - (No rewards configured)"));
        } else {
            for (RewardType reward : pendingRewards) {
                try {
                    reward.grant(openingPlayer);
                    openingPlayer.sendSystemMessage(Component.literal("  - ").append(reward.getDisplayText()));
                } catch (Exception e) {
                    LOGGER.error("Failed to grant reward to player {}", openingPlayer.getName().getString(), e);
                }
            }
        }

        // ✅ apply cooldown ONLY after success
        applyCooldownOnSuccess(openingPlayer);

        openingPlayer = null;
        openingTicks = -1;
        pendingRewards = null;
        openingKeyItemId = null;
        openingCooldownTicks = 0;
        setChanged();
    }

    private void applyCooldownOnSuccess(ServerPlayer player) {
        if (player == null) return;
        if (openingKeyItemId == null) return;
        if (openingCooldownTicks <= 0) return;

        Item item = BuiltInRegistries.ITEM.get(openingKeyItemId);
        if (item == null) return;

        player.getCooldowns().addCooldown(item, openingCooldownTicks);
        PacketDistributor.sendToPlayer(player, new KeyCooldownSyncPayload(openingKeyItemId, openingCooldownTicks));
    }

    private String getCrateDisplayName() {
        CrateDefinition def = CrateDefinitions.get(crateId);
        return def != null ? def.getDisplayName() : crateId;
    }

    public boolean isOpening() {
        return openingPlayer != null && openingTicks >= 0;
    }

    public float getOpeningProgress() {
        return (float) openingTicks / OPENING_DURATION;
    }
}