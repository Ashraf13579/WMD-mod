package com.ashraf.wmd;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import java.util.ArrayList;
import java.util.Iterator;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class ModWingBlockEntity extends ProcessUnitBlockEntity implements CcAnimated {

    private static final Map<ResourceKey<Level>, Set<BlockPos>> LIVE = Statics.server(new ConcurrentHashMap<>());

    private static final Map<ResourceKey<Level>, Map<UUID, Long>> AWACS_SHIPS = Statics.server(new ConcurrentHashMap<>());

    private static final Map<ResourceKey<Level>, Map<UUID, Float>> SHIP_RCS = Statics.server(new ConcurrentHashMap<>());
    private static final Map<ResourceKey<Level>, Long> RCS_AT = Statics.server(new ConcurrentHashMap<>());

    private static final Map<ResourceKey<Level>, List<SplitDebris>> SPLIT_DEBRIS = Statics.server(new ConcurrentHashMap<>());

    private static final Map<ResourceKey<Level>, List<CascadeTask>> CASCADES = Statics.server(new ConcurrentHashMap<>());

    private static final class SplitDebris {
        final UUID id; final long until; Vec3 lastPos; int age;
        SplitDebris(UUID id, long until, Vec3 start) { this.id = id; this.until = until; this.lastPos = start; }
    }

    private record CascadeTask(BlockPos pos, long fireAt) {}

    private static final class Burn { long until; Vec3 last; Burn(long until) { this.until = until; } }
    private static final Map<ResourceKey<Level>, Map<UUID, Burn>> BURNING = Statics.server(new ConcurrentHashMap<>());
    private static final Map<ResourceKey<Level>, Map<UUID, Long>> WRECKS = Statics.server(new ConcurrentHashMap<>());

    private static void setBurning(ServerLevel sl, UUID ship) {
        if (ship == null) return;
        long until = sl.getGameTime() + Balance.MODJET_BURN_TICKS;
        BURNING.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>()).computeIfAbsent(ship, k -> new Burn(until)).until = until;
    }

    private static void trail(ServerLevel sl, Vec3 from, Vec3 to, double size) {
        Vec3 step = to.subtract(from);
        int n = Mth.clamp((int) Math.ceil(step.length() / 0.8), 1, Balance.MODJET_TRAIL_STEPS);
        for (int i = 1; i <= n; i++) {
            Vec3 p = from.add(step.scale(i / (double) n));
            farParticles(sl, WmdParticles.ROCKET_FLAME.get(), p, (int) Math.ceil(3 * size), 0.25 * size, 0.02);

            if (step.lengthSqr() > 0.04) farParticles(sl, WmdParticles.JET_SMOKE.get(), p.subtract(step.normalize().scale(Balance.JET_SMOKE_LAG)), 1, 0.15 * size, 0.005);
        }
        if (sl.random.nextInt(3) == 0) farParticles(sl, WmdParticles.ROCKET_FLAME.get(), to, 2, 0.5 * size, 0.0);
    }

    private static void tickBurning(ServerLevel sl, long now) {
        Map<UUID, Burn> m = BURNING.get(sl.dimension());
        if (m == null || m.isEmpty()) return;
        for (Iterator<Map.Entry<UUID, Burn>> it = m.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Burn> e = it.next();
            Vec3 at = now > e.getValue().until ? null : SableBridge.shipPosition(sl, e.getKey());
            if (at == null) { it.remove(); continue; }
            Burn b = e.getValue();
            if (now % 2 == 0) {
                trail(sl, b.last == null || b.last.distanceToSqr(at) > 400.0 ? at : b.last, at, 1.4);
                b.last = at;
            }
        }
    }

    static void impactCrater(ServerLevel sl, Vec3 at, double size) {
        if (!Config.Server.crashDamagesWorld()) return;
        double r = Mth.clamp(size, Balance.MODJET_CRATER_MIN, Balance.MODJET_CRATER_MAX);
        BlockPos c = BlockPos.containing(at);
        for (int d = 0; d < 6 && sl.getBlockState(c).getCollisionShape(sl, c).isEmpty(); d++) c = c.below();
        int ir = (int) Math.ceil(r) + 1;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-ir, -ir, -ir), c.offset(ir, ir, ir))) {
            if (SableBridge.isOnShip(sl, q)) continue;
            double dx = q.getX() - c.getX(), dy = (q.getY() - c.getY()) * 1.6, dz = q.getZ() - c.getZ();
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz) + sl.random.nextDouble() * 0.7;
            BlockState s = sl.getBlockState(q);
            if (s.isAir()) continue;
            if (d <= r) {
                if (BlockRules.blastRemovable(sl, q, s)) BlastWrites.destroy(sl, q.immutable(), false);
            } else if (d <= r + 1.2 && sl.random.nextBoolean() && s.getCollisionShape(sl, q).equals(net.minecraft.world.phys.shapes.Shapes.block()) && BlockRules.blastRemovable(sl, q, s)) {
                BlastWrites.set(sl, q.immutable(), (sl.random.nextBoolean() ? net.minecraft.world.level.block.Blocks.COARSE_DIRT : net.minecraft.world.level.block.Blocks.BLACKSTONE).defaultBlockState());
            }
        }
    }

    private static boolean loose(net.minecraft.world.level.block.Block b) {
        return b instanceof MachineBlock && !(b instanceof ModWingBlock) && !(b instanceof JetCockpitBlock) && !(b instanceof CrewStationBlock);
    }

    static void vanish(ServerLevel sl, BlockPos c) {
        Vec3 w = SableBridge.worldPos(sl, c);
        if (!Config.Server.canBreakShip(sl, BlockPos.containing(w))) return;
        farParticles(sl, WmdParticles.JET_SMOKE.get(), w, 2, 0.4, 0.02);
        sl.removeBlockEntity(c);
        BlastWrites.set(sl, c, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
    }

    private boolean holds(BlockPos cell) {
        BlockState st = getBlockState();
        if (!(st.getBlock() instanceof ModWingBlock)) return false;
        BlockPos l = Machines.toLocal(worldPosition, st.getValue(MachineBlock.FACING), Machines.mount(st), cell);
        int x = kind.mirrorable && st.hasProperty(WingParts.MIRROR) && st.getValue(WingParts.MIRROR) ? -l.getX() : l.getX();
        return x >= kind.x0 && x <= kind.x1 && l.getY() >= kind.y0 - 2 && l.getY() <= kind.y1 && l.getZ() >= kind.z0 && l.getZ() <= kind.z1 + 1;
    }

    private static boolean cockpitHolds(ServerLevel sl, BlockPos c, BlockPos cell) {
        BlockState st = sl.getBlockState(c);
        if (!(st.getBlock() instanceof JetCockpitBlock mb)) return false;
        BlockPos l = Machines.toLocal(c, st.getValue(MachineBlock.FACING), Machines.mount(st), cell);
        int x0 = 0, x1 = 0, y0 = 0, y1 = 0, z0 = 0, z1 = 0;
        for (BlockPos p : mb.footprint(st)) {
            x0 = Math.min(x0, p.getX()); x1 = Math.max(x1, p.getX()); y0 = Math.min(y0, p.getY()); y1 = Math.max(y1, p.getY());
            z0 = Math.min(z0, p.getZ()); z1 = Math.max(z1, p.getZ());
        }
        return l.getX() >= x0 && l.getX() <= x1 && l.getY() >= y0 - 2 && l.getY() <= y1 && l.getZ() >= z0 - 1 && l.getZ() <= z1 + 1;
    }

    private void destroyModules(ServerLevel sl, UUID ship) {
        List<BlockPos> modules = new ArrayList<>(), cockpits = new ArrayList<>();
        for (BlockPos p : SableBridge.blockEntitiesOn(sl, ship)) {
            net.minecraft.world.level.block.Block b = sl.getBlockState(p).getBlock();
            if (loose(b)) modules.add(p.immutable());
            else if (b instanceof JetCockpitBlock) cockpits.add(p.immutable());
        }
        Set<BlockPos> live = LIVE.get(sl.dimension());
        for (BlockPos m : modules) {
            boolean kept = false;
            if (!holds(m)) {
                for (BlockPos c : cockpits) if (cockpitHolds(sl, c, m)) { kept = true; break; }
                if (!kept && live != null)
                    for (BlockPos p : live)
                        if (!p.equals(worldPosition) && sl.isLoaded(p) && sl.getBlockEntity(p) instanceof ModWingBlockEntity mw && mw.hp > 0
                                && ship.equals(SableBridge.shipIdAt(sl, p)) && mw.holds(m)) { kept = true; break; }
            }
            if (!kept && loose(sl.getBlockState(m).getBlock())) vanish(sl, m);
        }
    }

    private static void breakWreck(ServerLevel sl, UUID ship) {
        if (!AirGate.on() || !SableBridge.active()) return;
        List<BlockPos> modules = new ArrayList<>();
        for (BlockPos p : SableBridge.blockEntitiesOn(sl, ship)) if (loose(sl.getBlockState(p).getBlock())) modules.add(p.immutable());
        for (BlockPos m : modules) if (loose(sl.getBlockState(m).getBlock())) vanish(sl, m);
        Vec3 at = SableBridge.shipPosition(sl, ship);
        AirPicture.markWreck(ship);
        if (at != null) JetFx.burst(sl, at, 2.0 + 2.0 * 1.5);
    }

    @EventBusSubscriber(modid = Wmd.MODID)
    static final class DestructionTicker {
        @SubscribeEvent
        static void onLevelTick(LevelTickEvent.Post e) {
            if (e.getLevel() instanceof ServerLevel sl) tickDestruction(sl);
        }
    }

    private static void tickDestruction(ServerLevel sl) {
        long now = sl.getGameTime();

        List<CascadeTask> q = CASCADES.get(sl.dimension());
        if (q != null && !q.isEmpty()) {

            List<CascadeTask> due = new ArrayList<>();
            for (Iterator<CascadeTask> it = q.iterator(); it.hasNext(); ) {
                CascadeTask ct = it.next();
                if (now < ct.fireAt()) continue;
                it.remove();
                due.add(ct);
            }
            for (CascadeTask ct : due) {
                if (sl.isLoaded(ct.pos()) && sl.getBlockEntity(ct.pos()) instanceof ModWingBlockEntity mw && mw.hp > 0) {
                    mw.applyDamage(sl, mw.hp + 10);
                }
            }
        }
        Map<UUID, Long> wrecks = WRECKS.get(sl.dimension());
        if (wrecks != null && !wrecks.isEmpty()) {
            List<UUID> due = new ArrayList<>();
            for (Map.Entry<UUID, Long> e : wrecks.entrySet()) if (now >= e.getValue()) due.add(e.getKey());
            for (UUID ship : due) { wrecks.remove(ship); breakWreck(sl, ship); }
        }
        tickBurning(sl, now);

        List<SplitDebris> dl = SPLIT_DEBRIS.get(sl.dimension());
        if (dl == null || dl.isEmpty()) return;
        Iterator<SplitDebris> it = dl.iterator();
        while (it.hasNext()) {
            SplitDebris d = it.next();
            d.age++;
            AABB b = SableBridge.debrisBounds(sl, d.id);
            if (b == null || now >= d.until) {
                Wmd.LOGGER.info("[jet debris] piece {} ended without an impact ({}) after {} ticks", d.id, b == null ? "gone" : "timed out", d.age);
                if (b != null) SableBridge.debrisRemove(sl, d.id);
                it.remove();
                continue;
            }
            Vec3 c = b.getCenter();
            Vec3 vel = c.subtract(d.lastPos);
            trail(sl, d.lastPos, c, 1.0);
            d.lastPos = c;

            if (d.age > 8) {
                BlockPos feet = BlockPos.containing(c.x, b.minY - 0.35, c.z);
                if (sl.getFluidState(BlockPos.containing(c.x, b.minY + 0.2, c.z)).is(FluidTags.WATER)) {
                    waterGeyser(sl, new Vec3(c.x, b.minY + 0.2, c.z));
                    SableBridge.debrisRemove(sl, d.id);
                    it.remove();
                    continue;
                }

                boolean still = d.age > 18 && vel.lengthSqr() < 0.0025, touching = !sl.getBlockState(feet).getCollisionShape(sl, feet).isEmpty();
                if (still && !touching && sl.getBlockState(feet.below(2)).getCollisionShape(sl, feet.below(2)).isEmpty()) { SableBridge.debrisWake(sl, d.id); continue; }
                if (touching || still) {
                    Wmd.LOGGER.info("[jet debris] piece {} hit the ground at {} after {} ticks", d.id, BlockPos.containing(c).toShortString(), d.age);
                    groundFireball(sl, c, vel);
                    impactCrater(sl, new Vec3(c.x, b.minY - 0.35, c.z), 0.5 * Math.max(b.getXsize(), b.getZsize()));
                    SableBridge.debrisRemove(sl, d.id);
                    it.remove();
                }
            }
        }
    }

    static void groundFireball(ServerLevel sl, Vec3 at, Vec3 vel) {
        Vec3 dir = vel != null && vel.lengthSqr() > 1e-4 ? vel.normalize() : new Vec3(0.0, -1.0, 0.0);
        AirFxPayload.send(sl, at, Balance.MODJET_FX_RANGE,
                new AirFxPayload(AirFxPayload.CRASH, null, at, dir, new Vec3(3.5, 0.0, 0.0), 26.0F));
        Vec3 up = at.add(0.0, 0.5, 0.0);
        JetFx.burst(sl, up, 2.0 + 2.0 * 0.6);
        farParticles(sl, WmdParticles.ROCKET_FLAME.get(), up, 60, 1.4, 0.18);
        farParticles(sl, WmdParticles.TRAIL_SMOKE.get(), up, 30, 1.4, 0.05);
        farParticles(sl, WmdParticles.TRAIL_SMOKE.get(), up, 14, 1.0, 0.01);
        farParticles(sl, WmdParticles.ROCKET_FLAME.get(), up, 24, 1.2, 0.0);

        sl.playSound(null, at.x, at.y, at.z, WmdSounds.HE_DEBRIS.get(), SoundSource.BLOCKS, Balance.SND_RELEASE, 0.85F + sl.random.nextFloat() * 0.1F);
    }

    static void waterGeyser(ServerLevel sl, Vec3 at) {
        for (int k = 0; k < 8; k++) {
            double y = at.y + k * 0.9;
            double spread = 0.4 + k * 0.16;
            sl.sendParticles(WmdParticles.WATER_SPRAY.get(), at.x, y, at.z, 14, spread, 0.3, spread, 0.25);
            sl.sendParticles(WmdParticles.TRAIL_SMOKE.get(), at.x, y, at.z, 4, spread * 0.8, 0.25, spread * 0.8, 0.05);
        }
        sl.sendParticles(WmdParticles.WATER_SPRAY.get(), at.x, at.y + 0.3, at.z, 18, 1.4, 0.2, 1.4, 0.08);

        sl.playSound(null, at.x, at.y, at.z, WmdSounds.ANCHOR_SPLASH.get(), SoundSource.BLOCKS, Balance.SND_RELEASE, 0.75F + sl.random.nextFloat() * 0.1F);
    }

    @Override public boolean ownable() { return false; }

    public final ModWingBlock.Kind kind;
    private int hp;
    private float aileronDeg, flapDeg, sweepDeg;
    private float sentAil, sentFlap, sentSweep, sentDrag;
    private int cHp;
    private float cAileron, cFlap, cPrevAil, cPrevFlap, cSweep, cPrevSweep;

    private float tAileron, tFlap, tSweep;

    private float rollDeg, elevDeg, dragOpen;
    private float tDrag, cDrag, cPrevDrag;
    private boolean cSeen;
    private UUID ship;

    public ModWingBlockEntity(ModWingBlock.Kind kind, BlockPos pos, BlockState state) {
        super(kind.beType(), pos, state, 0, 1, 0);
        this.kind = kind;
        this.hp = kind.maxHp;
        this.cHp = kind.maxHp;
    }

    public int hp() { return level != null && level.isClientSide ? cHp : hp; }
    public int stage() {
        int h = hp();
        if (h <= 0) return 2;
        return h * 100 < kind.maxHp * 60 ? 1 : 0;
    }

    public Component status() {
        int pct = Math.round(hp() * 100.0F / kind.maxHp);
        String st = stage() == 0 ? "Intact" : stage() == 1 ? "Damaged (65% authority)" : "SHEARED OFF (0% authority)";
        return Component.translatable("block.wmd." + kind.id).append(": " + pct + "% - " + st);
    }

    int maxHp() { return kind.maxHp; }

    private int shownStage() {
        int s = stage();
        return s == 0 && hp() < kind.maxHp * Balance.AFD_SHOWN ? 1 : s;
    }

    public void repairFull() {
        if (level instanceof ServerLevel sl) JetDamage.repaired(sl, ship);
        if (hp == kind.maxHp) return;
        hp = cHp = kind.maxHp;
        sync();
    }

    static void untrack(ResourceKey<Level> dim, BlockPos pos) {
        Set<BlockPos> s = LIVE.get(dim);
        if (s != null) s.remove(pos);
    }

    public static boolean hasAwacs(ServerLevel sl, UUID ship) {
        if (!AirGate.on() || sl == null || ship == null) return false;
        if (JetDamage.has(sl, ship, AirframeUpgrade.RADAR_DOME)) return true;
        Map<UUID, Long> m = AWACS_SHIPS.get(sl.dimension());
        if (m == null) return false;
        Long t = m.get(ship);
        return t != null && sl.getGameTime() - t <= 40L;
    }

    public static double shipRcsFactor(ServerLevel sl, UUID ship) {
        if (!AirGate.on() || sl == null || ship == null) return 1.0;
        ResourceKey<Level> dim = sl.dimension();
        long now = sl.getGameTime();
        Long last = RCS_AT.get(dim);
        if (last == null || now - last >= 20L) {
            RCS_AT.put(dim, now);
            Map<UUID, Float> map = new ConcurrentHashMap<>();
            Set<BlockPos> set = LIVE.get(dim);
            if (set != null) {
                for (BlockPos p : set) {
                    if (!sl.isLoaded(p)) continue;
                    if (sl.getBlockEntity(p) instanceof ModWingBlockEntity mw && mw.ship != null && mw.stage() < 2) {
                        boolean mirror = mw.kind.mirrorable && mw.getBlockState().hasProperty(WingParts.MIRROR) && mw.getBlockState().getValue(WingParts.MIRROR);
                        if (!mirror) map.merge(mw.ship, mw.kind.rcs, (a, b) -> a * b);
                    }
                }
            }
            SHIP_RCS.put(dim, map);
        }
        Map<UUID, Float> cur = SHIP_RCS.get(dim);
        Float r = cur == null ? null : cur.get(ship);
        return r == null ? 1.0 : Mth.clamp(r.doubleValue(), Balance.MODJET_RCS_MIN, Balance.MODJET_RCS_MAX);
    }

    public static List<AwacsContactsPayload.Contact> awacsPlayers(ServerLevel sl, UUID ship, Vec3 from, double range) {
        if (!hasAwacs(sl, ship)) return List.of();
        double r2 = range * range;
        List<AwacsContactsPayload.Contact> out = new java.util.ArrayList<>();
        for (net.minecraft.server.level.ServerPlayer sp : sl.players()) {
            if (sp.isSpectator() || !sp.isAlive()) continue;
            if (Cloak.playerHidden(sl, sp)) continue;
            if (ship.equals(SableBridge.shipUnder(sp)) || (sp.getVehicle() != null && ship.equals(SableBridge.shipUnder(sp.getVehicle())))) continue;
            Vec3 pos = sp.position();
            double d2 = pos.distanceToSqr(from);
            if (d2 > r2) continue;
            out.add(new AwacsContactsPayload.Contact(sp.getName().getString(), (float) pos.x, (float) (pos.y + 1.0), (float) pos.z, (float) Math.sqrt(d2)));
        }
        out.sort(java.util.Comparator.comparingDouble(AwacsContactsPayload.Contact::dist));
        return out.size() > AwacsContactsPayload.MAX ? out.subList(0, AwacsContactsPayload.MAX) : out;
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    public static void blastAt(ServerLevel sl, Vec3 worldPos, double radius, float power) {
        if (!AirGate.on() || sl == null || worldPos == null) return;
        Set<BlockPos> set = LIVE.get(sl.dimension());
        if (set == null || set.isEmpty()) return;
        JetDamage.blast(sl, worldPos, radius, power);
        double r2 = (radius + 4.5) * (radius + 4.5);
        for (BlockPos p : set) {
            if (!sl.isLoaded(p)) continue;
            Vec3 wp = SableBridge.worldPos(sl, p);
            double d2 = wp.distanceToSqr(worldPos);
            if (d2 > r2) continue;
            if (sl.getBlockEntity(p) instanceof ModWingBlockEntity mw && !JetDamage.framed(sl, mw.ship)) {
                double falloff = Math.max(0.15, 1.0 - Math.sqrt(d2) / Math.max(1.0, radius + 4.5));
                int dmg = Math.max(8, (int) Math.round(power * 9.0 * falloff));
                mw.applyDamage(sl, dmg);
            }
        }
    }

    private static List<ModWingBlockEntity> airframe(ServerLevel sl, UUID ship) {
        List<ModWingBlockEntity> out = new ArrayList<>();
        Set<BlockPos> set = !AirGate.on() || sl == null || ship == null ? null : LIVE.get(sl.dimension());
        if (set != null) for (BlockPos p : set)
            if (sl.isLoaded(p) && sl.getBlockEntity(p) instanceof ModWingBlockEntity mw && mw.hp > 0 && ship.equals(mw.ship)) out.add(mw);
        return out;
    }

    static boolean hasAirframe(ServerLevel sl, UUID ship) { return !airframe(sl, ship).isEmpty(); }

    static void gunBurst(ServerLevel sl, UUID ship, int hits) { gunBurst(sl, ship, hits, Balance.MODJET_ROUND_DAMAGE); }

    static void gunBurst(ServerLevel sl, UUID ship, int hits, float dmg) {
        for (int i = 0; i < hits; i++) {
            List<ModWingBlockEntity> parts = airframe(sl, ship);
            if (parts.isEmpty()) return;
            ModWingBlockEntity mw = parts.get(sl.random.nextInt(parts.size()));
            Vec3 w = SableBridge.worldPos(sl, mw.getBlockPos());
            farParticles(sl, WmdParticles.VACUUM_SPARK.get(), w, 5, 0.5, 0.2);
            mw.applyDamage(sl, Math.round(dmg));
        }
    }

    static ModWingBlockEntity struck(ServerLevel sl, UUID ship, BlockPos cell) {
        if (!AirGate.on() || sl == null || ship == null || cell == null) return null;
        BlockState st = sl.getBlockState(cell);
        if (!(st.getBlock() instanceof MachineBlock) && !st.is(Wmd.MACHINE_PART.get())) return null;
        List<SplitDebris> falling = SPLIT_DEBRIS.get(sl.dimension());
        if (falling != null) for (SplitDebris d : falling) if (d.id.equals(ship)) return null;
        BlockPos c = cell;
        if (sl.getBlockEntity(cell) instanceof MachinePartBlockEntity part && part.validController(sl) != null) c = part.validController(sl);
        if (sl.getBlockEntity(c) instanceof ModWingBlockEntity own && own.hp > 0 && ship.equals(own.ship)) return own;
        Set<BlockPos> set = LIVE.get(sl.dimension());
        if (set == null) return null;
        ModWingBlockEntity best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : set) {
            if (!sl.isLoaded(p) || !(sl.getBlockEntity(p) instanceof ModWingBlockEntity mw) || mw.hp <= 0 || !ship.equals(mw.ship)) continue;
            double d = p.distSqr(cell);
            if (d < bd) { bd = d; best = mw; }
        }
        return best;
    }

    static double thrustShare(ServerLevel sl, UUID ship) {
        Set<BlockPos> set = sl == null || ship == null ? null : LIVE.get(sl.dimension());
        if (set == null) return 1.0;
        for (BlockPos p : set) {
            if (!sl.isLoaded(p) || !(sl.getBlockEntity(p) instanceof ModWingBlockEntity mw) || !ship.equals(mw.ship)) continue;
            if (mw.kind.tail || mw.kind == ModWingBlock.Kind.B2_REAR) return Balance.MODJET_TUNE.getOrDefault(mw.kind.id, Balance.JetTune.NONE).thrust();
        }
        return 1.0;
    }

    private static void farParticles(ServerLevel sl, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
        double r2 = Balance.MODJET_FX_RANGE * Balance.MODJET_FX_RANGE;
        for (net.minecraft.server.level.ServerPlayer sp : sl.players())
            if (sp.position().distanceToSqr(at) <= r2) sl.sendParticles(sp, type, true, at.x, at.y, at.z, count, spread, spread * 0.7, spread, speed);
    }

    public void applyDamage(ServerLevel sl, int amount) {
        if (amount <= 0 || hp <= 0) return;
        int prevStage = stage();
        hp = Math.max(0, hp - amount);
        int nextStage = stage();
        if (nextStage != prevStage) {
            Vec3 wp = SableBridge.worldPos(sl, worldPosition);
            if (nextStage == 1) {
                sl.playSound(null, wp.x, wp.y, wp.z, WmdSounds.MODJET_HULL_DAMAGE.get(), SoundSource.BLOCKS, Balance.SND_MECH, 0.9F + sl.random.nextFloat() * 0.15F);
                sl.sendParticles(WmdParticles.VACUUM_SPARK.get(), wp.x + 0.5, wp.y + 0.5, wp.z + 0.5, 14, 0.5, 0.4, 0.5, 0.22);
                sl.sendParticles(WmdParticles.JET_SMOKE.get(), wp.x + 0.5, wp.y + 0.5, wp.z + 0.5, 3, 0.3, 0.2, 0.3, 0.04);
            } else if (nextStage == 2) {
                sl.playSound(null, wp.x, wp.y, wp.z, WmdSounds.MODJET_SHEAR_TEAR.get(), SoundSource.BLOCKS, Balance.SND_RELEASE, 0.85F + sl.random.nextFloat() * 0.15F);
                triggerShearFx(sl, wp);
                pilotCaution(sl, SableBridge.shipIdAt(sl, worldPosition));
                boolean isMid = kind == ModWingBlock.Kind.BAY_MID || kind == ModWingBlock.Kind.VTOL_MID
                        || kind == ModWingBlock.Kind.MID_AWACS || kind == ModWingBlock.Kind.MID_SHIELD
                        || kind == ModWingBlock.Kind.BELLY_HULL || kind == ModWingBlock.Kind.SPINE_DORSAL || kind == ModWingBlock.Kind.B2_REAR || kind == ModWingBlock.Kind.SYSTEMS;
                UUID sid = SableBridge.shipIdAt(sl, worldPosition);
                setBurning(sl, sid);
                if (isMid && sid != null) queueBreakupCascade(sl, sid, wp);
                if (sid != null) destroyModules(sl, sid);
                if (splitAsSableEntity(sl, sid, wp)) return;
                spawnShearedDebris(sl);
            }
        }
        sync();
    }

    private void triggerShearFx(ServerLevel sl, Vec3 wp) {
        AirFxPayload.send(sl, wp, Balance.MODJET_FX_RANGE,
                new AirFxPayload(AirFxPayload.CRASH, null, wp, new Vec3(0.0, 0.6, 0.0), new Vec3(2.4, 0.0, 0.0), 22.0F));
        JetFx.burst(sl, wp, 2.0 + 2.0 * 0.8);
        farParticles(sl, WmdParticles.VACUUM_SPARK.get(), wp, 26, 0.6, 0.32);
        farParticles(sl, WmdParticles.ROCKET_FLAME.get(), wp, 18, 0.5, 0.16);
        farParticles(sl, WmdParticles.JET_SMOKE.get(), wp, 6, 0.5, 0.05);
    }

    static void pilotCaution(ServerLevel sl, java.util.UUID ship) {
        if (ship == null) return;
        for (net.minecraft.server.level.ServerPlayer sp : sl.players())
            if (sp.getVehicle() instanceof CockpitSeatEntity seat && ship.equals(SableBridge.shipUnder(seat)))
                sp.playNotifySound(WmdSounds.MODJET_PILOT_CAUTION.get(), SoundSource.PLAYERS, Balance.SND_ALARM, 1.0F);
    }

    private void queueBreakupCascade(ServerLevel sl, UUID sid, Vec3 wp) {
        AirFxPayload.send(sl, wp, Balance.MODJET_FX_RANGE,
                new AirFxPayload(AirFxPayload.FUEL_FIRE, null, wp, new Vec3(0.0, 1.0, 0.0), new Vec3(4.5, 4000.0, 0.0), 32.0F));
        sl.playSound(null, wp.x, wp.y, wp.z, WmdSounds.MODJET_BREAKUP.get(), SoundSource.BLOCKS, Balance.SND_RELEASE, 0.85F);
        JetFx.burst(sl, wp, 2.0 + 2.0 * 2.0);
        farParticles(sl, WmdParticles.ROCKET_FLAME.get(), wp, 80, 2.2, 0.3);
        farParticles(sl, WmdParticles.TRAIL_SMOKE.get(), wp, 50, 2.8, 0.08);
        Set<BlockPos> all = LIVE.get(sl.dimension());
        if (all == null) return;
        List<CascadeTask> q = CASCADES.computeIfAbsent(sl.dimension(), k -> new ArrayList<>());
        long t = sl.getGameTime() + Balance.MODJET_CASCADE_STEP;
        for (BlockPos p : all) {
            if (p.equals(worldPosition) || !sl.isLoaded(p)) continue;
            if (q.stream().anyMatch(c -> c.pos().equals(p))) continue;
            if (sl.getBlockEntity(p) instanceof ModWingBlockEntity mw && sid.equals(mw.ship) && mw.hp > 0) {
                q.add(new CascadeTask(p, t));
                t += Balance.MODJET_CASCADE_STEP;
            }
        }
        WRECKS.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>()).merge(sid, t + Balance.MODJET_CASCADE_STEP, Math::max);
    }

    private boolean splitAsSableEntity(ServerLevel sl, UUID sid, Vec3 wp) {
        if (!AirGate.on() || sid == null || !SableBridge.active()) return false;
        BlockState st = getBlockState();
        if (!(st.getBlock() instanceof ModWingBlock mwb)) return false;
        Direction f = st.getValue(MachineBlock.FACING), m = Machines.mount(st);
        boolean mirror = kind.mirrorable && st.hasProperty(WingParts.MIRROR) && st.getValue(WingParts.MIRROR);
        List<BlockPos> cells = new ArrayList<>();
        cells.add(worldPosition);
        for (BlockPos rel : mwb.footprint()) {
            BlockPos bp = Machines.toWorld(worldPosition, f, m, mirror ? -rel.getX() : rel.getX(), rel.getY(), rel.getZ());
            if (!bp.equals(worldPosition) && sl.getBlockState(bp).is(Wmd.MACHINE_PART.get())) cells.add(bp);
        }

        hp = 1;
        sync();
        double sign = mirror ? -1.0 : 1.0;
        double k = Balance.MODJET_SHEAR_KICK, tb = Balance.MODJET_SHEAR_TUMBLE;
        Vec3 kick = new Vec3(
                (sl.random.nextDouble() - 0.5) * k + (kind.isWing() ? sign * k * 0.75 : 0.0),
                k * (0.25 + sl.random.nextDouble() * 0.35),
                (sl.random.nextDouble() - 0.5) * k);
        Vec3 tumble = new Vec3(
                (sl.random.nextDouble() - 0.5) * tb,
                (sl.random.nextDouble() - 0.5) * tb,
                sign * tb * (0.6 + sl.random.nextDouble() * 0.6));
        long until = sl.getGameTime() + Balance.MODJET_DEBRIS_TICKS;
        UUID debrisId = SableBridge.debrisSplitFromShip(sl, sid, worldPosition, cells, kick, tumble, until);
        if (debrisId == null) {
            hp = 0;
            return false;
        }
        AirPicture.markWreck(debrisId);
        Debris.keepFalling(debrisId, until);
        SPLIT_DEBRIS.computeIfAbsent(sl.dimension(), kk -> new ArrayList<>()).add(new SplitDebris(debrisId, until, wp));
        return true;
    }

    private void spawnShearedDebris(ServerLevel sl) {
        Vec3 wp = SableBridge.worldPos(sl, worldPosition);
        UUID sid = SableBridge.shipIdAt(sl, worldPosition);
        SableBridge.ShipInfo si = sid == null ? null : SableBridge.shipInfo(sl, sid);
        Vec3 vel = si != null ? ShipDefence.velocity(sl, si) : Vec3.ZERO;
        boolean mirror = kind.mirrorable && getBlockState().hasProperty(WingParts.MIRROR) && getBlockState().getValue(WingParts.MIRROR);
        DetachedAirframeEntity debris = new DetachedAirframeEntity(AirBlocks.DETACHED_AIRFRAME.get(), sl);
        debris.setPos(wp.x, wp.y + 0.5, wp.z);
        debris.setDeltaMovement(vel.add((sl.random.nextDouble() - 0.5) * 0.25, 0.15, (sl.random.nextDouble() - 0.5) * 0.25));
        debris.configure(kind.id, mirror, paint().primary(), paint().accent(), paint().trim());
        sl.addFreshEntity(debris);
    }

    @Override
    protected boolean work() {
        if (!(level instanceof ServerLevel sl) || !AirGate.on()) return false;
        LIVE.computeIfAbsent(sl.dimension(), k -> ConcurrentHashMap.newKeySet()).add(worldPosition.immutable());
        long now = sl.getGameTime();
        if (ship == null || (now + (worldPosition.asLong() & 15L)) % 20 == 0) ship = SableBridge.shipIdAt(sl, worldPosition);
        int st = stage();
        float liftFactor = st == 0 ? 1.0F : st == 1 ? 0.65F : 0.0F;

        float[] zones = st >= 2 ? null : JetDamage.authority(sl, ship, worldPosition, kind.tail, kind == ModWingBlock.Kind.CANARD);
        if (zones != null) liftFactor = zones[0];
        float targetAil = 0.0F, targetFlap = 0.0F, targetRoll = 0.0F, targetElev = 0.0F, targetDrag = 0.0F;
        if (st < 2 && ship != null) {
            ShipControl.Order o = ShipControl.newest(sl, ship);
            if (o != null) {
                if (kind.tail) {
                    targetFlap = Mth.clamp(o.planes(), -1.0F, 1.0F) * 22.0F;
                    targetAil = Mth.clamp(o.rudder(), -1.0F, 1.0F) * 16.0F;
                } else if (kind == ModWingBlock.Kind.B2_REAR) {
                    targetAil = Mth.clamp(o.rudder(), -1.0F, 1.0F) * 16.0F;
                } else if (kind == ModWingBlock.Kind.B2_WING) {
                    float side = getBlockState().hasProperty(WingParts.MIRROR) && getBlockState().getValue(WingParts.MIRROR) ? -1.0F : 1.0F;
                    float pitch = Mth.clamp(o.planes(), -1.0F, 1.0F), roll = Mth.clamp(o.roll(), -1.0F, 1.0F) * side;
                    float max = Balance.MODJET_ELEVON_MAX;
                    targetFlap = Mth.clamp(18.0F * pitch - 8.0F * roll, -max, max);
                    targetAil = Mth.clamp(12.0F * pitch - 22.0F * roll, -max, max);
                    targetRoll = -roll * 22.0F;
                    targetElev = pitch * 24.0F;
                    targetDrag = Mth.clamp(o.rudder() * side, 0.0F, 1.0F);
                } else if (kind == ModWingBlock.Kind.CANARD) {
                    targetFlap = targetAil = Mth.clamp(-o.planes(), -1.0F, 1.0F) * 14.0F;
                } else if (kind.isWing()) {
                    boolean mirror = getBlockState().hasProperty(WingParts.MIRROR) && getBlockState().getValue(WingParts.MIRROR);
                    float side = mirror ? -1.0F : 1.0F;
                    targetAil = Mth.clamp(-o.roll() * side, -1.0F, 1.0F) * 22.0F;
                    targetFlap = Mth.clamp(-o.planes(), -1.0F, 1.0F) * 16.0F;
                }
            }
        }
        float prevA = aileronDeg, prevF = flapDeg, prevS = sweepDeg;
        aileronDeg += Mth.clamp(targetAil * kind.agility - aileronDeg, -4.0F, 4.0F);
        flapDeg += Mth.clamp(targetFlap * kind.agility - flapDeg, -3.5F, 3.5F);
        float prevD = dragOpen;
        if (kind == ModWingBlock.Kind.B2_WING) {
            rollDeg += Mth.clamp(targetRoll * kind.agility - rollDeg, -4.0F, 4.0F);
            elevDeg += Mth.clamp(targetElev * kind.agility - elevDeg, -3.5F, 3.5F);
            dragOpen += Mth.clamp(targetDrag - dragOpen, -0.1F, 0.1F);
        }
        if (kind == ModWingBlock.Kind.SWING || kind == ModWingBlock.Kind.WING_F14) {
            double spd = 0.0;
            if (ship != null) {
                SableBridge.ShipInfo si = SableBridge.shipInfo(sl, ship);
                if (si != null) spd = ShipDefence.perSecond(sl, si).length();
            }
            float targetSweep = st < 2 ? Mth.clamp((float) ((spd - 15.0) / 35.0), 0.0F, 1.0F) * 32.0F : 0.0F;
            sweepDeg += Mth.clamp(targetSweep - sweepDeg, -1.5F, 1.5F);

            liftFactor *= (1.15F - 0.30F * (sweepDeg / 32.0F));
        } else if (kind == ModWingBlock.Kind.CARRIER_WING || kind == ModWingBlock.Kind.WING_FA18) {
            double spd = 0.0;
            if (ship != null) {
                SableBridge.ShipInfo si = SableBridge.shipInfo(sl, ship);
                if (si != null) spd = ShipDefence.perSecond(sl, si).length();
            }

            boolean parked = ship == null || (spd < 3.0 && LandingGearBlockEntity.onWheels(sl, ship));
            float targetFold = st < 2 && parked ? AirframeType.FOLD_DEG : 0.0F;
            sweepDeg += Mth.clamp(targetFold - sweepDeg, -4.0F, 4.0F);
        }
        if (kind == ModWingBlock.Kind.MID_AWACS && st < 2 && ship != null) {
            AWACS_SHIPS.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>()).put(ship, now);
        }
        float dragMult = kind.drag;
        if (kind == ModWingBlock.Kind.SWING || kind == ModWingBlock.Kind.WING_F14) dragMult *= (1.15F - 0.35F * (sweepDeg / 32.0F));
        boolean rear = kind == ModWingBlock.Kind.B2_REAR, flying = kind == ModWingBlock.Kind.B2_WING;

        float plateTilt = kind.tail ? flapDeg : flying ? rollDeg : rear ? 0.0F : aileronDeg;
        if (zones != null) plateTilt *= zones[1];

        float pulled = !kind.isWing() || st >= 2 ? 0.0F : (flying ? -elevDeg / (24.0F * kind.agility) : flapDeg / (16.0F * kind.agility));
        float hard = Mth.clamp((pulled - Balance.MODJET_PULL_FROM) / (1.0F - Balance.MODJET_PULL_FROM), 0.0F, 1.0F);
        ModWingBlock.FLIGHT.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>())
                .put(worldPosition.asLong(), new float[] { liftFactor, plateTilt, dragMult,
                        (kind.tail || rear ? aileronDeg : 0.0F) * (zones == null ? 1.0F : zones[2]), flying ? elevDeg : 0.0F, flying ? dragOpen : 0.0F, hard });
        if (now % 2 == 0 && (Math.abs(aileronDeg - sentAil) > 0.35F || Math.abs(flapDeg - sentFlap) > 0.35F || Math.abs(sweepDeg - sentSweep) > 0.35F || Math.abs(dragOpen - sentDrag) > 0.01F)) {
            sentAil = aileronDeg; sentFlap = flapDeg; sentSweep = sweepDeg; sentDrag = dragOpen;
            sl.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
        return false;
    }

    static void clientTickWing(Level lv, BlockPos pos, BlockState state, ModWingBlockEntity be) {
        ProcessUnitBlockEntity.clientTick(lv, pos, state, be);
        be.clientEffects(lv);
    }

    @Override
    protected void clientEffects(Level lv) {
        cPrevAil = cAileron;
        cPrevFlap = cFlap;
        cPrevSweep = cSweep;
        cPrevDrag = cDrag;
        cDrag = Mth.approach(cDrag, tDrag, 0.1F);
        cAileron = Mth.approach(cAileron, tAileron, 4.0F);
        cFlap = Mth.approach(cFlap, tFlap, 3.5F);
        cSweep = Mth.approach(cSweep, tSweep, 4.0F);
        int st = stage();
        if (st > 0 && lv != null) {
            Vec3 wp = SableBridge.worldPos(lv, worldPosition);
            long gt = lv.getGameTime();
            if (st == 1) {

                damageSmoke(lv, wp, gt, 3);
                if (gt % 6 == 0 && lv.random.nextFloat() < 0.55F) lv.addParticle(WmdParticles.VACUUM_SPARK.get(),
                        wp.x + 0.5, wp.y + 0.7, wp.z + 0.5,
                        (lv.random.nextDouble() - 0.5) * 0.22, 0.08, (lv.random.nextDouble() - 0.5) * 0.22);
            } else {

                if (gt % 2 == 0) {
                    damageSmoke(lv, wp, gt, 2);
                    lv.addParticle(WmdParticles.ROCKET_FLAME.get(), wp.x + 0.5, wp.y + 0.6, wp.z + 0.5,
                            (lv.random.nextDouble() - 0.5) * 0.08, 0.04, (lv.random.nextDouble() - 0.5) * 0.08);
                    if (lv.random.nextFloat() < 0.35F) lv.addParticle(WmdParticles.ROCKET_FLAME.get(),
                            wp.x + 0.5, wp.y + 0.65, wp.z + 0.5, 0.0, 0.03, 0.0);
                }
                float flicker = 0.85F + 0.30F * Mth.sin((gt + (worldPosition.asLong() & 31)) * 0.7F);
                VeilBridge.glow(0x5D00_0000_0000_0000L ^ worldPosition.asLong(), wp.x + 0.5, wp.y + 0.7, wp.z + 0.5,
                        1.0F, 0.42F, 0.10F, 11.0F * flicker, 1.35F * flicker, 4L);
            }
        }
    }

    private Vec3 cSmokeAt;

    private void damageSmoke(Level lv, Vec3 wp, long gt, int rest) {
        Vec3 here = wp.add(0.5, 0.6, 0.5), last = cSmokeAt;
        cSmokeAt = here;
        Vec3 move = last == null ? Vec3.ZERO : here.subtract(last);
        double d = move.length();
        if (d < 0.15 || d > 20.0) {
            if (gt % (rest * 2L) == 0) lv.addParticle(WmdParticles.JET_SMOKE.get(), here.x, here.y + 0.2, here.z, 0.0, 0.03, 0.0);
            return;
        }
        Vec3 back = move.scale(-1.0 / d);
        int n = Mth.clamp((int) Math.ceil(d), 1, 6);
        for (int i = 0; i < n; i++) {
            Vec3 p = here.add(back.scale(Balance.JET_SMOKE_LAG + d * i / n));
            lv.addAlwaysVisibleParticle(WmdParticles.JET_SMOKE.get(), true, p.x, p.y, p.z, 0.0, 0.005, 0.0);
        }
    }

    static float tailCant(ModWingBlock.Kind k) { return k == ModWingBlock.Kind.TAIL_V ? 46.0F : k == ModWingBlock.Kind.TAIL_TWIN ? 21.6F : 0.0F; }

    @Override
    public void ccAnimate(CcBones model, double t, float pt) {
        int st = shownStage();
        float ail = Mth.lerp(pt, cPrevAil, cAileron);
        float flp = Mth.lerp(pt, cPrevFlap, cFlap);
        if (kind == ModWingBlock.Kind.TAIL_NIGHTHAWK) {
            hinge(model, "aileron", -0.4503F, 0.5366F, 0.7136F, Mth.clamp(ail - flp, -26.0F, 26.0F));
            hinge(model, "aileron_r", 0.4503F, 0.5366F, 0.7136F, Mth.clamp(ail + flp, -26.0F, 26.0F));
        } else if (kind == ModWingBlock.Kind.WING_F22) {
            hinge(model, "flap", 0.9630F, 0.0F, -0.2696F, flp);
            hinge(model, "aileron", 0.9630F, 0.0F, -0.2696F, ail);
        } else if (kind == ModWingBlock.Kind.WING_F35) {
            hinge(model, "flap", 0.9713F, 0.0F, -0.2380F, flp);
            hinge(model, "aileron", 0.9713F, 0.0F, -0.2380F, ail);
        } else if (kind == ModWingBlock.Kind.WING_FA18) {
            hinge(model, "flap", 0.9961F, 0.0F, -0.0877F, flp);
            hinge(model, "aileron", 0.9961F, 0.0F, -0.0877F, ail);
        } else if (kind == ModWingBlock.Kind.WING_F14) {
            float sw = Mth.lerp(pt, cPrevSweep, cSweep);
            model.getBone("wing_pivot").ifPresent(b -> b.setRotY((float) Math.toRadians(-sw)));
            hinge(model, "flap", 0.9950F, 0.0F, -0.0995F, flp);
            hinge(model, "aileron", 0.9950F, 0.0F, -0.0995F, ail);
        } else if (kind == ModWingBlock.Kind.WING_SU34) {
            hinge(model, "flap", 0.9992F, 0.0F, 0.0400F, flp);
            hinge(model, "aileron", 0.9992F, 0.0F, 0.0400F, ail);
        } else if (kind == ModWingBlock.Kind.WING_E3) {
            hinge(model, "flap", 0.9630F, 0.0F, 0.2696F, flp);
            hinge(model, "aileron", 0.9630F, 0.0F, 0.2696F, ail);
        } else if (kind == ModWingBlock.Kind.TAIL_F22) {
            hinge(model, "aileron", -0.4188F, 0.8911F, 0.1751F, ail);
            hinge(model, "aileron_r", 0.4188F, 0.8911F, 0.1751F, ail);
            model.getBone("flap").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
            model.getBone("flap_r").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
        } else if (kind == ModWingBlock.Kind.TAIL_F35) {
            hinge(model, "aileron", -0.4126F, 0.8848F, 0.2158F, ail);
            hinge(model, "aileron_r", 0.4126F, 0.8848F, 0.2158F, ail);
            model.getBone("flap").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
            model.getBone("flap_r").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
        } else if (kind == ModWingBlock.Kind.TAIL_FA18) {
            hinge(model, "aileron", -0.3372F, 0.9265F, 0.1684F, ail);
            hinge(model, "aileron_r", 0.3372F, 0.9265F, 0.1684F, ail);
            model.getBone("flap").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
            model.getBone("flap_r").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
        } else if (kind == ModWingBlock.Kind.TAIL_F14 || kind == ModWingBlock.Kind.TAIL_SU34 || kind == ModWingBlock.Kind.TAIL_A10) {
            model.getBone("aileron").ifPresent(b -> b.setRotY((float) Math.toRadians(ail)));
            model.getBone("aileron_r").ifPresent(b -> b.setRotY((float) Math.toRadians(ail)));
            model.getBone("flap").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
            model.getBone("flap_r").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
        } else if (kind == ModWingBlock.Kind.NIGHTHAWK_WING) {
            hinge(model, "flap", 0.7761F, 0.0F, 0.6306F, flp);
            hinge(model, "aileron", 0.7761F, 0.0F, 0.6306F, ail);
        } else if (kind == ModWingBlock.Kind.B2_WING) {
            hinge(model, "flap", 0.8178F, 0.0072F, -0.5755F, flp);
            hinge(model, "aileron", 0.8177F, -0.0139F, 0.5754F, ail);
            final float open = Mth.lerp(pt, cPrevDrag, cDrag) * Balance.MODJET_DRAG_RUDDER_DEG;
            hinge(model, "drag_up", 0.8194F, 0.0125F, -0.5731F, -open);
            hinge(model, "drag_dn", 0.8194F, 0.0125F, -0.5731F, open);
            model.getBone("drag_up").ifPresent(b -> b.setHidden(st == 2));
            model.getBone("drag_dn").ifPresent(b -> b.setHidden(st == 2));
        } else if (kind.tail) {

            final float cant = (float) Math.toRadians(tailCant(kind)), sn = Mth.sin(cant), cs = Mth.cos(cant);
            final float pitch = kind == ModWingBlock.Kind.TAIL_V ? flp : 0.0F;
            final float l = Mth.clamp(ail - pitch, -26.0F, 26.0F), r = Mth.clamp(ail + pitch, -26.0F, 26.0F);
            model.getBone("aileron").ifPresent(b -> { b.setRotX((float) Math.toRadians(-sn * l)); b.setRotY((float) Math.toRadians(cs * l)); });
            model.getBone("aileron_r").ifPresent(b -> { b.setRotX((float) Math.toRadians(sn * r)); b.setRotY((float) Math.toRadians(cs * r)); });
            model.getBone("flap").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
        } else if (kind.isWing() || kind == ModWingBlock.Kind.CANARD) {
            model.getBone("aileron").ifPresent(b -> b.setRotX((float) Math.toRadians(ail)));
            model.getBone("flap").ifPresent(b -> b.setRotX((float) Math.toRadians(flp)));
            if (kind == ModWingBlock.Kind.SWING) {
                float sw = Mth.lerp(pt, cPrevSweep, cSweep);
                model.getBone("wing_pivot").ifPresent(b -> b.setRotY((float) Math.toRadians(-sw)));
            } else if (kind == ModWingBlock.Kind.CARRIER_WING) {
                float fld = Mth.lerp(pt, cPrevSweep, cSweep);
                model.getBone("wing_fold").ifPresent(b -> b.setRotZ((float) Math.toRadians(fld)));
            }
        } else if (kind == ModWingBlock.Kind.MID_AWACS) {
            model.getBone("awacs_dome").ifPresent(b -> {
                b.setHidden(st == 2);
                if (st < 2) b.setRotY((float) (t * 0.9));
            });
        }

        model.getBone("ribs_inner").ifPresent(b -> b.setHidden(st != 1));
        model.getBone("stub_jagged").ifPresent(b -> b.setHidden(st != 2));
        model.getBone("skin_outer_top").ifPresent(b -> b.setHidden(st >= 1));
        final boolean sheared = st == 2;
        model.getBone("skin_outer").ifPresent(b -> b.setHidden(sheared));
        model.getBone("lead_outer").ifPresent(b -> b.setHidden(sheared));
        model.getBone("tip").ifPresent(b -> b.setHidden(sheared));
        final boolean strobeOff = sheared || (kind.tail && ((long) t) % 24L >= 6L);
        model.getBone("nav_glow").ifPresent(b -> b.setHidden(strobeOff));
        if (!kind.tail || kind == ModWingBlock.Kind.TAIL_SINGLE) {
            model.getBone("aileron").ifPresent(b -> b.setHidden(sheared));
        }
        model.getBone("aileron_r").ifPresent(b -> b.setHidden(sheared));
        model.getBone("flap_r").ifPresent(b -> b.setHidden(sheared));
        conformal(model, pt);
    }

    float aileronShown(float pt) { return Mth.lerp(pt, cPrevAil, cAileron); }

    float dragShown(float pt) { return Mth.lerp(pt, cPrevDrag, cDrag); }
    float flapShown(float pt) { return Mth.lerp(pt, cPrevFlap, cFlap); }

    float foldShown(float pt) { return Mth.lerp(pt, cPrevSweep, cSweep); }

    static void hinge(CcBones model, String bone, float ax, float ay, float az, float deg) {
        org.joml.Vector3f e = new org.joml.Quaternionf().fromAxisAngleRad(ax, ay, az, (float) Math.toRadians(deg)).getEulerAnglesZYX(new org.joml.Vector3f());
        model.getBone(bone).ifPresent(b -> { b.setRotX(e.x); b.setRotY(e.y); b.setRotZ(e.z); });
    }

    private <T extends BlockEntity> T module(Class<?> blockType, Class<T> beType) {
        if (level == null) return null;
        Direction f = getBlockState().getValue(MachineBlock.FACING), m = Machines.mount(getBlockState());
        for (BlockPos l : ModWingBlock.conformalCells(kind, blockType)) {
            BlockEntity be = level.getBlockEntity(Machines.toWorld(worldPosition, f, m, l.getX(), l.getY(), l.getZ()));
            if (beType.isInstance(be)) return beType.cast(be);
        }
        return null;
    }

    BlockEntity pocket(Class<?> blockType, BlockPos local) {
        if (level == null) return null;
        BlockPos p = Machines.toWorld(worldPosition, getBlockState().getValue(MachineBlock.FACING), Machines.mount(getBlockState()), local.getX(), local.getY(), local.getZ());
        return blockType.isInstance(level.getBlockState(p).getBlock()) ? level.getBlockEntity(p) : null;
    }

    @Override public net.neoforged.neoforge.energy.IEnergyStorage energyPort(BlockPos partPos, Direction side) {
        if (kind.coreCell() == null || side != Direction.DOWN) return null;
        return pocket(PowerCoreBlock.class, kind.coreCell()) instanceof PowerCoreBlockEntity c ? c.energyPort(c.getBlockPos(), c.servicePort(Direction.SOUTH)) : null;
    }

    @Override public net.neoforged.neoforge.fluids.capability.IFluidHandler fluidPort(BlockPos partPos, Direction side) {
        if (kind.coreCell() == null || side != Direction.DOWN) return null;
        return pocket(PowerCoreBlock.class, kind.coreCell()) instanceof PowerCoreBlockEntity c ? c.fluidPort(c.getBlockPos(), c.servicePort(Direction.WEST)) : null;
    }

    private void conformal(CcBones model, float pt) {
        if (kind.tail) {
            AirBrakeBlockEntity brake = module(AirBrakeBlock.class, AirBrakeBlockEntity.class);
            DragChuteBlockEntity chute = module(DragChuteBlock.class, DragChuteBlockEntity.class);
            final boolean hasBrake = brake != null, packed = chute != null && chute.chuteState() == DragChuteBlockEntity.PACKED;
            final float open = hasBrake ? brake.openShown() : 0.0F;
            model.getBone("mod_airbrake").ifPresent(b -> { b.setHidden(!hasBrake); b.setRotX((float) Math.toRadians(-Balance.MODJET_BRAKE_DEG * open)); });
            model.getBone("mod_airbrake_well").ifPresent(b -> b.setHidden(!hasBrake));
            model.getBone("mod_chute").ifPresent(b -> b.setHidden(!packed));
            final boolean cmL = pocket(CountermeasureDispenserBlock.class, new BlockPos(-1, 0, 1)) != null, cmR = pocket(CountermeasureDispenserBlock.class, new BlockPos(1, 0, 1)) != null;
            model.getBone("mod_cm_l").ifPresent(b -> b.setHidden(!cmL));
            model.getBone("mod_cm_r").ifPresent(b -> b.setHidden(!cmR || stage() >= 2));

            final boolean wide = engine(0) != null && engine(0).kind() != JetEngineBlock.Kind.SINGLE;

            final boolean flat = engine(0) != null && engine(0).kind() == JetEngineBlock.Kind.STEALTH;
            final boolean mid = fitted(0), twin = mid && wide && !flat, single = mid && !wide;
            final boolean sideL = engine(0) == null && fitted(-1), sideR = engine(0) == null && fitted(1);
            final boolean fillL = !wide && !single && !sideL && engine(-1) == null, fillR = !wide && !single && !sideR && engine(1) == null;
            model.getBone("bay_fill_l").ifPresent(b -> b.setHidden(!fillL));
            model.getBone("bay_fill_r").ifPresent(b -> b.setHidden(!fillR));
            model.getBone("fair_l").ifPresent(b -> b.setHidden(!(twin || sideL)));
            model.getBone("fair_r").ifPresent(b -> b.setHidden(!(twin || sideR)));
            model.getBone("fair_mid").ifPresent(b -> b.setHidden(!(twin || sideL || sideR)));
            model.getBone("fair_c").ifPresent(b -> b.setHidden(!single));
        } else {
            if (kind == ModWingBlock.Kind.B2_REAR) {
                final boolean bayL = pocket(WeaponsBayBlock.class, new BlockPos(-1, -1, -5)) != null, bayR = pocket(WeaponsBayBlock.class, new BlockPos(1, -1, -5)) != null;
                model.getBone("bay_cover_l").ifPresent(b -> b.setHidden(bayL));
                model.getBone("bay_cover_r").ifPresent(b -> b.setHidden(bayR));
            }
            if (kind == ModWingBlock.Kind.B2_REAR || kind.isSpine() || kind == ModWingBlock.Kind.BAY_MID || kind == ModWingBlock.Kind.VTOL_MID || kind == ModWingBlock.Kind.MID_AWACS) {
                final boolean disp = stage() < 2 && module(CountermeasureDispenserBlock.class, BlockEntity.class) != null;
                model.getBone("flap").ifPresent(b -> b.setHidden(!disp));
                model.getBone("aileron").ifPresent(b -> b.setHidden(!disp));
            }
            if (kind.coreCell() != null) {
                final boolean core = pocket(PowerCoreBlock.class, kind.coreCell()) != null;
                boolean left = false, right = false;
                for (BlockPos c : kind.tankCells())
                    if (pocket(FuelTankBlock.class, c) != null) { if (c.getX() < 0) left = true; else right = true; }
                final boolean tankL = left, tankR = right;
                model.getBone("bay_core").ifPresent(b -> b.setHidden(!core));
                model.getBone("bay_tank_l").ifPresent(b -> b.setHidden(!tankL));
                model.getBone("bay_tank_r").ifPresent(b -> b.setHidden(!tankR));
            }
            if (kind == ModWingBlock.Kind.BAY_MID) {
                final boolean bay = pocket(WeaponsBayBlock.class, new BlockPos(0, -1, -1)) != null;
                model.getBone("bay_cover").ifPresent(b -> b.setHidden(bay));
            } else if (kind == ModWingBlock.Kind.VTOL_MID) {
                final boolean hasFan = liftFan(model, pt);
                model.getBone("bay_cover").ifPresent(x -> x.setHidden(hasFan));
            } else if (kind == ModWingBlock.Kind.MID_SHIELD) {
                final boolean hasShield = shieldEmitter(model, pt);
                model.getBone("bay_cover").ifPresent(x -> x.setHidden(hasShield));
            } else if (kind == ModWingBlock.Kind.SYSTEMS) {
                final boolean bay = pocket(WeaponsBayBlock.class, new BlockPos(0, -1, -1)) != null;
                final boolean fan = liftFan(model, pt), shield = shieldEmitter(model, pt);
                model.getBone("bay_fill").ifPresent(x -> x.setHidden(bay || fan));
                model.getBone("bay_cover").ifPresent(x -> x.setHidden(bay));
                model.getBone("bay_side").ifPresent(x -> x.setHidden(!bay));
                model.getBone("bay_top").ifPresent(x -> x.setHidden(fan || shield));
                model.getBone("fan_duct").ifPresent(x -> x.setHidden(!fan));
                model.getBone("shield_well").ifPresent(x -> x.setHidden(!shield));
                final boolean tank = pocket(FuelTankBlock.class, new BlockPos(-1, -1, 2)) != null, cloak = pocket(ActiveCloakBlock.class, new BlockPos(1, -1, 2)) != null;
                model.getBone("bay_tank_l").ifPresent(x -> x.setHidden(!tank));
                model.getBone("bay_cloak").ifPresent(x -> x.setHidden(!cloak));
            }
        }
    }

    private boolean liftFan(CcBones model, float pt) {
        LiftFanBlockEntity fan = pocket(LiftFanBlock.class, new BlockPos(0, -1, 0)) instanceof LiftFanBlockEntity lf ? lf : null;
        final boolean hasFan = fan != null;
        final float open = hasFan ? Mth.clamp(fan.spoolShown() * 2.0F, 0.0F, 1.0F) : 0.0F;
        final float spin = hasFan ? fan.fanAngleShown(pt) : 0.0F;
        model.getBone("vtol_door").ifPresent(b -> { b.setHidden(!hasFan); b.setRotX((float) Math.toRadians(-56.0F * open)); });
        model.getBone("vtol_fan").ifPresent(b -> { b.setHidden(!hasFan); b.setRotY(spin); });
        model.getBone("vtol_louvre").ifPresent(b -> { b.setHidden(!hasFan); b.setRotX((float) Math.toRadians(-32.0F * open)); });
        return hasFan;
    }

    private boolean shieldEmitter(CcBones model, float pt) {
        CraftShieldBlockEntity sh = pocket(CraftShieldBlock.class, new BlockPos(0, -1, 0)) instanceof CraftShieldBlockEntity cs ? cs : null;
        final boolean hasShield = sh != null;
        final boolean up = hasShield && sh.guiStatus() == 1;
        final float open = up ? 1.0F : 0.0F;
        model.getBone("shield_petal_l").ifPresent(b -> { b.setHidden(!hasShield); b.setRotZ((float) Math.toRadians(-58.0F * open)); });
        model.getBone("shield_petal_r").ifPresent(b -> { b.setHidden(!hasShield); b.setRotZ((float) Math.toRadians(58.0F * open)); });
        model.getBone("shield_core").ifPresent(b -> { b.setHidden(!hasShield); b.setPosY(5.5F * open); });
        model.getBone("shield_ring").ifPresent(b -> { b.setHidden(!hasShield); if (up && level != null) b.setRotY((float) ((level.getGameTime() + pt) * 0.12)); });

        model.getBone("nav_glow").ifPresent(b -> b.setHidden(!up));
        return hasShield;
    }

    private boolean fitted(int x) {
        if (level == null) return false;
        Direction f = getBlockState().getValue(MachineBlock.FACING), m = Machines.mount(getBlockState());
        BlockPos p = Machines.toWorld(worldPosition, f, m, x, -1, -1);
        return level.getBlockEntity(p) instanceof JetEngineBlockEntity je && ModWingBlock.fittedEngine(level, p, level.getBlockState(p), je.meshName());
    }

    private JetEngineBlock engine(int x) {
        if (level == null) return null;
        Direction f = getBlockState().getValue(MachineBlock.FACING), m = Machines.mount(getBlockState());
        return level.getBlockState(Machines.toWorld(worldPosition, f, m, x, -1, -1)).getBlock() instanceof JetEngineBlock je ? je : null;
    }

    @Override protected List<FluidTank> tanks() { return List.of(); }
    @Override protected List<Fluid> tankFluids() { return List.of(); }
    @Override protected List<String> labelKeys() { return List.of(); }
    @Override protected int rateMbPerTick() { return 0; }
    @Override protected SoundEvent runSound() { return null; }
    @Override protected float soundVolume() { return 0.0F; }
    @Override protected BlockPos soundLocal() { return BlockPos.ZERO; }
    @Override protected String detail() { return "HP " + hp + "/" + kind.maxHp + " (stage " + stage() + ")"; }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        tag.putInt("mwHp", hp);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        int h = tag.contains("mwHp") ? Mth.clamp(tag.getInt("mwHp"), 0, kind.maxHp) : kind.maxHp;
        cHp = h;
        if (tag.contains("mwAil")) tAileron = tag.getFloat("mwAil");
        if (tag.contains("mwFlap")) tFlap = tag.getFloat("mwFlap");
        if (tag.contains("mwSweep")) tSweep = tag.getFloat("mwSweep");
        if (tag.contains("mwDrag")) tDrag = tag.getFloat("mwDrag");
        if (!cSeen) { cSeen = true; cAileron = cPrevAil = tAileron; cFlap = cPrevFlap = tFlap; cSweep = cPrevSweep = tSweep; cDrag = cPrevDrag = tDrag; }
        if (level == null || !level.isClientSide) hp = h;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = super.getUpdateTag(r);
        t.putInt("mwHp", hp);
        t.putFloat("mwAil", aileronDeg);
        t.putFloat("mwFlap", flapDeg);
        if (kind == ModWingBlock.Kind.SWING || kind == ModWingBlock.Kind.WING_F14 || kind == ModWingBlock.Kind.CARRIER_WING || kind == ModWingBlock.Kind.WING_FA18) t.putFloat("mwSweep", sweepDeg);
        if (kind == ModWingBlock.Kind.B2_WING) t.putFloat("mwDrag", dragOpen);
        return t;
    }
}
