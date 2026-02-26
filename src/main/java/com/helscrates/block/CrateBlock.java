package com.helscrates.block;

import com.helscrates.config.CrateDefinition;
import com.helscrates.config.CrateDefinitions;
import com.helscrates.item.CrateKeyItem;
import com.helscrates.network.KeyCooldownSyncPayload;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import javax.annotation.Nullable;

public class CrateBlock extends Block implements EntityBlock {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final BooleanProperty OPENING = BooleanProperty.create("opening");

    private final String crateId;

    public CrateBlock(String crateId, JsonObject initialBlockConfig) {
        // NOTE: properties are frozen at registration time; this uses whatever config existed at boot.
        // If you want light_level etc. to update live, you must handle that in rendering/logic, not Block.Properties.
        super(createProperties(initialBlockConfig));
        this.crateId = crateId;
        this.registerDefaultState(this.stateDefinition.any().setValue(OPENING, false));
    }

    /**
     * Convenience constructor if you want to keep the old call sites temporarily.
     * Prefer passing blockConfig directly from loader at startup.
     */
    public CrateBlock(String crateId) {
        super(createProperties(null));
        this.crateId = crateId;
        this.registerDefaultState(this.stateDefinition.any().setValue(OPENING, false));
    }

    private static Properties createProperties(@Nullable JsonObject config) {
        Properties props = Properties.of()
                .mapColor(MapColor.WOOD)
                .strength(2.0f, 3.0f)
                .sound(SoundType.WOOD);

        if (config != null && config.has("light_level")) {
            int light = config.get("light_level").getAsInt();
            props.lightLevel(state -> light);
        }

        return props;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OPENING);
    }

    public String getCrateId() {
        return crateId;
    }

    @Nullable
    private CrateDefinition def() {
        return CrateDefinitions.get(crateId);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return com.helscrates.HelsCrates.CRATE_BLOCK_ENTITY.get().create(pos, state);
    }

    // =========================================================
    // OP-only breaking (Option A)
    // =========================================================
    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (player instanceof ServerPlayer sp && !sp.hasPermissions(2)) {
            return 0.0F;
        }
        return super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player instanceof ServerPlayer sp && !sp.hasPermissions(4)) {
            level.setBlock(pos, state, 3);
            return state;
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hitResult) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return ItemInteractionResult.SUCCESS;
        }

        if (stack.getItem() instanceof CrateKeyItem keyItem) {
            // wrong key
            if (!keyItem.getCrateId().equals(this.crateId)) {
                player.displayClientMessage(Component.literal("This key doesn't fit this crate!"), true);
                return ItemInteractionResult.FAIL;
            }

            // cooldown check (server-authoritative)
            if (serverPlayer.getCooldowns().isOnCooldown(keyItem)) {
                player.displayClientMessage(Component.literal("That key is on cooldown!"), true);
                return ItemInteractionResult.FAIL;
            }

            boolean opened = openCrate(serverPlayer, level, pos, state, stack, keyItem);
            return opened ? ItemInteractionResult.SUCCESS : ItemInteractionResult.FAIL;
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide) {
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;

            if (sp.isShiftKeyDown()) {
                showPreview(sp);
                return InteractionResult.SUCCESS;
            }

            CrateDefinition def = def();
            String name = (def != null) ? def.getDisplayName() : crateId;

            sp.displayClientMessage(
                    Component.literal("You need a " + name + " Key to open this crate!"),
                    true
            );
            sp.displayClientMessage(Component.literal("Shift-click to preview rewards!"), true);
        }
        return InteractionResult.SUCCESS;
    }

    private void showPreview(ServerPlayer player) {
        CrateDefinition def = def();
        if (def == null) {
            player.sendSystemMessage(Component.literal("Crate config missing for id: " + crateId));
            return;
        }

        player.sendSystemMessage(Component.literal("=== " + def.getDisplayName() + " Preview ==="));
        player.sendSystemMessage(Component.literal("Possible Rewards:"));

        var rewards = def.getRewards();
        int totalWeight = rewards.stream()
                .filter(r -> !r.isGuaranteed())
                .mapToInt(r -> r.getWeight())
                .sum();

        for (var reward : rewards) {
            String guaranteed = reward.isGuaranteed() ? " [Guaranteed]" : "";
            String chanceText;
            if (reward.isGuaranteed()) {
                chanceText = "100%";
            } else if (totalWeight > 0) {
                double chance = (reward.getWeight() * 100.0) / totalWeight;
                chanceText = String.format("%.1f%%", chance);
            } else {
                chanceText = "N/A";
            }
            player.sendSystemMessage(Component.literal("  - " + reward.getDisplayText() + " (" + chanceText + ")" + guaranteed));
        }

        player.sendSystemMessage(Component.literal(
                "Rewards per opening: " + def.getMinRewards() + " - " + def.getMaxRewards()
        ));
    }

    private boolean openCrate(ServerPlayer player, Level level, BlockPos pos, BlockState state, ItemStack keyStack, CrateKeyItem keyItem) {
        if (level.isClientSide) return false;

        // Ensure definition exists *now* (post-reload)
        CrateDefinition def = def();
        if (def == null) {
            player.displayClientMessage(Component.literal("This crate is not configured correctly (" + crateId + ")."), true);
            return false;
        }

        if (state.hasProperty(OPENING) && state.getValue(OPENING)) {
            player.displayClientMessage(Component.literal("This crate is already opening!"), true);
            return false;
        }

        level.setBlockAndUpdate(pos, state.setValue(OPENING, true));

        if (!player.getAbilities().instabuild) {
            keyStack.shrink(1);
        }

        level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.0f, 1.0f);

        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CrateBlockEntity crateBE) {
            // IMPORTANT: CrateBlockEntity should also resolve CrateDefinitions.get(crateId) when rolling rewards.
            crateBE.startOpening(player, keyItem);
        }

        int cd = keyItem.getCooldownTicks();
        if (cd > 0) {
            player.getCooldowns().addCooldown(keyItem, cd);

            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(keyItem);
            PacketDistributor.sendToPlayer(player, new KeyCooldownSyncPayload(itemId, cd));
        }

        return true;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide) return null;

        return (lvl, pos, st, be) -> {
            if (be instanceof CrateBlockEntity crateBE) {
                crateBE.tick(lvl, pos, st, crateBE);
            }
        };
    }
}