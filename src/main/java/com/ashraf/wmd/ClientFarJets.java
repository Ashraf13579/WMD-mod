package com.ashraf.wmd;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = Wmd.MODID, value = Dist.CLIENT)
final class ClientFarJets {

    private ClientFarJets() {}

    private static final long STALE_MS = 1_000L;

    private record Far(FarJetPayload p, long at) {}
    private record FarCraft(FarCraftPayload p, long at) {}

    private static final Map<UUID, Far> JETS = Statics.client(new HashMap<>());
    private static final Map<UUID, FarCraft> CRAFTS = Statics.client(new HashMap<>());
    private static final Map<UUID, int[]> CRAFT_BOXES = Statics.client(new HashMap<>());

    private static final Map<Long, Long> DRAWN = Statics.client(new HashMap<>());
    private static MultiBufferSource.BufferSource buffers;

    static void receive(FarJetPayload p) { JETS.put(p.ship(), new Far(p, Util.getMillis())); }

    static void receiveCraft(FarCraftPayload p) {
        if (p.boxes().length > 0) CRAFT_BOXES.put(p.ship(), p.boxes());
        CRAFTS.put(p.ship(), new FarCraft(p, Util.getMillis()));
    }

    static void drawn(BlockPos cockpit) {
        if (DRAWN.size() > 1024) DRAWN.clear();
        DRAWN.put(cockpit.asLong(), JetFrames.now());
    }

    @SubscribeEvent
    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || (JETS.isEmpty() && CRAFTS.isEmpty())) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = Util.getMillis();
        JETS.values().removeIf(f -> now - f.at() > STALE_MS);
        CRAFTS.values().removeIf(f -> now - f.at() > STALE_MS);
        if (JETS.isEmpty() && CRAFTS.isEmpty()) return;
        if (buffers == null) buffers = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
        Vec3 cam = event.getCamera().getPosition();
        double limit = mc.gameRenderer.getDepthFar() * 0.8;
        float fogStart = RenderSystem.getShaderFogStart(), fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1.0E8F);
        RenderSystem.setShaderFogEnd(2.0E8F);
        try {
            if (!JETS.isEmpty()) {
                for (Far f : JETS.values()) draw(event.getPoseStack(), f, cam, limit, now);
                buffers.endBatch();
            }
            if (!CRAFTS.isEmpty()) drawCrafts(event, mc, cam, limit, now);
        } finally {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
        }
    }

    private static void drawCrafts(RenderLevelStageEvent event, Minecraft mc, Vec3 cam, double limit, long now) {
        double localLimit = mc.options.getEffectiveRenderDistance() * 16.0 - 16.0;
        com.mojang.blaze3d.vertex.BufferBuilder bb = null;
        for (FarCraft fc : CRAFTS.values()) {
            FarCraftPayload p = fc.p();
            int[] boxes = CRAFT_BOXES.get(p.ship());
            if (boxes == null || boxes.length < 7) continue;
            double t = (now - fc.at()) / 1000.0;
            double rx = p.x() + p.vx() * t - cam.x, ry = p.y() + p.vy() * t - cam.y, rz = p.z() + p.vz() * t - cam.z;
            double d = Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (d > Balance.JETFAR_RANGE * 1.1) continue;
            if (d < localLimit && ShipFrame.craftBox(mc.level, p.ship()) != null) continue;
            float k = (float) (d > limit ? limit / d : 1.0);
            float[] a = p.axes();
            Matrix4f pose = new Matrix4f(a[0] * k, a[1] * k, a[2] * k, 0.0F, a[3] * k, a[4] * k, a[5] * k, 0.0F, a[6] * k, a[7] * k, a[8] * k, 0.0F,
                    (float) rx * k, (float) ry * k, (float) rz * k, 1.0F);
            if (bb == null) bb = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i + 6 < boxes.length; i += 7) {
                emitBox(bb, pose, boxes[i] - 0.5F, boxes[i + 1] - 0.5F, boxes[i + 2] - 0.5F, boxes[i + 3] - 0.5F, boxes[i + 4] - 0.5F, boxes[i + 5] - 0.5F, boxes[i + 6]);
            }
        }
        if (bb == null) return;
        com.mojang.blaze3d.vertex.MeshData md = bb.build();
        if (md == null) return;
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        Matrix4f prevMv = new Matrix4f(RenderSystem.getModelViewMatrix());
        RenderSystem.getModelViewMatrix().set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(md);
        RenderSystem.getModelViewMatrix().set(prevMv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
    }

    private static void emitBox(com.mojang.blaze3d.vertex.BufferBuilder bb, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        quad(bb, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b);
        quad(bb, m, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, r / 2, g / 2, b / 2);
        quad(bb, m, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, r * 4 / 5, g * 4 / 5, b * 4 / 5);
        quad(bb, m, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, r * 4 / 5, g * 4 / 5, b * 4 / 5);
        quad(bb, m, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, r * 3 / 5, g * 3 / 5, b * 3 / 5);
        quad(bb, m, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, r * 3 / 5, g * 3 / 5, b * 3 / 5);
    }

    private static void quad(com.mojang.blaze3d.vertex.BufferBuilder bb, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, int r, int g, int b) {
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, 255);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, 255);
        bb.addVertex(m, x2, y2, z2).setColor(r, g, b, 255);
        bb.addVertex(m, x3, y3, z3).setColor(r, g, b, 255);
    }

    private static void draw(PoseStack ps, Far f, Vec3 cam, double limit, long now) {
        FarJetPayload p = f.p();
        Long real = DRAWN.get(p.cockpit().asLong());
        if (real != null && JetFrames.now() - real <= 2) return;
        if (p.frame() < 0 || p.frame() >= AirframeType.values().length) return;
        double t = (now - f.at()) / 1000.0;
        Vec3 rel = new Vec3(p.x() + p.vx() * t - cam.x, p.y() + p.vy() * t - cam.y, p.z() + p.vz() * t - cam.z);
        double d = rel.length();
        if (d > Balance.JETFAR_RANGE * 1.1) return;
        MeshModel mesh = MeshModel.named(AirframeType.values()[p.frame()].mesh);
        if (!mesh.hasAny()) return;
        float k = (float) (d > limit ? limit / d : 1.0);
        float[] a = p.axes();
        Matrix4f pose = new Matrix4f(a[0] * k, a[1] * k, a[2] * k, 0.0F, a[3] * k, a[4] * k, a[5] * k, 0.0F, a[6] * k, a[7] * k, a[8] * k, 0.0F,
                (float) rel.x * k, (float) rel.y * k, (float) rel.z * k, 1.0F);
        Set<String> fitted = new HashSet<>();
        for (String id : p.upgrades().split(",")) if (!id.isEmpty()) fitted.add(id);
        ps.pushPose();
        ps.last().pose().mul(pose);
        ps.last().normal().mul(new Matrix3f(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7], a[8]));
        mesh.drawAll(ps.last(), buffers, LightTexture.pack(0, 15), OverlayTexture.NO_OVERLAY, b -> JetConsoleScreen.skipFrameBone(b, fitted));
        ps.popPose();
    }
}
