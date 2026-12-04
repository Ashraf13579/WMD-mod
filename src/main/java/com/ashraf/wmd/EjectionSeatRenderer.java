package com.ashraf.wmd;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class EjectionSeatRenderer extends EntityRenderer<EjectionSeatEntity> {

    private static final float PX = 1.0F / 16.0F;

    public EjectionSeatRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override
    public void render(EjectionSeatEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        MeshModel mesh = MeshModel.named(e.modular() ? JetCockpitBlockEntity.KIT_MESH[Math.floorMod(e.kit(), JetCockpitBlockEntity.KIT_MESH.length)] : e.tandem() ? "jet_cockpit_tandem" : "jet_cockpit");
        boolean wso = e.modular() && e.back() && e.kit() == JetCockpitBlockEntity.KIT_TANDEM;
        boolean b2 = e.modular() && e.kit() == JetCockpitBlockEntity.KIT_B2;
        boolean su34 = e.modular() && e.kit() == JetCockpitBlockEntity.KIT_SU34;
        String bone = su34 ? (e.back() ? "m_seat2__fuse_front" : "m_seat__fuse_front") : wso ? "seat_wso" : e.back() && (!e.modular() || b2) ? "seat2" : "seat";
        double d = e.tandem() && !e.back() ? 32.0 : 0.0;
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(pt, e.yRotO, e.getYRot()) + 180.0F));
        if (mesh.has(bone)) {
            ps.pushPose();
            if (e.modular()) {
                float px = b2 ? (e.back() ? 7.2F : -7.2F) : 0.0F;
                float py = wso ? 26.0F : 24.0F, pz = b2 ? 15.0F : wso ? 13.0F : e.kit() == JetCockpitBlockEntity.KIT_TANDEM ? -5.0F : 4.0F;
                if (su34) { px = e.back() ? 6.5F : -6.5F; py = 31.0F; pz = -54.0F; }
                ps.mulPose(Axis.YP.rotationDegrees(180.0F));
                ps.translate(-px * PX, -(py - 7.0F) * PX, -pz * PX);
            } else ps.translate(0.0F, -4.0F * PX, (float) (-(d + 4.0) * PX));
            mesh.draw(bone, ps.last(), buffers, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
        float open = e.chuteOpen(pt);
        MeshModel chute = MeshModel.named("eject_chute");
        if (open > 0.0F && chute.has("chute")) {
            ps.pushPose();
            ps.translate(0.0F, 24.0F * PX, 0.0F);
            float sway = (float) Math.sin((e.tickCount + pt) * 0.07) * 6.0F * open;
            ps.mulPose(Axis.ZP.rotationDegrees(sway));
            float up = Math.min(1.0F, open * 2.0F), spread = 0.15F + 0.85F * Math.max(0.0F, open * 2.0F - 1.0F);
            ps.scale(spread, up, spread);
            chute.draw("chute", ps.last(), buffers, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
        ps.popPose();
        super.render(e, yaw, pt, ps, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(EjectionSeatEntity e) { return ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "textures/mesh/jet_cockpit_mesh.png"); }
}
