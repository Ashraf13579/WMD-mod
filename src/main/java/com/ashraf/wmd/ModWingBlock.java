package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ModWingBlock extends UnitBlock {

    public enum Kind {
        SWEPT("mod_wing_swept", 0, 4, 0, 0, -2, 2, false, true, 120, 6.0F, 1.00F, 1.00F, 1.00F),
        DELTA("mod_wing_delta", 0, 4, 0, 0, -3, 1, false, true, 135, 7.0F, 0.85F, 0.85F, 0.90F),
        ATTACKER("mod_wing_attacker", 0, 5, 0, 0, -2, 1, false, true, 160, 7.5F, 0.95F, 1.25F, 1.25F),
        SWING("mod_wing_swing", 0, 4, 0, 0, -2, 2, false, true, 130, 7.2F, 1.10F, 0.82F, 1.15F),
        FORWARD("mod_wing_forward", 0, 4, 0, 0, -2, 2, false, true, 105, 6.6F, 1.35F, 1.12F, 1.05F),
        STEALTH_WING("mod_wing_stealth", 0, 4, 0, 0, -2, 1, false, true, 185, 7.3F, 1.02F, 0.86F, 0.45F),
        CARRIER_WING("mod_wing_carrier", 0, 4, 0, 0, -2, 2, false, true, 145, 7.6F, 1.06F, 1.04F, 1.05F),
        NIGHTHAWK_WING("mod_wing_nighthawk", 0, 4, 0, 0, -6, 6, false, true, 185, 7.6F, 0.98F, 0.92F, 0.30F),
        B2_WING("mod_b2_wing", 0, 7, 0, 0, -4, 3, false, true, 240, 8.4F, 0.90F, 0.86F, 0.35F),
        WING_F22("mod_wing_f22", 0, 4, 0, 0, -4, 3, false, true, 165, 7.4F, 1.10F, 0.92F, 0.45F),
        WING_F35("mod_wing_f35", 0, 4, 0, 0, -3, 3, false, true, 160, 7.2F, 1.06F, 0.90F, 0.42F),
        WING_FA18("mod_wing_fa18", 0, 5, 0, 0, -3, 3, false, true, 155, 7.8F, 1.12F, 0.98F, 0.95F),
        WING_F14("mod_wing_f14", 0, 5, 0, 0, -3, 3, false, true, 165, 8.0F, 1.14F, 0.86F, 1.05F),
        WING_SU34("mod_wing_su34", 0, 5, 0, 0, -3, 3, false, true, 185, 8.0F, 1.04F, 0.96F, 0.90F),
        WING_E3("mod_wing_e3", 0, 8, 0, 0, -3, 3, false, true, 220, 9.5F, 0.86F, 1.12F, 1.50F),
        TAIL_F22("mod_tail_f22", -2, 2, -1, 1, -1, 1, true, false, 110, 4.2F, 1.10F, 0.94F, 0.50F),
        TAIL_F35("mod_tail_f35", -2, 2, -1, 1, -1, 1, true, false, 110, 4.1F, 1.08F, 0.92F, 0.48F),
        TAIL_FA18("mod_tail_fa18", -2, 2, -1, 1, -1, 1, true, false, 110, 4.2F, 1.10F, 0.96F, 0.90F),
        TAIL_F14("mod_tail_f14", -2, 2, -1, 1, -1, 1, true, false, 120, 4.4F, 1.12F, 0.92F, 1.00F),
        TAIL_SU34("mod_tail_su34", -2, 2, -1, 1, -1, 1, true, false, 130, 4.4F, 1.06F, 0.96F, 0.88F),
        TAIL_A10("mod_tail_a10", -2, 2, -1, 1, -1, 1, true, false, 180, 5.0F, 1.10F, 1.14F, 1.20F),
        TAIL_TWIN("mod_tail_twin", -2, 2, -1, 1, -1, 1, true, false, 100, 4.0F, 1.05F, 1.00F, 0.80F),
        TAIL_SINGLE("mod_tail_single", -2, 2, -1, 1, -1, 1, true, false, 100, 4.0F, 1.00F, 0.90F, 1.15F),
        TAIL_V("mod_tail_v", -2, 2, -1, 1, -1, 1, true, false, 95, 3.8F, 0.92F, 0.82F, 0.65F),
        TAIL_H("mod_tail_h", -2, 2, -1, 1, -1, 1, true, false, 155, 4.8F, 1.12F, 1.12F, 1.25F),
        TAIL_T("mod_tail_t", -2, 2, -1, 1, -1, 1, true, false, 115, 4.2F, 0.98F, 0.88F, 1.05F),
        TAIL_NIGHTHAWK("mod_tail_nighthawk", -2, 2, -1, 1, -1, 1, true, false, 95, 4.8F, 1.04F, 0.86F, 0.40F),
        B2_REAR("mod_b2_rear", -2, 2, -1, 0, -2, 2, false, false, 260, 4.4F, 0.94F, 0.90F, 0.40F),
        NOSE_FIGHTER("mod_nose_fighter", -1, 1, 0, 1, -2, 0, false, false, 90, 0.0F, 1.00F, 0.98F, 1.00F),
        NOSE_STEALTH("mod_nose_stealth", -1, 1, 0, 1, -2, 0, false, false, 90, 0.0F, 1.00F, 0.95F, 0.70F),
        NOSE_ATTACKER("mod_nose_attacker", -1, 1, 0, 1, -2, 0, false, false, 260, 0.0F, 0.94F, 1.15F, 1.35F),
        NOSE_NEEDLE("mod_nose_needle", -1, 1, 0, 1, -2, 0, false, false, 80, 0.0F, 1.04F, 0.84F, 0.90F),
        NOSE_DUCKBILL("mod_nose_duckbill", -1, 1, 0, 1, -2, 0, false, false, 200, 0.0F, 0.98F, 0.94F, 0.82F),
        NOSE_NIGHTHAWK("mod_nose_nighthawk", -1, 1, 0, 1, -2, 0, false, false, 110, 0.0F, 0.96F, 1.02F, 0.55F),
        NOSE_F22("mod_nose_f22", -1, 1, 0, 1, -2, 0, false, false, 100, 0.0F, 1.02F, 0.94F, 0.60F),
        NOSE_F35("mod_nose_f35", -1, 1, 0, 1, -2, 0, false, false, 105, 0.0F, 1.00F, 0.93F, 0.58F),
        NOSE_FA18("mod_nose_fa18", -1, 1, 0, 1, -2, 0, false, false, 100, 0.0F, 1.02F, 0.95F, 0.95F),
        NOSE_F14("mod_nose_f14", -1, 1, 0, 1, -2, 0, false, false, 110, 0.0F, 1.02F, 0.92F, 1.00F),
        CANARD("mod_canard", 0, 2, 0, 0, -1, 0, false, true, 70, 2.5F, 1.25F, 1.06F, 1.10F),
        INTAKE_SIDE("mod_intake_side", 0, 0, 0, 0, -1, 1, false, true, 110, 0.8F, 1.00F, 1.00F, 1.00F),
        INTAKE_DSI("mod_intake_dsi", 0, 0, 0, 0, -1, 1, false, true, 95, 0.8F, 1.00F, 0.88F, 0.75F),
        INTAKE_CHIN("mod_intake_chin", -1, 1, 0, 0, -1, 1, false, false, 125, 0.6F, 1.04F, 0.92F, 0.95F),
        INTAKE_F22("mod_intake_f22", 0, 0, 0, 0, 0, 5, false, true, 120, 0.8F, 1.00F, 0.95F, 0.65F),
        INTAKE_F35("mod_intake_f35", 0, 0, 0, 0, 0, 5, false, true, 120, 0.8F, 1.00F, 0.90F, 0.60F),
        INTAKE_FA18("mod_intake_fa18", 0, 0, 0, 0, 0, 5, false, true, 120, 0.9F, 1.04F, 0.96F, 0.95F),
        INTAKE_F14("mod_intake_f14", 0, 0, 0, 0, 0, 5, false, true, 125, 0.9F, 1.04F, 0.92F, 1.00F),
        SPINE_DORSAL("mod_spine_dorsal", -1, 1, 0, 0, -1, 1, false, false, 110, 0.0F, 1.00F, 0.92F, 0.95F),
        BELLY_HULL("mod_belly_hull", -1, 1, 0, 0, -1, 1, false, false, 120, 0.0F, 1.00F, 0.95F, 0.95F),
        BAY_MID("mod_bay_mid", -1, 1, -1, 0, -1, 2, false, false, 180, 0.0F, 0.96F, 1.04F, 0.80F),
        VTOL_MID("mod_vtol_mid", -1, 1, -1, 0, -1, 2, false, false, 220, 0.0F, 1.05F, 1.04F, 0.90F),
        MID_AWACS("mod_mid_awacs", -1, 1, -1, 0, -1, 2, false, false, 190, 0.0F, 0.90F, 1.18F, 1.65F),
        MID_SHIELD("mod_mid_shield", -1, 1, -1, 0, -1, 2, false, false, 230, 0.0F, 0.94F, 1.06F, 1.10F),

        SYSTEMS("mod_systems_plug", -1, 1, -1, 0, -1, 2, false, false, 180, 0.0F, 0.95F, 1.05F, 1.00F);

        public final String id;
        public final int x0, x1, y0, y1, z0, z1;
        public final boolean tail;
        public final boolean mirrorable;
        public final int maxHp;
        public final float liftMult, agility, drag, rcs;

        Kind(String id, int x0, int x1, int y0, int y1, int z0, int z1, boolean tail, boolean mirrorable, int maxHp, float liftMult, float agility, float drag, float rcs) {
            this.id = id;
            this.x0 = x0; this.x1 = x1; this.y0 = y0; this.y1 = y1; this.z0 = z0; this.z1 = z1;
            this.tail = tail;
            this.mirrorable = mirrorable;
            this.maxHp = maxHp;
            this.liftMult = liftMult;
            this.agility = agility;
            this.drag = drag;
            this.rcs = rcs;
        }

        public boolean isWing() { return this == SWEPT || this == DELTA || this == ATTACKER || this == SWING || this == FORWARD || this == STEALTH_WING || this == CARRIER_WING || this == NIGHTHAWK_WING || this == B2_WING || this == WING_F22 || this == WING_F35 || this == WING_FA18 || this == WING_F14 || this == WING_SU34 || this == WING_E3; }
        public boolean isNose() { return this == NOSE_FIGHTER || this == NOSE_STEALTH || this == NOSE_ATTACKER || this == NOSE_NEEDLE || this == NOSE_DUCKBILL || this == NOSE_NIGHTHAWK || this == NOSE_F22 || this == NOSE_F35 || this == NOSE_FA18 || this == NOSE_F14; }
        public boolean isSpine() { return this == SPINE_DORSAL; }

        public boolean lowered() { return tail || this == B2_REAR || this == BAY_MID || this == VTOL_MID || this == MID_AWACS || this == MID_SHIELD || this == SYSTEMS; }

        public BlockPos coreCell() { return this == BELLY_HULL ? new BlockPos(0, 0, 1) : this == BAY_MID ? new BlockPos(-1, -1, 1) : (this == VTOL_MID || this == MID_SHIELD) ? new BlockPos(0, -1, 2) : this == MID_AWACS ? new BlockPos(0, -1, 1) : this == B2_REAR ? new BlockPos(0, -1, -2) : null; }

        public List<BlockPos> tankCells() {
            if (this == VTOL_MID || this == MID_SHIELD) return List.of(new BlockPos(-1, -1, 2), new BlockPos(1, -1, 2));
            if (this == B2_REAR) return List.of(new BlockPos(-2, -1, -2));
            if (this == B2_WING) return List.of(new BlockPos(0, -1, -1), new BlockPos(1, -1, -1));
            if (this != BELLY_HULL && this != BAY_MID && this != MID_AWACS) return List.of();
            int y = (this == BAY_MID || this == MID_AWACS) ? -1 : 0;
            return List.of(new BlockPos(-1, y, 0), new BlockPos(1, y, 0), new BlockPos(-1, y, -1), new BlockPos(1, y, -1));
        }

        public BlockEntityType<ModWingBlockEntity> beType() {
            return switch (this) {
                case WING_F22 -> AirBlocks.MOD_WING_F22_BE.get();
                case WING_F35 -> AirBlocks.MOD_WING_F35_BE.get();
                case WING_FA18 -> AirBlocks.MOD_WING_FA18_BE.get();
                case WING_F14 -> AirBlocks.MOD_WING_F14_BE.get();
                case WING_SU34 -> AirBlocks.MOD_WING_SU34_BE.get();
                case WING_E3 -> AirBlocks.MOD_WING_E3_BE.get();
                case TAIL_F22 -> AirBlocks.MOD_TAIL_F22_BE.get();
                case TAIL_F35 -> AirBlocks.MOD_TAIL_F35_BE.get();
                case TAIL_FA18 -> AirBlocks.MOD_TAIL_FA18_BE.get();
                case TAIL_F14 -> AirBlocks.MOD_TAIL_F14_BE.get();
                case TAIL_SU34 -> AirBlocks.MOD_TAIL_SU34_BE.get();
                case TAIL_A10 -> AirBlocks.MOD_TAIL_A10_BE.get();
                case NOSE_F22 -> AirBlocks.MOD_NOSE_F22_BE.get();
                case NOSE_F35 -> AirBlocks.MOD_NOSE_F35_BE.get();
                case NOSE_FA18 -> AirBlocks.MOD_NOSE_FA18_BE.get();
                case NOSE_F14 -> AirBlocks.MOD_NOSE_F14_BE.get();
                case INTAKE_F22 -> AirBlocks.MOD_INTAKE_F22_BE.get();
                case INTAKE_F35 -> AirBlocks.MOD_INTAKE_F35_BE.get();
                case INTAKE_FA18 -> AirBlocks.MOD_INTAKE_FA18_BE.get();
                case INTAKE_F14 -> AirBlocks.MOD_INTAKE_F14_BE.get();
                case SYSTEMS -> AirBlocks.MOD_SYSTEMS_PLUG_BE.get();
                case SWEPT -> AirBlocks.MOD_WING_SWEPT_BE.get();
                case DELTA -> AirBlocks.MOD_WING_DELTA_BE.get();
                case ATTACKER -> AirBlocks.MOD_WING_ATTACKER_BE.get();
                case SWING -> AirBlocks.MOD_WING_SWING_BE.get();
                case FORWARD -> AirBlocks.MOD_WING_FORWARD_BE.get();
                case STEALTH_WING -> AirBlocks.MOD_WING_STEALTH_BE.get();
                case CARRIER_WING -> AirBlocks.MOD_WING_CARRIER_BE.get();
                case NIGHTHAWK_WING -> AirBlocks.MOD_WING_NIGHTHAWK_BE.get();
                case B2_WING -> AirBlocks.MOD_B2_WING_BE.get();
                case TAIL_TWIN -> AirBlocks.MOD_TAIL_TWIN_BE.get();
                case TAIL_SINGLE -> AirBlocks.MOD_TAIL_SINGLE_BE.get();
                case TAIL_V -> AirBlocks.MOD_TAIL_V_BE.get();
                case TAIL_H -> AirBlocks.MOD_TAIL_H_BE.get();
                case TAIL_T -> AirBlocks.MOD_TAIL_T_BE.get();
                case TAIL_NIGHTHAWK -> AirBlocks.MOD_TAIL_NIGHTHAWK_BE.get();
                case B2_REAR -> AirBlocks.MOD_B2_REAR_BE.get();
                case NOSE_FIGHTER -> AirBlocks.MOD_NOSE_FIGHTER_BE.get();
                case NOSE_STEALTH -> AirBlocks.MOD_NOSE_STEALTH_BE.get();
                case NOSE_ATTACKER -> AirBlocks.MOD_NOSE_ATTACKER_BE.get();
                case NOSE_NEEDLE -> AirBlocks.MOD_NOSE_NEEDLE_BE.get();
                case NOSE_DUCKBILL -> AirBlocks.MOD_NOSE_DUCKBILL_BE.get();
                case NOSE_NIGHTHAWK -> AirBlocks.MOD_NOSE_NIGHTHAWK_BE.get();
                case CANARD -> AirBlocks.MOD_CANARD_BE.get();
                case INTAKE_SIDE -> AirBlocks.MOD_INTAKE_SIDE_BE.get();
                case INTAKE_DSI -> AirBlocks.MOD_INTAKE_DSI_BE.get();
                case INTAKE_CHIN -> AirBlocks.MOD_INTAKE_CHIN_BE.get();
                case SPINE_DORSAL -> AirBlocks.MOD_SPINE_DORSAL_BE.get();
                case BELLY_HULL -> AirBlocks.MOD_BELLY_HULL_BE.get();
                case BAY_MID -> AirBlocks.MOD_BAY_MID_BE.get();
                case VTOL_MID -> AirBlocks.MOD_VTOL_MID_BE.get();
                case MID_AWACS -> AirBlocks.MOD_MID_AWACS_BE.get();
                case MID_SHIELD -> AirBlocks.MOD_MID_SHIELD_BE.get();
            };
        }
    }

    public static final MapCodec<ModWingBlock> CODEC = simpleCodec(p -> new ModWingBlock(p, Kind.SWEPT));

    static final Map<ResourceKey<Level>, Map<Long, float[]>> FLIGHT = Statics.server(new ConcurrentHashMap<>());

    static float finShare(Kind k) {
        return switch (k) {
            case TAIL_V, TAIL_NIGHTHAWK -> Balance.MODJET_FIN_SHARE * 0.75F;
            case B2_REAR -> Balance.MODJET_B2_FIN_SHARE;
            default -> Balance.MODJET_FIN_SHARE;
        };
    }

    public static float[] flightState(ResourceKey<Level> dim, BlockPos pos) {
        Map<Long, float[]> m = FLIGHT.get(dim);
        return m == null ? null : m.get(pos.asLong());
    }

    public final Kind kind;

    float plates() { return kind.liftMult <= 0.01F ? 0.0F : kind.liftMult * 2.8F * (kind == Kind.CANARD ? 0.45F : 1.0F); }

    public ModWingBlock(Properties props, Kind kind) {
        super(props, kind.x0, kind.x1, kind.y0, kind.y1, kind.z0, kind.z1);
        this.kind = kind;
        footprint().removeIf(p -> isPocket(kind, p));
        registerDefaultState(defaultBlockState().setValue(WingParts.MIRROR, false));
    }

    static boolean isPocket(Kind kind, BlockPos p) {
        int x = p.getX(), y = p.getY(), z = p.getZ();

        if (kind == Kind.NIGHTHAWK_WING) return y == 0 && ((x == 0 && z >= 4) || (x == 1 && (z <= -5 || z >= 5)) || (x == 2 && (z <= -3 || z >= 5)) || (x == 3 && (z <= -1 || z == 6)) || (x == 4 && z <= 1));
        if (kind == Kind.B2_WING) return y == 0 && ((x >= 1 && z == -4) || (x >= 2 && z == -3) || (x >= 4 && z == -2) || (x >= 5 && z == -1) || (x == 7 && z == 0) || (x >= 2 && x <= 5 && z == 3));

        if (kind == Kind.B2_REAR) return y == -1 || (y == 0 && ((z == 0 && Math.abs(x) == 1) || (z == -2 && (x == 0 || x == 2)) || (z == 2 && x != 1)));

        if (kind == Kind.WING_F22) return y == 0 && ((x == 0 && (z == -4 || z == -3)) || (x >= 1 && z == -4) || (x >= 2 && z == -3) || (x == 4 && z == -2) || (x >= 3 && z == 3));
        if (kind == Kind.WING_F35) return y == 0 && ((x == 1 && z == -3) || (x == 2 && (z == -3 || z == 3)) || (x == 3 && (z <= -2 || z == 3)) || (x == 4 && (z <= -1 || z == 3)));
        if (kind == Kind.WING_FA18) return y == 0 && ((x <= 2 && (z == -3 || z == 3)) || ((x == 3 || x == 4) && (z <= -2 || z == 3)) || (x == 5 && (z <= -1 || z == 3)));
        if (kind == Kind.WING_F14) return y == 0 && (z == 3 || (x >= 1 && z == -3) || (x >= 2 && z == -2) || (x >= 4 && z == -1));
        if (kind == Kind.WING_SU34) return y == 0 && ((x <= 4 && z == 3) || (x >= 1 && z == -3) || (x >= 3 && z == -2) || (x == 5 && z == -1));
        if (kind == Kind.WING_E3) return y == 0 && ((x <= 3 && z == 3) || (x >= 1 && z == -3) || (x >= 3 && z == -2) || (x >= 5 && z == -1) || (x >= 6 && z == 0) || (x == 8 && z == 1));
        if (kind == Kind.INTAKE_F22 || kind == Kind.INTAKE_F35 || kind == Kind.INTAKE_FA18 || kind == Kind.INTAKE_F14) return y == 0 && z >= 1 && z <= 4;
        if (kind == Kind.SYSTEMS) return y == -1 || (y == 0 && z == 2 && x == 1);
        if (kind == Kind.NOSE_F22 && x == -1 && y == 1 && z == -2) return true;
        if ((kind == Kind.TAIL_F22 || kind == Kind.TAIL_F35 || kind == Kind.TAIL_F14 || kind == Kind.TAIL_SU34 || kind == Kind.TAIL_A10) && ((y == 1 && x == 0) || (y == 0 && Math.abs(x) == 2 && (kind == Kind.TAIL_F35 ? z <= 0 : z == -1)))) return true;
        if (kind == Kind.TAIL_FA18 && ((y == 1 && (x == 0 || z == 1)) || (y == 0 && Math.abs(x) == 2) || (y == -1 && Math.abs(x) == 2 && z == -1))) return true;
        if (kind == Kind.TAIL_NIGHTHAWK && ((y == 1 && (z <= 0 || x == 0)) || (y == 0 && Math.abs(x) == 2 && z <= 0))) return true;
        if (kind == Kind.TAIL_SINGLE && y == 0 && ((z == -1 && x == 0) || (z == 0 && Math.abs(x) == 2))) return true;
        if (kind.tail) {
            if (y == -1 && Math.abs(x) <= 2) return true;
            if (y != 0) return false;
            if (z == -1) return kind != Kind.TAIL_SINGLE ? x == -1 || x == 0 : x != 0;
            return z == 1;
        }
        if (kind.isSpine() && y == 0 && z == -1 && x == 1) return true;
        if (kind.isSpine()) return y == 0 && ((z == 0 && Math.abs(x) == 1) || (z == -1 && (x == -1 || x == 0)) || (z == 1 && x == 0));
        if (kind.isNose()) return (y == 0 && x == 0 && z < 0) || (x == 1 && y == 1 && z == 0) || (x == -1 && y == 1 && (z == -2 || z == -1));

        if (kind == Kind.BELLY_HULL) return y == 0 && ((x == 0 && z == 1) || (Math.abs(x) == 1 && z <= 0));

        if (kind == Kind.BAY_MID) return y == -1 ? x == 0 || z <= 0 || (Math.abs(x) == 1 && z == 1) : (z == 0 && Math.abs(x) == 1) || (z == -1 && (x == -1 || x == 0)) || (z == 1 && (x == 0 || x == 1));

        if (kind == Kind.VTOL_MID) return y == -1 || (z == 1 && Math.abs(x) == 1) || (z == 2 && x == 0);

        if (kind == Kind.MID_AWACS) return y == -1 ? (x == 0 && z == 1) || (Math.abs(x) == 1 && z <= 0) : (z == 1 && Math.abs(x) == 1) || (z == 2 && x == 0);

        if (kind == Kind.MID_SHIELD) return y == -1 || (z == 2 && x == 0);
        return false;
    }

    static List<BlockPos> conformalCells(Kind kind, Class<?> module) {
        List<BlockPos> l = new ArrayList<>();
        if (kind.tail) {
            if (module == AirBrakeBlock.class) {
                if (kind != Kind.TAIL_SINGLE) l.add(new BlockPos(-1, 0, -1));
                else { l.add(new BlockPos(-2, 0, -1)); l.add(new BlockPos(1, 0, -1)); }
            } else if (module == DragChuteBlock.class) l.add(new BlockPos(0, 0, 1));
            else if (module == CountermeasureDispenserBlock.class) { l.add(new BlockPos(-1, 0, 1)); l.add(new BlockPos(1, 0, 1)); }
        } else if (kind.isSpine() && module == CountermeasureDispenserBlock.class) {
            l.add(new BlockPos(-1, 0, 0)); l.add(new BlockPos(1, 0, 0));
        } else if (kind.isNose()) {
            if (module == NoseRadarBlock.class) l.add(new BlockPos(0, 0, -2));
            else if (module == InternalCannonBlock.class) l.add(new BlockPos(-1, 1, -2));
        } else if (kind == Kind.SYSTEMS) {
            if (module == LiftFanBlock.class || module == CraftShieldBlock.class) l.add(new BlockPos(0, -1, 0));
            else if (module == ActiveCloakBlock.class) l.add(new BlockPos(1, -1, 2));
            else if (module == FuelTankBlock.class) l.add(new BlockPos(-1, -1, 2));
        } else if (kind.coreCell() != null) {
            if (module == PowerCoreBlock.class) l.add(kind.coreCell());
            else if (module == FuelTankBlock.class) l.addAll(kind.tankCells());
            else if (kind == Kind.BAY_MID && module == CountermeasureDispenserBlock.class) { l.add(new BlockPos(-1, 0, 0)); l.add(new BlockPos(1, 0, 0)); }
            else if ((kind == Kind.VTOL_MID || kind == Kind.MID_AWACS) && module == CountermeasureDispenserBlock.class) { l.add(new BlockPos(-1, 0, 1)); l.add(new BlockPos(1, 0, 1)); }
            else if (kind == Kind.BAY_MID && module == ActiveCloakBlock.class) l.add(new BlockPos(1, -1, 1));
            else if (kind == Kind.B2_REAR && module == CountermeasureDispenserBlock.class) { l.add(new BlockPos(-1, 0, 0)); l.add(new BlockPos(1, 0, 0)); }
            else if (kind == Kind.B2_REAR && module == ActiveCloakBlock.class) l.add(new BlockPos(2, -1, -2));
            else if (kind == Kind.B2_REAR && (module == CraftShieldBlock.class || module == LiftFanBlock.class)) l.add(new BlockPos(0, -2, -1));
            else if (kind == Kind.VTOL_MID && module == LiftFanBlock.class) l.add(new BlockPos(0, -1, 0));
            else if (kind == Kind.MID_SHIELD && module == CraftShieldBlock.class) l.add(new BlockPos(0, -1, 0));
        } else if (kind == Kind.B2_WING && module == FuelTankBlock.class) {
            l.addAll(kind.tankCells());
        }
        return l;
    }

    static boolean drawnByAirframe(BlockGetter level, BlockPos origin, Block module) {
        for (BlockPos c : BlockPos.betweenClosed(origin.offset(-3, -2, -3), origin.offset(3, 2, 3))) {
            BlockState st = level.getBlockState(c);
            if (st.getBlock() instanceof JetCockpitBlock cp) {
                for (BlockPos local : cp.airframeCells(module.getClass()))
                    if (Machines.toWorld(c, st.getValue(FACING), Machines.mount(st), local.getX(), local.getY(), local.getZ()).equals(origin)) return true;
                continue;
            }
            if (!(st.getBlock() instanceof ModWingBlock mw)) continue;
            Direction f = st.getValue(FACING), mount = Machines.mount(st);
            boolean mir = mw.kind.mirrorable && st.hasProperty(WingParts.MIRROR) && st.getValue(WingParts.MIRROR);
            for (BlockPos local : conformalCells(mw.kind, module.getClass()))
                if (Machines.toWorld(c, f, mount, mir ? -local.getX() : local.getX(), local.getY(), local.getZ()).equals(origin))
                    return !(module instanceof NoseRadarBlock) || level.getBlockEntity(c) instanceof ModWingBlockEntity nose && nose.stage() == 0;
        }
        return false;
    }

    static boolean fittedEngine(BlockGetter level, BlockPos origin, BlockState engine, String meshName) {
        if (!(engine.getBlock() instanceof JetEngineBlock je) || meshName.startsWith("twin_jet_v_") || meshName.equals("twin_jet_v")) return false;
        Direction f = engine.getValue(FACING), mount = Machines.mount(engine);
        int reach = je.kind() == JetEngineBlock.Kind.SINGLE ? 1 : 0;
        for (int x = -reach; x <= reach; x++) {
            BlockState st = level.getBlockState(Machines.toWorld(origin, f, mount, -x, 1, 1));
            if (st.getBlock() instanceof ModWingBlock mw && (mw.kind.tail || mw.kind == Kind.B2_REAR) && st.getValue(FACING) == f && Machines.mount(st) == mount) return true;
        }
        return false;
    }

    static boolean nighthawkTail(BlockGetter level, BlockPos origin, BlockState engine) {
        if (!(engine.getBlock() instanceof JetEngineBlock)) return false;
        Direction f = engine.getValue(FACING), mount = Machines.mount(engine);
        BlockState st = level.getBlockState(Machines.toWorld(origin, f, mount, 0, 1, 1));
        return st.getBlock() instanceof ModWingBlock mw && mw.kind == Kind.TAIL_NIGHTHAWK && st.getValue(FACING) == f && Machines.mount(st) == mount;
    }

    static boolean buriedEngine(BlockGetter level, BlockPos origin, BlockState engine) {
        if (!(engine.getBlock() instanceof JetEngineBlock)) return false;
        Direction f = engine.getValue(FACING), mount = Machines.mount(engine);
        BlockState st = level.getBlockState(Machines.toWorld(origin, f, mount, 0, 1, 1));
        return st.getBlock() instanceof ModWingBlock mw && mw.kind == Kind.B2_REAR && st.getValue(FACING) == f && Machines.mount(st) == mount;
    }

    static final int FIT_NONE = 0, FIT_NOSE = 1, FIT_WING = 2, FIT_TAIL = 3, FIT_PROBE = 4;

    static int fittedModule(BlockGetter level, BlockPos origin, BlockState module) {
        Direction f = module.getValue(FACING);
        if (Machines.mount(module) != Direction.UP) return FIT_NONE;
        Block b = module.getBlock();
        if (b instanceof TailhookBlock) {
            for (int z = 0; z <= 1; z++) {
                Kind k = hostAt(level, Machines.toWorld(origin, f, Direction.UP, 0, 2, -z), f);
                if (k != null && (k.tail || k == Kind.B2_REAR)) return FIT_TAIL;
            }
            return FIT_NONE;
        }
        if (b instanceof LandingGearBlock) {
            Kind k = hostAt(level, Machines.toWorld(origin, f, Direction.UP, 0, 0, 1), f);
            if (k != null && k.isNose()) return FIT_NOSE;
        }
        if (b instanceof RefuelProbeBlock) {
            Kind k = hostAt(level, Machines.toWorld(origin, f, Direction.UP, -1, -1, 0), f);
            if (k != null && k.isNose()) return FIT_PROBE;
            return FIT_NONE;
        }

        if (b instanceof TargetingPodBlock || b instanceof FuelTankBlock tank && tank.drop()) {
            for (int z = 0; z <= 2; z++) for (int up = 1; up <= 2; up++)
                if (bodyAt(level, Machines.toWorld(origin, f, Direction.UP, 0, up, -z))) return FIT_WING;
        }
        for (int x = 1; x <= 5; x++) for (int sign = -1; sign <= 1; sign += 2) for (int z = -2; z <= 4; z++) {
            if (z != -1 && z != 0 && z != (x - 2) * 2) continue;
            BlockPos at = Machines.toWorld(origin, f, Direction.UP, -x * sign, 1, -z);
            Kind k = hostAt(level, at, f);
            if (k != null && k.isWing() && x <= k.x1 && level.getBlockState(at).getValue(WingParts.MIRROR) == (sign < 0)) {
                if (z != -1 && z != 0 && k != Kind.NIGHTHAWK_WING) continue;
                return FIT_WING;
            }
        }
        return FIT_NONE;
    }

    private static boolean bodyAt(BlockGetter level, BlockPos at) {
        BlockState st = level.getBlockState(at);
        if (level.getBlockEntity(at) instanceof MachinePartBlockEntity part) {
            BlockPos c = part.validController(level);
            if (c == null) return false;
            st = level.getBlockState(c);
        }
        if (st.getBlock() instanceof JetCockpitBlock) return true;
        return st.getBlock() instanceof ModWingBlock mw && !mw.kind.mirrorable && !mw.kind.tail;
    }

    private static Kind hostAt(BlockGetter level, BlockPos at, Direction f) {
        BlockState st = level.getBlockState(at);
        return st.getBlock() instanceof ModWingBlock mw && st.getValue(FACING) == f && Machines.mount(st) == Direction.UP ? mw.kind : null;
    }

    @Override public boolean faceAway() { return true; }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(WingParts.MIRROR);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ModWingBlockEntity(kind, pos, state); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, kind.beType(), ModWingBlockEntity::clientTickWing)
                : createTickerHelper(type, kind.beType(), ProcessUnitBlockEntity::serverTick);
    }

    private static boolean mirrored(BlockState st) { return st.hasProperty(WingParts.MIRROR) && st.getValue(WingParts.MIRROR); }

    @Override
    protected List<BlockPos> footprint(BlockState state) {
        if (!kind.mirrorable || !mirrored(state)) return footprint();
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos l : footprint()) out.add(new BlockPos(-l.getX(), l.getY(), l.getZ()));
        return out;
    }

    @Override
    protected BlockState placementVariant(BlockPlaceContext context, Direction facing, Direction mount) {
        BlockState right = defaultBlockState();
        if (!kind.mirrorable) return right;
        BlockState left = right.setValue(WingParts.MIRROR, true);
        if (context.getClickedFace() == Machines.dirToWorld(facing, mount, Direction.WEST)) return left;
        return !free(context, facing, mount, right) && free(context, facing, mount, left) ? left : right;
    }

    private boolean free(BlockPlaceContext context, Direction facing, Direction mount, BlockState st) {
        for (BlockPos l : footprint(st)) {
            BlockPos p = Machines.toWorld(context.getClickedPos(), facing, mount, l.getX(), l.getY(), l.getZ());
            if (!p.equals(context.getClickedPos()) && !context.getLevel().getBlockState(p).canBeReplaced()) return false;
        }
        return true;
    }

    private VoxelShape shape(boolean mirror, BlockPos local, Direction facing) {
        if (!mirror) return MachineShapes.get(kind.id, meshCell(local), facing);
        VoxelShape g = MachineShapes.get(kind.id, meshCell(new BlockPos(-local.getX(), local.getY(), local.getZ())), facing);
        if (g == null) return null;
        VoxelShape out = Shapes.empty();
        for (AABB b : g.toAabbs())
            out = Shapes.or(out, facing.getAxis() == Direction.Axis.Z ? Shapes.box(1.0 - b.maxX, b.minY, b.minZ, 1.0 - b.minX, b.maxY, b.maxZ)
                    : Shapes.box(b.minX, b.minY, 1.0 - b.maxZ, b.maxX, b.maxY, 1.0 - b.minZ));
        return out;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape g = kind.mirrorable && mirrored(state) ? shape(true, BlockPos.ZERO, state.getValue(FACING)) : null;
        return g != null ? g : super.getShape(state, level, pos, context);
    }

    private BlockPos meshCell(BlockPos local) { return kind.lowered() ? local.above() : local; }

    @Override
    public VoxelShape machineShape(BlockGetter level, BlockPos controller, BlockPos local, Direction facing) {
        VoxelShape g = shape(kind.mirrorable && controller != null && level != null && mirrored(level.getBlockState(controller)), local, facing);
        return g != null ? g : machineShape();
    }

    @Override
    public VoxelShape machineShape(BlockPos local, Direction facing) {
        VoxelShape g = MachineShapes.get(kind.id, meshCell(local), facing);
        return g != null ? g : machineShape();
    }

    @Override
    public void interact(Level level, BlockPos controller, Player player, BlockHitResult hit) {
        interact(level, controller, player);
    }

    @Override
    public void interact(Level level, BlockPos controller, Player player) {
        if (!(level instanceof ServerLevel sl) || !(level.getBlockEntity(controller) instanceof ModWingBlockEntity mw)) return;
        ItemStack held = player.getMainHandItem();
        if (kind.mirrorable && held.is(Wmd.WRENCH.get()) && !player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer sp && !ClaimGuard.mayPlaceQuiet(sl, sp, controller)) return;
            BlockState st = level.getBlockState(controller);
            boolean m = !st.getValue(WingParts.MIRROR);
            if (player instanceof ServerPlayer sp) {
                List<BlockPos> cells = new ArrayList<>();
                for (BlockPos l : footprint(st.setValue(WingParts.MIRROR, m))) cells.add(Machines.toWorld(controller, st.getValue(FACING), Machines.mount(st), l.getX(), l.getY(), l.getZ()));
                if (!ClaimGuard.mayPlace(sl, sp, cells, controller)) return;
            }
            if (!moveFootprint(level, controller, st, st.setValue(WingParts.MIRROR, m))) {
                player.displayClientMessage(Component.translatable("message.wmd.mod_wing.blocked"), true);
                return;
            }
            level.playSound(null, controller, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.5F, 1.3F);
            player.displayClientMessage(Component.translatable(m ? "message.wmd.mod_wing.left" : "message.wmd.mod_wing.right"), true);
            return;
        }
        if (held.is(Wmd.ENGINE_REPAIR_KIT.get()) && mw.hp() < kind.maxHp) {
            if (player instanceof ServerPlayer sp && !ClaimGuard.mayPlaceQuiet(sl, sp, controller)) return;
            mw.repairFull();
            if (!player.getAbilities().instabuild) held.shrink(1);
            level.playSound(null, controller, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.5F, 1.2F);
            player.displayClientMessage(Component.translatable("message.wmd.mod_wing.repaired"), true);
            return;
        }
        if (tryAutoInstall(sl, controller, player, held)) return;
        if (kind.isNose() && JetDamage.cabinClick(sl, controller, player)) return;

        if (kind.coreCell() != null && !player.isShiftKeyDown() && mw.pocket(PowerCoreBlock.class, kind.coreCell()) instanceof PowerCoreBlockEntity core) {
            MachineMenu.open(player, core);
            return;
        }
        player.displayClientMessage(mw.status(), true);
    }

    private record InstallSlot(BlockPos local, Direction mount) {}

    private boolean tryAutoInstall(ServerLevel sl, BlockPos controller, Player player, ItemStack held) {
        if (!(held.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof MachineBlock mb)) return false;
        if (player instanceof ServerPlayer sp && !ClaimGuard.mayPlaceQuiet(sl, sp, controller)) return true;
        BlockState hostState = sl.getBlockState(controller);
        Direction facing = hostState.getValue(FACING);
        Direction hostMount = Machines.mount(hostState);
        boolean mirrored = kind.mirrorable && hostState.hasProperty(WingParts.MIRROR) && hostState.getValue(WingParts.MIRROR);

        List<InstallSlot> slots = slotsFor(mb, mirrored);
        if (slots.isEmpty()) return false;

        for (InstallSlot slot : slots) {
            BlockPos targetOrigin = Machines.toWorld(controller, facing, hostMount, slot.local.getX(), slot.local.getY(), slot.local.getZ());
            BlockState placed = mb.defaultBlockState().setValue(FACING, facing);
            if (placed.hasProperty(MOUNT)) placed = placed.setValue(MOUNT, slot.mount);
            if (placed.hasProperty(CraftShieldBlock.NESTED)) placed = placed.setValue(CraftShieldBlock.NESTED, true);
            if (canPlaceModule(sl, player, mb, targetOrigin, placed)) {
                sl.setBlock(targetOrigin, placed, 3);
                mb.setPlacedBy(sl, targetOrigin, placed, player, held);
                if (!player.getAbilities().instabuild) held.shrink(1);
                sl.playSound(null, targetOrigin, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.65F, 1.35F);
                player.displayClientMessage(Component.translatable("message.wmd.mod_airframe.installed", mb.getName()), true);
                return true;
            }
        }
        player.displayClientMessage(Component.translatable("message.wmd.mod_airframe.no_slot", mb.getName()), true);
        return true;
    }

    private List<InstallSlot> slotsFor(MachineBlock mb, boolean mirrored) {
        List<InstallSlot> out = new ArrayList<>();
        if (kind.tail) {
            if (mb instanceof JetEngineBlock je) {
                if (je.kind() == JetEngineBlock.Kind.SINGLE) {
                    int[] order = (kind == Kind.TAIL_TWIN || kind == Kind.TAIL_V || kind == Kind.TAIL_NIGHTHAWK || kind == Kind.TAIL_F22 || kind == Kind.TAIL_FA18) ? new int[] { -1, 1, 0 } : new int[] { 0, -1, 1 };
                    for (int x : order) out.add(new InstallSlot(new BlockPos(x, -1, -1), Direction.UP));
                } else out.add(new InstallSlot(new BlockPos(0, -1, -1), Direction.UP));
            } else if (mb instanceof IonThrusterBlock) {
                out.add(new InstallSlot(new BlockPos(-1, -1, -1), Direction.UP));
            } else if (mb instanceof AirBrakeBlock) {
                for (BlockPos c : conformalCells(kind, AirBrakeBlock.class)) out.add(new InstallSlot(c, Direction.UP));
            } else if (mb instanceof DragChuteBlock) {
                out.add(new InstallSlot(new BlockPos(0, 0, 1), Direction.UP));
            } else if (mb instanceof CountermeasureDispenserBlock) {
                out.add(new InstallSlot(new BlockPos(-1, 0, 1), Direction.DOWN));
                out.add(new InstallSlot(new BlockPos(1, 0, 1), Direction.DOWN));
            } else if (mb instanceof TailhookBlock) {
                out.add(new InstallSlot(new BlockPos(0, -2, 1), Direction.UP));
                out.add(new InstallSlot(new BlockPos(0, -2, 0), Direction.UP));
            }
        } else if (kind == Kind.INTAKE_F22 || kind == Kind.INTAKE_F35 || kind == Kind.INTAKE_FA18 || kind == Kind.INTAKE_F14) {
            if (mb instanceof WeaponsBayBlock || mb instanceof RotaryBayBlock) out.add(new InstallSlot(new BlockPos(0, 0, 1), Direction.UP));
        } else if (kind == Kind.SYSTEMS) {
            if (mb instanceof WeaponsBayBlock || mb instanceof RotaryBayBlock) out.add(new InstallSlot(new BlockPos(0, -1, -1), Direction.UP));
            else if (mb instanceof LiftFanBlock || mb instanceof CraftShieldBlock) out.add(new InstallSlot(new BlockPos(0, -1, 0), Direction.UP));
            else if (mb instanceof ActiveCloakBlock) out.add(new InstallSlot(new BlockPos(1, -1, 2), Direction.UP));
            else if (mb == AirBlocks.FUEL_TANK.get()) out.add(new InstallSlot(new BlockPos(-1, -1, 2), Direction.UP));
        } else if (kind.coreCell() != null) {
            if (mb instanceof PowerCoreBlock || mb == AirBlocks.FUEL_TANK.get())
                for (BlockPos c : conformalCells(kind, mb.getClass())) out.add(new InstallSlot(c, Direction.UP));
            else if (kind == Kind.B2_REAR) {
                if (mb instanceof JetEngineBlock) out.add(new InstallSlot(new BlockPos(0, -1, -1), Direction.UP));
                else if (mb instanceof AirBrakeBlock) out.add(new InstallSlot(new BlockPos(-2, 0, 2), Direction.UP));
                else if (mb instanceof DragChuteBlock) out.add(new InstallSlot(new BlockPos(0, 0, 2), Direction.UP));
                else if (mb instanceof TailhookBlock) out.add(new InstallSlot(new BlockPos(0, -2, 1), Direction.UP));
                else if (mb instanceof ActiveCloakBlock) out.add(new InstallSlot(new BlockPos(2, -1, -2), Direction.UP));
                else if (mb instanceof CraftShieldBlock || mb instanceof LiftFanBlock) out.add(new InstallSlot(new BlockPos(0, -1, 0), Direction.UP));
                else if (mb instanceof CountermeasureDispenserBlock) {
                    for (BlockPos c : conformalCells(kind, CountermeasureDispenserBlock.class)) out.add(new InstallSlot(c, Direction.DOWN));
                }
            } else if (kind == Kind.BAY_MID) {
                if (mb instanceof WeaponsBayBlock || mb instanceof RotaryBayBlock) out.add(new InstallSlot(new BlockPos(0, -1, -1), Direction.UP));
                else if (mb instanceof ActiveCloakBlock) out.add(new InstallSlot(new BlockPos(1, -1, 1), Direction.UP));
                else if (mb instanceof CountermeasureDispenserBlock) {
                    for (BlockPos c : conformalCells(kind, CountermeasureDispenserBlock.class)) out.add(new InstallSlot(c, Direction.DOWN));
                } else if (mb instanceof AirBrakeBlock) out.add(new InstallSlot(new BlockPos(-1, 0, -1), Direction.UP));
            } else if (kind == Kind.VTOL_MID) {
                if (mb instanceof LiftFanBlock) out.add(new InstallSlot(new BlockPos(0, -1, 0), Direction.UP));
                else if (mb instanceof CountermeasureDispenserBlock) {
                    for (BlockPos c : conformalCells(kind, CountermeasureDispenserBlock.class)) out.add(new InstallSlot(c, Direction.DOWN));
                }
            } else if (kind == Kind.MID_AWACS && mb instanceof CountermeasureDispenserBlock) {
                for (BlockPos c : conformalCells(kind, CountermeasureDispenserBlock.class)) out.add(new InstallSlot(c, Direction.DOWN));
            } else if (kind == Kind.MID_SHIELD && mb instanceof CraftShieldBlock) {
                out.add(new InstallSlot(new BlockPos(0, -1, 0), Direction.UP));
            }
        } else if (kind.isSpine()) {
            if (mb instanceof CountermeasureDispenserBlock) {
                for (BlockPos c : conformalCells(kind, CountermeasureDispenserBlock.class)) out.add(new InstallSlot(c, Direction.DOWN));
            } else if (mb instanceof AirBrakeBlock) out.add(new InstallSlot(new BlockPos(-1, 0, -1), Direction.UP));
        } else if (kind.isNose()) {
            if (mb instanceof NoseRadarBlock) {
                out.add(new InstallSlot(new BlockPos(0, 0, -2), Direction.UP));
            } else if (mb instanceof LandingGearBlock) {
                out.add(new InstallSlot(new BlockPos(0, 0, -1), Direction.UP));
            } else if (mb instanceof RefuelProbeBlock) {
                out.add(new InstallSlot(new BlockPos(1, 1, 0), Direction.UP));
            } else if (mb instanceof InternalCannonBlock && kind == Kind.NOSE_FA18) {
                out.add(new InstallSlot(new BlockPos(0, 1, -2), Direction.UP));
            }
        } else if (kind.isWing()) {
            if (mb instanceof InternalCannonBlock && kind == Kind.WING_F22 && !mirrored) {
                out.add(new InstallSlot(new BlockPos(0, 0, -4), Direction.UP));
                return out;
            }
            boolean underWingModule = mb instanceof AirStationBlock || mb instanceof GunPodBlock || mb instanceof RocketPodBlock
                    || mb instanceof JammerPodBlock || mb instanceof TargetingPodBlock || mb instanceof DroguePodBlock || mb == AirBlocks.DROP_TANK.get()
                    || mb instanceof LandingGearBlock;
            if (underWingModule) {
                int maxX = Math.min(kind.x1, 5);
                int sign = mirrored ? -1 : 1;
                if (kind == Kind.NIGHTHAWK_WING) {
                    for (int x = 1; x <= 4; x++) out.add(new InstallSlot(new BlockPos(x * sign, -1, (x - 2) * 2), Direction.UP));
                } else {
                    for (int x = 1; x <= maxX; x++) out.add(new InstallSlot(new BlockPos(x * sign, -1, 0), Direction.UP));
                    for (int x = 1; x <= maxX; x++) out.add(new InstallSlot(new BlockPos(x * sign, -1, -1), Direction.UP));
                }
            }
        }
        return out;
    }

    private static boolean canPlaceModule(ServerLevel sl, Player player, MachineBlock mb, BlockPos origin, BlockState placed) {
        Direction facing = placed.getValue(FACING), mount = Machines.mount(placed);
        List<BlockPos> cells = new ArrayList<>();
        for (BlockPos l : mb.footprint(placed)) {
            BlockPos p = Machines.toWorld(origin, facing, mount, l.getX(), l.getY(), l.getZ());
            if (!sl.isInWorldBounds(p) || !sl.getBlockState(p).canBeReplaced()) return false;
            cells.add(p);
        }
        return ClaimGuard.mayPlace(sl, player, cells, origin);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!level.isClientSide && !newState.is(this)) {
            Map<Long, float[]> m = FLIGHT.get(level.dimension());
            if (m != null) m.remove(pos.asLong());
            ModWingBlockEntity.untrack(level.dimension(), pos);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.wmd." + kind.id).withStyle(ChatFormatting.GRAY));
        String useKey = kind.tail ? "tooltip.wmd.mod_tail.use"
                : kind.isSpine() ? "tooltip.wmd.mod_spine.use"
                : kind.isWing() ? "tooltip.wmd.mod_wing_swept.use"
                : kind.mirrorable ? "tooltip.wmd.mod_mirror.use"
                : "tooltip.wmd.mod_fairing.use";
        tip.add(Component.translatable(useKey).withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal(String.format("HP %d | Lift %.1f | Agil %.2fx | Drag %.2fx | RCS %.2fx", kind.maxHp, kind.liftMult, kind.agility, kind.drag, kind.rcs)).withStyle(ChatFormatting.AQUA));
        if (!SableBridge.loaded()) tip.add(Component.translatable("tooltip.wmd.needs_sable").withStyle(ChatFormatting.RED));
    }
}
