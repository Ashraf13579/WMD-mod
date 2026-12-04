package com.ashraf.wmd;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class RotaryBayBlockEntity extends ProcessUnitBlockEntity implements Owned, CcAnimated, CopycatState.Host, AirStations.Station {

    private static final float DOOR_DEG = 100.0F;
    private static final float TRAVEL = 5.4F;
    private static final String[] KIND_BONES = { "heat", "radar", "arm", "meteor" };

    private static final int[] BONE_KINDS = { AirMissiles.HEAT, AirMissiles.RADAR, AirMissiles.ARM, AirMissiles.METEOR };

    private final OwnerData ownerData = new OwnerData();
    private final CopycatState copycat = new CopycatState();
    private final int[] slots = { -1, -1, -1, -1 };
    private final int[] freqs = { 1, 1, 1, 1 };
    private int index;
    private UUID ship;
    private long doorsAt = Long.MIN_VALUE / 2, doorsUntil = Long.MIN_VALUE / 2;
    private long fireAt = Long.MIN_VALUE / 2;
    private int firedKind = -1;
    private boolean pending;
    private UUID pendTarget;
    private BlockPos pendEmitter;
    private int[] pendGlide;
    private int pendSpot = -1;
    private Vec3 pendGps;
    private String pendGpsLabel = "";
    private UUID[] pendTrack;
    private int fireLag = Balance.WBAY_LAUNCH_DELAY;
    private AirMissiles.LockSource pendLock;
    private float cDrumDeg;
    private double lastT = Double.NaN;

    public RotaryBayBlockEntity(BlockPos pos, BlockState state) {
        super(AirBlocks.ROTARY_BAY_BE.get(), pos, state, 0, 1, 0);
    }

    @Override public UUID getOwner() { return ownerData.id(); }
    @Override public String getOwnerName() { return ownerData.name(); }
    @Override public SecurityData security() { return ownerData.security(); }
    @Override public void claim(Player player) { ownerData.claim(player); sync(); }

    @Override public CopycatState copycat() { return copycat; }
    @Override public void copycatChanged() { sync(); }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    public boolean accepts(int sk) {
        BombType bomb = AirStores.bomb(sk);
        if (bomb != null) return !bomb.heavy;
        return sk == AirMissiles.HEAT || sk == AirMissiles.RADAR || sk == AirMissiles.ARM || sk == AirMissiles.METEOR
                || sk == AirMissiles.AGM || sk == AirMissiles.AGM_FF || sk == AirStores.ASHM;
    }

    boolean cycling() { return pending; }

    void openForStick(ServerLevel sl, int ticks) {
        long now = sl.getGameTime();
        if (now >= doorsUntil) { doorsAt = now; sl.playSound(null, worldPosition, WmdSounds.BAY_HOOD.get(), SoundSource.BLOCKS, Balance.SND_MECH, 1.0F); }
        doorsUntil = Math.max(doorsUntil, now + ticks + Balance.WBAY_DOOR_HOLD);
        sync();
    }

    int bombRun() {
        int n = 0;
        for (int s : slots) {
            if (s < 0) continue;
            if (!AirStores.isBomb(s)) return 1;
            n++;
        }
        return n;
    }

    int lagNow() {
        long now = level != null ? level.getGameTime() : 0L;
        boolean open = now < doorsUntil && now >= doorsAt + Balance.WBAY_DOOR_TICKS;
        return open && AirStores.isBomb(loaded()) ? Balance.ROT_BOMB_NEXT : Balance.WBAY_LAUNCH_DELAY;
    }

    int slotKind(int s) { return slots[s]; }

    int topSlot() { return index & 3; }

    float ejectShown(float pt) {
        long now = level != null ? level.getGameTime() : 0L;
        if (firedKind < 0 || now < fireAt || now >= fireAt + fireLag + 6L) return 0.0F;
        float t = (now + pt - fireAt) / (float) Math.max(1, fireLag);
        return t <= 1.0F ? Mth.clamp(t * 1.4F - 0.3F, 0.0F, 1.0F) : Mth.clamp(1.0F - (t - 1.0F) * 3.0F, 0.0F, 1.0F);
    }

    int firedKind() { return firedKind; }

    public int count() {
        int c = 0;
        for (int s : slots) if (s >= 0) c++;
        return c;
    }

    private int activeSlot() {
        for (int k = 0; k < 4; k++) {
            int i = (index + k) & 3;
            if (slots[i] >= 0) return i;
        }
        return -1;
    }

    public boolean load(int sk, int freq) {
        if (!accepts(sk)) return false;
        for (int k = 0; k < 4; k++) {
            int i = (index + k) & 3;
            if (slots[i] < 0) {
                slots[i] = sk;
                freqs[i] = freq;
                sync();
                return true;
            }
        }
        return false;
    }

    public ItemStack unload() {
        int i = activeSlot();
        if (i < 0) return ItemStack.EMPTY;
        ItemStack out = AirStores.stack(slots[i], freqs[i]);
        slots[i] = -1;
        freqs[i] = 1;
        sync();
        return out;
    }

    @Override
    public List<ItemStack> takeUpgrades() {
        List<ItemStack> l = super.takeUpgrades();
        ItemStack k = copycat.takeItem();
        if (!k.isEmpty()) l.add(k);
        for (int i = 0; i < 4; i++) {
            if (slots[i] >= 0) {
                ItemStack s = AirStores.stack(slots[i], freqs[i]);
                if (!s.isEmpty()) l.add(s);
                slots[i] = -1;
            }
        }
        return l;
    }

    @Override public int loaded() { int i = activeSlot(); return i < 0 ? -1 : slots[i]; }
    @Override public BlockPos stationPos() { return worldPosition; }
    @Override public boolean exposed(ServerLevel sl) { return sl.getGameTime() < doorsUntil; }

    private Vec3[] axis() {
        double[] a = worldPoint(0.0, -0.35, 1.5), n = worldPoint(0.0, -0.35, 0.5);
        return new Vec3[] { new Vec3(a[0], a[1], a[2]), new Vec3(n[0] - a[0], n[1] - a[1], n[2] - a[2]) };
    }

    @Override
    public String fire(ServerLevel sl, UUID target, AirMissiles.LockSource lock) {
        if (!AirGate.on()) return "air combat is off";
        if (pending) return "rotary launcher cycling";
        int i = activeSlot();
        if (i < 0) return "rotary bay empty";
        if (ship == null) return "not on a jet (a station needs the power core of a Sable ship)";
        if (EmpField.jammed(sl, worldPosition)) return "jammed";
        int kind = slots[i];
        Vec3[] ax = axis();
        Vec3 from = ax[0], dir = ax[1];
        long now = sl.getGameTime();
        BlockPos emitter = null;
        pendGlide = null;
        if (AirStores.isBomb(kind)) {
            int[][] glide = { null };
            String chk = AirStores.bombCheck(sl, kind, getOwner(), ship, from, dir, glide);
            if (chk != null) return chk;
            pendGlide = glide[0];
            target = null;
            lock = null;
        } else if (kind == AirMissiles.AGM) {
            boolean gps = AirStations.agmGps(ship);
            String[] label = { "" };
            pendSpot = gps ? -1 : AirStations.agmSpot(sl, getOwner(), from, dir);
            pendGps = gps ? AirStations.gpsPoint(sl, getOwner(), ship, from, dir, label) : null;
            pendGpsLabel = label[0];
            if (gps ? pendGps == null : pendSpot < 0) return gps ? "no GPS target (pod spot, typed X Z, laser spot or command center target)" : "no laser spot ahead (designate one: targeting pod, laser tripod)";
            target = null;
            lock = null;
        } else if (kind == AirMissiles.AGM_FF) {
            pendTrack = TargetingPodBlockEntity.trackAboard(sl, ship);
            if (pendTrack == null) return AirMissiles.NO_TRACK;
            target = null;
            lock = null;
        } else if (kind == AirStores.ASHM) {
            String pre = AntiShipMissiles.precheck(sl, getOwner());
            if (pre != null) return pre;
            lock = null;
        } else if (kind == AirMissiles.RADAR && lock == null) return "a radar missile needs a radar lock";
        else if (kind == AirMissiles.ARM) {
            emitter = AirStations.armEmitter(sl, from, dir, getOwner(), ship, target);
            if (emitter == null) return "no emitting radar ahead";
        } else if (target == null) {
            AirPicture.Seen s = AirStations.heatPick(sl, from, dir, ship);
            if (s == null) return "no heat lock";
            target = s.a().id();
        }
        if (!ShipPower.draw(this, sl, ship, Balance.STATION_LAUNCH_FE)) return "not enough power";
        fireLag = lagNow();
        index = i;
        if (now >= doorsUntil) doorsAt = now;
        doorsUntil = Math.max(doorsUntil, now + fireLag + Balance.WBAY_DOOR_HOLD);
        fireAt = now;
        firedKind = kind;
        pending = true;
        pendTarget = target;
        pendLock = lock;
        pendEmitter = emitter;
        sl.playSound(null, worldPosition, WmdSounds.BAY_HOOD.get(), SoundSource.BLOCKS, Balance.SND_MECH, 1.0F);
        sync();
        return null;
    }

    @Override
    protected boolean work() {
        if (!(level instanceof ServerLevel sl) || !AirGate.on()) return false;
        long now = sl.getGameTime();
        if (now % Balance.STATION_SHIP_TICKS == 0L) {
            UUID cur = SableBridge.shipIdAt(sl, worldPosition);
            if (!java.util.Objects.equals(cur, ship)) {
                if (ship != null) AirStations.remove(sl, ship, worldPosition);
                ship = cur;
                if (ship != null) AirStations.add(sl, ship, worldPosition);
            }
        }
        if (pending && now >= fireAt + fireLag) {
            pending = false;
            int i = index & 3;
            int kind = slots[i], freq = freqs[i];
            if (kind >= 0) {
                Vec3[] ax = axis();
                SableBridge.ShipInfo si = ship == null ? null : SableBridge.shipInfo(sl, ship);
                Vec3 carrier = si == null ? Vec3.ZERO : ShipDefence.velocity(sl, si);
                String err = AirStores.isBomb(kind) ? AirStores.release(sl, kind, freq, ax[0], carrier, getOwner(), ship, worldPosition, ax[1], pendGlide)
                        : kind == AirStores.ASHM ? AntiShipMissiles.launch(sl, getOwner(), ship, ax[0], ax[1], pendTarget, AirStores.refined(kind, freq), () -> true)
                        : AirMissiles.refinedShot(AirStores.refined(kind, freq), () -> kind == AirMissiles.AGM
                                ? (pendGps != null ? AirMissiles.fireAgmGps(sl, getOwner(), ax[0], ax[1], carrier, ship, pendGps, pendGpsLabel, null)
                                        : AirMissiles.fireAgm(sl, getOwner(), ax[0], ax[1], carrier, ship, pendSpot, null))
                                : kind == AirMissiles.AGM_FF
                                        ? (pendTrack == null ? AirMissiles.NO_TRACK : AirMissiles.fireSeeker(sl, getOwner(), ax[0], ax[1], carrier, ship, pendTrack[0], pendTrack[1], null))
                                        : AirMissiles.fire(sl, kind, getOwner(), ax[0], ax[1], carrier, ship, pendTarget, null, pendEmitter, pendLock, null, ""));
                if (err == null) {
                    slots[i] = -1;
                    freqs[i] = 1;
                    index = (i + 1) & 3;
                    sl.playSound(null, worldPosition, WmdSounds.GEAR_LOCK.get(), SoundSource.BLOCKS, Balance.SND_MECH, 0.85F);
                } else {
                    Wmd.LOGGER.warn("Rotary bay release refused at {}: {}", worldPosition.toShortString(), err);
                }
            }
            firedKind = -1;
            sync();
        }
        return false;
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel sl && ship != null) AirStations.remove(sl, ship, worldPosition);
        super.setRemoved();
    }

    float doorShown(float pt) {
        long now = level != null ? level.getGameTime() : 0L;
        if (now >= doorsUntil) return 0.0F;
        float o = Mth.clamp((now + pt - doorsAt) / (float) Balance.WBAY_DOOR_TICKS, 0.0F, 1.0F);
        float c = Mth.clamp((doorsUntil - (now + pt)) / (float) Balance.WBAY_DOOR_TICKS, 0.0F, 1.0F);
        return Math.min(o, c);
    }

    @Override
    public void ccAnimate(CcBones model, double tt, float pt) {
        long now = level != null ? level.getGameTime() : 0L;
        float open = doorShown(pt);
        final float da = (float) Math.toRadians(DOOR_DEG * open);
        model.getBone("door_l").ifPresent(b -> b.setRotZ(-da));
        model.getBone("door_r").ifPresent(b -> b.setRotZ(da));

        float targetDeg = (index & 3) * -90.0F;
        if (!Double.isNaN(lastT) && tt > lastT) {
            float diff = ((targetDeg - cDrumDeg + 540.0F) % 360.0F) - 180.0F;
            cDrumDeg = (cDrumDeg + diff * (float) Math.min(1.0, 0.22 * (tt - lastT)) + 360.0F) % 360.0F;
        } else if (Double.isNaN(lastT)) {
            cDrumDeg = targetDeg;
        }
        if (Double.isNaN(lastT) || tt > lastT) lastT = tt;
        final float drumRad = (float) Math.toRadians(cDrumDeg);
        model.getBone("drum").ifPresent(b -> b.setRotZ(drumRad));

        final float ej = ejectShown(pt);
        final float e1 = -ej * (TRAVEL / 3.0F), e2 = -ej * (TRAVEL * 2.0F / 3.0F), e3 = -ej * TRAVEL;
        model.getBone("eject_a").ifPresent(b -> b.setPosY(e1));
        model.getBone("eject_b").ifPresent(b -> b.setPosY(e2));
        model.getBone("eject").ifPresent(b -> b.setPosY(e3));

        for (int s = 0; s < 4; s++) {
            int k = (firedKind >= 0 && s == (index & 3) && ej > 0.05F) ? -1 : slots[s];
            for (int m = 0; m < KIND_BONES.length; m++) {
                final boolean show = (k == BONE_KINDS[m]);
                model.getBone("m" + s + "_" + KIND_BONES[m]).ifPresent(b -> b.setHidden(!show));
            }
        }
        for (int m = 0; m < KIND_BONES.length; m++) {
            final boolean show = (firedKind == BONE_KINDS[m] && ej > 0.05F);
            model.getBone("out_" + KIND_BONES[m]).ifPresent(b -> b.setHidden(!show));
        }
        final boolean glowOn = open > 0.1F;
        final boolean hasLoad = count() > 0;
        model.getBone("glow").ifPresent(b -> b.setHidden(!glowOn));
        model.getBone("lamp").ifPresent(b -> b.setHidden(!hasLoad));
    }

    @Override protected List<FluidTank> tanks() { return List.of(); }
    @Override protected List<Fluid> tankFluids() { return List.of(); }
    @Override protected List<String> labelKeys() { return List.of(); }
    @Override protected int rateMbPerTick() { return 0; }
    @Override protected SoundEvent runSound() { return null; }
    @Override protected BlockPos soundLocal() { return new BlockPos(0, 0, 1); }
    @Override protected String detail() { return count() + "/4 loaded"; }

    @Override
    public Component status() {
        return Component.translatable("block.wmd.rotary_bay").append(": " + count() + "/4 loaded");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ownerData.write(tag);
        copycat.save(tag, registries);
        tag.putIntArray("rbSlots", slots);
        tag.putIntArray("rbFreqs", freqs);
        tag.putInt("rbIdx", index);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ownerData.read(tag);
        copycat.load(tag, registries, level != null && level.isClientSide);
        int[] s = tag.getIntArray("rbSlots");
        if (s.length == 4) System.arraycopy(s, 0, slots, 0, 4);
        int[] f = tag.getIntArray("rbFreqs");
        if (f.length == 4) System.arraycopy(f, 0, freqs, 0, 4);
        index = tag.getInt("rbIdx") & 3;
        if (tag.contains("rbDoorsAt")) doorsAt = tag.getLong("rbDoorsAt");
        if (tag.contains("rbDoorsUntil")) doorsUntil = tag.getLong("rbDoorsUntil");
        if (tag.contains("rbFireAt")) fireAt = tag.getLong("rbFireAt");
        if (tag.contains("rbFiredKind")) firedKind = tag.getInt("rbFiredKind");
        if (tag.contains("rbLag")) fireLag = tag.getInt("rbLag");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        ownerData.write(tag);
        copycat.putSync(tag);
        tag.putIntArray("rbSlots", slots);
        tag.putIntArray("rbFreqs", freqs);
        tag.putInt("rbIdx", index);
        tag.putLong("rbDoorsAt", doorsAt);
        tag.putLong("rbDoorsUntil", doorsUntil);
        tag.putLong("rbFireAt", fireAt);
        tag.putInt("rbFiredKind", firedKind);
        tag.putInt("rbLag", fireLag);
        return tag;
    }
}
