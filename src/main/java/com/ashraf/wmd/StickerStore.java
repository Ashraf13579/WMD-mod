package com.ashraf.wmd;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

public final class StickerStore extends SavedData {

    static final String NAME = "wmd_stickers";
    public static final int MAX_BYTES = 16_384;
    public static final int MAX_PER_PLAYER = 24;
    public static final int MAX_NAME = 24;
    public static final int MAX_TOTAL = 512;

    public static final String[] BUILTIN_IDS = {
        "builtin:star", "builtin:roundel", "builtin:chevron", "builtin:shark",
        "builtin:danger", "builtin:nostep", "builtin:stripe", "builtin:kills"
    };

    public static final String[] BUILTIN_NAMES = {
        "Star", "Roundel", "Chevron", "Shark",
        "Danger", "No Step", "Stripe", "Kill Marks"
    };

    public record Entry(String id, UUID owner, String name, byte[] png) {}
    public record Summary(String id, String name) {}

    private static StickerStore cached;

    private static MinecraftServer cachedFor;

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public static StickerStore get(MinecraftServer server) {
        if (cached != null && cachedFor == server) return cached;
        cached = server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(StickerStore::new, StickerStore::load, null), NAME);
        cachedFor = server;
        return cached;
    }

    public static boolean isBuiltin(String id) {
        if (id == null || !id.startsWith("builtin:")) return false;
        for (String b : BUILTIN_IDS) if (b.equals(id)) return true;
        return false;
    }

    public static boolean validPng(byte[] data) {
        if (data == null || data.length < 24 || data.length > MAX_BYTES) return false;
        return (data[0] & 0xFF) == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47
                && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A;
    }

    public static String hashId(byte[] png) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(png);
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", d[i] & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return Long.toHexString(java.util.Arrays.hashCode(png) & 0xFFFFFFFFL);
        }
    }

    public Entry getEntry(String id) { return entries.get(id); }

    public int countFor(UUID owner) {
        int n = 0;
        for (Entry e : entries.values()) if (owner.equals(e.owner())) n++;
        return n;
    }

    public String put(UUID owner, String rawName, byte[] png) {
        if (owner == null || !validPng(png)) return null;
        String id = hashId(png);
        Entry existing = entries.get(id);
        if (existing != null) return id;
        if (countFor(owner) >= MAX_PER_PLAYER || entries.size() >= MAX_TOTAL) return null;
        String nm = sanitizeName(rawName);
        entries.put(id, new Entry(id, owner, nm, png.clone()));
        setDirty();
        return id;
    }

    public boolean delete(UUID owner, boolean admin, String id) {
        Entry e = entries.get(id);
        if (e == null) return false;
        if (!admin && !owner.equals(e.owner())) return false;
        entries.remove(id);
        setDirty();
        return true;
    }

    public List<Summary> listFor(UUID owner) {
        List<Summary> out = new ArrayList<>();
        for (Entry e : entries.values()) {
            if (owner.equals(e.owner())) out.add(new Summary(e.id(), e.name()));
        }
        return out;
    }

    private static String sanitizeName(String s) {
        if (s == null) return "Sticker";
        String t = s.trim().replaceAll("[^A-Za-z0-9 _-]", "");
        if (t.isEmpty()) return "Sticker";
        return t.length() > MAX_NAME ? t.substring(0, MAX_NAME) : t;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Entry e : entries.values()) {
            CompoundTag ct = new CompoundTag();
            ct.putString("id", e.id());
            ct.putUUID("owner", e.owner());
            ct.putString("name", e.name());
            ct.putByteArray("png", e.png());
            list.add(ct);
        }
        tag.put("stickers", list);
        return tag;
    }

    private static StickerStore load(CompoundTag tag, HolderLookup.Provider registries) {
        StickerStore st = new StickerStore();
        ListTag list = tag.getList("stickers", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && st.entries.size() < MAX_TOTAL; i++) {
            CompoundTag ct = list.getCompound(i);
            String id = ct.getString("id");
            byte[] png = ct.getByteArray("png");
            if (!id.isEmpty() && ct.hasUUID("owner") && validPng(png)) {
                st.entries.put(id, new Entry(id, ct.getUUID("owner"), sanitizeName(ct.getString("name")), png));
            }
        }
        return st;
    }
}
