package com.ashraf.wmd;

import java.util.HashMap;
import java.util.Map;

final class JetPartCosts {

    private JetPartCosts() {}

    static final Map<String, String[]> COSTS = build();

    private static Map<String, String[]> build() {
        Map<String, String[]> m = new HashMap<>();
        m.put("mod_b2_front", new String[] { "minecraft:obsidian=2", "minecraft:tinted_glass=1", "wmd:advanced_circuit=2", "wmd:aluminium_plate=1", "wmd:jet_cockpit_tandem=1", "wmd:titanium_plate=2" });
        m.put("mod_b2_rear", new String[] { "minecraft:obsidian=4", "wmd:advanced_circuit=1", "wmd:titanium_plate=4" });
        m.put("mod_b2_wing", new String[] { "minecraft:obsidian=2", "wmd:advanced_circuit=2", "wmd:titanium_plate=5" });
        m.put("mod_bay_mid", new String[] { "#c:plates/steel=10", "wmd:advanced_circuit=3", "wmd:aluminium_plate=10", "wmd:titanium_plate=2" });
        m.put("mod_belly_hull", new String[] { "#c:plates/steel=4", "wmd:advanced_circuit=1", "wmd:aluminium_plate=4" });
        m.put("mod_canard", new String[] { "#c:plates/steel=1", "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=1" });
        m.put("mod_cockpit_hull", new String[] { "#c:glass_panes=1", "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=4", "wmd:jet_cockpit=1" });
        m.put("mod_cockpit_nighthawk", new String[] { "minecraft:obsidian=2", "minecraft:tinted_glass=1", "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:jet_cockpit=1", "wmd:titanium_plate=2" });
        m.put("mod_cockpit_tandem", new String[] { "minecraft:tinted_glass=3", "wmd:aluminium_plate=2", "wmd:basic_circuit=2", "wmd:titanium_ingot=2" });
        m.put("mod_intake_chin", new String[] { "wmd:aluminium_plate=2", "wmd:steel_ingot=3", "wmd:titanium_ingot=3" });
        m.put("mod_intake_dsi", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:titanium_plate=3" });
        m.put("mod_intake_f14", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=1", "wmd:steel_plate=2", "wmd:titanium_plate=2" });
        m.put("mod_intake_f22", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=4", "wmd:titanium_plate=3" });
        m.put("mod_intake_f35", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=2" });
        m.put("mod_intake_fa18", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:steel_plate=2" });
        m.put("mod_intake_side", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=4", "wmd:titanium_plate=1" });
        m.put("mod_mid_awacs", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=4", "wmd:nose_radar=1", "wmd:titanium_plate=1" });
        m.put("mod_mid_shield", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=4", "wmd:craft_shield=1", "wmd:titanium_plate=1" });
        m.put("mod_nose_attacker", new String[] { "wmd:aluminium_plate=1", "wmd:basic_circuit=1", "wmd:steel_ingot=4", "wmd:titanium_ingot=3" });
        m.put("mod_nose_duckbill", new String[] { "#c:plates/steel=2", "minecraft:tinted_glass=1", "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=2" });
        m.put("mod_nose_f14", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:steel_plate=1", "wmd:titanium_plate=2" });
        m.put("mod_nose_f22", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=3" });
        m.put("mod_nose_f35", new String[] { "wmd:advanced_circuit=2", "wmd:aluminium_plate=2", "wmd:titanium_plate=3" });
        m.put("mod_nose_fa18", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=4", "wmd:steel_plate=2" });
        m.put("mod_nose_fighter", new String[] { "#c:plates/steel=1", "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=2" });
        m.put("mod_nose_needle", new String[] { "wmd:aluminium_plate=2", "wmd:basic_circuit=1", "wmd:steel_ingot=1", "wmd:titanium_ingot=3" });
        m.put("mod_nose_nighthawk", new String[] { "#c:plates/steel=1", "minecraft:obsidian=1", "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:titanium_plate=2" });
        m.put("mod_nose_stealth", new String[] { "#c:plates/steel=1", "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:titanium_plate=3" });
        m.put("mod_spine_dorsal", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=4", "wmd:titanium_plate=2" });
        m.put("mod_systems_plug", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:steel_plate=2", "wmd:titanium_plate=3" });
        m.put("mod_tail_a10", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:steel_plate=2", "wmd:titanium_plate=3" });
        m.put("mod_tail_f14", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=4", "wmd:steel_plate=1", "wmd:titanium_plate=2" });
        m.put("mod_tail_f22", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=4", "wmd:titanium_plate=3" });
        m.put("mod_tail_f35", new String[] { "wmd:advanced_circuit=2", "wmd:aluminium_plate=3", "wmd:titanium_plate=4" });
        m.put("mod_tail_fa18", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:steel_plate=4", "wmd:titanium_plate=1" });
        m.put("mod_tail_h", new String[] { "wmd:aluminium_plate=2", "wmd:basic_circuit=1", "wmd:steel_ingot=4", "wmd:titanium_ingot=1" });
        m.put("mod_tail_nighthawk", new String[] { "minecraft:obsidian=2", "wmd:advanced_circuit=1", "wmd:titanium_plate=3" });
        m.put("mod_tail_single", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=1", "wmd:titanium_plate=3" });
        m.put("mod_tail_su34", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:steel_plate=2", "wmd:titanium_plate=2" });
        m.put("mod_tail_t", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=1", "wmd:titanium_plate=3" });
        m.put("mod_tail_twin", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:titanium_plate=3" });
        m.put("mod_tail_v", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:titanium_plate=3" });
        m.put("mod_vtol_mid", new String[] { "wmd:aluminium_plate=4", "wmd:basic_circuit=1", "wmd:lift_fan=1", "wmd:steel_ingot=2", "wmd:titanium_ingot=1" });
        m.put("mod_wing_attacker", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=3" });
        m.put("mod_wing_carrier", new String[] { "#c:plates/steel=2", "minecraft:piston=1", "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:titanium_plate=3" });
        m.put("mod_wing_delta", new String[] { "#c:plates/steel=1", "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=3" });
        m.put("mod_wing_e3", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=7", "wmd:steel_plate=1" });
        m.put("mod_wing_f14", new String[] { "minecraft:piston=1", "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=2" });
        m.put("mod_wing_f22", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=3" });
        m.put("mod_wing_f35", new String[] { "wmd:advanced_circuit=2", "wmd:aluminium_plate=3", "wmd:titanium_plate=3" });
        m.put("mod_wing_fa18", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:steel_plate=3" });
        m.put("mod_wing_forward", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=2", "wmd:aluminium_plate=3", "wmd:titanium_plate=2" });
        m.put("mod_wing_nighthawk", new String[] { "minecraft:obsidian=2", "wmd:advanced_circuit=1", "wmd:titanium_plate=3" });
        m.put("mod_wing_stealth", new String[] { "wmd:aluminium_plate=2", "wmd:basic_circuit=1", "wmd:steel_ingot=1", "wmd:titanium_ingot=3" });
        m.put("mod_wing_su34", new String[] { "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:steel_plate=2", "wmd:titanium_plate=1" });
        m.put("mod_wing_swept", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=3", "wmd:titanium_plate=3" });
        m.put("mod_wing_swing", new String[] { "#c:plates/steel=2", "wmd:advanced_circuit=1", "wmd:aluminium_plate=2", "wmd:titanium_plate=4" });
        return m;
    }
}
