package com.ashraf.wmd;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

final class ModFit {

    private ModFit() {}

    private static final int HOLD_TICKS = 20;
    private static final Map<Long, long[]> CACHE = Statics.client(new HashMap<>());

    static int of(BlockEntity be, MeshModel mesh) {
        Block b = be.getBlockState().getBlock();
        if (!(b instanceof LandingGearBlock || b instanceof TailhookBlock || b instanceof AirStationBlock || b instanceof GunPodBlock || b instanceof RocketPodBlock
                || b instanceof JammerPodBlock || b instanceof TargetingPodBlock || b instanceof DroguePodBlock || b instanceof RefuelProbeBlock || b instanceof FuelTankBlock) || be.getLevel() == null) return -1;
        if (mesh == null || !(mesh.has("fit") || mesh.has("fit_wing") || mesh.has("fit_nose"))) return -1;

        AirframeType ft = JetFrames.frameTypeAbove(be);
        if (b instanceof DroguePodBlock && (ft == AirframeType.B2 || ft == AirframeType.F117)) return ModWingBlock.FIT_NONE;
        if (b instanceof AirStationBlock && ft == AirframeType.A10 && !JetFrames.underSkin(be)) return ModWingBlock.FIT_NONE;
        long now = be.getLevel().getGameTime(), key = be.getBlockPos().asLong();
        long[] c = CACHE.get(key);
        if (c == null || now - c[0] >= HOLD_TICKS || now < c[0]) {
            if (CACHE.size() > 256) CACHE.clear();
            c = new long[] { now, ModWingBlock.fittedModule(be.getLevel(), be.getBlockPos(), be.getBlockState()) };
            CACHE.put(key, c);
        }

        if (c[1] == ModWingBlock.FIT_NONE && JetFrames.underSkin(be)) return ModWingBlock.FIT_WING;
        return (int) c[1];
    }

    static boolean hides(int fit, String bone) {
        if (fit < 0) return false;
        if (bone.startsWith("fit")) {
            if (fit == ModWingBlock.FIT_NONE) return true;
            if (bone.startsWith("fit_nose")) return fit != ModWingBlock.FIT_NOSE && fit != ModWingBlock.FIT_PROBE;
            return bone.startsWith("fit_wing") && fit != ModWingBlock.FIT_WING;
        }
        if (fit == ModWingBlock.FIT_NONE) return false;
        if (bone.equals("housing") || bone.equals("well")) return true;
        if (fit == ModWingBlock.FIT_PROBE && (bone.equals("base") || bone.equals("probe"))) return true;
        return fit == ModWingBlock.FIT_TAIL && (bone.equals("base") || bone.equals("arm") || bone.equals("ext"));
    }
}
