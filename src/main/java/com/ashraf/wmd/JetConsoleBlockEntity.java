package com.ashraf.wmd;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;

public class JetConsoleBlockEntity extends ProcessUnitBlockEntity implements CopycatState.Host {

    private final CopycatState copycat = new CopycatState();
    private long design = JetDesign.cardDesign(AirframeType.F22);

    private int ext;

    public JetConsoleBlockEntity(BlockPos pos, BlockState state) { super(AirBlocks.JET_CONSOLE_BE.get(), pos, state, 0, 1, 0); }

    @Override public CopycatState copycat() { return copycat; }
    @Override public void copycatChanged() { setChanged(); if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3); }

    @Override
    public List<net.minecraft.world.item.ItemStack> takeUpgrades() {
        List<net.minecraft.world.item.ItemStack> l = super.takeUpgrades();
        net.minecraft.world.item.ItemStack k = copycat.takeItem();
        if (!k.isEmpty()) l.add(k);
        return l;
    }

    long design() { return design; }

    void cycle(JetDesign.Opt o) {
        design = o.cycle(design);
        setChanged();
    }

    int ext() { return ext; }

    void setExt(int e) {
        ext = e;
        setChanged();
    }

    void setDesign(long d) {
        design = d;
        setChanged();
    }

    GantryCabinetBlockEntity cabinet() {
        if (level == null) return null;
        GantryCabinetBlockEntity best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int dx = -4; dx <= 4; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -4; dz <= 4; dz++) {
            if (dx == 0 && dy == 0 && dz == 0) continue;
            BlockPos p = worldPosition.offset(dx, dy, dz);
            if (!level.isLoaded(p)) continue;
            if (level.getBlockEntity(p) instanceof GantryCabinetBlockEntity c
                    && (c.getOwner() == null || getOwner() == null || c.getOwner().equals(getOwner()) || ShipStrike.sameSide(getOwner(), c.getOwner()))) {
                int d = dx * dx + dy * dy + dz * dz;
                if (d < bestDist) { bestDist = d; best = c; }
            }
        }
        return best;
    }

    int stock(GantryCabinetBlockEntity cabinet, String id) {
        if (cabinet == null) return 0;
        Item it = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, id));
        IItemHandler h = cabinet.parts();
        int n = 0;
        for (int i = 0; i < h.getSlots(); i++) if (h.getStackInSlot(i).is(it)) n += h.getStackInSlot(i).getCount();
        return n;
    }

    @Override protected boolean work() { return false; }
    @Override protected List<FluidTank> tanks() { return List.of(); }
    @Override protected List<Fluid> tankFluids() { return List.of(); }
    @Override protected List<String> labelKeys() { return List.of(); }
    @Override protected int rateMbPerTick() { return 0; }
    @Override protected SoundEvent runSound() { return null; }
    @Override protected float soundVolume() { return 0.0F; }
    @Override protected BlockPos soundLocal() { return BlockPos.ZERO; }
    @Override protected String detail() { return JetDesign.cells(design, ext).size() + " parts"; }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        copycat.save(tag, registries);
        tag.put("jetDesignOpts", JetDesign.save(design));
        tag.put("jetExt", JetDesign.saveExt(ext));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        copycat.load(tag, registries, level != null && level.isClientSide);
        design = JetDesign.oneOnly(JetDesign.read(tag, "jetDesign"));
        ext = JetDesign.readExt(tag, "jetExt");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        copycat.putSync(tag);
        return tag;
    }
}
