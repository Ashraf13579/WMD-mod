package com.ashraf.wmd;

import net.minecraft.core.BlockPos;

public final class ClientCcrp {

    private ClientCcrp() {}

    private static final long STALE_MS = 500L;
    private static CcrpPayload last;
    private static long at;

    static void receive(CcrpPayload p) { last = p; at = System.currentTimeMillis(); }

    static CcrpPayload current(BlockPos cockpit) {
        return last != null && last.cockpit().equals(cockpit) && System.currentTimeMillis() - at <= STALE_MS ? last : null;
    }
}
