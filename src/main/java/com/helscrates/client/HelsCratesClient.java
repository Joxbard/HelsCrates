package com.helscrates.client;

import com.helscrates.HelsCrates;
import com.helscrates.client.render.CrateBlockEntityRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

public final class HelsCratesClient {
    private HelsCratesClient() {}

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(HelsCratesClient::onRegisterRenderers);
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                HelsCrates.CRATE_BLOCK_ENTITY.get(),
                CrateBlockEntityRenderer::new
        );
    }
}