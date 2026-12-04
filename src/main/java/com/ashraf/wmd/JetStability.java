package com.ashraf.wmd;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.util.Mth;

final class JetStability {

    private JetStability() {}

    private static final int FRESH_TICKS = 20;

    private static final Map<UUID, long[]> PULL = Statics.server(new ConcurrentHashMap<>());

    static float share(double aoaDeg, double speed) {
        if (speed < Balance.MODJET_AOA_MIN_SPEED) return 1.0F;
        return (float) Mth.clamp((Balance.MODJET_AOA_HARD - aoaDeg) / (Balance.MODJET_AOA_HARD - Balance.MODJET_AOA_SOFT), 0.0, 1.0);
    }

    static void publish(UUID ship, float share, long now) {
        if (ship != null) PULL.put(ship, new long[] { Float.floatToRawIntBits(share), now });
    }

    static float pull(UUID ship, long now) {
        long[] v = ship == null ? null : PULL.get(ship);
        return v == null || now - v[1] > FRESH_TICKS || now < v[1] ? 1.0F : Float.intBitsToFloat((int) v[0]);
    }
}
