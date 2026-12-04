package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

public class PhotoIntel extends SavedData {

    private static final String NAME = "wmd_photo_intel";
    public static final int ST_ACTIVE = 0, ST_DESTROYED = 1, ST_NOSIGNAL = 2;

    public record Mark(ResourceKey<Level> dim, BlockPos pos, String block, UUID ownerId, String ownerName, boolean decoy, long at) {}

    public record Row(String dim, BlockPos pos, String block, String owner, boolean decoy, int status, int ageSec, int leftSec, int fe, int feMax) {}

    private final Map<UUID, LinkedHashMap<String, Mark>> marks = new HashMap<>();

    public static PhotoIntel get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(PhotoIntel::new, PhotoIntel::load, null), NAME);
    }

    private static String key(ResourceKey<Level> dim, BlockPos p) { return dim.location() + "|" + p.asLong(); }

    static long now(MinecraftServer server) { return server.overworld().getGameTime(); }

    public static int photograph(ServerLevel sl, UUID owner, double x, double z, double r) {
        if (sl == null || owner == null) return 0;
        PhotoIntel d = get(sl.getServer());
        long t = now(sl.getServer());
        int added = 0;
        double r2 = r * r;
        for (int cx = ((int) Math.floor(x - r)) >> 4; cx <= ((int) Math.floor(x + r)) >> 4; cx++)
            for (int cz = ((int) Math.floor(z - r)) >> 4; cz <= ((int) Math.floor(z + r)) >> 4; cz++) {
                LevelChunk ch = sl.getChunkSource().getChunkNow(cx, cz);
                if (ch == null) continue;
                for (BlockEntity be : ch.getBlockEntities().values()) {
                    if (!(be instanceof Owned o) || be.isRemoved() || o.getOwner() == null || o.getOwner().equals(owner)) continue;
                    BlockPos bp = be.getBlockPos();
                    double dx = bp.getX() + 0.5 - x, dz = bp.getZ() + 0.5 - z;
                    if (dx * dx + dz * dz > r2) continue;
                    if (SableBridge.isOnShip(sl, bp)) continue;
                    if (Camo.hiddenFromRecon(be)) continue;
                    String id = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath();
                    if (d.add(owner, new Mark(sl.dimension(), bp.immutable(), id, o.getOwner(), o.getOwnerName(), be instanceof DecoyBlockEntity, t))) added++;
                }
            }
        return added;
    }

    boolean add(UUID owner, Mark m) {
        LinkedHashMap<String, Mark> l = marks.computeIfAbsent(owner, k -> new LinkedHashMap<>());
        String k = key(m.dim(), m.pos());
        Mark old = l.get(k);
        if (old == null)
            for (Map.Entry<String, Mark> e : l.entrySet()) {
                Mark o = e.getValue();
                if (o.dim().equals(m.dim()) && o.block().equals(m.block()) && Math.abs(o.pos().getX() - m.pos().getX()) <= Balance.PHOTO_DEDUP
                        && Math.abs(o.pos().getY() - m.pos().getY()) <= Balance.PHOTO_DEDUP && Math.abs(o.pos().getZ() - m.pos().getZ()) <= Balance.PHOTO_DEDUP) { k = e.getKey(); old = o; break; }
            }
        if (old != null) {
            l.remove(k);
            l.put(k, new Mark(old.dim(), old.pos(), old.block(), old.ownerId(), m.ownerName(), old.decoy() || m.decoy(), m.at()));
            setDirty();
            return false;
        }
        l.put(k, m);
        while (l.size() > Balance.PHOTO_MAX_MARKS) { Iterator<String> it = l.keySet().iterator(); it.next(); it.remove(); }
        setDirty();
        return true;
    }

    private void prune(long t) {
        for (Iterator<Map.Entry<UUID, LinkedHashMap<String, Mark>>> it = marks.entrySet().iterator(); it.hasNext(); ) {
            LinkedHashMap<String, Mark> l = it.next().getValue();
            if (l.values().removeIf(m -> t - m.at() >= Balance.PHOTO_MARK_TICKS || t < m.at())) setDirty();
            if (l.isEmpty()) it.remove();
        }
    }

    public List<Mark> live(UUID owner, long t) {
        prune(t);
        LinkedHashMap<String, Mark> l = owner == null ? null : marks.get(owner);
        return l == null ? List.of() : new ArrayList<>(l.values());
    }

    public static boolean marked(MinecraftServer server, UUID owner, double x, double z) {
        if (server == null || owner == null) return false;
        PhotoIntel d = get(server);
        LinkedHashMap<String, Mark> l = d.marks.get(owner);
        if (l == null || l.isEmpty()) return false;
        long t = now(server);
        double r2 = Balance.PHOTO_SPOT_R * Balance.PHOTO_SPOT_R;
        for (Mark m : l.values()) {
            if (t - m.at() >= Balance.PHOTO_MARK_TICKS) continue;
            double dx = m.pos().getX() + 0.5 - x, dz = m.pos().getZ() + 0.5 - z;
            if (dx * dx + dz * dz <= r2) return true;
        }
        return false;
    }

    public static List<Row> rows(MinecraftServer server, UUID owner, double fx, double fz) {
        PhotoIntel d = get(server);
        long t = now(server);
        List<Mark> l = d.live(owner, t);
        l.sort((a, b) -> Double.compare(dist2(a, fx, fz), dist2(b, fx, fz)));
        List<Row> out = new ArrayList<>();
        for (Mark m : l) {
            if (out.size() >= Balance.PHOTO_LIST_MAX) break;
            int st = ST_NOSIGNAL, fe = -1, feMax = 0;
            ServerLevel lv = server.getLevel(m.dim());
            if (lv != null && lv.isLoaded(m.pos())) {
                BlockEntity be = lv.getBlockEntity(m.pos());
                boolean same = be != null && !be.isRemoved() && BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath().equals(m.block());
                st = same ? ST_ACTIVE : ST_DESTROYED;
                if (same) {
                    IEnergyStorage e = energy(lv, m.pos());
                    if (e != null && e.getMaxEnergyStored() > 0) { fe = e.getEnergyStored(); feMax = e.getMaxEnergyStored(); }
                }
            }
            out.add(new Row(m.dim().location().toString(), m.pos(), m.block(), m.ownerName() == null ? "?" : m.ownerName(), m.decoy(), st,
                    (int) ((t - m.at()) / 20L), (int) ((Balance.PHOTO_MARK_TICKS - (t - m.at())) / 20L), fe, feMax));
        }
        return out;
    }

    private static double dist2(Mark m, double x, double z) { double dx = m.pos().getX() - x, dz = m.pos().getZ() - z; return dx * dx + dz * dz; }

    private static IEnergyStorage energy(ServerLevel lv, BlockPos p) {
        IEnergyStorage e = lv.getCapability(Capabilities.EnergyStorage.BLOCK, p, null);
        if (e != null) return e;
        for (Direction s : Direction.values()) { e = lv.getCapability(Capabilities.EnergyStorage.BLOCK, p, s); if (e != null) return e; }
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag all = new ListTag();
        for (Map.Entry<UUID, LinkedHashMap<String, Mark>> me : marks.entrySet()) {
            CompoundTag o = new CompoundTag();
            o.putUUID("owner", me.getKey());
            ListTag l = new ListTag();
            for (Mark m : me.getValue().values()) {
                CompoundTag c = new CompoundTag();
                c.putString("dim", m.dim().location().toString()); c.putLong("pos", m.pos().asLong()); c.putString("b", m.block());
                if (m.ownerId() != null) c.putUUID("oid", m.ownerId());
                c.putString("on", m.ownerName() == null ? "" : m.ownerName()); c.putBoolean("dec", m.decoy()); c.putLong("at", m.at());
                l.add(c);
            }
            o.put("marks", l);
            all.add(o);
        }
        tag.put("owners", all);
        return tag;
    }

    public static PhotoIntel load(CompoundTag tag, HolderLookup.Provider registries) {
        PhotoIntel d = new PhotoIntel();
        for (Tag raw : tag.getList("owners", Tag.TAG_COMPOUND)) {
            CompoundTag o = (CompoundTag) raw;
            if (!o.hasUUID("owner")) continue;
            LinkedHashMap<String, Mark> l = new LinkedHashMap<>();
            for (Tag mr : o.getList("marks", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) mr;
                ResourceLocation dl = ResourceLocation.tryParse(c.getString("dim"));
                if (dl == null) continue;
                ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, dl);
                BlockPos p = BlockPos.of(c.getLong("pos"));
                l.put(key(dim, p), new Mark(dim, p, c.getString("b"), c.hasUUID("oid") ? c.getUUID("oid") : null, c.getString("on"), c.getBoolean("dec"), c.getLong("at")));
            }
            if (!l.isEmpty()) d.marks.put(o.getUUID("owner"), l);
        }
        return d;
    }
}
