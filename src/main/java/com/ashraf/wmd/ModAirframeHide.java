package com.ashraf.wmd;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.world.level.block.entity.BlockEntity;

final class ModAirframeHide {

    private ModAirframeHide() {}

    private static final int HOLD_TICKS = 20;
    private static final Map<Long, long[]> CACHE = Statics.client(new HashMap<>());

    static boolean hidden(BlockEntity be) {
        if (!(be instanceof JetEngineBlockEntity || be instanceof WeaponsBayBlockEntity) && JetFrames.covers(be)) return true;
        if (!(be instanceof AirBrakeBlockEntity || be instanceof DragChuteBlockEntity || be instanceof CountermeasureDispenserBlockEntity || be instanceof PowerCoreBlockEntity || be instanceof NoseRadarBlockEntity || be instanceof LiftFanBlockEntity
                || be instanceof ActiveCloakBlockEntity || be instanceof CraftShieldBlockEntity || be instanceof InternalCannonBlockEntity
                || be.getBlockState().getBlock() instanceof FuelTankBlock tank && !tank.drop()) || be.getLevel() == null) return false;
        if (be instanceof DragChuteBlockEntity chute && chute.chuteState() == DragChuteBlockEntity.OUT) return false;
        long now = be.getLevel().getGameTime(), key = be.getBlockPos().asLong();
        long[] c = CACHE.get(key);
        if (c == null || now - c[0] >= HOLD_TICKS || now < c[0]) {
            if (CACHE.size() > 256) CACHE.clear();
            c = new long[] { now, ModWingBlock.drawnByAirframe(be.getLevel(), be.getBlockPos(), be.getBlockState().getBlock()) ? 1 : 0 };
            CACHE.put(key, c);
        }
        return c[1] == 1;
    }
}
