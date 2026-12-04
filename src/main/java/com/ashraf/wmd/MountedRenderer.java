package com.ashraf.wmd;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

public final class MountedRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {

    private final BlockEntityRenderer<T> inner;

    private MountedRenderer(BlockEntityRenderer<T> inner) { this.inner = inner; }

    public static <T extends BlockEntity> void register(EntityRenderersEvent.RegisterRenderers event, BlockEntityType<? extends T> type, BlockEntityRendererProvider<T> provider) {
        event.registerBlockEntityRenderer(type, ctx -> new MountedRenderer<>(provider.create(ctx)));
    }

    @Override
    public void render(T be, float partialTick, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        if (ModAirframeHide.hidden(be)) return;
        if (be.getLevel() != null && !SableBridge.inPlotGrid(be.getLevel(), Vec3.atCenterOf(be.getBlockPos())))
            DhBridge.rememberMachine(be.getBlockPos(), be.getBlockState());
        boolean folded = JetFrames.pushFold(be, partialTick, ps);
        float gap = wingGap(be);
        if (Machines.mount(be.getBlockState()) == Direction.UP && gap == 0.0F) inner.render(be, partialTick, ps, buffers, light, overlay);
        else {
            ps.pushPose();
            if (gap != 0.0F) {
                Direction m = Machines.mount(be.getBlockState());
                ps.translate(m.getStepX() * gap, m.getStepY() * gap, m.getStepZ() * gap);
            }
            MountRender.apply(ps, be.getBlockState());
            inner.render(be, partialTick, ps, buffers, light, overlay);
            ps.popPose();
        }
        if (folded) ps.popPose();
    }

    private static final java.util.Map<Long, long[]> WING_GAP_CACHE = Statics.client(new java.util.HashMap<>());

    static float wingGap(BlockEntity be) {
        if (be.getLevel() == null || be instanceof AirStationBlockEntity || be instanceof LandingGearBlockEntity) return 0.0F;
        net.minecraft.world.level.block.state.BlockState st = be.getBlockState();
        if (!st.hasProperty(MachineBlock.MOUNT)) return 0.0F;
        long key = be.getBlockPos().asLong(), now = be.getLevel().getGameTime();
        long[] cached = WING_GAP_CACHE.get(key);
        if (cached != null && now - cached[0] >= 0 && now - cached[0] < 10) return Float.intBitsToFloat((int) cached[1]);
        Direction m = Machines.mount(st);
        net.minecraft.core.BlockPos at = be.getBlockPos().relative(m);
        net.minecraft.world.level.block.state.BlockState w = be.getLevel().getBlockState(at);
        float res = 0.0F;
        if (w.getBlock() instanceof WingSectionBlock) {
            AABB b = w.getShape(be.getLevel(), at).bounds();
            double g = switch (m) {
                case UP -> b.minY; case DOWN -> 1.0 - b.maxY;
                case EAST -> b.minX; case WEST -> 1.0 - b.maxX;
                case SOUTH -> b.minZ; default -> 1.0 - b.maxZ;
            };
            res = g > 0.001 && g < 0.999 ? (float) g : 0.0F;
        }
        if (WING_GAP_CACHE.size() > 2048) WING_GAP_CACHE.clear();
        WING_GAP_CACHE.put(key, new long[] { now, Float.floatToRawIntBits(res) });
        return res;
    }

    @Override public boolean shouldRenderOffScreen(T be) { return inner.shouldRenderOffScreen(be) || spansCells(getRenderBoundingBox(be)); }

    static boolean spansCells(AABB b) { return b.getXsize() > 1.01 || b.getYsize() > 1.01 || b.getZsize() > 1.01; }

    @Override
    public int getViewDistance() {
        int d = inner.getViewDistance();
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        int vd = mc == null ? 256 : Math.min(512, mc.options.getEffectiveRenderDistance() * 16 + 32);
        return Math.max(d, vd);
    }

    @Override
    public boolean shouldRender(T be, Vec3 cam) {
        return Vec3.atCenterOf(be.getBlockPos()).closerThan(cam, getViewDistance());
    }

    @Override
    public AABB getRenderBoundingBox(T be) {
        AABB b = inner.getRenderBoundingBox(be);
        if (JetFrames.onFold(be) && b != AABB.INFINITE) b = b.inflate(5.0);
        Direction m = Machines.mount(be.getBlockState());
        if (m == Direction.UP || b == AABB.INFINITE || !Double.isFinite(b.getSize())) return b;
        Vec3 c = Vec3.atCenterOf(be.getBlockPos());
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            double[] v = Machines.mountTurn(m, ((i & 1) == 0 ? b.minX : b.maxX) - c.x, ((i & 2) == 0 ? b.minY : b.maxY) - c.y, ((i & 4) == 0 ? b.minZ : b.maxZ) - c.z);
            x0 = Math.min(x0, v[0]); y0 = Math.min(y0, v[1]); z0 = Math.min(z0, v[2]);
            x1 = Math.max(x1, v[0]); y1 = Math.max(y1, v[1]); z1 = Math.max(z1, v[2]);
        }
        return new AABB(c.x + x0, c.y + y0, c.z + z0, c.x + x1, c.y + y1, c.z + z1);
    }
}
