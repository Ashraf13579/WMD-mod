package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

final class MachineSilhouettes {

    private MachineSilhouettes() {}

    private static final int MAX_DETAIL_BOXES = 40;
    private static final int MAX_CELL_BOXES = 80;

    static boolean isFiller(BlockState st) {
        Block b = st.getBlock();
        return b instanceof MachinePartBlock || b instanceof RadarPartBlock || b instanceof PadFillerBlock || b instanceof SiloFillerBlock;
    }

    static boolean handles(BlockState st) {
        Block b = st.getBlock();
        if (b instanceof MachineBlock) return true;
        if (b instanceof RadarStationBlock) return st.getValue(RadarStationBlock.FORMED);
        if (b instanceof NuclearReactorBlock) return st.getValue(NuclearReactorBlock.FORMED);
        if (b instanceof LaunchTerminalBlock) return st.getValue(LaunchTerminalBlock.FORMED);
        return false;
    }

    static List<AABB> boxesFor(BlockState st) {
        Block b = st.getBlock();
        if (b instanceof MachineBlock mb) return machineBoxes(mb, st);
        if (b instanceof NuclearReactorBlock) return orientedMeshBoxes("nuclear_reactor", Machines.facing(st), Machines.mount(st));
        if (b instanceof RadarStationBlock) return radarStationBoxes(Machines.facing(st), Machines.mount(st));
        if (b instanceof LaunchTerminalBlock lt) return launchPadBoxes(lt.getTier(), Machines.facing(st), Machines.mount(st));
        return List.of();
    }

    private static List<AABB> machineBoxes(MachineBlock mb, BlockState st) {
        Direction facing = Machines.facing(st), mount = Machines.mount(st);
        List<BlockPos> fp = mb.footprint(st);
        List<AABB> detail = new ArrayList<>();
        List<AABB> perCell = new ArrayList<>();
        for (BlockPos local : fp) {
            VoxelShape shape = Machines.mountShape(mb.machineShape(local, facing), mount);
            if (shape.isEmpty()) continue;
            BlockPos cell = Machines.toWorld(BlockPos.ZERO, facing, mount, local.getX(), local.getY(), local.getZ());
            int ox = cell.getX(), oy = cell.getY(), oz = cell.getZ();
            AABB bounds = shape.bounds();
            perCell.add(new AABB(ox + bounds.minX, oy + bounds.minY, oz + bounds.minZ, ox + bounds.maxX, oy + bounds.maxY, oz + bounds.maxZ));
            if (detail.size() <= MAX_DETAIL_BOXES) {
                for (AABB a : shape.toAabbs()) {
                    detail.add(new AABB(ox + a.minX, oy + a.minY, oz + a.minZ, ox + a.maxX, oy + a.maxY, oz + a.maxZ));
                }
            }
        }
        if (detail.size() <= MAX_DETAIL_BOXES) return detail;
        if (perCell.size() <= MAX_CELL_BOXES) return perCell;
        return mergeColumns(perCell);
    }

    private static List<AABB> mergeColumns(List<AABB> cells) {
        Map<Long, AABB> cols = new HashMap<>();
        for (AABB a : cells) {
            int cx = (int) Math.floor((a.minX + a.maxX) * 0.5);
            int cz = (int) Math.floor((a.minZ + a.maxZ) * 0.5);
            long k = (((long) cx) << 32) ^ (cz & 0xFFFFFFFFL);
            AABB prev = cols.get(k);
            cols.put(k, prev == null ? a : prev.minmax(a));
        }
        return new ArrayList<>(cols.values());
    }

    private static List<AABB> orientedMeshBoxes(String mesh, Direction facing, Direction mount) {
        List<AABB> raw = MachineShapes.meshBoxes(mesh);
        if (raw.isEmpty()) return List.of(new AABB(0, 0, 0, 1, 1, 1));
        List<AABB> out = new ArrayList<>(raw.size());
        for (AABB a : raw) out.add(turnModelBox(a, facing, mount));
        return out.size() <= MAX_CELL_BOXES ? out : mergeColumns(out);
    }

    private static List<AABB> radarStationBoxes(Direction facing, Direction mount) {
        List<AABB> out = new ArrayList<>(3);
        out.add(turnModelBox(new AABB(-2.5, 0.0, -2.5, 2.5, 3.0, 2.5), facing, mount));
        out.add(turnModelBox(new AABB(-1.5, 3.0, -1.5, 1.5, 11.0, 1.5), facing, mount));
        out.add(turnModelBox(new AABB(-3.5, 11.0, -3.5, 3.5, 15.0, 3.5), facing, mount));
        return out;
    }

    private static List<AABB> launchPadBoxes(int tier, Direction facing, Direction mount) {
        int half = tier <= 1 ? 2 : tier == 2 ? 4 : 5;
        int dist = half + 1;
        double deckH = tier >= 4 ? 1.5 : 0.75;
        List<AABB> out = new ArrayList<>(3);
        out.add(new AABB(0.05, 0.0, 0.05, 0.95, 1.0, 0.95));
        out.add(turnModelBox(new AABB(-half - 0.5, 0.0, dist - half - 0.5, half + 0.5, deckH, dist + half + 0.5), facing, mount));
        if (tier >= 3) {
            double towerH = tier >= 4 ? 22.0 : 12.0;
            out.add(turnModelBox(new AABB(-1.2, deckH, dist + half - 1.5, 1.2, deckH + towerH, dist + half + 0.5), facing, mount));
        }
        return out;
    }

    private static AABB turnModelBox(AABB b, Direction facing, Direction mount) {
        double[] c0 = turnPoint(b.minX, b.minY, b.minZ, facing, mount);
        double[] c1 = turnPoint(b.maxX, b.maxY, b.maxZ, facing, mount);
        return new AABB(Math.min(c0[0], c1[0]), Math.min(c0[1], c1[1]), Math.min(c0[2], c1[2]),
                Math.max(c0[0], c1[0]), Math.max(c0[1], c1[1]), Math.max(c0[2], c1[2]));
    }

    private static double[] turnPoint(double x, double y, double z, Direction facing, Direction mount) {
        double fx, fz;
        switch (facing) {
            case EAST -> { fx = -z; fz = x; }
            case SOUTH -> { fx = -x; fz = -z; }
            case WEST -> { fx = z; fz = -x; }
            default -> { fx = x; fz = z; }
        }
        double[] r = Machines.mountTurn(mount, fx, y - 0.5, fz);
        return new double[] { r[0] + 0.5, r[1] + 0.5, r[2] + 0.5 };
    }
}
