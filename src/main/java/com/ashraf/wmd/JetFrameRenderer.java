package com.ashraf.wmd;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public class JetFrameRenderer extends RefineryUnitRenderer<JetCockpitBlockEntity> {

    private static final String[] ZONES = { "radome", "canopy", "fuse_front", "fuse_mid", "fuse_rear", "intake_l", "intake_r", "wing_in_l", "wing_in_r",
            "wing_out_l", "wing_out_r", "flap_l", "flap_r", "aileron_l", "aileron_r", "fin_l", "fin_r", "stab_l", "stab_r", "canard_l", "canard_r", "engine_l", "engine_r",
            "gear_nose", "gear_l", "gear_r" };

    private static final float GEAR_UP_PX = 14.0F;
    private static final int SOOT = (104 << 16) | (97 << 8) | 92, CHAR = (62 << 16) | (52 << 8) | 47;
    private static final String[] GEAR_BONES = { "door_l", "door_r", "leg", "cant", "oleo", "fork", "wheel", "wheelt", "brake" };
    private static final String[] UPGRADES = { "shield__fuse_mid", "decoy__fuse_rear", "vector__engine_l", "vector__engine_r", "booster__fuse_rear",
            "armour__fuse_front", "armour__fuse_mid", "armour__fuse_rear", "armour__intake_l", "armour__intake_r", "armour__engine_l", "armour__engine_r",
            "armour__wing_in_l", "armour__wing_in_r" };

    private static final String[] KITS = kits(
            "cloak", "wing_out_l,wing_out_r", "jammer", "fin_l,fin_r,wing_out_l,wing_out_r", "heatmask", "engine_l,engine_r", "firesupp", "fuse_rear",
            "selfseal", "wing_in_l,wing_in_r", "afterburner", "engine_l,engine_r", "fuel", "fuse_mid", "highthrust", "engine_l,engine_r,intake_l,intake_r",
            "reverser", "engine_l,engine_r", "canard", "fuse_front", "strake", "fuse_mid", "winglet", "wing_out_l,wing_out_r",
            "radar", "radome,fuse_front,fuse_rear", "irst", "fuse_front", "warning", "fuse_front,fuse_rear", "recon", "fuse_front",
            "satlink", "fuse_front,fuse_mid", "liftfan", "fuse_front,fuse_mid,fuse_rear", "awacs", "fuse_mid,fuse_rear", "seat", "fuse_front,fuse_mid");

    private static final String[] YF12 = { "yf12__radome", "yf12__fuse_front", "yf12__fuse_mid", "yf12__fuse_rear" };

    private final float[] yfBay = new float[3];
    private float yfFin;

    private static String[] kits(String... pairs) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2)
            for (String z : pairs[i + 1].split(",")) out.add(pairs[i] + "__" + z);
        return out.toArray(new String[0]);
    }

    private final float[] fold = new float[2];

    static final float SPIKE_AFT_PX = 5.5F, BYPASS_AFT_PX = 4.0F;
    static final double INLET_FROM_BPS = 30.0, INLET_TO_BPS = 65.0;

    private final Map<JetCockpitBlockEntity, double[]> drawnSpeed = new java.util.WeakHashMap<>();

    static final double AOA_FROM_BPS = 8.0;

    private double[] flight(JetCockpitBlockEntity c, Level lv, double tt, float pt) {
        net.minecraft.world.phys.Vec3 p = ShipFrame.drawnWorld(lv, c.getBlockPos(), net.minecraft.world.phys.Vec3.atCenterOf(c.getBlockPos()), pt);
        double[] s = drawnSpeed.computeIfAbsent(c, k -> new double[] { Double.NaN, 0.0, 0.0, 0.0, 0.0, 0.0 });
        if (!Double.isNaN(s[0]) && tt > s[0]) {
            double dt = tt - s[0], vx = (p.x - s[1]) / dt * 20.0, vy = (p.y - s[2]) / dt * 20.0, vz = (p.z - s[3]) / dt * 20.0;
            double v = Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (dt < 10.0) {
                s[4] += (v - s[4]) * Math.min(1.0, 0.04 * dt);
                double aoa = 0.0;
                if (v > AOA_FROM_BPS) {
                    double[] a = c.worldPoint(0.0, 1.0, 0.0), n = c.worldPoint(0.0, 1.0, 1.0), u = c.worldPoint(0.0, 0.0, 0.0);
                    double nx = n[0] - a[0], ny = n[1] - a[1], nz = n[2] - a[2], ux = a[0] - u[0], uy = a[1] - u[1], uz = a[2] - u[2];
                    aoa = Math.toDegrees(Math.atan2(-(vx * ux + vy * uy + vz * uz), vx * nx + vy * ny + vz * nz));
                }
                s[5] += (aoa - s[5]) * Math.min(1.0, 0.15 * dt);
            }
        }
        if (Double.isNaN(s[0]) || tt > s[0]) { s[0] = tt; s[1] = p.x; s[2] = p.y; s[3] = p.z; }
        return new double[] { s[4], s[5] };
    }

    private static float inletSchedule(double speed) {
        return (float) Mth.clamp((speed - INLET_FROM_BPS) / (INLET_TO_BPS - INLET_FROM_BPS), 0.0, 1.0);
    }

    static final float LEF_DEG = -25.0F, LEF_FULL_AOA = 20.0F, LEF_GEAR = 0.6F, BLEED_DEG = -25.0F;

    static final float ANT_STOW_PX = 5.95F;

    static final float AUX_DEG = 35.0F;

    static final float RAMP_DEG = 22.0F;
    static final float REV_DEG = 46.0F;

    static final float FOWLER_AFT_PX = 4.0F, FOWLER_DROP_PX = 1.0F, FOWLER_DEG = 24.0F;
    private final float[] e3Flap = new float[2];
    static final float COWL_DEG = -16.0F;
    static final double BLEED_SHUT_FROM_BPS = 30.0, BLEED_SHUT_BPS = 45.0;
    private static final float[][] LEF_AXIS = { { 0.7544F, 0.0020F, 0.6564F }, { 0.7544F, 0.0082F, 0.6563F } };

    private static final float[][] LEF_AXIS_FA18 = { { 0.9397F, 0.0014F, 0.3420F }, { 0.9397F, 0.0013F, 0.3420F }, { 0.9397F, 0.0025F, 0.3420F } };

    private static final String[][] LEF_F22 = { { "in", "in" }, { "out", "out" } }, LEF_FA18 = { { "in", "in" }, { "mid", "out" }, { "out", "out" } };

    private static void lef(CcBones m, String side, float share, String[][] piece, float[][] axis) {
        final float sy = side.equals("l") ? -1.0F : 1.0F;
        for (int k = 0; k < piece.length; k++)
            ModWingBlockEntity.hinge(m, "m_lef_" + piece[k][0] + "_" + side + "__wing_" + piece[k][1] + "_" + side, axis[k][0], axis[k][1] * sy, axis[k][2] * sy, LEF_DEG * share);
    }

    private final float[] sideBay = new float[2];

    static float railDoor(double since) {
        if (since < 0.0 || since >= 33.0) return 0.0F;
        if (since < 3.0) return (float) (since / 3.0);
        return since < 23.0 ? 1.0F : (float) ((33.0 - since) / 10.0);
    }
    private static final CcBones NONE = name -> Optional.empty();

    private final Map<String, Integer> state = new HashMap<>();

    private final AirframeType type;

    public JetFrameRenderer(AirframeType type) {
        super(type.mesh, 4);
        this.type = type;
        extraPose(this::pose);
    }

    @Override public long getInstanceId(JetCockpitBlockEntity be) { return be.getBlockPos().asLong() ^ 0x5F22_5F22_5F22_5F22L; }

    @Override protected boolean drawsDecals() { return false; }

    private final org.joml.Matrix4f corner = new org.joml.Matrix4f(), cornerInv = new org.joml.Matrix4f();
    private boolean cornerSet;
    void corner(org.joml.Matrix4f m) { corner.set(m); corner.invert(cornerInv); cornerSet = true; }
    void clearCorner() { cornerSet = false; }

    @Override protected void afterMesh(JetCockpitBlockEntity be, Map<String, org.joml.Matrix4f> poses, net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay) {
        if (cornerSet && be.paint().hasJetDecals()) ClientStickers.drawJetDecals(be.paint(), type.mesh, poses, corner, cornerInv, buffers, light, overlay);
        cornerSet = false;
    }

    @Override protected int boneTint(JetCockpitBlockEntity be, String bone) {
        String zone = zoneOf(bone);
        if (bone.endsWith("_hurt") || bone.endsWith("_crit") || bone.endsWith("_stub")) return 0;
        int st = zone == null ? 0 : state.getOrDefault(zone, 0);
        if (st != 0) return st == 1 ? SOOT : CHAR;
        return super.boneTint(be, bone);
    }

    private static String zoneOf(String bone) {
        if (bone.startsWith("m_") || bone.startsWith("u_")) { int i = bone.indexOf("__"); return i < 0 ? null : bone.substring(i + 2); }
        if (!bone.startsWith("z_")) return null;
        String s = bone.substring(2);
        return s.endsWith("_hurt") || s.endsWith("_stub") || s.endsWith("_crit") ? s.substring(0, s.length() - 5) : s;
    }

    private void damage(int st, String... zones) {
        for (String z : zones) state.merge(z, st, Math::max);
    }

    private static String host(String zone) {
        String side = zone.substring(zone.length() - 1);
        if (zone.startsWith("wing_out")) return "wing_in_" + side;
        if (zone.startsWith("wing_in") || zone.startsWith("intake") || zone.startsWith("canard")) return "fuse_mid";
        if (zone.startsWith("flap")) return "wing_in_" + side;
        if (zone.startsWith("aileron")) return "wing_out_" + side;
        if (zone.equals("radome")) return "fuse_front";
        return "fuse_rear";
    }

    private static final float PROBE_TRAVEL_PX = 12.0F;

    private static void rot(CcBones m, String bone, float x, float z) {
        m.getBone(bone).ifPresent(b -> { b.setRotX((float) Math.toRadians(x)); b.setRotY(0.0F); b.setRotZ((float) Math.toRadians(z)); });
    }

    private static CcBones.Bone frameGearBone(CcBones.Bone b, String name, float openRad, boolean med) {
        final float dz = "door_l".equals(name) ? openRad : "door_r".equals(name) ? -openRad : 0.0F;
        final float yScale = med && "leg".equals(name) ? (Balance.GEAR_LEG_TRAVEL + Balance.GEAR_OLEO_TRAVEL - Balance.GEAR_M_STAGE) / Balance.GEAR_M_STAGE : 1.0F;
        if (dz == 0.0F && yScale == 1.0F) return b;
        return new CcBones.Bone() {
            @Override public void setRotX(float v) { b.setRotX(v); }
            @Override public void setRotY(float v) { b.setRotY(v); }
            @Override public void setRotZ(float v) { b.setRotZ(v + dz); }
            @Override public void setPosX(float v) { b.setPosX(v); }
            @Override public void setPosY(float v) { b.setPosY(v * yScale); }
            @Override public void setPosZ(float v) { b.setPosZ(v); }
            @Override public void setScaleX(float v) { b.setScaleX(v); }
            @Override public void setScaleY(float v) { b.setScaleY(v); }
            @Override public void setScaleZ(float v) { b.setScaleZ(v); }
            @Override public void setHidden(boolean hidden) { b.setHidden(hidden); }
        };
    }

    private static void hover(CcBones m, float f, float fan, float tilt) {
        float d = Math.min(1.0F, f / 0.6F);
        rot(m, "m_fan_door__fuse_mid", 62.0F * d, 0.0F);
        m.getBone("m_fan__fuse_mid").ifPresent(b -> { b.setRotX(0.0F); b.setRotY(fan); b.setRotZ(0.0F); });
        for (int k = 0; k < 4; k++) rot(m, "m_louv" + k + "__fuse_mid", (-40.0F + tilt) * d, 0.0F);
        for (String s : new String[] { "l", "r" }) {
            float side = s.equals("l") ? -1.0F : 1.0F;
            rot(m, "m_fan_belly_" + s + "__fuse_mid", 0.0F, 82.0F * d * side);
            rot(m, "m_air_door_" + s + "__fuse_mid", 0.0F, -48.0F * d * side);
            rot(m, "m_rollvent_" + s + "__wing_in_" + s, 38.0F * d, 0.0F);
            rot(m, "m_nzl_door_" + s + "__fuse_rear", 0.0F, 78.0F * d * side);
        }
        rot(m, "m_swivel1__engine_l", 30.0F * f, 0.0F);
        rot(m, "m_swivel2__engine_l", 30.0F * f, 0.0F);
        rot(m, "m_nozzle_l__engine_l", 30.0F * f, 0.0F);
    }

    private static final String GLASS = "m_glass__canopy";

    private static final float LADDER_DEG = 80.0F, CANARD_SHARE = 1.5F;

    private static final float V_TAIL_MAX = 26.0F, FUEL_DOOR_DEG = -62.0F;

    private static final float PETAL_DEG = 58.0F, CORE_RISE_PX = 5.5F;

    static final float PULSE_DEG = 3.0F, HIT_KICK_DEG = 8.0F, ORB_PULSE = 0.06F, ORB_HIT = 0.25F;
    static final double PULSE_RAD_PER_TICK = Math.PI * 2.0 / 60.0;

    private static final float SPLIT_DEG = 38.0F;

    private static final float SWEEP_FULL = 48.0F, VANE_FROM = 0.5F, VANE_SPAN = 0.35F, VANE_DEG = 17.0F;

    @Override protected java.util.Set<String> attachBones() { return type.cabin == null ? java.util.Set.of() : java.util.Set.of(GLASS); }
    @Override protected boolean drawsItself(String bone) {

        return GLASS.equals(bone) || type == AirframeType.F14 && F14_BLISTERS.contains(bone);
    }

    private static final java.util.Set<String> F14_BLISTERS = java.util.Set.of("m_gear_nose__gear_nose", "m_gear_l__gear_l", "m_gear_r__gear_r");

    private static final float F14_MAIN_IN = 1.45F, F14_NOSE_AFT = 1.0F, F14_NOSE_DOOR_UP = 0.56F, F14_MAIN_DOOR_UP = 0.30F, F14_LIFT = 1.0F;

    private void f14Gear(CcBones m, String prefix, String zone, boolean nose, boolean left, LandingGearBlockEntity g, float openRad, boolean med, double tt, float pt) {
        g.ccAnimate(n -> n.equals("leg") || n.startsWith("door") ? java.util.Optional.empty() : m.getBone(prefix + n + "__" + zone).map(b -> frameGearBone(b, n, openRad, med)), tt, pt);
        final float ext = Mth.clamp(g.extShown(), 0.0F, 1.0F);
        final boolean stowed = ext <= 0.02F;
        final float x = nose ? 0.0F : (left ? -1.0F : 1.0F) * F14_MAIN_IN * 16.0F, z = nose ? F14_NOSE_AFT * 16.0F : 0.0F;
        m.getBone(prefix + "leg__" + zone).ifPresent(b -> { b.setPosX(x); b.setPosY((1.0F - ext) * F14_LIFT * 16.0F); b.setPosZ(z); b.setHidden(stowed); });
        for (String d : new String[] { "door_l", "door_r" }) {
            final boolean keep = nose || d.equals(left ? "door_l" : "door_r");
            m.getBone(prefix + d + "__" + zone).ifPresent(b -> {
                b.setPosX(x); b.setPosY((nose ? F14_NOSE_DOOR_UP : F14_MAIN_DOOR_UP) * 16.0F); b.setPosZ(z); b.setHidden(stowed || !keep); });
        }
        if (stowed) for (String n : GEAR_BONES) m.getBone(prefix + n + "__" + zone).ifPresent(b -> b.setHidden(true));
    }

    @Override
    protected void drawAttached(JetCockpitBlockEntity be, Map<String, org.joml.Matrix4f> poses, Map<String, org.joml.Matrix3f> normals,
                                net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay) {
        if (!poses.containsKey(GLASS) || be.ejectedShown()) return;
        com.mojang.blaze3d.vertex.PoseStack ps = new com.mojang.blaze3d.vertex.PoseStack();
        ps.last().pose().set(poses.get(GLASS));
        ps.last().normal().set(normals.get(GLASS));
        int[] t = JetCockpitRenderer.GLASS_TINT[Mth.clamp(be.tintShown(), 0, JetCockpitRenderer.GLASS_TINT.length - 1)];
        MeshModel.named(type.mesh).drawTinted(GLASS, ps.last(), buffers, light, overlay, t[0], t[1], t[2], t[3], false);
    }

    private void swept(CcBones m, String side, boolean left, float drawn) {
        final float turn = left ? drawn : -drawn;
        m.getBone("m_swing_" + side + "__wing_out_" + side).ifPresent(b -> b.setRotY((float) Math.toRadians(turn)));
        float out = Mth.clamp((drawn / SWEEP_FULL - VANE_FROM) / VANE_SPAN, 0.0F, 1.0F) * VANE_DEG;
        final float vane = left ? -out : out;
        m.getBone("m_vane_" + side + "__wing_in_" + side).ifPresent(b -> b.setRotY((float) Math.toRadians(vane)));
    }

    private void cabin(JetCockpitBlockEntity cockpit, float pt, CcBones m) {
        float open = cockpit.ejectedShown() ? 0.0F : cockpit.canopyShown(pt);
        rot(m, "m_canopy__canopy", JetCockpitBlockEntity.CANOPY_DEG * open, 0.0F);
        rot(m, "m_ladder__fuse_front", cockpit.autopilotShown() ? 0.0F : LADDER_DEG * open, 0.0F);

        rot(m, "m_stick__fuse_front", -JetCockpitBlockEntity.STICK_DEG * cockpit.stickPitchShown(pt), -JetCockpitBlockEntity.STICK_DEG * cockpit.stickRollShown(pt));
        m.getBone("m_throttle__fuse_front").ifPresent(b -> b.setPosZ(-cockpit.throttlePxShown(pt) * 0.5F));
        final boolean dark = !cockpit.hudLitShown();
        m.getBone("m_mfd__fuse_front").ifPresent(b -> b.setHidden(dark));
    }

    private static void b2Wing(CcBones m, String side, ModWingBlockEntity w, float pt) {
        final float s = side.equals("l") ? -1.0F : 1.0F, open = w.dragShown(pt) * Balance.MODJET_DRAG_RUDDER_DEG;
        ModWingBlockEntity.hinge(m, "m_flap_" + side + "__flap_" + side, 0.8178F, 0.0072F * s, -0.5755F * s, w.flapShown(pt));
        ModWingBlockEntity.hinge(m, "m_aileron_" + side + "__aileron_" + side, 0.8177F, -0.0139F * s, 0.5754F * s, w.aileronShown(pt));
        ModWingBlockEntity.hinge(m, "m_dragup_" + side + "__aileron_" + side, 0.8194F, 0.0125F * s, -0.5731F * s, -open);
        ModWingBlockEntity.hinge(m, "m_dragdn_" + side + "__aileron_" + side, 0.8194F, 0.0125F * s, -0.5731F * s, open);
    }

    private void pose(JetCockpitBlockEntity cockpit, float pt, CcBones m) {
        Level lv = cockpit.getLevel();
        state.clear();
        if (lv == null) return;
        double tt = lv.getGameTime() + pt;

        for (String side : new String[] { "l", "r" }) {
            rot(m, "m_flap_" + side + "__flap_" + side, 0.0F, 0.0F);
            rot(m, "m_aileron_" + side + "__aileron_" + side, 0.0F, 0.0F);
            rot(m, "m_brake_" + side + "__aileron_" + side, 0.0F, 0.0F);
            rot(m, "m_dragup_" + side + "__aileron_" + side, 0.0F, 0.0F);
            rot(m, "m_dragdn_" + side + "__aileron_" + side, 0.0F, 0.0F);
            rot(m, "m_bay_" + side + "__fuse_front", 0.0F, 0.0F);
            rot(m, "m_rudder_" + side + "__fin_" + side, 0.0F, 0.0F);
            rot(m, "m_stab_" + side + "__stab_" + side, 0.0F, 0.0F);
            rot(m, "m_bay_main_" + side + "__fuse_mid", 0.0F, 0.0F);
            rot(m, "m_bay_side_" + side + "__intake_" + side, 0.0F, 0.0F);
            rot(m, "m_fold_" + side + "__wing_out_" + side, 0.0F, 0.0F);
            rot(m, "m_canard_" + side + "__canard_" + side, 0.0F, 0.0F);
            if (type.swing != null) swept(m, side, side.equals("l"), 0.0F);
        }
        fold[0] = fold[1] = 0.0F;
        rot(m, "m_airbrake__fuse_rear", 0.0F, 0.0F);
        rot(m, "m_fuel_door__fuse_mid", 0.0F, 0.0F);
        m.getBone("m_dome__fuse_mid").ifPresent(b -> b.setRotY(0.0F));
        m.getBone("m_probe__fuse_front").ifPresent(b -> b.setPosZ(0.0F));
        rot(m, "m_bay_front_l__fuse_mid", 0.0F, 0.0F);
        rot(m, "m_bay_front_r__fuse_mid", 0.0F, 0.0F);
        rot(m, "m_chute__fuse_rear", 0.0F, 0.0F);
        rot(m, "m_hook__fuse_rear", 0.0F, 0.0F);
        rot(m, "m_petal_l__fuse_mid", 0.0F, 0.0F);
        rot(m, "m_petal_r__fuse_mid", 0.0F, 0.0F);
        m.getBone("m_core__fuse_mid").ifPresent(b -> b.setPosY(0.0F));
        m.getBone("m_ring__fuse_mid").ifPresent(b -> b.setRotY(0.0F));
        m.getBone("m_orb__fuse_mid").ifPresent(b -> b.setHidden(true));
        if (type.swivel != null) hover(m, 0.0F, 0.0F, 0.0F);
        AirframeType.Hinges hg = type.hinges;
        m.getBone(hg.cannonDoor()).ifPresent(b -> { b.setPosY(0.0F); b.setPosZ(0.0F); });
        float brake = 0.0F;
        if (type == AirframeType.A10)
            for (JetDesign.Cell c : JetFrames.cells(type)) {
                if (!"air_brake".equals(c.id()) || !JetFrames.there(lv, JetFrames.at(cockpit, c), c)) continue;
                if (lv.getBlockEntity(JetFrames.at(cockpit, c)) instanceof AirBrakeBlockEntity a) { a.ccAnimate(NONE, tt, pt); brake = Math.max(brake, a.brakeShown()); }
            }

        sideBay[0] = sideBay[1] = 0.0F;
        e3Flap[0] = e3Flap[1] = 0.0F;
        yfBay[0] = yfBay[1] = yfBay[2] = 0.0F; yfFin = 0.0F;
        final double[] fl = flight(cockpit, lv, tt, pt);
        final float inlet = type == AirframeType.SR71 ? inletSchedule(fl[0]) : 0.0F;
        float gearDown = 0.0F;
        float airBrakeOut = 0.0F;
        for (JetDesign.Cell c : JetFrames.cells(type)) {
            BlockPos p = JetFrames.at(cockpit, c);
            boolean there = JetFrames.there(lv, p, c);
            BlockEntity be = there ? lv.getBlockEntity(p) : null;
            String side = c.x() < 0 ? "l" : "r";
            int st = !there ? 3 : be instanceof ModWingBlockEntity w ? (w.stage() >= 2 ? 3 : 0) : 0;
            switch (JetDamage.kind(c.id())) {
                case "nose" -> damage(st, "radome", "fuse_front");
                case "mod_canard" -> {
                    damage(st, "canard_" + side);
                    if (be instanceof ModWingBlockEntity w) rot(m, "m_canard_" + side + "__canard_" + side, CANARD_SHARE * w.flapShown(pt), 0.0F);
                }
                case "body" -> {
                    damage(st, "fuse_mid");
                    if (c.id().equals("mod_mid_awacs")) m.getBone("m_dome__fuse_mid").ifPresent(b -> b.setRotY((float) (tt * 0.9)));
                }
                case "b2_rear" -> damage(st, "fuse_mid", "fuse_rear", "engine_l", "engine_r");
                case "intake" -> { if (c.x() == 0) damage(st, "intake_l", "intake_r"); else damage(st, "intake_" + side); }
                case "wing" -> {
                    damage(st, "wing_in_" + side, "wing_out_" + side, "flap_" + side, "aileron_" + side);
                    if (type == AirframeType.B2 && be instanceof ModWingBlockEntity w) b2Wing(m, side, w, pt);
                    else if (be instanceof ModWingBlockEntity w) {
                        float z = side.equals("l") ? hg.wingZ() : -hg.wingZ(), x = (float) Math.sqrt(1.0F - z * z);
                        ModWingBlockEntity.hinge(m, "m_flap_" + side + "__flap_" + side, x, 0.0F, z, w.flapShown(pt));
                        if (type == AirframeType.E3) e3Flap[c.x() < 0 ? 0 : 1] = w.flapShown(pt);
                        if (type == AirframeType.A10) {
                            ModWingBlockEntity.hinge(m, "m_aileron_" + side + "__aileron_" + side, x, 0.0F, z, w.aileronShown(pt) - SPLIT_DEG * brake);
                            ModWingBlockEntity.hinge(m, "m_brake_" + side + "__aileron_" + side, x, 0.0F, z, w.aileronShown(pt) + SPLIT_DEG * brake);
                        } else ModWingBlockEntity.hinge(m, "m_aileron_" + side + "__aileron_" + side, x, 0.0F, z, w.aileronShown(pt));
                        if (type.swing != null) swept(m, side, c.x() < 0, type.swing.share() * w.foldShown(pt));
                        if (type.foldX > 0.0) {
                            float up = w.foldShown(pt);
                            fold[c.x() < 0 ? 0 : 1] = up;
                            rot(m, "m_fold_" + side + "__wing_out_" + side, 0.0F, c.x() < 0 ? -up : up);
                        }
                    }
                }
                case "tail" -> {
                    damage(st, "fuse_rear", "fin_l", "fin_r", "stab_l", "stab_r");
                    if (be instanceof ModWingBlockEntity w && type.rudderOnly()) {
                        ModWingBlockEntity.hinge(m, "m_rudder_l__fin_l", -hg.rudderX(), hg.rudderY(), hg.rudderZ(), w.aileronShown(pt));
                        ModWingBlockEntity.hinge(m, "m_rudder_r__fin_r", hg.rudderX(), hg.rudderY(), hg.rudderZ(), w.aileronShown(pt));
                    } else if (be instanceof ModWingBlockEntity w && !type.has(AirframeZone.STAB_L)) {
                        float rud = w.aileronShown(pt), ele = w.flapShown(pt);
                        ModWingBlockEntity.hinge(m, "m_rudder_l__fin_l", -hg.rudderX(), hg.rudderY(), hg.rudderZ(), Mth.clamp(rud - ele, -V_TAIL_MAX, V_TAIL_MAX));
                        ModWingBlockEntity.hinge(m, "m_rudder_r__fin_r", hg.rudderX(), hg.rudderY(), hg.rudderZ(), Mth.clamp(rud + ele, -V_TAIL_MAX, V_TAIL_MAX));
                    } else if (be instanceof ModWingBlockEntity w) {
                        ModWingBlockEntity.hinge(m, "m_rudder_l__fin_l", -hg.rudderX(), hg.rudderY(), hg.rudderZ(), w.aileronShown(pt));
                        ModWingBlockEntity.hinge(m, "m_rudder_r__fin_r", hg.rudderX(), hg.rudderY(), hg.rudderZ(), w.aileronShown(pt));
                        rot(m, "m_stab_l__stab_l", w.flapShown(pt), 0.0F);
                        rot(m, "m_stab_r__stab_r", w.flapShown(pt), 0.0F);
                    }
                }
                case "twin_jet", "stealth_jet" -> {
                    if (!there) damage(3, "engine_l", "engine_r");
                    float[] pad = be instanceof JetEngineBlockEntity je ? je.paddleShown(pt) : new float[] { 0.0F, 0.0F };
                    float[] flaps = be instanceof JetEngineBlockEntity je ? je.flapsShown(pt) : new float[] { 0.0F, 0.0F };
                    float fa = be instanceof JetEngineBlockEntity je ? je.fanAngleShown(pt) : 0.0F;
                    float n1 = be instanceof JetEngineBlockEntity je ? je.n1Shown() : 0.0F;
                    float ab = be instanceof JetEngineBlockEntity je ? je.abShown(pt) : 0.0F;
                    boolean run = be instanceof JetEngineBlockEntity je && je.runningShown();
                    float flare = Math.max(ab, inlet);
                    float petalDeg = run ? (-10.0F * (1.0F - flare) + 14.0F * flare) : 0.0F;
                    for (String s : new String[] { "l", "r" }) {
                        m.getBone("m_vec_up_" + s + "__engine_" + s).ifPresent(x -> x.setRotX(pad[0]));
                        m.getBone("m_vec_dn_" + s + "__engine_" + s).ifPresent(x -> x.setRotX(pad[1]));
                        rot(m, "m_nflap_up_" + s + "__engine_" + s, flaps[0], 0.0F);
                        rot(m, "m_nflap_dn_" + s + "__engine_" + s, flaps[1], 0.0F);

                        m.getBone("m_fan_" + s + "__intake_" + s).ifPresent(x -> x.setRotZ(fa));
                        m.getBone("m_fan_" + s + "_in__engine_" + s).ifPresent(x -> x.setRotZ(fa));
                        m.getBone("m_fan_" + s + "_out__engine_" + s).ifPresent(x -> x.setRotZ(fa));
                        m.getBone("m_turb_" + s + "__engine_" + s).ifPresent(x -> x.setRotZ(-fa * 1.15F));

                        m.getBone("m_spike_" + s + "__intake_" + s).ifPresent(x -> x.setPosZ(SPIKE_AFT_PX * inlet));
                        m.getBone("m_bypass_" + s + "__intake_" + s).ifPresent(x -> { x.setRotX(0.0F); x.setPosZ(BYPASS_AFT_PX * inlet); });
                        m.getBone("m_ab_" + s + "__engine_" + s).ifPresent(x -> x.setHidden(!run || ab < 0.05F));
                        for (int k = 0; k < 8; k++) {
                            double rad = Math.toRadians(k * 45.0);
                            ModWingBlockEntity.hinge(m, "m_pet_" + s + "_" + k + "__engine_" + s, (float) -Math.sin(rad), (float) Math.cos(rad), 0.0F, petalDeg);
                        }
                    }
                }
                case "landing_gear" -> {
                    String zone = c.x() == 0 ? "gear_nose" : "gear_" + side, prefix = "m_g_" + (c.x() == 0 ? "nose" : side) + "_";
                    if (!there) damage(3, zone);
                    if (be instanceof LandingGearBlockEntity g) {
                        for (String n : GEAR_BONES) m.getBone(prefix + n + "__" + zone).ifPresent(x -> {
                            x.setHidden(false); x.setRotX(0.0F); x.setRotY(0.0F); x.setRotZ(0.0F); x.setPosX(0.0F); x.setPosY(0.0F); x.setPosZ(0.0F); });

                        final float openRad = (float) Math.toRadians(85.0) * LandingGearBlockEntity.DOOR_SIGN;
                        final boolean med = g.size() == LandingGearBlockEntity.MEDIUM;
                        if (type == AirframeType.F14) f14Gear(m, prefix, zone, c.x() == 0, c.x() < 0, g, openRad, med, tt, pt);
                        else g.ccAnimate(n -> m.getBone(prefix + n + "__" + zone).map(b -> frameGearBone(b, n, openRad, med)), tt, pt);
                        if (c.x() == 0) yfFin = Math.max(yfFin, g.extShown());
                        gearDown = Math.max(gearDown, g.extShown());
                        if (m.getBone(prefix + "wheelt__" + zone).isPresent())
                            g.ccAnimate(n -> n.equals("wheel") ? m.getBone(prefix + "wheelt__" + zone) : java.util.Optional.empty(), tt, pt);
                    }
                }
                case "single_jet" -> {
                    if (!there) damage(3, "engine_l");
                    float[] pad = be instanceof JetEngineBlockEntity je ? je.paddleShown(pt) : new float[] { 0.0F, 0.0F };
                    m.getBone("m_vec_up_l__engine_l").ifPresent(x -> x.setRotX(pad[0]));
                    m.getBone("m_vec_dn_l__engine_l").ifPresent(x -> x.setRotX(pad[1]));

                    float fa1 = be instanceof JetEngineBlockEntity je ? je.fanAngleShown(pt) : 0.0F;
                    float ab1 = be instanceof JetEngineBlockEntity je ? je.abShown(pt) : 0.0F;
                    boolean run1 = be instanceof JetEngineBlockEntity je && je.runningShown();
                    m.getBone("m_turb_l__engine_l").ifPresent(x -> x.setRotZ(-fa1 * 1.15F));
                    m.getBone("m_ab_l__engine_l").ifPresent(x -> x.setHidden(!run1 || ab1 < 0.05F));
                    float petalDeg1 = run1 ? (-10.0F * (1.0F - ab1) + 14.0F * ab1) : 0.0F;
                    for (int k = 0; k < 8; k++) {
                        double rad = Math.toRadians(k * 45.0);
                        ModWingBlockEntity.hinge(m, "m_pet_l_" + k + "__engine_l", (float) -Math.sin(rad), (float) Math.cos(rad), 0.0F, petalDeg1);
                    }
                }
                case "lift_fan" -> {
                    if (be instanceof LiftFanBlockEntity fan) hover(m, fan.spoolShown(pt), fan.fanAngleShown(pt) * AirEngineBlockEntity.RZ, fan.louvreShown(pt));
                }
                case "air_brake" -> {
                    if (type != AirframeType.A10 && be instanceof AirBrakeBlockEntity a) { a.ccAnimate(NONE, tt, pt); rot(m, "m_airbrake__fuse_rear", -48.0F * a.brakeShown(), 0.0F); airBrakeOut = Math.max(airBrakeOut, a.brakeShown()); }
                }
                case "drag_chute" -> {
                    if (be instanceof DragChuteBlockEntity d) rot(m, "m_chute__fuse_rear", d.chuteState() > DragChuteBlockEntity.PACKED ? 40.0F : 0.0F, 0.0F);
                }
                case "craft_shield" -> {
                    if (be instanceof CraftShieldBlockEntity sh) {
                        float open = sh.openShown(pt);

                        final boolean up = sh.upShown();
                        final double now = lv.getGameTime() + pt;
                        final float hit = up ? ClientCraftShield.hitPulse(SableBridge.shipIdAt(lv, sh.getBlockPos()), now) : 0.0F;
                        final float wave = up ? (float) Math.sin(now * PULSE_RAD_PER_TICK) : 0.0F;
                        final float petal = PETAL_DEG * open + PULSE_DEG * wave + HIT_KICK_DEG * hit;
                        rot(m, "m_petal_l__fuse_mid", 0.0F, -petal);
                        rot(m, "m_petal_r__fuse_mid", 0.0F, petal);
                        final float orb = 1.0F + ORB_PULSE * wave + ORB_HIT * hit;
                        m.getBone("m_orb__fuse_mid").ifPresent(b -> { b.setScaleX(orb); b.setScaleY(orb); b.setScaleZ(orb); });
                        m.getBone("m_core__fuse_mid").ifPresent(b -> b.setPosY(CORE_RISE_PX * sh.riseShown(pt)));
                        m.getBone("m_ring__fuse_mid").ifPresent(b -> b.setRotY(sh.spinShown(pt)));
                        m.getBone("m_orb__fuse_mid").ifPresent(b -> b.setHidden(!sh.upShown()));
                    }
                }
                case "refuel_probe" -> {
                    if (be instanceof RefuelProbeBlockEntity rp) m.getBone("m_probe__fuse_front").ifPresent(b -> b.setPosZ(-PROBE_TRAVEL_PX * rp.outShown(pt)));
                }
                case "service_receptacle" -> {
                    if (be instanceof ServiceReceptacleBlockEntity r) rot(m, "m_fuel_door__fuse_mid", FUEL_DOOR_DEG * r.doorShown(pt), 0.0F);
                }
                case "tailhook" -> {
                    if (be instanceof TailhookBlockEntity h) { h.ccAnimate(NONE, tt, pt); rot(m, "m_hook__fuse_rear", 50.0F * h.extShown(), 0.0F); }
                }
                case "weapons_bay" -> {
                    if (be instanceof WeaponsBayBlockEntity wb) {
                        float open = Math.min(1.06F, wb.doorOpen(tt));
                        if (type == AirframeType.SR71) { int k = c.z() < 2 ? (c.x() < 0 ? 0 : 1) : 2; yfBay[k] = Math.max(yfBay[k], Math.min(1.0F, open)); }
                        else if (c.x() == 0) {
                            String bay = type == AirframeType.F117 && c.z() < 4 ? "m_bay_front_" : "m_bay_main_";
                            rot(m, bay + "l__fuse_mid", 0.0F, -80.0F * open);
                            rot(m, bay + "r__fuse_mid", 0.0F, 80.0F * open);
                        } else sideBay[c.x() < 0 ? 0 : 1] = Math.max(sideBay[c.x() < 0 ? 0 : 1], open);
                    }
                }
                case "launch_rail" -> {
                    if (type == AirframeType.F14 && c.x() != 0 && be instanceof AirStationBlockEntity rail) sideBay[c.x() < 0 ? 0 : 1] = Math.max(sideBay[c.x() < 0 ? 0 : 1], railDoor(tt - rail.fireAt()));
                }
                case "rotary_bay" -> {
                    if (be instanceof RotaryBayBlockEntity rb) {
                        float open = Math.min(1.0F, rb.doorShown(pt));
                        if (type == AirframeType.B2) rot(m, "m_bay_" + side + "__fuse_front", 0.0F, (c.x() < 0 ? -80.0F : 80.0F) * open);
                        else if (c.x() == 0) { rot(m, "m_bay_main_l__fuse_mid", 0.0F, -80.0F * open); rot(m, "m_bay_main_r__fuse_mid", 0.0F, 80.0F * open); }
                        else sideBay[c.x() < 0 ? 0 : 1] = Math.max(sideBay[c.x() < 0 ? 0 : 1], open);
                    }
                }
                case "internal_cannon" -> {
                    if (be instanceof InternalCannonBlockEntity gun) {
                        gun.ccAnimate(NONE, tt, pt);
                        final float open = gun.doorShown();
                        m.getBone(hg.cannonDoor()).ifPresent(x -> { x.setPosY(hg.cannonY() * open); x.setPosZ(hg.cannonZ() * open); });
                        final float gau = gun.barrelAngleShown();
                        m.getBone("m_gau__radome").ifPresent(x -> x.setRotZ(gau));
                    }
                }
                default -> { }
            }
        }
        rot(m, "m_bay_side_l__intake_l", 0.0F, -75.0F * sideBay[0]);
        rot(m, "m_bay_side_r__intake_r", 0.0F, 75.0F * sideBay[1]);
        if (type == AirframeType.F22) {
            final float droop = Math.max(Mth.clamp((float) fl[1] / LEF_FULL_AOA, 0.0F, 1.0F), LEF_GEAR * Mth.clamp(gearDown, 0.0F, 1.0F));
            lef(m, "l", droop, LEF_F22, LEF_AXIS);
            lef(m, "r", droop, LEF_F22, LEF_AXIS);
            final float bleed = (float) Mth.clamp((BLEED_SHUT_BPS - fl[0]) / (BLEED_SHUT_BPS - BLEED_SHUT_FROM_BPS), 0.0, 1.0);
            rot(m, "m_bleed_l__intake_l", BLEED_DEG * bleed, 0.0F);
            rot(m, "m_bleed_r__intake_r", BLEED_DEG * bleed, 0.0F);
        }
        if (type == AirframeType.FA18) {
            final float droop = Math.max(Mth.clamp((float) fl[1] / LEF_FULL_AOA, 0.0F, 1.0F), LEF_GEAR * Mth.clamp(gearDown, 0.0F, 1.0F));
            lef(m, "l", droop, LEF_FA18, LEF_AXIS_FA18);
            lef(m, "r", droop, LEF_FA18, LEF_AXIS_FA18);
        }
        if (type == AirframeType.F14) {
            final float ramp = inletSchedule(fl[0]);
            rot(m, "m_ramp_l__intake_l", RAMP_DEG * ramp, 0.0F);
            rot(m, "m_ramp_r__intake_r", RAMP_DEG * ramp, 0.0F);
        }
        if (type == AirframeType.E3) {
            final float rev = REV_DEG * Mth.clamp(airBrakeOut, 0.0F, 1.0F) * Mth.clamp(gearDown, 0.0F, 1.0F);
            final float fw = Mth.clamp(gearDown, 0.0F, 1.0F);
            for (int i = 0; i < 2; i++) {
                final String s = i == 0 ? "l" : "r";
                final float hz = s.equals("l") ? hg.wingZ() : -hg.wingZ(), hx = (float) Math.sqrt(1.0F - hz * hz);
                ModWingBlockEntity.hinge(m, "m_flap_" + s + "__flap_" + s, hx, 0.0F, hz, e3Flap[i] + FOWLER_DEG * fw);
                m.getBone("m_flap_" + s + "__flap_" + s).ifPresent(b -> { b.setPosZ(FOWLER_AFT_PX * fw); b.setPosY(-FOWLER_DROP_PX * fw); });
            }
            for (String s : new String[] { "l", "r" })
                for (String p : new String[] { "in", "out" }) {
                    rot(m, "m_rev_" + s + "_" + p + "_up__engine_" + s, rev, 0.0F);
                    rot(m, "m_rev_" + s + "_" + p + "_dn__engine_" + s, -rev, 0.0F);
                }
        }
        if (type == AirframeType.SU34) {
            final float suRamp = inletSchedule(fl[0]);
            rot(m, "m_ramp_l__intake_l", RAMP_DEG * suRamp, 0.0F);
            rot(m, "m_ramp_r__intake_r", RAMP_DEG * suRamp, 0.0F);
        }
        if (type == AirframeType.TYPHOON) {
            final float cowl = Math.max(Mth.clamp((float) fl[1] / LEF_FULL_AOA, 0.0F, 1.0F), LEF_GEAR * Mth.clamp(gearDown, 0.0F, 1.0F));
            rot(m, "m_cowl_l__intake_l", COWL_DEG * cowl, 0.0F);
            rot(m, "m_cowl_r__intake_r", COWL_DEG * cowl, 0.0F);
        }
        if (type == AirframeType.B2) {
            final float aux = (float) Mth.clamp((BLEED_SHUT_BPS - fl[0]) / (BLEED_SHUT_BPS - BLEED_SHUT_FROM_BPS), 0.0, 1.0);
            rot(m, "m_aux_l__fuse_mid", AUX_DEG * aux, 0.0F);
            rot(m, "m_aux_r__fuse_mid", AUX_DEG * aux, 0.0F);
        }
        if (type == AirframeType.F117) {
            final float stow = 1.0F - Mth.clamp(gearDown, 0.0F, 1.0F);
            m.getBone("m_ant_top__fuse_mid").ifPresent(b -> b.setPosY(-ANT_STOW_PX * stow));
            m.getBone("m_ant_bot__fuse_mid").ifPresent(b -> b.setPosY(ANT_STOW_PX * stow));
        }
        if (type == AirframeType.SR71) {
            rot(m, "m_yfbay_fl__fuse_front", 0.0F, -85.0F * yfBay[0]);
            rot(m, "m_yfbay_fr__fuse_front", 0.0F, 85.0F * yfBay[1]);
            rot(m, "m_yfbay_al__fuse_mid", 0.0F, -85.0F * yfBay[2]);
            rot(m, "m_yffin__fuse_rear", 0.0F, 90.0F * Mth.clamp(yfFin, 0.0F, 1.0F));
        }

        String zones = cockpit.frameZonesShown();
        AirframeZone[] order = AirframeZone.values();
        for (int i = 0; i < order.length && i < zones.length(); i++) {
            char ch = zones.charAt(i);
            int st = Mth.clamp(ch >= 'a' ? ch - 'a' : ch - '0', 0, 3);
            if (st > 0) damage(st, order[i].id);
        }
        for (String z : ZONES) {
            int st = state.getOrDefault(z, 0);
            final boolean gone = st >= 3 || (z.equals("canopy") && type.cabin == null), hurt = st == 1 || st == 2, crit = st == 2;
            final boolean raised = z.startsWith("aileron") && fold[z.endsWith("_l") ? 0 : 1] > 1.0F;
            final boolean stub = st >= 3 && !z.equals("canopy") && !z.startsWith("gear") && !raised && state.getOrDefault(host(z), 0) < 3;
            m.getBone("z_" + z).ifPresent(b -> b.setHidden(gone));
            m.getBone("z_" + z + "_hurt").ifPresent(b -> b.setHidden(!hurt));
            m.getBone("z_" + z + "_crit").ifPresent(b -> b.setHidden(!crit));
            m.getBone("z_" + z + "_stub").ifPresent(b -> b.setHidden(!stub));
        }
        String fitted = "," + cockpit.frameUpgradesShown();
        for (String[] list : new String[][] { UPGRADES, KITS, YF12 })
            for (String u : list) {
                final boolean off = !fitted.contains("," + u.substring(0, u.indexOf('_')) + ",") || state.getOrDefault(u.substring(u.indexOf("__") + 2), 0) >= 3;
                m.getBone("u_" + u).ifPresent(b -> b.setHidden(off));
            }
        final boolean yf = fitted.contains("," + AirframeUpgrade.YF12_ID + ",");
        for (String u : YF12) m.getBone("n_" + u).ifPresent(b -> b.setHidden(yf));
        if (yf) m.getBone("u_radar__radome").ifPresent(b -> b.setHidden(true));
        if (fitted.contains(",awacs,"))
            for (String z : new String[] { "fuse_mid", "fuse_rear" }) m.getBone("m_awdome__" + z).ifPresent(b -> b.setRotY((float) (tt * 0.9)));
        final boolean vectoring = fitted.contains(",vector,"), noSeat = cockpit.ejectedShown() || state.getOrDefault("fuse_front", 0) >= 3;
        for (String side : new String[] { "l", "r" })
            m.getBone("m_nozzle_" + side + "__engine_" + side).ifPresent(b -> b.setHidden(vectoring || state.getOrDefault("engine_" + side, 0) >= 3));
        m.getBone("m_seat__fuse_front").ifPresent(b -> b.setHidden(noSeat));
        m.getBone("m_seat2__fuse_front").ifPresent(b -> b.setHidden(noSeat));
        final boolean noCanopy = type.cabin == null || cockpit.ejectedShown() || state.getOrDefault("canopy", 0) >= 3;
        m.getBone("m_canopy__canopy").ifPresent(b -> b.setHidden(noCanopy));
        if (type.cabin != null) cabin(cockpit, pt, m);
        m.getBone("base").ifPresent(b -> { b.setPosX(0.0F); b.setPosZ(0.0F); b.setRotX(0.0F); b.setRotZ(0.0F); });
    }
}
