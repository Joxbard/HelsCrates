package com.helscrates.network;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.helscrates.HelsCrates;
import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.slf4j.Logger;
import com.helscrates.config.CrateDefinitions;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class NetworkingHandler {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static void register() {
        // Optional: keep for future non-payload networking
    }

    public static void registerPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(HelsCrates.MOD_ID);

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

        // ✅ client -> server: request latest crate sync NOW
        registrar.playToServer(
                CrateRequestSyncPayload.TYPE,
                CrateRequestSyncPayload.STREAM_CODEC,
                NetworkingHandler::handleCrateRequestSync
        );

        // ✅ server -> client: raw json of all crates
        registrar.playToClient(
                CrateSyncPayload.TYPE,
                CrateSyncPayload.STREAM_CODEC,
                NetworkingHandler::handleCrateSyncClient
        );

        // ✅ server -> client: authoritative key cooldown remaining ticks (for tooltip)
        registrar.playToClient(
                KeyCooldownSyncPayload.TYPE,
                KeyCooldownSyncPayload.STREAM_CODEC,
                NetworkingHandler::handleKeyCooldownSyncClient
        );
    }

    /** Build JSON blob of all crate configs from server disk. */
    private static JsonObject buildAllCratesJson() {
        JsonObject root = new JsonObject();

        try {
            Path cratesDir = Paths.get("config", "helscrates", "crates");
            if (Files.exists(cratesDir)) {
                try (DirectoryStream<Path> stream = Files.newDirectoryStream(cratesDir, "*.json")) {
                    for (Path file : stream) {
                        String crateId = file.getFileName().toString().replace(".json", "");
                        try {
                            String content = Files.readString(file);
                            JsonObject crateJson = GSON.fromJson(content, JsonObject.class);
                            if (crateJson != null) {
                                root.add(crateId, crateJson);
                            }
                        } catch (Exception e) {
                            LOGGER.error("Failed reading crate json for sync: {}", file, e);
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.error("Failed building crate sync json", e);
        }

        return root;
    }

    /** ✅ Send latest crates to ONE player (best for login + GUI open). */
    public static void syncCratesToPlayer(ServerPlayer player) {
        if (player == null || player.getServer() == null) return;

        JsonObject root = buildAllCratesJson();
        CrateSyncPayload payload = new CrateSyncPayload(GSON.toJson(root));
        PacketDistributor.sendToPlayer(player, payload);

        LOGGER.info("Synced {} crate json(s) to player {}", root.size(), player.getName().getString());
    }

    /** ✅ Send latest crates to ALL players. */
    public static void syncCratesToAll(MinecraftServer server) {
        if (server == null) return;

        JsonObject root = buildAllCratesJson();
        CrateSyncPayload payload = new CrateSyncPayload(GSON.toJson(root));

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, payload);
        }

        LOGGER.info("Synced {} crate json(s) to {} client(s).",
                root.size(), server.getPlayerList().getPlayerCount());
    }

    private static void handleCrateOpen(CrateOpenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            // your crate open handling
        });
    }

    private static void handleCrateRequestSync(CrateRequestSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer sp) {
                syncCratesToPlayer(sp);
            }
        });
    }

    private static void handleCrateEdit(CrateEditPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;

            if (!player.hasPermissions(2)) {
                player.sendSystemMessage(Component.literal("You don't have permission to edit crates!"));
                return;
            }

            try {
                String crateId = payload.crateId();
                String configJson = payload.configJson();

                Path cratesDir = Paths.get("config", "helscrates", "crates");
                Files.createDirectories(cratesDir);
                Path crateFile = cratesDir.resolve(crateId + ".json");

                JsonObject newConfig = GSON.fromJson(configJson, JsonObject.class);
                if (newConfig == null) {
                    player.sendSystemMessage(Component.literal("Failed to save crate: invalid json"));
                    return;
                }

                if (Files.exists(crateFile)) {
                    String existingContent = Files.readString(crateFile);
                    JsonObject existing = GSON.fromJson(existingContent, JsonObject.class);
                    if (existing == null) existing = new JsonObject();

                    if (newConfig.has("display_name")) existing.add("display_name", newConfig.get("display_name"));
                    if (newConfig.has("reward_count")) existing.add("reward_count", newConfig.get("reward_count"));
                    if (newConfig.has("rewards")) existing.add("rewards", newConfig.get("rewards"));

                    Files.writeString(crateFile, GSON.toJson(existing));
                } else {
                    Files.writeString(crateFile, GSON.toJson(newConfig));
                }

// ✅ reload server-authoritative definitions used by crate openings
                CrateDefinitions.reload();

// ✅ sync everyone (or just the editor player if you prefer)
                syncCratesToAll(player.getServer());

                player.sendSystemMessage(Component.literal("Crate '" + crateId + "' saved successfully!"));
                LOGGER.info("Crate {} edited by {}", crateId, player.getName().getString());

            } catch (Exception e) {
                player.sendSystemMessage(Component.literal("Failed to save crate: " + e.getMessage()));
                LOGGER.error("Failed to save crate edit", e);
            }
        });
    }

    private static void handleCrateSyncClient(CrateSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.helscrates.client.ClientCrateData.apply(payload.allCratesJson()));
    }

    private static void handleKeyCooldownSyncClient(KeyCooldownSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            // Client-only class is safe here because this handler only runs client-side.
            com.helscrates.client.ClientKeyCooldowns.onSync(payload);
        });
    }
}