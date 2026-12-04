package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.nbt.CompoundTag;

final class JetDesign {

    private JetDesign() {}

    record Cell(String id, int x, int y, int z, boolean south, boolean down, boolean mirror, boolean top) {
        Cell(String id, int x, int y, int z, boolean south, boolean down, boolean mirror) { this(id, x, y, z, south, down, mirror, false); }
    }

    record Stats(int hp, float lift, float agility, float drag, float rcs) {}

    enum Opt {
        NOSE(10), COCKPIT(3), WING(15), TAIL(12), MID(5), ENGINE(6), CANARDS(2), INTAKES(8), GEAR(2), HOOK(2), RADAR(2), FLARES(2), BRAKES(2), CHUTE(2), PYLONS(2), GUN(2), JAMMER(2),
        CORE(2), TANKS(2), BAY(2), CLOAK(2), PROBE(2), DROGUE(2),

        AIRFRAME(2),

        PLUG(5),

        RAIL(2), ROCKET(2), TARGETING(2), DROPTANK(2),

        CANNON(2), ROTARY(2), CREW(2),

        ONEPIECE(2), U_SHIELD(2), U_DECOY(2), U_VECTOR(2), U_ARMOUR(2), U_BOOSTER(2), U_RACK(2);

        final int choices, bits;
        int shift;

        Opt(int choices) {
            this.choices = choices;
            this.bits = choices > 8 ? 4 : choices > 4 ? 3 : choices > 2 ? 2 : 1;
        }

        static {
            int s = 0;
            for (Opt o : values()) { o.shift = s; s += o.bits; }
        }

        long mask() { return (1L << bits) - 1L; }

        int get(long design) { return Math.floorMod((int) ((design >>> shift) & mask()), choices); }

        long set(long design, int value) { return (design & ~(mask() << shift)) | (((long) Math.floorMod(value, choices)) << shift); }

        long cycle(long design) { return set(design, get(design) + 1); }

        String valueKey(long design) {
            String p = "gui.wmd.jetcon.v.";
            return switch (this) {
                case NOSE -> p + new String[] { "stealth", "fighter", "attacker_nose", "needle_nose", "duckbill_nose", "nighthawk_nose", "f22_nose", "f35_nose", "fa18_nose", "nose_f14" }[get(design)];
                case COCKPIT -> p + new String[] { "single_cockpit", "tandem_cockpit", "nighthawk_cockpit" }[get(design)];
                case WING -> p + new String[] { "swept", "delta", "attacker", "swing", "forward", "stealth_wing", "carrier_wing", "nighthawk_wing", "none", "f22_wing", "f35_wing", "fa18_wing", "wing_f14", "wing_su34", "wing_e3" }[get(design)];
                case TAIL -> p + new String[] { "twin_tail", "single_tail", "v_tail", "h_tail", "t_tail", "nighthawk_tail", "f22_tail", "f35_tail", "fa18_tail", "tail_f14", "tail_su34", "tail_a10" }[get(design)];
                case AIRFRAME -> p + (get(design) == 0 ? "modular" : "flying_wing");
                case MID -> p + new String[] { "bay_mid", "vtol_mid", "awacs_mid", "shield_mid", "belly" }[get(design)];
                case ENGINE -> p + new String[] { "twin_engine", "vector_engine", "v_twin_engine", "stealth_engine", "single_engine", "none" }[get(design)];
                case INTAKES -> p + new String[] { "side", "dsi", "chin", "none", "f22_intake", "f35_intake", "fa18_intake", "intakes_f14" }[get(design)];
                case PLUG -> p + new String[] { "none", "plug_empty", "plug_bay", "plug_fan", "plug_shield" }[get(design)];
                case RAIL, ROCKET, TARGETING, DROPTANK, CANNON, ROTARY, CREW, ONEPIECE, U_SHIELD, U_DECOY, U_VECTOR, U_ARMOUR, U_BOOSTER, U_RACK -> p + (get(design) == 1 ? "yes" : "no");
                default -> p + (get(design) == 0 ? "yes" : "no");
            };
        }

        boolean on(long design) { return get(design) == (this == RAIL || this == ROCKET || this == TARGETING || this == DROPTANK || this == CANNON || this == ROTARY || this == CREW ? 1 : 0); }

        boolean applies(long design) {
            if (ordinal() >= ONEPIECE.ordinal()) return airframe(design) != null && (this == ONEPIECE || ONEPIECE.get(design) == 1)
                    && !(this == U_SHIELD && airframe(design).bornShield())
                    && !(this == U_RACK && airframe(design).rackX.length == 0);
            if (this == AIRFRAME || !b2(design)) return true;

            return !(this == NOSE || this == COCKPIT || this == WING || this == TAIL || this == MID || this == CANARDS || this == INTAKES);
        }
    }

    enum Up {
        CLOAK(AirframeUpgrade.CLOAK), JAMMER(AirframeUpgrade.JAMMER), HEAT_MASK(AirframeUpgrade.HEAT_MASK), FIRE_SUPPRESSION(AirframeUpgrade.FIRE_SUPPRESSION),
        SELF_SEALING(AirframeUpgrade.SELF_SEALING), AFTERBURNER(AirframeUpgrade.AFTERBURNER), EXTRA_FUEL(AirframeUpgrade.EXTRA_FUEL), HIGH_THRUST(AirframeUpgrade.HIGH_THRUST),
        REVERSERS(AirframeUpgrade.REVERSERS), FRONT_FINS(AirframeUpgrade.FRONT_FINS), STRAKES(AirframeUpgrade.STRAKES), WINGLETS(AirframeUpgrade.WINGLETS),
        LONG_RADAR(AirframeUpgrade.LONG_RADAR), INFRARED(AirframeUpgrade.INFRARED), TARGETING_POD(AirframeUpgrade.TARGETING_POD), WARNING_DOMES(AirframeUpgrade.WARNING_DOMES),
        RECON_CAMERA(AirframeUpgrade.RECON_CAMERA), SATELLITE(AirframeUpgrade.SATELLITE), HOVER_FAN(AirframeUpgrade.HOVER_FAN), RADAR_DOME(AirframeUpgrade.RADAR_DOME),
        TANKER(AirframeUpgrade.TANKER), SECOND_SEAT(AirframeUpgrade.SECOND_SEAT),
        YF12(AirframeUpgrade.YF12);

        final AirframeUpgrade up;

        Up(AirframeUpgrade up) { this.up = up; }

        boolean on(int ext) { return ((ext >>> ordinal()) & 1) == 1; }

        int set(int ext, boolean v) { return v ? ext | (1 << ordinal()) : ext & ~(1 << ordinal()); }

        long override(long d) {
            return switch (this) {
                case CLOAK -> Opt.CLOAK.set(d, 0);
                case JAMMER -> Opt.JAMMER.set(d, 0);
                case TARGETING_POD -> Opt.TARGETING.set(d, 1);
                case TANKER -> Opt.DROGUE.set(d, 0);
                case LONG_RADAR -> Opt.RADAR.set(d, 0);
                case SECOND_SEAT -> Opt.CREW.set(d, 1);
                case HOVER_FAN -> Opt.PLUG.set(d, 3);
                default -> d;
            };
        }

        boolean born(long d) {
            long b = base(d);
            AirframeType t = airframe(d);
            return switch (this) {
                case CLOAK -> Opt.CLOAK.on(b);
                case JAMMER -> Opt.JAMMER.on(b);
                case TARGETING_POD -> Opt.TARGETING.on(b);
                case TANKER -> Opt.DROGUE.on(b);
                case SECOND_SEAT -> Opt.CREW.on(b) || Opt.COCKPIT.get(b) == 1;
                case HOVER_FAN -> Opt.PLUG.get(b) == 3 || Opt.MID.get(b) == 1 || Opt.CREW.on(b);
                case RADAR_DOME -> t == AirframeType.E3 || Opt.MID.get(b) == 2;
                case FRONT_FINS -> t == AirframeType.TYPHOON;
                default -> false;
            };
        }

        boolean fits(long d) {
            long b = base(d);
            boolean plain = !b2(b);
            return switch (this) {
                case CLOAK -> !plain || Opt.PLUG.get(b) > 0 || Opt.MID.get(b) == 0;
                case SECOND_SEAT, HOVER_FAN -> plain && Opt.PLUG.get(b) == 1 && Opt.WING.get(b) != 8 && airframe(d) != AirframeType.SR71;
                case TARGETING_POD -> airframe(d) != AirframeType.SR71 && (b2(b) || Opt.WING.get(b) != 8) && podRoom(d, this);
                case JAMMER, TANKER -> (b2(b) || Opt.WING.get(b) != 8) && podRoom(d, this);
                case YF12 -> airframe(d) == AirframeType.SR71;
                default -> true;
            };
        }

        boolean applies(long d) { return onePiece(d) && !born(d) && fits(d); }

        String why(long d) {
            if (!onePiece(d)) return "tip.up_onepiece";
            if (born(d)) return "tip.born";
            if (!fits(d)) return "tip.no_room";
            return null;
        }
    }

    static CompoundTag save(long d) {
        CompoundTag t = new CompoundTag();
        for (Opt o : Opt.values()) t.putInt(o.name(), o.get(d));
        return t;
    }

    static long read(CompoundTag tag, String key) {
        if (!tag.contains(key + "Opts", 10)) return tag.contains(key, 4) ? tag.getLong(key) : (tag.getInt(key) & 0xFFFFFFFFL);
        CompoundTag t = tag.getCompound(key + "Opts");
        long d = 0L;
        for (Opt o : Opt.values()) if (t.contains(o.name())) d = o.set(d, t.getInt(o.name()));
        return d;
    }

    static CompoundTag saveExt(int ext) {
        CompoundTag t = new CompoundTag();
        for (Up u : Up.values()) if (u.on(ext)) t.putBoolean(u.name(), true);
        return t;
    }

    static int readExt(CompoundTag tag, String key) {
        if (!tag.contains(key, 10)) return 0;
        CompoundTag t = tag.getCompound(key);
        int e = 0;
        for (Up u : Up.values()) if (t.getBoolean(u.name())) e |= 1 << u.ordinal();
        return e;
    }

    record Preset(String key, long design) {}

    private static long buildPreset(int nose, int cockpit, int wing, int tail, int mid, int eng, boolean canards, int intakes, boolean pylons, boolean gun, boolean jammer, boolean cloak, boolean probe, boolean drogue) {
        long d = 0L;
        d = Opt.NOSE.set(d, nose);
        d = Opt.COCKPIT.set(d, cockpit);
        d = Opt.WING.set(d, wing);
        d = Opt.TAIL.set(d, tail);
        d = Opt.MID.set(d, mid);
        d = Opt.ENGINE.set(d, eng);
        d = Opt.CANARDS.set(d, canards ? 0 : 1);
        d = Opt.INTAKES.set(d, intakes);
        d = Opt.PYLONS.set(d, pylons ? 0 : 1);
        d = Opt.GUN.set(d, gun ? 0 : 1);
        d = Opt.JAMMER.set(d, jammer ? 0 : 1);
        d = Opt.CLOAK.set(d, cloak ? 0 : 1);
        d = Opt.PROBE.set(d, probe ? 0 : 1);
        d = Opt.DROGUE.set(d, drogue ? 0 : 1);
        return d;
    }

    private static long without(long d, Opt... off) {
        for (Opt o : off) d = o.set(d, 1);
        return d;
    }

    static final Preset[] PRESETS = {

        new Preset("b2", Opt.ROTARY.set(Opt.PLUG.set(Opt.AIRFRAME.set(without(buildPreset(0, 2, 8, 0, 4, 3, false, 3, false, false, false, true, false, false), Opt.HOOK, Opt.CHUTE, Opt.BRAKES), 1), 4), 1)),
        new Preset("f117", Opt.PLUG.set(without(buildPreset(5, 2, 7, 5, 0, 3, false, 3, false, false, false, true, false, false), Opt.RADAR, Opt.BRAKES), 2)),

        new Preset("f22", Opt.CANNON.set(Opt.PLUG.set(without(buildPreset(6, 0, 9, 6, 0, 1, false, 4, false, false, false, false, false, false), Opt.CHUTE), 1), 1)),
        new Preset("shield", buildPreset(0, 0, 5, 2, 3, 1, false, 1, false, false, false, false, true, false)),
        new Preset("f14", Opt.CANNON.set(Opt.PLUG.set(without(buildPreset(9, 1, 12, 9, 4, 0, false, 7, true, false, true, false, true, false), Opt.CHUTE), 1), 1)),
        new Preset("f35b", Opt.PLUG.set(without(buildPreset(7, 0, 10, 7, 4, 4, false, 5, false, false, false, false, true, false), Opt.HOOK, Opt.CHUTE), 3)),
        new Preset("a10", Opt.CANNON.set(without(buildPreset(2, 0, 2, 11, 4, 0, false, 3, true, true, true, false, false, false), Opt.RADAR, Opt.HOOK, Opt.CHUTE), 1)),
        new Preset("awacs", Opt.CREW.set(Opt.PLUG.set(without(buildPreset(1, 1, 14, 4, 2, 0, false, 3, false, false, false, false, true, true), Opt.HOOK, Opt.CHUTE), 1), 1)),
        new Preset("su34", Opt.CANNON.set(Opt.PLUG.set(without(buildPreset(4, 1, 13, 10, 0, 0, true, 0, true, false, true, false, true, false), Opt.HOOK, Opt.BAY), 1), 1)),

        new Preset("typhoon", Opt.CANNON.set(buildPreset(1, 0, 1, 1, 4, 0, true, 3, true, false, false, false, true, false), 1)),
        new Preset("sr71", Opt.PLUG.set(without(buildPreset(3, 1, 0, 0, 4, 0, false, 3, false, false, false, false, false, false), Opt.HOOK, Opt.BRAKES, Opt.FLARES), 1)),
        new Preset("f18", Opt.CANNON.set(Opt.PLUG.set(without(buildPreset(8, 0, 11, 8, 4, 0, false, 6, true, false, true, false, true, true), Opt.CHUTE), 1), 1)),
    };

    static final Opt[] LOADOUT = { Opt.PYLONS, Opt.RAIL, Opt.GUN, Opt.ROCKET, Opt.DROPTANK };

    static boolean consoleOpt(Opt o) {
        for (Opt l : LOADOUT) if (l == o) return true;
        return o.ordinal() > Opt.ONEPIECE.ordinal();
    }

    static long oneOnly(long d) {
        return onePiece(d) && airframe(d) != null ? d : cardDesign(AirframeType.F22);
    }

    static long cardDesign(AirframeType t) {
        for (Preset p : PRESETS) if (p.key().equals(t.preset)) return Opt.ONEPIECE.set(p.design(), 1);
        return -1L;
    }

    static long nextPreset(long current) {
        for (int i = 0; i < PRESETS.length; i++)
            if (PRESETS[i].design() == current) return PRESETS[(i + 1) % PRESETS.length].design();
        return PRESETS[0].design();
    }

    static long base(long d) {
        for (Opt o : Opt.values()) if (o.ordinal() >= Opt.ONEPIECE.ordinal()) d = o.set(d, 0);
        return d;
    }

    static AirframeType airframe(long d) {
        for (AirframeType t : AirframeType.values()) for (Preset p : PRESETS) if (t.preset.equals(p.key()) && p.design() == base(d)) return t;
        return null;
    }

    static boolean hasField(long d) { return Opt.U_SHIELD.get(d) == 1 && airframe(d) != null && !airframe(d).bornShield(); }

    static boolean onePiece(long d) { return airframe(d) != null && Opt.ONEPIECE.get(d) == 1; }

    static String presetKey(long current) {
        for (Preset p : PRESETS) if (p.design() == base(current)) return "gui.wmd.jetcon.p." + p.key();
        return "gui.wmd.jetcon.p.custom";
    }

    static boolean b2(long d) { return Opt.AIRFRAME.get(d) == 1; }

    private static List<Cell> b2Cells(long d) {
        List<Cell> l = new ArrayList<>();
        l.add(new Cell("mod_b2_front", 0, 0, 0, true, false, false));
        add(l, "mod_b2_rear", 0, 1, 3);
        for (int s = 1; s >= -1; s -= 2) l.add(new Cell("mod_b2_wing", s * 3, 1, 2, false, false, s < 0));
        int eng = Opt.ENGINE.get(d);
        if (eng < 5) add(l, eng == 4 ? "single_jet" : eng == 3 ? "stealth_jet" : "twin_jet", 0, 0, 2);
        String bayId = Opt.ROTARY.on(d) ? "rotary_bay" : "weapons_bay";
        if (Opt.BAY.on(d)) for (int s = -1; s <= 1; s += 2) add(l, bayId, s, 0, -2);
        int plug = Opt.PLUG.get(d);
        if (plug == 3) add(l, "lift_fan", 0, -1, 2);
        else if (plug == 4) add(l, "craft_shield", 0, -1, 2);
        if (Opt.CORE.on(d)) add(l, "jet_power_core", 0, 0, 1);
        if (Opt.CLOAK.on(d)) add(l, "active_cloak", 2, 0, 1);
        if (Opt.TANKS.on(d)) {
            add(l, "fuel_tank", -2, 0, 1);
            for (int s = -1; s <= 1; s += 2) for (int z = -1; z <= 0; z++) add(l, "fuel_tank", s * 2, 0, z);
            for (int s = -1; s <= 1; s += 2) { add(l, "fuel_tank", s * 3, 0, 1); add(l, "fuel_tank", s * 4, 0, 1); }
        }
        l.add(new Cell("service_receptacle", 0, 1, 1, false, false, false, true));
        if (Opt.GEAR.on(d)) {
            add(l, "landing_gear", 0, 0, -2);
            for (int s = -1; s <= 1; s += 2) add(l, "landing_gear", s * 4, 0, 2);
        }
        if (Opt.RADAR.on(d)) add(l, "nose_radar", 0, 0, -3);
        if (Opt.FLARES.on(d)) for (int s = -1; s <= 1; s += 2) l.add(new Cell("countermeasure_dispenser", s, 1, 3, false, true, false));
        if (Opt.HOOK.on(d)) add(l, "tailhook", 0, -1, 4);
        if (Opt.CHUTE.on(d)) add(l, "drag_chute", 0, 1, 5);
        if (Opt.BRAKES.on(d)) add(l, "air_brake", -2, 1, 5);
        if (Opt.PROBE.on(d)) add(l, "refuel_probe", 2, 1, 0);

        if (Opt.PYLONS.on(d)) for (int s = -1; s <= 1; s += 2) if (s < 0 || !Opt.RAIL.on(d)) add(l, "pylon", s * 5, 0, 2);
        if (Opt.RAIL.on(d)) add(l, "launch_rail", 5, 0, 2);
        if (Opt.ROCKET.on(d)) add(l, "rocket_pod", -7, 0, 2);
        if (Opt.TARGETING.on(d)) add(l, "targeting_pod", -3, 0, 2);
        if (Opt.DROPTANK.on(d)) add(l, "drop_tank", 0, -1, (plug == 3 || plug == 4) ? 0 : 1);
        if (Opt.GUN.on(d)) add(l, "gun_pod", -6, 0, 2);
        if (Opt.JAMMER.on(d)) add(l, "jammer_pod", 6, 0, 2);
        if (Opt.DROGUE.on(d)) add(l, "drogue_pod", 7, 0, 2);
        if (onePiece(d) && Opt.U_RACK.get(d) == 1)
            for (int x : airframe(d).rackX) if (!taken(l, x, 0, airframe(d).rackAt(x))) add(l, "pylon", x, 0, airframe(d).rackAt(x));
        return l;
    }

    private static final ThreadLocal<AirframeType> EXTRA_AF = new ThreadLocal<>();

    static List<Cell> cells(long d) {
        if (b2(d)) return b2Cells(d);
        List<Cell> l = new ArrayList<>();
        int mid = Opt.MID.get(d);
        boolean bay = mid == 0, vtol = mid == 1, awacs = mid == 2, shield = mid == 3;
        boolean longMid = bay || vtol || awacs || shield;
        int cock = Opt.COCKPIT.get(d);
        boolean tandem = cock == 1;
        int fwd = tandem ? -1 : 0;
        int tail = Opt.TAIL.get(d);
        AirframeType af = EXTRA_AF.get() != null ? EXTRA_AF.get() : airframe(d);
        boolean typhoon = af == AirframeType.TYPHOON;
        boolean centerBrake = tail != 1 || typhoon;
        int plug = Opt.PLUG.get(d);
        int sh = plug > 0 ? 4 : 0;
        int tz = (longMid ? 7 : 6) + sh, ez = tz - 1;
        int wing = Opt.WING.get(d);
        boolean winged = wing != 8;
        int wz = ((wing == 1 || wing == 2 || wing == 7 || wing >= 9) ? 3 : 2) + sh + (typhoon ? 2 : 0);
        int intakes = Opt.INTAKES.get(d);

        add(l, new String[] { "mod_nose_stealth", "mod_nose_fighter", "mod_nose_attacker", "mod_nose_needle", "mod_nose_duckbill", "mod_nose_nighthawk", "mod_nose_f22", "mod_nose_f35", "mod_nose_fa18", "mod_nose_f14" }[Opt.NOSE.get(d)], 0, 0, -2 + fwd);
        l.add(new Cell(cock == 1 ? "mod_cockpit_tandem" : cock == 2 ? "mod_cockpit_nighthawk" : "mod_cockpit_hull", 0, 0, 1, true, false, false));
        if (plug > 0) add(l, "mod_systems_plug", 0, 1, 3);
        if (bay) add(l, "mod_bay_mid", 0, 1, 3 + sh);
        else if (vtol) add(l, "mod_vtol_mid", 0, 1, 3 + sh);
        else if (awacs) add(l, "mod_mid_awacs", 0, 1, 3 + sh);
        else if (shield) add(l, "mod_mid_shield", 0, 1, 3 + sh);
        else { add(l, "mod_belly_hull", 0, 0, 3 + sh); add(l, "mod_spine_dorsal", 0, 1, 3 + sh); }
        if (intakes == 2) add(l, "mod_intake_chin", 0, -1, 0);
        for (int s = 1; s >= -1; s -= 2) {
            if (intakes < 2) l.add(new Cell(intakes == 0 ? "mod_intake_side" : "mod_intake_dsi", s * 2, 0, 3, false, false, s < 0));
            if (intakes >= 4) l.add(new Cell(intakes == 4 ? "mod_intake_f22" : intakes == 5 ? "mod_intake_f35" : intakes == 6 ? "mod_intake_fa18" : "mod_intake_f14", s * 2, 0, 1, false, false, s < 0));

            boolean back = onePiece(d) && airframe(d) == AirframeType.SU34;
            if (Opt.CANARDS.on(d)) l.add(new Cell("mod_canard", s * 2, back ? 1 : 0, back ? 1 : -2 + fwd, false, false, s < 0));
            if (winged) l.add(new Cell(new String[] { "mod_wing_swept", "mod_wing_delta", "mod_wing_attacker", "mod_wing_swing", "mod_wing_forward", "mod_wing_stealth", "mod_wing_carrier", "mod_wing_nighthawk", "", "mod_wing_f22", "mod_wing_f35", "mod_wing_fa18", "mod_wing_f14", "mod_wing_su34", "mod_wing_e3" }[wing], s * 2, 1, wz, false, false, s < 0));
        }
        add(l, new String[] { "mod_tail_twin", "mod_tail_single", "mod_tail_v", "mod_tail_h", "mod_tail_t", "mod_tail_nighthawk", "mod_tail_f22", "mod_tail_f35", "mod_tail_fa18", "mod_tail_f14", "mod_tail_su34", "mod_tail_a10" }[tail], 0, 1, tz);

        int eng = Opt.ENGINE.get(d);
        if (eng < 5) add(l, eng == 4 ? "single_jet" : eng == 3 ? "stealth_jet" : "twin_jet", 0, 0, ez);
        String bayId = Opt.ROTARY.on(d) ? "rotary_bay" : "weapons_bay";
        if (Opt.BAY.on(d) && bay) add(l, bayId, 0, 0, 2 + sh);
        if (Opt.BAY.on(d) && intakes >= 4) for (int s = -1; s <= 1; s += 2) add(l, bayId, s * 2, 0, 2);
        if (plug == 2) add(l, bayId, 0, 0, 2);
        if (Opt.CANNON.on(d)) {
            if (wing == 9) add(l, "internal_cannon", 2, 1, wz - 4);
            else if (typhoon) add(l, "internal_cannon", 1, 1, 2);
            else add(l, "internal_cannon", -1, 1, -4 + fwd);
        }
        if (Opt.CREW.on(d) && plug == 1) add(l, "crew_station", 0, 0, 3);
        if (plug == 3) add(l, "lift_fan", 0, 0, 3);
        if (plug == 4) add(l, "craft_shield", 0, 0, 3);
        if (Opt.CLOAK.on(d)) {
            if (plug > 0) add(l, "active_cloak", 1, 0, 5);
            else if (bay) add(l, "active_cloak", 1, 0, 4);
        }
        if (vtol) add(l, "lift_fan", 0, 0, 3 + sh);
        if (shield) add(l, "craft_shield", 0, 0, 3 + sh);
        if (Opt.CORE.on(d)) add(l, "jet_power_core", (vtol || shield) ? 0 : bay ? -1 : 0, 0, ((vtol || shield) ? 5 : 4) + sh);
        if (Opt.TANKS.on(d)) {
            if (plug > 0) add(l, "fuel_tank", -1, 0, 5);
            if (awacs && plug == 1) add(l, "fuel_tank", 1, 0, 3);
            if (vtol || shield) for (int s = -1; s <= 1; s += 2) add(l, "fuel_tank", s, 0, 5 + sh);
            else for (int s = -1; s <= 1; s += 2) for (int z = 2; z <= 3; z++) add(l, "fuel_tank", s, 0, z + sh);
        }
        l.add(new Cell("service_receptacle", 0, 1, ((vtol || awacs || shield) ? 5 : 4) + sh, false, false, false, true));
        if (Opt.GEAR.on(d)) {
            add(l, "landing_gear", 0, 0, -3 + fwd);

            if (winged) for (int s = -1; s <= 1; s += 2) add(l, "landing_gear", s * 3, 0, wing == 5 ? wz + 1 : wing == 12 ? wz - 1 : wz);
        }
        if (Opt.HOOK.on(d)) add(l, "tailhook", 0, -1, tz + 1);
        if (Opt.RADAR.on(d)) add(l, "nose_radar", 0, 0, -4 + fwd);
        if (Opt.PROBE.on(d)) add(l, "refuel_probe", 1, 1, -2 + fwd);
        if (Opt.TARGETING.on(d)) add(l, "targeting_pod", winged ? -4 : 0, winged ? 0 : -1, winged ? (wing == 12 ? wz - 2 : wz) : -1);
        if (Opt.DROPTANK.on(d)) add(l, "drop_tank", 0, -1, 2 + sh);

        if (Opt.FLARES.on(d)) for (int s = -1; s <= 1; s += 2) l.add(new Cell("countermeasure_dispenser", s, 1, typhoon ? tz + 1 : shield ? tz + 1 : ((vtol || awacs) ? 4 : 3) + sh, false, true, false));
        if (Opt.BRAKES.on(d)) {
            if (!vtol && !awacs && !shield) add(l, "air_brake", -1, 1, 2 + sh);
            if (centerBrake) add(l, "air_brake", -1, 1, tz - 1);
            else { add(l, "air_brake", -2, 1, tz - 1); add(l, "air_brake", 1, 1, tz - 1); }
        }
        if (Opt.CHUTE.on(d)) add(l, "drag_chute", 0, 1, tz + 1);
        if (winged) {
            boolean rail = Opt.RAIL.on(d), rocket = Opt.ROCKET.on(d), stag = wing == 7;
            int swz = wing == 12 ? wz - 2 : wz;
            int z4 = swz, z5 = stag ? wz + 2 : swz, z6 = stag ? wz + 4 : swz;
            if (Opt.PYLONS.on(d)) for (int s = -1; s <= 1; s += 2) if (s < 0 || !rail) add(l, "pylon", s * 4, 0, z4);
            if (rail) add(l, "launch_rail", 4, 0, z4);
            if (Opt.GUN.on(d)) add(l, "gun_pod", -5, 0, z5);
            if (rocket) add(l, "rocket_pod", 5, 0, z5);
            if (Opt.JAMMER.on(d)) {
                if (!Opt.GUN.on(d) && Opt.DROGUE.on(d)) add(l, "jammer_pod", -5, 0, z5);
                else add(l, "jammer_pod", rocket ? -6 : 5, 0, rocket ? z6 : z5);
            }
            if (Opt.DROGUE.on(d)) add(l, "drogue_pod", stag ? 5 : 6, 0, stag ? z5 : z6);
            if ((wing == 11 || wing == 13 || wing == 2) && Opt.PYLONS.on(d)) for (int s = -1; s <= 1; s += 2) add(l, "pylon", s * 7, 0, wz);
            if (wing == 12 && Opt.PYLONS.on(d) && plug == 1) for (int s = -1; s <= 1; s += 2) add(l, "launch_rail", s, 0, 3);
        }
        if (onePiece(d) && airframe(d) == AirframeType.SHIELD)
            for (int s = -1; s <= 1; s += 2) add(l, "pylon", s * 4, 0, 2);
        if (onePiece(d) && Opt.U_RACK.get(d) == 1)
            for (int x : airframe(d).rackX) if (!taken(l, x, 0, airframe(d).rackAt(x))) add(l, "pylon", x, 0, airframe(d).rackAt(x));
        return l;
    }

    private static long withBlocks(long d, int ext) {
        for (Up u : Up.values()) if (u.on(ext)) d = u.override(d);
        return d;
    }

    static List<Cell> cells(long d, int ext) {
        List<Cell> l = cells(d);
        if (ext == 0 || !onePiece(d)) return l;
        List<Cell> out = new ArrayList<>(l);
        for (Cell c : extraCells(d, ext)) {
            if (out.contains(c)) continue;
            c = place(out, c, d);
            if (c != null) out.add(c);
        }
        if (Up.YF12.on(clean(d, ext)))
            for (int[] b : YF12_BAYS) if (!taken(out, b[0], b[1], b[2])) add(out, "weapons_bay", b[0], b[1], b[2]);
        return out;
    }

    static final int[][] YF12_BAYS = { { -2, 1, -2 }, { 2, 1, -2 }, { -2, 0, 3 } };

    private static Cell place(List<Cell> out, Cell c, long d) {
        if (clear(out, c)) return c;
        double half = airframe(d) == null ? 6.0 : airframe(d).shape.halfSpan();
        for (int k = 1; k <= 3; k++) for (int dz = 0; dz >= -1; dz--) for (int sgn = -1; sgn <= 1; sgn += 2) {
            int x = c.x() + Integer.signum(c.x()) * k * sgn;
            Cell at = new Cell(c.id(), x, c.y(), c.z() + dz, c.south(), c.down(), c.mirror(), c.top());
            if (Math.abs(x) >= 3 && Math.abs(x) <= half - 0.5 && clear(out, at)) return at;
        }
        return null;
    }

    private static int storeLength(String id) {
        return switch (id) {
            case "targeting_pod", "jammer_pod", "drogue_pod", "gun_pod", "rocket_pod", "launch_rail" -> 2;
            default -> 1;
        };
    }

    private static boolean clear(List<Cell> l, Cell c) {
        for (int k = 0; k < storeLength(c.id()); k++)
            for (Cell o : l)
                if (o.x() == c.x() && o.y() == c.y() && c.z() + k >= o.z() && c.z() + k < o.z() + storeLength(o.id())) return false;
        return true;
    }

    private static boolean podRoom(long d, Up u) {
        long b = base(d);
        AirframeType prev = EXTRA_AF.get();
        EXTRA_AF.set(airframe(d));
        try {
            List<Cell> have = cells(b), l = cells(d);
            for (Cell c : cells(u.override(b))) if (!have.contains(c) && place(l, c, d) == null) return false;
            return true;
        } finally { if (prev == null) EXTRA_AF.remove(); else EXTRA_AF.set(prev); }
    }

    private static boolean taken(List<Cell> l, int x, int y, int z) {
        for (Cell o : l) if (o.x() == x && o.y() == y && o.z() == z) return true;
        return false;
    }

    static List<Cell> extraCells(long d, int ext) {
        long b = base(d);
        AirframeType prev = EXTRA_AF.get();
        EXTRA_AF.set(airframe(d));
        try {
            List<Cell> have = cells(b), want = cells(withBlocks(b, ext & applicable(d)));
            List<Cell> out = new ArrayList<>();
            for (Cell c : want) if (!have.contains(c)) out.add(c);
            return out;
        } finally { if (prev == null) EXTRA_AF.remove(); else EXTRA_AF.set(prev); }
    }

    static int fillExt(long d) {
        List<Up> order = new ArrayList<>(List.of(Up.values()));
        order.sort(java.util.Comparator.comparingInt((Up u) -> u.up.power).thenComparingInt(Enum::ordinal));
        int e = 0;
        for (Up u : order) {
            if (!u.applies(d)) continue;
            int next = u.set(e, true);
            if (refuse(d, next) == null) e = next;
        }
        return e;
    }

    static int applicable(long d) {
        int e = 0;
        for (Up u : Up.values()) if (u.applies(d)) e |= 1 << u.ordinal();
        return e;
    }

    static int clean(long d, int ext) { return ext & applicable(d); }

    static java.util.Set<AirframeUpgrade> upgradeSet(long d, int ext) {
        java.util.Set<AirframeUpgrade> set = JetDamage.upgrades(d);
        int e = clean(d, ext);
        for (Up u : Up.values()) if (u.on(e)) set.add(u.up);
        return set;
    }

    static String refuse(long d, int ext) { return AirframeUpgrade.refuse(upgradeSet(d, ext)); }

    private static void add(List<Cell> l, String id, int x, int y, int z) { l.add(new Cell(id, x, y, z, false, false, false)); }

    static Stats stats(long d) {
        int hp = 0;
        float lift = 0.0F, agil = 1.0F, drag = 1.0F, rcs = 1.0F;
        for (Cell c : cells(d)) {
            if ("mod_cockpit_tandem".equals(c.id())) { hp += 240; agil *= 0.96F; drag *= 1.05F; rcs *= 1.08F; continue; }
            if ("mod_cockpit_nighthawk".equals(c.id())) { hp += 200; agil *= 0.98F; drag *= 0.98F; rcs *= 0.75F; continue; }
            if ("mod_cockpit_hull".equals(c.id())) { hp += 180; continue; }
            if ("mod_b2_front".equals(c.id())) { hp += 300; agil *= 0.95F; drag *= 0.96F; rcs *= 0.55F; continue; }
            for (ModWingBlock.Kind k : ModWingBlock.Kind.values()) {
                if (!k.id.equals(c.id())) continue;
                hp += k.maxHp;
                lift += k.liftMult;
                if (!c.mirror()) {
                    agil *= k.agility;
                    drag *= k.drag;
                    rcs *= k.rcs;
                }
                break;
            }
        }
        int eng = Opt.ENGINE.get(d);
        if (eng == 1) { agil *= 1.20F; drag *= 0.95F; rcs *= 0.75F; }
        else if (eng == 3) { drag *= 0.94F; rcs *= 0.65F; }
        boolean stores = b2(d) || Opt.WING.get(d) != 8;
        if (Opt.PYLONS.on(d) && stores) rcs *= 1.20F;
        if (Opt.GUN.on(d) && stores) { drag *= 1.06F; rcs *= 1.10F; }
        if (Opt.RAIL.on(d) && stores) rcs *= 1.08F;
        if (Opt.ROCKET.on(d) && stores) { drag *= 1.04F; rcs *= 1.08F; }
        if (Opt.TARGETING.on(d)) rcs *= 1.05F;
        if (Opt.DROPTANK.on(d)) { drag *= 1.05F; rcs *= 1.12F; }
        return new Stats(hp, lift, agil, drag, rcs);
    }

    static Map<String, Integer> extras(long design) { return extras(design, 0); }

    private static void upgradeParts(Up u, Map<String, Integer> m) {
        switch (u) {
            case CLOAK -> m.merge("heat_shield_tile", 8, Integer::sum);
            case HEAT_MASK -> { m.merge("heat_shield_tile", 6, Integer::sum); m.merge("titanium_casing", 2, Integer::sum); }
            case FIRE_SUPPRESSION -> { m.merge("fluid_valve", 2, Integer::sum); m.merge("titanium_pipe", 2, Integer::sum); }
            case SELF_SEALING -> { m.merge("aluminium_plate", 8, Integer::sum); m.merge("fluid_valve", 2, Integer::sum); }
            case AFTERBURNER -> { m.merge("titanium_casing", 2, Integer::sum); m.merge("fluid_valve", 2, Integer::sum); m.merge("heat_shield_tile", 4, Integer::sum); }
            case EXTRA_FUEL -> { m.merge("aluminium_plate", 8, Integer::sum); m.merge("fluid_valve", 2, Integer::sum); m.merge("titanium_pipe", 4, Integer::sum); }
            case HIGH_THRUST -> { m.merge("titanium_impeller", 2, Integer::sum); m.merge("titanium_casing", 2, Integer::sum); m.merge("advanced_circuit", 1, Integer::sum); }
            case REVERSERS -> { m.merge("titanium_plate", 4, Integer::sum); m.merge("motor_t1", 2, Integer::sum); }
            case FRONT_FINS -> { m.merge("aluminium_plate", 4, Integer::sum); m.merge("motor_t1", 2, Integer::sum); }
            case STRAKES -> { m.merge("aluminium_plate", 4, Integer::sum); m.merge("steel_plate", 2, Integer::sum); }
            case WINGLETS -> { m.merge("aluminium_plate", 4, Integer::sum); m.merge("titanium_plate", 2, Integer::sum); }
            case LONG_RADAR -> { m.merge("advanced_circuit", 2, Integer::sum); m.merge("gold_wire", 4, Integer::sum); }
            case INFRARED -> { m.merge("heat_seeker", 1, Integer::sum); m.merge("advanced_circuit", 1, Integer::sum); }
            case WARNING_DOMES -> { m.merge("radar_seeker", 1, Integer::sum); m.merge("advanced_circuit", 1, Integer::sum); }
            case RECON_CAMERA -> { m.merge("cam_pod", 1, Integer::sum); m.merge("advanced_circuit", 1, Integer::sum); }
            case SATELLITE -> { m.merge("datalink_seeker", 1, Integer::sum); m.merge("advanced_circuit", 2, Integer::sum); }
            case RADAR_DOME -> { m.merge("radar_seeker", 2, Integer::sum); m.merge("advanced_circuit", 4, Integer::sum); m.merge("titanium_plate", 4, Integer::sum); }
            case YF12 -> { m.merge("radar_seeker", 2, Integer::sum); m.merge("heat_seeker", 2, Integer::sum); m.merge("advanced_circuit", 4, Integer::sum); m.merge("titanium_plate", 6, Integer::sum); }
            default -> { }
        }
    }

    static Map<String, Integer> extras(long design, int ext) {
        Map<String, Integer> m = new LinkedHashMap<>();
        if (!onePiece(design)) return m;
        for (Up u : Up.values()) if (u.on(clean(design, ext))) upgradeParts(u, m);
        if (hasField(design)) m.merge("craft_shield", 1, Integer::sum);
        if (Opt.U_DECOY.get(design) == 1) { m.merge("portable_jammer", 1, Integer::sum); m.merge("chaff_pod", 2, Integer::sum); }
        if (Opt.U_VECTOR.get(design) == 1) { m.merge("titanium_casing", 2, Integer::sum); m.merge("advanced_circuit", 2, Integer::sum); }
        if (Opt.U_ARMOUR.get(design) == 1) { m.merge("armour_plate", 8, Integer::sum); m.merge("tungsten_plate", 4, Integer::sum); }
        if (Opt.U_BOOSTER.get(design) == 1) boosterParts().forEach((id, n) -> m.merge(id, n, Integer::sum));
        return m;
    }

    static Map<String, Integer> boosterParts() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("stage_booster", 2);
        m.put("steel_plate", 2);
        return m;
    }

    static Map<String, Integer> bill(long design) { return bill(design, 0); }

    static Map<String, Integer> bill(long design, int ext) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (Cell c : cells(design, ext)) m.merge(c.id(), 1, Integer::sum);
        extras(design, ext).forEach((id, n) -> m.merge(id, n, Integer::sum));
        return m;
    }
}
