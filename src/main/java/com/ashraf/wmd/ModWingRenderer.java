package com.ashraf.wmd;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;

public class ModWingRenderer extends StagedUnitRenderer<ModWingBlockEntity> {

    @Override public int getViewDistance() { return Balance.JET_VIEW_DISTANCE; }

    private final boolean canMirror;

    public ModWingRenderer(ModWingBlock.Kind kind) {
        super(kind.id, kind.y1 - kind.y0 + 1, 7);
        this.canMirror = kind.mirrorable;
    }

    @Override
    public void render(ModWingBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        boolean down = be.getBlockState().getBlock() instanceof ModWingBlock mb && mb.kind.lowered();
        if (down) { poseStack.pushPose(); poseStack.translate(0.0F, -1.0F, 0.0F); }
        boolean mirror = canMirror && be.getBlockState().hasProperty(WingParts.MIRROR) && be.getBlockState().getValue(WingParts.MIRROR);
        if (mirror) {
            poseStack.pushPose();

            if (be.getBlockState().getValue(MachineBlock.FACING).getAxis() == net.minecraft.core.Direction.Axis.Z) {
                poseStack.translate(1.0F, 0.0F, 0.0F);
                poseStack.scale(-1.0F, 1.0F, 1.0F);
            } else {
                poseStack.translate(0.0F, 0.0F, 1.0F);
                poseStack.scale(1.0F, 1.0F, -1.0F);
            }
            super.render(be, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
            poseStack.popPose();
        } else {
            super.render(be, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
        }
        if (down) poseStack.popPose();
    }
}
