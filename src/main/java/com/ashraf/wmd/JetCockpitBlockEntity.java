package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.network.PacketDistributor;

public class JetCockpitBlockEntity extends ProcessUnitBlockEntity implements CcAnimated, CopycatHull.Owner, LoadoutHolder {

    private CompoundTag loadout = new CompoundTag();

    final Autopilot ap = new Autopilot();

    public static final int B_TAKE = 1 << 20;

    public static final int B_REVERSE = 1 << 22;

    public static final int B_CLOAK = 1 << 23;

    public static final int B_SHIELD = 1 << 24;

    public static final int B_EXTINGUISH = 1 << 26;

    public static final int B_PODVIEW = 1 << 28, B_PODORBIT = 1 << 29;
    private boolean podView, podArmed, podHeld, podOrbiting;
    private long podKeysAt = Long.MIN_VALUE / 2;
    @Override public CompoundTag loadoutTag() { return loadout; }
    @Override public void setLoadoutTag(CompoundTag t) { loadout = t == null ? new CompoundTag() : t; setChanged(); }

    public static final int AX_PITCH = 0, AX_ROLL = 1, AX_YAW = 2, AX_THROTTLE = 3;
    public static final int TINT_SMOKE = 0, TINT_CLEAR = 1, TINT_GOLD = 2;

    public static final int B_FIRE = 1, B_FLARES = 2, B_RADAR = 4, B_LOCK = 8, B_EJECT = 16, B_LEAVE = 32, B_JAM = 64, B_CHECK = 128,
            B_GEAR = 256, B_DESIG = 512, B_AGMMODE = 1024, B_HOVER = 2048, B_CHUTE = 4096, B_HOOK = 8192, B_HOOK_REL = 16384, B_REFUEL = 32768, B_JETTISON = 65536, B_STORES = 131072, B_RAMP = 262144, B_RAMP_DROP = 524288, B_TAILHOOK = 1 << 25, B_SLEW = 2097152, B_PICKLE = 1 << 27;

    static final double SEAT_X = 0.0, SEAT_Y = 6.2 / 16.0, SEAT_Z0 = 5.4 / 16.0, SEAT_DZ = 2.0;
    static final float STICK_DEG = 12.0F, THROTTLE_PX = 6.0F, AB_PX = 7.2F, CANOPY_DEG = 34.0F;

    static final double FDK_SEAT_X = 1.0, FDK_SEAT_Y = 9.4 / 16.0, FDK_SEAT_Z = 7.6 / 16.0;

    static final double MOD_SEAT_Y = 19.0 / 16.0, MOD_SEAT_Z = 12.0 / 16.0, MOD_STAND_X = 2.2, MOD_CANOPY_Y = 33.0 / 16.0, MOD_CANOPY_Z = 1.0;

    static final double B2_SEAT_X = 0.45, B2_SEAT_Z = 9.0 / 16.0, B2_STAND_X = 3.2, B2_STAND_Y = 2.0, B2_CANOPY_Y = 34.3 / 16.0, B2_CANOPY_Z = 1.5 - 8.8 / 16.0;
    static final float YOKE_DEG = 10.0F, WHEEL_DEG = 60.0F, LEVER_DEG = 22.0F, PEDAL_DEG = 12.0F, WIPER_DEG = 80.0F;

    private final CopycatHull hull = new CopycatHull();

    private final UUID[] seatIds = new UUID[2];
    private int tint, station;
    private boolean ejected, radarOn = true;
    private float throttle;
    private boolean ab;
    private long changed;

    private float pitch, roll, yaw;
    private int axP, axR, axY;
    private long lastInput;

    private boolean brakeHeld, reverseHeld;
    private boolean pickleUsed;
    private long pickleAt = Long.MIN_VALUE / 2;
    private boolean gun;

    private int rktTurn;

    static final Object GUN_ENTRY = "gun", RKT_ENTRY = "rkt";

    private List<Object> weaponList(ServerLevel sl) {
        List<Object> out = new ArrayList<>();
        if (ship == null) return out;
        if (GunPodBlockEntity.roundsAboard(sl, ship) >= 0) out.add(GUN_ENTRY);
        List<AirStations.Station> st = AirStations.of(sl, ship);
        for (AirStations.Station s : st) if (s instanceof RocketPodBlockEntity) { out.add(RKT_ENTRY); break; }
        for (AirStations.Station s : st) if (!(s instanceof RocketPodBlockEntity)) out.add(s);
        return out.size() > Balance.JET_WEAPON_ENTRIES ? new ArrayList<>(out.subList(0, Balance.JET_WEAPON_ENTRIES)) : out;
    }

    private List<RocketPodBlockEntity> rocketPods(ServerLevel sl) {
        List<RocketPodBlockEntity> out = new ArrayList<>();
        if (ship != null) for (AirStations.Station s : AirStations.of(sl, ship)) if (s instanceof RocketPodBlockEntity r) out.add(r);
        return out;
    }

    private List<RocketPodBlockEntity> rockets(ServerLevel sl) {
        List<RocketPodBlockEntity> out = new ArrayList<>();
        if (ship != null) for (AirStations.Station s : AirStations.of(sl, ship)) if (s instanceof RocketPodBlockEntity r && r.loaded() >= 0) out.add(r);
        return out;
    }
    private UUID ship, lockId;

    private UUID dlId;

    private boolean sea;
    private boolean avionics, sentAvionics;
    private final boolean[] manned = new boolean[2];
    private int[] sentSignal = { -1, -1, -1, -1 };
    private float sentPitch = 9, sentRoll = 9, sentThr = -1;

    private float cPitch, cRoll, cYaw, pPitch, pRoll, cThr, pThr, tPitch, tRoll, tThr, canopyK, pCanopyK, hudK, pHudK;
    private boolean cAb, cAvionics, cPilot, cEjected, cLock, cRadar, cWarn;

    private float tYaw, pYaw, slide0, slide1, pSlide0, pSlide1;
    private boolean cCopilot, cAp;
    private float sentYaw = 9;
    private long bellAt = Long.MIN_VALUE / 2;

    private float[] nav, cNav, cTip;
    private boolean navOff;
    private int p7Refuel, p7Hook, b5Ramp;
    private Vec3 vPrev;
    private int cTint;
    private double sweepT;

    public JetCockpitBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state, 0); }

    boolean tandem() { return getBlockState().getBlock() instanceof JetCockpitBlock b && b.tandem; }

    boolean deck() { return getBlockState().getBlock() instanceof JetCockpitBlock b && b.deck; }

    boolean modular() { return getBlockState().getBlock() instanceof JetCockpitBlock b && b.modular; }

    static final int KIT_HULL = 0, KIT_TANDEM = 1, KIT_NIGHTHAWK = 2, KIT_B2 = 3, KIT_SU34 = 4, KIT_SR71 = 5;
    static final String[] KIT_MESH = { "mod_cockpit_hull", "mod_cockpit_tandem", "mod_cockpit_nighthawk", "mod_b2_front", "frame_su34", "frame_sr71" };

    static boolean frameKit(int kit) { return kit >= KIT_SU34; }

    AirframeType.Cabin cabin() { return framed ? frameType.cabin : null; }

    private Vec3 cabinPoint(double x, double y, double gridZ) { return plotPoint(x, y, 1.0 - gridZ); }
    int kit() { return getBlockState().getBlock() instanceof JetCockpitBlock b && b.modular ? (b.b2 ? KIT_B2 : b.tandem ? KIT_TANDEM : b.nighthawk ? KIT_NIGHTHAWK : KIT_HULL) : KIT_HULL; }

    boolean b2() { return getBlockState().getBlock() instanceof JetCockpitBlock b && b.b2; }
    int seats() { return tandem() || deck() || b2() ? 2 : 1; }

    boolean hidesCrew() { return framedShown() && b2(); }

    boolean avionicsOn() { return avionics; }
    boolean ejected() { return ejected; }

    Vec3 seatPoint(int i) {
        AirframeType.Cabin cab = cabin();
        if (cab != null) return cabinPoint(i == 0 ? cab.seatSide() : -cab.seatSide(), cab.seatY() + (i == 1 ? cab.seatDy() : 0.0), cab.seatZ() + (i == 1 ? cab.seatDz() : 0.0));
        if (deck()) return plotPoint(i == 0 ? FDK_SEAT_X : -FDK_SEAT_X, FDK_SEAT_Y, FDK_SEAT_Z);
        if (b2()) return plotPoint(i == 0 ? B2_SEAT_X : -B2_SEAT_X, MOD_SEAT_Y, B2_SEAT_Z);
        if (modular() && tandem()) return plotPoint(SEAT_X, i == 0 ? MOD_SEAT_Y : MOD_SEAT_Y + 2.0 / 16.0, i == 0 ? 1.5 + 5.0 / 16.0 : 1.5 - 13.0 / 16.0);
        if (modular()) return plotPoint(SEAT_X, MOD_SEAT_Y, MOD_SEAT_Z);
        double z = SEAT_Z0 + (tandem() && i == 0 ? SEAT_DZ : 0.0);
        return plotPoint(SEAT_X, SEAT_Y, z);
    }

    Vec3 standPoint(int i) {
        AirframeType.Cabin cab = cabin();
        if (cab != null) {
            Vec3 s = cabinPoint(i == 0 ? cab.stepOut() : -cab.stepOut(), 0.05, cab.seatZ() + (i == 1 ? cab.seatDz() : 0.0));
            return level == null ? s : SableBridge.toWorld(level, s);
        }
        if (deck()) {

            Vec3 b = plotPoint(0.0, 0.05, -1.0);
            Vec3 bw = level == null ? b : SableBridge.toWorld(level, b);
            if (level != null && bw != null && level.noCollision(net.minecraft.world.entity.EntityType.PLAYER.getDimensions().makeBoundingBox(bw))) return bw;
            Vec3 a = plotPoint(0.0, 2.2 / 16.0, -0.15);
            return level == null ? a : SableBridge.toWorld(level, a);
        }
        if (b2()) {
            Vec3 s = plotPoint(i == 0 ? B2_STAND_X : -B2_STAND_X, B2_STAND_Y, B2_SEAT_Z);
            return level == null ? s : SableBridge.toWorld(level, s);
        }
        if (modular()) {
            Vec3 s = plotPoint(MOD_STAND_X, 1.05, MOD_SEAT_Z);
            return level == null ? s : SableBridge.toWorld(level, s);
        }
        Vec3 p = plotPoint(SEAT_X + 1.1, 1.05, SEAT_Z0 + (tandem() && i == 0 ? SEAT_DZ : 0.0));
        return level == null ? p : SableBridge.toWorld(level, p);
    }

    private CockpitSeatEntity seat(ServerLevel sl, int i) {
        if (seatIds[i] == null) return null;
        Entity e = sl.getEntity(seatIds[i]);
        return e instanceof CockpitSeatEntity s && s.isAlive() ? s : null;
    }

    private ServerPlayer occupant(ServerLevel sl, int i) {
        CockpitSeatEntity s = seat(sl, i);
        return s != null && s.getFirstPassenger() instanceof ServerPlayer p ? p : null;
    }

    boolean seatedHere(ServerPlayer p) {
        if (!(getLevel() instanceof ServerLevel sl) || p == null) return false;
        for (int i = 0; i < seats(); i++) if (occupant(sl, i) == p) return true;
        return false;
    }

    private DeckConsoleBlockEntity deckView;

    DeckConsoleBlockEntity deckView(ServerPlayer p) {
        if (!(getLevel() instanceof ServerLevel sl) || ship == null || !AirGate.on()) return null;
        deckView = DeckConsoleBlockEntity.remote(sl, ship, p, worldPosition, deckView);
        return deckView;
    }

    void sit(ServerPlayer p) {
        if (!(getLevel() instanceof ServerLevel sl)) return;
        int free = -1;
        for (int i = 0; i < seats(); i++) if (occupant(sl, i) == null) { free = i; break; }
        if (free < 0) { p.displayClientMessage(Component.translatable("message.wmd.cockpit.full"), true); return; }
        CockpitSeatEntity s = seat(sl, free);
        if (s == null) {
            s = new CockpitSeatEntity(AirBlocks.COCKPIT_SEAT.get(), sl);
            s.setCockpit(worldPosition, free);
            Vec3 at = seatPoint(free);
            Direction ahead = Machines.dirToWorld(facing(), Machines.mount(getBlockState()), Direction.SOUTH);
            s.moveTo(at.x, at.y, at.z, ahead.toYRot(), 0.0F);
            sl.addFreshEntity(s);
            seatIds[free] = s.getUUID();
        }
        if (!p.startRiding(s, true)) return;
        manned[free] = true;
        lastInput = sl.getGameTime();
        if (!deck()) sl.playSound(null, worldPosition, WmdSounds.CANOPY_CLOSE.get(), SoundSource.BLOCKS, Balance.SND_MECH, 1.0F);
        else sl.playSound(null, worldPosition, WmdSounds.FDK_SEAT_SLIDE.get(), SoundSource.BLOCKS, Balance.SND_MECH, 1.0F);
        sl.playSound(null, worldPosition, WmdSounds.COCKPIT_HARNESS.get(), SoundSource.BLOCKS, Balance.SND_MECH, 1.0F);
        p.displayClientMessage(Component.translatable(free == 0 ? "message.wmd.cockpit.pilot" : "message.wmd.cockpit.wso"), true);
        ship = SableBridge.shipIdAt(sl, worldPosition);
        hud(sl);
        sync();
    }

    void left(Entity who, int i) {
        if (!(getLevel() instanceof ServerLevel sl)) return;
        if (i >= 0 && i < 2) manned[i] = false;
        if (i == 0) { axP = axR = axY = 0; }
        if (!ejected && !deck()) sl.playSound(null, worldPosition, WmdSounds.CANOPY_OPEN.get(), SoundSource.BLOCKS, Balance.SND_MECH, 1.0F);
        if (deck()) sl.playSound(null, worldPosition, WmdSounds.FDK_SEAT_SLIDE.get(), SoundSource.BLOCKS, Balance.SND_MECH, 0.9F);
        sync();
    }

    void input(ServerPlayer p, int i, float pi, float ro, float ya, float thr, boolean afterburner, int buttons, int stationSel, boolean gunHeld, boolean brake, Vec3 aimFrom, Vec3 aimDir) {
        if (!(getLevel() instanceof ServerLevel sl) || !AirGate.on()) return;
        long now = sl.getGameTime();
        if ((buttons & B_EJECT) != 0) { if (deck()) bell(sl, now); else eject(sl); return; }
        if ((buttons & B_LEAVE) != 0) {
            SableBridge.ShipInfo info = ship == null ? null : SableBridge.shipInfo(sl, ship);
            if (info != null && info.speed() > Balance.COCKPIT_LEAVE_SPEED && (!ap.flying() || podHeld) && !deck()) {
            p.displayClientMessage(Component.translatable("message.wmd.cockpit.no_leave"), true); return; }
            p.stopRiding();
            return;
        }
        if ((buttons & B_CHECK) != 0 && ship != null) FlightCheck.sendTo(p, ship);
        if ((buttons & B_STORES) != 0 && ship != null) FiringGroups.sendStores(p, this, ship, loadout, station);

        boolean weapons = seats() == 1 || i == 1 || (i == 0 && occupant(sl, 1) == null);
        if (weapons && ship != null) GunTurretBlockEntity.cockpitInput(sl, ship, worldPosition, p, gunHeld);
        if (i == 0 && (buttons & B_TAILHOOK) != 0 && ship != null && AirGate.on()) {
            p.displayClientMessage(Component.translatable(TailhookBlockEntity.toggleAll(sl, ship)), true);
            click(sl, 0.7F);
        }
        if (i == 0 && (buttons & B_GEAR) != 0 && ship != null && AirGate.on()) {
            String k = LandingGearBlockEntity.toggleAll(sl, ship);
            p.displayClientMessage(Component.translatable(k), true);
            click(sl, 0.8F);
        }
        if (i == 0) brakeHeld = brake;
        if (weapons) pickleAt = (buttons & B_PICKLE) != 0 ? now : Long.MIN_VALUE / 2;
        if (i == 0) reverseHeld = (buttons & B_REVERSE) != 0;
        if (i == 0 && (buttons & B_HOVER) != 0 && ship != null && AirGate.on()) {
            p.displayClientMessage(Component.translatable(ShipModes.toggleHover(ship) ? "message.wmd.lift.hover_on" : "message.wmd.lift.hover_off"), true);
            click(sl, 1.0F);
        }
        if (i == 0 && (buttons & B_HOOK) != 0 && ship != null && AirGate.on()) {
            p.displayClientMessage(Component.translatable(ShipModes.toggleHook(ship) ? "message.wmd.hook.lowering" : "message.wmd.hook.raising"), true);
            click(sl, 0.8F);
        }
        if ((buttons & (B_HOOK_REL | B_JETTISON | B_RAMP | B_RAMP_DROP)) != 0) ap.ownDrop(now);
        if (i == 0 && (buttons & B_HOOK_REL) != 0 && ship != null && AirGate.on()) {
            ShipModes.requestRelease(ship, now);
            p.displayClientMessage(Component.translatable("message.wmd.hook.released"), true);
            click(sl, 0.6F);
        }
        if ((buttons & (B_RAMP | B_RAMP_DROP)) != 0 && ship != null && AirGate.on()) {
            CargoRampBlockEntity.pilot(sl, ship, p, (buttons & B_RAMP_DROP) != 0);
            click(sl, 0.9F);
        }
        if (i == 0 && (buttons & B_REFUEL) != 0 && ship != null && AirGate.on()) {
            p.displayClientMessage(Component.translatable(ShipModes.toggleRefuel(ship) ? "message.wmd.refuel.on" : "message.wmd.refuel.off"), true);
            click(sl, 1.1F);
        }
        if (i == 0 && (buttons & B_JETTISON) != 0 && ship != null && AirGate.on()) {
            int n = FuelTankBlockEntity.jettisonAll(sl, ship);
            p.displayClientMessage(Component.translatable(n > 0 ? "message.wmd.drop_tank.jettisoned" : "message.wmd.drop_tank.none", n), true);
            click(sl, 0.7F);
        }
        if (i == 0 && (buttons & B_CHUTE) != 0 && ship != null && AirGate.on()) {
            ShipModes.requestChute(ship, now);
            p.displayClientMessage(Component.translatable("message.wmd.chute.asked"), true);
            click(sl, 0.9F);
        }
        if (weapons && (buttons & B_DESIG) != 0 && ship != null && AirGate.on()) {
            Vec3 eye = aimFrom != null && aimFrom.distanceTo(p.getEyePosition()) <= Balance.TPOD_AIM_REACH ? aimFrom : p.getEyePosition();
            Vec3 look = eye != aimFrom || aimDir == null ? p.getLookAngle() : aimDir;
            p.displayClientMessage(Component.translatable(TargetingPodBlockEntity.toggle(sl, ship, eye, look)), true);
        }
        if (weapons && (buttons & B_SLEW) != 0 && (buttons & B_DESIG) == 0 && ship != null && AirGate.on() && aimFrom != null && aimDir != null
                && p.getEyePosition().distanceTo(aimFrom) <= Balance.TPOD_AIM_REACH)
            TargetingPodBlockEntity.slew(sl, ship, aimFrom, aimDir);
        if (weapons && (buttons & B_AGMMODE) != 0 && ship != null && AirGate.on()) {
            boolean g = AirStations.toggleAgmGps(ship);
            p.displayClientMessage(Component.translatable(g ? "message.wmd.agm.gps" : "message.wmd.agm.laser"), true);
            click(sl, 1.2F);
        }
        boolean took = i == 0 && ap.flying() && (pi != 0.0F || ro != 0.0F || ya != 0.0F || (buttons & B_TAKE) != 0);
        if (took) {
            ap.letGo(Autopilot.R_STICK, now); click(sl, 0.7F); sync();
        }
        if (i == 0) {
            boolean view = (buttons & B_PODVIEW) != 0;
            if (view && !podView) podArmed = true;
            if (pi != 0.0F || ro != 0.0F || ya != 0.0F || (buttons & B_TAKE) != 0 || !ap.flying() && Math.abs(thr - throttle) > 1.0E-4F) podKeysAt = now;
            if (took) { podArmed = true; podHeld = false; podOrbiting = false; }
            podView = view;
            if ((buttons & B_PODORBIT) != 0 && ship != null) podOrbit(sl, p, aimFrom, aimDir, now);
        }
        if (i == 0) {
            lastInput = now;
            axP = (int) Math.signum(pi); axR = (int) Math.signum(ro); axY = (int) Math.signum(ya);
            gun = gunHeld;
            float t = ap.flying() ? throttle : Mth.clamp(thr, 0.0F, 1.0F);
            boolean a = ap.flying() ? ab : afterburner && t >= 0.999F;
            if (Math.abs(t - throttle) > 1.0E-4F || a != ab) {
                if (a && !ab) sl.playSound(null, worldPosition, WmdSounds.COCKPIT_SWITCH.get(), SoundSource.BLOCKS, Balance.SND_CLICK, 0.7F);
                throttle = t; ab = a; changed = now;
            }
        }
        if (!weapons) return;
        if (stationSel >= 1 && stationSel <= Balance.JET_WEAPON_ENTRIES && stationSel - 1 != station) { station = stationSel - 1; click(sl, 1.1F); }
        if ((buttons & B_RADAR) != 0) {
            NoseRadarBlockEntity nr = noseRadar(sl);
            if (nr == null) p.displayClientMessage(Component.translatable("message.wmd.cockpit.no_radar"), true);
            else if (!nr.switchedOn()) { sea = false; nr.setOn(true); click(sl, 1.3F); p.displayClientMessage(Component.translatable("message.wmd.cockpit.radar_air"), true); }
            else if (!sea) { sea = true; lockId = null; nr.track(null); click(sl, 1.5F); p.displayClientMessage(Component.translatable("message.wmd.cockpit.radar_sea"), true); }
            else { sea = false; nr.setOn(false); lockId = null; nr.track(null); click(sl, 0.9F); p.displayClientMessage(Component.translatable("message.wmd.cockpit.radar_off"), true); }
            sync();
        }
        if ((buttons & B_LOCK) != 0) { nextLock(sl); click(sl, 1.5F); }
        if ((buttons & B_FIRE) != 0) fireStation(sl, p);
        if ((buttons & B_FLARES) != 0) flares(sl, p);
        if ((buttons & B_JAM) != 0) jammer(sl, p);
        if ((buttons & B_CLOAK) != 0) cloak(sl, p);
        if ((buttons & B_SHIELD) != 0) shield(sl, p);
        if ((buttons & B_EXTINGUISH) != 0 && airframe != null) {
            boolean out = airframe.extinguish();
            if (out) airframeChanged();
            p.displayClientMessage(Component.translatable(out ? "message.wmd.jet.extinguished" : "message.wmd.jet.no_extinguish"), true);
        }
    }

    private void shield(ServerLevel sl, ServerPlayer p) {
        if (!AirGate.on()) return;
        int[] r = CraftShield.toggleAll(sl, ship);
        int floor = (int) Math.round(Balance.CSH_FLOOR * 100);
        p.displayClientMessage(r[0] < 0 ? Component.translatable("message.wmd.cockpit.no_shield")
                : r[0] == 0 ? Component.translatable("message.wmd.cockpit.shield_off")
                : r[1] < floor ? Component.translatable("message.wmd.cockpit.shield_low", r[1], floor)
                : Component.translatable("message.wmd.cockpit.shield_on", Balance.CSH_RISE_TICKS / 20, r[1]), true);
        if (r[0] >= 0) click(sl, r[0] == 1 ? 1.3F : 0.9F);
    }

    private void fireStation(ServerLevel sl, ServerPlayer p) {
        if (!AirGate.on()) return;
        if (!avionics) { p.displayClientMessage(Component.translatable("message.wmd.cockpit.avionics_needed"), true); return; }
        if (ccrp(sl) != null) { p.displayClientMessage(Component.translatable("message.wmd.cockpit.ccrp_hold"), true); return; }
        fireSelected(sl, p, Balance.FG_RIPPLE_GAP);
    }

    private void fireSelected(ServerLevel sl, ServerPlayer p, int rippleGap) {
        String grp = station < LoadoutPlan.GROUPS ? FiringGroups.fire(sl, this, ship, loadout, station, target(), lockId == null ? null : new CockpitLock(this), rippleGap) : null;
        if (grp != null) { p.displayClientMessage(Component.translatable(grp, station + 1), true); return; }
        List<Object> wl = weaponList(sl);
        if (wl.isEmpty()) { p.displayClientMessage(Component.translatable("message.wmd.cockpit.no_stations"), true); return; }
        if (station >= wl.size()) { p.displayClientMessage(Component.translatable("message.wmd.cockpit.station_none", station + 1, wl.size()), true); return; }
        Object e = wl.get(station);
        if (e == GUN_ENTRY) {
            if (GunPodBlockEntity.triggerAll(sl, ship, Balance.COCKPIT_GUN_HOLD) <= 0) p.displayClientMessage(Component.translatable("message.wmd.cockpit.gun_empty"), true);
            return;
        }
        AirStations.Station s;
        if (e == RKT_ENTRY) {
            List<RocketPodBlockEntity> rk = rockets(sl);
            if (rk.isEmpty()) { p.displayClientMessage(Component.translatable("message.wmd.cockpit.rkt_empty"), true); return; }
            s = rk.get(Math.floorMod(rktTurn++, rk.size()));
        } else s = (AirStations.Station) e;
        AirMissiles.LockSource lock = lockId == null ? null : new CockpitLock(this);
        String why = s.fire(sl, target(), lock);
        p.displayClientMessage(why == null ? Component.translatable("message.wmd.cockpit.station_fired", station + 1)
                : Component.translatable("message.wmd.cockpit.station_refused", station + 1, why), true);
    }

    private Ccrp.Solution ccrp(ServerLevel sl) {
        if (!AirGate.on() || !avionics || ship == null) return null;
        AirStations.Station s = null;
        int stick = 1;
        if (station < LoadoutPlan.GROUPS && FiringGroups.configured(loadout, station)) {
            int mode = LoadoutPlan.groupMode(loadout, station);
            if (mode == LoadoutPlan.G_HOLD) return null;
            s = FiringGroups.firstLoaded(sl, ship, loadout, station);
            if (mode == LoadoutPlan.G_RIPPLE) stick = Math.max(1, FiringGroups.loadedCount(sl, ship, loadout, station));
        } else {
            List<Object> wl = weaponList(sl);
            if (station < wl.size() && wl.get(station) instanceof AirStations.Station s1) s = s1;
        }
        if (s == null || !AirStores.isBomb(s.loaded())) return null;
        SableBridge.ShipInfo info = SableBridge.shipInfo(sl, ship);
        Vec3 from = SableBridge.worldPos(sl, s.stationPos());
        if (info == null || from == null) return null;
        from = from.add(0.0, -0.6, 0.0);
        Vec3 v = info.linearVelocity();
        Vec3 impact = AirStores.bombImpact(sl, s.loaded(), from, v.scale(1.0 / 20.0), getOwnerId(), ship);
        return Ccrp.solve(sl, getOwnerId(), ship, Ccrp.settings(loadout), s.loaded(), from, impact, v, stick, Ccrp.releaseLag(s));
    }

    private void ccrpRelease(ServerLevel sl) {
        Ccrp.Solution c = ccrp(sl);
        SableBridge.ShipInfo info = ship == null ? null : SableBridge.shipInfo(sl, ship);
        if (c == null || info == null) return;
        double sp = info.linearVelocity().horizontalDistance();
        if (!c.due(sp)) return;
        ServerPlayer p = occupant(sl, seats() > 1 && occupant(sl, 1) != null ? 1 : 0);
        if (p == null) return;
        pickleUsed = true;
        fireSelected(sl, p, Ccrp.gapTicks(Ccrp.settings(loadout), sp));
        click(sl, 1.6F);
    }

    void setCcrp(ServerPlayer p, boolean on, int gap, boolean target, int x, int z) {
        if (!(getLevel() instanceof ServerLevel) || !AirGate.on() || !seatedHere(p)) return;
        loadout.put("ccrp", Ccrp.newSettings(on, gap, target, x, z));
        if (!target) Ccrp.forget(ship);
        setChanged();
    }

    private void jammer(ServerLevel sl, ServerPlayer p) {
        if (!AirGate.on()) return;
        int r = JammerPodBlockEntity.toggleAll(sl, ship);
        p.displayClientMessage(Component.translatable(r < 0 ? "message.wmd.cockpit.no_jammer" : r == 1 ? "message.wmd.cockpit.jam_on" : "message.wmd.cockpit.jam_off"), true);
        if (r >= 0) click(sl, r == 1 ? 1.3F : 0.9F);
    }

    private void cloak(ServerLevel sl, ServerPlayer p) {
        if (!AirGate.on()) return;
        int r = ActiveCloakBlockEntity.toggleAll(sl, ship);
        p.displayClientMessage(Component.translatable(r < 0 ? "message.wmd.cockpit.no_cloak" : r == 1 ? "message.wmd.cockpit.cloak_on" : "message.wmd.cockpit.cloak_off",
                String.format(java.util.Locale.ROOT, "%.1f", Balance.CLOAK_ENGAGE_TICKS / 20.0)), true);
        if (r >= 0) click(sl, r == 1 ? 1.3F : 0.9F);
    }

    private void flares(ServerLevel sl, ServerPlayer p) {
        if (!AirGate.on()) return;
        int f = CountermeasureDispenserBlockEntity.salvoOn(sl, ship, AirMissiles.FLARE), c = CountermeasureDispenserBlockEntity.salvoOn(sl, ship, AirMissiles.CHAFF);
        if (f == AirMissiles.EMPTY && c == AirMissiles.EMPTY) p.displayClientMessage(Component.translatable("message.wmd.cockpit.no_dispenser"), true);
        else { int[] l = CountermeasureDispenserBlockEntity.loadOn(sl, ship); p.displayClientMessage(Component.translatable("message.wmd.cockpit.countermeasures", l[0], l[1]), true); }
    }

    private static final class CockpitLock implements AirMissiles.LockSource {
        private final JetCockpitBlockEntity c;
        CockpitLock(JetCockpitBlockEntity c) { this.c = c; }
        @Override public boolean holds(ServerLevel level, AirMissiles.Shot s, Vec3 targetPos, long now) {
            NoseRadarBlockEntity nr = c.isRemoved() ? null : c.noseRadar(level);
            return nr != null && nr.on() && c.avionics && c.lockId != null && c.lockId.equals(s.targetShip())
                    && offAxis(nr.at(), nr.boresight(), targetPos) <= Balance.COCKPIT_LOCK_KEEP;
        }
        @Override public Vec3 at(ServerLevel level) { if (c.isRemoved()) return null; NoseRadarBlockEntity nr = c.noseRadar(level); return nr == null ? c.eye() : nr.at(); }
        @Override public UUID owner() { return c.getOwnerId(); }
        @Override public String label() { return "nose"; }
    }

    private void click(ServerLevel sl, float pitchF) { sl.playSound(null, worldPosition, WmdSounds.COCKPIT_SWITCH.get(), SoundSource.BLOCKS, Balance.SND_CLICK, pitchF); }

    @Override
    protected boolean work() {
        if (!(getLevel() instanceof ServerLevel sl)) return false;
        if (!AirGate.on()) return false;
        long now = sl.getGameTime();
        if (airframe != null) {
            UUID aboard = SableBridge.shipIdAt(sl, worldPosition);
            JetDamage.register(sl, aboard, worldPosition);
            JetDamage.tick(sl, this, aboard);
        }
        boolean any = false;
        for (int i = 0; i < seats(); i++) {
            boolean m = occupant(sl, i) != null;
            if (m != manned[i]) { manned[i] = m; if (i == 0 && !m) axP = axR = axY = 0; sync(); }
            any |= m;
        }
        if (now - lastInput > 20) { axP = axR = axY = 0; gun = false; brakeHeld = false; reverseHeld = false; }
        if (now - pickleAt > 12) pickleUsed = false;
        else if (!pickleUsed && ship != null) ccrpRelease(sl);

        if (reverseHeld && ship != null && AirGate.on() && now % 4 == 0) {
            TowBar.pilotTook(sl, ship, "message.wmd.tow.pilot");
            if (throttle < 0.05F && !ab && LandingGearBlockEntity.onWheels(sl, ship)) LandingGearBlockEntity.reverse(sl, ship, 6, axesPlot()[0]);
        }
        if (ship != null) FiringGroups.tick(sl, this, ship, target(), lockId == null ? null : new CockpitLock(this));
        if (brakeHeld && ship != null && AirGate.on()) ShipModes.requestAirBrake(ship, now);
        if (brakeHeld && ship != null && AirGate.on() && now % 4 == 0) LandingGearBlockEntity.brakes(sl, ship, 6);

        if (gun && ship != null && AirGate.on() && now % Balance.COCKPIT_GUN_RETRIGGER == 0) GunPodBlockEntity.triggerAll(sl, ship, Balance.COCKPIT_GUN_HOLD);
        float k = 1.0F / Balance.COCKPIT_AXIS_TICKS;
        float apP = axP, apR = axR, apY = axY;
        podAssist(sl, now);
        if (!ap.flying()) ap.burner = ab;
        Autopilot.Out apo = apStep(sl, now, any);
        if (apo != null) {
            apP = apo.pitch(); apR = apo.roll(); apY = apo.yaw();
            float th = Mth.clamp(apo.throttle(), 0.0F, 1.0F);
            boolean wantAb = ap.burner && th >= 0.999F;
            if (Math.abs(th - throttle) > 1.0E-4F || ab != wantAb) {
                if (wantAb && !ab) sl.playSound(null, worldPosition, WmdSounds.COCKPIT_SWITCH.get(), SoundSource.BLOCKS, Balance.SND_CLICK, 0.7F);
                throttle = th; ab = wantAb;
            }
            changed = now;
            if (apo.brake() && ship != null && now % 4 == 0) LandingGearBlockEntity.brakes(sl, ship, 6);
        }
        float np = ScrewPropellerBlockEntity.approach(pitch, apP, k), nr = ScrewPropellerBlockEntity.approach(roll, apR, k),
                ny = ScrewPropellerBlockEntity.approach(yaw, apY, k);
        if (Math.abs(np - pitch) + Math.abs(nr - roll) + Math.abs(ny - yaw) > 1.0E-5F) changed = now;
        pitch = np; roll = nr; yaw = ny;
        ship = SableBridge.shipIdAt(sl, worldPosition);
        if (ship != null && avionics) Ccrp.publish(ship, Ccrp.settings(loadout), now);
        if (ship != null) AirCrash.tick(sl, ship);
        if (ship != null && AirGate.on()) JetBoom.tick(sl, ship, now);
        if (ship != null && (manned[0] || ap.flying() || now % Balance.PROP_BEAT == 0)) publish(sl);
        if (ship != null && AirGate.on()) {
            if ((now + (worldPosition.asLong() & 63)) % Balance.NAV_SCAN == 0 || (nav == null && now % 20 == 0)) {
                float[] tp = AirLights.tips(sl, ship, worldPosition, facing());
                if (tp != null && !java.util.Arrays.equals(tp, nav)) { nav = tp; sync(); }
                boolean off = NavLightBlockEntity.aboard(sl, ship);
                if (off != navOff) { navOff = off; sync(); }
            }
        }

        boolean av = (any || ap.on()) && !ejected && ship != null && ShipPower.draw(this, sl, ship, Balance.COCKPIT_FE)
                && (!deck() || ShipPower.draw(this, sl, ship, Balance.FDK_FE - Balance.COCKPIT_FE));
        if (av != avionics) { avionics = av; if (!av) lockId = null; }
        if (now % Balance.COCKPIT_RADAR_TICKS == 0) radar(sl, now);
        if (framed && ship != null && avionics && (now + (worldPosition.asLong() & 63L)) % Balance.JETUP_RECON_TICKS == 0
                && JetDamage.has(sl, ship, AirframeUpgrade.RECON_CAMERA) && !LandingGearBlockEntity.onWheels(sl, ship)) {
            Vec3 e = eye();
            if (Drones.imageAt(sl.getServer(), getOwnerId(), (int) Math.floor(e.x), (int) Math.floor(e.z), (int) Balance.JETUP_RECON_RADIUS))
                for (ServerPlayer p : JetDamage.crew(sl, ship)) p.displayClientMessage(Component.translatable("message.wmd.jet.recon_pass"), true);
        }
        if (framed && ship != null && avionics && ap.photo && (now + (worldPosition.asLong() & 15L)) % Balance.PHOTO_TICKS == 0
                && !LandingGearBlockEntity.onWheels(sl, ship)) photoTick(sl);
        if (any && now % Balance.COCKPIT_HUD_TICKS == 0) hud(sl);
        if (now % Balance.COCKPIT_HUD_TICKS == 0 && ship != null && AirGate.on()) apHud(sl, now);
        signals(sl);
        if (avionics != sentAvionics || Math.abs(pitch - sentPitch) > 0.05F || Math.abs(roll - sentRoll) > 0.05F || Math.abs(throttle - sentThr) > 0.02F
                || (pitch == 0.0F && sentPitch != 0.0F) || (roll == 0.0F && sentRoll != 0.0F) || (deck() && Math.abs(yaw - sentYaw) > 0.05F)) sync();
        return false;
    }

    String devStatus(ServerLevel sl) {
        if (ship == null) return null;
        long now = sl.getGameTime();
        Autopilot.Ctx c = apCtx(sl, now);
        if (c == null) return null;
        String[] modes = { "OFF", "HOLD", "ROUTE", "ORBIT", "HOME", "PARKED" };
        ShipControl.Answer a = ShipControl.answerOf(sl, ship);
        int gear = LandingGearBlockEntity.stateAboard(sl, ship);
        return String.format(java.util.Locale.ROOT, "AP %s%s | y %.0f spd %.0f pit %.0f rol %.0f hdg %.0f vy %.1f | ord p %.2f r %.2f y %.2f thr %.2f | eng %d/%d gear %d pow %s",
                modes[Math.max(0, Math.min(5, ap.mode))], ap.mode == Autopilot.OFF ? " (reason " + ap.reason + ")" : "",
                c.at().y, c.vel().length(), c.pitch(), c.roll(), c.heading(), c.vel().y, pitch, roll, yaw, throttle,
                a == null ? 0 : a.running(), a == null ? 0 : a.engines(), gear, avionics ? "on" : "OFF");
    }

    boolean devLaunch(ServerLevel sl, double cx, double cz, float alt, float r, float spd) {
        ship = SableBridge.shipIdAt(sl, worldPosition);
        if (ship == null || !AirGate.on()) return false;
        double[] a = worldPoint(SEAT_X, 0.5, 0.0), b = worldPoint(SEAT_X, 0.5, 1.0);
        Vec3 f = new Vec3(b[0] - a[0], 0.0, b[2] - a[2]);
        if (f.lengthSqr() < 1.0E-6) return false;
        SableBridge.shipPush(sl, ship, f.normalize().scale(spd), Vec3.ZERO);
        avionics = true;
        ap.devOrbit(cx, cz, alt, r, spd);
        sync();
        return true;
    }

    private int refuelState(ServerLevel sl) {
        long now = sl.getGameTime();
        int r = 0;
        for (BlockPos q : SableBridge.blockEntitiesOn(sl, ship)) {
            if (!sl.isLoaded(q)) continue;
            BlockEntity be = sl.getBlockEntity(q);
            if (be instanceof RefuelProbeBlockEntity rp) { int s = rp.hudState(now); if (s > 0) r = Math.max(r, s); }
            else if (be instanceof DroguePodBlockEntity dp) { int s = dp.hudState(now); if (s > 0) r = Math.max(r, s + 2); }
        }
        return r;
    }

    private int hookState(ServerLevel sl) {
        int h = 0;
        for (BlockPos q : SableBridge.blockEntitiesOn(sl, ship))
            if (sl.isLoaded(q) && sl.getBlockEntity(q) instanceof CargoHookBlockEntity hk) h = Math.max(h, hk.hudState());
        return h;
    }

    static final float YAW_SENSE = 1.0F;

    private void publish(ServerLevel sl) {
        if (ship == null) return;

        ShipControl.publishJet(sl, ship, worldPosition, ShipControl.stepOf(throttle), YAW_SENSE * yaw, pitch, roll, throttle, ab, changed, ap.flying() ? ShipControl.SRC_AUTOPILOT : ShipControl.SRC_COCKPIT);
    }

    private void signals(ServerLevel sl) {
        boolean diff = false;
        for (int a = 0; a < 4; a++) {
            int s = signal(a);
            if (s != sentSignal[a]) { sentSignal[a] = s; diff = true; }
        }
        if (diff) sl.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    int signal(int axis) {
        if (axis == AX_THROTTLE) return ab ? 15 : Math.round(throttle * 14.0F);
        float v = axis == AX_PITCH ? pitch : axis == AX_ROLL ? roll : yaw;
        return Mth.clamp(Math.round((v + 1.0F) * 7.5F), 0, 15);
    }

    private Autopilot.Ctx apCtx(ServerLevel sl, long now) {
        if (!AirGate.on()) return null;
        double[] a = worldPoint(SEAT_X, 0.5, 0.0), b = worldPoint(SEAT_X, 0.5, 1.0), u0 = worldPoint(SEAT_X, 0.0, 0.0), u1 = worldPoint(SEAT_X, 1.0, 0.0),
                r0 = worldPoint(1.0, 0.5, 0.0), r1 = worldPoint(0.0, 0.5, 0.0);
        Vec3 f = new Vec3(b[0] - a[0], b[1] - a[1], b[2] - a[2]).normalize(), up = new Vec3(u1[0] - u0[0], u1[1] - u0[1], u1[2] - u0[2]).normalize(),
                right = new Vec3(r1[0] - r0[0], r1[1] - r0[1], r1[2] - r0[2]).normalize();
        double heading = (Math.toDegrees(Math.atan2(f.x, -f.z)) + 360.0) % 360.0;
        double pitchDeg = Math.toDegrees(Math.asin(Mth.clamp(f.y, -1.0, 1.0)));
        double rollDeg = Math.toDegrees(Math.atan2(-right.y, up.y));
        SableBridge.ShipInfo info = ship == null ? null : SableBridge.shipInfo(sl, ship);
        Vec3 v = info == null ? Vec3.ZERO : info.linearVelocity();
        return new Autopilot.Ctx(sl, ship, eye(), v, heading, pitchDeg, rollDeg, right, avionics, manned[0], now, worldPosition);
    }

    private Autopilot.Out apStep(ServerLevel sl, long now, boolean any) {
        if (!AirGate.on() || ship == null) return null;
        boolean was = ap.flying();
        Autopilot.Out o = ap.step(apCtx(sl, now));
        if (was != ap.flying()) { sync(); if (!ap.flying()) sl.playSound(null, worldPosition, WmdSounds.COCKPIT_SWITCH.get(), net.minecraft.sounds.SoundSource.BLOCKS, Balance.SND_CLICK, 0.6F); }
        return o;
    }

    private void podAssist(ServerLevel sl, long now) {
        if (now - lastInput > 20) podView = false;
        if (ap.flying()) {
            podArmed = false;
            if (podOrbiting && ap.mode == Autopilot.ORBIT && now % 20 == 0 && ship != null) {
                Vec3 s = TargetingPodBlockEntity.spotAboard(sl, ship);
                if (s != null) { ap.orbX = s.x; ap.orbZ = s.z; }
            }
        } else podOrbiting = false;
        if (!podView) {
            if (podHeld && ap.mode == Autopilot.HOLD) { ap.letGo(Autopilot.R_OFF, now); click(sl, 0.7F); sync(); }
            podHeld = false; podArmed = false;
            return;
        }
        if (!podArmed || ap.on() || ship == null || now - podKeysAt < Balance.POD_REHOLD_TICKS || now % 10 != 0) return;
        Autopilot.Ctx c = apCtx(sl, now);
        if (c != null && ap.engageHere(c) == null) { podArmed = false; podHeld = true; click(sl, 1.2F); sync(); }
    }

    private void podOrbit(ServerLevel sl, ServerPlayer p, Vec3 from, Vec3 dir, long now) {
        if (!AirGate.on()) return;
        Vec3 at = TargetingPodBlockEntity.spotAboard(sl, ship);
        if (at == null && from != null && dir != null && p.getEyePosition().distanceTo(from) <= Balance.TPOD_AIM_REACH) {
            Object[] hit = TargetingPodBlockEntity.groundRay(sl, from, dir, Balance.TPOD_RANGE, ship, Balance.TPOD_RAY_LOADS);
            if (hit != null) at = (Vec3) hit[0];
        }
        if (at == null) { p.displayClientMessage(Component.translatable("message.wmd.ap.pod_no_point"), true); click(sl, 0.6F); return; }
        Autopilot.Ctx c = apCtx(sl, now);
        String why = c == null ? "message.wmd.ap.no_craft" : ap.engageOrbit(c, at);
        p.displayClientMessage(Component.translatable(why == null ? "message.wmd.ap.pod_orbit" : why), true);
        click(sl, why == null ? 1.2F : 0.6F);
        if (why == null) { podOrbiting = true; podHeld = false; podArmed = false; sync(); }
    }

    private void apHud(ServerLevel sl, long now) {
        if (!AirGate.on() || (!ap.on() && ap.reasonShown(now) == Autopilot.R_NONE && ap.home == null)) return;
        Autopilot.Ctx c = apCtx(sl, now);
        if (c == null) return;
        ApHudPayload h = ap.hud(c);
        for (int i = 0; i < seats(); i++) { ServerPlayer p = occupant(sl, i); if (p != null) PacketDistributor.sendToPlayer(p, h); }
        if (!ap.on() && ap.reasonShown(now) == Autopilot.R_NONE) return;
        for (ServerPlayer p : sl.players())
            if (p.getVehicle() instanceof GunnerSeatEntity && ship.equals(SableBridge.shipUnder(p.getVehicle()))) PacketDistributor.sendToPlayer(p, h);
    }

    void apAsk(ServerPlayer sp, int op, int arg, CompoundTag data) {
        if (!(getLevel() instanceof ServerLevel sl) || !AirGate.on()) return;
        long now = sl.getGameTime();
        ship = SableBridge.shipIdAt(sl, worldPosition);
        Autopilot.Ctx c = apCtx(sl, now);
        if (c == null || ship == null) { sp.displayClientMessage(Component.translatable("message.wmd.ap.no_craft"), true); return; }
        switch (op) {
            case ApPayloads.SET -> { if (data != null) ap.apply(data); setChanged(); }
            case ApPayloads.ENGAGE -> {
                if (data != null && !data.isEmpty()) ap.apply(data);
                String why = ap.engage(c, Mth.clamp(arg, Autopilot.HOLD, Autopilot.HOME));
                if (why != null) Wmd.LOGGER.info("[ap] {} engage mode {} refused: {}", ship.toString().substring(0, 8), arg, why);
                sp.displayClientMessage(Component.translatable(why == null ? "message.wmd.ap.engaged" : why), true);
                click(sl, why == null ? 1.2F : 0.6F);
                sync();
            }
            case ApPayloads.QUICK -> {
                if (ap.on()) { ap.letGo(Autopilot.R_OFF, now); sp.displayClientMessage(Component.translatable("message.wmd.ap.off"), true); click(sl, 0.7F); }
                else { String why = ap.engageHere(c); sp.displayClientMessage(Component.translatable(why == null ? "message.wmd.ap.hold_here" : why), true); click(sl, why == null ? 1.2F : 0.6F); }
                sync();
            }
            case ApPayloads.OFF -> { ap.letGo(Autopilot.R_OFF, now); click(sl, 0.7F); sync(); }
            case ApPayloads.HERE -> { ap.holdHdg = (float) c.heading(); ap.holdAlt = (float) c.at().y; ap.holdSpd = (float) c.vel().length(); setChanged(); }

            case ApPayloads.HOME_MAP, ApPayloads.HOME_HERE -> {
                String why = op == ApPayloads.HOME_HERE ? ap.markHere(c)
                        : data == null ? "message.wmd.ap.home_bad" : ap.markMap(sl, data.getDouble("x"), data.getDouble("z"), data.getDouble("hdg"), data.getDouble("len"));
                sp.displayClientMessage(Component.translatable(why == null ? "message.wmd.ap.home_set" : why), true);
                click(sl, why == null ? 1.2F : 0.6F);
                setChanged();
            }
            case ApPayloads.HOME_CLEAR -> { ap.clearHome(); sp.displayClientMessage(Component.translatable("message.wmd.ap.home_cleared"), true); click(sl, 0.7F); setChanged(); }
            case ApPayloads.PHOTO -> {
                if (data != null && !data.isEmpty()) ap.apply(data);
                String why = null;
                if (arg == 0) ap.photo = false;
                else {
                    why = photoCapable() ? ap.engagePhoto(c) : "message.wmd.ap.photo_no";
                    if (why == null) photoMarks = 0;
                    else Wmd.LOGGER.info("[ap] {} photo run refused: {}", ship.toString().substring(0, 8), why);
                }
                sp.displayClientMessage(Component.translatable(why != null ? why : arg == 0 ? "message.wmd.ap.photo_off" : "message.wmd.ap.photo_on"), true);
                click(sl, why == null ? 1.2F : 0.6F);
                setChanged();
                sync();
            }
            default -> { }
        }
        if (op != ApPayloads.QUICK) {
            CompoundTag st = ap.screenTag(c);
            st.putBoolean("phOk", photoCapable()); st.putInt("phPct", ap.photoPct()); st.putInt("phN", photoMarks);
            PacketDistributor.sendToPlayer(sp, new ApPayloads.State(worldPosition, st));
        }
    }

    private int photoMarks;

    boolean photoCapable() { return framed && frameType == AirframeType.SR71 && !frameUpgrades.contains(AirframeUpgrade.YF12_ID + ","); }

    private void photoTick(ServerLevel sl) {
        if (!photoCapable()) { ap.photo = false; return; }
        Vec3 e = eye();
        if (!ap.inPhotoArea(e.x, e.z)) return;
        List<ServerPlayer> crew = JetDamage.crew(sl, ship);
        if (e.y < Balance.PHOTO_MIN_ALT) {
            for (ServerPlayer p : crew) p.displayClientMessage(Component.translatable("message.wmd.jet.photo_low", Balance.PHOTO_MIN_ALT, (int) Math.floor(e.y)), true);
            return;
        }
        photoMarks += PhotoIntel.photograph(sl, getOwnerId(), e.x, e.z, Balance.PHOTO_SWATH);
        int pct = ap.photoCover(e.x, e.z);
        setChanged();
        boolean done = pct >= 95;
        for (ServerPlayer p : crew) {
            p.displayClientMessage(Component.translatable("message.wmd.jet.photo_run", pct, photoMarks), true);
            if (done) p.sendSystemMessage(Component.translatable("message.wmd.jet.photo_done", photoMarks));
        }
        if (done) ap.photo = false;
    }

    Vec3[] axesPlot() {
        Vec3 a = plotPoint(SEAT_X, 0.5, 0.0), b = plotPoint(SEAT_X, 0.5, 1.0), r0 = plotPoint(1.0, 0.5, 0.0), r1 = plotPoint(0.0, 0.5, 0.0);
        return new Vec3[] { b.subtract(a).normalize(), r1.subtract(r0).normalize() };
    }

    private Vec3 nose() { double[] a = worldPoint(SEAT_X, 1.0, 0.0), b = worldPoint(SEAT_X, 1.0, 1.0); return new Vec3(b[0] - a[0], b[1] - a[1], b[2] - a[2]).normalize(); }
    private Vec3 eye() { double[] a = worldPoint(SEAT_X, 1.4, SEAT_Z0); return new Vec3(a[0], a[1], a[2]); }

    private Vec3 armCue(ServerLevel sl, Vec3 from, Vec3 dir) {
        long now = sl.getGameTime();
        if (now - armCueAt >= ARM_CUE_TICKS || now < armCueAt) {
            armCueAt = now;
            BlockPos e = AirStations.armEmitter(sl, from, dir, getOwnerId(), ship, sea ? null : lockId);
            armCuePos = e == null ? null : SableBridge.worldPos(sl, e);
        }
        return armCuePos;
    }

    static final int ARM_CUE_TICKS = 10;
    private long armCueAt = Long.MIN_VALUE / 2;

    private boolean irLock;
    private Vec3 armCuePos;

    private static double offAxis(Vec3 from, Vec3 nose, Vec3 to) {
        Vec3 d = to.subtract(from);
        double l = d.length();
        return l < 1.0E-6 ? 0.0 : Math.toDegrees(Math.acos(Mth.clamp(d.dot(nose) / l, -1.0, 1.0)));
    }

    NoseRadarBlockEntity noseRadar(ServerLevel sl) { return ship == null || !AirGate.on() ? null : NoseRadars.of(sl, ship); }

    private void radar(ServerLevel sl, long now) {
        if (!AirGate.on()) return;
        NoseRadarBlockEntity nr = noseRadar(sl);
        boolean on = avionics && nr != null && nr.on();
        if (on != radarOn) { radarOn = on; sync(); }

        if (dlId != null && (!avionics || !AirMissiles.datalink(sl, getOwnerId(), dlId, now) || Cloak.hidden(sl, dlId))) dlId = null;
        if (irLock) {
            AirPicture.Aircraft t = lockId == null ? null : AirPicture.get(sl, lockId);
            Vec3 me = eye();
            if (!avionics || t == null || Cloak.hidden(sl, lockId) || offAxis(me, nose(), t.pos()) > Balance.JETUP_IRST_CONE
                    || t.pos().distanceTo(me) > Balance.JETUP_IRST_RANGE || !JetDamage.has(sl, ship, AirframeUpgrade.INFRARED)) { lockId = null; irLock = false; }
            return;
        }
        if (!on) { if (lockId != null) { lockId = null; if (nr != null) nr.track(null); } return; }
        if (lockId == null) return;
        if (sea) {
            Vec3 sp = AntiShipMissiles.seaKeep(sl, nr, lockId, ship, getOwnerId());
            if (sp != null) nr.track(sp); else { lockId = null; nr.track(null); }
            return;
        }
        Vec3 at = nr.at();
        AirPicture.Aircraft t = AirPicture.get(sl, lockId);
        boolean keep = t != null && !Cloak.hidden(sl, lockId) && offAxis(at, nr.boresight(), t.pos()) <= Math.min(Balance.COCKPIT_LOCK_KEEP, nr.lockGimbal()) && t.pos().distanceTo(at) <= AirJam.lockRange(sl, lockId, nr.lockRange());
        if (keep) { Rwr.lock(sl, lockId, at, getOwnerId(), "nose", worldPosition.asLong(), now); nr.track(t.pos()); }
        else { lockId = null; nr.track(null); }
    }

    private void nextLock(ServerLevel sl) {
        if (!AirGate.on() || !avionics) return;
        NoseRadarBlockEntity nr = noseRadar(sl);
        if (nr == null || !nr.on()) {
            if (nextInfrared(sl)) return;
            lockId = null; irLock = false; nextDatalink(sl); return;
        }
        irLock = false;
        Vec3 at = nr.at(), n = nr.boresight();
        double cone = Math.min(Balance.COCKPIT_LOCK_CONE, nr.lockGimbal());
        if (sea) {
            List<UUID> ships = AntiShipMissiles.seaContacts(sl, nr, ship, getOwnerId(), cone);
            if (ships.isEmpty()) { lockId = null; nr.track(null); return; }
            int k = 0;
            for (int i = 0; i < ships.size(); i++) if (ships.get(i).equals(lockId)) { k = (i + 1) % ships.size(); break; }
            lockId = ships.get(k);
            SableBridge.ShipInfo si = SableBridge.shipInfo(sl, lockId);
            nr.track(si == null ? null : si.worldCenter());
            return;
        }
        List<AirPicture.Seen> in = new ArrayList<>();
        for (AirPicture.Seen s : nr.seenInCone())
            if (offAxis(at, n, s.a().pos()) <= cone && s.a().pos().distanceTo(at) <= AirJam.lockRange(sl, s.a().id(), nr.lockRange())) in.add(s);
        in.sort((x, y) -> Double.compare(x.dist(), y.dist()));
        if (in.isEmpty()) { lockId = null; nr.track(null); nextDatalink(sl); return; }
        int idx = 0;
        for (int i = 0; i < in.size(); i++) if (in.get(i).a().id().equals(lockId)) { idx = (i + 1) % in.size(); break; }
        lockId = in.get(idx).a().id();
        dlId = null;
        nr.track(in.get(idx).a().pos());
    }

    private boolean nextInfrared(ServerLevel sl) {
        if (!AirGate.on() || !JetDamage.has(sl, ship, AirframeUpgrade.INFRARED)) return false;
        Vec3 me = eye(), n = nose();
        List<AirPicture.Seen> in = new ArrayList<>();
        for (AirPicture.Seen s : AirPicture.seenFrom(sl, me, Balance.JETUP_IRST_RANGE, ship))
            if (!Cloak.hidden(sl, s.a().id()) && offAxis(me, n, s.a().pos()) <= Balance.JETUP_IRST_CONE && s.a().pos().distanceTo(me) <= Balance.JETUP_IRST_RANGE) in.add(s);
        if (in.isEmpty()) return false;
        in.sort((x, y) -> Double.compare(x.dist(), y.dist()));
        int idx = 0;
        for (int i = 0; i < in.size(); i++) if (in.get(i).a().id().equals(lockId)) { idx = (i + 1) % in.size(); break; }
        lockId = in.get(idx).a().id();
        irLock = true;
        dlId = null;
        return true;
    }

    private void nextDatalink(ServerLevel sl) {
        long now = sl.getGameTime();
        Vec3 me = eye();
        List<UUID> c = new ArrayList<>();
        java.util.Map<UUID, Double> dist = new java.util.HashMap<>();
        for (UUID id : TrackNet.trackedBy(sl, getOwnerId(), now)) {
            if (id.equals(ship) || Cloak.hidden(sl, id)) continue;
            SableBridge.ShipInfo si = SableBridge.shipInfo(sl, id);
            if (si == null) continue;
            double d = si.worldCenter().distanceTo(me);
            if (d > Balance.AAM_RANGE[AirMissiles.HEAVY] * (JetDamage.has(sl, ship, AirframeUpgrade.SATELLITE) ? Balance.JETUP_SAT_RANGE : 1.0)) continue;
            c.add(id); dist.put(id, d);
        }
        if (c.isEmpty()) { dlId = null; return; }
        c.sort((x, y) -> Double.compare(dist.get(x), dist.get(y)));
        int k = 0;
        for (int i = 0; i < c.size(); i++) if (c.get(i).equals(dlId)) { k = (i + 1) % c.size(); break; }
        dlId = c.get(k);
    }

    private UUID target() { return lockId != null ? lockId : dlId; }

    private UUID getOwnerId() { return this instanceof Owned o ? o.getOwner() : null; }

    private void hud(ServerLevel sl) {
        double[] a = worldPoint(SEAT_X, 0.5, 0.0), b = worldPoint(SEAT_X, 0.5, 1.0), u0 = worldPoint(SEAT_X, 0.0, 0.0), u1 = worldPoint(SEAT_X, 1.0, 0.0),
                r0 = worldPoint(1.0, 0.5, 0.0), r1 = worldPoint(0.0, 0.5, 0.0);
        Vec3 f = new Vec3(b[0] - a[0], b[1] - a[1], b[2] - a[2]).normalize(), up = new Vec3(u1[0] - u0[0], u1[1] - u0[1], u1[2] - u0[2]).normalize(),
                right = new Vec3(r1[0] - r0[0], r1[1] - r0[1], r1[2] - r0[2]).normalize();
        float heading = (float) ((Math.toDegrees(Math.atan2(f.x, -f.z)) + 360.0) % 360.0);
        float pitchDeg = (float) Math.toDegrees(Math.asin(Mth.clamp(f.y, -1.0, 1.0)));
        float rollDeg = (float) Math.toDegrees(Math.atan2(-right.y, up.y));
        SableBridge.ShipInfo info = ship == null ? null : SableBridge.shipInfo(sl, ship);
        Vec3 v = info == null ? Vec3.ZERO : info.linearVelocity();
        Vec3 at = eye();
        int ground = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
        float agl = (float) (at.y - ground);
        ShipControl.Answer ans = ship == null ? null : ShipControl.answerOf(sl, ship);
        ShipControl.Order o = ship == null ? null : ShipControl.newest(sl, ship);
        Vec3 lock = null;
        int stnKind = -2, stnCount = 0;
        Vec3 aim = null, lead = null, lockVel = null;
        int pip = 0;
        boolean armNone = false;
        int[] cm = { 0, 0 };
        int gunRounds = -1;
        int gear = -1;
        long pod = CockpitHudPayload.NONE;
        Vec3 spot = null;
        boolean podMem = false;
        double[] bcn = null;
        if (AirGate.on() && ship != null) {
            gear = LandingGearBlockEntity.stateAboard(sl, ship);
            BlockPos pp = TargetingPodBlockEntity.podAboard(sl, ship);
            if (pp != null) { pod = pp.asLong(); spot = TargetingPodBlockEntity.spotAboard(sl, ship); podMem = spot != null && TargetingPodBlockEntity.memAboard(sl, ship); }
            bcn = DeckLightBlockEntity.beaconFor(sl, at);
        }
        if (AirGate.on() && ship != null && sl.getGameTime() % 10 == 0) { p7Refuel = refuelState(sl); p7Hook = hookState(sl); b5Ramp = CargoRampBlockEntity.hudAboard(sl, ship); }
        int sys = 0;
        float fuel = Float.NaN;
        if (AirGate.on() && ship != null) {
            int[] e = AirEngineBlockEntity.systemsAboard(sl, ship);
            sys = CockpitHudPayload.packSys(DragChuteBlockEntity.stateAboard(sl, ship), ShipModes.hover(ship), e[0], e[1], e[2], e[3], e[4])
                    | CockpitHudPayload.packP7(p7Refuel, p7Hook) | CockpitHudPayload.packRamp(b5Ramp);
            int[] fu = PowerCoreBlockEntity.fuelOf(sl, ship);
            if (fu[1] > 0) fuel = fu[0] / (float) fu[1];
        }
        if (AirGate.on()) {
            if (lockId != null && sea) { SableBridge.ShipInfo si = SableBridge.shipInfo(sl, lockId); if (si != null) lock = si.worldCenter(); else lockId = null; }
            else if (lockId != null) { AirPicture.Aircraft t = AirPicture.get(sl, lockId); if (t != null) { lock = t.pos(); lockVel = t.vel(); } else lockId = null; }
            else if (dlId != null) { SableBridge.ShipInfo si = SableBridge.shipInfo(sl, dlId); if (si != null) lock = si.worldCenter(); else dlId = null; }
            List<Object> wl = ship == null ? List.of() : weaponList(sl);
            stnCount = wl.size();
            Object sel = station < wl.size() ? wl.get(station) : null;
            if (ship != null) gunRounds = GunPodBlockEntity.roundsAboard(sl, ship);
            if (sel == GUN_ENTRY) stnKind = gunRounds > 0 ? AirStores.GUN : -1;
            else if (sel == RKT_ENTRY) stnKind = rocketPods(sl).isEmpty() ? -1 : AirStores.ROCKET;
            else if (sel instanceof AirStations.Station s1) stnKind = s1.loaded();
            boolean grpSel = station < LoadoutPlan.GROUPS && FiringGroups.configured(loadout, station);
            int gk = grpSel ? FiringGroups.hudKind(sl, ship, loadout, station) : -2; if (gk != -2) stnKind = gk;
            if (ship != null) cm = CountermeasureDispenserBlockEntity.loadOn(sl, ship);
            if (avionics && AirStores.isBomb(stnKind)) {
                Vec3 from = sel instanceof AirStations.Station s2 ? SableBridge.worldPos(sl, s2.stationPos()) : at;
                aim = AirStores.bombImpact(sl, stnKind, from == null ? at : from.add(0.0, -0.6, 0.0), v.scale(1.0 / 20.0), getOwnerId(), ship);
            }
            if (avionics && stnKind == AirMissiles.ARM && ship != null) {
                Vec3 from = sel instanceof AirStations.Station s4 ? SableBridge.worldPos(sl, s4.stationPos()) : at;
                aim = armCue(sl, from == null ? at : from, f);
                if (aim == null) armNone = true;
            }
            if (avionics && stnKind == AirStores.ROCKET && ship != null) {
                List<RocketPodBlockEntity> rk = sel == RKT_ENTRY ? rockets(sl) : List.of();
                if (sel == RKT_ENTRY && rk.isEmpty()) rk = rocketPods(sl);
                AirStations.Station rs = grpSel ? FiringGroups.firstLoaded(sl, ship, loadout, station) : !rk.isEmpty() ? rk.get(Math.floorMod(rktTurn, rk.size()))
                        : sel instanceof AirStations.Station s3 ? s3 : null;
                if (rs instanceof RocketPodBlockEntity rp) {
                    Vec3[] air = lock != null && lockVel != null ? rp.airPipper(sl, lock, lockVel) : null;
                    if (air != null) { aim = air[0]; lead = air[1]; pip |= CockpitHudPayload.F_PIP_AIR; }
                    else aim = rp.pipper(sl);
                }
            }
            if (avionics && stnKind == AirStores.GUN && ship != null) {
                Object[] gp = GunPodBlockEntity.pipper(sl, ship, lock);
                if (gp != null) {
                    aim = (Vec3) gp[0];
                    int k = (Integer) gp[1];
                    if (k == 1) pip |= CockpitHudPayload.F_PIP_HIT;
                    if (k >= 2) pip |= CockpitHudPayload.F_PIP_AIR;
                }
            }
        }
        int flags = (avionics ? CockpitHudPayload.F_POWER : 0) | (ship != null ? CockpitHudPayload.F_SHIP : 0) | (radarOn ? CockpitHudPayload.F_RADAR : 0)
                | (ab ? CockpitHudPayload.F_AB : 0) | (ejected ? CockpitHudPayload.F_EJECTED : 0) | (tandem() || deck() || b2() ? CockpitHudPayload.F_TANDEM : 0)
                | (o != null && worldPosition.equals(o.from()) ? CockpitHudPayload.F_CONTROL : 0) | (noseRadar(sl) == null ? CockpitHudPayload.F_NORADAR : 0)
                | (AirGate.on() && ship != null && AirJam.on(sl, ship) ? CockpitHudPayload.F_JAM : 0)
                | (AirGate.on() && ship != null && CraftShield.up(sl, ship) ? CockpitHudPayload.F_SHIELD : 0)
                | (AirGate.on() && lockId != null && AirJam.on(sl, lockId) ? CockpitHudPayload.F_LOCKJAM : 0)
                | (AirStations.agmGps(ship) ? CockpitHudPayload.F_AGMGPS : 0)
                | (sea && radarOn ? CockpitHudPayload.F_SEA : 0)
                | pip
                | (podMem ? CockpitHudPayload.F_PODMEM : 0)
                | (armNone ? CockpitHudPayload.F_ARM_NONE : 0)
                | (lockId == null && dlId != null ? CockpitHudPayload.F_DATALINK : 0)
                | (avionics && stnKind == AirMissiles.HEAT && AirStations.heatPick(sl, at, f, ship) != null ? CockpitHudPayload.F_GROWL : 0);
        AwacsContactsPayload awacs = (avionics && ship != null && ModWingBlockEntity.hasAwacs(sl, ship))
                ? new AwacsContactsPayload(ship, ModWingBlockEntity.awacsPlayers(sl, ship, at, Balance.AWACS_PLAYER_RANGE)) : null;
        Ccrp.Solution solution = ccrp(sl);
        for (int i = 0; i < seats(); i++) {
            ServerPlayer p = occupant(sl, i);
            if (p == null) continue;
            PacketDistributor.sendToPlayer(p, new CockpitHudPayload(worldPosition, i, flags, heading, pitchDeg, rollDeg, (float) v.horizontalDistance(), (float) v.y,
                    (float) at.y, agl, throttle, ans == null ? 0 : ans.engines(), ans == null ? 0 : ans.running(), station,
                    lock == null ? Float.NaN : (float) lock.x, lock == null ? 0.0F : (float) lock.y, lock == null ? 0.0F : (float) lock.z,
                    lock == null ? 0.0F : (float) lock.distanceTo(at), stnKind, stnCount, cm[0], cm[1], gunRounds, gear, pod,
                    spot == null ? Float.NaN : (float) spot.x, spot == null ? 0.0F : (float) spot.y, spot == null ? 0.0F : (float) spot.z,
                    bcn == null ? Float.NaN : (float) bcn[0], bcn == null ? 0.0F : (float) bcn[1], bcn == null ? 0.0F : (float) bcn[2], sys, fuel,
                    aim == null ? Float.NaN : (float) aim.x, aim == null ? 0.0F : (float) aim.y, aim == null ? 0.0F : (float) aim.z,
                    lead == null ? Float.NaN : (float) lead.x, lead == null ? 0.0F : (float) lead.y, lead == null ? 0.0F : (float) lead.z));
            if (awacs != null) PacketDistributor.sendToPlayer(p, awacs);
            if (solution != null) PacketDistributor.sendToPlayer(p, new CcrpPayload(worldPosition, solution.target().x, solution.target().y, solution.target().z,
                    (float) solution.along(), (float) solution.cross(), (float) solution.secs(), (float) solution.reach(), solution.source()));
        }
    }

    private void bell(ServerLevel sl, long now) {
        if (!AirGate.on() || ship == null || now - bellAt < Balance.FDK_BELL_TICKS) return;
        bellAt = now;
        sl.playSound(null, worldPosition, WmdSounds.BAILOUT_BELL.get(), SoundSource.BLOCKS, Balance.SND_MECH, 1.0F);
        for (ServerPlayer p : sl.players())
            if (ship.equals(SableBridge.shipUnder(p)) || (p.getVehicle() != null && ship.equals(SableBridge.shipUnder(p.getVehicle()))))
                p.displayClientMessage(Component.translatable("message.wmd.fdk.bail_out").withStyle(net.minecraft.ChatFormatting.RED), true);
    }

    void eject(ServerLevel sl) {
        if (ejected) return;
        ejected = true;
        lockId = null;
        dlId = null;
        MusicTriggersHook.fire(sl, "wmd:eject", BlockPos.containing(SableBridge.toWorld(sl, net.minecraft.world.phys.Vec3.atCenterOf(getBlockPos()))));
        Vec3 up = upVec(), vel = shipVel(sl);
        AirframeType.Cabin cab = cabin();
        Vec3 canopyAt = cab != null ? cabinPoint(0.0, cab.canopyY(), cab.canopyZ()) : b2() ? plotPoint(SEAT_X, B2_CANOPY_Y, B2_CANOPY_Z) : modular() ? plotPoint(SEAT_X, MOD_CANOPY_Y, kit() == KIT_TANDEM ? 1.5 : MOD_CANOPY_Z) : plotPoint(SEAT_X, 1.2, SEAT_Z0 + (tandem() ? 1.0 : 0.6));
        EjectedCanopyEntity c = new EjectedCanopyEntity(AirBlocks.EJECTED_CANOPY.get(), sl);
        Vec3 cw = SableBridge.toWorld(sl, canopyAt);
        c.modular(modular());
        c.kit(cab != null ? cab.canopyKit() : kit());
        c.setup(tandem(), tint, cw, vel.add(up.scale(Balance.EJECT_CANOPY_KICK)).add(nose().scale(-0.25)), Machines.dirToWorld(facing(), Machines.mount(getBlockState()), Direction.SOUTH).toYRot());
        sl.addFreshEntity(c);
        for (int i = 0; i < seats(); i++) {
            ServerPlayer p = occupant(sl, i);
            if (p == null) continue;
            Vec3 at = SableBridge.toWorld(sl, seatPoint(i)).add(up.scale(0.3));
            p.stopRiding();
            EjectionSeatEntity s = new EjectionSeatEntity(AirBlocks.EJECTION_SEAT.get(), sl);
            s.modular(modular());
            s.kit(cab != null ? cab.seatKit() : kit());
            s.setup(tandem(), (tandem() || b2()) && i == 1, at, vel.add(up.scale(Balance.EJECT_KICK)), p.getYRot(), up);
            sl.addFreshEntity(s);
            p.startRiding(s, true);
        }
        sl.playSound(null, worldPosition, WmdSounds.EJECT_BLAST.get(), SoundSource.BLOCKS, Balance.SND_RELEASE, 1.0F);
        sl.playSound(null, worldPosition, WmdSounds.SEAT_ROCKET.get(), SoundSource.BLOCKS, Balance.SND_RELEASE, 1.0F);
        AirFxPayload.send(sl, cw, Balance.AIRFX_R, new AirFxPayload(AirFxPayload.EJECT, ship, cw, up, Vec3.ZERO, 1.0F));
        JetFx.burst(sl, cw, 1.5);
        sl.sendParticles(WmdParticles.JET_SMOKE.get(), cw.x, cw.y, cw.z, 12, 0.5, 0.3, 0.8, 0.05);
        sync();
    }

    void refit(ServerPlayer p) {
        if (!(getLevel() instanceof ServerLevel sl) || !ejected) return;
        ejected = false;
        sl.playSound(null, worldPosition, WmdSounds.CANOPY_CLOSE.get(), SoundSource.BLOCKS, Balance.SND_MECH, 0.8F);
        p.displayClientMessage(Component.translatable("message.wmd.cockpit.refit"), true);
        sync();
    }

    private Vec3 upVec() { double[] a = worldPoint(SEAT_X, 0.0, 0.0), b = worldPoint(SEAT_X, 1.0, 0.0); return new Vec3(b[0] - a[0], b[1] - a[1], b[2] - a[2]).normalize(); }

    private Vec3 shipVel(ServerLevel sl) {
        SableBridge.ShipInfo info = ship == null ? null : SableBridge.shipInfo(sl, ship);
        return info == null ? Vec3.ZERO : info.linearVelocity().scale(1.0 / 20.0);
    }

    int cycleTint() { tint = (tint + 1) % 3; sync(); return tint; }
    public int tintShown() { return cTint; }
    public boolean ejectedShown() { return cEjected; }

    @Override public CopycatHull hull() { return hull; }
    @Override public void hullChanged() { sync(); }
    public BlockState copyShown() { return hull.shown(); }

    @Override
    public List<net.minecraft.world.item.ItemStack> takeUpgrades() {
        List<net.minecraft.world.item.ItemStack> l = super.takeUpgrades();
        net.minecraft.world.item.ItemStack s = hull.take();
        if (!s.isEmpty()) l.add(s);
        return l;
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel sl && ship != null) ShipControl.withdraw(sl, ship, worldPosition);
        super.setRemoved();
    }

    private void sync() {
        sentAvionics = avionics; sentPitch = pitch; sentRoll = roll; sentThr = throttle; sentYaw = yaw;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    static void clientTickCockpit(Level lv, BlockPos pos, BlockState state, JetCockpitBlockEntity be) {
        ProcessUnitBlockEntity.clientTick(lv, pos, state, be);
        if (be.framedShown() && JetFrames.installed(be.frameType())) JetFrames.cover(be);
        be.pPitch = be.cPitch; be.pRoll = be.cRoll; be.pThr = be.cThr; be.pCanopyK = be.canopyK; be.pHudK = be.hudK;
        float k = 1.0F / 3.0F;
        be.cPitch += (be.tPitch - be.cPitch) * k;
        be.cRoll += (be.tRoll - be.cRoll) * k;
        be.cThr += (be.tThr - be.cThr) * 0.25F;
        be.pYaw = be.cYaw; be.cYaw += (be.tYaw - be.cYaw) * k;
        be.pSlide0 = be.slide0; be.pSlide1 = be.slide1;
        be.slide0 = ScrewPropellerBlockEntity.approach(be.slide0, be.cPilot ? 1.0F : 0.0F, 1.0F / 10.0F);
        be.slide1 = ScrewPropellerBlockEntity.approach(be.slide1, be.cCopilot ? 1.0F : 0.0F, 1.0F / 10.0F);
        be.canopyK = ScrewPropellerBlockEntity.approach(be.canopyK, be.cPilot ? 0.0F : 1.0F, 1.0F / 24.0F);
        be.hudK = ScrewPropellerBlockEntity.approach(be.hudK, be.cAvionics ? 1.0F : 0.0F, 1.0F / 20.0F);
        if (be.cRadar && be.cAvionics) be.sweepT += 1.0;

        if (be.cTip != null) {
            float[] t = be.cTip;
            WingTrails.feed(lv, pos, be.tipPlot(t[0], t[1], t[2]), be.tipPlot(t[3], t[4], t[5]));
        }
    }

    private double[] tipPlot(float lx, float ly, float lz) {
        Vec3 p = plotPoint(lx, ly, lz);
        return new double[] { p.x, p.y, p.z };
    }

    float canopyShown(float pt) { return ease(Mth.lerp(pt, pCanopyK, canopyK)); }

    float stickPitchShown(float pt) { return Mth.lerp(pt, pPitch, cPitch); }
    float stickRollShown(float pt) { return Mth.lerp(pt, pRoll, cRoll); }
    float throttlePxShown(float pt) { return cAb ? AB_PX : THROTTLE_PX * Mth.clamp(Mth.lerp(pt, pThr, cThr), 0.0F, 1.0F); }

    boolean autopilotShown() { return cAp; }

    boolean hudLitShown() { return hudK > 0.5F; }

    private static float ease(float x) { x = Mth.clamp(x, 0.0F, 1.0F); return x * x * (3.0F - 2.0F * x); }

    @Override
    public void ccAnimate(CcBones model, double tt, float partialTick) {
        float rx = ScrewPropellerBlockEntity.RX, rz = ScrewPropellerBlockEntity.RZ;
        float pi = Mth.lerp(partialTick, pPitch, cPitch), ro = Mth.lerp(partialTick, pRoll, cRoll);
        float nose = b2() ? -1.0F : 1.0F;
        model.getBone("stick").ifPresent(b -> { b.setRotX((float) Math.toRadians(STICK_DEG * pi) * rx * nose); b.setRotZ((float) Math.toRadians(STICK_DEG * ro) * rz * nose); });
        float th = Mth.lerp(partialTick, pThr, cThr);
        float slide = cAb ? AB_PX : THROTTLE_PX * Mth.clamp(th, 0.0F, 1.0F);
        model.getBone("throttle").ifPresent(b -> b.setPosZ(slide * nose));
        float c = ease(Mth.lerp(partialTick, pCanopyK, canopyK));
        model.getBone("canopy").ifPresent(b -> { b.setHidden(cEjected); b.setRotX((float) Math.toRadians(-CANOPY_DEG * c) * rx); });

        model.getBone("canopy_m").ifPresent(b -> { b.setHidden(cEjected); b.setRotX((float) Math.toRadians(CANOPY_DEG * c) * rx); });
        if (modular()) for (String s : new String[] { "ribs_inner", "stub_jagged" }) model.getBone(s).ifPresent(b -> b.setHidden(!(cEjected && s.equals("ribs_inner"))));
        model.getBone("glass").ifPresent(b -> b.setHidden(cEjected));
        model.getBone("seat").ifPresent(b -> b.setHidden(cEjected));
        model.getBone("seat2").ifPresent(b -> b.setHidden(cEjected));
        if (b2()) {
            final boolean gear = aboard(LandingGearBlock.class, 0, 0, 2), bayL = aboard(WeaponsBayBlock.class, 1, 0, 2), bayR = aboard(WeaponsBayBlock.class, -1, 0, 2);
            model.getBone("gear_cover").ifPresent(b -> b.setHidden(gear));
            model.getBone("bay_cover_l").ifPresent(b -> b.setHidden(bayL));
            model.getBone("bay_cover_r").ifPresent(b -> b.setHidden(bayR));
            model.getBone("bay_nose_l").ifPresent(b -> b.setHidden(!bayL));
            model.getBone("bay_nose_r").ifPresent(b -> b.setHidden(!bayR));
        }
        boolean lit = Mth.lerp(partialTick, pHudK, hudK) > 0.5F || (hudK > 0.05F && ((long) (tt * 3)) % 2 == 0);
        for (String s : new String[] { "mfd_l", "mfd_r", "hud", "wso" }) model.getBone(s).ifPresent(b -> b.setHidden(!lit));
        if (deck()) {
            float ya = Mth.lerp(partialTick, pYaw, cYaw);
            for (String sd : new String[] { "l", "r" }) {
                model.getBone("yoke_" + sd).ifPresent(b -> b.setRotX((float) Math.toRadians(YOKE_DEG * pi) * rx));
                model.getBone("wheel_" + sd).ifPresent(b -> b.setRotZ((float) Math.toRadians(-WHEEL_DEG * ro) * rz));
                model.getBone("ped_" + sd + "1").ifPresent(b -> b.setRotX((float) Math.toRadians(PEDAL_DEG * ya) * rx));
                model.getBone("ped_" + sd + "2").ifPresent(b -> b.setRotX((float) Math.toRadians(-PEDAL_DEG * ya) * rx));
            }
            float th2 = Mth.clamp(Mth.lerp(partialTick, pThr, cThr), 0.0F, 1.0F);
            for (int k2 = 0; k2 < 4; k2++) model.getBone("lever" + k2).ifPresent(b -> b.setRotX((float) Math.toRadians(LEVER_DEG * (1.0F - 2.0F * th2)) * rx));
            float s0 = ease(Mth.lerp(partialTick, pSlide0, slide0)), s1 = ease(Mth.lerp(partialTick, pSlide1, slide1));
            model.getBone("seat").ifPresent(b -> b.setPosZ(-Balance.FDK_SEAT_BACK * (1.0F - s0)));
            model.getBone("seat2").ifPresent(b -> b.setPosZ(-Balance.FDK_SEAT_BACK * (1.0F - s1)));
            float wipe = getLevel() != null && getLevel().isRaining() ? (float) (0.5 - 0.5 * Math.cos(tt * 3.4)) : 0.0F;
            model.getBone("wiper_l").ifPresent(b -> b.setRotZ((float) Math.toRadians(WIPER_DEG * wipe) * rz));
            model.getBone("wiper_r").ifPresent(b -> b.setRotZ((float) Math.toRadians(-WIPER_DEG * wipe) * rz));
            model.getBone("ap_screen").ifPresent(b -> b.setHidden(!lit || !cAp));
            model.getBone("overhead").ifPresent(b -> b.setHidden(!lit));
        }
        model.getBone("sweep").ifPresent(b -> b.setRotZ((float) Math.toRadians(30.0 * Math.sin((sweepT + partialTick) * 0.12)) * rz));
        model.getBone("lockbox").ifPresent(b -> b.setHidden(!lit || !cLock || ((long) (tt * 4)) % 2 == 0));
        model.getBone("caution").ifPresent(b -> b.setHidden(!lit || !cWarn || ((long) (tt * 6)) % 2 == 0));
        float arrow = ClientCockpitBridge.threatBearing(worldPosition);
        model.getBone("rwr_arrow").ifPresent(b -> { b.setHidden(!lit || Float.isNaN(arrow)); if (!Float.isNaN(arrow)) b.setRotZ((float) Math.toRadians(-arrow) * rz); });
        if (lit && ClientPodPage.pageOn(this)) {
            model.getBone("mfd_r").ifPresent(b -> b.setHidden(true));
            model.getBone("rwr_arrow").ifPresent(b -> b.setHidden(true));
        }
    }

    private boolean aboard(Class<?> type, int x, int y, int z) {
        return level != null && type.isInstance(level.getBlockState(Machines.toWorld(worldPosition, facing(), Machines.mount(getBlockState()), x, y, z)).getBlock());
    }

    @Override protected List<FluidTank> tanks() { return List.of(); }
    @Override protected List<Fluid> tankFluids() { return List.of(); }
    @Override protected List<String> labelKeys() { return List.of(); }
    @Override protected int rateMbPerTick() { return 1; }
    @Override public PortMap guiPortMap() { return PORT_MAP; }
    private static final PortMap PORT_MAP = new PortMap(0, 1, 2);
    @Override protected SoundEvent runSound() { return WmdSounds.COCKPIT_SWITCH.get(); }
    @Override protected float soundVolume() { return 0.0F; }
    @Override protected BlockPos soundLocal() { return BlockPos.ZERO; }
    @Override public List<Component> guiInfo() { return List.of(); }

    @Override
    public Component status() {
        return Component.translatable("message.wmd.cockpit.status", Math.round(throttle * 100.0F), ab ? " AB" : "", Component.translatable(avionics ? "message.wmd.cockpit.avionics_on" : "message.wmd.cockpit.avionics_off"),
                Component.translatable("gui.wmd.cockpit.tint" + tint), Component.translatable(ejected ? "message.wmd.cockpit.ejected" : "message.wmd.cockpit.armed"));
    }

    @Override protected String detail() { return "thr " + Math.round(throttle * 100) + "%" + (ab ? " AB" : "") + ", pitch " + Math.round(pitch * 100) + "%, roll " + Math.round(roll * 100) + "%" + (ejected ? ", ejected" : ""); }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        put(tag);
        hull.save(tag, registries);
        if (!loadout.isEmpty()) tag.put("wmdLoadout", loadout);
        tag.put("wmdAp", ap.save()); tag.putInt("wmdApMode", ap.mode);
        tag.putLong("jcChg", changed);
        tag.putInt("jcStn", station);
        for (int i = 0; i < 2; i++) if (seatIds[i] != null) tag.putUUID("jcSeat" + i, seatIds[i]);
    }

    private boolean framed;
    private AirframeType frameType = AirframeType.F22;
    private AirframeDamage airframe;
    private String frameUpgrades = "", frameZones = "", frameInfo = "";

    private int boostLeft = -1;
    private boolean boosterGone;

    int wreckAge;

    int gunHits;
    long gunLogAt;
    boolean wreckBlown;
    boolean boosterReady() { return !boosterGone && boostLeft < 0; }
    boolean boosting() { return boostLeft > 0; }
    boolean afterburnerIn() { return ab; }
    void igniteBoosters(int ticks) { boostLeft = ticks; }

    int burnBoosters() {
        if (boostLeft < 0) return -1;
        if (--boostLeft > 0) return boostLeft;
        boostLeft = -1;
        boosterGone = true;
        airframeChanged();
        return 0;
    }

    void refitFrame() {
        if (airframe == null) return;
        airframe.repair();
        airframeChanged();
    }
    boolean boostersGone() { return boosterGone; }
    void refitBoosters() {
        boosterGone = false;
        boostLeft = -1;
        airframeChanged();
    }
    String frameInfoShown() { return frameInfo; }
    boolean framedShown() { return framed; }
    AirframeType frameType() { return frameType; }
    String frameUpgradesShown() { return boosterGone ? frameUpgrades.replace("booster,", "") : frameUpgrades; }
    String frameZonesShown() { return frameZones; }
    AirframeDamage airframe() { return airframe; }

    public static JetCockpitBlockEntity frameAt(Level lv, BlockPos pos) {
        if (!(lv instanceof ServerLevel sl)) return null;
        BlockPos cp = JetDamage.frameCockpitAt(sl, pos);
        return cp != null && sl.getBlockEntity(cp) instanceof JetCockpitBlockEntity c && c.framed ? c : null;
    }

    public String frameNameKey() { return framed ? "gui.wmd.jetcon.p." + frameType.preset : null; }

    void setFramed(AirframeType type, java.util.Set<AirframeUpgrade> fitted) {
        framed = true;
        frameType = type;
        StringBuilder u = new StringBuilder();
        for (AirframeUpgrade x : fitted) u.append(x.id).append(',');
        frameUpgrades = u.toString();
        airframe = new AirframeDamage(type, fitted, new java.util.Random());
        airframeChanged();
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    void applyUpgrades(java.util.Set<AirframeUpgrade> fitted) {
        if (!framed || airframe == null) return;
        boolean hadBoost = airframe.has(AirframeUpgrade.BOOSTERS);
        StringBuilder u = new StringBuilder();
        for (AirframeUpgrade x : fitted) u.append(x.id).append(',');
        frameUpgrades = u.toString();
        airframe.setUpgrades(fitted);
        if (!hadBoost && airframe.has(AirframeUpgrade.BOOSTERS)) boosterGone = false;
        frameInfo = "";
        airframeChanged();
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    long[] readDesignExt(ServerLevel sl) {
        if (!framed) return null;
        long d = JetDesign.cardDesign(frameType);
        if (d < 0L) return null;
        if (airframe != null) {
            if (airframe.has(AirframeUpgrade.FORCE_FIELD) && !frameType.bornShield()) d = JetDesign.Opt.U_SHIELD.set(d, 1);
            if (airframe.has(AirframeUpgrade.TOWED_DECOY)) d = JetDesign.Opt.U_DECOY.set(d, 1);
            if (airframe.has(AirframeUpgrade.VECTORING)) d = JetDesign.Opt.U_VECTOR.set(d, 1);
            if (airframe.has(AirframeUpgrade.ARMOUR)) d = JetDesign.Opt.U_ARMOUR.set(d, 1);
            if (airframe.has(AirframeUpgrade.BOOSTERS)) d = JetDesign.Opt.U_BOOSTER.set(d, 1);
        }
        int ext = 0;
        if (airframe != null) for (JetDesign.Up u : JetDesign.Up.values()) if (airframe.has(u.up)) ext = u.set(ext, true);

        if (frameType.rackX.length > 0) {
            long baseNoRack = JetDesign.Opt.U_RACK.set(d, 0);
            List<JetDesign.Cell> baseCells = JetDesign.cells(baseNoRack, ext);
            for (int rx : frameType.rackX) {
                JetDesign.Cell rc = new JetDesign.Cell("pylon", rx, 0, frameType.rackAt(rx), false, false, false);
                if (!baseCells.contains(rc) && JetDamage.there(sl, JetDamage.at(this, rc), rc)) {
                    d = JetDesign.Opt.U_RACK.set(d, 1);
                    break;
                }
            }
        }

        for (JetDesign.Opt o : JetDesign.LOADOUT) {
            if (!o.applies(d)) continue;
            long offD = o.set(d, o == JetDesign.Opt.PYLONS || o == JetDesign.Opt.GUN ? 1 : 0);
            long onD = o.set(d, o == JetDesign.Opt.PYLONS || o == JetDesign.Opt.GUN ? 0 : 1);
            List<JetDesign.Cell> offCells = JetDesign.cells(offD, ext), onCells = JetDesign.cells(onD, ext);
            boolean hasAny = false;
            for (JetDesign.Cell c : onCells) {
                if (offCells.contains(c)) continue;
                if (JetDamage.there(sl, JetDamage.at(this, c), c)) { hasAny = true; break; }
            }
            d = hasAny ? onD : offD;
        }
        return new long[] { d, JetDesign.clean(d, ext) };
    }

    void airframeChanged() {
        if (airframe == null) return;
        StringBuilder z = new StringBuilder();
        for (AirframeZone a : AirframeZone.values()) {
            int h = airframe.health(a).ordinal();
            if (h == 0 && airframe.hp(a) < airframe.type.hp(a) * Balance.AFD_SHOWN) h = 1;
            z.append((char) ((airframe.burning(a) ? 'a' : '0') + h));
        }
        int shield = airframe.has(AirframeUpgrade.FORCE_FIELD) ? Math.round(airframe.shield() * 10.0F / Balance.AFD_SHIELD) * 10 : -1;
        String info = shield + "," + airframe.extinguishers() + "," + airframe.decoys() + "," + (airframe.goingDown() ? 1 : 0) + "," + (boosterGone ? 1 : 0);
        if (z.toString().equals(frameZones) && info.equals(frameInfo)) return;
        frameZones = z.toString();
        frameInfo = info;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    private void loadFrame(CompoundTag tag, boolean client) {
        if (!tag.contains("jcFrame")) return;
        framed = tag.getBoolean("jcFrame");
        frameType = AirframeType.of(tag.getString("jcType"));
        frameUpgrades = tag.getString("jcUpg");
        frameZones = tag.getString("jcZones");
        frameInfo = tag.getString("jcInfo");
        boosterGone = tag.getBoolean("jcBoost");
        if (!framed || client || !tag.contains("jcDmg")) return;
        java.util.Set<AirframeUpgrade> set = java.util.EnumSet.noneOf(AirframeUpgrade.class);
        for (AirframeUpgrade x : AirframeUpgrade.values()) if (("," + frameUpgrades).contains("," + x.id + ",")) set.add(x);
        airframe = new AirframeDamage(frameType, set, new java.util.Random());
        airframe.load(tag.getString("jcDmg"));
    }

    private void put(CompoundTag tag) {
        tag.putBoolean("jcFrame", framed);
        if (framed) { tag.putString("jcType", frameType.preset); tag.putString("jcUpg", frameUpgrades); tag.putString("jcZones", frameZones); tag.putString("jcInfo", frameInfo); tag.putBoolean("jcBoost", boosterGone); if (airframe != null) tag.putString("jcDmg", airframe.save()); }
        tag.putFloat("jcPit", pitch);
        tag.putFloat("jcRol", roll);
        tag.putFloat("jcThr", throttle);
        tag.putBoolean("jcAb", ab);
        tag.putInt("jcTint", tint);
        tag.putBoolean("jcEj", ejected);
        tag.putBoolean("jcRad", radarOn);
        tag.putBoolean("jcAv", avionics);
        tag.putBoolean("jcP0", manned[0]);
        tag.putBoolean("jcLock", lockId != null);
        tag.putFloat("jcYaw", yaw); tag.putBoolean("jcP1", manned[1]); tag.putBoolean("jcAp", ap.on());
        tag.putBoolean("jcWarn", lockId != null);
        if (nav != null && !navOff) { int[] n = new int[9]; for (int i = 0; i < 9; i++) n[i] = Float.floatToIntBits(nav[i]); tag.putIntArray("jcNav", n); }
        if (nav != null) { int[] n = new int[6]; for (int i = 0; i < 6; i++) n[i] = Float.floatToIntBits(nav[i]); tag.putIntArray("jcTip", n); }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        boolean client = level != null && level.isClientSide;
        hull.load(tag, registries, client);
        loadFrame(tag, client);
        if (tag.contains("wmdLoadout")) loadout = tag.getCompound("wmdLoadout");
        if (tag.contains("wmdAp")) { ap.load(tag.getCompound("wmdAp")); int m = Mth.clamp(tag.getInt("wmdApMode"), Autopilot.OFF, Autopilot.PARKED); ap.mode = m == Autopilot.PARKED ? Autopilot.OFF : m; ap.phase = Autopilot.PH_RETURN; }
        tPitch = tag.getFloat("jcPit"); tRoll = tag.getFloat("jcRol"); tThr = tag.getFloat("jcThr"); cAb = tag.getBoolean("jcAb");
        cTint = Mth.clamp(tag.getInt("jcTint"), 0, 2); cEjected = tag.getBoolean("jcEj"); cRadar = tag.getBoolean("jcRad");
        cAvionics = tag.getBoolean("jcAv"); cPilot = tag.getBoolean("jcP0"); tYaw = tag.getFloat("jcYaw"); cCopilot = tag.getBoolean("jcP1"); cAp = tag.getBoolean("jcAp"); cLock = tag.getBoolean("jcLock"); cWarn = tag.getBoolean("jcWarn");
        int[] nv = tag.getIntArray("jcNav");
        cNav = null;
        if (nv.length == 9) { cNav = new float[9]; for (int i = 0; i < 9; i++) cNav[i] = Float.intBitsToFloat(nv[i]); }
        int[] tv = tag.getIntArray("jcTip");
        cTip = null;
        if (tv.length == 6) { cTip = new float[6]; for (int i = 0; i < 6; i++) cTip[i] = Float.intBitsToFloat(tv[i]); }
        if (client) return;
        pitch = Mth.clamp(tPitch, -1.0F, 1.0F); roll = Mth.clamp(tRoll, -1.0F, 1.0F); throttle = Mth.clamp(tThr, 0.0F, 1.0F); ab = cAb;
        tint = cTint; ejected = cEjected; radarOn = !tag.contains("jcRad") || cRadar;
        changed = tag.getLong("jcChg"); station = Mth.clamp(tag.getInt("jcStn"), 0, Balance.JET_WEAPON_ENTRIES - 1);
        for (int i = 0; i < 2; i++) seatIds[i] = tag.hasUUID("jcSeat" + i) ? tag.getUUID("jcSeat" + i) : null;
        cPitch = pPitch = tPitch; cRoll = pRoll = tRoll; cThr = pThr = tThr;
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        put(tag);
        hull.putSync(tag);
        return tag;
    }
}
