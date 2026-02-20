package com.helscrates;

import com.helscrates.api.RewardTypeRegistry;
import com.helscrates.block.CrateBlock;
import com.helscrates.block.CrateBlockEntity;
import com.helscrates.command.CrateCommands;
import com.helscrates.config.CrateConfigLoader;
import com.helscrates.config.CrateDefinition;
import com.helscrates.item.CrateKeyItem;
import com.helscrates.network.NetworkingHandler;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;

@Mod(HelsCrates.MOD_ID)
public class HelsCrates {
    public static final String MOD_ID = "helscrates";
    private static final Logger LOGGER = LogUtils.getLogger();
    
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
    
    private static final Map<String, DeferredBlock<CrateBlock>> CRATE_BLOCKS = new HashMap<>();
    private static final Map<String, DeferredItem<CrateKeyItem>> CRATE_KEYS = new HashMap<>();
    
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CREATIVE_TAB = CREATIVE_MODE_TABS.register("helscrates_tab", () -> CreativeModeTab.builder()
            .title(Component.literal("Hels Crates"))
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> {
                if (!CRATE_BLOCKS.isEmpty()) {
                    return new net.minecraft.world.item.ItemStack(CRATE_BLOCKS.values().iterator().next().get());
                }
                return new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST);
            })
            .displayItems((parameters, output) -> {
                for (DeferredBlock<CrateBlock> block : CRATE_BLOCKS.values()) {
                    output.accept(block.get());
                }
                for (DeferredItem<CrateKeyItem> key : CRATE_KEYS.values()) {
                    output.accept(key.get());
                }
            })
            .build());
    
    public static DeferredHolder<BlockEntityType<?>, BlockEntityType<CrateBlockEntity>> CRATE_BLOCK_ENTITY;
    
    private static HelsCrates instance;
    
    public HelsCrates(IEventBus modEventBus) {
        instance = this;
        
        RewardTypeRegistry.registerDefaultRewardTypes();
        
        loadCrateDefinitions(modEventBus);
        
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::clientSetup);
        modEventBus.addListener(this::registerPayloadHandlers);
        
        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
    }
    
    private void registerPayloadHandlers(RegisterPayloadHandlersEvent event) {
        NetworkingHandler.registerPayloadHandlers(event);
    }
    
    private void loadCrateDefinitions(IEventBus modEventBus) {
        Map<String, CrateDefinition> definitions = CrateConfigLoader.loadCrateDefinitions();
        
        for (Map.Entry<String, CrateDefinition> entry : definitions.entrySet()) {
            String crateId = entry.getKey();
            CrateDefinition definition = entry.getValue();
            
            DeferredBlock<CrateBlock> crateBlock = BLOCKS.register(crateId + "_crate", 
                () -> new CrateBlock(crateId, definition));
            CRATE_BLOCKS.put(crateId, crateBlock);
            
            DeferredItem<CrateKeyItem> keyItem = ITEMS.register(crateId + "_key",
                () -> new CrateKeyItem(crateId, definition));
            CRATE_KEYS.put(crateId, keyItem);
            
            ITEMS.register(crateId + "_crate", () -> new BlockItem(crateBlock.get(), new Item.Properties()));
        }
        
        CRATE_BLOCK_ENTITY = BLOCK_ENTITIES.register("crate_block_entity", () -> 
            BlockEntityType.Builder.of((pos, state) -> {
                String crateId = state.getBlock() instanceof CrateBlock cb ? cb.getCrateId() : "default";
                return new CrateBlockEntity(crateId, pos, state);
            }, CRATE_BLOCKS.values().stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    }
    
    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            NetworkingHandler.register();
            LOGGER.info("Hels Crates mod initialized successfully!");
            if (ModList.get().isLoaded("pixelmon")) {
                LOGGER.info("Pixelmon detected - enabling Pixelmon reward support!");
            }
        });
    }
    
    private void clientSetup(final FMLClientSetupEvent event) {
        LOGGER.info("Hels Crates client setup complete");
    }
    
    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        CrateCommands.register(event.getDispatcher());
    }
    
    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        CrateConfigLoader.hotReload();
        LOGGER.info("Hels Crates loaded {} crate types", CRATE_BLOCKS.size());
    }
    
    public static DeferredBlock<CrateBlock> getCrateBlock(String crateId) {
        return CRATE_BLOCKS.get(crateId);
    }
    
    public static DeferredItem<CrateKeyItem> getCrateKey(String crateId) {
        return CRATE_KEYS.get(crateId);
    }
    
    public static Map<String, DeferredBlock<CrateBlock>> getAllCrateBlocks() {
        return CRATE_BLOCKS;
    }
    
    public static Map<String, DeferredItem<CrateKeyItem>> getAllCrateKeys() {
        return CRATE_KEYS;
    }
    
    public static HelsCrates getInstance() {
        return instance;
    }
}
