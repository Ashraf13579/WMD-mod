package com.ashraf.wmd;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class AirBrakeBlockEntity extends ProcessUnitBlockEntity implements CcAnimated, CopycatState.Host {

    @Override public boolean ownable() { return false; }

    public static final int CLOSED = 0, OPEN = 1, HOT = 2;

    static final float FLAP_SIGN = -1.0F;

    static final double HY = 15.4, HZ = -6.2, LUGY = 14.2, LUGZ = 0.4, PY = 3.0, PZ = -4.6;

    private final CopycatState copycat = new CopycatState();
    private int state, heat;
    private long stateAt;

    private int cState;
    private long cStateAt;
    private float shown;
    private double lastT = -1.0;

    public AirBrakeBlockEntity(BlockPos pos, BlockState state) {
        super(AirBlocks.AIR_BRAKE_BE.get(), pos, state, Balance.ABRK_FE);
    }

    @Override public CopycatState copycat() { return copycat; }
    @Override public void copycatChanged() { sync(); }

    public int flapState() { return level != null && level.isClientSide ? cState : state; }

    @Override
    public List<ItemStack> takeUpgrades() {
        List<ItemStack> l = super.takeUpgrades();
        ItemStack k = copycat.takeItem();
        if (!k.isEmpty()) l.add(k);
        return l;
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    private void go(ServerLevel sl, int to, long now) {
        if (to == state) return;
        state = to; stateAt = now;
        if (to == OPEN || to == CLOSED) playOnce(sl, WmdSounds.PUMP_JET_SERVO.get(), Balance.SND_MECH, to == OPEN ? 0.9F : 0.75F);
        else playOnce(sl, WmdSounds.GEAR_LOCK.get(), Balance.SND_MECH, 0.6F);
        sync();
    }

    private void cool(ServerLevel sl, long now) {
        if (state == HOT && now - stateAt >= Balance.ABRK_LOCK_TICKS) { heat = 0; go(sl, CLOSED, now); }
    }

    @Override
    protected boolean work() {
        if (!(level instanceof ServerLevel sl) || !AirGate.on()) return false;
        long now = sl.getGameTime();
        cool(sl, now);
        UUID ship = SableBridge.shipIdAt(sl, worldPosition);
        SableBridge.ShipInfo info = ship == null ? null : SableBridge.shipInfo(sl, ship);
        if (info == null || info.linearVelocity() == null) { shut(sl, now); return false; }
        Vec3 v = ShipDefence.velocity(sl, info).scale(20.0);
        double speed = v.length();
        boolean want = state != HOT && speed > Balance.ABRK_MIN_SPEED && ShipModes.airBrakeAsked(ship, now);
        if (!want) {
            if (state == OPEN) go(sl, CLOSED, now);
            if (state == CLOSED && heat > 0) heat--;
            return false;
        }
        if (state == CLOSED) go(sl, OPEN, now);
        double a = Math.min(Balance.ABRK_MAX_DECEL, Balance.ABRK_DRAG_K * speed * speed);
        double dv = Math.min(speed, a / 20.0);
        SableBridge.shipPush(sl, ship, v.normalize().scale(-dv), Vec3.ZERO);
        if (++heat >= Balance.ABRK_HEAT_TICKS) {
            Wmd.LOGGER.info("Air brake at {}: overheated after {} ticks, folds in for {}", worldPosition.toShortString(), Balance.ABRK_HEAT_TICKS, Balance.ABRK_LOCK_TICKS);
            go(sl, HOT, now);
            return false;
        }
        return true;
    }

    @Override
    protected void idle() {
        if (!(level instanceof ServerLevel sl)) return;
        long now = sl.getGameTime();
        cool(sl, now);
        shut(sl, now);
    }

    private void shut(ServerLevel sl, long now) {
        if (state == OPEN) go(sl, CLOSED, now);
        if (state == CLOSED && heat > 0) heat--;
    }

    @Override
    public Component status() {
        String k = state == OPEN ? "message.wmd.air_brake.open" : state == HOT ? "message.wmd.air_brake.hot" : "message.wmd.air_brake.closed";
        return Component.translatable("block.wmd.air_brake").append(": ").append(Component.translatable(k));
    }

    @Override
    protected void clientEffects(Level lv) {}

    static double[] aim(double theta) {
        double a = Math.toRadians(FLAP_SIGN * theta), c = Math.cos(a), s = Math.sin(a);
        double dy = LUGY - HY, dz = LUGZ - HZ;
        double ly = HY + dy * c - dz * s, lz = HZ + dy * s + dz * c;
        double vy = ly - PY, vz = lz - PZ;
        return new double[] { Math.toDegrees(Math.atan2(vz, vy)), Math.hypot(vy, vz) };
    }

    @Override
    public void ccAnimate(CcBones model, double tt, float pt) {
        if (level == null) return;
        double dt = lastT < 0 ? 0.0 : Mth.clamp(tt - lastT, 0.0, 5.0);
        lastT = tt;
        shown = Mth.clamp(shown + (cState == OPEN ? 1.0F : -1.0F) * (float) dt / Balance.ABRK_OPEN_TICKS, 0.0F, 1.0F);
        float k = shown < 0.5F ? 2.0F * shown * shown : 1.0F - (float) Math.pow(-2.0F * shown + 2.0F, 2) / 2.0F;
        final double theta = Balance.ABRK_OPEN_DEG * k;
        model.getBone("flap").ifPresent(b -> b.setRotX((float) Math.toRadians(FLAP_SIGN * theta)));
        final double[] aim = aim(theta), rest = aim(0.0);
        model.getBone("act").ifPresent(b -> b.setRotX((float) Math.toRadians(aim[0] - rest[0])));
        model.getBone("act_rod").ifPresent(b -> b.setPosY((float) (aim[1] - rest[1])));
        final boolean hot = cState == HOT;
        model.getBone("hotglow").ifPresent(b -> b.setHidden(!hot && !(cState == OPEN && heat() > 0.6F)));
    }

    private float heat() { return level == null ? 0.0F : Mth.clamp((level.getGameTime() - cStateAt) / (float) Balance.ABRK_HEAT_TICKS, 0.0F, 1.0F); }

    @Override public IEnergyStorage energyPort(BlockPos part, Direction side) { return at(part, side, 0, 0, 0, Direction.DOWN) ? energy() : null; }

    float brakeShown() { return shown; }

    float openShown() {
        if (level == null) return 0.0F;
        float k = Mth.clamp((level.getGameTime() - cStateAt) / (float) Balance.ABRK_OPEN_TICKS, 0.0F, 1.0F);
        return cState == OPEN ? k : cStateAt == 0 ? 0.0F : 1.0F - k;
    }

    @Override protected List<FluidTank> tanks() { return List.of(); }
    @Override protected List<Fluid> tankFluids() { return List.of(); }
    @Override protected List<String> labelKeys() { return List.of(); }
    @Override protected int rateMbPerTick() { return 0; }
    @Override protected SoundEvent runSound() { return WmdSounds.RAMP_WIND.get(); }
    @Override protected float soundVolume() { return Balance.SND_MACHINE; }
    @Override protected BlockPos soundLocal() { return BlockPos.ZERO; }
    @Override protected String detail() { return new String[] { "closed", "OPEN", "HOT" }[Math.max(0, Math.min(2, state))] + ", heat " + heat; }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("abState", state);
        tag.putInt("abHeat", heat);
        tag.putLong("abAt", stateAt);
        copycat.save(tag, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        copycat.load(tag, registries, level != null && level.isClientSide);
        int s = Math.max(0, Math.min(2, tag.getInt("abState")));
        long at = tag.getLong("abAt");
        cState = s; cStateAt = at;
        if (level != null && level.isClientSide) return;
        state = s; stateAt = at; heat = tag.getInt("abHeat");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt("abState", state);
        tag.putLong("abAt", stateAt);
        copycat.putSync(tag);
        return tag;
    }
}
