package com.ashraf.wmd;

import java.lang.reflect.Field;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid = Wmd.MODID, value = Dist.CLIENT)
public final class IntelTab {

    private IntelTab() {}

    static final Set<String> OFFENSIVE = Set.of(
            "TerminalScreen", "LaunchCellScreen", "CruiseLauncherScreen", "SwarmLauncherScreen", "CcScreen",
            "ArtilleryGunScreen", "MlrsScreen", "SuperGunScreen", "PlasmaMortarScreen", "CoastalBatteryScreen", "FireControlScreen", "RailgunScreen",
            "DroneScreen", "BigDroneScreen", "DroneHiveScreen", "BombSightScreen", "BombRackScreen",
            "RodScreen", "AsteroidBayScreen", "MirrorScreen", "StationScreen", "StormGeneratorScreen", "TorpedoScreen");

    private static Screen on;
    private static int tx, ty;

    private static Screen fillScreen;
    private static int[] fill;

    static boolean offensive(Screen s) { return s != null && OFFENSIVE.contains(s.getClass().getSimpleName()); }

    @SubscribeEvent
    static void onInit(ScreenEvent.Init.Post event) {
        Screen s = event.getScreen();
        if (fillScreen != null && s == fillScreen) { apply(s, fill); fillScreen = null; fill = null; }
        if (!offensive(s)) { if (!(s instanceof IntelScreen)) on = null; return; }
        int x = Integer.MIN_VALUE, y = Integer.MIN_VALUE;
        for (GuiEventListener l : event.getListenersList())
            if (l instanceof WmdUi.TabButton t) {
                if (x == Integer.MIN_VALUE || t.getX() < x) x = t.getX();
                y = Math.max(y, t.getY() + 24);
            }
        if (x == Integer.MIN_VALUE) {
            if (!(s instanceof AbstractContainerScreen<?> cs)) { on = null; return; }
            x = cs.getGuiLeft() - 23; y = cs.getGuiTop() + 22;
        }
        on = s; tx = x; ty = y;
    }

    @SubscribeEvent
    static void onRender(ScreenEvent.Render.Post event) {
        if (on == null || event.getScreen() != on) return;
        boolean hover = WmdUi.over(event.getMouseX(), event.getMouseY(), tx, ty, 23, 22);
        WmdUi.tab(event.getGuiGraphics(), tx, ty, "icon_intel", false, hover);
        if (hover) event.getGuiGraphics().renderTooltip(Minecraft.getInstance().font, Component.translatable("gui.wmd.intel.tab"), event.getMouseX(), event.getMouseY());
    }

    @SubscribeEvent
    static void onClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (on == null || event.getScreen() != on || event.getButton() != 0) return;
        if (!WmdUi.over(event.getMouseX(), event.getMouseY(), tx, ty, 23, 22)) return;
        if (on instanceof AbstractContainerScreen<?> cs && !cs.getMenu().getCarried().isEmpty()) return;
        event.setCanceled(true);
        WmdUi.tab();
        Minecraft.getInstance().setScreen(new IntelScreen(on, posOf(on)));
    }

    private static BlockPos posOf(Screen s) {
        if (s instanceof AbstractContainerScreen<?> cs) {
            try {
                var m = cs.getMenu().getClass().getMethod("getPos");
                if (m.invoke(cs.getMenu()) instanceof BlockPos p) return p;
            } catch (ReflectiveOperationException | RuntimeException ignored) { }
        }
        var pl = Minecraft.getInstance().player;
        return pl == null ? BlockPos.ZERO : pl.blockPosition();
    }

    static void fillLater(Screen s, int x, int y, int z) { fillScreen = s; fill = new int[] { x, y, z }; }

    static boolean hasTargetBoxes(Screen s) { return s != null && (field(s, "xBox") != null || field(s, "fx") != null); }

    private static Field field(Screen s, String name) {
        for (Class<?> c = s.getClass(); c != null && c != Screen.class; c = c.getSuperclass())
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f; } catch (NoSuchFieldException ignored) { }
        return null;
    }

    private static Object get(Screen s, String name) {
        Field f = field(s, name);
        try { return f == null ? null : f.get(s); } catch (IllegalAccessException e) { return null; }
    }

    private static void apply(Screen s, int[] v) {
        Object xb = get(s, "xBox"), yb = get(s, "yBox"), zb = get(s, "zBox");
        if (xb == null) { xb = get(s, "fx"); zb = get(s, "fz"); }
        int row = 0;
        if (xb instanceof EditBox[] xs) {
            for (int i = 0; i < xs.length; i++) if (xs[i] != null && xs[i].getValue().isBlank()) { row = i; break; }
            xb = xs.length > row ? xs[row] : null;
            if (zb instanceof EditBox[] zs) zb = zs.length > row ? zs[row] : null;
            if (yb instanceof EditBox[] ys) yb = ys.length > row ? ys[row] : null;
        }
        set(xb, v[0]); set(yb, v[1]); set(zb, v[2]);
    }

    private static void set(Object box, int value) { if (box instanceof EditBox e) e.setValue(Integer.toString(value)); }
}
