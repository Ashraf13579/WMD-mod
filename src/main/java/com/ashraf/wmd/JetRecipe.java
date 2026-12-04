package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

public final class JetRecipe {

    private JetRecipe() {}

    record Need(Ingredient ing, int count, String key) {
        ItemStack shown() {
            ItemStack[] s = ing.getItems();
            return s.length == 0 ? ItemStack.EMPTY : s[0].copyWithCount(Math.max(1, count));
        }
    }

    private static String keyOf(Ingredient ing) {
        ItemStack[] items = ing.getItems();
        int[] ids = new int[items.length];
        for (int k = 0; k < items.length; k++) ids[k] = BuiltInRegistries.ITEM.getId(items[k].getItem());
        Arrays.sort(ids);
        return Arrays.toString(ids);
    }

    private static Ingredient parse(String id) {
        if (id.startsWith("#")) return Ingredient.of(TagKey.create(Registries.ITEM, ResourceLocation.parse(id.substring(1))));
        Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        return it == Items.AIR ? Ingredient.EMPTY : Ingredient.of(it);
    }

    static List<Need> partCost(RecipeManager rm, HolderLookup.Provider reg, Item item, float share) {
        if (item == null || item == Items.AIR) return List.of();
        float f = Math.max(0.01F, Math.min(1.0F, share));
        Map<String, Ingredient> ings = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        int makes = 1;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        String[] table = Wmd.MODID.equals(id.getNamespace()) ? JetPartCosts.COSTS.get(id.getPath()) : null;
        if (table != null) {
            for (String e : table) {
                int eq = e.lastIndexOf('=');
                Ingredient ing = parse(e.substring(0, eq));
                if (ing.isEmpty() || ing.getItems().length == 0) continue;
                String k = keyOf(ing);
                ings.putIfAbsent(k, ing);
                counts.merge(k, Integer.parseInt(e.substring(eq + 1)), Integer::sum);
            }
        } else if (rm != null) {
            for (RecipeHolder<CraftingRecipe> h : rm.getAllRecipesFor(RecipeType.CRAFTING)) {
                ItemStack res = h.value().getResultItem(reg);
                if (res.isEmpty() || !res.is(item)) continue;
                for (Ingredient ing : h.value().getIngredients()) {
                    if (ing.isEmpty() || ing.getItems().length == 0) continue;
                    String k = keyOf(ing);
                    ings.putIfAbsent(k, ing);
                    counts.merge(k, 1, Integer::sum);
                }
                if (!ings.isEmpty()) { makes = Math.max(1, res.getCount()); break; }
            }
        }
        List<Need> out = new ArrayList<>(ings.size());
        for (Map.Entry<String, Ingredient> e : ings.entrySet())
            out.add(new Need(e.getValue(), Math.max(1, (int) Math.ceil(counts.get(e.getKey()) * f / makes)), e.getKey()));
        return out;
    }

    static List<Need> jetCost(RecipeManager rm, HolderLookup.Provider reg, long design, int ext) {
        Map<String, Need> m = new LinkedHashMap<>();
        Map<String, Integer> cells = new LinkedHashMap<>();
        for (JetDesign.Cell c : JetDesign.cells(design, ext)) cells.merge(c.id(), 1, Integer::sum);
        for (Map.Entry<String, Integer> e : cells.entrySet()) {
            Item it = item(e.getKey());
            if (it == Items.AIR) continue;
            List<Need> cost = partCost(rm, reg, it, 1.0F);
            if (cost.isEmpty()) cost = List.of(asNeed(it, 1));
            for (Need n : cost) add(m, n, n.count() * e.getValue());
        }
        for (Map.Entry<String, Integer> e : JetDesign.extras(design, ext).entrySet()) {
            Item it = item(e.getKey());
            if (it != Items.AIR) { Need n = asNeed(it, 1); add(m, n, e.getValue()); }
        }
        return new ArrayList<>(m.values());
    }

    private static final Map<RecipeManager, Map<String, List<Need>>> CACHE = new java.util.WeakHashMap<>();

    static List<Need> jetCostCached(RecipeManager rm, HolderLookup.Provider reg, long design, int ext) {
        if (rm == null) return jetCost(null, reg, design, ext);
        synchronized (CACHE) {
            Map<String, List<Need>> m = CACHE.computeIfAbsent(rm, k -> new java.util.HashMap<>());
            if (m.size() > 64) m.clear();
            return m.computeIfAbsent(design + ":" + ext, k -> jetCost(rm, reg, design, ext));
        }
    }

    static int[] stillNeeded(RecipeManager rm, HolderLookup.Provider reg, long design, int ext, net.neoforged.neoforge.items.IItemHandler store) {
        List<Need> full = jetCostCached(rm, reg, design, ext);
        Map<String, Integer> at = new java.util.HashMap<>();
        for (int i = 0; i < full.size(); i++) at.put(full.get(i).key(), i);
        int[] need = new int[full.size()];
        Map<String, Integer> cells = new LinkedHashMap<>();
        for (JetDesign.Cell c : JetDesign.cells(design, ext)) cells.merge(c.id(), 1, Integer::sum);
        for (Map.Entry<String, Integer> e : cells.entrySet()) {
            Item it = item(e.getKey());
            if (it == Items.AIR) continue;
            List<Need> cost = partCost(rm, reg, it, 1.0F);
            int left = e.getValue() - (cost.isEmpty() ? 0 : Math.min(e.getValue(), count(store, it)));
            if (cost.isEmpty()) cost = List.of(asNeed(it, 1));
            for (Need n : cost) { Integer k = at.get(n.key()); if (k != null) need[k] += n.count() * left; }
        }
        for (Map.Entry<String, Integer> e : JetDesign.extras(design, ext).entrySet()) {
            Item it = item(e.getKey());
            if (it == Items.AIR) continue;
            Integer k = at.get(asNeed(it, 1).key());
            if (k != null) need[k] += e.getValue();
        }
        return need;
    }

    static int have(net.neoforged.neoforge.items.IItemHandler store, Need n) {
        int c = 0;
        if (store != null) for (int i = 0; i < store.getSlots(); i++) { ItemStack s = store.getStackInSlot(i); if (!s.isEmpty() && n.ing().test(s)) c += s.getCount(); }
        return c;
    }

    private static int count(net.neoforged.neoforge.items.IItemHandler store, Item it) {
        int c = 0;
        if (store != null) for (int i = 0; i < store.getSlots(); i++) if (store.getStackInSlot(i).is(it)) c += store.getStackInSlot(i).getCount();
        return c;
    }

    private static void add(Map<String, Need> m, Need n, int count) {
        Need had = m.get(n.key());
        m.put(n.key(), new Need(n.ing(), (had == null ? 0 : had.count()) + count, n.key()));
    }

    private static Need asNeed(Item it, int n) {
        Ingredient ing = Ingredient.of(it);
        return new Need(ing, n, keyOf(ing));
    }

    public record JetPage(String preset, List<List<ItemStack>> inputs) {}

    public static List<JetPage> pages(RecipeManager rm, HolderLookup.Provider reg) {
        List<JetPage> out = new ArrayList<>();
        for (AirframeType t : AirframeType.values()) {
            long d = JetDesign.cardDesign(t);
            if (d < 0L) continue;
            List<List<ItemStack>> in = new ArrayList<>();
            for (Need n : jetCost(rm, reg, d, 0)) {
                List<ItemStack> alt = new ArrayList<>();
                for (ItemStack st : n.ing().getItems()) alt.add(st.copyWithCount(n.count()));
                if (!alt.isEmpty()) in.add(alt);
            }
            out.add(new JetPage(t.preset, in));
        }
        return out;
    }

    public static List<ItemStack> retiredStacks() {
        List<ItemStack> out = new ArrayList<>();
        for (String id : JetPartCosts.COSTS.keySet()) { Item it = item(id); if (it != Items.AIR) out.add(new ItemStack(it)); }
        return out;
    }

    static Item item(String wmdId) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, wmdId));
    }

    static boolean retired(Item it) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(it);
        return Wmd.MODID.equals(id.getNamespace()) && JetPartCosts.COSTS.containsKey(id.getPath());
    }
}
