package com.ashraf.wmd;

import java.util.Map;
import java.util.Set;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.state.BlockState;

public class JetCockpitRenderer extends StagedUnitRenderer<JetCockpitBlockEntity> {

    @Override public int getViewDistance() { return Balance.JET_VIEW_DISTANCE; }

    static final int[][] GLASS_TINT = { { 120, 132, 146, 150 }, { 225, 240, 250, 92 }, { 255, 196, 92, 140 } };

    private static final Set<String> ATTACH = Set.of("housing", "base", "glass");
    private final String name;
    private BlockState skin;
    private int tint;
    private boolean ejected;

    private static final Set<String> FRAMED_KEEP = Set.of("glass", "canopy", "canopy_m", "stick", "throttle", "mfd_l", "mfd_r", "hud", "wso",
            "sweep", "lockbox", "caution", "rwr_arrow", "seat", "seat2", "seat_wso");
    private boolean framed;

    private boolean cabin;
    private final java.util.Map<AirframeType, JetFrameRenderer> frames = new java.util.EnumMap<>(AirframeType.class);

    private static boolean framed(JetCockpitBlockEntity be) { return be.framedShown() && JetFrames.installed(be.frameType()); }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(JetCockpitBlockEntity be) {
        return framed(be) ? new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(20.0, 6.0, 20.0) : super.getRenderBoundingBox(be);
    }

    public JetCockpitRenderer(String name, int cells) {
        super(name, 3, cells);
        this.name = name;
    }

    @Override protected Set<String> attachBones() { return ATTACH; }
    @Override protected boolean drawsItself(String bone) { return "glass".equals(bone) || (skin != null && "housing".equals(bone)) || (framed && (cabin || !FRAMED_KEEP.contains(bone))); }

    @Override
    public void render(JetCockpitBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        skin = be.copyShown();
        tint = be.tintShown();
        ejected = be.ejectedShown();
        framed = framed(be);
        cabin = framed && be.frameType().cabin != null;
        try {
            if (framed) {
                JetFrameRenderer frame = frames.computeIfAbsent(be.frameType(), JetFrameRenderer::new);
                JetFrames.cover(be);
                ClientFarJets.drawn(be.getBlockPos());
                frame.corner(cornerSet ? corner : poseStack.last().pose());
                poseStack.pushPose();
                if (be.b2() || be.tandem()) {
                    net.minecraft.core.Direction fwd = be.getBlockState().getValue(MachineBlock.FACING).getOpposite();
                    poseStack.translate(fwd.getStepX() * 0.5F, 0.0F, fwd.getStepZ() * 0.5F);
                }
                try {
                    frame.render(be, partialTick, poseStack, buffers, light, overlay);
                } finally {
                    frame.clearCorner();
                }
                poseStack.popPose();
            }
            super.render(be, partialTick, poseStack, buffers, light, overlay);
        } finally {
            skin = null;
            framed = false;
            cabin = false;
            cornerSet = false;
        }
    }

    private final Matrix4f corner = new Matrix4f();
    private boolean cornerSet;
    protected void markCorner(PoseStack ps) { corner.set(ps.last().pose()); cornerSet = true; }

    @Override
    protected void drawAttached(JetCockpitBlockEntity be, Map<String, Matrix4f> poses, Map<String, Matrix3f> normals, MultiBufferSource buffers, int light, int overlay) {
        if (cabin) return;
        MeshModel mesh = MeshModel.named(name);
        if (skin != null && !framed && poses.containsKey("housing"))
            CopycatSkin.draw(mesh, "housing", poses.get("housing"), normals.get("housing"), skin, be.getLevel(), be.getBlockPos(), buffers, light, overlay);
        boolean podOn = be.hudLitShown() && ClientPodPage.pageOn(be);
        if (poses.containsKey("housing") && be.hudLitShown() && ClientPodPage.pageOn(be)) ClientPodPage.draw(be, name, poses.get("housing"), buffers);
        else if (podOn && poses.containsKey("base")) ClientPodPage.draw(be, name, poses.get("base"), buffers);
        Matrix4f basePose = poses.containsKey("housing") ? poses.get("housing") : poses.get("base");
        if (basePose != null && name.startsWith("mod_cockpit_") && !be.b2()) drawModMfds(be, name, basePose, buffers, podOn);
        if (!ejected && poses.containsKey("glass")) {
            PoseStack ps = new PoseStack();
            ps.last().pose().set(poses.get("glass"));
            ps.last().normal().set(normals.get("glass"));
            int[] t = GLASS_TINT[Math.max(0, Math.min(2, tint))];
            mesh.drawTinted("glass", ps.last(), buffers, light, overlay, t[0], t[1], t[2], t[3], false);
        }
    }

    private static void drawModMfds(JetCockpitBlockEntity be, String model, Matrix4f base, MultiBufferSource buffers, boolean podOn) {
        boolean lit = be.hudLitShown();
        float z = (model.contains("tandem") ? -18.55F : -12.55F) / 16.0F;
        double t = (be.getLevel() != null ? be.getLevel().getGameTime() : 0L) * 0.12;
        var bg = buffers.getBuffer(net.minecraft.client.renderer.RenderType.textBackground());
        var font = net.minecraft.client.Minecraft.getInstance().font;
        int full = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;

        Matrix4f ml = mfdMatrix(base, -3.1F / 16.0F, 25.4F / 16.0F, z, 2.08F / 16.0F, 1.78F / 16.0F);
        mfdRect(bg, ml, 0, 0, 100, 86, lit ? 0xF206180C : 0xF2090D10);
        mfdRect(bg, ml, 2, 2, 98, 4, lit ? 0xFF1A8F4A : 0xFF283038);
        mfdRect(bg, ml, 2, 82, 98, 84, lit ? 0xFF1A8F4A : 0xFF283038);
        if (lit) {

            mfdRect(bg, ml, 14, 18, 86, 20, 0x661A8F4A);
            mfdRect(bg, ml, 26, 42, 74, 44, 0x661A8F4A);
            float sweepX = 50.0F + 36.0F * (float) Math.sin(t);
            mfdRect(bg, ml, sweepX - 1.5F, 12, sweepX + 1.5F, 76, 0xFF42FF88);
            CockpitHudPayload hud = ClientCockpitBridge.hud();
            boolean locked = hud != null && hud.locked();
            if (locked) mfdRect(bg, ml, 42, 34, 58, 48, 0xFFFF5533);
            font.drawInBatch(locked ? "LOCK" : "SCAN", 6, 6, locked ? 0xFFFF6644 : 0xFF55FF99, false, ml, buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, full);
        }

        if (!podOn) {
            Matrix4f mr = mfdMatrix(base, 3.1F / 16.0F, 25.4F / 16.0F, z, 2.08F / 16.0F, 1.78F / 16.0F);
            mfdRect(bg, mr, 0, 0, 100, 86, lit ? 0xF206141C : 0xF2090D10);
            mfdRect(bg, mr, 2, 2, 98, 4, lit ? 0xFF2AA6D8 : 0xFF283038);
            mfdRect(bg, mr, 2, 82, 98, 84, lit ? 0xFF2AA6D8 : 0xFF283038);
            if (lit) {
                float bearing = ClientCockpitBridge.threatBearing(be.getBlockPos());
                boolean threat = !Float.isNaN(bearing);
                mfdRect(bg, mr, 32, 36, 68, 38, 0x662AA6D8);
                mfdRect(bg, mr, 49, 20, 51, 56, 0x662AA6D8);
                if (threat) {
                    double rad = Math.toRadians(bearing);
                    float tx = 50.0F + 24.0F * (float) Math.sin(rad), ty = 38.0F - 18.0F * (float) Math.cos(rad);
                    mfdRect(bg, mr, tx - 4, ty - 4, tx + 4, ty + 4, 0xFFFF3333);
                }
                ApHudPayload ap = ClientAutopilotBridge.hud(be.getBlockPos());
                boolean apOn = ap != null && ap.mode() != Autopilot.OFF && ap.mode() != Autopilot.PARKED;
                font.drawInBatch(apOn ? "AP ON" : "AP RDY", 6, 6, apOn ? 0xFF55FF99 : 0xFF66CCFF, false, mr, buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, full);
                font.drawInBatch(threat ? "RWR!" : "RWR OK", 6, 66, threat ? 0xFFFF4444 : 0xFF66CCFF, false, mr, buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, full);
            }
        }
    }

    private static Matrix4f mfdMatrix(Matrix4f base, float cx, float cy, float cz, float hw, float hh) {
        float s = (hw * 2.0F) / 100.0F;
        return new Matrix4f(base).translate(cx - hw, cy + hh, cz)
                .mul(new Matrix4f().set(new float[] { s, 0, 0, 0, 0, -s, 0, 0, 0, 0, s, 0, 0, 0, 0, 1 }));
    }

    private static void mfdRect(com.mojang.blaze3d.vertex.VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int argb) {
        int a = (argb >>> 24) & 255, r = (argb >>> 16) & 255, g = (argb >>> 8) & 255, b = argb & 255, l = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;
        vc.addVertex(m, x0, y1, 0.0F).setColor(r, g, b, a).setLight(l);
        vc.addVertex(m, x1, y1, 0.0F).setColor(r, g, b, a).setLight(l);
        vc.addVertex(m, x1, y0, 0.0F).setColor(r, g, b, a).setLight(l);
        vc.addVertex(m, x0, y0, 0.0F).setColor(r, g, b, a).setLight(l);
    }
}
