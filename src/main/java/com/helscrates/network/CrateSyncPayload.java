package com.helscrates.network;

import com.helscrates.HelsCrates;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CrateSyncPayload(String allCratesJson) implements CustomPacketPayload {

    public static final Type<CrateSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "crate_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CrateSyncPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, pkt) -> buf.writeUtf(pkt.allCratesJson(), 2_000_000),
                    buf -> new CrateSyncPayload(buf.readUtf(2_000_000))
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}