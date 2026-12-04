package com.ashraf.wmd;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiCustomRenderRegister;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class DhMachines {

    private DhMachines() {}

    private static final Map<Long, IDhApiRenderableBoxGroup> GROUPS = new HashMap<>();
    private static final Color STEEL = new Color(102, 112, 126);
    private static final Color ACCENT = new Color(74, 152, 224);

    static void tick(IDhApiCustomRenderRegister register, ClientLevel level, Vec3 cam, double near) {
        if (DhBridge.MACHINES.isEmpty()) {
            if (!GROUPS.isEmpty()) reset(register);
            return;
        }
        double farSq = near * near;
        double hideSq = (near * 0.95) * (near * 0.95);
        for (Iterator<Map.Entry<Long, BlockState>> it = DhBridge.MACHINES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, BlockState> e = it.next();
            long key = e.getKey();
            BlockPos pos = BlockPos.of(key);
            BlockState st = e.getValue();
            if (level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false) != null) {
                BlockState live = level.getBlockState(pos);
                if (!MachineSilhouettes.handles(live)) {
                    IDhApiRenderableBoxGroup g = GROUPS.remove(key);
                    if (g != null) register.remove(g.getId());
                    it.remove();
                    continue;
                }
                if (live != st) {
                    e.setValue(live);
                    st = live;
                    IDhApiRenderableBoxGroup old = GROUPS.remove(key);
                    if (old != null) register.remove(old.getId());
                }
            }
            double dx = pos.getX() + 0.5 - cam.x, dy = pos.getY() + 0.5 - cam.y, dz = pos.getZ() + 0.5 - cam.z;
            double d2 = dx * dx + dy * dy + dz * dz;
            IDhApiRenderableBoxGroup g = GROUPS.get(key);
            if (d2 > farSq && g == null) {
                List<DhApiRenderableBox> boxes = buildBoxes(st);
                if (boxes.isEmpty()) continue;
                g = DhApi.Delayed.customRenderObjectFactory.createRelativePositionedGroup(
                        Wmd.MODID + ":machine", new DhApiVec3d(pos.getX(), pos.getY(), pos.getZ()), boxes);
                g.setSkyLight(15);
                g.setBlockLight(4);
                register.add(g);
                GROUPS.put(key, g);
            } else if (g != null && d2 < hideSq) {
                register.remove(g.getId());
                GROUPS.remove(key);
            }
        }
        GROUPS.entrySet().removeIf(e -> {
            if (DhBridge.MACHINES.containsKey(e.getKey())) return false;
            register.remove(e.getValue().getId());
            return true;
        });
    }

    static void reset(IDhApiCustomRenderRegister register) {
        if (register != null) {
            for (IDhApiRenderableBoxGroup g : GROUPS.values()) {
                try { register.remove(g.getId()); } catch (RuntimeException ignored) { }
            }
        }
        GROUPS.clear();
    }

    private static List<DhApiRenderableBox> buildBoxes(BlockState st) {
        List<AABB> aabbs = MachineSilhouettes.boxesFor(st);
        if (aabbs.isEmpty()) return List.of();
        double maxY = -1.0E9;
        for (AABB a : aabbs) if (a.maxY > maxY) maxY = a.maxY;
        List<DhApiRenderableBox> out = new ArrayList<>(aabbs.size());
        for (AABB a : aabbs) {
            Color c = (maxY > 2.5 && a.maxY >= maxY - 0.5) ? ACCENT : STEEL;
            out.add(new DhApiRenderableBox(new DhApiVec3d(a.minX, a.minY, a.minZ), new DhApiVec3d(a.maxX, a.maxY, a.maxZ), c, EDhApiBlockMaterial.METAL));
        }
        return out;
    }
}
