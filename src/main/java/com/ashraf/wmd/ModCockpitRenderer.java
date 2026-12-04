package com.ashraf.wmd;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;

public class ModCockpitRenderer extends JetCockpitRenderer {

    public ModCockpitRenderer() { super("mod_cockpit_hull", 3); }
    public ModCockpitRenderer(String mesh, int len) { super(mesh, len); }

    @Override
    public void render(JetCockpitBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        net.minecraft.core.Direction fwd = be.getBlockState().getValue(MachineBlock.FACING).getOpposite();
        markCorner(poseStack);
        poseStack.pushPose();
        if (be.tandem() || be.b2()) poseStack.translate(0.5F + fwd.getStepX() * 1.5F, 0.0F, 0.5F + fwd.getStepZ() * 1.5F);
        else poseStack.translate(0.5F + fwd.getStepX(), 0.0F, 0.5F + fwd.getStepZ());
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        super.render(be, partialTick, poseStack, buffers, light, overlay);
        poseStack.popPose();
    }
}
