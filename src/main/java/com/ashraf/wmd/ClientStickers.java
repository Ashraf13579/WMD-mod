package com.ashraf.wmd;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ClientStickers {

    private ClientStickers() {}

    private static final float OFFSET = 0.2F / 16.0F;

    private static final Map<String, ResourceLocation> TEX_CACHE = Statics.client(new HashMap<>());
    private static final Set<String> REQUESTED = Statics.client(new HashSet<>());
    private static final List<StickerStore.Summary> PLAYER_LIST = Statics.client(new ArrayList<>());

    private static Runnable onListUpdated;

    public static void setListListener(Runnable r) { onListUpdated = r; }
    public static List<StickerStore.Summary> playerList() { return PLAYER_LIST; }

    public static void onData(StickerPayloads.Data p) {
        if (p.id() == null || p.id().isEmpty() || !StickerStore.validPng(p.png())) return;
        REQUESTED.remove(p.id());
        registerPng(p.id(), p.png());
    }

    public static void onList(StickerPayloads.ListSync p) {
        PLAYER_LIST.clear();
        PLAYER_LIST.addAll(p.items());
        for (StickerStore.Summary s : p.items()) {
            textureOf(s.id());
        }
        if (p.selectId() != null && !p.selectId().isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof StickerScreen ss) ss.onUploaded(p.selectId());
        }
        if (onListUpdated != null) onListUpdated.run();
    }

    public static ResourceLocation textureOf(String id) {
        if (id == null || id.isEmpty()) return null;
        ResourceLocation rl = TEX_CACHE.get(id);
        if (rl != null) return rl;
        if (StickerStore.isBuiltin(id)) {
            NativeImage img = buildBuiltin(id);
            return registerNative(id, img);
        }
        if (REQUESTED.add(id)) {
            PacketDistributor.sendToServer(new StickerPayloads.Request(id));
        }
        return null;
    }

    private static ResourceLocation registerPng(String id, byte[] png) {
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
            return registerNative(id, img);
        } catch (Exception e) {
            return null;
        }
    }

    private static ResourceLocation registerNative(String id, NativeImage img) {
        if (img == null) return null;
        String safe = id.replaceAll("[^a-z0-9_]", "_");
        DynamicTexture dt = new DynamicTexture(img);
        ResourceLocation rl = Minecraft.getInstance().getTextureManager().register("wmd_st_" + safe, dt);
        TEX_CACHE.put(id, rl);
        return rl;
    }

    public static void drawBlockDecals(PaintState ps, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (ps == null || !ps.hasDecals()) return;
        drawDecalsOnBox(ps, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, poseStack, buffers, light, overlay);
    }

    public static void drawDecalsOnBox(PaintState ps, float x0, float y0, float z0, float x1, float y1, float z1,
                                       PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (ps == null || !ps.hasDecals()) return;
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        float cx = (x0 + x1) * 0.5F, cy = (y0 + y1) * 0.5F, cz = (z0 + z1) * 0.5F;
        for (PaintState.Decal d : ps.shownDecals()) {
            if (d.onJet()) continue;
            ResourceLocation tex = textureOf(d.stickerId());
            if (tex == null) continue;
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(tex));
            float half = 0.48F * d.scale();
            Direction f = d.face();

            float[][] c = new float[4][3];
            float nx = f.getStepX(), ny = f.getStepY(), nz = f.getStepZ();
            switch (f) {
                case UP -> {
                    float y = y1 + OFFSET;
                    c[0] = new float[] { cx - half, y, cz - half };
                    c[1] = new float[] { cx - half, y, cz + half };
                    c[2] = new float[] { cx + half, y, cz + half };
                    c[3] = new float[] { cx + half, y, cz - half };
                }
                case DOWN -> {
                    float y = y0 - OFFSET;
                    c[0] = new float[] { cx - half, y, cz + half };
                    c[1] = new float[] { cx - half, y, cz - half };
                    c[2] = new float[] { cx + half, y, cz - half };
                    c[3] = new float[] { cx + half, y, cz + half };
                }
                case NORTH -> {
                    float z = z0 - OFFSET;
                    c[0] = new float[] { cx + half, cy + half, z };
                    c[1] = new float[] { cx + half, cy - half, z };
                    c[2] = new float[] { cx - half, cy - half, z };
                    c[3] = new float[] { cx - half, cy + half, z };
                }
                case SOUTH -> {
                    float z = z1 + OFFSET;
                    c[0] = new float[] { cx - half, cy + half, z };
                    c[1] = new float[] { cx - half, cy - half, z };
                    c[2] = new float[] { cx + half, cy - half, z };
                    c[3] = new float[] { cx + half, cy + half, z };
                }
                case WEST -> {
                    float x = x0 - OFFSET;
                    c[0] = new float[] { x, cy + half, cz - half };
                    c[1] = new float[] { x, cy - half, cz - half };
                    c[2] = new float[] { x, cy - half, cz + half };
                    c[3] = new float[] { x, cy + half, cz + half };
                }
                case EAST -> {
                    float x = x1 + OFFSET;
                    c[0] = new float[] { x, cy + half, cz + half };
                    c[1] = new float[] { x, cy - half, cz + half };
                    c[2] = new float[] { x, cy - half, cz - half };
                    c[3] = new float[] { x, cy + half, cz - half };
                }
            }
            float[][] uvs = { { 0.0F, 0.0F }, { 0.0F, 1.0F }, { 1.0F, 1.0F }, { 1.0F, 0.0F } };
            int rot = d.rot() & 3;
            org.joml.Vector3f n = new org.joml.Vector3f(nx, ny, nz).mul(normal);
            for (int k = 0; k < 4; k++) {
                float[] uv = uvs[(k + rot) & 3];
                vc.addVertex(pose, c[k][0], c[k][1], c[k][2])
                        .setColor(255, 255, 255, 255)
                        .setUv(uv[0], uv[1])
                        .setOverlay(overlay)
                        .setLight(light)
                        .setNormal(n.x, n.y, n.z);
            }
        }
    }

    private static final Map<String, float[]> JET_HITS = Statics.client(new HashMap<>());
    private static final float JET_OFFSET = 0.4F / 16.0F;
    private static final float JET_REACH = 2.0F;

    public static void drawJetDecals(PaintState ps, String mesh, Map<String, Matrix4f> poses, Matrix4f corner, Matrix4f cornerInv,
                                     MultiBufferSource buffers, int light, int overlay) {
        MeshModel mm = MeshModel.named(mesh);
        Matrix3f nrm = new Matrix3f(corner).invert().transpose();
        boolean body = false;
        for (String b : poses.keySet()) if (isBodyBone(b)) { body = true; break; }
        for (PaintState.Decal d : ps.shownDecals()) {
            if (!d.onJet()) continue;
            ResourceLocation tex = textureOf(d.stickerId());
            if (tex == null) continue;
            String key = mesh + "|" + d.px() + "," + d.py() + "," + d.pz() + "|" + d.ox() + "," + d.oy() + "," + d.oz();
            float[] at = JET_HITS.get(key);
            if (at == null) {
                if (!body) continue;
                at = castJet(mm, d, poses, cornerInv);
                if (JET_HITS.size() > 1024) JET_HITS.clear();
                JET_HITS.put(key, at);
            }
            org.joml.Vector3f fn = new org.joml.Vector3f(d.face().getStepX(), d.face().getStepY(), d.face().getStepZ());
            org.joml.Vector3f n, c0;
            if (Float.isNaN(at[0])) { n = new org.joml.Vector3f(fn); c0 = new org.joml.Vector3f(d.px(), d.py(), d.pz()); }
            else { n = new org.joml.Vector3f(at[3], at[4], at[5]); c0 = new org.joml.Vector3f(at[0], at[1], at[2]); }
            c0.add(new org.joml.Vector3f(n).mul(JET_OFFSET));
            org.joml.Quaternionf turn = new org.joml.Quaternionf().rotationTo(fn, n);
            float half = 0.48F * d.scale();
            float[][] corners = faceCorners(d.face(), half);
            float[][] uvs = { { 0.0F, 0.0F }, { 0.0F, 1.0F }, { 1.0F, 1.0F }, { 1.0F, 0.0F } };
            org.joml.Vector3f wn = new org.joml.Vector3f(n).mul(nrm).normalize();
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(tex));
            int rot = d.rot() & 3;
            for (int k = 0; k < 4; k++) {
                org.joml.Vector3f v = new org.joml.Vector3f(corners[k][0], corners[k][1], corners[k][2]).rotate(turn).add(c0);
                float[] uv = uvs[(k + rot) & 3];
                vc.addVertex(corner, v.x, v.y, v.z).setColor(255, 255, 255, 255).setUv(uv[0], uv[1]).setOverlay(overlay).setLight(light).setNormal(wn.x, wn.y, wn.z);
            }
        }
    }

    private static boolean isBodyBone(String b) {
        return b.startsWith("z_") && !b.endsWith("_hurt") && !b.endsWith("_crit") && !b.endsWith("_stub");
    }

    private static float[] castJet(MeshModel mm, PaintState.Decal d, Map<String, Matrix4f> poses, Matrix4f cornerInv) {
        org.joml.Vector3f o = new org.joml.Vector3f(d.ox(), d.oy(), d.oz());
        org.joml.Vector3f dir = new org.joml.Vector3f(d.px(), d.py(), d.pz()).sub(o);
        float len = dir.length();
        if (!(len > 1.0E-4F)) return new float[] { Float.NaN };
        dir.div(len);
        float[] best = { len + JET_REACH, 0.0F, 0.0F, 0.0F };
        Matrix4f rel = new Matrix4f();
        for (Map.Entry<String, Matrix4f> e : poses.entrySet()) {
            if (!isBodyBone(e.getKey())) continue;
            cornerInv.mul(e.getValue(), rel);
            mm.rayHit(e.getKey(), rel, o, dir, best);
        }
        if (best[0] >= len + JET_REACH) return new float[] { Float.NaN };
        org.joml.Vector3f n = new org.joml.Vector3f(best[1], best[2], best[3]);
        if (n.lengthSquared() < 1.0E-12F) return new float[] { Float.NaN };
        n.normalize();
        if (n.dot(dir) > 0.0F) n.negate();
        return new float[] { o.x + dir.x * best[0], o.y + dir.y * best[0], o.z + dir.z * best[0], n.x, n.y, n.z };
    }

    private static float[][] faceCorners(Direction f, float half) {
        return switch (f) {
            case UP -> new float[][] { { -half, 0, -half }, { -half, 0, half }, { half, 0, half }, { half, 0, -half } };
            case DOWN -> new float[][] { { -half, 0, half }, { -half, 0, -half }, { half, 0, -half }, { half, 0, half } };
            case NORTH -> new float[][] { { half, half, 0 }, { half, -half, 0 }, { -half, -half, 0 }, { -half, half, 0 } };
            case SOUTH -> new float[][] { { -half, half, 0 }, { -half, -half, 0 }, { half, -half, 0 }, { half, half, 0 } };
            case WEST -> new float[][] { { 0, half, -half }, { 0, -half, -half }, { 0, -half, half }, { 0, half, half } };
            case EAST -> new float[][] { { 0, half, half }, { 0, -half, half }, { 0, -half, -half }, { 0, half, -half } };
        };
    }

    public static final class WingDecalRenderer implements BlockEntityRenderer<WingSectionBlock.BE> {
        public WingDecalRenderer(BlockEntityRendererProvider.Context ctx) {}

        @Override
        public void render(WingSectionBlock.BE be, float pt, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
            if (!be.paint().hasDecals()) return;
            AABB b = WingSectionBlock.getShapeBase(be.getBlockState()).bounds();
            drawDecalsOnBox(be.paint(), (float) b.minX, (float) b.minY, (float) b.minZ,
                    (float) b.maxX, (float) b.maxY, (float) b.maxZ, ps, buffers, light, OverlayTexture.NO_OVERLAY);
        }
    }

    public static byte[] encodePixels(int[][] argb) {
        int h = argb.length, w = argb[0].length;
        BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) bi.setRGB(x, y, argb[y][x]);
        }
        return toPngBytes(bi);
    }

    public static byte[] importImageFile(File file, boolean removeWhiteBg) {
        try {
            BufferedImage src = ImageIO.read(file);
            if (src == null) return null;
            byte[] png = resizeAndEncode(src, 64, removeWhiteBg);
            if (png != null && png.length <= StickerStore.MAX_BYTES) return png;
            png = resizeAndEncode(src, 32, removeWhiteBg);
            return (png != null && png.length <= StickerStore.MAX_BYTES) ? png : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] resizeAndEncode(BufferedImage src, int size, boolean removeWhiteBg) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int sw = src.getWidth(), sh = src.getHeight();
        float scale = Math.min((float) size / sw, (float) size / sh);
        int dw = Math.max(1, Math.round(sw * scale)), dh = Math.max(1, Math.round(sh * scale));
        int ox = (size - dw) / 2, oy = (size - dh) / 2;
        g.drawImage(src, ox, oy, dw, dh, null);
        g.dispose();
        if (removeWhiteBg) {
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int c = out.getRGB(x, y);
                    int r = (c >> 16) & 255, gr = (c >> 8) & 255, b = c & 255;
                    if (r > 235 && gr > 235 && b > 235) out.setRGB(x, y, 0x00000000);
                }
            }
        }
        return toPngBytes(out);
    }

    private static byte[] toPngBytes(BufferedImage bi) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(bi, "PNG", baos);
            return baos.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private static NativeImage buildBuiltin(String id) {
        NativeImage img = new NativeImage(32, 32, true);
        img.fillRect(0, 0, 32, 32, 0);

        final int WHITE = abgr(255, 232, 236, 240);
        final int NAVY  = abgr(255, 36, 62, 108);
        final int RED   = abgr(255, 198, 46, 46);
        final int CYAN  = abgr(255, 58, 194, 213);
        final int DARK  = abgr(255, 28, 34, 42);
        final int AMBER = abgr(255, 224, 158, 44);

        switch (id) {
            case "builtin:roundel" -> {
                drawDisc(img, 15.5, 15.5, 14.0, NAVY);
                drawDisc(img, 15.5, 15.5, 9.5, WHITE);
                drawDisc(img, 15.5, 15.5, 5.0, RED);
            }
            case "builtin:star" -> {
                drawDisc(img, 15.5, 15.5, 14.0, DARK);
                drawStar(img, 15.5, 15.5, 12.0, 5.0, WHITE);
            }
            case "builtin:chevron" -> {
                for (int y = 4; y < 28; y++) {
                    for (int x = 3; x < 29; x++) {
                        int d = Math.abs(x - 16);
                        int band1 = y - (6 + d);
                        int band2 = y - (14 + d);
                        if ((band1 >= 0 && band1 < 4) || (band2 >= 0 && band2 < 4)) img.setPixelRGBA(x, y, CYAN);
                    }
                }
            }
            case "builtin:shark" -> {

                for (int y = 10; y < 26; y++) {
                    for (int x = 3; x < 29; x++) {
                        double dx = (x - 16) / 13.0, dy = (y - 18) / 7.5;
                        if (dx * dx + dy * dy <= 1.0) {
                            int col = RED;
                            if (y < 14 && (x % 4 < 2)) col = WHITE;
                            if (y > 21 && ((x + 2) % 4 < 2)) col = WHITE;
                            img.setPixelRGBA(x, y, col);
                        }
                    }
                }
                drawDisc(img, 10, 7, 3.0, WHITE);
                drawDisc(img, 10, 7, 1.5, DARK);
            }
            case "builtin:danger" -> {
                for (int y = 4; y < 28; y++) {
                    int half = (y - 4) * 12 / 24;
                    for (int x = 16 - half; x <= 16 + half; x++) {
                        boolean border = (y < 7 || y > 24 || x <= 16 - half + 2 || x >= 16 + half - 2);
                        img.setPixelRGBA(x, y, border ? RED : WHITE);
                    }
                }
                for (int y = 12; y <= 20; y++) img.setPixelRGBA(16, y, DARK);
                img.setPixelRGBA(16, 22, DARK);
            }
            case "builtin:nostep" -> {
                for (int i = 3; i < 29; i++) {
                    img.setPixelRGBA(i, 3, RED); img.setPixelRGBA(i, 4, RED);
                    img.setPixelRGBA(i, 27, RED); img.setPixelRGBA(i, 28, RED);
                    img.setPixelRGBA(3, i, RED); img.setPixelRGBA(4, i, RED);
                    img.setPixelRGBA(27, i, RED); img.setPixelRGBA(28, i, RED);
                }
                for (int i = 6; i < 26; i++) {
                    img.setPixelRGBA(i, i, RED); img.setPixelRGBA(i, i - 1, RED);
                    img.setPixelRGBA(i, 31 - i, RED); img.setPixelRGBA(i, 30 - i, RED);
                }
            }
            case "builtin:stripe" -> {
                for (int y = 0; y < 32; y++) {
                    for (int x = 5; x <= 9; x++) img.setPixelRGBA(x, y, WHITE);
                    for (int x = 13; x <= 18; x++) img.setPixelRGBA(x, y, DARK);
                    for (int x = 22; x <= 26; x++) img.setPixelRGBA(x, y, WHITE);
                }
            }
            case "builtin:kills" -> {
                for (int k = 0; k < 4; k++) {
                    int ox = 4 + k * 7;
                    for (int y = 11; y <= 21; y++) img.setPixelRGBA(ox + 2, y, AMBER);
                    for (int x = ox; x <= ox + 4; x++) img.setPixelRGBA(x, 15, AMBER);
                    for (int x = ox + 1; x <= ox + 3; x++) img.setPixelRGBA(x, 19, AMBER);
                }
            }
            default -> drawDisc(img, 15.5, 15.5, 12.0, WHITE);
        }
        return img;
    }

    private static int abgr(int a, int r, int g, int b) {
        return ((a & 255) << 24) | ((b & 255) << 16) | ((g & 255) << 8) | (r & 255);
    }

    private static void drawDisc(NativeImage img, double cx, double cy, double r, int col) {
        double r2 = r * r;
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                double dx = x - cx, dy = y - cy;
                if (dx * dx + dy * dy <= r2) img.setPixelRGBA(x, y, col);
            }
        }
    }

    private static void drawStar(NativeImage img, double cx, double cy, double outer, double inner, int col) {
        double[] px = new double[10], py = new double[10];
        for (int i = 0; i < 10; i++) {
            double ang = -Math.PI / 2.0 + i * Math.PI / 5.0;
            double rad = (i % 2 == 0) ? outer : inner;
            px[i] = cx + Math.cos(ang) * rad;
            py[i] = cy + Math.sin(ang) * rad;
        }
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                boolean in = false;
                for (int i = 0, j = 9; i < 10; j = i++) {
                    if (((py[i] > y) != (py[j] > y)) && (x < (px[j] - px[i]) * (y - py[i]) / (py[j] - py[i]) + px[i])) {
                        in = !in;
                    }
                }
                if (in) img.setPixelRGBA(x, y, col);
            }
        }
    }
}
