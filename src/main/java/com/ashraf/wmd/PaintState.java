package com.ashraf.wmd;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PaintState {

    public static final int ZONE_PRIMARY = 0;
    public static final int ZONE_ACCENT = 1;
    public static final int ZONE_TRIM = 2;
    public static final int ZONE_ALL = 3;

    public static final int[] PRESET_RGB = {
        0x4A525A,
        0x7D8894,
        0x5A6E82,
        0xD8DCE0,
        0xC2AE88,
        0x5C6B4B,
        0x3B4D36,
        0x8C3832,
        0xC88A2E,
        0x2E5C8C,
        0x24282E,
        0x000000
    };

    public static final String[] PRESET_KEYS = {
        "charcoal", "air_grey", "naval_blue", "arctic_white",
        "desert_sand", "olive_drab", "forest_camo", "oxide_red",
        "squadron_amber", "cobalt_blue", "matte_black", "strip"
    };

    public interface Host {
        PaintState paint();
        void paintChanged();
    }

    public record Target(BlockPos pos, BlockEntity be, Host host) {}

    public record Decal(Direction face, String stickerId, int rot, int scale, float px, float py, float pz, float ox, float oy, float oz) {
        public Decal(Direction face, String stickerId, int rot, int scale) { this(face, stickerId, rot, scale, Float.NaN, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F); }

        public boolean onJet() { return !Float.isNaN(px); }
    }
    public static final int MAX_DECALS = 4;
    public static final int MAX_JET_DECALS = 24;

    private int primary, accent, trim;
    private int shownPrimary, shownAccent, shownTrim;
    private final List<Decal> decals = new ArrayList<>();
    private final List<Decal> shownDecals = new ArrayList<>();

    public int primary() { return shownPrimary; }
    public int accent() { return shownAccent; }
    public int trim() { return shownTrim; }

    public int serverZone(int zone) {
        return switch (zone) {
            case ZONE_ACCENT -> accent;
            case ZONE_TRIM -> trim;
            default -> primary;
        };
    }

    public int shownZone(int zone) {
        return switch (zone) {
            case ZONE_ACCENT -> shownAccent;
            case ZONE_TRIM -> shownTrim;
            default -> shownPrimary;
        };
    }

    public boolean any() { return primary != 0 || accent != 0 || trim != 0; }
    public boolean anyShown() { return shownPrimary != 0 || shownAccent != 0 || shownTrim != 0; }
    public boolean hasDecals() { return !shownDecals.isEmpty(); }
    public List<Decal> shownDecals() { return shownDecals; }

    public boolean hasJetDecals() { for (Decal d : shownDecals) if (d.onJet()) return true; return false; }

    public boolean setDecal(Direction face, String stickerId, int rot, int scale) {
        if (face == null || stickerId == null || stickerId.isEmpty()) return false;
        int r = rot & 3;
        int sc = Math.max(1, Math.min(4, scale));
        Decal d = new Decal(face, stickerId, r, sc);
        for (int i = 0; i < decals.size(); i++) {
            if (!decals.get(i).onJet() && decals.get(i).face() == face) {
                if (decals.get(i).equals(d)) return false;
                decals.set(i, d);
                syncShownDecals();
                return true;
            }
        }
        if (decals.stream().filter(x -> !x.onJet()).count() >= MAX_DECALS) removeOldest(false);
        decals.add(d);
        syncShownDecals();
        return true;
    }

    public boolean setJetDecal(Direction face, float px, float py, float pz, float ox, float oy, float oz, String stickerId, int rot, int scale) {
        if (face == null || stickerId == null || stickerId.isEmpty() || !Float.isFinite(px) || !Float.isFinite(py) || !Float.isFinite(pz)) return false;
        Decal d = new Decal(face, stickerId, rot & 3, Math.max(1, Math.min(4, scale)), px, py, pz, ox, oy, oz);
        int near = nearestJet(px, py, pz, 0.5F);
        if (near >= 0) {
            if (decals.get(near).equals(d)) return false;
            decals.set(near, d);
        } else {
            if (decals.stream().filter(Decal::onJet).count() >= MAX_JET_DECALS) removeOldest(true);
            decals.add(d);
        }
        syncShownDecals();
        return true;
    }

    public boolean clearJetDecal(float px, float py, float pz) {
        int near = nearestJet(px, py, pz, 1.5F);
        if (near < 0) return false;
        decals.remove(near);
        syncShownDecals();
        return true;
    }

    private int nearestJet(float px, float py, float pz, float within) {
        int best = -1;
        float bd = within * within;
        for (int i = 0; i < decals.size(); i++) {
            Decal d = decals.get(i);
            if (!d.onJet()) continue;
            float dx = d.px() - px, dy = d.py() - py, dz = d.pz() - pz, dd = dx * dx + dy * dy + dz * dz;
            if (dd <= bd) { bd = dd; best = i; }
        }
        return best;
    }

    private void removeOldest(boolean jet) {
        for (int i = 0; i < decals.size(); i++) if (decals.get(i).onJet() == jet) { decals.remove(i); return; }
    }

    public boolean clearDecal(Direction face) {
        if (decals.stream().noneMatch(d -> !d.onJet())) return false;
        boolean removed = decals.removeIf(d -> !d.onJet() && d.face() == face);
        if (!removed) {
            decals.removeIf(d -> !d.onJet());
            removed = true;
        }
        syncShownDecals();
        return removed;
    }

    private void syncShownDecals() {
        shownDecals.clear();
        shownDecals.addAll(decals);
    }

    public static int encodeColor(int rgb, boolean strip) {
        if (strip) return 0;
        int c = rgb & 0xFFFFFF;
        return c == 0 ? 0x010101 : c;
    }

    public boolean setZone(int zone, int rgb) {
        int v = rgb & 0xFFFFFF;
        boolean ch = false;
        if (zone == ZONE_PRIMARY || zone == ZONE_ALL) {
            if (primary != v) { primary = v; shownPrimary = v; ch = true; }
        }
        if (zone == ZONE_ACCENT || zone == ZONE_ALL) {
            if (accent != v) { accent = v; shownAccent = v; ch = true; }
        }
        if (zone == ZONE_TRIM || zone == ZONE_ALL) {
            if (trim != v) { trim = v; shownTrim = v; ch = true; }
        }
        return ch;
    }

    public boolean copyFrom(PaintState other) {
        boolean ch = primary != other.primary || accent != other.accent || trim != other.trim;
        primary = shownPrimary = other.primary;
        accent = shownAccent = other.accent;
        trim = shownTrim = other.trim;
        return ch;
    }

    public static int boneTint(PaintState ps, String bone) {
        if (ps == null || !ps.anyShown() || bone == null) return 0;
        String b = bone.toLowerCase(java.util.Locale.ROOT);
        if (isUntintedBone(b)) return 0;
        if (b.contains("accent") || b.contains("tip") || b.contains("lead") || b.contains("stripe")) {
            return ps.shownAccent != 0 ? ps.shownAccent : ps.shownPrimary;
        }
        if (b.contains("trim") || b.contains("collar") || b.contains("aileron") || b.contains("rudder")
                || b.contains("elevator") || b.contains("elevon") || b.contains("flap") || b.contains("hinge")
                || b.contains("vane") || b.contains("nozzle") || b.contains("petal")) {
            return ps.shownTrim != 0 ? ps.shownTrim : ps.shownPrimary;
        }
        return ps.shownPrimary;
    }

    private static boolean isUntintedBone(String b) {
        return b.contains("glow") || b.contains("lamp") || b.contains("beacon") || b.contains("light")
                || b.contains("fire") || b.contains("flame") || b.contains("beam") || b.contains("glass")
                || b.contains("canopy") || b.contains("lens") || b.contains("screen") || b.contains("hud")
                || b.contains("spark") || b.contains("exhaust") || b.contains("visor") || b.contains("holo");
    }

    public void save(CompoundTag tag) {
        putSync(tag);
    }

    public void putSync(CompoundTag tag) {
        if (any()) tag.putIntArray("wmdPaint", new int[] { primary, accent, trim });
        if (!decals.isEmpty()) {
            ListTag dl = new ListTag();
            for (Decal d : decals) {
                CompoundTag dt = new CompoundTag();
                dt.putByte("f", (byte) d.face().ordinal());
                dt.putString("s", d.stickerId());
                dt.putByte("r", (byte) d.rot());
                dt.putByte("z", (byte) d.scale());
                if (d.onJet()) {
                    dt.putFloat("px", d.px()); dt.putFloat("py", d.py()); dt.putFloat("pz", d.pz());
                    dt.putFloat("ox", d.ox()); dt.putFloat("oy", d.oy()); dt.putFloat("oz", d.oz());
                }
                dl.add(dt);
            }
            tag.put("wmdDecals", dl);
        }
    }

    public void load(CompoundTag tag, boolean client) {
        int p = 0, a = 0, t = 0;
        if (tag.contains("wmdPaint")) {
            int[] arr = tag.getIntArray("wmdPaint");
            if (arr.length >= 3) { p = arr[0] & 0xFFFFFF; a = arr[1] & 0xFFFFFF; t = arr[2] & 0xFFFFFF; }
        }
        shownPrimary = p; shownAccent = a; shownTrim = t;
        shownDecals.clear();
        if (tag.contains("wmdDecals", Tag.TAG_LIST)) {
            ListTag dl = tag.getList("wmdDecals", Tag.TAG_COMPOUND);
            for (int i = 0; i < dl.size() && shownDecals.size() < MAX_DECALS + MAX_JET_DECALS; i++) {
                CompoundTag dt = dl.getCompound(i);
                int fo = dt.getByte("f") & 0xFF;
                String sid = dt.getString("s");
                if (fo < Direction.values().length && !sid.isEmpty()) {
                    Direction f = Direction.values()[fo];
                    int r = dt.getByte("r") & 3, z = Math.max(1, Math.min(4, dt.getByte("z") & 0xFF));
                    if (dt.contains("px")) shownDecals.add(new Decal(f, sid, r, z, dt.getFloat("px"), dt.getFloat("py"), dt.getFloat("pz"),
                            dt.getFloat("ox"), dt.getFloat("oy"), dt.getFloat("oz")));
                    else shownDecals.add(new Decal(f, sid, r, z));
                }
            }
        }
        if (!client) {
            primary = p; accent = a; trim = t;
            decals.clear();
            decals.addAll(shownDecals);
        }
    }

    public static Target resolve(Level level, BlockPos clicked) {
        BlockEntity be = level.getBlockEntity(clicked);
        BlockPos pos = clicked;
        if (be instanceof MachinePartBlockEntity part) {
            BlockPos ctrl = part.validController(level);
            if (ctrl == null) return null;
            pos = ctrl;
            be = level.getBlockEntity(ctrl);
        }
        if (be instanceof Host h) return new Target(pos, be, h);
        return null;
    }

    public static boolean canPaint(ServerLevel sl, Player player, Target t) {
        if (t == null || player == null) return false;
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && !ClaimGuard.mayPlaceQuiet(sl, sp, t.pos())) return false;
        if (t.be() instanceof Owned owned) {
            if (t.be() instanceof ProcessUnitBlockEntity pu && !pu.ownable()) return true;
            if (owned.getOwner() != null && !Access.mayConfigure(owned, player)) return false;
        }
        return true;
    }

    public static int floodPaint(ServerLevel sl, BlockPos start, Player player, int zone, int rgb, int maxBlocks) {
        Target root = resolve(sl, start);
        if (root == null || !canPaint(sl, player, root)) return 0;
        UUID startShip = SableBridge.shipIdAt(sl, root.pos());
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<Long> visitedCells = new HashSet<>();
        Set<Long> paintedControllers = new HashSet<>();
        queue.add(start);
        visitedCells.add(start.asLong());
        int painted = 0;
        while (!queue.isEmpty() && paintedControllers.size() < maxBlocks) {
            BlockPos cur = queue.poll();
            Target t = resolve(sl, cur);
            if (t == null) continue;
            UUID ship = SableBridge.shipIdAt(sl, t.pos());
            if (startShip != null ? !startShip.equals(ship) : ship != null) continue;
            if (!canPaint(sl, player, t)) continue;
            if (paintedControllers.add(t.pos().asLong())) {
                if (t.host().paint().setZone(zone, rgb)) {
                    t.host().paintChanged();
                    painted++;
                }
            }
            for (Direction d : Direction.values()) {
                BlockPos nb = cur.relative(d);
                if (visitedCells.size() < maxBlocks * 6 && visitedCells.add(nb.asLong())) {
                    if (resolve(sl, nb) != null) queue.add(nb);
                }
            }
        }
        return painted;
    }
}
