package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

final class AirframeDamage {

    enum Kind { GUN, FLAK, MISSILE, BLAST, LASER, CRASH, FIRE }
    enum Health { INTACT, DAMAGED, CRITICAL, DESTROYED }
    enum Status { FLYING, HIT, BURNING, GOING_DOWN }
    enum What { HIT, SHIELD_HIT, SHIELD_DOWN, STATE, FIRE_START, FIRE_OUT, DESTROYED, PILOT_HURT, TANK_EXPLODED, GOING_DOWN, DECOY }

    record Event(What what, AirframeZone zone) {}

    record Performance(double liftLeft, double liftRight, double roll, double pitch, double yaw, double thrustLeft, double thrustRight, boolean radar,
                       boolean noseGear, boolean leftGear, boolean rightGear) {}

    private static final AirframeZone[] Z = AirframeZone.values();

    private final float[] hp = new float[Z.length];
    private final int[] burning = new int[Z.length];
    final AirframeType type;
    private final Set<AirframeUpgrade> upgrades;
    private final Random random;
    private final List<Event> events = new ArrayList<>();
    private float shield;
    private int shieldWait, suppression, extinguisher, decoys;
    private boolean down;

    AirframeDamage(AirframeType type, Set<AirframeUpgrade> fitted, Random random) {
        this.type = type;
        this.upgrades = fitted.isEmpty() ? EnumSet.noneOf(AirframeUpgrade.class) : EnumSet.copyOf(fitted);
        this.random = random;
        repair();
    }

    float hp(AirframeZone z) { return hp[z.ordinal()]; }
    boolean burning(AirframeZone z) { return burning[z.ordinal()] > 0; }
    float shield() { return shield; }
    int extinguishers() { return extinguisher; }
    int decoys() { return decoys; }
    boolean goingDown() { return down; }
    boolean has(AirframeUpgrade u) { return upgrades.contains(u); }

    Health health(AirframeZone z) {
        float h = hp[z.ordinal()];
        if (h <= 0.0F) return Health.DESTROYED;
        float share = h / type.hp(z);
        return share < Balance.AFD_CRITICAL ? Health.CRITICAL : share < Balance.AFD_DAMAGED ? Health.DAMAGED : Health.INTACT;
    }

    Status status() {
        if (down) return Status.GOING_DOWN;
        boolean hurt = false;
        for (AirframeZone z : Z) {
            if (burning(z)) return Status.BURNING;
            hurt |= type.has(z) && health(z) != Health.INTACT;
        }
        return hurt ? Status.HIT : Status.FLYING;
    }

    boolean pointAlive(AirframeUpgrade.Point p) { return health(p.zone) != Health.DESTROYED; }

    private double factor(AirframeZone z) {
        return switch (health(z)) {
            case INTACT -> 1.0;
            case DAMAGED -> Balance.AFD_PERF_DAMAGED;
            case CRITICAL -> Balance.AFD_PERF_CRITICAL;
            case DESTROYED -> 0.0;
        };
    }

    private double intake(AirframeZone z) { return type.has(z) ? factor(z) : 1.0; }

    Performance performance() {
        double inShare = Balance.AFD_INNER_LIFT;
        double left = inShare * factor(AirframeZone.WING_IN_L) + (1.0 - inShare) * factor(AirframeZone.WING_OUT_L);
        double right = inShare * factor(AirframeZone.WING_IN_R) + (1.0 - inShare) * factor(AirframeZone.WING_OUT_R);
        double roll = 0.35 * (factor(AirframeZone.AILERON_L) + factor(AirframeZone.AILERON_R)) + 0.15 * (factor(AirframeZone.FLAP_L) + factor(AirframeZone.FLAP_R));
        double pitch = 0.5 * (factor(AirframeZone.STAB_L) + factor(AirframeZone.STAB_R));
        if (!type.has(AirframeZone.STAB_L))
            pitch = Balance.AFD_VTAIL_PITCH * 0.5 * (factor(AirframeZone.FIN_L) + factor(AirframeZone.FIN_R))
                    + (1.0 - Balance.AFD_VTAIL_PITCH) * 0.5 * (factor(AirframeZone.FLAP_L) + factor(AirframeZone.FLAP_R));
        if (type.has(AirframeZone.CANARD_L))
            pitch = (1.0 - Balance.AFD_CANARD_PITCH) * pitch + Balance.AFD_CANARD_PITCH * 0.5 * (factor(AirframeZone.CANARD_L) + factor(AirframeZone.CANARD_R));
        double yaw = 0.5 * (factor(AirframeZone.FIN_L) + factor(AirframeZone.FIN_R));
        if (!type.has(AirframeZone.FIN_L) && !type.has(AirframeZone.STAB_L)) {
            pitch = 0.5 * (0.5 * (factor(AirframeZone.FLAP_L) + factor(AirframeZone.FLAP_R)) + 0.5 * (factor(AirframeZone.AILERON_L) + factor(AirframeZone.AILERON_R)));
            yaw = 0.5 * (factor(AirframeZone.AILERON_L) + factor(AirframeZone.AILERON_R));
        }
        double il = intake(AirframeZone.INTAKE_L), ir = intake(AirframeZone.INTAKE_R);
        double tl = factor(AirframeZone.ENGINE_L) * (0.6 + 0.4 * il);
        double tr = factor(AirframeZone.ENGINE_R) * (0.6 + 0.4 * ir);
        if (!type.has(AirframeZone.ENGINE_R))
            tl = tr = factor(AirframeZone.ENGINE_L) * (0.6 + 0.2 * (il + ir));
        return new Performance(left, right, roll, pitch, yaw, tl, tr, health(AirframeZone.RADOME) != Health.DESTROYED,
                health(AirframeZone.GEAR_NOSE) != Health.DESTROYED, health(AirframeZone.GEAR_L) != Health.DESTROYED,
                health(AirframeZone.GEAR_R) != Health.DESTROYED);
    }

    List<Event> drain() {
        List<Event> out = new ArrayList<>(events);
        events.clear();
        return out;
    }

    AirframeZone hitPoint(Kind kind, double x, double y, double z, float damage) {
        AirframeZone zone = type.at(x, y, z);
        while (zone != null && health(zone) == Health.DESTROYED) zone = next(x, y, z, zone);
        if (zone != null) damage(zone, damage, kind);
        return zone;
    }

    private AirframeZone next(double x, double y, double z, AirframeZone after) {
        for (int i = after.ordinal() + 1; i < Z.length; i++) if (type.contains(Z[i], x, y, z)) return Z[i];
        return null;
    }

    AirframeZone hitRay(Kind kind, double x, double y, double z, double dx, double dy, double dz, double reach, float damage) {
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-9) return null;
        for (double d = 0.0; d <= reach; d += 0.2) {
            double px = x + dx / len * d, py = y + dy / len * d, pz = z + dz / len * d;
            for (AirframeZone zone : Z) {
                if (!type.contains(zone, px, py, pz) || health(zone) == Health.DESTROYED) continue;
                damage(zone, damage, kind);
                return zone;
            }
        }
        return null;
    }

    void blast(Kind kind, double x, double y, double z, double radius, float damage) {
        float[] due = new float[Z.length];
        for (AirframeZone zone : Z) {
            double d = type.distance(zone, x, y, z);
            if (d < radius && health(zone) != Health.DESTROYED) due[zone.ordinal()] = (float) (damage * (1.0 - d / radius));
        }
        for (AirframeZone zone : Z) if (due[zone.ordinal()] >= 1.0F) damage(zone, due[zone.ordinal()], kind);
    }

    boolean decoy() {
        if (decoys <= 0) return false;
        decoys--;
        events.add(new Event(What.DECOY, null));
        return true;
    }

    private void damage(AirframeZone zone, float amount, Kind kind) {
        if (amount <= 0.0F || health(zone) == Health.DESTROYED) return;
        if (shield > 0.0F && kind != Kind.FIRE && kind != Kind.CRASH) {
            float taken = Math.min(shield, amount);
            shield -= taken;
            amount -= taken;
            shieldWait = Balance.AFD_SHIELD_WAIT;
            events.add(new Event(shield > 0.0F ? What.SHIELD_HIT : What.SHIELD_DOWN, zone));
            if (amount <= 0.0F) return;
        } else if (has(AirframeUpgrade.FORCE_FIELD) && kind != Kind.FIRE) {
            shieldWait = Balance.AFD_SHIELD_WAIT;
        }
        if (has(AirframeUpgrade.ARMOUR) && zone.armoured && (kind == Kind.GUN || kind == Kind.FLAK)) amount *= Balance.AFD_ARMOUR;
        Health before = health(zone);
        hp[zone.ordinal()] = Math.max(0.0F, hp[zone.ordinal()] - amount);
        Health now = health(zone);
        if (kind != Kind.FIRE) events.add(new Event(What.HIT, zone));
        if (now != before && now != Health.DESTROYED) events.add(new Event(What.STATE, zone));
        if (kind != Kind.FIRE && now != Health.DESTROYED && now.ordinal() >= Health.CRITICAL.ordinal()
                && (zone == AirframeZone.CANOPY || zone == AirframeZone.FUSE_FRONT)) events.add(new Event(What.PILOT_HURT, zone));
        if (now == Health.CRITICAL && before != Health.CRITICAL && kind != Kind.CRASH) {
            float chance = zone.fuel || zone == AirframeZone.ENGINE_L || zone == AirframeZone.ENGINE_R ? Balance.AFD_FIRE_FUEL : Balance.AFD_FIRE_OTHER;
            if (has(AirframeUpgrade.SELF_SEALING) && zone.fuel) chance *= Balance.AFD_SEALED;
            if (random.nextFloat() < chance) ignite(zone);
        }
        if (now == Health.DESTROYED) destroy(zone);
    }

    private void destroy(AirframeZone zone) {
        hp[zone.ordinal()] = 0.0F;
        burning[zone.ordinal()] = 0;
        events.add(new Event(What.DESTROYED, zone));
        for (AirframeZone c : zone.carries()) if (health(c) != Health.DESTROYED) destroy(c);
        boolean body = health(AirframeZone.FUSE_FRONT) == Health.DESTROYED || health(AirframeZone.FUSE_MID) == Health.DESTROYED
                || health(AirframeZone.FUSE_REAR) == Health.DESTROYED;
        boolean wings = health(AirframeZone.WING_IN_L) == Health.DESTROYED && health(AirframeZone.WING_IN_R) == Health.DESTROYED;
        if (!down && (body || wings)) {
            down = true;
            shield = 0.0F;
            events.add(new Event(What.GOING_DOWN, zone));
        }
    }

    private void ignite(AirframeZone zone) {
        if (burning(zone) || health(zone) == Health.DESTROYED) return;
        burning[zone.ordinal()] = 1;
        events.add(new Event(What.FIRE_START, zone));
    }

    private void putOut(AirframeZone zone) {
        burning[zone.ordinal()] = 0;
        events.add(new Event(What.FIRE_OUT, zone));
    }

    boolean extinguish() {
        if (extinguisher <= 0) return false;
        AirframeZone worst = null;
        for (AirframeZone z : Z)
            if (burning(z) && (worst == null || hp(z) / type.hp(z) < hp(worst) / type.hp(worst))) worst = z;
        if (worst == null) return false;
        extinguisher--;
        putOut(worst);
        return true;
    }

    void tick() {
        if (has(AirframeUpgrade.FORCE_FIELD) && !down) {
            if (shieldWait > 0) shieldWait--;
            else shield = Math.min(Balance.AFD_SHIELD, shield + Balance.AFD_SHIELD / (float) Balance.AFD_SHIELD_FILL);
        }
        for (AirframeZone z : Z) {
            int t = burning[z.ordinal()];
            if (t == 0) continue;
            burning[z.ordinal()] = t + 1;
            if (suppression > 0 && t >= Balance.AFD_SUPPRESS_TICKS) {
                suppression--;
                putOut(z);
                continue;
            }
            damage(z, Balance.AFD_BURN_PER_S / 20.0F, Kind.FIRE);
            if (health(z) == Health.DESTROYED) continue;
            if (t == Balance.AFD_SPREAD_TICKS)
                for (AirframeZone n : z.neighbours())
                    if (health(n) != Health.INTACT && health(n) != Health.DESTROYED) { ignite(n); break; }
            if (z == AirframeZone.FUSE_MID && t % 20 == 0) {
                float chance = has(AirframeUpgrade.SELF_SEALING) ? Balance.AFD_TANK_BLOW * Balance.AFD_SEALED : Balance.AFD_TANK_BLOW;
                if (random.nextFloat() < chance) {
                    events.add(new Event(What.TANK_EXPLODED, z));
                    destroy(z);
                }
            }
        }
    }

    void repair() {
        for (AirframeZone z : Z) { hp[z.ordinal()] = type.has(z) ? type.hp(z) : 0.0F; burning[z.ordinal()] = 0; }
        shield = has(AirframeUpgrade.FORCE_FIELD) ? Balance.AFD_SHIELD : 0.0F;
        shieldWait = 0;
        suppression = has(AirframeUpgrade.FIRE_SUPPRESSION) ? Balance.AFD_SUPPRESS_CHARGES : 0;
        extinguisher = 1;
        decoys = has(AirframeUpgrade.TOWED_DECOY) ? Balance.AFD_DECOYS : 0;
        down = false;
        events.clear();
    }

    void setUpgrades(Set<AirframeUpgrade> fitted) {
        boolean hadShield = has(AirframeUpgrade.FORCE_FIELD), hadSup = has(AirframeUpgrade.FIRE_SUPPRESSION), hadDec = has(AirframeUpgrade.TOWED_DECOY);
        upgrades.clear();
        upgrades.addAll(fitted);
        if (!has(AirframeUpgrade.FORCE_FIELD)) { shield = 0.0F; shieldWait = 0; }
        else if (!hadShield) { shield = Balance.AFD_SHIELD; shieldWait = 0; }
        if (!has(AirframeUpgrade.FIRE_SUPPRESSION)) suppression = 0;
        else if (!hadSup) suppression = Balance.AFD_SUPPRESS_CHARGES;
        if (!has(AirframeUpgrade.TOWED_DECOY)) decoys = 0;
        else if (!hadDec) decoys = Balance.AFD_DECOYS;
    }

    float missing(AirframeZone z) { return type.has(z) ? 1.0F - hp(z) / type.hp(z) : 0.0F; }

    String save() {
        StringBuilder s = new StringBuilder();
        for (AirframeZone z : Z) s.append(z.id).append('=').append(Float.floatToIntBits(hp(z))).append(',').append(burning[z.ordinal()]).append(';');
        s.append("_=").append(Float.floatToIntBits(shield)).append(',').append(shieldWait).append(',').append(suppression).append(',').append(extinguisher)
                .append(',').append(decoys).append(',').append(down ? 1 : 0).append(';');
        return s.toString();
    }

    void load(String saved) {
        repair();
        if (saved == null) return;
        for (String part : saved.split(";")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String key = part.substring(0, eq);
            String[] v = part.substring(eq + 1).split(",");
            try {
                if (key.equals("_") && v.length >= 6) {
                    shield = Float.intBitsToFloat(Integer.parseInt(v[0]));
                    shieldWait = Integer.parseInt(v[1]);
                    suppression = Integer.parseInt(v[2]);
                    extinguisher = Integer.parseInt(v[3]);
                    decoys = Integer.parseInt(v[4]);
                    down = v[5].equals("1");
                    continue;
                }
                for (AirframeZone z : Z) {
                    if (!z.id.equals(key) || v.length < 2) continue;
                    if (!type.has(z)) continue;
                    hp[z.ordinal()] = Math.max(0.0F, Math.min(type.hp(z), Float.intBitsToFloat(Integer.parseInt(v[0]))));
                    burning[z.ordinal()] = Math.max(0, Integer.parseInt(v[1]));
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }
}
