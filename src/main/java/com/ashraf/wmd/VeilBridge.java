package com.ashraf.wmd;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

public final class VeilBridge {

    private VeilBridge() {}

    private static Boolean loaded;
    private static boolean failed;

    public static boolean active() {
        if (loaded == null) loaded = ModList.get().isLoaded("veil");
        return loaded && !failed;
    }

    private static boolean shaderPack;
    private static long shaderCheckedAt;
    private static boolean shaderChecked, shaderLogged, irisBroken;
    private static boolean irisLooked;
    private static Object irisApi;
    private static java.lang.reflect.Method irisInUse;

    private static Boolean irisInstalled;

    static boolean lightsOff() {
        if (irisInstalled == null) {
            irisInstalled = ModList.get().isLoaded("iris");
            if (irisInstalled) Wmd.LOGGER.info("[wmd] Iris is installed: Veil keeps its light buffers off (even with no shaderpack), so WMD's Veil lights are off; aircraft lights use block light");
        }
        if (vilc()) return false;
        return irisInstalled || shaderPackOn();
    }

    private static Boolean vilcInstalled;

    static boolean vilc() {
        if (vilcInstalled == null) {
            vilcInstalled = ModList.get().isLoaded("ymvilc");
            if (vilcInstalled) Wmd.LOGGER.info("[wmd] Veil Iris Lights Compat found: WMD's Veil lights stay on with Iris (client option veilLightsWithVilc)");
        }
        if (!vilcInstalled) return false;
        try { return ClientConfig.VEIL_LIGHTS_WITH_VILC.get(); } catch (RuntimeException e) { return true; }
    }

    static boolean shaderPackOn() {
        long t = now();

        if (shaderChecked && t >= shaderCheckedAt && t - shaderCheckedAt < 20) return shaderPack;
        shaderChecked = true;
        shaderCheckedAt = t;
        try {
            if (!irisLooked) {
                irisLooked = true;
                if (ModList.get().isLoaded("iris")) {
                    Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    irisApi = c.getMethod("getInstance").invoke(null);
                    irisInUse = c.getMethod("isShaderPackInUse");
                }
            }
            shaderPack = irisInUse != null ? Boolean.TRUE.equals(irisInUse.invoke(irisApi)) : irisBroken && ModList.get().isLoaded("irisveil");
        } catch (Throwable e) {
            irisInUse = null;
            irisBroken = true;
            shaderPack = ModList.get().isLoaded("irisveil");
        }
        if (shaderPack && !shaderLogged) { shaderLogged = true; Wmd.LOGGER.info("[wmd] Iris shaderpack in use: WMD's Veil point lights are off (irisveil cannot build veil:light/point)"); }
        return shaderPack;
    }

    private static java.lang.reflect.Method irisPackName;
    private static boolean packNameLooked;
    private static String packName = "";
    private static long packNameAt = Long.MIN_VALUE / 2;

    static boolean packNameHas(String fragment) {
        if (!shaderPackOn()) return false;
        long t = now();
        if (t < packNameAt || t - packNameAt >= 20) {
            packNameAt = t;
            try {
                if (!packNameLooked) {
                    packNameLooked = true;
                    irisPackName = Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName");
                }
                Object n = irisPackName != null ? irisPackName.invoke(null) : null;
                packName = n == null ? "" : n.toString().toLowerCase(java.util.Locale.ROOT);
            } catch (Throwable e) {
                irisPackName = null;
                packName = "";
            }
        }
        return packName.contains(fragment.toLowerCase(java.util.Locale.ROOT));
    }

    private static long now() {
        var level = Minecraft.getInstance().level;
        return level == null ? 0L : level.getGameTime();
    }

    public static void glow(long key, double x, double y, double z, float r, float g, float b, float radius, float brightness, long gameTime) {
        glow(key, x, y, z, r, g, b, radius, brightness, 0.0F, gameTime);
    }

    public static void machineGlow(long key, double x, double y, double z, float r, float g, float b, float radius, float brightness, float inscatter, long gameTime) {
        if (ClientHemp.darkAt(x, z)) return;
        glow(key, x, y, z, r, g, b, radius, brightness, inscatter, gameTime);
    }

    public static void machineGlow(long key, double x, double y, double z, float r, float g, float b, float radius, float brightness, long gameTime) {
        machineGlow(key, x, y, z, r, g, b, radius, brightness, 0.0F, gameTime);
    }

    public static void glow(long key, double x, double y, double z, float r, float g, float b, float radius, float brightness, float inscatter, long gameTime) {

        if (!active() || lightsOff()) { WmdLights.glow(key, x, y, z, r, g, b, radius, brightness, inscatter, gameTime); return; }
        try {
            VeilLights.glow(key, x, y, z, r, g, b, radius, brightness, inscatter, gameTime);
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void spot(long key, double x, double y, double z, double dx, double dy, double dz, float r, float g, float b, float angle, float distance, float brightness, long gameTime) {
        if (ClientHemp.darkAt(x, z)) return;

        if (!active() || lightsOff() || !VeilLights.SPOTS_OK) { WmdLights.spot(key, x, y, z, dx, dy, dz, r, g, b, angle, distance, brightness, gameTime); return; }
        try {
            VeilLights.spot(key, x, y, z, dx, dy, dz, r, g, b, angle, distance, brightness, gameTime);
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void flash(double x, double y, double z, float r, float g, float b, float radius, float brightness, int duration) {
        flash(x, y, z, r, g, b, radius, brightness, 0.0F, duration);
    }

    public static void flash(double x, double y, double z, float r, float g, float b, float radius, float brightness, float inscatter, int duration) {
        if (!active() || lightsOff()) { WmdLights.flash(x, y, z, r, g, b, radius, brightness, inscatter, duration, now()); return; }
        try {
            VeilLights.flash(x, y, z, r, g, b, radius, brightness, inscatter, duration, now());
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static double camDist(double x, double y, double z) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(new net.minecraft.world.phys.Vec3(x, y, z));
    }

    public static boolean quasar(String emitter, double x, double y, double z) {
        if (!active() || quasarFailed) return false;
        if (lightsOff()) {
            if (QUASAR_LIGHT_ONLY.contains(emitter)) return true;
            for (String p : QUASAR_LIT) if (emitter.startsWith(p) && !emitter.endsWith("_nl")) { emitter = emitter + "_nl"; break; }
        }
        try {
            VeilQuasar.spawn(emitter, x, y, z);
            return true;
        } catch (Throwable t) {
            quasarFailed = true;
            Wmd.LOGGER.error("Quasar particles disabled for this session (emitter " + emitter + ")", t);
            return false;
        }
    }

    private static boolean quasarFailed;

    private static final java.util.List<String> QUASAR_LIT = java.util.List.of("he_firelight_", "inc_droplight_", "tbx_light_", "nuk_light_", "emp_arcs_", "frag_flash_");
    private static final java.util.Set<String> QUASAR_LIGHT_ONLY = java.util.Set.of("decoy_flares_lit");

    public static void bloomNear(double x, double y, double z, double range, float strength) {
        if (!active()) return;
        double d = camDist(x, y, z);
        if (d >= range) return;
        try {
            VeilPost.bloom((float) (strength * (1.0 - d / range)));
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void haze(double x, double y, double z, double size, double range, float strength) {
        if (!active()) return;
        double d = camDist(x, y, z);
        if (d >= range) return;
        try {
            VeilPost.haze(x, y, z, size, (float) (strength * Math.min(1.0, 2.0 * (1.0 - d / range))));
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void lens(double x, double y, double z, double r, float strength) {
        if (!active() || r <= 0.01) return;
        if (camDist(x, y, z) >= 256.0) return;
        try {
            VeilPost.lens(x, y, z, r, strength);
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void dome(double x, double y, double z, double r, float strength) {
        if (!active() || r <= 0.5) return;
        if (camDist(x, y, z) >= r + Balance.GWG_FX_RANGE) return;
        try {
            VeilPost.dome(x, y, z, r, strength);
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void domePulse() {
        if (!active()) return;
        try {
            VeilPost.domePulse();
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void shock(double x, double y, double z) {
        if (!active()) return;
        try {
            VeilPost.shock(x, y, z);
        } catch (Throwable t) {
            fail(t);
        }
    }

    static void tick(long gameTime) {
        WmdLights.sweep(gameTime);
        if (!active()) return;
        try {
            VeilLights.sweep(gameTime);
            VeilPost.tick();
        } catch (Throwable t) {
            fail(t);
        }
    }

    static void frameStart() {
        if (!active()) return;
        VeilLights.prepareShadowGrid();
    }

    static void clear() {
        WmdLights.clear();
        if (!active()) return;
        try {
            VeilLights.clear();
            VeilPost.clear();
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static void fail(Throwable t) {
        failed = true;
        Wmd.LOGGER.error("Veil lights disabled for this session", t);
    }
}
