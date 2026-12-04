package com.ashraf.wmd;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;

public class IntelScreen extends Screen {

    private static final int W = 340, H = 214, ROWS = 13, ROW_H = 10;
    private static final String P = "gui.wmd.intel.";

    private static final int[] COL = { 0, 88, 124, 148, 186, 236 };
    private final Screen parent;
    private final BlockPos from;
    private int left, top, scroll, sel = -1, ticks, seen = -1, lastAsk = -1000;
    private Button use;

    public IntelScreen(Screen parent, BlockPos from) {
        super(Component.translatable(P + "title"));
        this.parent = parent;
        this.from = from == null ? BlockPos.ZERO : from;
    }

    private static List<PhotoIntel.Row> rows() { return IntelPayloads.Client.ROWS; }

    private void ask() { PacketDistributor.sendToServer(new IntelPayloads.Ask(from)); lastAsk = ticks; }

    @Override
    protected void init() {
        left = (width - W) / 2; top = (height - H) / 2;
        if (seen < 0) ask();
        int by = top + H - 22;
        use = addRenderableWidget(new WmdUi.KitButton(left + 8, by, 120, 16, Component.translatable(P + "use"), b -> useSelected(), true));
        use.active = sel >= 0 && sel < rows().size() && IntelTab.hasTargetBoxes(parent);
        if (!IntelTab.hasTargetBoxes(parent)) use.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(P + "no_target")));
        addRenderableWidget(new WmdUi.KitButton(left + W - 8 - 70, by, 70, 16, Component.translatable(P + "back"), b -> onClose()));
        seen = IntelPayloads.Client.version;
    }

    private void useSelected() {
        List<PhotoIntel.Row> r = rows();
        if (sel < 0 || sel >= r.size()) { WmdUi.deny(); return; }
        BlockPos p = r.get(sel).pos();
        IntelTab.fillLater(parent, p.getX(), p.getY(), p.getZ());
        WmdUi.confirm();
        onClose();
    }

    @Override
    public void tick() {
        ticks++;
        if (ticks - lastAsk >= Balance.PHOTO_ASK_GAP + 10) ask();
        if (IntelPayloads.Client.version != seen) { if (sel >= rows().size()) sel = -1; rebuildWidgets(); }
    }

    @Override
    public void onClose() { Minecraft.getInstance().setScreen(parent); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int ly = top + 38;
        if (WmdUi.over(mx, my, left + 8, ly, W - 16, ROWS * ROW_H)) {
            int i = scroll + (int) ((my - ly) / ROW_H);
            if (i >= 0 && i < rows().size()) { sel = i; WmdUi.click(); rebuildWidgets(); }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Mth.clamp(scroll - (int) Math.signum(sy), 0, Math.max(0, rows().size() - ROWS));
        return true;
    }

    private static String fit(net.minecraft.client.gui.Font f, String s, int w) {
        if (f.width(s) <= w) return s;
        while (s.length() > 1 && f.width(s + ".") > w) s = s.substring(0, s.length() - 1);
        return s + ".";
    }

    private static String machineName(String id) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, id));
        return b == Blocks.AIR ? id : b.getName().getString();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        List<PhotoIntel.Row> r = rows();
        WmdUi.panel(g, left, top, W, H);
        WmdUi.header(g, font, left, top, W, Icon.get(), title, Component.translatable(P + "chip", r.size()), r.isEmpty() ? WmdUi.K_IDLE : WmdUi.K_WARN, false);
        int ly = top + 38;
        String[] cols = { "col_machine", "col_x", "col_y", "col_z", "col_owner", "col_status" };
        for (int c = 0; c < cols.length; c++) g.drawString(font, Component.translatable(P + cols[c]), left + 11 + COL[c], top + 27, WmdUi.TEXT_DIM, false);
        Component lc = Component.translatable(P + "col_left");
        g.drawString(font, lc, left + W - 12 - font.width(lc), top + 27, WmdUi.TEXT_DIM, false);
        WmdUi.well(g, left + 8, ly, W - 16, ROWS * ROW_H);
        if (r.isEmpty()) WmdUi.drawFit(g, font, Component.translatable(P + (seen < 0 || IntelPayloads.Client.version == 0 ? "wait" : "none")), left + 12, ly + 3, W - 24, WmdUi.TEXT_DIM);
        for (int k = 0; k < ROWS; k++) {
            int i = scroll + k;
            if (i >= r.size()) break;
            PhotoIntel.Row row = r.get(i);
            int y = ly + k * ROW_H + 1;
            if (i == sel) { g.fill(left + 9, y - 1, left + W - 9, y + ROW_H - 1, 0xFF2D3A4A); g.fill(left + 9, y - 1, left + 10, y + ROW_H - 1, WmdUi.ORANGE); }
            int x = left + 11;
            g.drawString(font, fit(font, row.decoy() ? Component.translatable(P + "decoy").getString() + " " + machineName(row.block()) : machineName(row.block()), 84), x, y, row.decoy() ? WmdUi.ORANGE : WmdUi.TEXT, false);
            g.drawString(font, Integer.toString(row.pos().getX()), x + COL[1], y, WmdUi.TEXT, false);
            g.drawString(font, Integer.toString(row.pos().getY()), x + COL[2], y, WmdUi.TEXT_MUTED, false);
            g.drawString(font, Integer.toString(row.pos().getZ()), x + COL[3], y, WmdUi.TEXT, false);
            g.drawString(font, fit(font, row.owner(), 46), x + COL[4], y, WmdUi.TEXT_MUTED, false);
            String st = row.status() == PhotoIntel.ST_ACTIVE ? "active" : row.status() == PhotoIntel.ST_DESTROYED ? "destroyed" : "nosignal";
            int sc = row.status() == PhotoIntel.ST_ACTIVE ? WmdUi.BAD : row.status() == PhotoIntel.ST_DESTROYED ? WmdUi.GOOD : WmdUi.TEXT_DIM;
            g.drawString(font, fit(font, Component.translatable(P + st).getString(), 56), x + COL[5], y, sc, false);
            String lf = Math.max(0, row.leftSec() / 60) + "m";
            g.drawString(font, lf, left + W - 12 - font.width(lf), y, WmdUi.TEXT_DIM, false);
        }
        if (r.size() > ROWS) {
            int th = Math.max(8, ROWS * ROW_H * ROWS / r.size()), ty = ly + (ROWS * ROW_H - th) * scroll / Math.max(1, r.size() - ROWS);
            g.fill(left + W - 10, ty, left + W - 9, ty + th, WmdUi.BLUE_LIGHT);
        }
        if (sel >= 0 && sel < r.size()) {
            PhotoIntel.Row row = r.get(sel);
            String dim = row.dim().contains(":") ? row.dim().substring(row.dim().indexOf(':') + 1) : row.dim();
            Component fe = row.feMax() > 0 ? Component.translatable(P + "fe", row.fe(), row.feMax()) : Component.translatable(P + "nofe");
            WmdUi.drawFit(g, font, Component.translatable(P + "detail", machineName(row.block()), dim, row.ageSec() / 60, fe), left + 8, ly + ROWS * ROW_H + 5, W - 16, WmdUi.TEXT_MUTED);
        }
    }

    private static final class Icon {
        static ItemStack get() { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "cc_recon_wall"))); }
    }
}
