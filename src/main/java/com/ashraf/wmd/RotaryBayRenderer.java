package com.ashraf.wmd;

import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public class RotaryBayRenderer extends CopycatUnitRenderer<RotaryBayBlockEntity> {

    private static final Set<String> ATTACH = Set.of("housing", "drum", "eject");
    private static final float AXIS_Y = 7.9F, ORBIT = 3.8F, MID_Z = 24.0F;
    private static final float[][] SLOT = { { 0.0F, -ORBIT }, { ORBIT, 0.0F }, { 0.0F, ORBIT }, { -ORBIT, 0.0F } };

    public RotaryBayRenderer() { super("rotary_bay", 4, -1, new float[0][]); }

    @Override protected Set<String> attachBones() { return ATTACH; }

    @Override
    protected void drawAttached(RotaryBayBlockEntity be, Map<String, Matrix4f> poses, Map<String, Matrix3f> normals, MultiBufferSource buffers, int light, int overlay) {
        super.drawAttached(be, poses, normals, buffers, light, overlay);
        float ej = be.ejectShown(net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        boolean out = ej > 0.05F;
        for (int s = 0; s < 4; s++) {
            if (out && s == be.topSlot()) continue;
            draw(AirStores.bomb(be.slotKind(s)), poses.get("drum"), normals.get("drum"), s, buffers, light);
            drawMissile(be.slotKind(s), poses.get("drum"), normals.get("drum"), s, buffers, light);
        }
        if (out) {
            draw(AirStores.bomb(be.firedKind()), poses.get("eject"), normals.get("eject"), 0, buffers, light);
            drawMissile(be.firedKind(), poses.get("eject"), normals.get("eject"), 0, buffers, light);
        }
    }

    private static void drawMissile(int kind, Matrix4f pose, Matrix3f normal, int slot, MultiBufferSource buffers, int light) {
        if (!AirGate.on() || pose == null || normal == null || !(kind == AirMissiles.AGM || kind == AirMissiles.AGM_FF || kind == AirStores.ASHM)) return;
        PoseStack ps = new PoseStack();
        ps.last().pose().set(pose);
        ps.last().normal().set(normal);
        ps.translate(SLOT[slot][0] / 16.0F, (AXIS_Y + SLOT[slot][1]) / 16.0F, MID_Z / 16.0F);
        ps.mulPose(Axis.ZP.rotationDegrees(slot * 90.0F));
        if (kind == AirStores.ASHM) {
            ps.scale(0.7F, 0.7F, 1.0F);
            ClientAshm.drawStore(ps, buffers, light, true);
            return;
        }
        String name = AamItem.mesh(kind);
        MeshModel mesh = MeshModel.named(name);
        if (!mesh.has("part")) return;
        int[] t = MissileParts.tint(AamItem.paint(kind));
        ps.scale(0.8F, 0.8F, 1.0F);
        ps.translate(0.0F, -AamMeshes.radiusPx(name) / 16.0F, 0.0F);
        mesh.drawTinted("part", ps.last(), buffers, light, OverlayTexture.NO_OVERLAY, t[0], t[1], t[2], 255, false);
    }

    private static void draw(BombType bt, Matrix4f pose, Matrix3f normal, int slot, MultiBufferSource buffers, int light) {
        if (bt == null || pose == null || normal == null) return;
        MeshModel mesh = MeshModel.named(bt.mesh);
        if (!mesh.has("part")) return;
        PoseStack ps = new PoseStack();
        ps.last().pose().set(pose);
        ps.last().normal().set(normal);
        ps.translate(SLOT[slot][0] / 16.0F, (AXIS_Y + SLOT[slot][1]) / 16.0F, MID_Z / 16.0F);
        ps.mulPose(Axis.ZP.rotationDegrees(slot * 90.0F));
        ps.translate(0.0F, 0.0F, Balance.DRUM_BOMB_PX / 2.0F / 16.0F);
        ps.mulPose(Axis.XP.rotationDegrees(-90.0F));
        ps.scale(Balance.DRUM_BOMB_RADIAL, Balance.DRUM_BOMB_PX / bt.length, Balance.DRUM_BOMB_RADIAL);
        BombRenderer.drawWhole(mesh, ps.last(), buffers, light);
        if (bt == BombType.GLIDE) {
            mesh.draw("wing_l", ps.last(), buffers, light, OverlayTexture.NO_OVERLAY);
            mesh.draw("wing_r", ps.last(), buffers, light, OverlayTexture.NO_OVERLAY);
        }
    }
}
