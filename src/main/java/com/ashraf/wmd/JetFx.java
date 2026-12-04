package com.ashraf.wmd;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

final class JetFx {

    private JetFx() {}

    static void smoke(ServerLevel sl, Vec3 at, Vec3 velocity, int ticks) {
        double speed = velocity.length();
        if (speed < 3.0) { far(sl, at.add(0.0, 0.6, 0.0), 1, 0.2); return; }
        Vec3 back = velocity.scale(-1.0 / speed);
        double span = speed * ticks / 20.0;
        int n = Math.max(1, Math.min(8, (int) Math.ceil(span)));
        for (int i = 0; i < n; i++) far(sl, at.add(back.scale(Balance.JET_SMOKE_LAG + span * i / n)), 1, 0.15);
    }

    private static void far(ServerLevel sl, Vec3 at, int count, double spread) {
        double r2 = Balance.MODJET_FX_RANGE * Balance.MODJET_FX_RANGE;
        for (net.minecraft.server.level.ServerPlayer sp : sl.players())
            if (sp.position().distanceToSqr(at) <= r2) sl.sendParticles(sp, WmdParticles.JET_SMOKE.get(), true, at.x, at.y, at.z, count, spread, spread, spread, 0.005);
    }

    static void burst(ServerLevel sl, Vec3 at, double radius) {
        AirFxPayload.send(sl, at, Balance.MODJET_FX_RANGE, new AirFxPayload(AirFxPayload.AIR_BURST, null, at, new Vec3(0.0, 1.0, 0.0), new Vec3(radius, 0.0, 0.0), 8.0F));
    }
}
