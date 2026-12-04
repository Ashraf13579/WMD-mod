package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

final class SableDebris {

    private SableDebris() {}

    static final String NAME = "wmd_debris";
    static final String TAG = "wmd_debris_until";

    private static boolean spawning;

    static boolean isDebris(SubLevel s) {
        if (s == null) return false;
        if (spawning || NAME.equals(s.getName())) return true;
        if (s instanceof ServerSubLevel ss) {
            CompoundTag t = ss.getUserDataTag();
            if (t != null && t.contains(TAG)) return true;
        }
        return false;
    }

    static UUID spawn(ServerLevel level, BlockPos anchor, List<BlockPos> blocks, long until) {
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (BlockPos p : blocks) {
            x0 = Math.min(x0, p.getX()); y0 = Math.min(y0, p.getY()); z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX()); y1 = Math.max(y1, p.getY()); z1 = Math.max(z1, p.getZ());
        }
        ServerSubLevel s;
        spawning = true;
        try {
            s = SubLevelAssemblyHelper.assembleBlocks(level, anchor, blocks, new BoundingBox3i(x0, y0, z0, x1, y1, z1));
        } finally {
            spawning = false;
        }
        if (s == null || s.isRemoved()) return null;
        mark(s, until);
        wake(level, s);
        return s.getUniqueId();
    }

    static UUID splitFromShip(ServerLevel level, UUID parentShip, BlockPos anchor, List<BlockPos> blocks, Vec3 kickVel, Vec3 tumbleAng, long until) {
        if (parentShip == null || blocks == null || blocks.isEmpty()) return null;
        ServerSubLevel parent = get(level, parentShip);
        if (parent == null) return null;
        dev.ryanhcode.sable.companion.math.Pose3dc parentPose = parent.logicalPose();
        Vector3d worldPos = parentPose.transformPosition(new Vector3d(anchor.getX() + 0.5, anchor.getY() + 0.5, anchor.getZ() + 0.5), new Vector3d());
        org.joml.Quaterniond parentOri = new org.joml.Quaterniond(parentPose.orientation());
        RigidBodyHandle ph = RigidBodyHandle.of(parent);
        Vector3d pVel = (ph != null && ph.isValid()) ? ph.getLinearVelocity(new Vector3d()) : new Vector3d();
        Vector3d pAng = (ph != null && ph.isValid()) ? ph.getAngularVelocity(new Vector3d()) : new Vector3d();

        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (BlockPos p : blocks) {
            x0 = Math.min(x0, p.getX()); y0 = Math.min(y0, p.getY()); z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX()); y1 = Math.max(y1, p.getY()); z1 = Math.max(z1, p.getZ());
        }
        ServerSubLevel s;
        spawning = true;
        try {
            s = SubLevelAssemblyHelper.assembleBlocks(level, anchor, blocks, new BoundingBox3i(x0, y0, z0, x1, y1, z1));
        } finally {
            spawning = false;
        }
        if (s == null || s.isRemoved()) return null;
        mark(s, until);
        RigidBodyHandle h = RigidBodyHandle.of(s);
        if (h != null && h.isValid()) {
            h.teleport(worldPos, parentOri);
            h.addLinearAndAngularVelocity(
                    pVel.add(kickVel.x, kickVel.y, kickVel.z),
                    pAng.add(tumbleAng.x, tumbleAng.y, tumbleAng.z));
        }
        wake(level, s);
        return s.getUniqueId();
    }

    static UUID assembleShip(ServerLevel level, BlockPos anchor, List<BlockPos> blocks, String name) {
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (BlockPos p : blocks) {
            x0 = Math.min(x0, p.getX()); y0 = Math.min(y0, p.getY()); z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX()); y1 = Math.max(y1, p.getY()); z1 = Math.max(z1, p.getZ());
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(p);
            if (ShipRelink.ours(be)) ShipRelink.stamp(be);
        }
        ServerSubLevel s = SubLevelAssemblyHelper.assembleBlocks(level, anchor, blocks, new BoundingBox3i(x0, y0, z0, x1, y1, z1));
        if (s == null || s.isRemoved()) return null;
        s.setName(name);
        wake(level, s);
        java.util.List<net.minecraft.world.level.block.entity.BlockEntity> plotBes = new java.util.ArrayList<>();
        for (BlockPos q : SableBridge.blockEntitiesOn(level, s.getUniqueId())) {
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(q);
            if (be != null) plotBes.add(be);
        }
        ShipRelink.collect(level, plotBes, "assemble " + name);
        return s.getUniqueId();
    }

    private static void mark(ServerSubLevel s, long until) {
        s.setName(NAME);
        CompoundTag old = s.getUserDataTag();
        CompoundTag t = old == null ? new CompoundTag() : old.copy();
        t.putLong(TAG, until);
        s.setUserDataTag(t);
    }

    private static boolean push(ServerLevel level, ServerSubLevel s, Vec3 vel, Vec3 offset) {
        ServerSubLevelContainer c = SubLevelContainer.getContainer(level);
        if (c == null) return false;
        RigidBodyHandle h = c.physicsSystem().getPhysicsHandle(s);
        if (h == null || !h.isValid()) return false;
        MassData m = s.getMassTracker();
        if (m == null || m.isInvalid() || !(m.getMass() > 0.0)) return false;
        Quaterniondc q = s.logicalPose().orientation();
        Vector3d j = q.transformInverse(new Vector3d(vel.x, vel.y, vel.z), new Vector3d()).mul(m.getMass());
        Vector3d off = q.transformInverse(new Vector3d(offset.x, offset.y, offset.z), new Vector3d());
        Vector3dc com = m.getCenterOfMass();
        h.applyImpulseAtPoint(new Vec3(com.x() + off.x, com.y() + off.y, com.z() + off.z), new Vec3(j.x, j.y, j.z));
        return true;
    }

    private static void wake(ServerLevel level, ServerSubLevel s) {
        ServerSubLevelContainer c = SubLevelContainer.getContainer(level);
        if (c != null) c.physicsSystem().getPipeline().wakeUp(s);
    }

    static boolean wake(ServerLevel level, UUID id) {
        ServerSubLevel s = get(level, id);
        if (s == null) return false;
        wake(level, s);
        return true;
    }

    private static ServerSubLevel get(ServerLevel level, UUID id) {
        ServerSubLevelContainer c = SubLevelContainer.getContainer(level);
        if (c == null) return null;
        SubLevel s = c.getSubLevel(id);
        return s instanceof ServerSubLevel ss && !ss.isRemoved() ? ss : null;
    }

    static boolean push(ServerLevel level, UUID id, Vec3 vel, Vec3 spin) {
        ServerSubLevel s = get(level, id);
        return s != null && push(level, s, vel, spin);
    }

    static AABB bounds(ServerLevel level, UUID id) {
        ServerSubLevel s = get(level, id);
        if (s == null) return null;
        BoundingBox3dc b = s.boundingBox();
        return new AABB(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }

    static boolean adopt(ServerLevel level, UUID id, long until) {
        ServerSubLevel s = get(level, id);
        if (s == null) return false;
        mark(s, until);
        return true;
    }

    static int crack(ServerLevel level, UUID id, int spacing) {
        ServerSubLevel s = get(level, id);
        if (s == null || s.getPlot() == null) return 0;
        dev.ryanhcode.sable.companion.math.BoundingBox3ic b = s.getPlot().getBoundingBox();
        if (b == null) return 0;
        net.minecraft.util.RandomSource r = level.random;
        int[] lo = { b.minX(), b.minY(), b.minZ() }, hi = { b.maxX(), b.maxY(), b.maxZ() }, q = new int[3];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int removed = 0;
        for (int axis = 0; axis < 3; axis++) {
            int u = (axis + 1) % 3, v = (axis + 2) % 3;
            for (int c = lo[axis] + spacing / 2 + r.nextInt(spacing / 2 + 1); c < hi[axis] - 1; c += spacing - 1 + r.nextInt(3)) {
                for (int a = lo[u]; a <= hi[u]; a++) for (int e = lo[v]; e <= hi[v]; e++) {
                    int patch = Math.floorDiv(a, 3) * 73856093 ^ Math.floorDiv(e, 3) * 19349663 ^ c * 83492791;
                    q[axis] = c + (patch & 1);
                    q[u] = a;
                    q[v] = e;
                    p.set(q[0], q[1], q[2]);
                    if (level.getBlockState(p).isAir()) continue;
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    removed++;
                }
            }
        }
        return removed;
    }

    static boolean remove(ServerLevel level, UUID id) {
        ServerSubLevelContainer c = SubLevelContainer.getContainer(level);
        if (c == null) return false;
        SubLevel s = c.getSubLevel(id);
        if (!(s instanceof ServerSubLevel ss) || ss.isRemoved()) return false;
        c.removeSubLevel(ss, SubLevelRemovalReason.REMOVED);
        return true;
    }

    static boolean naturalRemnant(ServerLevel level, UUID id, int maxBlocks) {
        ServerSubLevel s = get(level, id);
        if (s == null || s.getPlot() == null || isDebris(s)) return false;
        dev.ryanhcode.sable.companion.math.BoundingBox3ic b = s.getPlot().getBoundingBox();
        if (b == null) return false;
        long vol = (long) (b.maxX() - b.minX() + 1) * (b.maxY() - b.minY() + 1) * (b.maxZ() - b.minZ() + 1);
        if (vol > 8L * maxBlocks) return false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int n = 0;
        for (int x = b.minX(); x <= b.maxX(); x++) for (int y = b.minY(); y <= b.maxY(); y++) for (int z = b.minZ(); z <= b.maxZ(); z++) {
            p.set(x, y, z);
            net.minecraft.world.level.block.state.BlockState st = level.getBlockState(p);
            if (st.isAir() || !st.getFluidState().isEmpty() && st.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) continue;
            if (st.hasBlockEntity() || !natural(st)) return false;
            if (++n > maxBlocks) return false;
        }
        return n > 0;
    }

    private static boolean natural(net.minecraft.world.level.block.state.BlockState s) {
        return s.is(net.minecraft.tags.BlockTags.DIRT) || s.is(net.minecraft.tags.BlockTags.SAND) || s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY)
                || s.is(Blocks.MUD) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.ICE) || s.is(Blocks.PACKED_ICE) || s.is(Wmd.NODULE_FIELD.get())
                || s.is(net.minecraft.tags.BlockTags.TERRACOTTA) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.SEAGRASS) || s.is(Blocks.KELP_PLANT);
    }

    static List<SableBridge.DebrisScan> scan(ServerLevel level) {
        ServerSubLevelContainer c = SubLevelContainer.getContainer(level);
        if (c == null) return List.of();
        List<ServerSubLevel> all = c.getAllSubLevels();
        List<SableBridge.DebrisScan> out = new ArrayList<>(all.size());
        for (ServerSubLevel s : all) {
            if (s.isRemoved()) continue;
            CompoundTag t = s.getUserDataTag();
            long until = t != null && t.contains(TAG) ? t.getLong(TAG) : (isDebris(s) ? 0L : -1L);
            BoundingBox3dc b = s.boundingBox();
            out.add(new SableBridge.DebrisScan(s.getUniqueId(), until, s.getSplitFromSubLevel(),
                    new AABB(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())));
        }
        return out;
    }
}
