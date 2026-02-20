package com.helscrates.network;

import com.helscrates.HelsCrates;
import com.helscrates.config.CrateConfigLoader;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class NetworkingHandler {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    
    public static void register() {
    }
    
    public static void registerPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        
        registrar.playBidirectional(
            CrateOpenPayload.TYPE,
            CrateOpenPayload.STREAM_CODEC,
            NetworkingHandler::handleCrateOpen
        );
        
        registrar.playToServer(
            CrateEditPayload.TYPE,
            CrateEditPayload.STREAM_CODEC,
            NetworkingHandler::handleCrateEdit
        );
    }
    
    private static void handleCrateOpen(CrateOpenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
        });
    }
    
    private static void handleCrateEdit(CrateEditPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                if (!player.hasPermissions(2)) {
                    player.sendSystemMessage(Component.literal("You don't have permission to edit crates!"));
                    return;
                }
                
                try {
                    String crateId = payload.crateId();
                    String configJson = payload.configJson();
                    
                    Path cratesDir = Paths.get("config", "helscrates", "crates");
                    Path crateFile = cratesDir.resolve(crateId + ".json");
                    
                    JsonObject newConfig = GSON.fromJson(configJson, JsonObject.class);
                    
                    if (Files.exists(crateFile)) {
                        String existingContent = Files.readString(crateFile);
                        JsonObject existing = GSON.fromJson(existingContent, JsonObject.class);
                        
                        if (newConfig.has("display_name")) {
                            existing.add("display_name", newConfig.get("display_name"));
                        }
                        if (newConfig.has("reward_count")) {
                            existing.add("reward_count", newConfig.get("reward_count"));
                        }
                        if (newConfig.has("rewards")) {
                            existing.add("rewards", newConfig.get("rewards"));
                        }
                        
                        Files.writeString(crateFile, GSON.toJson(existing));
                    } else {
                        Files.writeString(crateFile, GSON.toJson(newConfig));
                    }
                    
                    CrateConfigLoader.hotReload();
                    
                    player.sendSystemMessage(Component.literal("Crate '" + crateId + "' saved successfully!"));
                    LOGGER.info("Crate {} edited by {}", crateId, player.getName().getString());
                    
                } catch (Exception e) {
                    player.sendSystemMessage(Component.literal("Failed to save crate: " + e.getMessage()));
                    LOGGER.error("Failed to save crate edit", e);
                }
            }
        });
    }
}
