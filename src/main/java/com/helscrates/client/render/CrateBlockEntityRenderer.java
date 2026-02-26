package com.helscrates.client.render;

import com.helscrates.block.CrateBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class CrateBlockEntityRenderer implements BlockEntityRenderer<CrateBlockEntity> {

    public CrateBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(CrateBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {

        Level level = be.getLevel();
        if (level == null) return;

        BlockState state = be.getBlockState();
        if (state == null) return;

        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        ModelBlockRenderer modelRenderer = mc.getBlockRenderer().getModelRenderer();

        BlockPos pos = be.getBlockPos();
        long seed = state.getSeed(pos);
        RandomSource rand = RandomSource.create(seed);

        poseStack.pushPose();

        // IMPORTANT: Use the model’s render types (solid/cutout/translucent) and get a VertexConsumer for each
        for (RenderType rt : model.getRenderTypes(state, rand, net.neoforged.neoforge.client.model.data.ModelData.EMPTY)) {
            modelRenderer.renderModel(
                    poseStack.last(),
                    buffer.getBuffer(rt),
                    state,
                    model,
                    1.0f, 1.0f, 1.0f,
                    packedLight,
                    OverlayTexture.NO_OVERLAY,
                    net.neoforged.neoforge.client.model.data.ModelData.EMPTY,
                    rt
            );
        }

        poseStack.popPose();
    }
}