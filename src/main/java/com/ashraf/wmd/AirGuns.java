package com.ashraf.wmd;

import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class AirGuns {

    private AirGuns() {}

    public record Jet(UUID id, String name, Vec3 pos, Vec3 vel, int blocks, double dist) {
        public double speedBps() { return vel.length() * 20.0; }

        public Vec3 lead(double roundSpeed) { return pos.add(vel.scale(dist / Math.max(1.0, roundSpeed))); }
    }

    static Jet groundTarget(ServerLevel sl, UUID owner, int frequency, Vec3 gun, double range, long now) {
        if (!AirGate.on() || owner == null || gun == null) return null;
        Jet best = null;
        for (UUID id : TrackNet.aircraftTracks(sl, owner, frequency, now)) {
            if (AirPicture.isWreck(id)) continue;
            AirPicture.Aircraft a = AirPicture.get(sl, id);
            if (a == null) continue;
            Vec3 p = a.pos();
            double d = p.distanceTo(gun);
            if (d > range) continue;
            double el = Math.toDegrees(Math.atan2(p.y - gun.y, Math.hypot(p.x - gun.x, p.z - gun.z)));
            if (el < 2.0 || el > 85.0) continue;
            if (best == null || d < best.dist()) best = new Jet(a.id(), a.name(), p, a.vel(), a.blocks(), d);
        }
        return best;
    }

    static Jet boresightTarget(ServerLevel sl, UUID ownShip, Vec3 muzzle, Vec3 dir, double range, double coneDeg) {
        if (!AirGate.on() || sl == null || muzzle == null || dir == null) return null;
        double tan = Math.tan(Math.toRadians(coneDeg));
        Jet best = null;
        for (AirPicture.Aircraft a : AirPicture.all(sl)) {
            if (a.id().equals(ownShip)) continue;
            if (Cloak.hidden(sl, a.id())) continue;
            Vec3 c = a.pos(), v = c.subtract(muzzle);
            double along = v.dot(dir);
            if (along <= 0.0 || along > range) continue;
            double off = v.subtract(dir.scale(along)).length();
            double half = a.bounds() == null ? 1.0 : 0.5 * Math.max(a.bounds().getXsize(), Math.max(a.bounds().getYsize(), a.bounds().getZsize()));
            if (off > along * tan + half) continue;
            if (best == null || along < best.dist()) best = new Jet(a.id(), a.name(), c, a.vel(), a.blocks(), along);
        }
        return best;
    }

    static double roundHit(double dist, double range, int blocks, double speedBps) { return roundHit(dist, range, blocks, speedBps, Balance.AIRGUN_SPEED_REF); }

    static double roundHit(double dist, double range, int blocks, double speedBps, double speedRef) {
        double q = Math.pow(Math.max(0.0, 1.0 - dist / Math.max(1.0, range)), 1.5);
        double p = Balance.CIWS_HIT_FAR + (Balance.CIWS_HIT_CLOSE - Balance.CIWS_HIT_FAR) * q;
        double size = Mth.clamp(AirPicture.sizeFactor(blocks), Balance.AIRGUN_SIZE_MIN, Balance.AIRGUN_SIZE_MAX);
        double speed = Mth.clamp(speedRef / Math.max(1.0, speedBps), Balance.AIRGUN_SPEED_MIN, 1.0);
        return Mth.clamp(p * size * speed, 0.0, 1.0);
    }

    static int flakFrags(ServerLevel sl, UUID id, Vec3 at, UUID owner) {
        if (!AirGate.on() || sl == null || id == null || at == null) return 0;
        AirPicture.Aircraft a = AirPicture.get(sl, id);
        if (a == null) return 0;
        Vec3 c = a.pos();
        double chance = roundHit(c.distanceTo(at), Balance.FLAK_JET_REACH, a.blocks(), 0.0);
        return burst(sl, id, at, c, Balance.FLAK_JET_FRAGS, chance, Balance.FLAK_JET_MAX_BLOCKS, owner);
    }

    static int burst(ServerLevel sl, UUID id, Vec3 gun, Vec3 centre, int rounds, double p, int maxBlocks, UUID owner) {
        return burst(sl, id, gun, centre, rounds, p, maxBlocks, owner, Balance.MODJET_ROUND_DAMAGE, (float) Balance.CIWS_SHIP_MAX_HARDNESS);
    }

    static int burst(ServerLevel sl, UUID id, Vec3 gun, Vec3 centre, int rounds, double p, int maxBlocks, UUID owner, float dmg, float hard) {
        if (!AirGate.on() || sl == null || id == null || gun == null || centre == null || rounds <= 0) return 0;
        int hits = 0;
        for (int i = 0; i < rounds; i++) if (sl.random.nextDouble() < p) hits++;
        hits = Math.min(hits, maxBlocks);
        if (hits == 0 || ShipStrike.spare(sl, id, owner)) return 0;
        Vec3 dir = centre.subtract(gun);
        if (dir.lengthSqr() < 1.0E-6) return 0;
        dir = dir.normalize();
        Vec3 past = centre.add(dir.scale(Balance.AIRGUN_CHEW_PAST));

        if (JetDamage.framed(sl, id) || ModWingBlockEntity.hasAirframe(sl, id)) {
            if (CraftShield.chewStopped(sl, id, gun, past, hits) || !Config.Server.canBreakShip(sl, net.minecraft.core.BlockPos.containing(centre))) return hits;
            AirCrash.shotAt(id, sl.getGameTime());
            if (!JetDamage.gunBurst(sl, id, gun, hits, dmg)) ModWingBlockEntity.gunBurst(sl, id, hits, dmg);
            return hits;
        }
        ShipStrike.chew(sl, id, gun, past, hits, hard, owner);
        return hits;
    }

    static Vec3 livingHits(ServerLevel sl, UUID ownShip, Vec3 muzzle, Vec3 end, boolean struck, int rounds, int gun, UUID owner) {
        if (!AirGate.on() || sl == null || muzzle == null || end == null || rounds <= 0) return end;
        java.util.List<net.minecraft.server.level.ServerPlayer> crew = ownShip == null ? java.util.List.of() : JetDamage.crew(sl, ownShip);
        net.minecraft.server.level.ServerPlayer shooter = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        net.minecraft.world.damagesource.DamageSource src = sl.damageSources().explosion(null, shooter);
        Vec3 seg = end.subtract(muzzle);
        double len = seg.length();
        if (len < 1.0E-3) return end;
        Vec3 dir = seg.scale(1.0 / len);
        net.minecraft.world.entity.LivingEntity hit = null;
        Vec3 at = null;
        for (double a = 0.0; a < len && hit == null; a += 16.0) {
            Vec3 p0 = muzzle.add(dir.scale(a)), p1 = muzzle.add(dir.scale(Math.min(len, a + 16.0)));
            double best = Double.MAX_VALUE;
            for (net.minecraft.world.entity.LivingEntity e : sl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    new net.minecraft.world.phys.AABB(p0, p1).inflate(1.0), e -> e.isAlive() && !e.isSpectator() && !crew.contains(e))) {
                java.util.Optional<Vec3> c = e.getBoundingBox().inflate(0.3).clip(muzzle, end);
                if (c.isEmpty()) continue;
                double d = c.get().distanceToSqr(muzzle);
                if (d < best && !CraftShield.shelters(sl, e.position(), muzzle)) { best = d; hit = e; at = c.get(); }
            }
        }
        if (hit != null) {
            int n = 0;
            for (int i = 0; i < rounds; i++) if (sl.random.nextDouble() < Balance.GUN_ENT_HIT) n++;
            n = Math.min(n, Balance.GUN_MAX_HITS[gun]);
            if (n > 0) { hit.invulnerableTime = 0; hit.hurt(src, Balance.GUN_ENT_DMG[gun] * n); }
        }
        Vec3 stop = hit != null ? at : end;
        double r = Balance.GUN_SPLASH[gun];
        if (r > 0.0 && (hit != null || struck)) {
            AirMissiles.fx(sl, stop, WmdParticles.LAUNCH_SMOKE.get(), gun == Balance.GUN_GAU8 ? 3 : 1, 0.3 * r, 0.02);
            for (net.minecraft.world.entity.LivingEntity e : sl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(stop, stop).inflate(r))) {
                if (e == hit || !e.isAlive() || e.isSpectator() || crew.contains(e)) continue;
                double d = AirMissiles.distToBox(e.getBoundingBox(), stop);
                if (d > r || CraftShield.shelters(sl, e.position(), stop)) continue;
                e.hurt(src, (float) (Balance.GUN_SPLASH_DMG[gun] * (1.0 - d / r)));
            }
        }
        return stop;
    }

    static int chewGround(ServerLevel sl, Vec3 point, Vec3 dir, int rounds, int max) { return chewGround(sl, point, dir, rounds, max, ShipStrike.shooter()); }

    static int chewGround(ServerLevel sl, Vec3 point, Vec3 dir, int rounds, int max, java.util.UUID owner) {
        return chewGround(sl, point, dir, rounds, max, owner, Balance.GUN_GROUND_CHEW, (float) Balance.CIWS_SHIP_MAX_HARDNESS);
    }

    static int chewGround(ServerLevel sl, Vec3 point, Vec3 dir, int rounds, int max, java.util.UUID owner, double chance, float hard) {
        java.util.UUID prevShooter = ShipStrike.begin(owner);
        try { return chew0(sl, point, dir, rounds, max, chance, hard); } finally { ShipStrike.end(prevShooter); }
    }

    private static int chew0(ServerLevel sl, Vec3 point, Vec3 dir, int rounds, int max, double chance, float hardMax) {
        TankDamage.hitAt(sl, point, rounds);
        int broken = 0;
        net.minecraft.core.BlockPos p = net.minecraft.core.BlockPos.containing(point.add(dir.normalize().scale(0.1)));
        for (int i = 0; i < rounds && broken < max; i++) {
            if (sl.random.nextDouble() >= chance) continue;
            if (!sl.isLoaded(p) || SableBridge.isOnShip(sl, p)) break;
            net.minecraft.world.level.block.state.BlockState st = sl.getBlockState(p);
            if (st.isAir()) { p = net.minecraft.core.BlockPos.containing(Vec3.atCenterOf(p).add(dir.normalize())); continue; }
            float hard = st.getDestroySpeed(sl, p);
            if (hard < 0 || hard > hardMax || !BlockRules.blastRemovable(sl, p, st)) break;
            if (BlastWrites.destroy(sl, p, false)) broken++;
        }
        return broken;
    }
}
