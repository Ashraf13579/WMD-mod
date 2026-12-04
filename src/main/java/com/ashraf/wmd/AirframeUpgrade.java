package com.ashraf.wmd;

import java.util.Set;

enum AirframeUpgrade {
    FORCE_FIELD("shield", 40), CLOAK("cloak", 30), JAMMER("jammer", 20), TOWED_DECOY("decoy", 5), HEAT_MASK("heatmask", 0), FIRE_SUPPRESSION("firesupp", 5),
    SELF_SEALING("selfseal", 0), AFTERBURNER("afterburner", 10), VECTORING("vector", 10), EXTRA_FUEL("fuel", 0), HIGH_THRUST("highthrust", 20),
    BOOSTERS("booster", 0), REVERSERS("reverser", 5), FRONT_FINS("canard", 0), STRAKES("strake", 0), WINGLETS("winglet", 0), LONG_RADAR("radar", 15),
    INFRARED("irst", 10), TARGETING_POD("targeting", 10), WARNING_DOMES("warning", 10), RECON_CAMERA("recon", 10), SATELLITE("satlink", 10),
    ARMOUR("armour", 0), HOVER_FAN("liftfan", 20), RADAR_DOME("awacs", 40), TANKER("tanker", 10), SECOND_SEAT("seat", 5),

    YF12(AirframeUpgrade.YF12_ID, 25);

    final String id;
    final int power;

    static final String YF12_ID = "yf12";

    AirframeUpgrade(String id, int power) { this.id = id; this.power = power; }

    static String refuse(Set<AirframeUpgrade> set) {
        if (set.contains(VECTORING) && set.contains(HEAT_MASK)) return "nozzles";
        int p = 0;
        for (AirframeUpgrade u : set) p += u.power;
        return p > Balance.AFD_POWER ? "power" : null;
    }

    enum Point {
        WING_L_OUT(AirframeZone.WING_OUT_L), WING_L_IN(AirframeZone.WING_IN_L), WING_R_IN(AirframeZone.WING_IN_R), WING_R_OUT(AirframeZone.WING_OUT_R),
        BELLY(AirframeZone.FUSE_MID), BAY_MID(AirframeZone.FUSE_MID), BAY_L(AirframeZone.INTAKE_L), BAY_R(AirframeZone.INTAKE_R),
        CANNON(AirframeZone.WING_IN_R);

        final AirframeZone zone;

        Point(AirframeZone zone) { this.zone = zone; }
    }
}
