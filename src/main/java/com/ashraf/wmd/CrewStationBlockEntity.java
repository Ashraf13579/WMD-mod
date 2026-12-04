package com.ashraf.wmd;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class CrewStationBlockEntity extends ProcessUnitBlockEntity implements Owned, CcAnimated, CopycatState.Host {

    private final OwnerData ownerData = new OwnerData();
    private final CopycatState copycat = new CopycatState();
    private boolean active;
    private UUID operator;

    public CrewStationBlockEntity(BlockPos pos, BlockState state) {
        super(AirBlocks.CREW_STATION_BE.get(), pos, state, 0, 1, 0);
    }

    @Override public UUID getOwner() { return ownerData.id(); }
    @Override public String getOwnerName() { return ownerData.name(); }
    @Override public SecurityData security() { return ownerData.security(); }
    @Override public void claim(Player player) { ownerData.claim(player); sync(); }

    @Override public CopycatState copycat() { return copycat; }
    @Override public void copycatChanged() { sync(); }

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

    public void toggleActive(Player player) {
        active = !active;
        operator = active ? player.getUUID() : null;
        sync();
    }

    @Override
    protected boolean work() {
        if (!(level instanceof ServerLevel sl)) return false;
        if (active && operator != null) {
            Player p = sl.getPlayerByUUID(operator);
            if (p == null || !Reach.within(p, worldPosition, 5.0)) {
                active = false;
                operator = null;
                sync();
            }
        }
        return false;
    }

    @Override
    public void ccAnimate(CcBones model, double tt, float pt) {
        final boolean on = active;
        model.getBone("glow").ifPresent(b -> b.setHidden(!on));
        model.getBone("sweep").ifPresent(b -> {
            b.setHidden(!on);
            if (on) b.setRotZ((float) ((tt * 0.14) % (Math.PI * 2.0)));
        });
        model.getBone("blips").ifPresent(b -> b.setHidden(!on));
        model.getBone("lamp").ifPresent(b -> b.setHidden(!on));
    }

    @Override protected List<FluidTank> tanks() { return List.of(); }
    @Override protected List<Fluid> tankFluids() { return List.of(); }
    @Override protected List<String> labelKeys() { return List.of(); }
    @Override protected int rateMbPerTick() { return 0; }
    @Override protected SoundEvent runSound() { return null; }
    @Override protected BlockPos soundLocal() { return BlockPos.ZERO; }
    @Override protected String detail() { return active ? "active" : "standby"; }

    @Override
    public Component status() {
        return Component.translatable("block.wmd.crew_station").append(active ? ": Radar console active (designating for pilot)" : ": Standby (right-click to operate)");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ownerData.write(tag);
        copycat.save(tag, registries);
        tag.putBoolean("csActive", active);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ownerData.read(tag);
        copycat.load(tag, registries, level != null && level.isClientSide);
        active = tag.getBoolean("csActive");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        ownerData.write(tag);
        copycat.putSync(tag);
        tag.putBoolean("csActive", active);
        return tag;
    }
}
