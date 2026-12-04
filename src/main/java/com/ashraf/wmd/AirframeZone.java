package com.ashraf.wmd;

enum AirframeZone {
    GEAR_NOSE("gear_nose", 30, false, false),
    GEAR_L("gear_l", 30, false, false),
    GEAR_R("gear_r", 30, false, false),
    RADOME("radome", 50, false, false),
    CANOPY("canopy", 60, true, false),
    ENGINE_L("engine_l", 100, true, true),
    ENGINE_R("engine_r", 100, true, true),
    FIN_L("fin_l", 60, false, false),
    FIN_R("fin_r", 60, false, false),
    STAB_L("stab_l", 60, false, false),
    STAB_R("stab_r", 60, false, false),
    CANARD_L("canard_l", 50, false, false),
    CANARD_R("canard_r", 50, false, false),
    AILERON_L("aileron_l", 40, false, false),
    AILERON_R("aileron_r", 40, false, false),
    FLAP_L("flap_l", 40, false, false),
    FLAP_R("flap_r", 40, false, false),
    WING_OUT_L("wing_out_l", 90, false, false),
    WING_OUT_R("wing_out_r", 90, false, false),
    WING_IN_L("wing_in_l", 110, false, true),
    WING_IN_R("wing_in_r", 110, false, true),
    INTAKE_L("intake_l", 90, true, false),
    INTAKE_R("intake_r", 90, true, false),
    FUSE_FRONT("fuse_front", 120, true, false),
    FUSE_MID("fuse_mid", 150, true, true),
    FUSE_REAR("fuse_rear", 130, true, true);

    final String id;
    final int hp;
    final boolean armoured, fuel;

    AirframeZone(String id, int hp, boolean armoured, boolean fuel) {
        this.id = id; this.hp = hp; this.armoured = armoured; this.fuel = fuel;
    }

    AirframeZone[] carries() {
        return switch (this) {
            case WING_IN_L -> new AirframeZone[] { WING_OUT_L, FLAP_L, GEAR_L };
            case WING_IN_R -> new AirframeZone[] { WING_OUT_R, FLAP_R, GEAR_R };
            case WING_OUT_L -> new AirframeZone[] { AILERON_L };
            case WING_OUT_R -> new AirframeZone[] { AILERON_R };
            case FUSE_FRONT -> new AirframeZone[] { RADOME, CANOPY, GEAR_NOSE };
            case FUSE_REAR -> new AirframeZone[] { ENGINE_L, ENGINE_R, FIN_L, FIN_R, STAB_L, STAB_R };
            default -> new AirframeZone[0];
        };
    }

    AirframeZone[] neighbours() {
        return switch (this) {
            case ENGINE_L, ENGINE_R -> new AirframeZone[] { FUSE_REAR };
            case FUSE_REAR -> new AirframeZone[] { FUSE_MID, ENGINE_L, ENGINE_R };
            case FUSE_MID -> new AirframeZone[] { FUSE_REAR, FUSE_FRONT, WING_IN_L, WING_IN_R };
            case FUSE_FRONT -> new AirframeZone[] { FUSE_MID, CANOPY };
            case WING_IN_L -> new AirframeZone[] { FUSE_MID, WING_OUT_L };
            case WING_IN_R -> new AirframeZone[] { FUSE_MID, WING_OUT_R };
            case INTAKE_L, INTAKE_R -> new AirframeZone[] { FUSE_MID };
            default -> new AirframeZone[0];
        };
    }
}
