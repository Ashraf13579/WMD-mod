package com.ashraf.wmd;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

public class JetConsoleMenu extends AbstractContainerMenu {

    static final int LINES = 40, D_0 = 0, D_1 = 1, D_2 = 2, D_3 = 3, D_E0 = 4, D_E1 = 5, D_CAB = 6, D_ST = 7, D_RUN = 8, D_DONE = 9, D_TOTAL = 10, D_HAVE = 11,
            D_NEED = D_HAVE + LINES, D_PARKED = D_NEED + LINES, D_N = D_PARKED + 1;
    static final int BTN_BUILD = JetDesign.Opt.values().length, BTN_SERVICE = BTN_BUILD + 1, BTN_PRESET = BTN_SERVICE + 1,
            BTN_LOAD_PARKED = BTN_PRESET + 1, BTN_REFIT = BTN_LOAD_PARKED + 1;

    static final int BTN_UP = 900;

    static final int BTN_CARD = 950;

    static final int BTN_SET = 1000, SET_STEP = 64;

    private final ContainerLevelAccess access;
    private final ContainerData data;
    private final JetConsoleBlockEntity be;

    public JetConsoleMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), new SimpleContainerData(D_N), null);
    }

    private JetConsoleMenu(int id, Inventory inventory, BlockPos pos, ContainerData data, JetConsoleBlockEntity be) {
        super(AirBlocks.JET_CONSOLE_MENU.get(), id);
        this.data = data;
        this.be = be;
        this.access = ContainerLevelAccess.create(inventory.player.level(), pos);
        addDataSlots(data);
    }

    public static void open(Player player, JetConsoleBlockEntity be) {
        if (!(player instanceof ServerPlayer sp)) return;
        sp.openMenu(new MenuProvider() {
            @Override public Component getDisplayName() { return Component.translatable("block.wmd.jet_console"); }
            @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player p) { return new JetConsoleMenu(id, inv, be.getBlockPos(), live(be), be); }
        }, buf -> buf.writeBlockPos(be.getBlockPos()));
    }

    private static ContainerData live(JetConsoleBlockEntity be) {
        return new ContainerData() {
            private final int[] have = new int[LINES], need = new int[LINES];
            private long counted = Long.MIN_VALUE;

            private void count() {
                long now = be.getLevel().getGameTime();
                if (now == counted) return;
                counted = now;
                GantryCabinetBlockEntity cab = be.cabinet();
                java.util.Arrays.fill(have, 0);
                java.util.Arrays.fill(need, 0);
                if (!(be.getLevel() instanceof ServerLevel sl)) return;

                long d = be.design();
                int ext = JetDesign.clean(d, be.ext());
                java.util.List<JetRecipe.Need> lines = JetRecipe.jetCostCached(sl.getRecipeManager(), sl.registryAccess(), d, ext);
                net.neoforged.neoforge.items.IItemHandler store = cab == null ? null : cab.parts();
                int[] still = JetRecipe.stillNeeded(sl.getRecipeManager(), sl.registryAccess(), d, ext, store);
                for (int i = 0; i < Math.min(LINES, lines.size()); i++) {
                    have[i] = Math.min(32767, JetRecipe.have(store, lines.get(i)));
                    need[i] = Math.min(32767, still[i]);
                }
            }

            @Override public int get(int i) {
                if (i == D_0) return (int) (be.design() & 0x7FFFL);
                if (i == D_1) return (int) ((be.design() >>> 15) & 0x7FFFL);
                if (i == D_2) return (int) ((be.design() >>> 30) & 0x7FFFL);
                if (i == D_3) return (int) ((be.design() >>> 45) & 0x7FFFL);
                if (i == D_E0) return be.ext() & 0x7FFF;
                if (i == D_E1) return (be.ext() >>> 15) & 0x7FFF;
                if (i == D_CAB) return be.cabinet() != null ? 1 : 0;
                if (i == D_ST) { GantryCabinetBlockEntity c = be.cabinet(); return c == null ? -1 : c.statusCode(); }
                if (i == D_RUN) { GantryCabinetBlockEntity c = be.cabinet(); return c == null ? 0 : c.buildingJet() ? 1 : c.running() ? 2 : 0; }
                if (i == D_DONE) { GantryCabinetBlockEntity c = be.cabinet(); return c == null ? 0 : c.buildDone(); }
                if (i == D_TOTAL) { GantryCabinetBlockEntity c = be.cabinet(); return c == null ? 0 : c.buildTotal(); }
                if (i == D_PARKED) { GantryCabinetBlockEntity c = be.cabinet(); return c != null && be.getLevel() instanceof ServerLevel sl ? c.parkedJetOrdinal(sl) : -1; }
                count();
                return i >= D_NEED ? need[i - D_NEED] : have[i - D_HAVE];
            }

            @Override public void set(int i, int v) {}
            @Override public int getCount() { return D_N; }
        };
    }

    long design() { return (data.get(D_0) & 0x7FFFL) | ((data.get(D_1) & 0x7FFFL) << 15) | ((data.get(D_2) & 0x7FFFL) << 30) | ((data.get(D_3) & 0x7FFFL) << 45); }
    int ext() { return (data.get(D_E0) & 0x7FFF) | ((data.get(D_E1) & 0x7FFF) << 15); }

    int extUsed() { return JetDesign.clean(design(), ext()); }
    boolean linked() { return data.get(D_CAB) == 1; }
    int gantryStatus() { return data.get(D_ST); }
    boolean building() { return data.get(D_RUN) == 1; }
    boolean busyOther() { return data.get(D_RUN) == 2; }
    int buildDone() { return data.get(D_DONE); }
    int buildTotal() { return data.get(D_TOTAL); }
    int have(int line) { return line < LINES ? data.get(D_HAVE + line) : 0; }

    int need(int line) { return line < LINES ? data.get(D_NEED + line) : 0; }

    int parkedJet() { return data.get(D_PARKED); }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        JetDesign.Opt[] opts = JetDesign.Opt.values();
        if (be == null || !AirGate.on()) return false;
        if (id == BTN_PRESET) return false;
        if (id == BTN_BUILD || id == BTN_SERVICE || id == BTN_LOAD_PARKED || id == BTN_REFIT) {
            if (!(player.level() instanceof ServerLevel sl)) return false;
            GantryCabinetBlockEntity cab = be.cabinet();
            if (cab == null) return false;
            if (id == BTN_SERVICE) { cab.serviceUnderRails(sl); return true; }
            if (id == BTN_LOAD_PARKED) {
                JetCockpitBlockEntity c = cab.parkedJetCockpit(sl);
                long[] cur = c == null ? null : c.readDesignExt(sl);
                if (cur == null) return false;
                be.setDesign(cur[0]);
                be.setExt((int) cur[1]);
                return true;
            }
            if (cab.buildingJet()) cab.stopJetBuild();
            else if (id == BTN_REFIT) cab.startJetRefit(sl, be.design(), be.ext(), player);
            else if (JetDesign.onePiece(be.design())) cab.startJetBuild(sl, be.design(), be.ext(), player);
            return true;
        }
        if (id >= BTN_CARD && id < BTN_CARD + AirframeType.values().length) {
            long d = JetDesign.cardDesign(AirframeType.values()[id - BTN_CARD]);
            if (d < 0L) return false;
            be.setDesign(d);
            be.setExt(0);
            return true;
        }
        if (id >= BTN_UP && id < BTN_UP + JetDesign.Up.values().length) {
            JetDesign.Up u = JetDesign.Up.values()[id - BTN_UP];
            if (!u.applies(be.design())) return false;
            int next = u.set(be.ext(), !u.on(be.ext()));
            if (!u.on(be.ext()) && JetDesign.refuse(be.design(), next) != null) return false;
            be.setExt(next);
            return true;
        }
        if (id >= BTN_SET) {
            int o = (id - BTN_SET) / SET_STEP, v = (id - BTN_SET) % SET_STEP;
            if (o >= opts.length || v >= opts[o].choices || !opts[o].applies(be.design()) || !JetDesign.consoleOpt(opts[o])) return false;
            be.setDesign(opts[o].set(be.design(), v));
            return true;
        }
        if (id < 0 || id >= opts.length || !opts[id].applies(be.design()) || !JetDesign.consoleOpt(opts[id])) return false;
        if (opts[id].ordinal() > JetDesign.Opt.ONEPIECE.ordinal() && opts[id].get(be.design()) == 0
                && JetDesign.refuse(opts[id].cycle(be.design()), be.ext()) != null) return false;
        be.cycle(opts[id]);
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    @Override public boolean stillValid(Player player) { return stillValid(access, player, AirBlocks.JET_CONSOLE.get()); }
}
