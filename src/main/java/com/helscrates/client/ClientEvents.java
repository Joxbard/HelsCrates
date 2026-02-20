package com.helscrates.client;

import com.helscrates.HelsCrates;
import com.helscrates.block.CrateBlock;
import com.helscrates.config.CrateDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = HelsCrates.MOD_ID, value = Dist.CLIENT)
public class ClientEvents {
    
    @SubscribeEvent
    public static void onMouseClick(InputEvent.MouseButton.Pre event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return;
        if (event.getAction() != GLFW.GLFW_PRESS) return;
        
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        
        if (mc.player.isShiftKeyDown()) {
            var hitResult = mc.hitResult;
            if (hitResult != null && hitResult.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                BlockPos pos = ((BlockHitResult) hitResult).getBlockPos();
                BlockState state = mc.level.getBlockState(pos);
                
                if (state.getBlock() instanceof CrateBlock crateBlock) {
                    String crateId = crateBlock.getCrateId();
                    CrateDefinition definition = crateBlock.getDefinition();
                    
                    mc.setScreen(new CratePreviewScreen(crateId, definition));
                    event.setCanceled(true);
                }
            }
        }
    }
}
