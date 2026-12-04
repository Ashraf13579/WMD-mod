package com.ashraf.wmd;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.List;

import org.lwjgl.util.tinyfd.TinyFileDialogs;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public class StickerScreen extends Screen {

    static final int PW = 264, PH = 216;
    private static final String P = "gui.wmd.sticker.";

    private final InteractionHand hand;
    private int tab = 0;
    private String selectedId;
    private int scale, rot;

    private final int[][] canvas = new int[32][32];
    private int brushRgb = 0xE8ECF0;
    private boolean mirrorX = true;
    private int brushSize = 1;
    private int paintingBtn = -1;
    private EditBox nameBox;

    private byte[] importedPng;
    private ResourceLocation importPreviewTex;
    private boolean removeWhiteBg = false;
    private String importStatus = "";
    private volatile File pickedFile;

    public StickerScreen(InteractionHand hand) {
        super(Component.translatable(P + "title"));
        this.hand = hand;
        Minecraft mc = Minecraft.getInstance();
        ItemStack st = mc.player != null ? mc.player.getItemInHand(hand) : ItemStack.EMPTY;
        this.selectedId = DecalApplicatorItem.getStickerId(st);
        this.scale = DecalApplicatorItem.getScale(st);
        this.rot = DecalApplicatorItem.getRot(st);
        PacketDistributor.sendToServer(new StickerPayloads.Request(""));
    }

    static void open(InteractionHand hand) {
        Minecraft.getInstance().setScreen(new StickerScreen(hand));
    }

    void onUploaded(String id) {
        this.selectedId = id;
        this.tab = 0;
        syncConfig();
        rebuildWidgets();
    }

    private int px() { return (width - PW) / 2; }
    private int py() { return (height - PH) / 2; }

    private void syncConfig() {
        PacketDistributor.sendToServer(new StickerPayloads.Config(hand == InteractionHand.OFF_HAND, selectedId, scale, rot));
    }

    @Override
    protected void init() {
        int x = px(), y = py();
        String[] tKeys = { "tab.library", "tab.editor", "tab.import" };
        for (int i = 0; i < 3; i++) {
            final int ti = i;
            addRenderableWidget(new WmdUi.KitButton(x + 8 + i * 84, y + 26, 80, 14,
                    Component.translatable(P + tKeys[i]), b -> {
                        tab = ti;
                        WmdUi.tab();
                        rebuildWidgets();
                    }));
        }

        if (tab == 0) {

            addRenderableWidget(new WmdUi.KitButton(x + 8, y + PH - 42, 56, 14,
                    Component.literal("Size: " + scale + "x"), b -> {
                        scale = (scale % 4) + 1;
                        WmdUi.click();
                        syncConfig();
                        rebuildWidgets();
                    }));
            addRenderableWidget(new WmdUi.KitButton(x + 68, y + PH - 42, 62, 14,
                    Component.literal("Rot: " + (rot * 90) + "\u00B0"), b -> {
                        rot = (rot + 1) & 3;
                        WmdUi.click();
                        syncConfig();
                        rebuildWidgets();
                    }));
            if (!StickerStore.isBuiltin(selectedId)) {
                addRenderableWidget(new WmdUi.KitButton(x + 134, y + PH - 42, 58, 14,
                        Component.translatable(P + "delete"), b -> {
                            PacketDistributor.sendToServer(new StickerPayloads.Delete(selectedId));
                            selectedId = "builtin:star";
                            WmdUi.click();
                            syncConfig();
                            rebuildWidgets();
                        }));
            }
            addRenderableWidget(new WmdUi.KitButton(x + 196, y + PH - 42, 60, 14,
                    Component.translatable("gui.wmd.security.back"), b -> onClose()));
        } else if (tab == 1) {

            int rx = x + 146;
            nameBox = new EditBox(font, rx, y + 48, 108, 14, Component.literal("Name"));
            nameBox.setMaxLength(StickerStore.MAX_NAME);
            nameBox.setValue("Patch");
            addRenderableWidget(nameBox);

            addRenderableWidget(new WmdUi.KitButton(rx, y + 112, 52, 14,
                    Component.literal(mirrorX ? "Mir: ON" : "Mir: OFF"), b -> {
                        mirrorX = !mirrorX;
                        WmdUi.click();
                        rebuildWidgets();
                    }));
            addRenderableWidget(new WmdUi.KitButton(rx + 56, y + 112, 52, 14,
                    Component.literal("Pen: " + brushSize + "px"), b -> {
                        brushSize = brushSize == 1 ? 2 : 1;
                        WmdUi.click();
                        rebuildWidgets();
                    }));
            addRenderableWidget(new WmdUi.KitButton(rx, y + 130, 52, 14,
                    Component.translatable(P + "clear"), b -> {
                        for (int r = 0; r < 32; r++) java.util.Arrays.fill(canvas[r], 0);
                        WmdUi.click();
                    }));
            addRenderableWidget(new WmdUi.KitButton(rx + 56, y + 130, 52, 14,
                    Component.translatable(P + "upload"), b -> {
                        byte[] png = ClientStickers.encodePixels(canvas);
                        if (png != null && StickerStore.validPng(png)) {
                            PacketDistributor.sendToServer(new StickerPayloads.Upload(nameBox.getValue(), png));
                            WmdUi.confirm();
                        } else {
                            WmdUi.deny();
                        }
                    }));
            addRenderableWidget(new WmdUi.KitButton(x + 8, y + PH - 22, PW - 16, 14,
                    Component.translatable("gui.wmd.security.back"), b -> onClose()));
        } else {

            int rx = x + 116;
            nameBox = new EditBox(font, rx, y + 52, 138, 14, Component.literal("Name"));
            nameBox.setMaxLength(StickerStore.MAX_NAME);
            nameBox.setValue("Emblem");
            addRenderableWidget(nameBox);

            addRenderableWidget(new WmdUi.KitButton(rx, y + 72, 138, 16,
                    Component.translatable(P + "browse"), b -> startFilePicker()));
            addRenderableWidget(new WmdUi.KitButton(rx, y + 94, 138, 14,
                    Component.literal(removeWhiteBg ? "Strip White BG: ON" : "Strip White BG: OFF"), b -> {
                        removeWhiteBg = !removeWhiteBg;
                        WmdUi.click();
                        if (pickedFile != null) loadPickedFile(pickedFile);
                        rebuildWidgets();
                    }));
            addRenderableWidget(new WmdUi.KitButton(rx, y + 114, 138, 16,
                    Component.translatable(P + "upload"), b -> {
                        if (importedPng != null && StickerStore.validPng(importedPng)) {
                            PacketDistributor.sendToServer(new StickerPayloads.Upload(nameBox.getValue(), importedPng));
                            WmdUi.confirm();
                        } else {
                            importStatus = "Pick a PNG or JPG first";
                            WmdUi.deny();
                        }
                    }));
            addRenderableWidget(new WmdUi.KitButton(x + 8, y + PH - 22, PW - 16, 14,
                    Component.translatable("gui.wmd.security.back"), b -> onClose()));
        }
    }

    private void startFilePicker() {
        importStatus = "Opening file picker...";
        Thread t = new Thread(() -> {
            String path = TinyFileDialogs.tinyfd_openFileDialog("Import Sticker (PNG / JPG)", "", null, "Images (*.png, *.jpg)", false);
            if (path != null && !path.isEmpty()) {
                File f = new File(path);
                if (f.isFile()) {
                    pickedFile = f;
                    Minecraft.getInstance().execute(() -> loadPickedFile(f));
                }
            } else {
                Minecraft.getInstance().execute(() -> importStatus = "Cancelled.");
            }
        }, "wmd-sticker-picker");
        t.setDaemon(true);
        t.start();
    }

    private void loadPickedFile(File f) {
        byte[] png = ClientStickers.importImageFile(f, removeWhiteBg);
        if (png == null) {
            importedPng = null;
            importStatus = "Failed or >16 KB";
            return;
        }
        importedPng = png;
        importStatus = String.format("Ready (%d bytes)", png.length);
        if (nameBox != null && (nameBox.getValue().isEmpty() || "Emblem".equals(nameBox.getValue()))) {
            String base = f.getName().replaceFirst("\\.[^.]+$", "");
            nameBox.setValue(base.length() > StickerStore.MAX_NAME ? base.substring(0, StickerStore.MAX_NAME) : base);
        }
        try {
            NativeImage ni = NativeImage.read(new ByteArrayInputStream(png));
            DynamicTexture dt = new DynamicTexture(ni);
            importPreviewTex = Minecraft.getInstance().getTextureManager().register("wmd_st_preview", dt);
        } catch (Exception ignored) {}
    }

    @Override
    public void onClose() {
        syncConfig();
        super.onClose();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = px(), y = py();
        WmdUi.panel(g, x, y, PW, PH);
        WmdUi.header(g, font, x, y, PW, new ItemStack(AirBlocks.DECAL_APPLICATOR.get()),
                Component.translatable(P + "title"), Component.literal(scale + "x"), WmdUi.K_INFO, false);

        int tx = x + 8 + tab * 84;
        g.fill(tx + 2, y + 41, tx + 78, y + 43, WmdUi.CYAN);

        if (tab == 0) renderLibrary(g, x, y, mx, my);
        else if (tab == 1) renderEditor(g, x, y, mx, my);
        else renderImport(g, x, y);
    }

    private void renderLibrary(GuiGraphics g, int x, int y, int mx, int my) {

        g.drawString(font, "Military Stencils", x + 10, y + 47, WmdUi.TEXT_MUTED, false);
        for (int i = 0; i < StickerStore.BUILTIN_IDS.length; i++) {
            drawThumb(g, x + 10 + i * 31, y + 58, 26, StickerStore.BUILTIN_IDS[i], mx, my);
        }
        WmdUi.divider(g, x + 6, y + 90, PW - 12);
        List<StickerStore.Summary> custom = ClientStickers.playerList();
        g.drawString(font, "Custom Stickers (" + custom.size() + "/" + StickerStore.MAX_PER_PLAYER + ")", x + 10, y + 95, WmdUi.TEXT_MUTED, false);
        if (custom.isEmpty()) {
            g.drawString(font, "Use Patch Editor or Import tab to add yours.", x + 10, y + 114, WmdUi.TEXT_DIM, false);
        } else {
            for (int i = 0; i < Math.min(custom.size(), 16); i++) {
                int cx = x + 10 + (i % 8) * 31;
                int cy = y + 107 + (i / 8) * 30;
                drawThumb(g, cx, cy, 26, custom.get(i).id(), mx, my);
            }
        }
        g.drawString(font, "R-click block: stamp  |  Shift+R: clear", x + 10, y + PH - 18, WmdUi.TEXT_DIM, false);
    }

    private void drawThumb(GuiGraphics g, int tx, int ty, int sz, String id, int mx, int my) {
        WmdUi.well(g, tx, ty, sz, sz);
        ResourceLocation rl = ClientStickers.textureOf(id);
        if (rl != null) g.blit(rl, tx + 1, ty + 1, 0, 0, sz - 2, sz - 2, sz - 2, sz - 2);
        boolean sel = id.equals(selectedId);
        boolean hov = mx >= tx && mx < tx + sz && my >= ty && my < ty + sz;
        if (sel || hov) {
            int col = sel ? WmdUi.CYAN : WmdUi.TEXT;
            g.fill(tx, ty, tx + sz, ty + 1, col);
            g.fill(tx, ty + sz - 1, tx + sz, ty + sz, col);
            g.fill(tx, ty, tx + 1, ty + sz, col);
            g.fill(tx + sz - 1, ty, tx + sz, ty + sz, col);
        }
    }

    private void renderEditor(GuiGraphics g, int x, int y, int mx, int my) {
        int cx = x + 10, cy = y + 48;
        WmdUi.well(g, cx, cy, 128, 128);
        for (int py0 = 0; py0 < 32; py0++) {
            for (int px0 = 0; px0 < 32; px0++) {
                int bg = ((px0 + py0) & 1) == 0 ? 0xFF1A2028 : 0xFF222A34;
                g.fill(cx + px0 * 4, cy + py0 * 4, cx + px0 * 4 + 4, cy + py0 * 4 + 4, bg);
                int c = canvas[py0][px0];
                if ((c >>> 24) > 0) g.fill(cx + px0 * 4, cy + py0 * 4, cx + px0 * 4 + 4, cy + py0 * 4 + 4, c);
            }
        }
        if (mirrorX) g.fill(cx + 63, cy, cx + 65, cy + 128, 0x663AC2D5);

        int rx = x + 146;
        for (int i = 0; i < 12; i++) {
            int sx = rx + (i % 6) * 18, sy = y + 68 + (i / 6) * 18;
            int rgb = i == 11 ? 0xFFFFFF : PaintState.PRESET_RGB[i];
            WmdUi.well(g, sx, sy, 16, 16);
            g.fill(sx + 1, sy + 1, sx + 15, sy + 15, 0xFF000000 | rgb);
            if (brushRgb == rgb) {
                g.fill(sx, sy, sx + 16, sy + 1, WmdUi.CYAN);
                g.fill(sx, sy + 15, sx + 16, sy + 16, WmdUi.CYAN);
            }
        }
        g.drawString(font, "L-click: draw | R-click: erase", x + 10, y + 180, WmdUi.TEXT_DIM, false);
    }

    private void renderImport(GuiGraphics g, int x, int y) {
        int pvX = x + 14, pvY = y + 52;
        WmdUi.well(g, pvX, pvY, 92, 92);
        if (importPreviewTex != null) {
            g.blit(importPreviewTex, pvX + 2, pvY + 2, 0, 0, 88, 88, 88, 88);
        } else {
            g.drawCenteredString(font, "Preview", pvX + 46, pvY + 42, WmdUi.TEXT_DIM);
        }
        if (!importStatus.isEmpty()) {
            g.drawString(font, importStatus, x + 116, y + 138, WmdUi.TEXT_MUTED, false);
        }
        g.drawString(font, "Auto-scaled to 64x64 PNG (max 16 KB)", x + 14, y + 156, WmdUi.TEXT_DIM, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = px(), y = py();
        if (tab == 0 && button == 0) {
            for (int i = 0; i < StickerStore.BUILTIN_IDS.length; i++) {
                int tx = x + 10 + i * 31, ty = y + 58;
                if (mx >= tx && mx < tx + 26 && my >= ty && my < ty + 26) {
                    selectedId = StickerStore.BUILTIN_IDS[i];
                    WmdUi.click();
                    syncConfig();
                    rebuildWidgets();
                    return true;
                }
            }
            List<StickerStore.Summary> custom = ClientStickers.playerList();
            for (int i = 0; i < Math.min(custom.size(), 16); i++) {
                int tx = x + 10 + (i % 8) * 31, ty = y + 107 + (i / 8) * 30;
                if (mx >= tx && mx < tx + 26 && my >= ty && my < ty + 26) {
                    selectedId = custom.get(i).id();
                    WmdUi.click();
                    syncConfig();
                    rebuildWidgets();
                    return true;
                }
            }
        } else if (tab == 1) {

            if (paintCanvasAt(mx, my, button)) {
                paintingBtn = button;
                return true;
            }

            if (button == 0) {
                int rx = x + 146;
                for (int i = 0; i < 12; i++) {
                    int sx = rx + (i % 6) * 18, sy = y + 68 + (i / 6) * 18;
                    if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) {
                        brushRgb = i == 11 ? 0xFFFFFF : PaintState.PRESET_RGB[i];
                        WmdUi.click();
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (tab == 1 && paintingBtn >= 0) {
            paintCanvasAt(mx, my, paintingBtn);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        paintingBtn = -1;
        return super.mouseReleased(mx, my, button);
    }

    private boolean paintCanvasAt(double mx, double my, int button) {
        int cx = px() + 10, cy = py() + 48;
        int gx = (int) Math.floor((mx - cx) / 4.0);
        int gy = (int) Math.floor((my - cy) / 4.0);
        if (gx < 0 || gx >= 32 || gy < 0 || gy >= 32) return false;
        int col = button == 1 ? 0 : (0xFF000000 | brushRgb);
        for (int dy = 0; dy < brushSize; dy++) {
            for (int dx = 0; dx < brushSize; dx++) {
                int x0 = gx + dx, y0 = gy + dy;
                if (x0 >= 0 && x0 < 32 && y0 >= 0 && y0 < 32) {
                    canvas[y0][x0] = col;
                    if (mirrorX) canvas[y0][31 - x0] = col;
                }
            }
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
