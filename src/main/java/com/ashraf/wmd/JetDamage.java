package com.ashraf.wmd;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class JetDamage {

    private JetDamage() {}

    private static final Map<ResourceKey<Level>, Map<UUID, BlockPos>> FRAMES = Statics.server(new HashMap<>());

    static void register(ServerLevel sl, UUID ship, BlockPos cockpit) {
        if (ship != null) FRAMES.computeIfAbsent(sl.dimension(), k -> new HashMap<>()).put(ship, cockpit.immutable());
    }

    private static JetCockpitBlockEntity frame(ServerLevel sl, UUID ship) {
        Map<UUID, BlockPos> m = ship == null ? null : FRAMES.get(sl.dimension());
        BlockPos p = m == null ? null : m.get(ship);
        if (p == null || !sl.isLoaded(p)) return null;
        return sl.getBlockEntity(p) instanceof JetCockpitBlockEntity c && c.airframe() != null && ship.equals(SableBridge.shipIdAt(sl, p)) ? c : null;
    }

    private static Direction fwd(JetCockpitBlockEntity c) { return c.getBlockState().getValue(MachineBlock.FACING).getOpposite(); }

    private static double[] grid(JetCockpitBlockEntity c, BlockPos cell) {
        Direction f = fwd(c), r = f.getClockWise();
        BlockPos d = cell.subtract(c.getBlockPos().relative(f));
        return new double[] { d.getX() * r.getStepX() + d.getZ() * r.getStepZ(), d.getY() + 0.5, -(d.getX() * f.getStepX() + d.getZ() * f.getStepZ()) };
    }

    private static double[] gridOfWorld(ServerLevel sl, JetCockpitBlockEntity c, Vec3 at) {
        Direction f = fwd(c);
        BlockPos o = c.getBlockPos().relative(f);
        Vec3 w0 = SableBridge.worldPos(sl, o);
        Vec3 d = at.subtract(w0);
        Vec3 x = SableBridge.worldPos(sl, o.relative(f.getClockWise())).subtract(w0);
        Vec3 y = SableBridge.worldPos(sl, o.above()).subtract(w0);
        Vec3 z = SableBridge.worldPos(sl, o.relative(f.getOpposite())).subtract(w0);
        return new double[] { d.dot(x), d.dot(y) + 0.5, d.dot(z) };
    }

    private static Vec3 world(ServerLevel sl, JetCockpitBlockEntity c, double x, double y, double z) {
        Direction f = fwd(c);
        BlockPos o = c.getBlockPos().relative(f);
        BlockPos p = o.relative(f.getClockWise(), (int) Math.round(x)).above((int) Math.floor(y)).relative(f.getOpposite(), (int) Math.round(z));
        return SableBridge.worldPos(sl, p);
    }

    static java.util.List<FarJetPayload> farPoses(ServerLevel sl) {
        Map<UUID, BlockPos> m = FRAMES.get(sl.dimension());
        if (m == null || m.isEmpty()) return java.util.List.of();
        java.util.List<FarJetPayload> out = new java.util.ArrayList<>();
        for (UUID ship : new java.util.ArrayList<>(m.keySet())) {
            JetCockpitBlockEntity c = frame(sl, ship);
            if (c == null || !c.framedShown() || ActiveCloakBlockEntity.upOn(sl, ship)) continue;
            Direction f = fwd(c);
            BlockPos o = c.getBlockPos().relative(f);
            Vec3 w0 = SableBridge.worldPos(sl, o);
            if (w0 == null) continue;
            Vec3 x = SableBridge.worldPos(sl, o.relative(f.getClockWise())).subtract(w0);
            Vec3 y = SableBridge.worldPos(sl, o.above()).subtract(w0);
            Vec3 z = SableBridge.worldPos(sl, o.relative(f.getOpposite())).subtract(w0);
            Vec3 origin = w0.add(y.scale(-0.5)).add(z.scale(c.b2() || c.tandem() ? 0.5 : 0.0));
            SableBridge.ShipInfo si = SableBridge.shipInfo(sl, ship);
            Vec3 v = si == null ? Vec3.ZERO : si.linearVelocity();
            float[] axes = { (float) x.x, (float) x.y, (float) x.z, (float) y.x, (float) y.y, (float) y.z, (float) z.x, (float) z.y, (float) z.z };
            out.add(new FarJetPayload(ship, c.getBlockPos(), c.frameType().ordinal(), origin.x, origin.y, origin.z, axes, (float) v.x, (float) v.y, (float) v.z,
                    c.frameUpgradesShown()));
        }
        return out;
    }

    static Vec3 gunMuzzle(ServerLevel sl, UUID ship) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c == null || !c.framedShown()) return null;
        double[] p = c.frameType().gunMuzzlePx();
        if (p == null) return null;
        Direction f = fwd(c);
        BlockPos o = c.getBlockPos().relative(f);
        Vec3 w0 = SableBridge.worldPos(sl, o);
        Vec3 x = SableBridge.worldPos(sl, o.relative(f.getClockWise())).subtract(w0);
        Vec3 y = SableBridge.worldPos(sl, o.above()).subtract(w0);
        Vec3 z = SableBridge.worldPos(sl, o.relative(f.getOpposite())).subtract(w0);
        double s = c.b2() || c.tandem() ? 0.5 : 0.0;
        return w0.add(x.scale(p[0] / 16.0)).add(y.scale(p[1] / 16.0 - 0.5)).add(z.scale(p[2] / 16.0 + s));
    }

    static Vec3 fuelDoor(ServerLevel sl, BlockPos p) {
        if (FRAMES.isEmpty()) return null;
        JetCockpitBlockEntity c = frame(sl, SableBridge.shipIdAt(sl, p));
        if (c == null || !c.framedShown()) return null;
        double[] g = grid(c, p);
        double s = c.b2() || c.tandem() ? 0.5 : 0.0, floor = g[1] - 0.5;
        double dz = doorZ(c.frameType().mesh), x = g[0], z = Double.isNaN(dz) ? g[2] : dz + s;
        java.util.List<double[]> col = new java.util.ArrayList<>();
        for (net.minecraft.world.phys.AABB b : MachineShapes.meshBoxes(c.frameType().mesh))
            if (b.minX <= x && x <= b.maxX && b.minZ + s <= z && z <= b.maxZ + s) col.add(new double[] { b.minY, b.maxY });
        col.sort((a, b) -> Double.compare(a[0], b[0]));
        double top = Double.NaN, lo = 0.0, hi = Double.NEGATIVE_INFINITY;
        for (double[] seg : col) {
            if (seg[0] > hi + 1.0 / 16.0) { if (hi > floor && lo <= floor + 1.0 + 1.0 / 16.0) top = hi; lo = seg[0]; hi = seg[1]; }
            else hi = Math.max(hi, seg[1]);
        }
        if (hi > floor && lo <= floor + 1.0 + 1.0 / 16.0) top = hi;
        if (Double.isNaN(top)) return null;
        Direction f = fwd(c), r = f.getClockWise(), back = f.getOpposite();
        BlockPos o = c.getBlockPos().relative(f);
        return new Vec3(o.getX() + 0.5 + r.getStepX() * x + back.getStepX() * z, o.getY() + top,
                o.getZ() + 0.5 + r.getStepZ() * x + back.getStepZ() * z);
    }

    private static final Map<String, Double> DOOR_Z = new java.util.concurrent.ConcurrentHashMap<>();
    private static double doorZ(String mesh) {
        return DOOR_Z.computeIfAbsent(mesh, m -> {
            try (java.io.InputStream in = JetDamage.class.getResourceAsStream("/assets/wmd/geo/block/" + m + ".geo.json")) {
                if (in == null) return Double.NaN;
                com.google.gson.JsonObject geo = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in)).getAsJsonObject();
                for (com.google.gson.JsonElement b : geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
                    com.google.gson.JsonObject bo = b.getAsJsonObject();
                    if ("m_fuel_door__fuse_mid".equals(bo.get("name").getAsString()) && bo.has("pivot")) return bo.getAsJsonArray("pivot").get(2).getAsDouble() / 16.0;
                }
            } catch (Exception e) {
                Wmd.LOGGER.warn("Fuel door of {} could not be read", m, e);
            }
            return Double.NaN;
        });
    }

    private static Vec3 worldOf(ServerLevel sl, JetCockpitBlockEntity c, AirframeZone zone) {
        AirframeType t = c.frameType();
        return world(sl, c, t.midX(zone), t.midY(zone), t.midZ(zone));
    }

    static java.util.Set<AirframeUpgrade> upgrades(long d) {
        java.util.Set<AirframeUpgrade> set = java.util.EnumSet.noneOf(AirframeUpgrade.class);
        if (!JetDesign.onePiece(d)) return set;
        if (JetDesign.hasField(d)) set.add(AirframeUpgrade.FORCE_FIELD);
        if (JetDesign.Opt.U_DECOY.get(d) == 1) set.add(AirframeUpgrade.TOWED_DECOY);
        if (JetDesign.Opt.U_VECTOR.get(d) == 1) set.add(AirframeUpgrade.VECTORING);
        if (JetDesign.Opt.U_ARMOUR.get(d) == 1) set.add(AirframeUpgrade.ARMOUR);
        if (JetDesign.Opt.U_BOOSTER.get(d) == 1) set.add(AirframeUpgrade.BOOSTERS);
        return set;
    }

    private static final Map<AirframeType, List<JetDesign.Cell>> CELLS = new java.util.EnumMap<>(AirframeType.class);

    static synchronized List<JetDesign.Cell> cells(AirframeType type) {
        return CELLS.computeIfAbsent(type, k -> {
            for (JetDesign.Preset p : JetDesign.PRESETS) if (k.preset.equals(p.key())) return JetDesign.cells(JetDesign.Opt.ONEPIECE.set(p.design(), 1));
            return List.of();
        });
    }

    private static final Map<String, List<JetDesign.Cell>> CELLS_UP = new HashMap<>();

    static synchronized List<JetDesign.Cell> cells(AirframeType type, String upgrades) {
        if (upgrades == null || upgrades.isEmpty()) return cells(type);
        return CELLS_UP.computeIfAbsent(type.preset + "|" + upgrades, k -> {
            int ext = 0;
            for (JetDesign.Up u : JetDesign.Up.values()) if (("," + upgrades).contains("," + u.up.id + ",")) ext |= 1 << u.ordinal();
            if (ext == 0) return cells(type);
            for (JetDesign.Preset p : JetDesign.PRESETS) if (type.preset.equals(p.key())) return JetDesign.cells(JetDesign.Opt.ONEPIECE.set(p.design(), 1), ext);
            return cells(type);
        });
    }

    static List<JetDesign.Cell> cells(JetCockpitBlockEntity c) { return cells(c.frameType(), c.frameUpgradesShown()); }

    static BlockPos at(JetCockpitBlockEntity cockpit, JetDesign.Cell c) {
        Direction f = fwd(cockpit);
        return Machines.toWorld(cockpit.getBlockPos().relative(f), f, c.x(), c.y(), c.z() + cockpit.frameType().frameShift());
    }

    static boolean there(Level lv, BlockPos p, JetDesign.Cell c) {
        return BuiltInRegistries.BLOCK.getKey(lv.getBlockState(p).getBlock()).getPath().equals(c.id());
    }

    static boolean framed(ServerLevel sl, UUID ship) { return frame(sl, ship) != null; }

    static JetCockpitBlockEntity cockpit(ServerLevel sl, UUID ship) { return frame(sl, ship); }

    static BlockPos frameCockpitAt(ServerLevel sl, BlockPos p) {
        if (FRAMES.isEmpty()) return null;
        JetCockpitBlockEntity c = frame(sl, SableBridge.shipIdAt(sl, p));
        return c == null ? null : c.getBlockPos();
    }

    static boolean framedAt(ServerLevel sl, BlockPos p) { return !FRAMES.isEmpty() && framed(sl, SableBridge.shipIdAt(sl, p)); }

    static double thrustFactor(ServerLevel sl, UUID ship) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c == null) return 1.0;
        AirframeDamage.Performance p = c.airframe().performance();
        return (p.thrustLeft() + p.thrustRight()) / 2.0 * (c.boosting() ? Balance.AFD_BOOST_THRUST : 1.0)
                * (c.airframe().has(AirframeUpgrade.HIGH_THRUST) ? Balance.JETUP_THRUST_HIGH : 1.0)
                * (recoiling(sl, ship) ? 1.0 - Balance.GUN_GAU8_RECOIL : 1.0);
    }

    static AirframeType typeOf(ServerLevel sl, UUID ship) {
        JetCockpitBlockEntity c = frame(sl, ship);
        return c == null ? null : c.airframe().type;
    }

    private static final Map<UUID, Long> RECOIL = Statics.server(new HashMap<>());
    static void recoil(ServerLevel sl, UUID ship) { if (ship != null) RECOIL.put(ship, sl.getGameTime()); }
    private static boolean recoiling(ServerLevel sl, UUID ship) {
        Long t = RECOIL.get(ship);
        if (t == null) return false;
        if (sl.getGameTime() - t > Balance.GUN_RECOIL_TICKS) { RECOIL.remove(ship); return false; }
        return true;
    }

    static boolean has(ServerLevel sl, UUID ship, AirframeUpgrade u) {
        JetCockpitBlockEntity c = frame(sl, ship);
        return c != null && c.airframe().has(u);
    }

    static boolean hasAt(Level lv, BlockPos p, AirframeUpgrade u) {
        return !FRAMES.isEmpty() && lv instanceof ServerLevel sl && has(sl, SableBridge.shipIdAt(sl, p), u);
    }

    static double burnFactor(ServerLevel sl, UUID ship) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c == null) return 1.0;
        AirframeDamage a = c.airframe();
        return (a.has(AirframeUpgrade.HIGH_THRUST) ? Balance.JETUP_FUEL_HIGH : 1.0) * (a.has(AirframeUpgrade.EXTRA_FUEL) ? Balance.JETUP_FUEL_EXTRA : 1.0)
                * (a.has(AirframeUpgrade.WINGLETS) ? Balance.JETUP_FUEL_WINGLET : 1.0);
    }

    static double heatFactor(Level lv, BlockPos p) { return hasAt(lv, p, AirframeUpgrade.HEAT_MASK) ? Balance.JETUP_HEAT_MASK : 1.0; }

    static double radarFactor(Level lv, BlockPos p) {
        return (hasAt(lv, p, AirframeUpgrade.LONG_RADAR) ? Balance.JETUP_RADAR_LONG : 1.0)
                * (hasAt(lv, p, AirframeUpgrade.YF12) ? Balance.JETUP_YF12_RADAR : 1.0);
    }

    static double vectorMax(ServerLevel sl, UUID ship, double own) {
        JetCockpitBlockEntity c = frame(sl, ship);
        return c == null ? own : c.airframe().has(AirframeUpgrade.VECTORING) ? Balance.JET_VEC_MAX : 0.0;
    }

    static float[] authority(ServerLevel sl, UUID ship, BlockPos part, boolean tail, boolean canard) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c == null) return null;
        AirframeDamage.Performance p = c.airframe().performance();
        AirframeDamage a = c.airframe();
        double fins = a.has(AirframeUpgrade.FRONT_FINS) ? Balance.JETUP_FINS_PITCH : 1.0;
        double lift = (a.has(AirframeUpgrade.STRAKES) ? Balance.JETUP_STRAKE_LIFT : 1.0) * (a.has(AirframeUpgrade.WINGLETS) ? Balance.JETUP_WINGLET_LIFT : 1.0)
                * (a.has(AirframeUpgrade.EXTRA_FUEL) ? Balance.JETUP_MASS_EXTRA : 1.0);
        if (tail) return new float[] { (float) ((0.4 + 0.6 * p.pitch()) * lift), (float) (p.pitch() * fins), (float) p.yaw() };
        double x = grid(c, part)[0];
        if (Math.abs(x) < 0.5) return new float[] { (float) lift, 1.0F, 1.0F };
        if (canard) {
            AirframeZone z = x < 0.0 ? AirframeZone.CANARD_L : AirframeZone.CANARD_R;
            float share = c.airframe().health(z) == AirframeDamage.Health.DESTROYED ? 0.0F : (float) Math.max(0.0, c.airframe().hp(z) / c.frameType().hp(z));
            return new float[] { (float) ((0.4F + 0.6F * share) * lift), (float) (share * fins), 1.0F };
        }
        return new float[] { (float) ((x < 0.0 ? p.liftLeft() : p.liftRight()) * lift), (float) p.roll(), 1.0F };
    }

    static boolean cabinClick(ServerLevel sl, BlockPos part, net.minecraft.world.entity.player.Player player) {
        if (FRAMES.isEmpty()) return false;
        JetCockpitBlockEntity c = frame(sl, SableBridge.shipIdAt(sl, part));
        if (c == null || c.frameType().cabin == null || !(c.getBlockState().getBlock() instanceof JetCockpitBlock cockpit)) return false;
        cockpit.interact(sl, c.getBlockPos(), player);
        return true;
    }

    static boolean round(ServerLevel sl, UUID ship, BlockPos cell, int amount) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c == null) return false;
        AirframeDamage d = c.airframe();
        double[] g = grid(c, cell);
        if (d.hitPoint(AirframeDamage.Kind.GUN, g[0], g[1], g[2], amount) == null) {
            AirframeZone best = null;
            double bd = Double.MAX_VALUE;
            for (AirframeZone z : AirframeZone.values()) {
                double dd = d.type.distance(z, g[0], g[1], g[2]);
                if (dd < bd && d.health(z) != AirframeDamage.Health.DESTROYED) { bd = dd; best = z; }
            }
            if (best != null) d.hitPoint(AirframeDamage.Kind.GUN, d.type.midX(best), d.type.midY(best), d.type.midZ(best), amount);
        }
        apply(sl, c);
        return true;
    }

    static boolean gunBurst(ServerLevel sl, UUID ship, Vec3 from, int hits) { return gunBurst(sl, ship, from, hits, Balance.MODJET_ROUND_DAMAGE); }

    static boolean gunBurst(ServerLevel sl, UUID ship, Vec3 from, int hits, float dmg) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c == null) return false;
        AirframeDamage d = c.airframe();
        double[] g = gridOfWorld(sl, c, from);
        for (int i = 0; i < hits; i++) {
            double tx = sl.random.nextGaussian() * 1.6, ty = 0.9, tz = d.type.shape.aimZ() + sl.random.nextGaussian() * 3.5;
            double dx = tx - g[0], dy = ty - g[1], dz = tz - g[2], len = Math.max(1.0E-3, Math.sqrt(dx * dx + dy * dy + dz * dz));
            if (d.hitRay(AirframeDamage.Kind.GUN, tx - dx / len * 40.0, ty - dy / len * 40.0, tz - dz / len * 40.0, dx, dy, dz, 80.0, dmg) == null)
                d.hitPoint(AirframeDamage.Kind.GUN, tx, ty, tz, dmg);
        }
        c.gunHits += hits;
        if (sl.getGameTime() - c.gunLogAt >= 20L) {
            Wmd.LOGGER.info("[jet damage] {} {} gun rounds hit (force field {}, airframe {} points left)", ship, c.gunHits, Math.round(d.shield()), Math.round(total(d)));
            c.gunHits = 0;
            c.gunLogAt = sl.getGameTime();
        }
        apply(sl, c);
        return true;
    }

    static void blast(ServerLevel sl, Vec3 at, double radius, float power) {
        Map<UUID, BlockPos> m = FRAMES.get(sl.dimension());
        if (m == null) return;
        for (UUID ship : java.util.List.copyOf(m.keySet())) {
            JetCockpitBlockEntity c = frame(sl, ship);
            if (c == null) continue;
            double[] g = gridOfWorld(sl, c, at);
            double reach = radius + Balance.AFD_BLAST_REACH;
            AirframeType.Shape sh = c.frameType().shape;
            if (Math.abs(g[0]) > sh.halfSpan() + reach || g[1] > sh.top() + reach || g[1] < -1.0 - reach || g[2] < sh.noseZ() - reach || g[2] > sh.tailZ() + reach) continue;
            AirframeDamage d = c.airframe();
            float fieldBefore = d.shield(), bodyBefore = total(d);
            d.blast(AirframeDamage.Kind.MISSILE, g[0], g[1], g[2], reach, power * Balance.AFD_BLAST_PER_POWER);
            if (d.shield() < fieldBefore || total(d) < bodyBefore)
                Wmd.LOGGER.info("[jet damage] {} blast at jet grid {} {} {} (reach {}, {} at the centre): force field {} -> {} (took {}), airframe lost {} points",
                        ship, String.format("%.1f", g[0]), String.format("%.1f", g[1]), String.format("%.1f", g[2]), String.format("%.1f", reach),
                        Math.round(power * Balance.AFD_BLAST_PER_POWER), Math.round(fieldBefore), Math.round(d.shield()), Math.round(fieldBefore - d.shield()),
                        Math.round(bodyBefore - total(d)));
            apply(sl, c);
        }
    }

    static boolean crash(ServerLevel sl, UUID ship, Vec3 plot, double radius, double impact) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c == null) return false;
        double[] g = grid(c, BlockPos.containing(plot));
        c.airframe().blast(AirframeDamage.Kind.CRASH, g[0], g[1], g[2], radius + Balance.AFD_BLAST_REACH,
                (float) (Math.max(0.0, impact - Balance.CRASH_MIN) * Balance.AFD_CRASH_PER_SPEED));
        apply(sl, c);
        return true;
    }

    static Vec3 decoy(ServerLevel sl, UUID ship) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c == null || !c.airframe().decoy()) return null;
        Vec3 at = world(sl, c, -1.0, 1.0, c.frameType().shape.decoyZ() + Balance.AFD_DECOY_DIST);
        apply(sl, c);
        return at;
    }

    static void repaired(ServerLevel sl, UUID ship) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c != null) c.refitFrame();
    }

    static void refitBoosters(ServerLevel sl, UUID ship, GantryCabinetBlockEntity gantry) {
        JetCockpitBlockEntity c = frame(sl, ship);
        if (c != null && c.boostersGone() && gantry.payParts(JetDesign.boosterParts()) == 0) c.refitBoosters();
    }

    static void tick(ServerLevel sl, JetCockpitBlockEntity c, UUID ship) {
        AirframeDamage d = c.airframe();
        d.tick();
        if (sl.getGameTime() % 3 == 0) {
            SableBridge.ShipInfo si = ship == null ? null : SableBridge.shipInfo(sl, ship);
            Vec3 v = si == null ? Vec3.ZERO : ShipDefence.perSecond(sl, si);
            for (AirframeZone z : AirframeZone.values())
                if (d.burning(z)) {
                    Vec3 w = worldOf(sl, c, z);
                    JetFx.smoke(sl, w, v, 3);
                    particles(sl, WmdParticles.ROCKET_FLAME.get(), w, 3, 0.25, 0.02);
                }
        }
        boosters(sl, c, ship);
        if (d.goingDown()) wreck(sl, c, ship);
        if (d.has(AirframeUpgrade.FORCE_FIELD) && d.shield() > 0.0F && ship != null && sl.getGameTime() % Balance.CSH_SYNC_TICKS == 0)
            bubble(sl, c, ship, CraftShieldPayload.STATE, null, shieldPct(d));
        apply(sl, c);
    }

    private static void boosters(ServerLevel sl, JetCockpitBlockEntity c, UUID ship) {
        if (!c.airframe().has(AirframeUpgrade.BOOSTERS) || ship == null) return;
        if (c.boosterReady()) {
            if (!c.afterburnerIn()) return;
            SableBridge.ShipInfo si = SableBridge.shipInfo(sl, ship);
            if (si == null) return;
            double v = ShipDefence.perSecond(sl, si).length();
            if (v < Balance.AFD_BOOST_MIN_SPEED || v > Balance.AFD_BOOST_MAX_SPEED) return;
            c.igniteBoosters(Balance.AFD_BOOST_TICKS);
            sl.playSound(null, BlockPos.containing(world(sl, c, 0, 1, c.frameType().shape.boosterZ())), WmdSounds.AAM_LAUNCH.get(), net.minecraft.sounds.SoundSource.BLOCKS, Balance.SND_RELEASE, 0.7F);
        }
        int left = c.burnBoosters();
        if (left < 0) return;
        for (int s = -1; s <= 1; s += 2) {
            Vec3 w = world(sl, c, s * 2.0, 2.0, c.frameType().shape.boosterZ());
            if (left > 0) { particles(sl, WmdParticles.ROCKET_FLAME.get(), w, 14, 0.25, 0.12); particles(sl, WmdParticles.JET_SMOKE.get(), w, 2, 0.2, 0.02); }
            else particles(sl, WmdParticles.JET_SMOKE.get(), w, 8, 0.5, 0.08);
        }
    }

    private static void wreck(ServerLevel sl, JetCockpitBlockEntity c, UUID ship) {
        SableBridge.ShipInfo si = ship == null ? null : SableBridge.shipInfo(sl, ship);
        if (si == null || c.wreckBlown) return;
        int age = c.wreckAge++;
        net.minecraft.world.phys.AABB b = si.worldBounds();
        Vec3 mid = b.getCenter();
        if (age % 2 == 0) {
            particles(sl, WmdParticles.ROCKET_FLAME.get(), mid, 10, 1.5, 0.04);
            JetFx.smoke(sl, mid, ShipDefence.perSecond(sl, si), 2);
        }
        if (age < Balance.AFD_WRECK_ARM) return;
        boolean ground = false;
        for (int i = -1; i <= 1 && !ground; i++)
            for (int k = -1; k <= 1 && !ground; k++) {
                BlockPos under = BlockPos.containing(mid.x + i * b.getXsize() * 0.3, b.minY - 0.6, mid.z + k * b.getZsize() * 0.3);
                ground = sl.isLoaded(under) && !SableBridge.isOnShip(sl, under) && !sl.getBlockState(under).getCollisionShape(sl, under).isEmpty();
            }
        if (!ground && age < Balance.AFD_WRECK_MAX && (age < 3 * Balance.AFD_WRECK_ARM || ShipDefence.perSecond(sl, si).length() >= Balance.AFD_WRECK_STILL)) return;
        c.wreckBlown = true;
        Wmd.LOGGER.info("[jet damage] {} wreck blew up at {} after {} ticks ({})", ship, BlockPos.containing(mid).toShortString(), age, ground ? "ground" : "at rest / time");
        ModWingBlockEntity.groundFireball(sl, mid, ShipDefence.velocity(sl, si));
        ModWingBlockEntity.impactCrater(sl, new Vec3(mid.x, b.minY - 0.35, mid.z), 0.5 * Math.max(b.getXsize(), b.getZsize()));
        for (ServerPlayer p : crew(sl, ship)) p.hurt(sl.damageSources().explosion(null, null), Balance.AFD_WRECK_HURT);

        int[] box = SableBridge.plotBox(sl, ship);
        BlockPos cockpit = c.getBlockPos().immutable();
        sl.getServer().tell(new net.minecraft.server.TickTask(sl.getServer().getTickCount() + 1, () -> {
            if (box != null && (long) (box[3] - box[0] + 1) * (box[4] - box[1] + 1) * (box[5] - box[2] + 1) <= Balance.CRASH_SCAN_MAX)
                for (BlockPos q : BlockPos.betweenClosed(box[0], box[1], box[2], box[3], box[4], box[5]))
                    if (!q.equals(cockpit) && !sl.getBlockState(q).isAir()) ModWingBlockEntity.vanish(sl, q.immutable());
            ModWingBlockEntity.vanish(sl, cockpit);
        }));
    }

    private static void apply(ServerLevel sl, JetCockpitBlockEntity c) {
        AirframeDamage d = c.airframe();
        UUID ship = SableBridge.shipIdAt(sl, c.getBlockPos());
        for (AirframeDamage.Event e : d.drain()) {
            if (e.what() != AirframeDamage.What.HIT && e.what() != AirframeDamage.What.SHIELD_HIT)
                Wmd.LOGGER.info("[jet damage] {} {} {}{} (force field {})", ship, e.what(), e.zone() == null ? "" : e.zone().id,
                        e.zone() == null ? "" : " " + d.health(e.zone()), Math.round(d.shield()));
            Vec3 w = e.zone() == null ? SableBridge.worldPos(sl, c.getBlockPos()) : worldOf(sl, c, e.zone());
            switch (e.what()) {
                case SHIELD_HIT -> bubble(sl, c, ship, CraftShieldPayload.HIT, w, shieldPct(d));
                case SHIELD_DOWN -> bubble(sl, c, ship, CraftShieldPayload.SHATTER, w, 0);
                case HIT -> particles(sl, WmdParticles.VACUUM_SPARK.get(), w, 6, 0.3, 0.2);
                case DESTROYED, TANK_EXPLODED -> {
                    JetFx.burst(sl, w, 4.0);
                    particles(sl, WmdParticles.ROCKET_FLAME.get(), w, 30, 0.8, 0.2);
                    particles(sl, WmdParticles.JET_SMOKE.get(), w, 6, 0.6, 0.05);
                }
                case FIRE_START -> tell(sl, ship, "message.wmd.jet.fire");
                case DECOY -> tell(sl, ship, "message.wmd.jet.decoy");
                case PILOT_HURT -> {
                    for (ServerPlayer p : crew(sl, ship)) p.hurt(sl.damageSources().generic(), Balance.AFD_PILOT_HURT);
                }
                case GOING_DOWN -> { ModWingBlockEntity.pilotCaution(sl, ship); tell(sl, ship, "message.wmd.jet.going_down"); }
                default -> { }
            }
        }
        c.airframeChanged();
        java.util.Set<AirframeZone> spare = spareZones(c.frameType(), cells(c));
        for (JetDesign.Cell cell : cells(c)) {
            BlockPos p = at(c, cell);
            if (!there(sl, p, cell)) continue;
            boolean left = cell.x() < 0;
            if (cell.id().equals("landing_gear") || cell.id().equals("nose_radar")) {
                AirframeZone z = cell.id().equals("nose_radar") ? AirframeZone.RADOME : cell.x() == 0 ? AirframeZone.GEAR_NOSE : left ? AirframeZone.GEAR_L : AirframeZone.GEAR_R;
                if (d.health(z) == AirframeDamage.Health.DESTROYED) ModWingBlockEntity.vanish(sl, p);
                continue;
            }
            if (!(sl.getBlockEntity(p) instanceof ModWingBlockEntity part) || part.hp() <= 0) continue;
            AirframeZone[] all = zonesOf(c.frameType(), cell.id(), cell.x(), spare);
            if (all == null) continue;
            AirframeZone root = all[0];
            if (d.health(root) == AirframeDamage.Health.DESTROYED || (d.goingDown() && root == AirframeZone.FUSE_MID)) {
                part.applyDamage(sl, part.hp() + 10);
                continue;
            }
            float whole = 0.0F;
            boolean hurt = false;
            int count = 0;
            for (AirframeZone z : all) {
                if (!d.type.has(z)) continue;
                count++;
                whole += d.hp(z) / d.type.hp(z);
                hurt |= d.health(z) != AirframeDamage.Health.INTACT;
            }
            if (!hurt) continue;

            int target = Math.max(1, (int) (part.maxHp() * Math.min(Balance.AFD_PART_HURT, whole / count)));
            if (target < part.hp()) part.applyDamage(sl, part.hp() - target);
        }
    }

    static AirframeZone[] zonesOf(AirframeType t, String id, int x, java.util.Set<AirframeZone> spare) {
        boolean left = x < 0;
        AirframeZone root;
        AirframeZone[] all;
        switch (kind(id)) {
            case "wing" -> {
                root = left ? AirframeZone.WING_IN_L : AirframeZone.WING_IN_R;
                all = left ? new AirframeZone[] { root, AirframeZone.WING_OUT_L, AirframeZone.FLAP_L, AirframeZone.AILERON_L, AirframeZone.GEAR_L }
                        : new AirframeZone[] { root, AirframeZone.WING_OUT_R, AirframeZone.FLAP_R, AirframeZone.AILERON_R, AirframeZone.GEAR_R };
                if (t == AirframeType.E3) {
                    all = java.util.Arrays.copyOf(all, all.length + 1);
                    all[all.length - 1] = left ? AirframeZone.ENGINE_L : AirframeZone.ENGINE_R;
                } else if (t == AirframeType.SR71) {
                    AirframeZone[] pod = left ? new AirframeZone[] { AirframeZone.INTAKE_L, AirframeZone.ENGINE_L }
                            : new AirframeZone[] { AirframeZone.INTAKE_R, AirframeZone.ENGINE_R };
                    AirframeZone[] wing = all;
                    all = java.util.Arrays.copyOf(wing, wing.length + pod.length);
                    System.arraycopy(pod, 0, all, wing.length, pod.length);
                }
            }
            case "intake" -> {
                root = left ? AirframeZone.INTAKE_L : AirframeZone.INTAKE_R;
                all = x == 0 ? new AirframeZone[] { root, AirframeZone.INTAKE_L } : new AirframeZone[] { root };
            }
            case "nose" -> { root = AirframeZone.FUSE_FRONT; all = new AirframeZone[] { root, AirframeZone.RADOME, AirframeZone.CANOPY, AirframeZone.GEAR_NOSE }; }
            case "tail" -> {
                root = AirframeZone.FUSE_REAR;
                all = new AirframeZone[] { root, AirframeZone.FIN_L, AirframeZone.FIN_R, AirframeZone.STAB_L, AirframeZone.STAB_R,
                        AirframeZone.ENGINE_L, AirframeZone.ENGINE_R };
            }
            case "body" -> { root = AirframeZone.FUSE_MID; all = new AirframeZone[] { root }; }
            case "b2_rear" -> { root = AirframeZone.FUSE_MID; all = new AirframeZone[] { root, AirframeZone.FUSE_REAR, AirframeZone.ENGINE_L, AirframeZone.ENGINE_R }; }
            case "mod_canard" -> { root = left ? AirframeZone.CANARD_L : AirframeZone.CANARD_R; all = new AirframeZone[] { root }; }
            default -> { return null; }
        }
        if (spare != null && !spare.isEmpty() && root == AirframeZone.FUSE_MID) {
            AirframeZone[] more = java.util.Arrays.copyOf(all, all.length + spare.size());
            int k = all.length;
            for (AirframeZone z : spare) more[k++] = z;
            all = more;
        }
        return all;
    }

    static java.util.Set<AirframeZone> spareZones(AirframeType t, List<JetDesign.Cell> layout) {
        java.util.Set<AirframeZone> left = java.util.EnumSet.noneOf(AirframeZone.class);
        for (AirframeZone z : AirframeZone.values()) if (t.has(z)) left.add(z);
        for (JetDesign.Cell cell : layout) {
            AirframeZone[] all = zonesOf(t, cell.id(), cell.x(), null);
            if (all != null) for (AirframeZone z : all) left.remove(z);
        }
        return left;
    }

    static String kind(String id) {
        if (id.startsWith("mod_wing") || id.equals("mod_b2_wing")) return "wing";
        if (id.equals("mod_b2_rear")) return "b2_rear";
        if (id.startsWith("mod_intake")) return "intake";
        if (id.startsWith("mod_nose")) return "nose";
        if (id.startsWith("mod_tail")) return "tail";
        return switch (id) {
            case "mod_systems_plug", "mod_bay_mid", "mod_mid_shield", "mod_belly_hull", "mod_spine_dorsal", "mod_mid_awacs" -> "body";
            default -> id;
        };
    }

    private static void bubble(ServerLevel sl, JetCockpitBlockEntity c, UUID ship, int kind, Vec3 at, int pct) {
        if (ship == null) return;
        Vec3[] b = bubbleOf(c);
        CraftShield.showOn(sl, ship, b[0], b[1], kind, at, pct);
    }

    private static Vec3[] bubbleOf(JetCockpitBlockEntity c) {
        Direction f = fwd(c);
        BlockPos o = c.getBlockPos().relative(f);
        AirframeType.Shape sh = c.frameType().shape;
        Vec3 centre = new Vec3(o.getX() + 0.5 - f.getStepX() * sh.bubbleAft(), o.getY() + sh.bubbleUp(), o.getZ() + 0.5 - f.getStepZ() * sh.bubbleAft());
        boolean alongZ = f.getAxis() == Direction.Axis.Z;
        Vec3 half = new Vec3(alongZ ? sh.bubbleX() : sh.bubbleZ(), sh.bubbleY(), alongZ ? sh.bubbleZ() : sh.bubbleX());
        return new Vec3[] { centre, half };
    }

    static Vec3[] frameBubble(ServerLevel sl, UUID ship) {
        JetCockpitBlockEntity c = frame(sl, ship);
        return c == null ? null : bubbleOf(c);
    }

    private static float total(AirframeDamage d) {
        float t = 0.0F;
        for (AirframeZone z : AirframeZone.values()) t += d.hp(z);
        return t;
    }

    static boolean fieldUp(ServerLevel sl, UUID ship) {
        JetCockpitBlockEntity c = frame(sl, ship);
        return c != null && c.airframe().shield() > 0.0F;
    }

    private static int shieldPct(AirframeDamage d) { return Math.round(d.shield() * 100.0F / Balance.AFD_SHIELD); }

    static java.util.List<ServerPlayer> crew(ServerLevel sl, UUID ship) {
        java.util.List<ServerPlayer> out = new java.util.ArrayList<>();
        if (ship == null) return out;
        for (ServerPlayer sp : sl.players())
            if (sp.getVehicle() instanceof CockpitSeatEntity seat && ship.equals(SableBridge.shipUnder(seat))) out.add(sp);
        return out;
    }

    private static void tell(ServerLevel sl, UUID ship, String key) {
        for (ServerPlayer p : crew(sl, ship)) p.displayClientMessage(Component.translatable(key), true);
    }

    private static void particles(ServerLevel sl, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
        double r2 = Balance.MODJET_FX_RANGE * Balance.MODJET_FX_RANGE;
        for (ServerPlayer sp : sl.players())
            if (sp.position().distanceToSqr(at) <= r2) sl.sendParticles(sp, type, true, at.x, at.y, at.z, count, spread, spread * 0.7, spread, speed);
    }
}
