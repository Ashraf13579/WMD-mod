package com.ashraf.wmd;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public class SprayGunScreen extends Screen {

    static final int PW = 220, PH = 198;
    private static final String P = "gui.wmd.spray.";
    private static final String[] ZONE_KEYS = { "zone.primary", "zone.accent", "zone.trim", "zone.all" };

    private final InteractionHand hand;
    private int zone;
    private int r, g, b;
    private boolean strip;
    private int dragging = -1;

    public SprayGunScreen(InteractionHand hand) {
        super(Component.translatable(P + "title"));
        this.hand = hand;
        Minecraft mc = Minecraft.getInstance();
        ItemStack stack = mc.player != null ? mc.player.getItemInHand(hand) : ItemStack.EMPTY;
        this.zone = SprayGunItem.getZone(stack);
        int rgb = SprayGunItem.getColor(stack);
        if (rgb == 0) {
            this.strip = true;
            this.r = 125; this.g = 136; this.b = 148;
        } else {
            this.strip = false;
            this.r = (rgb >> 16) & 255;
            this.g = (rgb >> 8) & 255;
            this.b = rgb & 255;
        }
    }

    static void open(InteractionHand hand) {
        Minecraft.getInstance().setScreen(new SprayGunScreen(hand));
    }

    private int px() { return (width - PW) / 2; }
    private int py() { return (height - PH) / 2; }

    private int currentRgb() {
        return PaintState.encodeColor((r << 16) | (g << 8) | b, strip);
    }

    private void syncServer() {
        PacketDistributor.sendToServer(new SprayGunPayload(hand == InteractionHand.OFF_HAND, zone, currentRgb()));
    }

    @Override
    protected void init() {
        int x = px(), y = py();
        int bw = 49;
        for (int i = 0; i < 4; i++) {
            final int z = i;
            addRenderableWidget(new WmdUi.KitButton(x + 8 + i * (bw + 2), y + 28, bw, 14,
                    Component.translatable(P + ZONE_KEYS[i]), btn -> {
                        zone = z;
                        WmdUi.tab();
                        syncServer();
                    }));
        }
        addRenderableWidget(new WmdUi.KitButton(x + 8, y + PH - 22, PW - 16, 14,
                Component.translatable("gui.wmd.security.back"), btn -> onClose()));
    }

    @Override
    public void onClose() {
        syncServer();
        super.onClose();
    }

    private int swatchX(int idx) { return px() + 10 + (idx % 6) * 34; }
    private int swatchY(int idx) { return py() + 52 + (idx / 6) * 20; }
    private static final int SW = 30, SH = 16;

    private int sliderX() { return px() + 72; }
    private int sliderY(int ch) { return py() + 100 + ch * 16; }
    private static final int SLW = 112, SLH = 10;

    @Override
    public void renderBackground(GuiGraphics gr, int mx, int my, float pt) {
        super.renderBackground(gr, mx, my, pt);
        int x = px(), y = py();
        WmdUi.panel(gr, x, y, PW, PH);
        Component chip = Component.translatable(P + ZONE_KEYS[zone]);
        WmdUi.header(gr, font, x, y, PW, new ItemStack(AirBlocks.SPRAY_GUN.get()),
                Component.translatable(P + "title"), chip, strip ? WmdUi.K_WARN : WmdUi.K_INFO, false);

        int zx = x + 8 + zone * 51;
        gr.fill(zx + 2, y + 43, zx + 47, y + 45, WmdUi.CYAN);

        int cur = currentRgb();
        for (int i = 0; i < PaintState.PRESET_RGB.length; i++) {
            int sx = swatchX(i), sy = swatchY(i);
            int rgb = PaintState.PRESET_RGB[i];
            boolean sel = (rgb == 0 && strip) || (!strip && rgb != 0 && cur == PaintState.encodeColor(rgb, false));
            boolean hov = mx >= sx && mx < sx + SW && my >= sy && my < sy + SH;
            WmdUi.well(gr, sx, sy, SW, SH);
            if (rgb == 0) {
                gr.fill(sx + 1, sy + 1, sx + SW - 1, sy + SH - 1, 0xFF1A2028);
                gr.drawCenteredString(font, "CLR", sx + SW / 2, sy + 4, WmdUi.WARN);
            } else {
                gr.fill(sx + 1, sy + 1, sx + SW - 1, sy + SH - 1, 0xFF000000 | rgb);
            }
            if (sel || hov) {
                int col = sel ? WmdUi.CYAN : WmdUi.TEXT;
                gr.fill(sx, sy, sx + SW, sy + 1, col);
                gr.fill(sx, sy + SH - 1, sx + SW, sy + SH, col);
                gr.fill(sx, sy, sx + 1, sy + SH, col);
                gr.fill(sx + SW - 1, sy, sx + SW, sy + SH, col);
            }
        }

        WmdUi.divider(gr, x + 6, y + 92, PW - 12);

        int pvX = x + 10, pvY = y + 98, pvW = 46, pvH = 34;
        WmdUi.well(gr, pvX, pvY, pvW, pvH);
        if (strip) {
            gr.fill(pvX + 1, pvY + 1, pvX + pvW - 1, pvY + pvH - 1, 0xFF1A2028);
            gr.drawCenteredString(font, Component.translatable(P + "strip"), pvX + pvW / 2, pvY + 13, WmdUi.WARN);
        } else {
            gr.fill(pvX + 1, pvY + 1, pvX + pvW - 1, pvY + pvH - 1, 0xFF000000 | cur);
        }
        String hex = strip ? "CLEAR" : String.format("#%06X", cur);
        gr.drawCenteredString(font, hex, pvX + pvW / 2, pvY + pvH + 4, WmdUi.TEXT_MUTED);

        int[] vals = { r, g, b };
        String[] chLbl = { "R", "G", "B" };
        int[] barCols = { 0xFFD94A4A, 0xFF4AD97A, 0xFF4A90D9 };
        for (int ch = 0; ch < 3; ch++) {
            int sx = sliderX(), sy = sliderY(ch);
            gr.drawString(font, chLbl[ch], sx - 10, sy + 1, WmdUi.TEXT_MUTED, false);
            WmdUi.well(gr, sx, sy, SLW, SLH);
            int fillW = Math.round((vals[ch] / 255.0F) * (SLW - 2));
            if (fillW > 0) gr.fill(sx + 1, sy + 1, sx + 1 + fillW, sy + SLH - 1, strip ? 0xFF444D58 : barCols[ch]);
            int kx = sx + 1 + fillW;
            gr.fill(Math.max(sx + 1, kx - 1), sy, Math.min(sx + SLW - 1, kx + 2), sy + SLH, WmdUi.TEXT);
            gr.drawString(font, Integer.toString(vals[ch]), sx + SLW + 5, sy + 1, WmdUi.TEXT, false);
        }

        WmdUi.divider(gr, x + 6, y + 150, PW - 12);
        Component hint = Component.translatable(P + "hint");
        int hw = font.width(hint);
        int cx = x + PW / 2;
        if (hw <= PW - 12) gr.drawString(font, hint, cx - hw / 2, y + 156, WmdUi.TEXT_MUTED, false);
        else {
            float sc = (PW - 12) / (float) hw;
            gr.pose().pushPose();
            gr.pose().translate(x + 6, y + 156 + (1.0F - sc) * 4.0F, 0.0F);
            gr.pose().scale(sc, sc, 1.0F);
            gr.drawString(font, hint, 0, 0, WmdUi.TEXT_MUTED, false);
            gr.pose().popPose();
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (int i = 0; i < PaintState.PRESET_RGB.length; i++) {
                int sx = swatchX(i), sy = swatchY(i);
                if (mx >= sx && mx < sx + SW && my >= sy && my < sy + SH) {
                    int rgb = PaintState.PRESET_RGB[i];
                    if (rgb == 0) {
                        strip = true;
                    } else {
                        strip = false;
                        r = (rgb >> 16) & 255;
                        g = (rgb >> 8) & 255;
                        b = rgb & 255;
                    }
                    WmdUi.click();
                    syncServer();
                    return true;
                }
            }
            for (int ch = 0; ch < 3; ch++) {
                int sx = sliderX(), sy = sliderY(ch);
                if (mx >= sx - 2 && mx <= sx + SLW + 2 && my >= sy - 2 && my <= sy + SLH + 2) {
                    dragging = ch;
                    updateSlider(ch, mx);
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging >= 0 && button == 0) {
            updateSlider(dragging, mx);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging >= 0) {
            dragging = -1;
            syncServer();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    private void updateSlider(int ch, double mx) {
        int v = Mth.clamp((int) Math.round(((mx - sliderX()) / (double) SLW) * 255.0), 0, 255);
        strip = false;
        if (ch == 0) r = v;
        else if (ch == 1) g = v;
        else b = v;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
