package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

public class GantryCabinetBlockEntity extends ProcessUnitBlockEntity implements CcAnimated, CopycatState.Host, Owned {

    public static final int PARTS = 54;

    static final int IDLE = 0, MOVE = 1, LOWER = 2, WELD = 3, RAISE = 4, R_MOVE = 5, R_LOWER = 6, RELOAD = 7, R_RAISE = 8;

    static final int ST_NO_RAIL = 0, ST_NO_CRAFT = 1, ST_READY = 2, ST_WORKING = 3, ST_DONE = 4, ST_NO_POWER = 5, ST_MOVED = 6, ST_PARTS = 7, ST_HATCH = 8,
            ST_TOO_SMALL = 9, ST_BLOCKED = 10, ST_ASSEMBLED = 11, ST_HAND_ASSEMBLE = 12;

    static final float UPPER = 23.4F, UNDER_ELBOW = 25.0F, SHOULDER = 3.6F, FOOT0 = 32.0F, MAST_X = 12.0F, MAST_V_MIN = 10.0F / 16.0F;

    private final CopycatState copycat = new CopycatState();
    private final OwnerData ownerData = new OwnerData();
    private final ItemStackHandler parts = new ItemStackHandler(PARTS) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };

    private boolean linked;
    private BlockPos railA = BlockPos.ZERO;
    private Direction vDir = Direction.NORTH;
    private int len, span;
    private float hatchU, hatchV, hatchY;

    private boolean running;
    private UUID target;
    private final List<Integer> queue = new ArrayList<>();
    private int job = -1, tote, phase = IDLE, phaseT, status = ST_NO_RAIL, toFix, missing, viewers;
    private float u, vMast, mast, arm, gU, gV, gMast, gArm;
    private BlockState held;
    private long lastRefresh = -1000;

    private long recTime;

    private BlockPos forgePos;
    private float forgeU, forgeV, forgeY;
    private boolean nanoRun, nanoLoaded, powerWait;
    private final List<int[]> batch = new ArrayList<>();
    private long autoSig, autoHoldRec = Long.MIN_VALUE;
    private UUID autoHold;

    private boolean cNano;
    private int[] cBatch = new int[0];

    private boolean buildMode;

    private boolean buildFree;
    private BlockPos buildOrigin = BlockPos.ZERO;
    private Direction buildFacing = Direction.NORTH;
    private final List<JetDesign.Cell> buildQueue = new ArrayList<>();
    private JetDesign.Cell buildJob;
    private int buildTotal, buildDone;
    private long buildDesign;

    private int buildExt;
    private UUID buildOwner;

    private record RefitOp(BlockPos plotPos, JetDesign.Cell cell, boolean remove) {}
    private boolean refitMode;
    private UUID refitShip;
    private BlockPos refitCockpit = BlockPos.ZERO;
    private final List<RefitOp> refitQueue = new ArrayList<>();
    private RefitOp refitJob;
    private final java.util.Map<String, Integer> refitAddExtras = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, Integer> refitRefundExtras = new java.util.LinkedHashMap<>();

    private float cU, cV, cMast, cArm, pU, pV, pMast, pArm;
    private int cPhase, cViewers;
    private BlockState cHeld;
    private long lastEase = -1;
    private float hatchOpen, pHatch, doorOpen, pDoor;

    public GantryCabinetBlockEntity(BlockPos pos, BlockState state) {
        super(AirBlocks.GANTRY_CABINET_BE.get(), pos, state, Balance.GANTRY_FE);
    }

    @Override public CopycatState copycat() { return copycat; }
    @Override public void copycatChanged() { sync(); }
    @Override public UUID getOwner() { return ownerData.id(); }
    @Override public String getOwnerName() { return ownerData.name(); }
    @Override public SecurityData security() { return ownerData.security(); }
    @Override public void claim(Player player) { ownerData.claim(player); sync(); }

    IItemHandler parts() { return parts; }

    @Override
    public List<ItemStack> takeUpgrades() {
        List<ItemStack> l = super.takeUpgrades();
        ItemStack k = copycat.takeItem();
        if (!k.isEmpty()) l.add(k);
        for (int i = 0; i < PARTS; i++) {
            ItemStack s = parts.getStackInSlot(i);
            if (!s.isEmpty()) { l.add(s.copy()); parts.setStackInSlot(i, ItemStack.EMPTY); }
        }
        return l;
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    private Direction front() { return Machines.dirToWorld(facing(), Direction.UP, Direction.NORTH); }
    private Direction east() { return Machines.dirToWorld(facing(), Direction.UP, Direction.EAST); }

    @Override
    public IEnergyStorage energyPort(BlockPos part, Direction side) { return part.equals(worldPosition) && side == front().getOpposite() ? energy() : null; }

    @Override
    public IItemHandler itemPort(BlockPos part, Direction side) {
        return part.equals(Machines.toWorld(worldPosition, facing(), Direction.UP, 1, 0, 0)) && side == east() ? parts : null;
    }

    void viewer(boolean open) { viewers = Math.max(0, viewers + (open ? 1 : -1)); sync(); }

    Direction vDir() { return level != null && level.isClientSide ? cvDir : vDir; }
    Direction uDir() { return vDir().getClockWise(); }
    boolean linked() { return level != null && level.isClientSide ? cLinked : linked; }
    BlockPos railA() { return level != null && level.isClientSide ? cRailA : railA; }
    int span() { return level != null && level.isClientSide ? cSpan : span; }
    int len() { return level != null && level.isClientSide ? cLen : len; }

    private boolean cLinked;
    private BlockPos cRailA = BlockPos.ZERO;
    private Direction cvDir = Direction.NORTH;
    private int cSpan, cLen;

    Vec3 origin() { BlockPos a = railA(); return new Vec3(a.getX() + 0.5, a.getY() + 15.6 / 16.0, a.getZ() + 0.5); }

    private static Vec3 dir(Direction d) { return new Vec3(d.getStepX(), d.getStepY(), d.getStepZ()); }

    double[] frame(Vec3 w) {
        Vec3 r = w.subtract(origin());
        return new double[] { r.dot(dir(uDir())), r.dot(dir(vDir())), -r.y };
    }

    private static boolean rail(Level l, BlockPos p, Direction railFront) {
        BlockState s = l.getBlockState(p);
        return s.getBlock() instanceof GantryRailBlock && Machines.dirToWorld(s.getValue(MachineBlock.FACING), Direction.UP, Direction.NORTH) == railFront;
    }

    private boolean link(ServerLevel sl) {
        Direction f = front(), ud = f.getClockWise();
        BlockPos hit = null;
        search:
        for (int dy = 2; dy <= Balance.GANTRY_RAIL_UP; dy++) for (int lx = 0; lx <= 1; lx++) {
            BlockPos p = Machines.toWorld(worldPosition, facing(), Direction.UP, lx, dy, 0);
            if (rail(sl, p, f)) { hit = p; break search; }
            if (rail(sl, p.relative(f), f)) { hit = p.relative(f); break search; }
        }
        if (hit == null) return false;
        BlockPos a0 = hit, a1 = hit;
        while (rail(sl, a0.relative(ud.getOpposite()), f) && a0.distManhattan(hit) < Balance.GANTRY_LEN_MAX) a0 = a0.relative(ud.getOpposite());
        while (rail(sl, a1.relative(ud), f) && a1.distManhattan(a0) < Balance.GANTRY_LEN_MAX - 1) a1 = a1.relative(ud);
        int n = a0.distManhattan(a1) + 1;
        if (n < Balance.GANTRY_LEN_MIN) return false;
        for (int d = Balance.GANTRY_SPAN_MIN; d <= Balance.GANTRY_SPAN_MAX; d++) {
            if (!rail(sl, a0.relative(f, d), f.getOpposite())) continue;
            boolean all = true;
            for (int k = 0; k < n && all; k++) all = rail(sl, a0.relative(ud, k).relative(f, d), f.getOpposite());
            if (!all) continue;
            linked = true; railA = a0; vDir = f; len = n; span = d;

            Vec3 hatch = Vec3.atCenterOf(worldPosition).add(dir(east()).scale(0.5)).add(dir(f).scale(0.5 + Balance.GANTRY_HANDOVER_OUT)).add(0.0, 1.5, 0.0);
            double[] h = frame(hatch);
            hatchU = (float) h[0]; hatchV = (float) h[1]; hatchY = (float) (worldPosition.getY() + 2.0);
            return true;
        }
        return false;
    }

    NaniteForgeBlockEntity forge() {
        if (level == null) return null;
        for (int dx : new int[] { -2, 2 }) {
            BlockPos p = Machines.toWorld(worldPosition, facing(), Direction.UP, dx, 0, 0);
            if (!level.isLoaded(p)) continue;
            if (level.getBlockEntity(p) instanceof NaniteForgeBlockEntity f && f.facingDir() == facing()
                    && (f.getOwner() == null || getOwner() == null || f.getOwner().equals(getOwner()) || ShipStrike.sameSide(getOwner(), f.getOwner()))) return f;
        }
        return null;
    }

    private NaniteForgeBlockEntity linkedForge() {
        if (forgePos == null || level == null || !level.isLoaded(forgePos)) return null;
        return level.getBlockEntity(forgePos) instanceof NaniteForgeBlockEntity f ? f : null;
    }

    private void linkForge() {
        NaniteForgeBlockEntity f = linked ? forge() : null;
        NaniteForgeBlockEntity old = linkedForge();
        if (old != null && old != f) old.link(false);
        forgePos = f == null ? null : f.getBlockPos();
        if (f == null) return;
        f.link(true);
        Vec3 hand = Vec3.atCenterOf(forgePos).add(dir(f.east()).scale(0.5)).add(dir(front()).scale(0.5 + Balance.GANTRY_HANDOVER_OUT)).add(0.0, 1.5, 0.0);
        double[] h = frame(hand);
        forgeU = (float) h[0]; forgeV = (float) h[1]; forgeY = (float) (forgePos.getY() + 2.0);
    }

    @Override
    public void setRemoved() {
        NaniteForgeBlockEntity f = level != null && !level.isClientSide ? linkedForge() : null;
        super.setRemoved();
        if (f != null) f.link(false);
    }

    private float speed() { return nanoRun ? Balance.NFORGE_SPEED : 1.0F; }

    boolean clientNano() { return cNano; }

    int[] clientBatch() { return cBatch; }

    private UUID findCraft(ServerLevel sl) {
        UUID owner = getOwner();
        if (owner == null || !SableBridge.active()) return null;
        Vec3 o = origin();
        Vec3 far = o.add(dir(uDir()).scale(len - 1)).add(dir(vDir).scale(span));
        AABB box = new AABB(o, far).inflate(0.5, 0.0, 0.5).expandTowards(0.0, -Balance.GANTRY_MAST_MAX / 16.0 - 6.0, 0.0);
        AirframeRecords d = AirframeRecords.get(sl.getServer());
        UUID best = null;
        double bd = Double.MAX_VALUE;
        for (SableBridge.ShipInfo s : SableBridge.shipsIntersecting(sl, box)) {
            AirframeRecords.Rec r = d.now(s.id());
            if (r == null || !ShipStrike.sameSide(owner, r.owner)) continue;
            if (!Crafts.parked(sl, s.id(), null, Balance.GANTRY_PARKED)) continue;
            if (!inside(s.worldBounds())) continue;
            double dd = s.worldCenter().distanceToSqr(o);
            if (dd < bd) { bd = dd; best = s.id(); }
        }
        return best;
    }

    private boolean inside(AABB b) {
        for (int i = 0; i < 4; i++) {
            double[] f = frame(new Vec3((i & 1) == 0 ? b.minX : b.maxX, b.minY, (i & 2) == 0 ? b.minZ : b.maxZ));
            if (f[0] < -0.5 || f[0] > len - 0.5 || f[1] < 0.5 || f[1] > span - 0.5) return false;
        }
        return true;
    }

    private void refresh(ServerLevel sl) {
        lastRefresh = sl.getGameTime();
        boolean was = linked;
        linked = false;
        if (!link(sl)) { if (running) stop(); status = ST_NO_RAIL; target = null; queue.clear(); linkForge(); if (was) sync(); return; }
        if ((buildMode || refitMode) && running) { linkForge(); if (!was) sync(); return; }
        linkForge();
        if (!was && phase == IDLE) {
            u = Math.max(0.0F, Math.min(len - 1, hatchU)); vMast = MAST_V_MIN; mast = 0.0F; arm = 90.0F;
        }
        UUID t = target != null && SableBridge.shipInfo(sl, target) != null ? target : findCraft(sl);
        if (t != null) {
            SableBridge.ShipInfo s = SableBridge.shipInfo(sl, t);
            if (s == null || !inside(s.worldBounds()) || !Crafts.parked(sl, t, null, Balance.GANTRY_PARKED)) t = null;
        }
        if (t == null) { target = null; queue.clear(); toFix = 0; status = running ? ST_MOVED : ST_NO_CRAFT; if (running) stop(); sync(); return; }
        target = t;
        buildQueue(sl);
        if (!running) status = toFix == 0 ? ST_DONE : ST_READY;

        NaniteForgeBlockEntity f = linkedForge();
        boolean hold = target.equals(autoHold) && recTime == autoHoldRec;
        if (!running && !hold && f != null && f.auto() && f.ready() && toFix > 0) {
            long sig = autoSigNow();
            if (sig != autoSig) { autoSig = sig; begin(); }
        }
        if (!was) sync();
    }

    private void buildQueue(ServerLevel sl) {
        queue.clear();
        AirframeRecords.Rec r = AirframeRecords.get(sl.getServer()).now(target);
        if (r == null) { toFix = 0; return; }
        recTime = r.time;
        byte[] st = AirframeRecords.compare(sl, r, new CompoundTag());
        List<int[]> cells = new ArrayList<>();
        for (int i = 0; i < st.length; i++) {
            if (st[i] == AirframeRecords.OK) continue;
            Vec3 w = SableBridge.toWorld(sl, Vec3.atCenterOf(new BlockPos(r.x(i), r.y(i), r.z(i))));
            double[] f = frame(w);
            cells.add(new int[] { i, (int) Math.round(f[0]), (int) Math.round(f[1] * 4) });
        }
        cells.sort((a, b) -> a[1] != b[1] ? a[1] - b[1] : (a[1] % 2 == 0 ? a[2] - b[2] : b[2] - a[2]));
        for (int[] c : cells) queue.add(c[0]);
        toFix = queue.size();
    }

    private long autoSigNow() { return target == null ? 0L : target.hashCode() * 31L + recTime * 7L + toFix; }

    void toggle(ServerLevel sl) {
        if (running) { autoHold = target; autoHoldRec = recTime; stop(); return; }
        autoHold = null;
        refresh(sl);
        if (linked && target != null) JetDamage.refitBoosters(sl, target, this);
        if (!linked || target == null || queue.isEmpty()) return;
        begin();
    }

    private void begin() {
        running = true;
        status = ST_WORKING;
        missing = 0;
        NaniteForgeBlockEntity f = linkedForge();
        nanoRun = f != null && f.ready();
        nanoLoaded = false;
        batch.clear();
        sync();
    }

    private void stop() {
        running = false;
        powerWait = false;
        job = -1;
        buildMode = false;
        buildFree = false;
        buildJob = null;
        buildQueue.clear();
        refitMode = false;
        refitShip = null;
        refitJob = null;
        refitQueue.clear();
        refitAddExtras.clear();
        refitRefundExtras.clear();
        held = null;
        if (nanoRun) { NaniteForgeBlockEntity f = linkedForge(); if (f != null) f.runDone(); }
        nanoRun = false;
        batch.clear();
        phase = RAISE;
        gMast = 0.0F; gArm = 90.0F;
        status = linked ? (target == null ? ST_NO_CRAFT : toFix == 0 ? ST_DONE : ST_READY) : ST_NO_RAIL;
        sync();
    }

    private float[] goalFor(Vec3 w) {
        double[] f = frame(w);
        double down = f[2] * 16.0;
        if (f[0] < -0.01 || f[0] > len - 0.99 || f[1] < 0.5 || f[1] > span - 0.5) return null;
        return goal((float) f[0], (float) f[1], (float) down);
    }

    private float[] goal(float gu, float v, float down) {
        float minDown = FOOT0 + SHOULDER + UNDER_ELBOW;
        if (down < minDown || down > FOOT0 + SHOULDER + UPPER + UNDER_ELBOW + Balance.GANTRY_MAST_MAX) return null;
        float straight = FOOT0 + SHOULDER + UPPER + UNDER_ELBOW;
        float m = Math.max(0.0F, down - straight);
        float c = Math.min(1.0F, (down - m - minDown) / UPPER);
        float a = (float) Math.toDegrees(Math.acos(c));
        float off = UPPER * (float) Math.sin(Math.toRadians(a)) / 16.0F;
        float vm = v - off;
        if (vm < MAST_V_MIN) { a = -a; vm = v + off; }
        if (vm >= MAST_V_MIN && vm <= span - MAST_V_MIN) return new float[] { gu, vm, m, a };

        boolean nearA = v < MAST_V_MIN;
        float vEnd = nearA ? MAST_V_MIN : span - MAST_V_MIN, need = Math.abs(v - vEnd);
        if (need * 16.0F > UPPER) return null;
        float b = (float) Math.toDegrees(Math.asin(need * 16.0F / UPPER));
        float mb = down - minDown - UPPER * (float) Math.cos(Math.toRadians(b));
        if (mb < 0.0F || mb > Balance.GANTRY_MAST_MAX) return null;
        return new float[] { gu, vEnd, mb, nearA ? -b : b };
    }

    private static float step(float x, float goal, float speed) { return x < goal ? Math.min(goal, x + speed) : Math.max(goal, x - speed); }

    private boolean at(float x, float g) { return Math.abs(x - g) < 1.0E-3; }

    @Override
    protected boolean work() {
        if (!(level instanceof ServerLevel sl) || !AirGate.on()) return false;
        long now = sl.getGameTime();
        if (now - lastRefresh >= Balance.GANTRY_REFRESH) refresh(sl);
        if (!running && phase == IDLE) return false;
        phaseT++;
        boolean moving = true;
        switch (phase) {
            case MOVE, R_MOVE -> {
                if (!at(mast, 0.0F) || !at(arm, gArm == 0 ? 90.0F : Math.signum(gArm) * 90.0F)) {
                    mast = step(mast, 0.0F, Balance.GANTRY_MAST_SPEED * 16.0F * speed());
                    arm = step(arm, gArm < 0 ? -90.0F : 90.0F, Balance.GANTRY_ARM_SPEED * speed());
                } else {
                    u = step(u, gU, (float) Balance.GANTRY_BRIDGE_SPEED * speed());
                    vMast = step(vMast, gV, (float) Balance.GANTRY_TROLLEY_SPEED * speed());
                    if (at(u, gU) && at(vMast, gV)) setPhase(phase == MOVE ? LOWER : R_LOWER);
                }
            }
            case LOWER, R_LOWER -> {
                mast = step(mast, gMast, Balance.GANTRY_MAST_SPEED * 16.0F * speed());
                arm = step(arm, gArm, Balance.GANTRY_ARM_SPEED * speed());
                if (at(mast, gMast) && at(arm, gArm)) setPhase(phase == LOWER ? WELD : RELOAD);
            }
            case WELD -> {
                moving = false;

                if (phaseT == 4 || (powerWait && now % 20 == 0)) powerWait = !placeJob(sl);
                if (powerWait) { phaseT = 5; break; }
                if (phaseT >= weldTicks()) { job = -1; buildJob = null; setPhase(RAISE); }
            }
            case RELOAD -> {
                moving = false;
                if (phaseT >= (nanoRun ? Balance.NFORGE_LOAD_TICKS : Balance.GANTRY_RELOAD_TICKS)) {
                    if (nanoRun) nanoLoaded = true;
                    else tote = Balance.GANTRY_TOTE;
                    setPhase(R_RAISE);
                }
            }
            case RAISE, R_RAISE -> {
                mast = step(mast, 0.0F, Balance.GANTRY_MAST_SPEED * 16.0F * speed());
                arm = step(arm, arm < 0 ? -90.0F : 90.0F, Balance.GANTRY_ARM_SPEED * speed());
                if (at(mast, 0.0F) && Math.abs(Math.abs(arm) - 90.0F) < 1.0E-3) { setPhase(IDLE); if (running) next(sl); }
            }
            default -> { moving = false; if (running) next(sl); }
        }
        if (moving && now % 4 == 0) sync();
        if (nanoRun) {
            NaniteForgeBlockEntity f = linkedForge();
            if (f != null) f.busy(phase == WELD && !powerWait ? NaniteForgeBlockEntity.SPRAY : phase == R_LOWER || phase == RELOAD ? NaniteForgeBlockEntity.LOAD : NaniteForgeBlockEntity.RUN);
        }
        return running || phase != IDLE;
    }

    private int weldTicks() {
        if (nanoRun) return Balance.NFORGE_BATCH_TICKS;
        return job >= 0 && jobStatus == AirframeRecords.DAMAGED ? Balance.GANTRY_ENGINE_TICKS : Balance.GANTRY_WELD_TICKS;
    }

    private byte jobStatus;

    private void setPhase(int p) { phase = p; phaseT = 0; sync(); }

    private void next(ServerLevel sl) {
        if (refitMode) { nextRefit(sl); return; }
        if (buildMode) { nextBuild(sl); return; }
        AirframeRecords.Rec r = target == null ? null : AirframeRecords.get(sl.getServer()).now(target);
        SableBridge.ShipInfo s = target == null ? null : SableBridge.shipInfo(sl, target);
        if (r == null || s == null || !Crafts.parked(sl, target, null, Balance.GANTRY_PARKED)) { stop(); status = ST_MOVED; sync(); return; }
        if (r.time != recTime) buildQueue(sl);
        byte[] st = AirframeRecords.compare(sl, r, new CompoundTag());
        while (!queue.isEmpty()) {
            int i = queue.remove(0);
            if (i >= st.length || st[i] == AirframeRecords.OK) continue;
            Item need = needs(r, i, st[i]);
            if (need == Items.BARRIER) continue;
            if (!canPayCell(sl, r, i, st[i])) { missing++; continue; }
            BlockPos plot = new BlockPos(r.x(i), r.y(i), r.z(i));
            if (st[i] == AirframeRecords.WRONG && sl.getBlockState(plot).hasBlockEntity()) continue;
            float[] g = goalFor(SableBridge.toWorld(sl, Vec3.atCenterOf(plot)));
            if (g == null) continue;
            boolean stocked = nanoRun ? nanoLoaded : tote > 0;
            if (need != null && !stocked) {
                queue.add(0, i);
                float[] h = nanoRun && forgePos != null ? goal(forgeU, forgeV, (float) ((origin().y - forgeY) * 16.0))
                        : goal(hatchU, hatchV, (float) ((origin().y - hatchY) * 16.0));

                if (h == null) { stop(); status = ST_HATCH; sync(); return; }
                gU = h[0]; gV = h[1]; gMast = h[2]; gArm = h[3];
                setPhase(R_MOVE);
                return;
            }
            job = i; jobStatus = st[i];
            held = st[i] == AirframeRecords.MISSING || st[i] == AirframeRecords.WRONG ? r.state(i) : null;
            gU = g[0]; gV = g[1]; gMast = g[2]; gArm = g[3];
            if (nanoRun) { held = null; pickBatch(sl, r, st, plot); }
            setPhase(MOVE);
            return;
        }
        running = false;
        held = null;
        buildQueue(sl);
        if (nanoRun) { NaniteForgeBlockEntity f = linkedForge(); if (f != null) f.runDone(); }
        nanoRun = false;
        batch.clear();
        autoSig = autoSigNow();
        if (missing == 0 && target != null) handoffService(sl, target);
        status = missing > 0 ? ST_PARTS : ST_DONE;
        playOnce(sl, WmdSounds.SCANNER_PING.get(), Balance.SND_CLICK, missing > 0 ? 0.8F : 1.2F);
        setPhase(IDLE);
    }

    private void pickBatch(ServerLevel sl, AirframeRecords.Rec r, byte[] st, BlockPos jobPlot) {
        batch.clear();
        double[] j = frame(SableBridge.toWorld(sl, Vec3.atCenterOf(jobPlot)));
        java.util.Map<Item, Integer> reserved = new java.util.HashMap<>();
        Item jn = needs(r, job, jobStatus);
        if (jn != null) reserved.merge(jn, 1, Integer::sum);
        for (java.util.Iterator<Integer> it = queue.iterator(); it.hasNext() && batch.size() < Balance.NFORGE_BATCH - 1; ) {
            int i = it.next();
            if (i >= st.length || st[i] == AirframeRecords.OK) continue;
            BlockPos p = new BlockPos(r.x(i), r.y(i), r.z(i));
            double[] f = frame(SableBridge.toWorld(sl, Vec3.atCenterOf(p)));
            if (Math.abs(f[0] - j[0]) > Balance.NFORGE_PATCH || Math.abs(f[1] - j[1]) > Balance.NFORGE_PATCH || Math.abs(f[2] - j[2]) > Balance.NFORGE_PATCH) continue;
            Item need = needs(r, i, st[i]);
            if (need == Items.BARRIER) continue;
            if (st[i] == AirframeRecords.WRONG && sl.getBlockState(p).hasBlockEntity()) continue;
            if (need != null && count(need) <= reserved.getOrDefault(need, 0)) continue;
            if (need != null) reserved.merge(need, 1, Integer::sum);
            batch.add(new int[] { i, st[i] });
            it.remove();
        }
    }

    private Item needs(AirframeRecords.Rec r, int i, byte st) {
        BlockState want = r.state(i);
        Item it = want.getBlock().asItem();
        return switch (st) {
            case AirframeRecords.MISSING, AirframeRecords.WRONG -> it == Items.AIR ? Items.BARRIER : it;
            case AirframeRecords.DAMAGED -> nanoRun ? null : Wmd.ENGINE_REPAIR_KIT.get();
            case AirframeRecords.SKIN -> skinItem(r, i);
            default -> null;
        };
    }

    private Item skinItem(AirframeRecords.Rec r, int i) {
        CompoundTag sp = r.spec.get(i);
        if (sp == null || level == null) return null;
        for (String k : AirframeRecords.SKIN_KEYS) {
            if (!sp.contains(k)) continue;
            BlockState s = NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), sp.getCompound(k));
            return s.isAir() ? null : s.getBlock().asItem();
        }
        return null;
    }

    private int count(Item it) {
        int n = 0;
        for (int k = 0; k < PARTS; k++) if (parts.getStackInSlot(k).is(it)) n += parts.getStackInSlot(k).getCount();
        return n;
    }

    private ItemStack take(Item it) {
        if (it == null) return ItemStack.EMPTY;
        for (int k = 0; k < PARTS; k++) if (parts.getStackInSlot(k).is(it)) return parts.extractItem(k, 1, false);
        return ItemStack.EMPTY;
    }

    private boolean store(ItemStack s) {
        ItemStack left = s.copy();
        for (int k = 0; k < PARTS && !left.isEmpty(); k++) left = parts.insertItem(k, left, false);
        return left.isEmpty();
    }

    private record RecipeNeed(Ingredient ing, int count) {}

    private static List<RecipeNeed> modRepairCost(ServerLevel sl, Block block, float missingFrac) {

        List<RecipeNeed> out = new ArrayList<>();
        for (JetRecipe.Need n : JetRecipe.partCost(sl.getRecipeManager(), sl.registryAccess(), block.asItem(), missingFrac)) out.add(new RecipeNeed(n.ing(), n.count()));
        return out;
    }

    private boolean canPayPart(ServerLevel sl, Block b) {
        if (buildFree || count(b.asItem()) > 0) return true;
        List<RecipeNeed> reqs = modRepairCost(sl, b, 1.0F);
        return !reqs.isEmpty() && hasAll(reqs);
    }

    private ItemStack payPart(ServerLevel sl, Block b) {
        Item part = b.asItem();
        if (buildFree) return new ItemStack(part);
        if (count(part) > 0) return take(part);
        return takeAll(modRepairCost(sl, b, 1.0F)) ? new ItemStack(part) : ItemStack.EMPTY;
    }

    private boolean hasAll(List<RecipeNeed> reqs) {
        if (reqs.isEmpty()) return false;
        int[] avail = new int[PARTS];
        for (int k = 0; k < PARTS; k++) avail[k] = parts.getStackInSlot(k).getCount();
        for (RecipeNeed r : reqs) {
            int rem = r.count();
            for (int k = 0; k < PARTS && rem > 0; k++) {
                if (avail[k] <= 0 || !r.ing().test(parts.getStackInSlot(k))) continue;
                int use = Math.min(avail[k], rem);
                avail[k] -= use;
                rem -= use;
            }
            if (rem > 0) return false;
        }
        return true;
    }

    private boolean takeAll(List<RecipeNeed> reqs) {
        if (!hasAll(reqs)) return false;
        for (RecipeNeed r : reqs) {
            int rem = r.count();
            for (int k = 0; k < PARTS && rem > 0; k++) {
                ItemStack s = parts.getStackInSlot(k);
                if (s.isEmpty() || !r.ing().test(s)) continue;
                ItemStack got = parts.extractItem(k, rem, false);
                rem -= got.getCount();
            }
        }
        return true;
    }

    private boolean canPayCell(ServerLevel sl, AirframeRecords.Rec r, int i, byte cellStatus) {
        if (cellStatus == AirframeRecords.DAMAGED) {
            if (nanoRun) return true;
            BlockPos p = new BlockPos(r.x(i), r.y(i), r.z(i));
            if (sl.getBlockEntity(p) instanceof ModWingBlockEntity mw && mw.hp() < mw.kind.maxHp) {
                if (mw.hp() <= 0 && count(mw.getBlockState().getBlock().asItem()) > 0) return true;
                float frac = (mw.kind.maxHp - mw.hp()) / (float) Math.max(1, mw.kind.maxHp);
                List<RecipeNeed> reqs = modRepairCost(sl, mw.getBlockState().getBlock(), frac);
                return reqs.isEmpty() ? count(Wmd.ENGINE_REPAIR_KIT.get()) > 0 : hasAll(reqs);
            }
        }
        if ((cellStatus == AirframeRecords.MISSING || cellStatus == AirframeRecords.WRONG) && r.state(i).getBlock() instanceof ModWingBlock) {
            Item it = r.state(i).getBlock().asItem();
            if (count(it) > 0) return true;
            List<RecipeNeed> reqs = modRepairCost(sl, r.state(i).getBlock(), 1.0F);
            return !reqs.isEmpty() && hasAll(reqs);
        }
        Item need = needs(r, i, cellStatus);
        return need == null || count(need) > 0;
    }

    private boolean placeJob(ServerLevel sl) {
        if (refitMode) return placeRefitJob(sl);
        if (buildMode) return placeBuildJob(sl);
        AirframeRecords.Rec r = target == null ? null : AirframeRecords.get(sl.getServer()).now(target);
        if (r == null || job < 0 || job >= r.size()) return true;
        BlockPos p = new BlockPos(r.x(job), r.y(job), r.z(job));
        if (r.time != recTime || !target.equals(SableBridge.shipIdAt(sl, p)) || !Crafts.parked(sl, target, null, Balance.GANTRY_PARKED)) {
            stop(); status = ST_MOVED; sync();
            return true;
        }
        if (!nanoRun) { placeCell(sl, r, job, jobStatus, null); return true; }

        NaniteForgeBlockEntity f = linkedForge();
        List<int[]> cells = new ArrayList<>();
        cells.add(new int[] { job, jobStatus });
        cells.addAll(batch);
        batch.clear();
        if (f == null) { stop(); status = ST_NO_POWER; sync(); return true; }
        for (int k = 0; k < cells.size(); k++) {
            int[] c = cells.get(k);
            BlockPos q = new BlockPos(r.x(c[0]), r.y(c[0]), r.z(c[0]));
            if (!target.equals(SableBridge.shipIdAt(sl, q))) continue;
            int cost = c[1] == AirframeRecords.DAMAGED ? Balance.NFORGE_ENGINE_FE : Balance.NFORGE_BLOCK_FE;
            if (!f.canPay(cost)) {
                for (int j = Math.max(1, k); j < cells.size(); j++) batch.add(cells.get(j));
                if (status != ST_NO_POWER) { status = ST_NO_POWER; sync(); }
                return false;
            }
            placeCell(sl, r, c[0], (byte) c[1], f);
        }
        if (status == ST_NO_POWER) status = ST_WORKING;
        held = null;
        playOnce(sl, WmdSounds.ARC_STRIKE.get(), Balance.SND_MECH, 1.8F);
        sync();
        return true;
    }

    private void placeCell(ServerLevel sl, AirframeRecords.Rec r, int idx, byte cellStatus, NaniteForgeBlockEntity forge) {
        BlockPos p = new BlockPos(r.x(idx), r.y(idx), r.z(idx));
        BlockState want = r.state(idx), cur = sl.getBlockState(p);
        boolean same = cur.getBlock() == want.getBlock(), did = false;
        switch (cellStatus) {
            case AirframeRecords.WRONG, AirframeRecords.MISSING -> {
                if (same) break;
                boolean there = AirframeRecords.solid(cur);
                if (there && cur.hasBlockEntity()) break;
                if (want.getBlock() instanceof MachineBlock mb && !footprintFree(sl, mb, p, want)) { missing++; break; }
                Item part = want.getBlock().asItem();
                List<RecipeNeed> craftReqs = count(part) == 0 && want.getBlock() instanceof ModWingBlock ? modRepairCost(sl, want.getBlock(), 1.0F) : List.of();
                boolean useRecipe = count(part) == 0 && !craftReqs.isEmpty() && hasAll(craftReqs);
                if (!useRecipe) { if (count(part) == 0) { missing++; break; } }
                if (there) {
                    ItemStack old = new ItemStack(cur.getBlock().asItem());
                    if (!old.isEmpty() && !store(old)) { missing++; break; }
                }
                ItemStack used = useRecipe ? (takeAll(craftReqs) ? new ItemStack(part) : ItemStack.EMPTY) : take(part);
                if (used.isEmpty()) { missing++; break; }
                if (forge == null) tote--;
                sl.setBlock(p, want, 3);
                if (want.getBlock() instanceof MachineBlock mb) {
                    mb.setPlacedBy(sl, p, want, null, used);
                    giveOwner(sl, p, r.owner);
                }
                applySpec(sl, p, r.spec.get(idx));
                did = true;
            }
            case AirframeRecords.SHAPE -> { if (same && !cur.equals(want)) { sl.setBlock(p, want, 3); did = true; } }
            case AirframeRecords.DAMAGED -> {
                if (forge != null) {
                    if (sl.getBlockEntity(p) instanceof AirEngineBlockEntity ae && ae.damageable() && ae.hp() < Balance.ENGINE_HP && ae.repair()) did = true;
                    else if (sl.getBlockEntity(p) instanceof ModWingBlockEntity mw && mw.hp() < mw.kind.maxHp) { mw.repairFull(); did = true; }
                } else if (sl.getBlockEntity(p) instanceof AirEngineBlockEntity ae && ae.damageable() && ae.hp() < Balance.ENGINE_HP
                        && count(Wmd.ENGINE_REPAIR_KIT.get()) > 0 && ae.repair()) { take(Wmd.ENGINE_REPAIR_KIT.get()); tote--; }
                else if (sl.getBlockEntity(p) instanceof ModWingBlockEntity mw && mw.hp() < mw.kind.maxHp) {
                    Item whole = mw.getBlockState().getBlock().asItem();
                    if (mw.hp() <= 0 && count(whole) > 0) {
                        take(whole); tote--; mw.repairFull(); did = true;
                    } else {
                        float frac = (mw.kind.maxHp - mw.hp()) / (float) Math.max(1, mw.kind.maxHp);
                        List<RecipeNeed> reqs = modRepairCost(sl, mw.getBlockState().getBlock(), frac);
                        if (!reqs.isEmpty() && takeAll(reqs)) { tote--; mw.repairFull(); did = true; }
                        else if (reqs.isEmpty() && count(Wmd.ENGINE_REPAIR_KIT.get()) > 0) { take(Wmd.ENGINE_REPAIR_KIT.get()); tote--; mw.repairFull(); did = true; }
                        else missing++;
                    }
                }
            }
            case AirframeRecords.SKIN, AirframeRecords.SETTING -> { if (same) did = applySpec(sl, p, r.spec.get(idx)); }
            default -> {}
        }

        if (forge != null) {
            if (did) {
                forge.pay(cellStatus == AirframeRecords.DAMAGED ? Balance.NFORGE_ENGINE_FE : Balance.NFORGE_BLOCK_FE);
                forge.rebuilt();
            }
            return;
        }
        held = null;
        playOnce(sl, WmdSounds.ARC_STRIKE.get(), Balance.SND_MECH, 1.3F);
        sync();
    }

    private static boolean footprintFree(ServerLevel sl, MachineBlock mb, BlockPos p, BlockState want) {
        Direction facing = want.getValue(MachineBlock.FACING), mount = Machines.mount(want);
        for (BlockPos l : mb.footprint(want)) {
            BlockPos q = Machines.toWorld(p, facing, mount, l.getX(), l.getY(), l.getZ());
            if (!q.equals(p) && !sl.getBlockState(q).canBeReplaced()) return false;
        }
        return true;
    }

    private static void giveOwner(ServerLevel sl, BlockPos p, UUID owner) {
        BlockEntity be = sl.getBlockEntity(p);
        if (owner == null || !(be instanceof Owned o) || o.getOwner() != null) return;
        HolderLookup.Provider reg = sl.registryAccess();
        CompoundTag t = be.saveWithoutMetadata(reg);
        t.putUUID("owner", owner);
        t.putString("ownerName", sl.getServer().getProfileCache() == null ? "" : sl.getServer().getProfileCache().get(owner).map(com.mojang.authlib.GameProfile::getName).orElse(""));
        be.loadWithComponents(t, reg);
        be.setChanged();
    }

    private boolean applySpec(ServerLevel sl, BlockPos p, CompoundTag spec) {
        BlockEntity be = sl.getBlockEntity(p);
        if (be == null) return false;
        HolderLookup.Provider reg = sl.registryAccess();
        CompoundTag cur = be.saveWithoutMetadata(reg);
        CompoundTag want = spec == null ? new CompoundTag() : spec;
        boolean changed = false;
        for (String k : AirframeRecords.SKIN_KEYS) {
            String ik = "ccSkin".equals(k) ? "ccItem" : k + "Item";
            boolean had = cur.contains(k), wants = want.contains(k);
            if (had && wants && java.util.Objects.equals(cur.get(k), want.get(k))) continue;
            if (!had && !wants) continue;
            if (cur.contains(ik)) {
                ItemStack old = ItemStack.parseOptional(reg, cur.getCompound(ik));
                if (!old.isEmpty() && !store(old)) return false;
                cur.remove(ik);
            }
            cur.remove(k);
            if (wants) {
                BlockState s = NbtUtils.readBlockState(sl.holderLookup(Registries.BLOCK), want.getCompound(k));
                ItemStack used = s.isAir() ? ItemStack.EMPTY : take(s.getBlock().asItem());
                if (!s.isAir() && used.isEmpty()) { missing++; continue; }
                cur.put(k, want.get(k).copy());
                if (!used.isEmpty()) cur.put(ik, used.save(reg));
            }
            changed = true;
        }
        for (String k : AirframeRecords.SETTING_KEYS) {
            if (want.contains(k) && !java.util.Objects.equals(cur.get(k), want.get(k))) {
                cur.put(k, want.get(k).copy());
                changed = true;
            }
        }
        if (!changed) return false;
        be.loadWithComponents(cur, reg);
        be.setChanged();
        BlockState st = sl.getBlockState(p);
        sl.sendBlockUpdated(p, st, st, 3);
        return true;
    }

    boolean buildingJet() { return running && (buildMode || refitMode); }
    int buildDone() { return buildDone; }
    int buildTotal() { return buildTotal; }

    void stopJetBuild() { if (running && (buildMode || refitMode)) stop(); }

    boolean handoffService(ServerLevel sl, UUID ship) {
        if (ship == null || !SableBridge.active() || !AirGate.on()) return false;
        SableBridge.ShipInfo si = SableBridge.shipInfo(sl, ship);
        if (si == null || !Crafts.parked(sl, ship, null, Balance.GANTRY_PARKED)) return false;
        UUID owner = getOwner();
        boolean any = false;
        for (ServiceArmBlockEntity arm : ServiceArmBlockEntity.near(sl, si.worldCenter(), owner)) {
            if (arm.startFor(sl, ship)) { any = true; break; }
        }
        if (owner != null) {
            AmmoDepotBlockEntity dep = AmmoDepots.nearest(sl, si.worldCenter(), owner);
            if (dep != null && Crafts.ownedBy(sl, ship, owner)) {
                dep.orderCraft(ship, AmmoDepotBlockEntity.MODE_STOCK);
                any = true;
            }
        }
        return any;
    }

    boolean serviceUnderRails(ServerLevel sl) {
        if (!linked && !link(sl)) return false;
        if (target != null && handoffService(sl, target)) return true;
        UUID owner = getOwner();
        if (owner == null || !SableBridge.active()) return false;
        Vec3 o = origin(), far = o.add(dir(uDir()).scale(len - 1)).add(dir(vDir).scale(span));
        AABB box = new AABB(o, far).inflate(0.5, 0.0, 0.5).expandTowards(0.0, -Balance.GANTRY_MAST_MAX / 16.0 - 6.0, 0.0);
        for (SableBridge.ShipInfo s : SableBridge.shipsIntersecting(sl, box)) {
            UUID co = Crafts.owner(sl, s.id());
            if (co != null && !ShipStrike.sameSide(owner, co)) continue;
            if (!Crafts.parked(sl, s.id(), null, Balance.GANTRY_PARKED)) continue;
            if (handoffService(sl, s.id())) return true;
        }
        return false;
    }

    JetCockpitBlockEntity parkedJetCockpit(ServerLevel sl) {
        if (!linked && !link(sl)) return null;
        UUID owner = getOwner();
        if (owner == null || !SableBridge.active()) return null;
        Vec3 o = origin(), far = o.add(dir(uDir()).scale(len - 1)).add(dir(vDir).scale(span));
        AABB box = new AABB(o, far).inflate(0.5, 0.0, 0.5).expandTowards(0.0, -Balance.GANTRY_MAST_MAX / 16.0 - 6.0, 0.0);
        Vec3 mid = o.add(far).scale(0.5);
        JetCockpitBlockEntity best = null;
        double bd = Double.MAX_VALUE;
        for (SableBridge.ShipInfo s : SableBridge.shipsIntersecting(sl, box)) {
            UUID co = Crafts.owner(sl, s.id());
            if (co != null && !ShipStrike.sameSide(owner, co)) continue;
            if (!Crafts.parked(sl, s.id(), null, Balance.GANTRY_PARKED)) continue;
            JetCockpitBlockEntity c = JetDamage.cockpit(sl, s.id());
            if (c == null || !c.framedShown()) continue;
            double dd = s.worldCenter().distanceToSqr(mid);
            if (dd < bd) { bd = dd; best = c; }
        }
        return best;
    }

    int parkedJetOrdinal(ServerLevel sl) {
        JetCockpitBlockEntity c = parkedJetCockpit(sl);
        return c == null ? -1 : c.frameType().ordinal();
    }

    private void putOrDrop(ServerLevel sl, ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemStack rem = stack.copy();
        for (int k = 0; k < PARTS && !rem.isEmpty(); k++) rem = parts.insertItem(k, rem, false);
        if (!rem.isEmpty()) {
            net.minecraft.world.entity.item.ItemEntity e = new net.minecraft.world.entity.item.ItemEntity(
                    sl, worldPosition.getX() + 0.5, worldPosition.getY() + 1.2, worldPosition.getZ() + 0.5, rem);
            sl.addFreshEntity(e);
        }
        setChanged();
    }

    private float[] goalClamped(Vec3 w) {
        float[] g = goalFor(w);
        if (g != null) return g;
        double[] f = frame(w);
        float cu = (float) Math.max(0.0, Math.min(len - 1.0, f[0]));
        float cv = (float) Math.max(0.5, Math.min(span - 0.5, f[1]));
        float cd = (float) Math.max(8.0, Math.min(Balance.GANTRY_MAST_MAX, f[2] * 16.0));
        return goal(cu, cv, cd);
    }

    private boolean canPayParts(java.util.Map<String, Integer> need) {
        for (java.util.Map.Entry<String, Integer> e : need.entrySet())
            if (count(partItem(e.getKey())) < e.getValue()) return false;
        return true;
    }

    boolean startJetRefit(ServerLevel sl, long wantDesign, int wantExt, Player requester) {
        if (running) return false;
        linked = false;
        if (!link(sl)) { status = ST_NO_RAIL; linkForge(); sync(); return false; }
        linkForge();
        JetCockpitBlockEntity cockpit = parkedJetCockpit(sl);
        if (cockpit == null) { status = ST_NO_CRAFT; sync(); return false; }
        UUID ship = SableBridge.shipIdAt(sl, cockpit.getBlockPos());
        if (ship == null) { status = ST_NO_CRAFT; sync(); return false; }
        if (!JetDesign.onePiece(wantDesign) || JetDesign.airframe(wantDesign) != cockpit.frameType()) return false;
        wantExt = JetDesign.clean(wantDesign, wantExt);
        if (JetDesign.refuse(wantDesign, wantExt) != null) return false;
        long[] cur = cockpit.readDesignExt(sl);
        if (cur == null) return false;
        long oldDesign = cur[0];
        int oldExt = (int) cur[1];
        if (oldDesign == wantDesign && oldExt == wantExt) { status = ST_DONE; sync(); return false; }

        List<JetDesign.Cell> oldCells = JetDesign.cells(oldDesign, oldExt);
        List<JetDesign.Cell> wantCells = JetDesign.cells(wantDesign, wantExt);
        List<RefitOp> ops = new ArrayList<>();
        for (JetDesign.Cell c : oldCells) {
            if (wantCells.contains(c)) continue;
            BlockPos p = JetDamage.at(cockpit, c);
            if (!p.equals(cockpit.getBlockPos()) && JetDamage.there(sl, p, c)) ops.add(new RefitOp(p, c, true));
        }
        for (JetDesign.Cell c : wantCells) {
            if (oldCells.contains(c)) continue;
            BlockPos p = JetDamage.at(cockpit, c);
            if (!p.equals(cockpit.getBlockPos()) && !JetDamage.there(sl, p, c)) ops.add(new RefitOp(p, c, false));
        }
        if (ops.isEmpty()) ops.add(new RefitOp(cockpit.getBlockPos(), null, false));

        java.util.Map<String, Integer> oldExtras = JetDesign.extras(oldDesign, oldExt);
        java.util.Map<String, Integer> wantExtras = JetDesign.extras(wantDesign, wantExt);
        refitAddExtras.clear();
        refitRefundExtras.clear();
        for (java.util.Map.Entry<String, Integer> e : wantExtras.entrySet()) {
            int diff = e.getValue() - oldExtras.getOrDefault(e.getKey(), 0);
            if (diff > 0) refitAddExtras.put(e.getKey(), diff);
        }
        for (java.util.Map.Entry<String, Integer> e : oldExtras.entrySet()) {
            int diff = e.getValue() - wantExtras.getOrDefault(e.getKey(), 0);
            if (diff > 0) refitRefundExtras.put(e.getKey(), diff);
        }
        boolean free = requester != null && requester.hasInfiniteMaterials();
        if (!free && !canPayParts(refitAddExtras)) { status = ST_PARTS; sync(); return false; }
        refitMode = true;
        buildMode = false;
        buildFree = free;
        refitShip = ship;
        refitCockpit = cockpit.getBlockPos();
        refitQueue.clear();
        refitQueue.addAll(ops);
        refitJob = null;
        buildTotal = ops.size();
        buildDone = 0;
        buildDesign = wantDesign;
        buildExt = wantExt;
        buildOwner = getOwner() != null ? getOwner() : (requester != null ? requester.getUUID() : null);
        target = null;
        queue.clear();
        toFix = buildTotal;
        begin();
        return true;
    }

    private void nextRefit(ServerLevel sl) {
        if (refitShip == null || !Crafts.parked(sl, refitShip, null, Balance.GANTRY_PARKED)
                || !(sl.getBlockEntity(refitCockpit) instanceof JetCockpitBlockEntity cockpit) || !cockpit.framedShown()) {
            stop(); status = ST_MOVED; sync(); return;
        }
        Direction fwd = cockpit.getBlockState().getValue(MachineBlock.FACING).getOpposite();
        while (!refitQueue.isEmpty()) {
            RefitOp op = refitQueue.remove(0);
            if (!op.remove() && op.cell() != null) {
                Block b = buildBlock(op.cell());
                if (b.asItem() != Items.AIR && !canPayPart(sl, b)) { missing++; continue; }
            }
            Vec3 w = SableBridge.worldPos(sl, op.plotPos());
            if (w == null) { missing++; continue; }
            float[] g = goalClamped(w);
            if (g == null) { missing++; continue; }
            boolean needsTote = !op.remove() && op.cell() != null;
            boolean stocked = nanoRun ? nanoLoaded : tote > 0;
            if (needsTote && !stocked) {
                refitQueue.add(0, op);
                float[] h = nanoRun && forgePos != null ? goal(forgeU, forgeV, (float) ((origin().y - forgeY) * 16.0))
                        : goal(hatchU, hatchV, (float) ((origin().y - hatchY) * 16.0));
                if (h == null) { stop(); status = ST_HATCH; sync(); return; }
                gU = h[0]; gV = h[1]; gMast = h[2]; gArm = h[3];
                setPhase(R_MOVE);
                return;
            }
            refitJob = op;
            held = (nanoRun || op.remove() || op.cell() == null) ? null : buildState(op.cell(), fwd);
            gU = g[0]; gV = g[1]; gMast = g[2]; gArm = g[3];
            setPhase(MOVE);
            return;
        }

        running = false;
        refitMode = false;
        refitJob = null;
        held = null;
        if (nanoRun) { NaniteForgeBlockEntity f = linkedForge(); if (f != null) f.runDone(); }
        nanoRun = false;
        batch.clear();
        if (missing == 0 && !buildFree && !refitAddExtras.isEmpty()) missing = payParts(refitAddExtras);
        if (missing == 0) {
            if (!buildFree) {
                for (java.util.Map.Entry<String, Integer> e : refitRefundExtras.entrySet()) {
                    Item it = partItem(e.getKey());
                    if (it != Items.AIR && e.getValue() > 0) putOrDrop(sl, new ItemStack(it, e.getValue()));
                }
            }
            cockpit.applyUpgrades(JetDesign.upgradeSet(buildDesign, buildExt));
            AirframeRecords.refreshIfRecorded(sl, refitShip);
        }
        refitAddExtras.clear();
        refitRefundExtras.clear();
        status = missing > 0 ? ST_PARTS : ST_DONE;
        playOnce(sl, WmdSounds.SCANNER_PING.get(), Balance.SND_CLICK, missing > 0 ? 0.8F : 1.2F);
        setPhase(IDLE);
    }

    private boolean placeRefitJob(ServerLevel sl) {
        RefitOp op = refitJob;
        if (op == null || refitShip == null || !Crafts.parked(sl, refitShip, null, Balance.GANTRY_PARKED)
                || !(sl.getBlockEntity(refitCockpit) instanceof JetCockpitBlockEntity cockpit)) {
            stop(); status = ST_MOVED; sync(); return true;
        }
        NaniteForgeBlockEntity forge = nanoRun ? linkedForge() : null;
        if (nanoRun) {
            if (forge == null) { stop(); status = ST_NO_POWER; sync(); return true; }
            if (!forge.canPay(Balance.NFORGE_BLOCK_FE)) {
                if (status != ST_NO_POWER) { status = ST_NO_POWER; sync(); }
                return false;
            }
        }
        BlockPos p = op.plotPos();
        boolean did = false;
        if (op.remove()) {
            BlockState cur = sl.getBlockState(p);
            if (!cur.isAir()) {
                if (sl.getBlockEntity(p) instanceof ProcessUnitBlockEntity pu) {
                    for (ItemStack s : pu.takeUpgrades()) putOrDrop(sl, s);
                }
                if (cur.getBlock() instanceof MachineBlock mb) {
                    Direction f = cur.getValue(MachineBlock.FACING), m = Machines.mount(cur);
                    for (BlockPos l : mb.footprint(cur)) {
                        BlockPos q = Machines.toWorld(p, f, m, l.getX(), l.getY(), l.getZ());
                        if (!q.equals(p) && sl.getBlockState(q).is(Wmd.MACHINE_PART.get())
                                && sl.getBlockEntity(q) instanceof MachinePartBlockEntity mp && p.equals(mp.getController())) {
                            sl.setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
                sl.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                if (!buildFree && cur.getBlock().asItem() != Items.AIR) putOrDrop(sl, new ItemStack(cur.getBlock().asItem()));
                did = true;
            }
            buildDone++;
        } else if (op.cell() == null) {

            buildDone++;
            did = true;
        } else {
            JetDesign.Cell c = op.cell();
            Direction fwd = cockpit.getBlockState().getValue(MachineBlock.FACING).getOpposite();
            Block b = buildBlock(c);
            BlockState want = buildState(c, fwd);
            if (sl.getBlockState(p).getBlock() == b) {
                buildDone++;
            } else if (!sl.getBlockState(p).canBeReplaced()) {
                missing++;
            } else if (b instanceof MachineBlock mb && !footprintFree(sl, mb, p, want)) {
                missing++;
            } else {
                ItemStack used = canPayPart(sl, b) ? payPart(sl, b) : ItemStack.EMPTY;
                if (used.isEmpty()) {
                    missing++;
                } else {
                    if (!nanoRun) tote--;
                    sl.setBlock(p, want, 3);
                    if (b instanceof MachineBlock mb) {
                        mb.setPlacedBy(sl, p, want, null, used);
                        giveOwner(sl, op.plotPos(), buildOwner);
                    }
                    buildDone++;
                    did = true;
                }
            }
        }
        if (forge != null && did) { forge.pay(Balance.NFORGE_BLOCK_FE); forge.rebuilt(); }
        if (status == ST_NO_POWER) status = ST_WORKING;
        held = null;
        playOnce(sl, WmdSounds.ARC_STRIKE.get(), Balance.SND_MECH, nanoRun ? 1.8F : 1.3F);
        sync();
        return true;
    }

    private BlockPos buildPos(JetDesign.Cell c) { return Machines.toWorld(buildOrigin, buildFacing, c.x(), c.y(), c.z()); }

    private static Block buildBlock(JetDesign.Cell c) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, c.id()));
    }

    static BlockState buildState(JetDesign.Cell c, Direction facing) {
        Block b = buildBlock(c);
        BlockState st = b.defaultBlockState();
        Direction f = c.south() ? facing.getOpposite() : facing;
        if (st.hasProperty(MachineBlock.FACING)) st = st.setValue(MachineBlock.FACING, f);
        if (st.hasProperty(MachineBlock.MOUNT)) st = st.setValue(MachineBlock.MOUNT, c.top() ? facing.getOpposite() : c.down() ? Direction.DOWN : Direction.UP);
        if (c.mirror() && st.hasProperty(WingParts.MIRROR)) st = st.setValue(WingParts.MIRROR, true);
        if (st.hasProperty(CraftShieldBlock.NESTED)) st = st.setValue(CraftShieldBlock.NESTED, true);
        return st;
    }

    private boolean fitsBuild(BlockPos origin, Direction facing, List<JetDesign.Cell> cells) {
        for (JetDesign.Cell c : cells) {
            BlockPos p = Machines.toWorld(origin, facing, c.x(), c.y(), c.z());
            if (goalFor(Vec3.atCenterOf(p)) == null) return false;
            BlockState st = buildState(c, facing);
            if (st.getBlock() instanceof MachineBlock mb) {
                Direction f = st.getValue(MachineBlock.FACING), m = Machines.mount(st);
                for (BlockPos l : mb.footprint(st)) {
                    BlockPos q = Machines.toWorld(p, f, m, l.getX(), l.getY(), l.getZ());
                    double[] fr = frame(Vec3.atCenterOf(q));
                    if (fr[0] < -0.5 || fr[0] > len - 0.5 || fr[1] < 0.5 || fr[1] > span - 0.5 || q.getY() >= railA.getY()) return false;
                }
            }
        }
        return true;
    }

    boolean startJetBuild(ServerLevel sl, long design, int ext, Player requester) {
        if (running) return false;
        linked = false;
        if (!link(sl)) { status = ST_NO_RAIL; linkForge(); sync(); return false; }
        linkForge();
        ext = JetDesign.clean(design, ext);
        List<JetDesign.Cell> cells = JetDesign.cells(design, ext);
        if (cells.isEmpty()) return false;
        BlockPos center = railA.relative(uDir(), (len - 1) / 2).relative(vDir, span / 2);
        int originY = worldPosition.getY() + 1;

        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (JetDesign.Cell c : cells) {
            BlockPos p = new BlockPos(c.x(), c.y(), c.z());
            minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX());
            minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ());
            BlockState st = buildState(c, Direction.NORTH);
            if (st.getBlock() instanceof MachineBlock mb) {
                Direction f = st.getValue(MachineBlock.FACING), m = Machines.mount(st);
                for (BlockPos l : mb.footprint(st)) {
                    BlockPos q = Machines.toWorld(p, f, m, l.getX(), l.getY(), l.getZ());
                    minX = Math.min(minX, q.getX()); maxX = Math.max(maxX, q.getX());
                    minZ = Math.min(minZ, q.getZ()); maxZ = Math.max(maxZ, q.getZ());
                }
            }
        }
        int midX = Math.round((minX + maxX) * 0.5F), midZ = Math.round((minZ + maxZ) * 0.5F);
        Direction first = len >= span ? uDir() : vDir;
        Direction second = first == uDir() ? vDir : uDir();
        Direction chosenFacing = null;
        BlockPos chosenOrigin = null;
        for (Direction cand : new Direction[] { first, second }) {
            BlockPos o = center.atY(originY).relative(cand, midZ).relative(cand.getCounterClockWise(), midX);
            if (fitsBuild(o, cand, cells)) { chosenFacing = cand; chosenOrigin = o; break; }
        }
        if (chosenFacing == null) { status = ST_TOO_SMALL; sync(); return false; }

        java.util.Map<BlockPos, Block> expectedCtrls = new java.util.HashMap<>();
        List<BlockPos> allPos = new ArrayList<>();
        int bx0 = Integer.MAX_VALUE, by0 = Integer.MAX_VALUE, bz0 = Integer.MAX_VALUE;
        int bx1 = Integer.MIN_VALUE, by1 = Integer.MIN_VALUE, bz1 = Integer.MIN_VALUE;
        for (JetDesign.Cell c : cells) {
            BlockPos p = Machines.toWorld(chosenOrigin, chosenFacing, c.x(), c.y(), c.z());
            BlockState st = buildState(c, chosenFacing);
            expectedCtrls.put(p, st.getBlock());
            allPos.add(p);
            bx0 = Math.min(bx0, p.getX()); by0 = Math.min(by0, p.getY()); bz0 = Math.min(bz0, p.getZ());
            bx1 = Math.max(bx1, p.getX()); by1 = Math.max(by1, p.getY()); bz1 = Math.max(bz1, p.getZ());
            if (st.getBlock() instanceof MachineBlock mb) {
                Direction f = st.getValue(MachineBlock.FACING), m = Machines.mount(st);
                for (BlockPos l : mb.footprint(st)) {
                    BlockPos q = Machines.toWorld(p, f, m, l.getX(), l.getY(), l.getZ());
                    if (!q.equals(p)) {
                        allPos.add(q);
                        bx0 = Math.min(bx0, q.getX()); by0 = Math.min(by0, q.getY()); bz0 = Math.min(bz0, q.getZ());
                        bx1 = Math.max(bx1, q.getX()); by1 = Math.max(by1, q.getY()); bz1 = Math.max(bz1, q.getZ());
                    }
                }
            }
        }
        if (requester != null && !ClaimGuard.mayPlace(sl, requester, allPos, worldPosition)) { status = ST_BLOCKED; sync(); return false; }

        if (SableBridge.active()) {
            UUID host = SableBridge.shipIdAt(sl, worldPosition);
            AABB buildBox = new AABB(bx0, by0, bz0, bx1 + 1.0, by1 + 1.0, bz1 + 1.0);
            for (SableBridge.ShipInfo s : SableBridge.shipsIntersecting(sl, buildBox)) {
                if (!s.id().equals(host)) { status = ST_BLOCKED; sync(); return false; }
            }
        }
        for (BlockPos p : allPos) {
            BlockState cur = sl.getBlockState(p);
            if (cur.canBeReplaced()) continue;
            Block want = expectedCtrls.get(p);
            if (want != null && cur.getBlock() == want) continue;
            if (cur.is(Wmd.MACHINE_PART.get()) && sl.getBlockEntity(p) instanceof MachinePartBlockEntity mp && mp.getController() != null) {
                Block ctrlWant = expectedCtrls.get(mp.getController());
                if (ctrlWant != null && sl.getBlockState(mp.getController()).getBlock() == ctrlWant) continue;
            }
            status = ST_BLOCKED; sync(); return false;
        }
        buildMode = true;
        buildFree = requester != null && requester.hasInfiniteMaterials();
        buildOrigin = chosenOrigin;
        buildFacing = chosenFacing;
        buildQueue.clear();
        buildQueue.addAll(cells);
        buildTotal = cells.size();
        buildDone = 0;
        buildDesign = design;
        buildExt = ext;
        buildJob = null;
        buildOwner = getOwner() != null ? getOwner() : (requester != null ? requester.getUUID() : null);
        target = null;
        queue.clear();
        toFix = buildTotal;
        begin();
        return true;
    }

    private void nextBuild(ServerLevel sl) {
        while (!buildQueue.isEmpty()) {
            JetDesign.Cell c = buildQueue.remove(0);
            BlockPos p = buildPos(c);
            Block b = buildBlock(c);
            if (sl.getBlockState(p).getBlock() == b) { buildDone++; continue; }
            Item need = b.asItem();
            if (need == Items.AIR) continue;
            if (!canPayPart(sl, b)) { missing++; continue; }
            float[] g = goalFor(Vec3.atCenterOf(p));
            if (g == null) { missing++; continue; }
            boolean stocked = nanoRun ? nanoLoaded : tote > 0;
            if (!stocked) {
                buildQueue.add(0, c);
                float[] h = nanoRun && forgePos != null ? goal(forgeU, forgeV, (float) ((origin().y - forgeY) * 16.0))
                        : goal(hatchU, hatchV, (float) ((origin().y - hatchY) * 16.0));
                if (h == null) { stop(); status = ST_HATCH; sync(); return; }
                gU = h[0]; gV = h[1]; gMast = h[2]; gArm = h[3];
                setPhase(R_MOVE);
                return;
            }
            buildJob = c;
            held = nanoRun ? null : buildState(c, buildFacing);
            gU = g[0]; gV = g[1]; gMast = g[2]; gArm = g[3];
            setPhase(MOVE);
            return;
        }
        boolean wasBuild = buildMode;
        running = false;
        buildMode = false;
        buildJob = null;
        held = null;
        if (nanoRun) { NaniteForgeBlockEntity f = linkedForge(); if (f != null) f.runDone(); }
        nanoRun = false;
        batch.clear();

        if (wasBuild && missing == 0 && !buildFree && !framedAlready(sl)) missing = payParts(JetDesign.extras(buildDesign, buildExt));
        status = missing > 0 ? ST_PARTS : ST_DONE;
        if (wasBuild && missing == 0) status = assembleJet(sl) ? ST_ASSEMBLED : ST_HAND_ASSEMBLE;
        if (missing == 0 && target != null) handoffService(sl, target);
        playOnce(sl, WmdSounds.SCANNER_PING.get(), Balance.SND_CLICK, missing > 0 ? 0.8F : 1.2F);
        setPhase(IDLE);
    }

    private boolean framedAlready(ServerLevel sl) {
        for (JetDesign.Cell c : JetDesign.cells(buildDesign, buildExt))
            if (sl.getBlockEntity(buildPos(c)) instanceof JetCockpitBlockEntity cockpit && cockpit.framedShown()) return true;
        return false;
    }

    int payParts(java.util.Map<String, Integer> need) {
        int shortBy = 0;
        for (java.util.Map.Entry<String, Integer> e : need.entrySet()) shortBy += Math.max(0, e.getValue() - count(partItem(e.getKey())));
        if (shortBy > 0) return shortBy;
        need.forEach((id, n) -> { for (int i = 0; i < n; i++) take(partItem(id)); });
        return 0;
    }

    private static Item partItem(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Wmd.MODID, id));
    }

    private boolean assembleJet(ServerLevel sl) {
        if (JetDesign.onePiece(buildDesign))
            for (JetDesign.Cell c : JetDesign.cells(buildDesign, buildExt))
                if (sl.getBlockEntity(buildPos(c)) instanceof JetCockpitBlockEntity cockpit && !cockpit.framedShown()) cockpit.setFramed(JetDesign.airframe(buildDesign), JetDesign.upgradeSet(buildDesign, buildExt));
        if (!SableBridge.active() || SableBridge.shipIdAt(sl, worldPosition) != null) return false;
        java.util.LinkedHashSet<BlockPos> blocks = new java.util.LinkedHashSet<>();
        for (JetDesign.Cell c : JetDesign.cells(buildDesign, buildExt)) {
            BlockPos p = buildPos(c);
            BlockState st = sl.getBlockState(p);
            if (st.isAir()) continue;
            blocks.add(p);
            if (st.getBlock() instanceof MachineBlock mb) {
                Direction f = st.getValue(MachineBlock.FACING), m = Machines.mount(st);
                for (BlockPos l : mb.footprint(st)) {
                    BlockPos q = Machines.toWorld(p, f, m, l.getX(), l.getY(), l.getZ());
                    if (!sl.getBlockState(q).isAir()) blocks.add(q.immutable());
                }
            }
        }
        if (blocks.isEmpty()) return false;
        List<BlockPos> list = new ArrayList<>(blocks);
        String key = JetDesign.presetKey(buildDesign);
        String name = key.endsWith(".custom") ? "Modular jet" : key.substring(key.lastIndexOf('.') + 1).toUpperCase(java.util.Locale.ROOT);
        UUID ship = SableBridge.assembleShip(sl, list.get(0), list, name);
        if (ship == null) return false;
        playOnce(sl, WmdSounds.SCANNER_PING.get(), Balance.SND_CLICK, 1.5F);
        return true;
    }

    private boolean placeBuildJob(ServerLevel sl) {
        if (buildJob == null) return true;
        JetDesign.Cell c = buildJob;
        BlockPos p = buildPos(c);
        BlockState want = buildState(c, buildFacing);
        Block b = want.getBlock();
        NaniteForgeBlockEntity forge = null;
        if (nanoRun) {
            forge = linkedForge();
            if (forge == null) { stop(); status = ST_NO_POWER; sync(); return true; }
            if (!forge.canPay(Balance.NFORGE_BLOCK_FE)) {
                if (status != ST_NO_POWER) { status = ST_NO_POWER; sync(); }
                return false;
            }
        }
        boolean did = false;
        if (sl.getBlockState(p).getBlock() == b) {
            buildDone++;
        } else if (!sl.getBlockState(p).canBeReplaced() || !sl.getEntitiesOfClass(Player.class, new net.minecraft.world.phys.AABB(p)).isEmpty()) {
            missing++;
        } else if (b instanceof MachineBlock mb && !footprintFree(sl, mb, p, want)) {
            missing++;
        } else {
            ItemStack used = canPayPart(sl, b) ? payPart(sl, b) : ItemStack.EMPTY;
            if (used.isEmpty()) {
                missing++;
            } else {
                if (!nanoRun) tote--;
                sl.setBlock(p, want, 3);
                if (b instanceof MachineBlock mb) {
                    mb.setPlacedBy(sl, p, want, null, used);
                    giveOwner(sl, p, buildOwner);
                }
                if ("landing_gear".equals(c.id()) && c.x() == 0 && sl.getBlockEntity(p) instanceof LandingGearBlockEntity g) {
                    for (int i = 0; i < 4 && g.role() != LandingGearBlockEntity.NOSE; i++) g.cycleRole();
                }
                if ("twin_jet".equals(c.id()) && sl.getBlockEntity(p) instanceof JetEngineBlockEntity je) {
                    int eng = JetDesign.Opt.ENGINE.get(buildDesign);
                    int wantLayout = eng == 1 ? 1 : eng == 2 ? 2 : 0;
                    for (int i = 0; i < 3 && je.layout() != wantLayout; i++) je.nextLayout();
                }
                buildDone++;
                did = true;
            }
        }
        if (forge != null && did) { forge.pay(Balance.NFORGE_BLOCK_FE); forge.rebuilt(); }
        if (status == ST_NO_POWER) status = ST_WORKING;
        held = null;
        playOnce(sl, WmdSounds.ARC_STRIKE.get(), Balance.SND_MECH, nanoRun ? 1.8F : 1.3F);
        sync();
        return true;
    }

    int statusCode() { return status; }
    int toFix() { return toFix; }
    int missing() { return missing; }
    int tote() { return tote; }
    boolean running() { return running; }

    UUID targetCraft() { return target; }

    boolean startFor(ServerLevel sl, UUID ship) {
        if (running || ship == null) return false;
        refresh(sl);
        if (!ship.equals(target)) return false;
        toggle(sl);
        return running;
    }
    int energyFe() { return energy().getEnergyStored(); }

    Component craftName(ServerLevel sl) {
        SableBridge.ShipInfo s = target == null ? null : SableBridge.shipInfo(sl, target);
        return s == null || s.name() == null || s.name().isBlank() ? Component.literal("-") : Component.literal(s.name());
    }

    void openAirframe(net.minecraft.server.level.ServerPlayer sp) { if (target != null) AirframeRecords.openFor(sp, target); }

    @Override
    public Component status() {
        return Component.translatable("block.wmd.gantry_cabinet").append(": ").append(Component.translatable("gui.wmd.gantry.st." + status));
    }

    @Override protected void clientEffects(Level lv) {}

    void ease() {
        if (level == null || level.getGameTime() == lastEase) return;
        if (lastEase < 0) { cU0 = cU; cV0 = cV; cMast0 = cMast; cArm0 = cArm; }
        lastEase = level.getGameTime();
        pU = cU0; pV = cV0; pMast = cMast0; pArm = cArm0;
        cU0 = step(cU0, cU, (float) Balance.GANTRY_BRIDGE_SPEED * 1.5F);
        cV0 = step(cV0, cV, (float) Balance.GANTRY_TROLLEY_SPEED * 1.5F);
        cMast0 = step(cMast0, cMast, Balance.GANTRY_MAST_SPEED * 24.0F);
        cArm0 = step(cArm0, cArm, Balance.GANTRY_ARM_SPEED * 1.5F);
        pHatch = hatchOpen; pDoor = doorOpen; pVane = vane; pSpin = spin;
        vane = step(vane, cNano && cPhase == WELD ? 1.0F : 0.0F, 0.25F);
        spin += cNano ? (cPhase == WELD ? 40.0F : 6.0F) : 0.0F;
        boolean reload = cPhase == R_LOWER || cPhase == RELOAD || cPhase == R_RAISE;
        hatchOpen = step(hatchOpen, reload ? 1.0F : 0.0F, 0.1F);
        doorOpen = step(doorOpen, cViewers > 0 ? 1.0F : 0.0F, 0.15F);
    }

    private float cU0, cV0, cMast0, cArm0;

    float[] crane(float pt) {
        return new float[] { pU + (cU0 - pU) * pt, pV + (cV0 - pV) * pt, pMast + (cMast0 - pMast) * pt, pArm + (cArm0 - pArm) * pt };
    }

    int clientPhase() { return cPhase; }
    BlockState clientHeld() { return cHeld; }
    float clientHatch(float pt) { return pHatch + (hatchOpen - pHatch) * pt; }

    private float vane, pVane, spin, pSpin;

    float clientVane(float pt) { return pVane + (vane - pVane) * pt; }
    float clientSpin(float pt) { return pSpin + (spin - pSpin) * pt; }

    @Override
    public void ccAnimate(CcBones model, double tt, float pt) {
        ease();
        float d = (float) Math.toRadians(Balance.GANTRY_DOOR_OPEN) * (pDoor + (doorOpen - pDoor) * pt);
        float h = (float) Math.toRadians(Balance.GANTRY_HATCH_OPEN) * clientHatch(pt);
        model.getBone("housing_door_l").ifPresent(b -> b.setRotY(d));
        model.getBone("housing_door_r").ifPresent(b -> b.setRotY(-d));
        model.getBone("housing_hatch_f").ifPresent(b -> b.setRotX(-h));
        model.getBone("housing_hatch_b").ifPresent(b -> b.setRotX(h));
        model.getBone("lift").ifPresent(b -> b.setPosY(6.0F * clientHatch(pt)));
    }

    @Override protected List<FluidTank> tanks() { return List.of(); }
    @Override protected List<Fluid> tankFluids() { return List.of(); }
    @Override protected List<String> labelKeys() { return List.of(); }
    @Override protected int rateMbPerTick() { return 0; }
    @Override protected SoundEvent runSound() { return WmdSounds.T4_CRANE_LOOP.get(); }
    @Override protected float soundVolume() { return Balance.SND_HEAVY; }
    @Override protected BlockPos soundLocal() { return BlockPos.ZERO; }
    @Override protected String detail() { return toFix + " / " + tote; }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ownerData.write(tag);
        copycat.save(tag, registries);
        tag.put("gtParts", parts.serializeNBT(registries));
        tag.putInt("gtTote", tote);
        putSync(tag);
    }

    private void putSync(CompoundTag tag) {
        tag.putBoolean("gtL", linked);
        tag.putLong("gtA", railA.asLong());
        tag.putInt("gtV", vDir.get3DDataValue());
        tag.putInt("gtLen", len);
        tag.putInt("gtSpan", span);
        tag.putFloat("gtU", u);
        tag.putFloat("gtVm", vMast);
        tag.putFloat("gtM", mast);
        tag.putFloat("gtArm", arm);
        tag.putInt("gtPh", phase);
        tag.putInt("gtView", viewers);
        if (held != null) tag.put("gtHeld", NbtUtils.writeBlockState(held));
        tag.putBoolean("gtNano", nanoRun);
        if (nanoRun && phase == WELD && level instanceof ServerLevel sl) tag.putIntArray("gtBatch", batchPoints(sl));
    }

    private int[] batchPoints(ServerLevel sl) {
        if (buildMode) {
            if (buildJob == null) return new int[0];
            Vec3 w = Vec3.atCenterOf(buildPos(buildJob));
            return new int[] { (int) Math.round(w.x * 16.0), (int) Math.round(w.y * 16.0), (int) Math.round(w.z * 16.0) };
        }
        AirframeRecords.Rec r = target == null ? null : AirframeRecords.get(sl.getServer()).now(target);
        if (r == null || job < 0 || job >= r.size()) return new int[0];
        List<Integer> idx = new ArrayList<>();
        idx.add(job);
        for (int[] c : batch) idx.add(c[0]);
        int[] out = new int[idx.size() * 3];
        int k = 0;
        for (int i : idx) {
            Vec3 w = SableBridge.toWorld(sl, Vec3.atCenterOf(new BlockPos(r.x(i), r.y(i), r.z(i))));
            out[k++] = (int) Math.round(w.x * 16.0); out[k++] = (int) Math.round(w.y * 16.0); out[k++] = (int) Math.round(w.z * 16.0);
        }
        return out;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ownerData.read(tag);
        copycat.load(tag, registries, level != null && level.isClientSide);
        boolean client = level != null && level.isClientSide;
        cLinked = tag.getBoolean("gtL");
        cRailA = BlockPos.of(tag.getLong("gtA"));
        cvDir = Direction.from3DDataValue(tag.getInt("gtV"));
        if (cvDir.getAxis() == Direction.Axis.Y) cvDir = Direction.NORTH;
        cLen = tag.getInt("gtLen");
        cSpan = tag.getInt("gtSpan");
        cU = tag.getFloat("gtU"); cV = tag.getFloat("gtVm"); cMast = tag.getFloat("gtM"); cArm = tag.getFloat("gtArm");
        cPhase = tag.getInt("gtPh");
        cViewers = tag.getInt("gtView");
        cHeld = tag.contains("gtHeld") ? NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("gtHeld")) : null;
        cNano = tag.getBoolean("gtNano");
        cBatch = tag.getIntArray("gtBatch");
        if (client) return;
        if (tag.contains("gtParts")) parts.deserializeNBT(registries, tag.getCompound("gtParts"));
        tote = tag.getInt("gtTote");
        linked = cLinked; railA = cRailA; vDir = cvDir; len = cLen; span = cSpan;
        u = cU; vMast = cV; mast = cMast; arm = cArm;
        phase = IDLE;
        viewers = 0;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        ownerData.write(tag);
        copycat.putSync(tag);
        putSync(tag);
        return tag;
    }
}
