package com.helscrates.network;

import com.helscrates.HelsCrates;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CratePreviewPayload(BlockPos pos, String crateId) implements CustomPacketPayload {
    
    public static final CustomPacketPayload.Type<CratePreviewPayload> TYPE = 
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "crate_preview"));
    
    public static final StreamCodec<RegistryFriendlyByteBuf, CratePreviewPayload> STREAM_CODEC = 
        StreamCodec.of(
            CratePreviewPayload::encode,
            CratePreviewPayload::new
        );
    
    public CratePreviewPayload(RegistryFriendlyByteBuf buf) {
        this(buf.readBlockPos(), buf.readUtf());
    }
    
    public static void encode(RegistryFriendlyByteBuf buf, CratePreviewPayload payload) {
        buf.writeBlockPos(payload.pos);
        buf.writeUtf(payload.crateId);
    }
    
    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
