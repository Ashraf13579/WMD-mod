package com.ashraf.wmd;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

final class JetDamageHud {

    private JetDamageHud() {}

    private static final int SCALE = 4;
    private static final int[] COLOUR = { 0xB03C9E62, 0xD0E8A63C, 0xE0E0483C };

    static void render(GuiGraphics g, Font font, BlockPos cockpit, Component extinguishKey) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(cockpit) instanceof JetCockpitBlockEntity c) || !c.framedShown()) return;
        String zones = c.frameZonesShown(), info = c.frameInfoShown();
        if (zones.isEmpty()) return;
        AirframeType t = c.frameType();
        double left = t.shape.halfSpan() - 0.5, front = -t.shape.noseZ() - 0.2;
        int W = (int) Math.round(2 * left * SCALE), H = (int) Math.round((t.shape.tailZ() + front + 0.2) * SCALE);
        int below = 8 + 3 * 10;
        int x0 = g.guiWidth() - W - 10, y0 = g.guiHeight() - JetHud.RWR_TOP - 4 - below - H;
        boolean flash = (mc.level.getGameTime() / 5) % 2 == 0;
        g.fill(x0 - 4, y0 - 4, x0 + W + 4, y0 + H + 4, 0x70101820);
        AirframeZone[] all = AirframeZone.values();
        for (int i = all.length - 1; i >= 0 && i < zones.length(); i--) {
            AirframeZone z = all[i];
            if (!t.has(z)) continue;
            char ch = zones.charAt(i);
            boolean fire = ch >= 'a';
            int st = Math.max(0, Math.min(3, fire ? ch - 'a' : ch - '0'));
            int ax = x0 + (int) Math.round((t.x0(z) + left) * SCALE), bx = x0 + (int) Math.round((t.x1(z) + left) * SCALE);
            int ay = y0 + (int) Math.round((t.z0(z) + front) * SCALE), by = y0 + (int) Math.round((t.z1(z) + front) * SCALE);
            bx = Math.max(ax + 3, bx);
            by = Math.max(ay + 3, by);
            if (st >= 3) {
                g.renderOutline(ax, ay, bx - ax, by - ay, 0x90606870);
                continue;
            }
            g.fill(ax, ay, bx - 1, by - 1, fire && flash ? 0xFFFF8A20 : COLOUR[st]);
        }
        String[] v = info.split(",");
        int line = y0 + H + 8, tx = x0 - 4;
        if (v.length >= 4) {
            int widest = Math.max(font.width(Component.translatable("hud.wmd.jet.dmg.shield", v[0])), Math.max(font.width(Component.translatable("hud.wmd.jet.dmg.ext", v[1], extinguishKey)),
                    font.width(Component.translatable("hud.wmd.jet.dmg.decoy", v[2]))));
            tx = Math.min(tx, g.guiWidth() - 6 - widest);
            if (!v[0].equals("-1")) { g.drawString(font, Component.translatable("hud.wmd.jet.dmg.shield", v[0]), tx, line, 0xFF6FD8FF); line += 10; }
            g.drawString(font, Component.translatable("hud.wmd.jet.dmg.ext", v[1], extinguishKey), tx, line, zones.chars().anyMatch(k -> k >= 'a') ? 0xFFFF8A20 : JetHud.GREEN_DIM);
            line += 10;
            if (!v[2].equals("0")) { g.drawString(font, Component.translatable("hud.wmd.jet.dmg.decoy", v[2]), tx, line, JetHud.GREEN_DIM); line += 10; }
            if (zones.chars().anyMatch(k -> k >= 'a') && flash) g.drawString(font, Component.translatable("hud.wmd.jet.dmg.fire"), tx, y0 - 16, 0xFFFF8A20);
            if (v[3].equals("1") && flash) g.drawCenteredString(font, Component.translatable("hud.wmd.jet.dmg.eject"), g.guiWidth() / 2, g.guiHeight() / 2 - 48, JetHud.RED);
        }
    }
}
