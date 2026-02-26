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
import net.minecraft.server.level.ServerPlayer;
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
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Mod(HelsCrates.MOD_ID)
public class HelsCrates {
    public static final String MOD_ID = "helscrates";
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    // keyed by base crate id
    private static final Map<String, DeferredBlock<CrateBlock>> CRATE_BLOCKS = new HashMap<>();
    private static final Map<String, DeferredItem<CrateKeyItem>> CRATE_KEYS = new HashMap<>();
    private static final Map<String, String> RAW_TO_SANITIZED = new HashMap<>();

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CREATIVE_TAB =
            CREATIVE_MODE_TABS.register("helscrates_tab", () -> CreativeModeTab.builder()
                    .title(Component.literal("Hels Crates"))
                    .withTabsBefore(CreativeModeTabs.COMBAT)
                    .icon(() -> {
                        if (!CRATE_BLOCKS.isEmpty()) {
                            return new net.minecraft.world.item.ItemStack(CRATE_BLOCKS.values().iterator().next().get());
                        }
                        return new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST);
                    })
                    .displayItems((parameters, output) -> {
                        for (DeferredBlock<CrateBlock> block : CRATE_BLOCKS.values()) output.accept(block.get());
                        for (DeferredItem<CrateKeyItem> key : CRATE_KEYS.values()) output.accept(key.get());
                    })
                    .build());

    public static DeferredHolder<BlockEntityType<?>, BlockEntityType<CrateBlockEntity>> CRATE_BLOCK_ENTITY;

    private static HelsCrates instance;

    private static final Pattern NON_ID = Pattern.compile("[^a-z0-9_./-]");

    private static String sanitizeBaseId(String raw) {
        if (raw == null) return "default";

        String s = raw.toLowerCase(Locale.ROOT).trim();
        s = s.replace(' ', '_');
        s = NON_ID.matcher(s).replaceAll("_");
        s = s.replaceAll("_+", "_");
        s = s.replaceAll("^_+|_+$", "");
        if (s.isEmpty()) s = "default";

        if (s.endsWith("_crate")) s = s.substring(0, s.length() - "_crate".length());
        if (s.endsWith("_key")) s = s.substring(0, s.length() - "_key".length());

        return s.isEmpty() ? "default" : s;
    }

    public HelsCrates(IEventBus modEventBus) {
        instance = this;

        RewardTypeRegistry.registerDefaultRewardTypes();

        // Build dynamic content on both sides
        loadCrateDefinitions();

        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::clientSetup);

        // ✅ Needed for key cooldown sync + crate sync payloads
        modEventBus.addListener(NetworkingHandler::registerPayloadHandlers);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            com.helscrates.client.HelsCratesClient.init(modEventBus);
        }

        NeoForge.EVENT_BUS.register(this);
    }

    private void loadCrateDefinitions() {
        Map<String, CrateDefinition> definitions = CrateConfigLoader.loadCrateDefinitions();

        for (Map.Entry<String, CrateDefinition> entry : definitions.entrySet()) {
            String rawCrateId = entry.getKey();
            String baseId = sanitizeBaseId(rawCrateId);
            CrateDefinition definition = entry.getValue();

            RAW_TO_SANITIZED.put(rawCrateId, baseId);

            String blockId = baseId + "_crate";
            String keyId = baseId + "_key";

            // These configs are only used for Item/Block *properties* at registration time (not live reload).
            JsonObject blockCfg = definition.getBlockConfig();
            JsonObject keyCfg = definition.getKeyItemConfig();

            DeferredBlock<CrateBlock> crateBlock =
                    BLOCKS.register(blockId, () -> new CrateBlock(baseId, blockCfg));
            CRATE_BLOCKS.put(baseId, crateBlock);

            DeferredItem<CrateKeyItem> keyItem =
                    ITEMS.register(keyId, () -> new CrateKeyItem(baseId, keyCfg));
            CRATE_KEYS.put(baseId, keyItem);

            ITEMS.register(blockId, () -> new BlockItem(crateBlock.get(), new Item.Properties()));
        }

        CRATE_BLOCK_ENTITY = BLOCK_ENTITIES.register("crate_block_entity", () ->
                BlockEntityType.Builder.of((pos, state) -> {
                            String id = state.getBlock() instanceof CrateBlock cb ? cb.getCrateId() : "default";
                            return new CrateBlockEntity(id, pos, state);
                        },
                        CRATE_BLOCKS.values().stream().map(DeferredHolder::get).toArray(Block[]::new)
                ).build(null));
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            NetworkingHandler.register();

            LOGGER.info("Hels Crates mod initialized successfully!");
            LOGGER.info("Hels Crates loaded {} crate types", CRATE_BLOCKS.size());

            if (!RAW_TO_SANITIZED.isEmpty()) {
                LOGGER.info("Crate id mappings (config -> base id): {}", RAW_TO_SANITIZED);
            }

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
        // server truth used by CrateBlockEntity reward rolls
        com.helscrates.config.CrateDefinitions.reload();

        // client preview/gui
        NetworkingHandler.syncCratesToAll(event.getServer());

        LOGGER.info("Hels Crates loaded {} crate definitions (server truth)",
                com.helscrates.config.CrateDefinitions.all().size()
        );
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            NetworkingHandler.syncCratesToPlayer(sp);
        }
    }

    public static DeferredBlock<CrateBlock> getCrateBlock(String baseId) {
        return CRATE_BLOCKS.get(baseId);
    }

    public static DeferredItem<CrateKeyItem> getCrateKey(String baseId) {
        return CRATE_KEYS.get(baseId);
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

    public static String toSanitizedCrateId(String rawCrateId) {
        if (rawCrateId == null) return "default";
        return RAW_TO_SANITIZED.getOrDefault(rawCrateId, sanitizeBaseId(rawCrateId));
    }
}