package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

final class FarCrafts {

    private FarCrafts() {}

    private static final int MIN_BLOCKS = 6;
    private static final int MAX_BOXES = 96;
    private static final int RESCAN_TICKS = 200;
    private static final int[] EMPTY = new int[0];

    private record Cached(int ox, int oy, int oz, int blocks, long at, int hash, int[] boxes) {}

    private static final Map<UUID, Cached> MESHES = Statics.server(new HashMap<>());
    private static final Map<UUID, Map<UUID, Integer>> SENT = Statics.server(new HashMap<>());

    static void tick(ServerLevel sl, double near, double far) {
        if (!SableBridge.active()) return;
        List<SableBridge.ShipInfo> ships = SableBridge.allShips(sl);
        if (ships.isEmpty()) return;
        long now = sl.getGameTime();
        for (SableBridge.ShipInfo si : ships) {
            UUID id = si.id();
            if (si.blockCount() < MIN_BLOCKS) continue;
            if (JetDamage.framed(sl, id)) continue;
            if (ActiveCloakBlockEntity.upOn(sl, id)) continue;
            Vec3 cpos = si.worldBounds() == null ? null : si.worldBounds().getCenter();
            if (cpos == null) continue;
            boolean anyPlayer = false;
            for (ServerPlayer sp : sl.players()) {
                double d = sp.distanceToSqr(cpos.x, cpos.y, cpos.z);
                if (d >= near && d <= far) { anyPlayer = true; break; }
            }
            if (!anyPlayer) continue;
            Cached c = MESHES.get(id);
            if (c == null || c.blocks() != si.blockCount() || now - c.at() > RESCAN_TICKS) {
                c = scan(sl, id, si.blockCount(), now);
                if (c == null) continue;
                MESHES.put(id, c);
            }
            if (c.boxes().length == 0) continue;
            BlockPos o = new BlockPos(c.ox(), c.oy(), c.oz());
            Vec3 w0 = SableBridge.worldPos(sl, o);
            if (w0 == null) continue;
            Vec3 ax = SableBridge.worldPos(sl, o.east()).subtract(w0);
            Vec3 ay = SableBridge.worldPos(sl, o.above()).subtract(w0);
            Vec3 az = SableBridge.worldPos(sl, o.south()).subtract(w0);
            float[] axes = { (float) ax.x, (float) ax.y, (float) ax.z, (float) ay.x, (float) ay.y, (float) ay.z, (float) az.x, (float) az.y, (float) az.z };
            Vec3 v = si.linearVelocity();
            FarCraftPayload poseOnly = null, withMesh = null;
            for (ServerPlayer sp : sl.players()) {
                double d = sp.distanceToSqr(w0.x, w0.y, w0.z);
                if (d < near || d > far) continue;
                Map<UUID, Integer> seen = SENT.computeIfAbsent(sp.getUUID(), k -> new HashMap<>());
                Integer prev = seen.get(id);
                if (prev == null || prev != c.hash()) {
                    if (withMesh == null) withMesh = new FarCraftPayload(id, w0.x, w0.y, w0.z, axes, (float) v.x, (float) v.y, (float) v.z, c.boxes());
                    PacketDistributor.sendToPlayer(sp, withMesh);
                    seen.put(id, c.hash());
                } else {
                    if (poseOnly == null) poseOnly = new FarCraftPayload(id, w0.x, w0.y, w0.z, axes, (float) v.x, (float) v.y, (float) v.z, EMPTY);
                    PacketDistributor.sendToPlayer(sp, poseOnly);
                }
            }
        }
    }

    private static Cached scan(ServerLevel sl, UUID id, int blockCount, long now) {
        int[] pb = SableBridge.plotBox(sl, id);
        if (pb == null) return null;
        int sx = pb[3] - pb[0] + 1, sy = pb[4] - pb[1] + 1, sz = pb[5] - pb[2] + 1;
        if (sx <= 0 || sy <= 0 || sz <= 0) return null;
        int step = 1;
        while ((long) ((sx + step - 1) / step) * ((sy + step - 1) / step) * ((sz + step - 1) / step) > 8192) step++;
        int ox = (pb[0] + pb[3]) >> 1, oy = (pb[1] + pb[4]) >> 1, oz = (pb[2] + pb[5]) >> 1;
        List<int[]> boxes = new ArrayList<>(64);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = pb[1]; y <= pb[4]; y += step) {
            for (int z = pb[2]; z <= pb[5]; z += step) {
                int runStart = Integer.MIN_VALUE, runColor = 0, runEnd = 0;
                for (int x = pb[0]; x <= pb[3]; x += step) {
                    p.set(x, y, z);
                    BlockState st = sl.getBlockState(p);
                    int col = colorOf(sl, p, st);
                    if (col != 0) {
                        if (runStart == Integer.MIN_VALUE) {
                            runStart = x; runEnd = x + step; runColor = col;
                        } else if (col == runColor && x == runEnd) {
                            runEnd = x + step;
                        } else {
                            boxes.add(new int[] { runStart - ox, y - oy, z - oz, runEnd - ox, y + step - oy, z + step - oz, runColor });
                            runStart = x; runEnd = x + step; runColor = col;
                        }
                    } else if (runStart != Integer.MIN_VALUE) {
                        boxes.add(new int[] { runStart - ox, y - oy, z - oz, runEnd - ox, y + step - oy, z + step - oz, runColor });
                        runStart = Integer.MIN_VALUE;
                    }
                }
                if (runStart != Integer.MIN_VALUE)
                    boxes.add(new int[] { runStart - ox, y - oy, z - oz, runEnd - ox, y + step - oy, z + step - oz, runColor });
            }
        }
        if (boxes.size() > MAX_BOXES) {
            boxes.sort((a, b) -> Long.compare(vol(b), vol(a)));
            boxes = boxes.subList(0, MAX_BOXES);
        }
        int[] flat = new int[boxes.size() * 7];
        for (int i = 0; i < boxes.size(); i++) System.arraycopy(boxes.get(i), 0, flat, i * 7, 7);
        return new Cached(ox, oy, oz, blockCount, now, Arrays.hashCode(flat), flat);
    }

    private static long vol(int[] b) { return (long) (b[3] - b[0]) * (b[4] - b[1]) * (b[5] - b[2]); }

    private static int colorOf(ServerLevel sl, BlockPos p, BlockState st) {
        if (st.isAir() || MachineSilhouettes.isFiller(st)) return 0;
        int col = st.getMapColor(sl, p).col;
        if (col == 0) col = 0x6E7884;
        return col & 0xFFFFFF;
    }
}
