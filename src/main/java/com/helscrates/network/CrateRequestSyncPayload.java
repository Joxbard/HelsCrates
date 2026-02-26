package com.helscrates.network;

import com.helscrates.HelsCrates;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CrateRequestSyncPayload() implements CustomPacketPayload {

    public static final Type<CrateRequestSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "crate_request_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CrateRequestSyncPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, pkt) -> {},               // nothing to write
                    buf -> new CrateRequestSyncPayload()
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}