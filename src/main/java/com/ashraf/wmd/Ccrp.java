package com.ashraf.wmd;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class Ccrp {

    private Ccrp() {}

    record Solution(Vec3 target, String source, double along, double cross, double secs, double reach) {

        boolean due(double speed) { return along <= 0.0 && along > -Math.max(Balance.CCRP_LATE, speed * 0.15) && Math.abs(cross) <= Balance.CCRP_CROSS; }
    }

    static CompoundTag settings(CompoundTag loadout) { return loadout.getCompound("ccrp"); }

    static int spacingIndex(CompoundTag s) { return s.contains("gap") ? Mth.clamp(s.getInt("gap"), 0, Balance.CCRP_SPACING.length - 1) : Balance.CCRP_SPACING_DEFAULT; }

    static CompoundTag newSettings(boolean on, int gap, boolean target, int x, int z) {
        CompoundTag s = new CompoundTag();
        s.putBoolean("off", !on);
        s.putInt("gap", Mth.clamp(gap, 0, Balance.CCRP_SPACING.length - 1));
        if (target) { s.putInt("x", Mth.clamp(x, -29_999_000, 29_999_000)); s.putInt("z", Mth.clamp(z, -29_999_000, 29_999_000)); }
        return s;
    }

    private record Typed(int x, int z, long at) {}

    private static final Map<UUID, Typed> TYPED = Statics.server(new HashMap<>());

    static void publish(UUID ship, CompoundTag set, long now) {
        if (ship != null && set.contains("x")) TYPED.put(ship, new Typed(set.getInt("x"), set.getInt("z"), now));
    }

    static void forget(UUID ship) { if (ship != null) TYPED.remove(ship); }

    static Vec3 typedAboard(ServerLevel sl, UUID ship) {
        Typed t = ship == null ? null : TYPED.get(ship);
        if (t == null || sl.getGameTime() - t.at() > 20L) return null;
        return new Vec3(t.x() + 0.5, ground(sl, t.x(), t.z()), t.z() + 0.5);
    }

    static int gapTicks(CompoundTag s, double speed) {
        return (int) Math.max(1L, Math.round(Balance.CCRP_SPACING[spacingIndex(s)] / Math.max(speed, Balance.CCRP_MIN_SPEED) * 20.0));
    }

    static int releaseLag(AirStations.Station s) {
        return s instanceof RotaryBayBlockEntity rb ? rb.lagNow() : s instanceof WeaponsBayBlockEntity ? Balance.WBAY_LAUNCH_DELAY : 0;
    }

    private static double ground(ServerLevel sl, int x, int z) {
        return sl.getChunkSource().getChunkNow(x >> 4, z >> 4) != null
                ? sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)
                : sl.getChunkSource().getGenerator().getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, sl, sl.getChunkSource().randomState());
    }

    static Solution solve(ServerLevel sl, UUID owner, UUID ship, CompoundTag set, int kind, Vec3 from, Vec3 impact, Vec3 v, int stick, int lag) {
        if (set.getBoolean("off")) return null;
        BombType t = AirStores.bomb(kind);
        if (t == null || t == BombType.GLIDE || impact == null || from == null) return null;
        double sp = Math.hypot(v.x, v.z);
        if (sp < Balance.CCRP_MIN_SPEED) return null;
        Vec3 u = new Vec3(v.x / sp, 0.0, v.z / sp);
        String[] label = { "" };
        Vec3 tg = TargetingPodBlockEntity.spotAboard(sl, ship);
        if (tg != null) label[0] = "pod";
        else if (set.contains("x")) { tg = new Vec3(set.getInt("x") + 0.5, ground(sl, set.getInt("x"), set.getInt("z")), set.getInt("z") + 0.5); label[0] = "typed"; }
        else tg = AirStations.gpsPoint(sl, owner, ship, from, u, label);
        if (tg == null) return null;
        double dx = tg.x - impact.x, dz = tg.z - impact.z;
        if (Math.hypot(dx, dz) > Balance.CCRP_RANGE) return null;
        double along = dx * u.x + dz * u.z, cross = dx * -u.z + dz * u.x;
        along -= lag * sp / 20.0 + Math.max(0, stick - 1) * 0.5 * (gapTicks(set, sp) * sp / 20.0);
        if (along < -Balance.CCRP_PASSED) return null;
        double reach = (tg.x - from.x) * u.x + (tg.z - from.z) * u.z;
        return new Solution(tg, label[0], along, cross, along / sp, reach);
    }
}
