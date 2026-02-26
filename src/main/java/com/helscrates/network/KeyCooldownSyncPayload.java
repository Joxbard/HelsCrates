package com.helscrates.network;

import com.helscrates.HelsCrates;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record KeyCooldownSyncPayload(ResourceLocation itemId, int remainingTicks) implements CustomPacketPayload {

    public static final Type<KeyCooldownSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HelsCrates.MOD_ID, "key_cooldown_sync"));

    public static final StreamCodec<FriendlyByteBuf, KeyCooldownSyncPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, msg) -> {
                        buf.writeResourceLocation(msg.itemId());
                        buf.writeVarInt(Math.max(0, msg.remainingTicks()));
                    },
                    (buf) -> new KeyCooldownSyncPayload(
                            buf.readResourceLocation(),
                            Math.max(0, buf.readVarInt())
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}