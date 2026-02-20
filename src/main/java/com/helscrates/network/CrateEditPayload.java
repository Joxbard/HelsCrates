package com.helscrates.network;

import com.helscrates.HelsCrates;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CrateEditPayload(String crateId, String configJson) implements CustomPacketPayload {
    
    public static final CustomPacketPayload.Type<CrateEditPayload> TYPE = 
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "crate_edit"));
    
    public static final StreamCodec<RegistryFriendlyByteBuf, CrateEditPayload> STREAM_CODEC = 
        StreamCodec.of(
            CrateEditPayload::encode,
            CrateEditPayload::new
        );
    
    public CrateEditPayload(RegistryFriendlyByteBuf buf) {
        this(buf.readUtf(), buf.readUtf());
    }
    
    public static void encode(RegistryFriendlyByteBuf buf, CrateEditPayload payload) {
        buf.writeUtf(payload.crateId);
        buf.writeUtf(payload.configJson);
    }
    
    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
