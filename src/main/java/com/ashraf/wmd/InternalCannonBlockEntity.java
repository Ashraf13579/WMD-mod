package com.ashraf.wmd;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class InternalCannonBlockEntity extends GunPodBlockEntity {

    private static final float SLIDE = 8.4F;
    private static final float AFT = 11.4F;

    private float doorOpen;
    float doorShown() { return doorOpen; }
    private double icAngle, icLastT = Double.NaN;

    static final float SPIN_UP = 0.22F, SPIN_DOWN = 0.07F;
    private float spin;

    float barrelAngleShown() { return (float) icAngle; }

    public InternalCannonBlockEntity(BlockPos pos, BlockState state) {
        super(AirBlocks.INTERNAL_CANNON_BE.get(), pos, state);
    }

    @Override
    public void ccAnimate(CcBones model, double tt, float pt) {
        boolean fire = firingShown();
        if (!Double.isNaN(icLastT) && tt > icLastT) {
            double dt = Math.min(5.0, tt - icLastT);
            doorOpen += (float) (((fire ? 1.0F : 0.0F) - doorOpen) * Math.min(1.0, 0.35 * dt));
            spin += ((fire ? 1.0F : 0.0F) - spin) * (float) Math.min(1.0, (fire ? SPIN_UP : SPIN_DOWN) * dt);
            if (spin < 0.002F) spin = 0.0F;
            icAngle = (icAngle + Balance.GPOD_BARREL_RATE * spin * dt) % (Math.PI * 2.0);
        }
        if (Double.isNaN(icLastT) || tt > icLastT) icLastT = tt;

        boolean fit = InternalCannonBlock.fittedF22(level, worldPosition, getBlockState());
        boolean dark = ClientHemp.darkAt(worldPosition.getX() + 0.5, worldPosition.getZ() + 0.5);
        final boolean fl = fire && !dark && ((long) tt) % 2 == 0;
        final float d = doorOpen;
        final float a = (float) icAngle;

        model.getBone("base").ifPresent(b -> b.setHidden(fit));
        model.getBone("housing").ifPresent(b -> b.setHidden(fit));
        model.getBone("barrels").ifPresent(b -> { b.setHidden(fit); b.setRotZ(a); });
        model.getBone("door").ifPresent(b -> { b.setHidden(fit); b.setPosY(-d * SLIDE); });
        model.getBone("flash").ifPresent(b -> b.setHidden(fit || !fl));

        model.getBone("fit_f22").ifPresent(b -> b.setHidden(!fit));
        model.getBone("fit_f22_door").ifPresent(b -> { b.setHidden(!fit); b.setPosZ(d * AFT); });
        model.getBone("fit_f22_flash").ifPresent(b -> b.setHidden(!fit || !fl));
    }

    @Override
    Vec3[] muzzleRay(net.minecraft.server.level.ServerLevel sl) {
        Vec3[] ray = super.muzzleRay(sl);
        if (ray == null) return null;
        Vec3 drawn = JetDamage.gunMuzzle(sl, shipId());
        return drawn == null ? ray : new Vec3[] { drawn, ray[1] };
    }

    @Override
    protected int gun(net.minecraft.server.level.ServerLevel sl) {
        AirframeType t = JetDamage.typeOf(sl, shipId());
        return t == null ? Balance.GUN_20MM : t.gun();
    }

    @Override
    public Component status() {
        String k = firingShown() ? "message.wmd.gun_pod.firing" : rounds() == 0 ? "message.wmd.gun_pod.empty" : "message.wmd.gun_pod.ready";
        return Component.translatable("block.wmd.internal_cannon").append(": ").append(Component.translatable(k, rounds(), Balance.GPOD_ROUNDS));
    }
}
