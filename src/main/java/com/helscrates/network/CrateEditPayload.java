package com.helscrates.network;

import com.helscrates.HelsCrates;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CrateEditPayload(String crateId, String configJson) implements CustomPacketPayload {

    // Keep this consistent with your other payloads
    public static final Type<CrateEditPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "crate_edit"));

    // Adjust if you expect very large configs
    private static final int MAX_ID_LEN = 256;
    private static final int MAX_JSON_LEN = 2_000_000;

    public static final StreamCodec<RegistryFriendlyByteBuf, CrateEditPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, pkt) -> {
                        buf.writeUtf(pkt.crateId(), MAX_ID_LEN);
                        buf.writeUtf(pkt.configJson(), MAX_JSON_LEN);
                    },
                    buf -> new CrateEditPayload(
                            buf.readUtf(MAX_ID_LEN),
                            buf.readUtf(MAX_JSON_LEN)
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}