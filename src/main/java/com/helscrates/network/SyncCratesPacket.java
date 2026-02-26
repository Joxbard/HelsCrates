package com.helscrates.network;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.helscrates.config.CrateConfigLoader;
import com.helscrates.config.CrateDefinition;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public record SyncCratesPacket(String json) {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("helscrates", "sync_crates");

    public static final StreamCodec<FriendlyByteBuf, SyncCratesPacket> CODEC = StreamCodec.of(
            (buf, pkt) -> buf.writeUtf(pkt.json(), 2_000_000),
            buf -> new SyncCratesPacket(buf.readUtf(2_000_000))
    );

    // server helper: build json from server definitions
    public static SyncCratesPacket fromServer(Gson gson) {
        JsonObject root = new JsonObject();
        for (Map.Entry<String, CrateDefinition> e : CrateConfigLoader.getAllCrateDefinitions().entrySet()) {
            // Assuming CrateDefinition can be serialized with GSON directly.
            // If not, create a toJson() method in CrateDefinition and use that.
            root.add(e.getKey(), gson.toJsonTree(e.getValue()));
        }
        return new SyncCratesPacket(gson.toJson(root));
    }
}