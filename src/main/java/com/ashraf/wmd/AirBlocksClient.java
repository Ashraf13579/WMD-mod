package com.ashraf.wmd;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;

final class AirBlocksClient {

    private AirBlocksClient() {}

    static final float[][] TRACK_HOUSING = { { -8F, 14.6F, -8F, -1.6F, 16F, 8F }, { 1.6F, 14.6F, -8F, 8F, 16F, 8F } };

    static final float[][] SAM_HOUSING = {
            { -24F, 0F, -8F, 24F, 8F, 37.8F }, { -24F, 0F, 37.8F, -6.4F, 8F, 40F }, { 6.4F, 0F, 37.8F, 24F, 8F, 40F }, { -6.4F, 0F, 37.8F, 6.4F, 1.6F, 40F } };

    static final float[][] ASR_HOUSING = {
            { -24F, 0F, -8F, 24F, 14F, 37.8F }, { -24F, 0F, 37.8F, -6.4F, 14F, 40F }, { 6.4F, 0F, 37.8F, 24F, 14F, 40F }, { -6.4F, 0F, 37.8F, 6.4F, 1.6F, 40F } };

    static final float[][] CORE_HOUSING = {
            { -8F, 14.6F, -8F, 8F, 16F, 8F }, { -8F, 0F, -8F, 8F, 1.4F, 8F },
            { -8F, 1.4F, -8F, -6.6F, 14.6F, -6.2F }, { -8F, 1.4F, 6.2F, -6.6F, 14.6F, 8F }, { -8F, 1.4F, -6.2F, -6.6F, 1.8F, 6.2F }, { -8F, 14.2F, -6.2F, -6.6F, 14.6F, 6.2F },
            { 6.6F, 1.4F, -8F, 8F, 14.6F, -6.2F }, { 6.6F, 1.4F, 6.2F, 8F, 14.6F, 8F }, { 6.6F, 1.4F, -6.2F, 8F, 1.8F, 6.2F }, { 6.6F, 14.2F, -6.2F, 8F, 14.6F, 6.2F },
            { -6.6F, 1.4F, -8F, -5.4F, 14.6F, -6.6F }, { 5.4F, 1.4F, -8F, 6.6F, 14.6F, -6.6F }, { -5.4F, 1.4F, -8F, 5.4F, 2.6F, -6.6F }, { -5.4F, 13.4F, -8F, 5.4F, 14.6F, -6.6F },
            { -6.6F, 1.4F, 6.6F, -6.0F, 14.6F, 8F }, { 6.0F, 1.4F, 6.6F, 6.6F, 14.6F, 8F } };

    static final float[][] DISP_HOUSING = {
            { -8F, 14.6F, -8F, 8F, 16F, 8F }, { -8F, 1.4F, -8F, -6.6F, 14.6F, 8F }, { 6.6F, 1.4F, -8F, 8F, 14.6F, 8F },
            { -6.6F, 1.4F, -8F, 6.6F, 14.6F, -6.6F }, { -6.6F, 1.4F, 6.6F, 6.6F, 14.6F, 8F },
            { -8F, 0F, -8F, 8F, 1.4F, -3F }, { -8F, 0F, 3F, 8F, 1.4F, 8F }, { -8F, 0F, -3F, -7F, 1.4F, 3F }, { 7F, 0F, -3F, 8F, 1.4F, 3F }, { -1F, 0.3F, -3F, 1F, 1.4F, 3F } };

    static void screens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(AirBlocks.AMMO_DEPOT_MENU.get(), AmmoDepotScreen::new);
        event.register(AirBlocks.GANTRY_MENU.get(), GantryScreen::new);
        event.register(AirBlocks.JET_CONSOLE_MENU.get(), JetConsoleScreen::new);
        CargoBlocksClient.screens(event);
    }

    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        ServiceBlocksClient.renderers(event);
        NaniteBlocksClient.renderers(event);
        GunnerRenderers.register(event);
        RocketPodsClient.renderers(event);
        CargoBlocksClient.renderers(event);
        HangarDoorBlocksClient.renderers(event);
        DeckConsoleBlocksClient.renderers(event);
        TurntableBlocksClient.renderers(event);
        NavalGunsClient.renderers(event);
        AnchorBlocksClient.renderers(event);
        ChartTableBlocksClient.renderers(event);
        RfPowerBlocksClient.renderers(event);
        PulseEmpBlocksClient.renderers(event);
        CloakBlocksClient.renderers(event);
        IonBlocksClient.renderers(event);
        GravityWellBlocksClient.renderers(event);
        PlasmaMortarBlocksClient.renderers(event);
        BlinkGateBlocksClient.renderers(event);

        MountedRenderer.register(event, AirBlocks.SAM_SITE_BE.get(), context -> new CopycatUnitRenderer<SamSiteBlockEntity>("sam_site", 4, 2, SAM_HOUSING));

        MountedRenderer.register(event, AirBlocks.AMMO_DEPOT_BE.get(), context -> new CopycatUnitRenderer<AmmoDepotBlockEntity>("ammo_depot", 2, 2, null));

        MountedRenderer.register(event, AirBlocks.ORDNANCE_LOADER_BE.get(), context -> new OrdnanceLoaderRenderer("ordnance_loader", 11, 12));
        MountedRenderer.register(event, AirBlocks.HEAVY_LOADER_BE.get(), context -> new OrdnanceLoaderRenderer("heavy_loader", 14, 16));

        MountedRenderer.register(event, AirBlocks.LOADER_TRACK_BE.get(), context -> new CopycatUnitRenderer<LoaderTrackBlockEntity>("loader_track", 1, -1, TRACK_HOUSING));

        MountedRenderer.register(event, AirBlocks.AIR_SEARCH_RADAR_BE.get(), context -> new CopycatUnitRenderer<AirSearchRadarBlockEntity>("air_search_radar", 4, 2, ASR_HOUSING));

        MountedRenderer.register(event, AirBlocks.POWER_CORE_BE.get(), context -> new CopycatUnitRenderer<PowerCoreBlockEntity>("power_core", 1, -1, CORE_HOUSING));

        MountedRenderer.register(event, AirBlocks.JET_COCKPIT_BE.get(), context -> new JetCockpitRenderer("jet_cockpit", 3));
        MountedRenderer.register(event, AirBlocks.JET_COCKPIT_TANDEM_BE.get(), context -> new JetCockpitRenderer("jet_cockpit_tandem", 5));
        MountedRenderer.register(event, AirBlocks.FLIGHT_DECK_BE.get(), context -> new JetCockpitRenderer("flight_deck", 3));

        MountedRenderer.register(event, AirBlocks.PYLON_BE.get(), context -> new AirStationRenderer("pylon", 1, false));
        MountedRenderer.register(event, AirBlocks.LAUNCH_RAIL_BE.get(), context -> new AirStationRenderer("launch_rail", 1, true));

        event.registerBlockEntityRenderer(AirBlocks.CONTROL_SURFACE_BE.get(), ControlSurfaceRenderer::new);
        event.registerBlockEntityRenderer(AirBlocks.WING_SECTION_BE.get(), ClientStickers.WingDecalRenderer::new);
        MountedRenderer.register(event, AirBlocks.MOD_WING_SWEPT_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.SWEPT));
        MountedRenderer.register(event, AirBlocks.MOD_WING_DELTA_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.DELTA));
        MountedRenderer.register(event, AirBlocks.MOD_WING_ATTACKER_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.ATTACKER));
        MountedRenderer.register(event, AirBlocks.MOD_WING_SWING_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.SWING));
        MountedRenderer.register(event, AirBlocks.MOD_WING_FORWARD_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.FORWARD));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_V_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_V));
        MountedRenderer.register(event, AirBlocks.MOD_INTAKE_DSI_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.INTAKE_DSI));
        MountedRenderer.register(event, AirBlocks.MOD_WING_STEALTH_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.STEALTH_WING));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_ATTACKER_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_ATTACKER));
        MountedRenderer.register(event, AirBlocks.MOD_VTOL_MID_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.VTOL_MID));
        MountedRenderer.register(event, AirBlocks.MOD_COCKPIT_TANDEM_BE.get(), context -> new ModCockpitRenderer("mod_cockpit_tandem", 4));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_NEEDLE_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_NEEDLE));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_H_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_H));
        MountedRenderer.register(event, AirBlocks.MOD_INTAKE_CHIN_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.INTAKE_CHIN));
        MountedRenderer.register(event, AirBlocks.MOD_WING_CARRIER_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.CARRIER_WING));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_T_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_T));
        MountedRenderer.register(event, AirBlocks.MOD_MID_AWACS_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.MID_AWACS));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_DUCKBILL_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_DUCKBILL));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_NIGHTHAWK_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_NIGHTHAWK));
        MountedRenderer.register(event, AirBlocks.MOD_COCKPIT_NIGHTHAWK_BE.get(), context -> new ModCockpitRenderer("mod_cockpit_nighthawk", 3));
        MountedRenderer.register(event, AirBlocks.MOD_WING_NIGHTHAWK_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NIGHTHAWK_WING));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_NIGHTHAWK_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_NIGHTHAWK));
        MountedRenderer.register(event, AirBlocks.MOD_B2_WING_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.B2_WING));
        MountedRenderer.register(event, AirBlocks.MOD_B2_REAR_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.B2_REAR));
        MountedRenderer.register(event, AirBlocks.MOD_B2_FRONT_BE.get(), context -> new ModCockpitRenderer("mod_b2_front", 4));
        MountedRenderer.register(event, AirBlocks.MOD_MID_SHIELD_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.MID_SHIELD));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_F22_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_F22));
        MountedRenderer.register(event, AirBlocks.MOD_INTAKE_F22_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.INTAKE_F22));
        MountedRenderer.register(event, AirBlocks.MOD_WING_F22_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.WING_F22));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_F22_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_F22));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_F35_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_F35));
        MountedRenderer.register(event, AirBlocks.MOD_INTAKE_F35_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.INTAKE_F35));
        MountedRenderer.register(event, AirBlocks.MOD_WING_F35_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.WING_F35));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_F35_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_F35));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_FA18_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_FA18));
        MountedRenderer.register(event, AirBlocks.MOD_INTAKE_FA18_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.INTAKE_FA18));
        MountedRenderer.register(event, AirBlocks.MOD_WING_FA18_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.WING_FA18));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_FA18_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_FA18));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_F14_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_F14));
        MountedRenderer.register(event, AirBlocks.MOD_INTAKE_F14_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.INTAKE_F14));
        MountedRenderer.register(event, AirBlocks.MOD_WING_F14_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.WING_F14));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_F14_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_F14));
        MountedRenderer.register(event, AirBlocks.MOD_WING_SU34_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.WING_SU34));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_SU34_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_SU34));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_A10_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_A10));
        MountedRenderer.register(event, AirBlocks.MOD_WING_E3_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.WING_E3));
        MountedRenderer.register(event, AirBlocks.INTERNAL_CANNON_BE.get(), context -> new CopycatUnitRenderer<InternalCannonBlockEntity>("internal_cannon", 2, -1, new float[0][]));
        MountedRenderer.register(event, AirBlocks.ROTARY_BAY_BE.get(), context -> new RotaryBayRenderer());
        MountedRenderer.register(event, AirBlocks.CREW_STATION_BE.get(), context -> new CopycatUnitRenderer<CrewStationBlockEntity>("crew_station", 1, -1, new float[0][]));
        MountedRenderer.register(event, AirBlocks.MOD_SYSTEMS_PLUG_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.SYSTEMS));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_TWIN_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_TWIN));
        MountedRenderer.register(event, AirBlocks.MOD_TAIL_SINGLE_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.TAIL_SINGLE));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_FIGHTER_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_FIGHTER));
        MountedRenderer.register(event, AirBlocks.MOD_NOSE_STEALTH_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.NOSE_STEALTH));
        MountedRenderer.register(event, AirBlocks.MOD_CANARD_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.CANARD));
        MountedRenderer.register(event, AirBlocks.MOD_INTAKE_SIDE_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.INTAKE_SIDE));
        MountedRenderer.register(event, AirBlocks.MOD_SPINE_DORSAL_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.SPINE_DORSAL));
        MountedRenderer.register(event, AirBlocks.MOD_BELLY_HULL_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.BELLY_HULL));
        MountedRenderer.register(event, AirBlocks.MOD_BAY_MID_BE.get(), context -> new ModWingRenderer(ModWingBlock.Kind.BAY_MID));
        MountedRenderer.register(event, AirBlocks.MOD_COCKPIT_BE.get(), context -> new ModCockpitRenderer());
        event.registerEntityRenderer(AirBlocks.DETACHED_AIRFRAME.get(), DetachedAirframeRenderer::new);
        MountedRenderer.register(event, AirBlocks.DISPENSER_BE.get(), context -> new CopycatUnitRenderer<CountermeasureDispenserBlockEntity>("countermeasure_dispenser", 1, -1, DISP_HOUSING));

        MountedRenderer.register(event, AirBlocks.NOSE_RADAR_BE.get(), context -> new NoseRadarRenderer());

        MountedRenderer.register(event, AirBlocks.WEAPONS_BAY_BE.get(), context -> new WeaponsBayRenderer());

        MountedRenderer.register(event, AirBlocks.JAMMER_POD_BE.get(), context -> new JammerPodRenderer());

        MountedRenderer.register(event, AirBlocks.GUN_POD_BE.get(), context -> new GunPodRenderer());
        MountedRenderer.register(event, AirBlocks.TARGETING_POD_BE.get(), context -> new TargetingPodRenderer());
        MountedRenderer.register(event, AirBlocks.LANDING_GEAR_BE.get(), context -> new LandingGearRenderer());
        MountedRenderer.register(event, AirBlocks.LANDING_GEAR_LARGE_BE.get(), context -> new LandingGearRenderer());
        MountedRenderer.register(event, AirBlocks.LANDING_GEAR_BOGIE_BE.get(), context -> new LandingGearRenderer());
        MountedRenderer.register(event, AirBlocks.TAILHOOK_BE.get(), context -> new TailhookRenderer());
        MountedRenderer.register(event, AirBlocks.ARRESTING_WIRE_BE.get(), context -> new ArrestingWireRenderer());
        MountedRenderer.register(event, AirBlocks.LIFT_FAN_BE.get(), context -> new CopycatUnitRenderer<LiftFanBlockEntity>("lift_fan", 1, 2, null));
        MountedRenderer.register(event, AirBlocks.DRAG_CHUTE_BE.get(), context -> new DragChuteRenderer());

        MountedRenderer.register(event, AirBlocks.AIR_BRAKE_BE.get(), context -> new CopycatUnitRenderer<AirBrakeBlockEntity>("air_brake", 1, 2, null) {
            @Override
            public void render(AirBrakeBlockEntity be, float partialTick, com.mojang.blaze3d.vertex.PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay) {
                net.minecraft.world.level.block.state.BlockState st = be.getBlockState();
                net.minecraft.core.Direction f = st.getValue(MachineBlock.FACING), m = Machines.mount(st);
                boolean centered = false;
                if (m == net.minecraft.core.Direction.UP && be.getLevel() != null) {
                    net.minecraft.core.BlockPos sp = Machines.toWorld(be.getBlockPos(), f, m, 1, 0, 1);
                    if (be.getLevel().getBlockState(sp).getBlock() instanceof ModWingBlock mw && (mw.kind == ModWingBlock.Kind.SPINE_DORSAL || mw.kind == ModWingBlock.Kind.BAY_MID)) {
                        net.minecraft.core.Direction r = f.getClockWise();
                        ps.pushPose();
                        ps.translate(r.getStepX() * 0.5, 0.0, r.getStepZ() * 0.5);
                        centered = true;
                    }
                }
                try { super.render(be, partialTick, ps, buffers, light, overlay); } finally { if (centered) ps.popPose(); }
            }
        });
        MountedRenderer.register(event, AirBlocks.SURVEY_SCANNER_BE.get(), context -> new SurveyScannerRenderer());
        MountedRenderer.register(event, AirBlocks.GANTRY_RAIL_BE.get(), context -> new CopycatUnitRenderer<GantryRailBlockEntity>("gantry_rail", 1, 1, null));
        MountedRenderer.register(event, AirBlocks.GANTRY_CABINET_BE.get(), context -> new GantryCabinetRenderer());
        MountedRenderer.register(event, AirBlocks.JET_CONSOLE_BE.get(), context -> new CopycatUnitRenderer<JetConsoleBlockEntity>("jet_console", 2, 1, null));
        MountedRenderer.register(event, AirBlocks.HELI_ROTOR_BE.get(), context -> new HeliRotorRenderer());
        MountedRenderer.register(event, AirBlocks.HELI_TAIL_BE.get(), context -> new CopycatUnitRenderer<HeliTailBlockEntity>("heli_tail", 1, 1, null));
        MountedRenderer.register(event, AirBlocks.HELI_TURBOSHAFT_BE.get(), context -> new CopycatUnitRenderer<HeliTurboshaftBlockEntity>("heli_turboshaft", 1, 2, null));
        MountedRenderer.register(event, AirBlocks.JET_ENGINE_BE.get(), context -> new JetEngineRenderer());

        MountedRenderer.register(event, AirBlocks.TURBOPROP_BE.get(), context -> new P6StyledRenderer<TurbopropBlockEntity>(new P6StyledRenderer.Prop("turboprop"), new P6StyledRenderer.Prop("turboprop_bare")));
        MountedRenderer.register(event, AirBlocks.TILTROTOR_BE.get(), context -> new CopycatUnitRenderer<TiltrotorBlockEntity>("tiltrotor", 2, 3, null));
        MountedRenderer.register(event, AirBlocks.SHIP_TURBINE_BE.get(), context -> new CopycatUnitRenderer<ShipTurbineBlockEntity>("ship_turbine", 2, 4, null));
        MountedRenderer.register(event, AirBlocks.WATERJET_BE.get(), context -> P6StyledRenderer.<WaterjetBlockEntity>of("waterjet", 1, 3));
        MountedRenderer.register(event, AirBlocks.AZIMUTH_POD_BE.get(), context -> new CopycatUnitRenderer<AzimuthPodBlockEntity>("azimuth_pod", 1, 3, null) {
            @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(AzimuthPodBlockEntity be) { return super.getRenderBoundingBox(be).expandTowards(0, -4.5, 0); }
        });
        MountedRenderer.register(event, AirBlocks.BOW_THRUSTER_BE.get(), context -> new CopycatUnitRenderer<BowThrusterBlockEntity>("bow_thruster", 1, 1, null));

        MountedRenderer.register(event, AirBlocks.CARGO_HOOK_LIGHT_BE.get(), context -> new P7PartsRenderer<CargoHookBlockEntity>("cargo_hook_light", 1, 1, Balance.HOOK_LEN[0] + 2.0, 2.0));
        MountedRenderer.register(event, AirBlocks.CARGO_HOOK_HEAVY_BE.get(), context -> new P7PartsRenderer<CargoHookBlockEntity>("cargo_hook_heavy", 1, 2, Balance.HOOK_LEN[1] + 3.0, 3.0));
        MountedRenderer.register(event, AirBlocks.DROGUE_POD_BE.get(), context -> new P7PartsRenderer<DroguePodBlockEntity>("drogue_pod", 1, 2, Balance.HOSE_LEN * Balance.HOSE_SAG + 3.0, Balance.HOSE_LEN + 3.0));
        MountedRenderer.register(event, AirBlocks.REFUEL_PROBE_BE.get(), context -> new P7PartsRenderer<RefuelProbeBlockEntity>("refuel_probe", 1, 1, 0.0, 1.5));
        MountedRenderer.register(event, AirBlocks.NAV_LIGHT_BE.get(), context -> new NavLightRenderer());
        MountedRenderer.register(event, AirBlocks.FUEL_TANK_BE.get(), context -> new P7PartsRenderer<FuelTankBlockEntity>("fuel_tank", 1, 1, 0.0, 0.0));
        MountedRenderer.register(event, AirBlocks.DROP_TANK_BE.get(), context -> new P7PartsRenderer<FuelTankBlockEntity>("drop_tank", 1, 3, 0.0, 0.0));
        MountedRenderer.register(event, AirBlocks.CATAPULT_TRACK_BE.get(), context -> new CatapultTrackRenderer());
        MountedRenderer.register(event, AirBlocks.DECK_LIGHT_BE.get(), context -> new DeckLightRenderer());
        MountedRenderer.register(event, AirBlocks.DECK_LIFT_BE.get(), context -> new DeckLiftRenderer());
        event.registerEntityRenderer(AirBlocks.COCKPIT_SEAT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(AirBlocks.EJECTION_SEAT.get(), EjectionSeatRenderer::new);
        event.registerEntityRenderer(AirBlocks.EJECTED_CANOPY.get(), EjectedCanopyRenderer::new);
    }
}
