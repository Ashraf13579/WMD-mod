package com.ashraf.wmd;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import software.bernie.geckolib.cache.GeckoLibCache;

final class JetFrames {

    private JetFrames() {}

    private static final int HOLD_TICKS = 10;

    private static long clock;

    static void tick() { clock++; }

    static long now() { return clock; }
    private static final Map<Long, Long> COVERED = Statics.client(new HashMap<>());

    private static final Map<Long, AirframeType> COVERED_TYPE = Statics.client(new HashMap<>());

    private record Fold(long until, BlockPos wing, Direction right, Direction back, double out, double up, int side, float swing, double shift, double drop) {}

    private static final Map<Long, Fold> FOLDS = Statics.client(new HashMap<>());

    private static final Map<Long, long[]> SWIVEL = Statics.client(new HashMap<>());

    static float swivel(BlockEntity engine, float pt) {
        if (SWIVEL.isEmpty() || engine.getLevel() == null) return 0.0F;
        long[] v = SWIVEL.get(engine.getBlockPos().asLong());
        if (v == null) return 0.0F;
        if (v[0] < clock) return 0.0F;
        return engine.getLevel().getBlockEntity(BlockPos.of(v[1])) instanceof LiftFanBlockEntity fan ? fan.spoolShown(pt) : 0.0F;
    }

    static AirframeType swivelType(BlockEntity engine) {
        long[] v = SWIVEL.isEmpty() ? null : SWIVEL.get(engine.getBlockPos().asLong());
        return v == null ? null : AirframeType.values()[(int) v[2]];
    }

    static boolean store(String id) {
        return switch (id) {
            case "pylon", "launch_rail", "gun_pod", "rocket_pod", "targeting_pod", "drop_tank", "jammer_pod", "drogue_pod" -> true;
            default -> false;
        };
    }

    static boolean installed(AirframeType type) {
        return GeckoLibCache.getBakedModels().containsKey(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "geo/block/" + type.mesh + ".geo.json"));
    }

    static List<JetDesign.Cell> cells(AirframeType type) { return JetDamage.cells(type); }
    static BlockPos at(JetCockpitBlockEntity cockpit, JetDesign.Cell c) { return JetDamage.at(cockpit, c); }
    static boolean there(Level lv, BlockPos p, JetDesign.Cell c) { return JetDamage.there(lv, p, c); }

    static void cover(JetCockpitBlockEntity cockpit) {
        Level lv = cockpit.getLevel();
        if (lv == null) return;
        long now = clock, gameNow = lv.getGameTime();
        Long stamp = COVERED.get(cockpit.getBlockPos().asLong());
        if (stamp != null && stamp == now + HOLD_TICKS) return;
        if (COVERED.size() > 4096) { COVERED.clear(); COVERED_TYPE.clear(); UNDER_SKIN.clear(); FOLDS.clear(); SWIVEL.clear(); JetEngineBlockEntity.FRAME_NOZZLES.clear(); }
        AirframeType type = cockpit.frameType();
        COVERED.put(cockpit.getBlockPos().asLong(), now + HOLD_TICKS);
        COVERED_TYPE.put(cockpit.getBlockPos().asLong(), type);
        for (JetDesign.Cell c : JetDamage.cells(cockpit)) {
            if (c.id().startsWith("mod_cockpit") || c.id().equals("mod_b2_front")) continue;
            BlockPos p = at(cockpit, c);
            if (!store(c.id())) { if (there(lv, p, c)) { COVERED.put(p.asLong(), now + HOLD_TICKS); COVERED_TYPE.put(p.asLong(), type); } }
            else if (Math.abs(c.x()) >= 2 && type.saddleFits(c.x())) UNDER_SKIN.put(p.asLong(), now + HOLD_TICKS);
        }

        for (int rx : type.rackX) {
            if (Math.abs(rx) >= 2 && type.saddleFits(rx))
                UNDER_SKIN.put(at(cockpit, new JetDesign.Cell("pylon", rx, 0, type.rackAt(rx), false, false, false)).asLong(), now + HOLD_TICKS);
        }
        if (type.nozzle() != null) {
            double[] n = type.nozzle();
            for (JetDesign.Cell c : cells(type)) {
                if (!c.id().endsWith("_jet")) continue;
                double nz = n[2] - (c.z() + type.frameShift());
                double[][] exits = { { -n[0], n[1] - c.y(), nz, 0.0, 1.0 }, { n[0], n[1] - c.y(), nz, 0.0, 1.0 } };
                if (n.length >= 5) {
                    double oz = n[4] - (c.z() + type.frameShift());
                    exits = new double[][] { exits[0], exits[1], { -n[3], n[1] - c.y(), oz, 0.0, 1.0 }, { n[3], n[1] - c.y(), oz, 0.0, 1.0 } };
                }
                JetEngineBlockEntity.FRAME_NOZZLES.put(at(cockpit, c).asLong(), new JetEngineBlockEntity.FrameNozzles(gameNow + HOLD_TICKS, exits));
            }
        }
        if (type.swivel != null) {
            BlockPos engine = null, fan = null;
            for (JetDesign.Cell c : cells(type)) {
                if (c.id().equals("single_jet")) engine = at(cockpit, c);
                if (c.id().equals("lift_fan")) fan = at(cockpit, c);
            }
            if (engine != null && fan != null) SWIVEL.put(engine.asLong(), new long[] { now + HOLD_TICKS, fan.asLong(), type.ordinal() });
        }

        if (type.foldX > 0.0) {
            Direction fwd = cockpit.getBlockState().getValue(MachineBlock.FACING).getOpposite();
            for (JetDesign.Cell w : cells(type)) {
                if (!"wing".equals(JetDamage.kind(w.id()))) continue;
                int side = Integer.signum(w.x());
                for (int x = 1; x <= (int) Math.ceil(type.shape.halfSpan()); x++) {
                    if (!type.folds(x)) continue;
                    JetDesign.Cell s = new JetDesign.Cell("pylon", side * x, 0, type.rackZ, false, false, false);
                    FOLDS.put(at(cockpit, s).asLong(), new Fold(now + HOLD_TICKS, at(cockpit, w), fwd.getClockWise(), fwd.getOpposite(),
                            side * type.foldX - s.x(), type.foldY - s.y(), side, 0.0F, 0.0, 0.0));
                }
                for (JetDesign.Cell s : JetDamage.cells(cockpit)) {
                    if (!store(s.id()) || Integer.signum(s.x()) != side || !type.folds(Math.abs(s.x()))) continue;
                    FOLDS.put(at(cockpit, s).asLong(), new Fold(now + HOLD_TICKS, at(cockpit, w), fwd.getClockWise(), fwd.getOpposite(),
                            side * type.foldX - s.x(), type.foldY - s.y(), side, 0.0F, 0.0, 0.0));
                }
            }
        }

        if (type.swing != null) {
            Direction fwd = cockpit.getBlockState().getValue(MachineBlock.FACING).getOpposite();
            for (JetDesign.Cell w : cells(type)) {
                if (!"wing".equals(JetDamage.kind(w.id()))) continue;
                int side = Integer.signum(w.x());
                for (int x = (int) Math.ceil(type.swing.pivotX()); x <= (int) Math.ceil(type.shape.halfSpan()); x++) {
                    JetDesign.Cell s = new JetDesign.Cell("pylon", side * x, 0, type.rackZ, false, false, false);
                    FOLDS.put(at(cockpit, s).asLong(), new Fold(now + HOLD_TICKS, at(cockpit, w), fwd.getClockWise(), fwd.getOpposite(),
                            x - type.swing.pivotX(), type.rackZ - type.swing.pivotZ() + type.mountAft(x), side, type.swing.share(), type.mountAft(x), type.mountDrop(x)));
                }
                for (JetDesign.Cell s : JetDamage.cells(cockpit)) {
                    if (!store(s.id()) || Integer.signum(s.x()) != side || Math.abs(s.x()) < type.swing.pivotX()) continue;
                    FOLDS.put(at(cockpit, s).asLong(), new Fold(now + HOLD_TICKS, at(cockpit, w), fwd.getClockWise(), fwd.getOpposite(),
                            Math.abs(s.x()) - type.swing.pivotX(), s.z() - type.swing.pivotZ() + type.mountAft(s.x()), side, type.swing.share(), type.mountAft(s.x()), type.mountDrop(s.x())));
                }
            }
        } else if (type.foldX <= 0.0) {
            Direction fwd = cockpit.getBlockState().getValue(MachineBlock.FACING).getOpposite();
            for (JetDesign.Cell w : cells(type)) {
                if (!"wing".equals(JetDamage.kind(w.id()))) continue;
                int side = Integer.signum(w.x());
                for (int rx : type.rackX) {
                    if (Integer.signum(rx) != side) continue;
                    double sh = type.mountAft(rx), dr = type.mountDrop(rx);
                    if (sh != 0.0 || dr != 0.0) FOLDS.put(at(cockpit, new JetDesign.Cell("pylon", rx, 0, type.rackAt(rx), false, false, false)).asLong(),
                            new Fold(now + HOLD_TICKS, at(cockpit, w), fwd.getClockWise(), fwd.getOpposite(), 0.0, 0.0, side, 0.0F, sh, dr));
                }
                for (JetDesign.Cell s : JetDamage.cells(cockpit)) {
                    if (!store(s.id()) || Integer.signum(s.x()) != side) continue;
                    double sh = type.mountAft(s.x()), dr = type.mountDrop(s.x());
                    if (sh != 0.0 || dr != 0.0) FOLDS.put(at(cockpit, s).asLong(),
                            new Fold(now + HOLD_TICKS, at(cockpit, w), fwd.getClockWise(), fwd.getOpposite(), 0.0, 0.0, side, 0.0F, sh, dr));
                }
            }
        }
    }

    private static Fold fold(BlockEntity be) {
        if (FOLDS.isEmpty() || be.getLevel() == null) return null;
        Fold f = FOLDS.get(be.getBlockPos().asLong());
        if (f == null) return null;
        if (f.until() < clock) return null;
        return store(BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath()) ? f : null;
    }

    static boolean onFold(BlockEntity be) { return fold(be) != null; }

    static boolean pushFold(BlockEntity be, float pt, PoseStack ps) {
        Fold f = fold(be);
        if (f == null || !(be.getLevel().getBlockEntity(f.wing()) instanceof ModWingBlockEntity w)) return false;
        float deg = w.foldShown(pt);
        if (deg < 0.05F && f.shift() == 0.0 && f.drop() == 0.0) return false;
        if (f.swing() > 0.0F) {
            double a = Math.toRadians(f.swing() * deg);
            double out = f.out() * Math.cos(a) - f.up() * Math.sin(a), aft = f.out() * Math.sin(a) + f.up() * Math.cos(a);
            double dr = f.side() * (out - f.out()), db = aft - (f.up() - f.shift());
            ps.pushPose();
            ps.translate(f.right().getStepX() * dr + f.back().getStepX() * db, f.drop(), f.right().getStepZ() * dr + f.back().getStepZ() * db);
            return true;
        }
        if (deg < 0.05F) {
            ps.pushPose();
            ps.translate(f.back().getStepX() * f.shift(), f.drop(), f.back().getStepZ() * f.shift());
            return true;
        }
        double hx = 0.5 + f.right().getStepX() * f.out(), hy = f.up(), hz = 0.5 + f.right().getStepZ() * f.out();
        ps.pushPose();
        ps.translate(hx, hy, hz);
        ps.mulPose(Axis.of(new org.joml.Vector3f(f.back().getStepX(), 0.0F, f.back().getStepZ())).rotationDegrees(f.side() * deg));
        ps.translate(-hx, -hy, -hz);
        return true;
    }

    private static final Map<Long, Long> UNDER_SKIN = Statics.client(new HashMap<>());

    static boolean underSkin(BlockEntity be) {
        Long marked = UNDER_SKIN.isEmpty() ? null : UNDER_SKIN.get(be.getBlockPos().asLong());
        return marked != null && marked >= clock;
    }

    static boolean covers(BlockEntity be) {
        if (COVERED.isEmpty() || be.getLevel() == null || be instanceof JetCockpitBlockEntity) return false;
        Long until = COVERED.get(be.getBlockPos().asLong());
        return until != null && until >= clock;
    }

    static AirframeType frameTypeAbove(BlockEntity be) {
        if (COVERED.isEmpty() || be.getLevel() == null) return null;
        BlockPos up = be.getBlockPos().above();
        BlockEntity ube = be.getLevel().getBlockEntity(up);
        if (ube instanceof MachinePartBlockEntity mp && mp.getController() != null) up = mp.getController();
        Long until = COVERED.get(up.asLong());
        return until != null && until >= clock ? COVERED_TYPE.get(up.asLong()) : null;
    }
}
