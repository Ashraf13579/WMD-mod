package com.ashraf.wmd;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

public class DetachedAirframeRenderer extends EntityRenderer<DetachedAirframeEntity> {

    private static final String[] OUTER_BONES = { "skin_outer", "skin_outer_top", "lead_outer", "tip", "aileron", "aileron_r", "flap_r", "drag_up", "drag_dn" };

    public DetachedAirframeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(DetachedAirframeEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        MeshModel mesh = MeshModel.named(e.modelName());
        if (!mesh.hasAny()) return;
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(e.spinX));
        ps.mulPose(Axis.YP.rotationDegrees(e.spinY));
        ps.mulPose(Axis.ZP.rotationDegrees(e.spinZ));
        if (e.mirror()) ps.scale(-1.0F, 1.0F, 1.0F);
        String name = e.modelName();
        float xOff = name.equals("mod_b2_wing") ? -5.5F : name.equals("mod_wing_nighthawk") ? -1.5F : name.startsWith("mod_wing_") ? -2.5F : name.equals("mod_canard") ? -1.2F : name.equals("mod_intake_side") ? -0.6F : 0.0F;
        ps.translate(xOff, -0.5F, 0.0F);
        int pri = e.primaryRgb(), acc = e.accentRgb(), trm = e.trimRgb();
        for (String bone : OUTER_BONES) {
            if (!mesh.has(bone) || bone.equals("aileron") && mesh.has("aileron_r")) continue;
            int tint = bone.startsWith("lead") || bone.equals("tip") ? (acc != 0 ? acc : pri)
                    : bone.startsWith("aileron") ? (trm != 0 ? trm : pri) : pri;
            if (tint != 0) mesh.drawColored(bone, ps.last(), buffers, light, OverlayTexture.NO_OVERLAY, (tint >> 16) & 255, (tint >> 8) & 255, tint & 255);
            else mesh.draw(bone, ps.last(), buffers, light, OverlayTexture.NO_OVERLAY);
        }
        ps.popPose();
        super.render(e, yaw, pt, ps, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(DetachedAirframeEntity e) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
