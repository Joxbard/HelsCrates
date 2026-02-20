package com.helscrates.network;

import com.helscrates.HelsCrates;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CrateOpenPayload(BlockPos pos, String crateId) implements CustomPacketPayload {
    
    public static final CustomPacketPayload.Type<CrateOpenPayload> TYPE = 
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "crate_open"));
    
    public static final StreamCodec<RegistryFriendlyByteBuf, CrateOpenPayload> STREAM_CODEC = 
        StreamCodec.of(
            CrateOpenPayload::encode,
            CrateOpenPayload::new
        );
    
    public CrateOpenPayload(RegistryFriendlyByteBuf buf) {
        this(buf.readBlockPos(), buf.readUtf());
    }
    
    public static void encode(RegistryFriendlyByteBuf buf, CrateOpenPayload payload) {
        buf.writeBlockPos(payload.pos);
        buf.writeUtf(payload.crateId);
    }
    
    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
