package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public class JetConsoleScreen extends AbstractContainerScreen<JetConsoleMenu> {

    static final int W = 420, H = 236, COL_W = 108, L_X = 6, R_X = W - 6 - COL_W, ROW_Y = 23, ROW_H = 16, BTN_H = 14;
    static final int PV_X = 120, PV_Y = 40, PV_W = 180, PV_H = 110;
    static final int BOX_Y = 153, LIST_X = PV_X, LIST_Y = 165, LINE_H = 8, LIST_ROWS = 4;

    static final int LIST_FROM = 3, LIST_LINE = 11;
    private static final String P = "gui.wmd.jetcon.";

    private static final String[] TAB_KEYS = { "airframe", "systems", "weapons", "upgrades", "upgrades_def", "upgrades_mis", "jets" },
            TAB_ICONS = { "icon_wing", "icon_power", "icon_weapon", "icon_upgrades", "icon_lock", "icon_camera", "icon_jet" };

    private static final int CARDS = 6, CARD_H = 25, CARD_STEP = 26;
    private static final String[] STORE_IDS = { "pylon", "launch_rail", "gun_pod", "rocket_pod", "jammer_pod", "drogue_pod", "targeting_pod", "drop_tank" };

    private static final int UP_SPLIT = JetDesign.Up.FRONT_FINS.ordinal();

    private static final JetDesign.Opt[][] TAB_OPTS = {
            {},
            {},
            JetDesign.LOADOUT,
            { JetDesign.Opt.U_SHIELD, JetDesign.Opt.U_DECOY, JetDesign.Opt.U_VECTOR, JetDesign.Opt.U_ARMOUR, JetDesign.Opt.U_BOOSTER, JetDesign.Opt.U_RACK } };

    private static final int[] SHOWN_TABS = { CARDS, 2, 3, 4, 5 };
    private static int lastTab = CARDS;

    private final WmdUi.KitButton[] buttons = new WmdUi.KitButton[JetDesign.Opt.values().length];
    private final String[] tipShown = new String[JetDesign.Opt.values().length];
    private final WmdUi.KitButton[] upButtons = new WmdUi.KitButton[JetDesign.Up.values().length];
    private final String[] upTipShown = new String[JetDesign.Up.values().length];
    private WmdUi.KitButton buildBtn, serviceBtn, presetBtn, loadParkedBtn;
    private final List<Card> cards = new ArrayList<>();
    private float pvYaw = 35.0F, pvPitch = 24.0F, pvZoom = 1.0F;
    private boolean dragPv;
    private int listScroll;

    private JetDesign.Opt listOpen;
    private long factsDesign = -1L;
    private Facts facts;

    public JetConsoleScreen(JetConsoleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = W;
        this.imageHeight = H;
    }

    private static int tabOf(JetDesign.Opt o) {
        for (int t = 0; t < TAB_OPTS.length; t++)
            for (JetDesign.Opt x : TAB_OPTS[t]) if (x == o) return t;
        return -1;
    }

    private static List<JetDesign.Opt> optionsOf(int t) {
        List<JetDesign.Opt> out = new ArrayList<>(Arrays.asList(TAB_OPTS[t]));
        for (JetDesign.Opt o : JetDesign.Opt.values()) if (tabOf(o) == t && !out.contains(o)) out.add(o);
        return out;
    }

    @Override
    protected void init() {
        super.init();
        listOpen = null;
        Arrays.fill(tipShown, null);
        if (lastTab < 2) lastTab = CARDS;
        for (int k = 0; k < SHOWN_TABS.length; k++) addRenderableWidget(new SideTab(SHOWN_TABS[k], leftPos - 23, topPos + 22 + k * 24));
        cards.clear();
        AirframeType[] jets = AirframeType.values();
        int half = (jets.length + 1) / 2;
        for (int i = 0; i < jets.length; i++)
            if (JetDesign.cardDesign(jets[i]) >= 0L)
                cards.add(addRenderableWidget(new Card(jets[i], leftPos + (i < half ? L_X : R_X), topPos + ROW_Y + (i % half) * CARD_STEP)));
        for (int t = 0; t < TAB_OPTS.length; t++) {
            List<JetDesign.Opt> opts = optionsOf(t);
            int rows = (opts.size() + 1) / 2;
            for (int i = 0; i < opts.size(); i++) {
                JetDesign.Opt o = opts.get(i);
                int bx = leftPos + (i < rows ? L_X : R_X), by = topPos + ROW_Y + (i % rows) * ROW_H;
                buttons[o.ordinal()] = addRenderableWidget(new WmdUi.KitButton(bx, by, COL_W, BTN_H, label(o), b -> pressed(o)));
            }
        }
        for (int t = 4; t <= 5; t++) {
            List<JetDesign.Up> ups = upsOf(t);
            int rows = (ups.size() + 1) / 2;
            for (int i = 0; i < ups.size(); i++) {
                JetDesign.Up u = ups.get(i);
                int bx = leftPos + (i < rows ? L_X : R_X), by = topPos + ROW_Y + (i % rows) * ROW_H;
                upButtons[u.ordinal()] = addRenderableWidget(new WmdUi.KitButton(bx, by, COL_W, BTN_H, upLabel(u), b -> send(JetConsoleMenu.BTN_UP + u.ordinal())));
            }
        }
        Arrays.fill(upTipShown, null);
        presetBtn = addRenderableWidget(new WmdUi.KitButton(leftPos + PV_X, topPos + ROW_Y, PV_W, BTN_H, presetLabel(), b -> lastTabCards()));
        loadParkedBtn = addRenderableWidget(new WmdUi.KitButton(leftPos + PV_X + PV_W - 58, topPos + ROW_Y, 58, BTN_H, Component.translatable(P + "load_parked"), b -> send(JetConsoleMenu.BTN_LOAD_PARKED)));
        loadParkedBtn.setTooltip(Tooltip.create(Component.translatable(P + "load_parked.tip")));
        buildBtn = addRenderableWidget(new WmdUi.KitButton(leftPos + PV_X, topPos + 203, 88, 16, Component.translatable(P + "build"), b -> send(canRefit() ? JetConsoleMenu.BTN_REFIT : JetConsoleMenu.BTN_BUILD)));
        serviceBtn = addRenderableWidget(new WmdUi.KitButton(leftPos + PV_X + 92, topPos + 203, 88, 16, Component.translatable(P + "service"), b -> send(JetConsoleMenu.BTN_SERVICE)));
        refresh();
    }

    private void lastTabCards() { selectTab(CARDS); }

    private List<JetRecipe.Need> recipeLines() {
        if (minecraft == null || minecraft.level == null) return List.of();
        return JetRecipe.jetCostCached(minecraft.level.getRecipeManager(), minecraft.level.registryAccess(), menu.design(), menu.extUsed());
    }

    private static List<JetDesign.Up> upsOf(int t) {
        List<JetDesign.Up> out = new ArrayList<>();
        for (JetDesign.Up u : JetDesign.Up.values()) if ((u.ordinal() < UP_SPLIT ? 4 : 5) == t) out.add(u);
        return out;
    }

    private Component upLabel(JetDesign.Up u) {
        return Component.translatable(P + "line", Component.translatable(P + "u." + u.name().toLowerCase(Locale.ROOT)),
                Component.translatable(P + "v." + (u.on(menu.extUsed()) ? "yes" : "no")));
    }

    private String upTip(JetDesign.Up u, long design, int ext) {
        String why = u.why(design);
        if (why != null) return P + why;
        if (!u.on(ext)) {
            String r = JetDesign.refuse(design, u.set(ext, true));
            if (r != null) return P + "tip.up_" + r;
        }
        return P + "utip." + u.name().toLowerCase(Locale.ROOT);
    }

    private int powerUsed() {
        int p = 0;
        for (AirframeUpgrade u : JetDesign.upgradeSet(menu.design(), menu.ext())) p += u.power;
        return p;
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private void pressed(JetDesign.Opt o) {
        if (o.choices > LIST_FROM) listOpen = o;
        else send(o.ordinal());
    }

    private void selectTab(int t) {
        lastTab = t;
        listOpen = null;
        refresh();
    }

    private Component label(JetDesign.Opt o) {
        return Component.translatable(P + "line", Component.translatable(P + "o." + o.name().toLowerCase(Locale.ROOT)), Component.translatable(o.valueKey(menu.design())));
    }

    private Component presetLabel() {
        return Component.translatable(P + "preset", Component.translatable(JetDesign.presetKey(menu.design())));
    }

    private String tipKey(JetDesign.Opt o, long design) {
        if (o == JetDesign.Opt.U_SHIELD && JetDesign.onePiece(design) && JetDesign.airframe(design).bornShield()) return P + "tip.born_shield";
        if (!o.applies(design)) return P + "tip.fixed";
        boolean store = o == JetDesign.Opt.PYLONS || o == JetDesign.Opt.RAIL || o == JetDesign.Opt.GUN || o == JetDesign.Opt.ROCKET || o == JetDesign.Opt.JAMMER || o == JetDesign.Opt.DROGUE;
        int wing = JetDesign.Opt.WING.get(design);
        if (store && !JetDesign.b2(design) && wing == 8) return P + "tip.no_stores";
        return P + "tip." + o.name().toLowerCase(Locale.ROOT);
    }

    private void refresh() {
        long design = menu.design();
        for (JetDesign.Opt o : JetDesign.Opt.values()) {
            WmdUi.KitButton b = buttons[o.ordinal()];
            if (b == null) continue;
            b.visible = tabOf(o) == lastTab;
            b.active = o.applies(design);
            b.setMessage(label(o));
            String tip = tipKey(o, design);
            if (!tip.equals(tipShown[o.ordinal()])) {
                tipShown[o.ordinal()] = tip;
                b.setTooltip(Tooltip.create(Component.translatable(tip)));
            }
        }
        int ext = menu.extUsed();
        for (JetDesign.Up u : JetDesign.Up.values()) {
            WmdUi.KitButton b = upButtons[u.ordinal()];
            if (b == null) continue;
            b.visible = (u.ordinal() < UP_SPLIT ? 4 : 5) == lastTab;
            b.active = u.applies(design);
            b.setMessage(upLabel(u));
            String tip = upTip(u, design, ext);
            if (!tip.equals(upTipShown[u.ordinal()])) {
                upTipShown[u.ordinal()] = tip;
                b.setTooltip(Tooltip.create(Component.translatable(tip)));
            }
        }
        for (Card c : cards) c.visible = lastTab == CARDS;
        if (listOpen != null && !listOpen.applies(design)) listOpen = null;
        if (presetBtn != null) {
            boolean hasParked = menu.linked() && menu.parkedJet() >= 0;
            presetBtn.setWidth(hasParked ? PV_W - 60 : PV_W);
            presetBtn.setMessage(presetLabel());
            if (loadParkedBtn != null) {
                loadParkedBtn.visible = hasParked;
                loadParkedBtn.active = hasParked && !menu.building();
            }
        }
        if (buildBtn != null) {
            buildBtn.setMessage(Component.translatable(P + (menu.building() ? "stop" : canRefit() ? "refit" : "build")));
            buildBtn.active = menu.linked() && (menu.building() || !menu.busyOther());
        }
        if (serviceBtn != null) serviceBtn.active = menu.linked() && !menu.building();
    }

    private boolean canRefit() {
        int p = menu.parkedJet();
        AirframeType af = JetDesign.airframe(menu.design());
        return menu.linked() && p >= 0 && af != null && af.ordinal() == p;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (!dragPv) pvYaw = (pvYaw + 0.6F) % 360.0F;
        refresh();
    }

    private int[] listRect() {
        WmdUi.KitButton b = buttons[listOpen.ordinal()];
        int w = 86;
        for (int v = 0; v < listOpen.choices; v++) w = Math.max(w, font.width(valueName(listOpen, v)) + 16);
        int h = listOpen.choices * LIST_LINE + 8;
        int x = b.getX() < leftPos + PV_X ? b.getX() + COL_W + 2 : b.getX() - w - 2;
        int y = Math.max(topPos + 4, Math.min(b.getY(), topPos + H - h - 4));
        return new int[] { x, y, w, h };
    }

    private Component valueName(JetDesign.Opt o, int v) { return Component.translatable(o.valueKey(o.set(menu.design(), v))); }

    private int listLine(double mx, double my) {
        int[] r = listRect();
        if (mx < r[0] || mx >= r[0] + r[2] || my < r[1] + 4) return -1;
        int v = (int) ((my - r[1] - 4) / LIST_LINE);
        return v < listOpen.choices ? v : -1;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean open = listOpen != null;
        super.render(g, open ? -1 : mouseX, open ? -1 : mouseY, partialTick);
        if (!open) return;
        int[] r = listRect();
        int now = listOpen.get(menu.design()), over = listLine(mouseX, mouseY);
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 400.0F);
        WmdUi.drawer(g, r[0], r[1], r[2], r[3]);
        for (int v = 0; v < listOpen.choices; v++) {
            int y = r[1] + 4 + v * LIST_LINE;
            if (v == now || v == over) g.fill(r[0] + 4, y, r[0] + r[2] - 4, y + LIST_LINE - 1, v == now ? 0xFF2D3A4A : 0xFF263040);
            if (v == now) g.fill(r[0] + 4, y, r[0] + 6, y + LIST_LINE - 1, WmdUi.BLUE);
            g.drawString(font, valueName(listOpen, v), r[0] + 10, y + 1, WmdUi.TEXT, false);
        }
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (listOpen != null) {
            int v = button == 0 ? listLine(mx, my) : -1;
            if (v >= 0) {
                send(JetConsoleMenu.BTN_SET + listOpen.ordinal() * JetConsoleMenu.SET_STEP + v);
                WmdUi.click();
            }
            listOpen = null;
            return true;
        }
        int px = leftPos + PV_X, py = topPos + PV_Y;
        if (button == 0 && mx >= px && mx <= px + PV_W && my >= py && my <= py + PV_H) {
            dragPv = true;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (listOpen != null && key == 256) {
            listOpen = null;
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragPv) {
            pvYaw += (float) dx * 1.4F;
            pvPitch = Math.max(-75.0F, Math.min(85.0F, pvPitch + (float) dy * 1.2F));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragPv = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (listOpen != null) return true;
        int px = leftPos + PV_X, py = topPos + PV_Y;
        if (mx >= px && mx <= px + PV_W && my >= py && my <= py + PV_H) {
            pvZoom = Math.max(0.6F, Math.min(1.8F, pvZoom + (float) Math.signum(scrollY) * 0.12F));
            return true;
        }
        int lx = leftPos + LIST_X, ly = topPos + LIST_Y - 12;
        if (mx >= lx && mx <= lx + PV_W && my >= ly && my <= topPos + 200) {
            int max = Math.max(0, recipeLines().size() - LIST_ROWS);
            listScroll = Math.max(0, Math.min(max, listScroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    public List<Rect2i> kitExtraAreas() { return List.of(new Rect2i(leftPos - 23, topPos + 22, 26, SHOWN_TABS.length * 24)); }

    private final class SideTab extends Button {
        private final int tab;

        SideTab(int tab, int x, int y) {
            super(x, y, 23, 22, Component.translatable(P + "tab." + TAB_KEYS[tab]), b -> {}, DEFAULT_NARRATION);
            this.tab = tab;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override public void onPress() { selectTab(tab); }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            WmdUi.tab(g, getX(), getY(), TAB_ICONS[tab], tab == lastTab, isHoveredOrFocused());
        }

        @Override public void playDownSound(net.minecraft.client.sounds.SoundManager sm) { WmdUi.tab(); }
    }

    private static java.util.Map<AirframeType, float[]> cardBars;

    private static float[] barsOf(AirframeType t) {
        if (cardBars == null) {
            java.util.Map<AirframeType, float[]> raw = new java.util.EnumMap<>(AirframeType.class);
            float[] lo = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE }, hi = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
            for (AirframeType a : AirframeType.values()) {
                long d = JetDesign.cardDesign(a);
                if (d < 0L) continue;
                JetDesign.Stats st = JetDesign.stats(d);
                float[] v = { st.hp(), st.agility(), (float) -Math.log(Math.max(0.005F, st.rcs())) };
                raw.put(a, v);
                for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], v[k]); hi[k] = Math.max(hi[k], v[k]); }
            }
            java.util.Map<AirframeType, float[]> out = new java.util.EnumMap<>(AirframeType.class);
            for (Map.Entry<AirframeType, float[]> e : raw.entrySet()) {
                float[] v = new float[3];
                for (int k = 0; k < 3; k++) v[k] = 0.2F + 0.8F * (hi[k] > lo[k] ? (e.getValue()[k] - lo[k]) / (hi[k] - lo[k]) : 1.0F);
                out.put(e.getKey(), v);
            }
            cardBars = out;
        }
        return cardBars.getOrDefault(t, new float[] { 0.2F, 0.2F, 0.2F });
    }

    private static Component cardTip(AirframeType t) {
        long d = JetDesign.cardDesign(t);
        JetDesign.Stats st = JetDesign.stats(d);
        Facts f = factsOf(d);
        net.minecraft.network.chat.MutableComponent born = Component.empty();
        for (JetDesign.Up u : JetDesign.Up.values()) {
            if (!u.born(d)) continue;
            if (!born.getSiblings().isEmpty()) born.append(", ");
            born.append(Component.translatable(P + "u." + u.name().toLowerCase(Locale.ROOT)));
        }
        net.minecraft.network.chat.MutableComponent tip = Component.translatable(P + "card.tip", Component.translatable(P + "p." + t.preset),
                String.format("%,d", st.hp()), String.format("%.0f", st.lift()), String.format("%.2fx", st.agility()), String.format("%.2fx", st.drag()),
                String.format("%.2fx", st.rcs()), f.width() + " x " + f.length(), f.stores());
        if (!born.getSiblings().isEmpty()) tip.append(Component.translatable(P + "card.born", born));
        return tip;
    }

    private final class Card extends Button {
        private final AirframeType jet;
        private final ResourceLocation picture;

        Card(AirframeType jet, int x, int y) {
            super(x, y, COL_W, CARD_H, Component.translatable(P + "p." + jet.preset), b -> {}, DEFAULT_NARRATION);
            this.jet = jet;
            this.picture = ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "textures/gui/jetcard/" + jet.mesh + ".png");
            setTooltip(Tooltip.create(cardTip(jet)));
        }

        @Override public void onPress() { send(JetConsoleMenu.BTN_CARD + jet.ordinal()); }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            long d = menu.design();
            boolean sel = JetDesign.onePiece(d) && JetDesign.airframe(d) == jet;
            WmdUi.well(g, x + 1, y + 1, w - 2, h - 2);
            if (sel || isHoveredOrFocused()) g.fill(x + 1, y + 1, x + w - 1, y + h - 1, sel ? 0xFF2D3A4A : 0xFF263040);
            g.blit(picture, x + 2, y + 2, 42, 22, 0.0F, 0.0F, 84, 44, 84, 44);
            if (sel) {
                g.renderOutline(x, y, w, h, WmdUi.BLUE);
                g.fill(x + w - 4, y + 2, x + w - 2, y + h - 2, WmdUi.BLUE);
            }
            WmdUi.drawFit(g, font, getMessage(), x + 47, y + 3, w - 53, sel ? WmdUi.BLUE_LIGHT : WmdUi.TEXT);
            float[] bars = barsOf(jet);
            int[] col = { WmdUi.CYAN, WmdUi.BLUE_LIGHT, WmdUi.GOOD };
            int bw = w - 53;
            for (int k = 0; k < 3; k++) {
                int by = y + 13 + k * 3;
                g.fill(x + 47, by, x + 47 + bw, by + 2, 0xFF1A2430);
                g.fill(x + 47, by, x + 47 + Math.max(1, (int) (bw * bars[k])), by + 2, col[k]);
            }
        }
    }

    private record Facts(int width, int length, int bays, int fuel, int stores) {}

    private static Facts factsOf(long design) {
        int x0 = 0, x1 = 0, z0 = 0, z1 = 0, bays = 0, fuel = 0, stores = 0;
        for (JetDesign.Cell c : JetDesign.cells(design)) {
            BlockPos p = new BlockPos(c.x(), c.y(), c.z());
            x0 = Math.min(x0, p.getX()); x1 = Math.max(x1, p.getX()); z0 = Math.min(z0, p.getZ()); z1 = Math.max(z1, p.getZ());
            BlockState st = GantryCabinetBlockEntity.buildState(c, Direction.NORTH);
            if (st.getBlock() instanceof MachineBlock mb) {
                for (BlockPos l : mb.footprint(st)) {
                    BlockPos q = Machines.toWorld(p, st.getValue(MachineBlock.FACING), Machines.mount(st), l.getX(), l.getY(), l.getZ());
                    x0 = Math.min(x0, q.getX()); x1 = Math.max(x1, q.getX()); z0 = Math.min(z0, q.getZ()); z1 = Math.max(z1, q.getZ());
                }
            }
            switch (c.id()) {
                case "weapons_bay" -> bays++;
                case "fuel_tank" -> fuel += Balance.FUEL_TANK_MB;
                case "drop_tank" -> fuel += Balance.DROP_TANK_MB;
                case "pylon", "launch_rail", "gun_pod", "rocket_pod", "jammer_pod", "drogue_pod" -> stores++;
                default -> {}
            }
        }
        return new Facts(x1 - x0 + 1, z1 - z0 + 1, bays, fuel, stores);
    }

    private void box(GuiGraphics g, int x, int y, String head, String[] keys, String[] values) {
        g.drawString(font, Component.translatable(P + head), x + 1, y, WmdUi.TEXT, false);
        WmdUi.well(g, x + 1, y + 11, COL_W - 2, 52);
        for (int i = 0; i < keys.length; i++) {
            int ly = y + 14 + i * 10;
            WmdUi.drawFit(g, font, Component.translatable(P + keys[i]), x + 5, ly, COL_W - 14 - font.width(values[i]), WmdUi.TEXT_MUTED);
            g.drawString(font, values[i], x + COL_W - 5 - font.width(values[i]), ly, WmdUi.CYAN, false);
        }
    }

    private static boolean hiddenRawModule(String id) {
        return "air_brake".equals(id) || "drag_chute".equals(id) || "countermeasure_dispenser".equals(id)
                || "jet_power_core".equals(id) || "fuel_tank".equals(id) || "nose_radar".equals(id) || "lift_fan".equals(id)
                || "active_cloak".equals(id) || "craft_shield".equals(id);
    }

    private static int previewFit(JetDesign.Cell c) {
        return switch (c.id()) {
            case "landing_gear" -> c.x() == 0 ? (c.z() <= -3 ? ModWingBlock.FIT_NOSE : ModWingBlock.FIT_NONE) : ModWingBlock.FIT_WING;
            case "tailhook" -> ModWingBlock.FIT_TAIL;
            case "pylon", "launch_rail", "gun_pod", "rocket_pod", "jammer_pod", "drogue_pod", "targeting_pod", "drop_tank" -> ModWingBlock.FIT_WING;
            case "refuel_probe" -> c.x() == 1 ? ModWingBlock.FIT_PROBE : ModWingBlock.FIT_NONE;
            default -> -1;
        };
    }

    private static boolean skipPreviewBone(JetDesign.Cell c, String bone, long design) {
        if ("ribs_inner".equals(bone) || "stub_jagged".equals(bone)) return true;
        String id = c.id();
        int fit = previewFit(c);
        if (fit >= 0) return ModFit.hides(fit, bone);
        if ("twin_jet".equals(id) || "single_jet".equals(id)) return JetDesign.b2(design) || (JetDesign.Opt.ENGINE.get(design) != 2 && "housing".equals(bone));
        if ("stealth_jet".equals(id)) return JetDesign.b2(design) || !(JetDesign.Opt.TAIL.get(design) == 5 ? "fit_tail_nh" : "fit_tail").equals(bone);
        if (JetDesign.b2(design)) {
            boolean bay = JetDesign.Opt.BAY.on(design);
            if ("gear_cover".equals(bone)) return JetDesign.Opt.GEAR.on(design);
            if (bone.startsWith("bay_cover")) return bay;
            if (bone.startsWith("bay_nose")) return !bay;
            if ("mod_b2_rear".equals(id) && ("flap".equals(bone) || "aileron".equals(bone))) return !JetDesign.Opt.FLARES.on(design);
            if ("bay_core".equals(bone)) return !JetDesign.Opt.CORE.on(design);
            if ("bay_tank_l".equals(bone)) return !JetDesign.Opt.TANKS.on(design);
            return false;
        }
        if ("mod_tail_twin".equals(id) || "mod_tail_single".equals(id) || "mod_tail_v".equals(id) || "mod_tail_h".equals(id) || "mod_tail_t".equals(id) || "mod_tail_nighthawk".equals(id) || "mod_tail_f22".equals(id) || "mod_tail_f35".equals(id) || "mod_tail_fa18".equals(id) || "mod_tail_f14".equals(id) || "mod_tail_su34".equals(id) || "mod_tail_a10".equals(id)) {
            int eng = JetDesign.Opt.ENGINE.get(design);
            boolean twin = eng == 0 || eng == 1, single = eng == 4, none = eng == 5;
            if (bone.startsWith("mod_brake") || "mod_airbrake".equals(bone) || "mod_airbrake_well".equals(bone)) return !JetDesign.Opt.BRAKES.on(design);
            if ("mod_chute".equals(bone)) return !JetDesign.Opt.CHUTE.on(design);
            if ("mod_cm_l".equals(bone) || "mod_cm_r".equals(bone)) return !JetDesign.Opt.FLARES.on(design);
            if ("fair_l".equals(bone) || "fair_r".equals(bone) || "fair_mid".equals(bone)) return !twin;
            if ("fair_c".equals(bone)) return !single;
            if ("bay_fill_l".equals(bone) || "bay_fill_r".equals(bone)) return !none;
        } else if ("mod_systems_plug".equals(id)) {
            int plug = JetDesign.Opt.PLUG.get(design);
            if ("bay_fill".equals(bone)) return plug == 2 || plug == 3;
            if ("bay_cover".equals(bone)) return plug == 2;
            if ("bay_side".equals(bone)) return plug != 2;
            if ("bay_top".equals(bone)) return plug == 3 || plug == 4;
            if ("fan_duct".equals(bone) || bone.startsWith("vtol_")) return plug != 3;
            if (bone.startsWith("shield_") || "nav_glow".equals(bone)) return plug != 4;
            if ("bay_tank_l".equals(bone)) return !JetDesign.Opt.TANKS.on(design);
            if ("bay_cloak".equals(bone)) return !JetDesign.Opt.CLOAK.on(design);
        } else if ("mod_spine_dorsal".equals(id) || "mod_bay_mid".equals(id) || "mod_vtol_mid".equals(id) || "mod_mid_awacs".equals(id) || "mod_mid_shield".equals(id) || "mod_belly_hull".equals(id)) {
            if (("mod_spine_dorsal".equals(id) || "mod_bay_mid".equals(id) || "mod_vtol_mid".equals(id) || "mod_mid_awacs".equals(id)) && ("flap".equals(bone) || "aileron".equals(bone)))
                return !JetDesign.Opt.FLARES.on(design);
            if ("bay_core".equals(bone)) return !JetDesign.Opt.CORE.on(design);
            if ("bay_tank_l".equals(bone) || "bay_tank_r".equals(bone)) return !JetDesign.Opt.TANKS.on(design);
            if ("bay_cover".equals(bone)) return "mod_vtol_mid".equals(id) || "mod_mid_shield".equals(id) || ("mod_bay_mid".equals(id) && JetDesign.Opt.BAY.on(design));
        }
        return false;
    }

    static boolean skipFrameBone(String b, java.util.Set<String> fitted) {
        if (b.endsWith("_hurt") || b.endsWith("_crit") || b.endsWith("_stub")) return true;
        if (b.startsWith("u_")) {
            int i = b.indexOf("__");
            return i < 0 || !fitted.contains(b.substring(2, i));
        }
        if (b.startsWith("m_vec_")) return !fitted.contains("vector");
        if (b.startsWith("m_nozzle_")) return fitted.contains("vector");
        if (b.startsWith("m_awdome")) return !fitted.contains("awacs");
        return b.startsWith("m_orb");
    }

    private static boolean isLowered(String id) {
        for (ModWingBlock.Kind k : ModWingBlock.Kind.values()) if (k.id.equals(id)) return k.lowered();
        return false;
    }

    private void renderPreview(GuiGraphics g, int px, int py) {
        g.fill(px, py, px + PV_W, py + PV_H, 0xFF0A111A);
        g.renderOutline(px, py, PV_W, PV_H, 0xFF284664);
        if (minecraft == null) return;
        g.flush();
        g.enableScissor(px + 1, py + 1, px + PV_W - 1, py + PV_H - 1);
        Lighting.setupForEntityInInventory();
        RenderSystem.enableDepthTest();
        var ps = g.pose();
        ps.pushPose();
        ps.translate(px + PV_W * 0.5F, py + PV_H * 0.54F, 150.0F);
        float sc = 7.8F * pvZoom;
        ps.scale(sc, -sc, sc);
        ps.mulPose(Axis.XP.rotationDegrees(pvPitch));
        ps.mulPose(Axis.YP.rotationDegrees(pvYaw));
        ps.translate(0.0F, -0.5F, -2.0F);
        MultiBufferSource.BufferSource buf = minecraft.renderBuffers().bufferSource();
        long design = menu.design();
        int engOpt = JetDesign.Opt.ENGINE.get(design);
        List<JetDesign.Cell> cells = JetDesign.cells(design, menu.extUsed());
        AirframeType ft = JetDesign.onePiece(design) ? JetDesign.airframe(design) : null;
        MeshModel fm = ft != null ? MeshModel.named(ft.mesh) : null;
        boolean framed = fm != null && fm.hasAny();
        if (framed) {
            java.util.Set<String> fitted = new java.util.HashSet<>();
            for (AirframeUpgrade u : JetDesign.upgradeSet(design, menu.extUsed())) fitted.add(u.id);
            JetDesign.Cell ck = null;
            for (JetDesign.Cell c : cells) if (c.id().startsWith("mod_cockpit") || "mod_b2_front".equals(c.id())) { ck = c; break; }
            ps.pushPose();
            if (ck != null) ps.translate(ck.x(), ck.y(), ck.z() + ("mod_cockpit_tandem".equals(ck.id()) || "mod_b2_front".equals(ck.id()) ? 0.5F : 0.0F));
            fm.drawAll(ps.last(), buf, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, b -> skipFrameBone(b, fitted));
            ps.popPose();
        }
        for (JetDesign.Cell c : cells) {
            if (framed && !Arrays.asList(STORE_IDS).contains(c.id())) continue;
            if (hiddenRawModule(c.id()) && !(JetDesign.b2(design) && ("air_brake".equals(c.id()) || "drag_chute".equals(c.id())))) continue;
            String meshId = "twin_jet".equals(c.id()) ? (engOpt == 1 ? "twin_jet_vector_bare" : engOpt == 2 ? "twin_jet_v" : "twin_jet_round_bare")
                    : "single_jet".equals(c.id()) ? "single_jet_bare" : c.id();
            MeshModel m = MeshModel.named(meshId);
            if (!m.hasAny()) continue;
            ps.pushPose();
            float cy = c.y() - (isLowered(c.id()) ? 1.0F : 0.0F);
            float cz = c.z() - ("mod_cockpit_tandem".equals(c.id()) || "mod_b2_front".equals(c.id()) ? 1.5F : c.south() ? 1.0F : 0.0F);
            ps.translate(c.x(), cy, cz);
            if (c.down()) { ps.translate(0.0F, 1.0F, 0.0F); ps.mulPose(Axis.XP.rotationDegrees(180.0F)); }
            if (c.top()) { ps.translate(0.0F, 0.5F, 0.0F); ps.mulPose(Axis.XP.rotationDegrees(90.0F)); ps.translate(0.0F, -0.5F, 0.0F); }
            if (c.mirror()) ps.scale(-1.0F, 1.0F, 1.0F);
            m.drawAll(ps.last(), buf, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, b -> skipPreviewBone(c, b, design));
            ps.popPose();
        }
        buf.endBatch();
        ps.popPose();
        RenderSystem.disableDepthTest();
        Lighting.setupFor3DItems();
        g.disableScissor();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        WmdUi.panel(g, x, y, W, H);
        List<JetRecipe.Need> bill = recipeLines();
        int missing = 0, i = 0;
        for (int k = 0; k < bill.size(); k++) missing += Math.max(0, menu.need(k) - menu.have(k));
        boolean free = minecraft != null && minecraft.player != null && minecraft.player.hasInfiniteMaterials();
        if (free) missing = 0;
        ItemStack icon = new ItemStack(AirBlocks.JET_CONSOLE_ITEM.get());
        Component chip = !menu.linked() ? Component.translatable(P + "no_cabinet")
                : menu.building() ? Component.translatable(P + "building", menu.buildDone(), menu.buildTotal())
                : free ? Component.translatable(P + "creative") : missing == 0 ? Component.translatable(P + "ready") : Component.translatable(P + "missing", missing);
        int chipKind = !menu.linked() ? WmdUi.K_BAD : (menu.building() || missing == 0) ? WmdUi.K_GOOD : WmdUi.K_WARN;
        WmdUi.header(g, font, x, y, W, icon, title, chip, chipKind, false);
        renderPreview(g, x + PV_X, y + PV_Y);
        long design = menu.design();
        if (facts == null || factsDesign != design) { facts = factsOf(design); factsDesign = design; }
        JetDesign.Stats stJet = JetDesign.stats(design);
        if (lastTab != CARDS) {
            box(g, x + L_X, y + BOX_Y, "perf", new String[] { "perf_hp", "perf_lift", "perf_agil", "perf_drag", "perf_rcs" },
                    new String[] { String.format("%,d", stJet.hp()), String.format("%.0f", stJet.lift()), String.format("%.2fx", stJet.agility()), String.format("%.2fx", stJet.drag()), String.format("%.2fx", stJet.rcs()) });
            box(g, x + R_X, y + BOX_Y, "build_head", new String[] { "size", "bays", "fuel", "stores", "short" },
                    new String[] { facts.width() + " x " + facts.length(), String.valueOf(facts.bays()), String.format("%,d mB", facts.fuel()), String.valueOf(facts.stores()), String.valueOf(missing) });
        }
        g.drawString(font, Component.translatable(P + "parts"), x + LIST_X, y + BOX_Y + 1, WmdUi.TEXT, false);
        if (lastTab >= 3 && lastTab <= 5 && JetDesign.onePiece(design)) {
            int used = powerUsed();
            WmdUi.drawFit(g, font, Component.translatable(P + "power", used, Balance.AFD_POWER), x + L_X, y + ROW_Y + 7 * ROW_H + 2, COL_W,
                    used > Balance.AFD_POWER ? WmdUi.BAD : WmdUi.CYAN);
        }
        int maxScroll = Math.max(0, bill.size() - LIST_ROWS);
        if (listScroll > maxScroll) listScroll = maxScroll;
        if (maxScroll > 0) {
            String pg = (listScroll + 1) + "-" + Math.min(bill.size(), listScroll + LIST_ROWS) + "/" + bill.size();
            g.drawString(font, pg, x + LIST_X + PV_W - font.width(pg), y + BOX_Y + 1, WmdUi.TEXT_DIM, false);
        }
        var pose = g.pose();
        i = 0;
        int row = 0;
        for (JetRecipe.Need e : bill) {
            int have = menu.have(i), need = free ? e.count() : menu.need(i);
            if (i >= listScroll && row < LIST_ROWS) {
                Component name = e.shown().getHoverName();
                pose.pushPose();
                pose.translate(x + LIST_X, y + LIST_Y + row * LINE_H, 0);
                pose.scale(0.75F, 0.75F, 1.0F);
                WmdUi.drawFit(g, font, free ? Component.translatable(P + "item_free", need, name) : Component.translatable(P + "item", Math.min(have, 99), need, name), 0, 0, (int) (PV_W / 0.75F),
                        free || have >= need ? WmdUi.CYAN : WmdUi.WARN);
                pose.popPose();
                row++;
            }
            i++;
        }
        int st = menu.gantryStatus();
        if (menu.linked() && st >= 0) {
            int col = (st == GantryCabinetBlockEntity.ST_WORKING || st == GantryCabinetBlockEntity.ST_DONE || st == GantryCabinetBlockEntity.ST_READY || st == GantryCabinetBlockEntity.ST_ASSEMBLED) ? WmdUi.CYAN
                    : (st == GantryCabinetBlockEntity.ST_NO_CRAFT || st == GantryCabinetBlockEntity.ST_PARTS || st == GantryCabinetBlockEntity.ST_HAND_ASSEMBLE) ? WmdUi.WARN : WmdUi.BAD;
            WmdUi.drawFit(g, font, Component.translatable(P + "gantry", Component.translatable("gui.wmd.gantry.st." + st)), x + L_X, y + 224, W - L_X * 2, col);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}
}
