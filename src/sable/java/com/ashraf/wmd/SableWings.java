package com.ashraf.wmd;

import org.joml.Vector3d;
import org.joml.Vector3dc;

import dev.ryanhcode.sable.api.block.BlockSubLevelLiftProvider;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class SableWings {

    private SableWings() {}

    static WingSectionBlock section(BlockBehaviour.Properties p) { return new Section(p); }

    static ControlSurfaceBlock control(BlockBehaviour.Properties p) { return new Control(p); }

    static ModWingBlock modWing(BlockBehaviour.Properties p, ModWingBlock.Kind kind) { return new ModWing(p, kind); }

    static final class ModWing extends ModWingBlock implements BlockSubLevelLiftProvider {
        ModWing(BlockBehaviour.Properties p, ModWingBlock.Kind kind) { super(p, kind); }
        @Override public Direction sable$getNormal(BlockState state) { return Direction.UP; }
        @Override public float sable$getLiftScalar() { return Balance.WING_LIFT_SCALAR; }

        @Override public float sable$getParallelDragScalar() { return Balance.WING_PLATE_SCALAR * kind.liftMult * 2.8F; }

        @Override
        public void sable$contributeLiftAndDrag(LiftProviderContext ctx, ServerSubLevel subLevel, Pose3d localPose, double timeStep, Vector3dc linearVelocity,
                                                 Vector3dc angularVelocity, Vector3d linearImpulse, Vector3d angularImpulse, LiftProviderGroup group) {
            float[] fs = ModWingBlock.flightState(subLevel.getLevel().dimension(), ctx.pos());
            float dragMult = (fs != null && fs.length >= 3) ? fs[2] : kind.drag;
            double spd = linearVelocity.length();
            if (spd > 1.0 && Math.abs(dragMult - 1.0F) > 0.01F) {
                double k = -(dragMult - 1.0F) * Balance.MODJET_DRAG_SCALAR * spd * timeStep;
                linearImpulse.add(linearVelocity.x() * k, linearVelocity.y() * k, linearVelocity.z() * k);
            }
            if (kind.liftMult <= 0.01F) return;
            float factor = fs == null ? 1.0F : fs[0];
            if (factor <= 0.01F) return;
            float ctrl = fs == null ? 0.0F : fs[1];
            Direction facing = ctx.state().hasProperty(MachineBlock.FACING) ? ctx.state().getValue(MachineBlock.FACING) : Direction.NORTH;
            Vec3 f = Vec3.atLowerCornerOf(facing.getNormal());
            Vec3 n = ctx.dir();
            Balance.JetTune tune = tune(kind);

            float pull = pullShare(subLevel, linearVelocity, f, n);
            if (kind.tail && ctrl < 0.0F) ctrl *= pull;
            if (kind == ModWingBlock.Kind.CANARD && ctrl > 0.0F) ctrl *= pull;

            if (kind.isWing()) {
                int side = ctx.state().hasProperty(WingParts.MIRROR) && ctx.state().getValue(WingParts.MIRROR) ? -1 : 1;
                int spanOut = kind == ModWingBlock.Kind.B2_WING ? 3 : 2;
                int fwdBias = (kind == ModWingBlock.Kind.WING_E3 || kind == ModWingBlock.Kind.NIGHTHAWK_WING) ? -2 : kind == ModWingBlock.Kind.B2_WING ? 0 : -1;
                BlockPos midSpan = Machines.toWorld(ctx.pos(), facing, Direction.UP, side * spanOut, 0, fwdBias);
                double camDeg = (kind == ModWingBlock.Kind.WING_E3 || kind == ModWingBlock.Kind.NIGHTHAWK_WING) ? 3.2 : 2.5;
                double cam = Math.toRadians(camDeg) * Balance.WING_CS_SIGN;
                Vec3 nFix = n.scale(Math.cos(cam)).subtract(f.scale(Math.sin(cam)));
                Vector3d linF = new Vector3d(), angF = new Vector3d();
                BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(new LiftProviderContext(midSpan, ctx.state(), nFix),
                        subLevel, localPose, timeStep, linearVelocity, angularVelocity, linF, angF, group);
                Vec3 arm = Vec3.atLowerCornerOf(Machines.toWorld(BlockPos.ZERO, facing, Direction.UP, 1, 0, 0)).scale(tune.side())
                        .add(Vec3.atLowerCornerOf(Machines.toWorld(BlockPos.ZERO, facing, Direction.UP, 0, 0, 1)).scale(tune.shift()));
                moved(angF, arm, linF);
                float kFix = factor * 0.80F;
                linearImpulse.add(linF.mul(kFix));
                angularImpulse.add(angF.mul(kFix));

                double a = Math.toRadians(ctrl * tune.aileron() * Balance.MODJET_AIL_BOOST + camDeg) * Balance.WING_CS_SIGN;
                Vec3 nCtrl = n.scale(Math.cos(a)).subtract(f.scale(Math.sin(a)));
                Vector3d linC = new Vector3d(), angC = new Vector3d();
                BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(new LiftProviderContext(midSpan, ctx.state(), nCtrl),
                        subLevel, localPose, timeStep, linearVelocity, angularVelocity, linC, angC, group);
                moved(angC, arm, linC);
                float kCtrl = factor * 0.20F;
                linearImpulse.add(linC.mul(kCtrl));
                angularImpulse.add(angC.mul(kCtrl));

                if (fs != null && fs.length >= 7 && fs[6] > 0.0F) linearImpulse.add(new Vector3d(linF).add(linC).mul(tune.pull() * fs[6]));
            } else if (kind.tail) {

                Vector3d linF = new Vector3d(), angF = new Vector3d();
                BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(new LiftProviderContext(ctx.pos(), ctx.state(), tilted(n, f, tune.incidence())),
                        subLevel, localPose, timeStep, linearVelocity, angularVelocity, linF, angF, group);
                float kFix = factor * 0.35F;
                linearImpulse.add(linF.mul(kFix));
                angularImpulse.add(angF.mul(kFix));

                Vec3 nCtrl = tilted(n, f, ctrl * tune.elevator() * Balance.MODJET_ELEV_BOOST + tune.incidence());
                Vector3d linC = new Vector3d(), angC = new Vector3d();
                BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(new LiftProviderContext(ctx.pos(), ctx.state(), nCtrl),
                        subLevel, localPose, timeStep, linearVelocity, angularVelocity, linC, angC, group);
                float kCtrl = factor * 0.65F;
                linearImpulse.add(linC.mul(kCtrl));
                angularImpulse.add(angC.mul(kCtrl));
            } else {
                float eff = kind == ModWingBlock.Kind.CANARD ? factor * 0.45F : factor;
                LiftProviderContext c = ctx;
                if (Math.abs(ctrl) > 0.05F) {
                    double a = Math.toRadians(ctrl) * Balance.WING_CS_SIGN;
                    c = new LiftProviderContext(ctx.pos(), ctx.state(), n.scale(Math.cos(a)).subtract(f.scale(Math.sin(a))));
                }
                if (eff < 0.99F) {
                    Vector3d lin = new Vector3d(), ang = new Vector3d();
                    BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(c, subLevel, localPose, timeStep, linearVelocity, angularVelocity, lin, ang, group);
                    linearImpulse.add(lin.mul(eff));
                    angularImpulse.add(ang.mul(eff));
                } else {
                    BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(c, subLevel, localPose, timeStep, linearVelocity, angularVelocity, linearImpulse, angularImpulse, group);
                }
            }
            if (kind.tail || kind == ModWingBlock.Kind.B2_REAR) {
                fin(ctx, fs, factor, subLevel, localPose, timeStep, linearVelocity, angularVelocity, linearImpulse, angularImpulse, group);
                damp(ctx, factor, subLevel, localPose, timeStep, linearVelocity, angularVelocity, linearImpulse, angularImpulse);
                JetStability.publish(subLevel.getUniqueId(), pull, subLevel.getLevel().getGameTime());
            }
            if (kind == ModWingBlock.Kind.B2_WING && fs != null && fs.length >= 6) flyingWing(ctx, fs, factor, subLevel, localPose, timeStep, linearVelocity, angularVelocity, linearImpulse, angularImpulse, group);
        }

        private static float pullShare(ServerSubLevel subLevel, Vector3dc linearVelocity, Vec3 f, Vec3 n) {
            Vector3d v = new Vector3d(linearVelocity);
            subLevel.logicalPose().transformNormalInverse(v);
            double along = v.x * f.x + v.y * f.y + v.z * f.z, up = v.x * n.x + v.y * n.y + v.z * n.z;
            return JetStability.share(Math.toDegrees(Math.atan2(-up, along)), v.length());
        }

        private void damp(LiftProviderContext ctx, float factor, ServerSubLevel subLevel, Pose3d localPose, double timeStep, Vector3dc linearVelocity,
                          Vector3dc angularVelocity, Vector3d linearImpulse, Vector3d angularImpulse) {
            Balance.JetDamp d = Balance.MODJET_DAMP.getOrDefault(kind.id, Balance.MODJET_DAMP.get("mod_tail_f22"));
            Direction facing = ctx.state().hasProperty(MachineBlock.FACING) ? ctx.state().getValue(MachineBlock.FACING) : Direction.NORTH;
            Direction right = facing.getClockWise();
            Vec3 up = ctx.dir(), side = Vec3.atLowerCornerOf(Direction.get(Direction.AxisDirection.POSITIVE, right.getAxis()).getNormal());
            float scale = factor / (kind.liftMult * 2.8F);
            couple(ctx, facing, up, (float) d.pitch() * scale, subLevel, localPose, timeStep, linearVelocity, angularVelocity, linearImpulse, angularImpulse);
            couple(ctx, facing, side, (float) d.yaw() * scale, subLevel, localPose, timeStep, linearVelocity, angularVelocity, linearImpulse, angularImpulse);
            couple(ctx, right, up, (float) d.roll() * scale, subLevel, localPose, timeStep, linearVelocity, angularVelocity, linearImpulse, angularImpulse);
        }

        private void couple(LiftProviderContext ctx, Direction along, Vec3 normal, float k, ServerSubLevel subLevel, Pose3d localPose, double timeStep,
                            Vector3dc linearVelocity, Vector3dc angularVelocity, Vector3d linearImpulse, Vector3d angularImpulse) {
            for (int i = -1; i <= 1; i++) {
                float w = i == 0 ? -2.0F : 1.0F;
                Vector3d lin = new Vector3d(), ang = new Vector3d();
                BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(
                        new LiftProviderContext(ctx.pos().relative(along, i * Balance.MODJET_DAMP_ARM), ctx.state(), normal),
                        subLevel, localPose, timeStep, linearVelocity, angularVelocity, lin, ang, null);
                linearImpulse.add(lin.mul(k * w));
                angularImpulse.add(ang.mul(k * w));
            }
        }

        private static Balance.JetTune tune(ModWingBlock.Kind kind) { return Balance.MODJET_TUNE.getOrDefault(kind.id, Balance.JetTune.NONE); }

        private static Vec3 tilted(Vec3 n, Vec3 f, double deg) {
            double a = Math.toRadians(deg) * Balance.WING_CS_SIGN;
            return n.scale(Math.cos(a)).subtract(f.scale(Math.sin(a)));
        }

        private static void moved(Vector3d angular, Vec3 arm, Vector3d linear) { angular.add(new Vector3d(arm.x, arm.y, arm.z).cross(linear)); }

        private void flyingWing(LiftProviderContext ctx, float[] fs, float factor, ServerSubLevel subLevel, Pose3d localPose, double timeStep, Vector3dc linearVelocity,
                                Vector3dc angularVelocity, Vector3d linearImpulse, Vector3d angularImpulse, LiftProviderGroup group) {
            Direction facing = ctx.state().hasProperty(MachineBlock.FACING) ? ctx.state().getValue(MachineBlock.FACING) : Direction.NORTH;
            int side = ctx.state().hasProperty(WingParts.MIRROR) && ctx.state().getValue(WingParts.MIRROR) ? -1 : 1;
            Vec3 f = Vec3.atLowerCornerOf(facing.getNormal()), n = ctx.dir();
            float elev = fs[4], open = fs[5];
            if (elev < 0.0F) elev *= pullShare(subLevel, linearVelocity, f, n);
            Balance.JetTune tune = tune(kind);
            double bent = elev + tune.incidence();
            if (Math.abs(bent) > 0.05) {
                BlockPos at = Machines.toWorld(ctx.pos(), facing, Direction.UP, side * Balance.MODJET_ELEVON_X, 0, Balance.MODJET_ELEVON_AFT);
                Vector3d lin = new Vector3d(), ang = new Vector3d(), lin0 = new Vector3d(), ang0 = new Vector3d();
                BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(new LiftProviderContext(at, ctx.state(), tilted(n, f, bent)),
                        subLevel, localPose, timeStep, linearVelocity, angularVelocity, lin, ang, group);
                BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(new LiftProviderContext(at, ctx.state(), n), subLevel, localPose, timeStep,
                        linearVelocity, angularVelocity, lin0, ang0, group);
                float k = factor * Balance.MODJET_ELEVON_SHARE * (float) tune.elevator();
                linearImpulse.add(lin.sub(lin0).mul(k));
                angularImpulse.add(ang.sub(ang0).mul(k));
            }
            if (open > 0.01F) {
                BlockPos tip = Machines.toWorld(ctx.pos(), facing, Direction.UP, side * Balance.MODJET_DRAG_RUDDER_X, 0, Balance.MODJET_DRAG_RUDDER_AFT);
                Vector3d lin = new Vector3d(), ang = new Vector3d();
                BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(new LiftProviderContext(tip, ctx.state(), f), subLevel, localPose, timeStep,
                        linearVelocity, angularVelocity, lin, ang, group);
                float k = factor * open * Balance.MODJET_DRAG_RUDDER_SHARE * (float) tune.dragRudder();
                linearImpulse.add(lin.mul(k));
                angularImpulse.add(ang.mul(k));
            }
        }

        private void fin(LiftProviderContext ctx, float[] fs, float factor, ServerSubLevel subLevel, Pose3d localPose, double timeStep, Vector3dc linearVelocity,
                         Vector3dc angularVelocity, Vector3d linearImpulse, Vector3d angularImpulse, LiftProviderGroup group) {
            Direction facing = ctx.state().hasProperty(MachineBlock.FACING) ? ctx.state().getValue(MachineBlock.FACING) : Direction.NORTH;
            Direction side = Direction.get(Direction.AxisDirection.POSITIVE, facing.getClockWise().getAxis());
            Vec3 n = Vec3.atLowerCornerOf(side.getNormal()), f = Vec3.atLowerCornerOf(facing.getNormal());
            float rud = fs == null || fs.length < 4 ? 0.0F : fs[3];
            BlockPos at = kind == ModWingBlock.Kind.B2_REAR ? ctx.pos().relative(facing.getOpposite(), Balance.MODJET_B2_FIN_AFT) : ctx.pos();
            float k = factor * ModWingBlock.finShare(kind) * 0.55F * (float) tune(kind).fin();

            Vector3d linF = new Vector3d(), angF = new Vector3d();
            BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(new LiftProviderContext(at, ctx.state(), n), subLevel, localPose, timeStep,
                    linearVelocity, angularVelocity, linF, angF, group);
            linearImpulse.add(linF.mul(k * 0.70F));
            angularImpulse.add(angF.mul(k * 0.70F));

            Vec3 nRud = n;
            if (Math.abs(rud) > 0.05F) {
                double a = Math.toRadians(rud) * Balance.WING_CS_SIGN;
                nRud = n.scale(Math.cos(a)).subtract(f.scale(Math.sin(a)));
            }
            Vector3d linR = new Vector3d(), angR = new Vector3d();
            BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(new LiftProviderContext(at, ctx.state(), nRud), subLevel, localPose, timeStep,
                    linearVelocity, angularVelocity, linR, angR, group);
            linearImpulse.add(linR.mul(k * 0.30F));
            angularImpulse.add(angR.mul(k * 0.30F));
        }
    }

    static final class Section extends WingSectionBlock implements BlockSubLevelLiftProvider {
        Section(BlockBehaviour.Properties p) { super(p); }
        @Override public Direction sable$getNormal(BlockState state) { return WingParts.normal(state); }
        @Override public float sable$getLiftScalar() { return Balance.WING_LIFT_SCALAR; }
        @Override public float sable$getParallelDragScalar() { return Balance.WING_PLATE_SCALAR; }
    }

    static final class Control extends ControlSurfaceBlock implements BlockSubLevelLiftProvider {
        Control(BlockBehaviour.Properties p) { super(p); }
        @Override public float sable$getLiftScalar() { return Balance.WING_LIFT_SCALAR; }
        @Override public float sable$getParallelDragScalar() { return Balance.WING_PLATE_SCALAR; }

        @Override public Direction sable$getNormal(BlockState state) { return WingParts.normal(state); }

        @Override
        public void sable$contributeLiftAndDrag(LiftProviderContext ctx, ServerSubLevel subLevel, Pose3d localPose, double timeStep, Vector3dc linearVelocity,
                                                 Vector3dc angularVelocity, Vector3d linearImpulse, Vector3d angularImpulse, LiftProviderGroup group) {
            float d = ControlSurfaceBlock.deflection(subLevel.getLevel().dimension(), ctx.pos());
            LiftProviderContext c = ctx;
            if (Math.abs(d) > 0.05F) {
                double a = Math.toRadians(d) * Balance.WING_CS_SIGN;
                Vec3 n = ctx.dir(), f = WingParts.forward(ctx.state());
                c = new LiftProviderContext(ctx.pos(), ctx.state(), n.scale(Math.cos(a)).subtract(f.scale(Math.sin(a))));
            }
            BlockSubLevelLiftProvider.super.sable$contributeLiftAndDrag(c, subLevel, localPose, timeStep, linearVelocity, angularVelocity, linearImpulse, angularImpulse, group);
        }
    }
}
