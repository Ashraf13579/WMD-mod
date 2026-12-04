package com.ashraf.wmd;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class EjectedCanopyRenderer extends EntityRenderer<EjectedCanopyEntity> {

    private static final float PX = 1.0F / 16.0F;

    private static final float[][] CANOPY_MID = { { 33.0F, 0.5F }, { 34.9F, 1.0F }, { 34.2F, 0.7F }, { 34.3F, 8.8F }, { 40.0F, -62.0F }, { 31.8F, -3.0F } };

    public EjectedCanopyRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override
    public void render(EjectedCanopyEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        MeshModel mesh = MeshModel.named(e.modular() ? JetCockpitBlockEntity.KIT_MESH[Math.floorMod(e.kit(), JetCockpitBlockEntity.KIT_MESH.length)] : e.tandem() ? "jet_cockpit_tandem" : "jet_cockpit");
        boolean su34 = e.modular() && JetCockpitBlockEntity.frameKit(e.kit());
        String bone = su34 ? "m_canopy__canopy" : e.modular() ? "canopy_m" : "canopy";
        if (!mesh.has(bone)) return;
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(pt, e.yRotO, e.getYRot()) + 180.0F));
        ps.mulPose(Axis.XP.rotationDegrees(e.tumble(pt)));
        if (e.modular()) {
            ps.mulPose(Axis.YP.rotationDegrees(180.0F));
            float[] mid = CANOPY_MID[Math.floorMod(e.kit(), CANOPY_MID.length)];
            ps.translate(0.0F, -mid[0] * PX, -mid[1] * PX);
        } else ps.translate(0.0F, -22.0F * PX, (float) (-(e.tandem() ? 29.0 : 13.0) * PX));
        mesh.draw(bone, ps.last(), buffers, light, OverlayTexture.NO_OVERLAY);
        int[] t = JetCockpitRenderer.GLASS_TINT[Math.max(0, Math.min(2, e.tint()))];
        mesh.drawTinted(su34 ? "m_glass__canopy" : "glass", ps.last(), buffers, light, OverlayTexture.NO_OVERLAY, t[0], t[1], t[2], t[3], false);
        ps.popPose();
        super.render(e, yaw, pt, ps, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(EjectedCanopyEntity e) { return ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "textures/mesh/jet_cockpit_mesh.png"); }
}
