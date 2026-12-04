package com.ashraf.wmd;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

public final class DhBridge {

    private DhBridge() {}

    record CloudRequest(double x, double y, double z, int tier, WarheadType type, long start) {}
    static final java.util.List<CloudRequest> PENDING = new java.util.concurrent.CopyOnWriteArrayList<>();

    static final java.util.Map<Long, net.minecraft.world.level.block.state.BlockState> MACHINES = Statics.client(new java.util.HashMap<>());
    private static final int MAX_MACHINES = 512;

    static volatile boolean ready;
    private static boolean failed;
    private static Boolean loaded;

    public static boolean loaded() {
        if (loaded == null) loaded = ModList.get().isLoaded("distanthorizons");
        return loaded;
    }

    public static boolean active() { return ready && !failed && loaded(); }

    public static void impact(double x, double y, double z, int tier, WarheadType type) {
        if (failed || !loaded()) return;
        if (type == WarheadType.DECOY || type == WarheadType.CLUSTER || type == WarheadType.INTERCEPTOR) return;
        net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null) PENDING.add(new CloudRequest(x, y, z, tier, type, level.getGameTime()));
    }

    static void initModels() {
        if (failed || !loaded()) return;
        try {
            DhModels.init();
        } catch (Throwable t) {
            Wmd.LOGGER.info("Distant Horizons block-model silhouettes unavailable (requires DH 3.4+): {}", t.toString());
        }
    }

    static void tick(ClientLevel level, Vec3 cam) {
        if (failed || !loaded()) return;
        try {
            DhFar.tick(level, cam);
        } catch (Throwable t) {
            fail(t);
        }
    }

    static void hideFar(boolean hide) {
        if (!loaded() || failed && hide) return;
        try {
            DhFar.hideFar(hide);
        } catch (Throwable t) {
            fail(t);
        }
    }

    static void clearStale() {
        if (failed || !loaded()) return;
        try {
            DhFar.clearStale();
        } catch (Throwable t) {
            fail(t);
        }
    }

    static double farRadius() {
        if (failed || !loaded()) return 0.0;
        try { return DhRead.farRadius(); } catch (Throwable t) { return 0.0; }
    }

    static boolean hiddenByUs() {
        if (!loaded()) return false;
        try { return DhFar.hidden; } catch (Throwable t) { return false; }
    }

    static void rememberMachine(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (failed || !loaded() || pos == null || state == null) return;
        if (!MachineSilhouettes.handles(state)) return;
        long key = pos.asLong();
        if (!MACHINES.containsKey(key) && MACHINES.size() >= MAX_MACHINES) return;
        MACHINES.put(key, state);
    }

    static void clear() {
        PENDING.clear();
        MACHINES.clear();
        if (!loaded()) return;
        try {
            DhFar.reset();
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static void fail(Throwable t) {
        failed = true;
        ready = false;
        Wmd.LOGGER.warn("Distant Horizons far view switched off after an error", t);
    }
}
