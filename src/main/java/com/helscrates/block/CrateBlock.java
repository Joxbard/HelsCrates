package com.helscrates.block;

import com.helscrates.HelsCrates;
import com.helscrates.config.CrateDefinition;
import com.helscrates.item.CrateKeyItem;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import org.slf4j.Logger;

import javax.annotation.Nullable;

public class CrateBlock extends Block implements EntityBlock {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final BooleanProperty OPENING = BooleanProperty.create("opening");
    
    private final String crateId;
    private final CrateDefinition definition;
    
    public CrateBlock(String crateId, CrateDefinition definition) {
        super(createProperties(definition.getBlockConfig()));
        this.crateId = crateId;
        this.definition = definition;
        this.registerDefaultState(this.stateDefinition.any().setValue(OPENING, false));
    }
    
    private static Properties createProperties(JsonObject config) {
        Properties props = Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(2.0f, 3.0f)
            .sound(SoundType.WOOD);
        
        if (config.has("light_level")) {
            props.lightLevel(state -> config.get("light_level").getAsInt());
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
    
    public CrateDefinition getDefinition() {
        return definition;
    }
    
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CrateBlockEntity(crateId, pos, state);
    }
    
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return ItemInteractionResult.SUCCESS;
        }
        
        if (stack.getItem() instanceof CrateKeyItem keyItem) {
            if (keyItem.getCrateId().equals(this.crateId)) {
                openCrate(serverPlayer, level, pos, state, stack);
                return ItemInteractionResult.SUCCESS;
            } else {
                player.displayClientMessage(
                    Component.literal("This key doesn't fit this crate!"),
                    true
                );
                return ItemInteractionResult.FAIL;
            }
        }
        
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide) {
            if (player.isShiftKeyDown()) {
                showPreview((ServerPlayer) player);
                return InteractionResult.SUCCESS;
            }
            
            player.displayClientMessage(
                Component.literal("You need a " + definition.getDisplayName() + " Key to open this crate!"),
                true
            );
            player.displayClientMessage(
                Component.literal("Shift-click to preview rewards!"),
                true
            );
        }
        return InteractionResult.SUCCESS;
    }
    
    private void showPreview(ServerPlayer player) {
        player.sendSystemMessage(Component.literal("=== " + definition.getDisplayName() + " Preview ==="));
        player.sendSystemMessage(Component.literal("Possible Rewards:"));
        
        var rewards = definition.getRewards();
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
        
        player.sendSystemMessage(Component.literal("Rewards per opening: " + definition.getMinRewards() + " - " + definition.getMaxRewards()));
    }
    
    private void openCrate(ServerPlayer player, Level level, BlockPos pos, BlockState state, ItemStack keyStack) {
        if (!level.isClientSide) {
            level.setBlockAndUpdate(pos, state.setValue(OPENING, true));
            
            if (!player.getAbilities().instabuild) {
                keyStack.shrink(1);
            }
            
            level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.0f, 1.0f);
            
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof CrateBlockEntity crateBE) {
                crateBE.startOpening(player);
            }
        }
    }
    
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
    
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof CrateBlockEntity crateBE) {
                crateBE.tick(lvl, pos, st, crateBE);
            }
        };
    }
}
