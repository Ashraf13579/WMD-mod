package com.ashraf.wmd;

import java.util.List;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Wmd.MODID)
final class FarJets {

    private FarJets() {}

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!AirGate.on()) return;
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % Balance.JETFAR_TICKS != 0) return;
        double near = (double) Balance.JETFAR_NEAR * Balance.JETFAR_NEAR, far = (double) Balance.JETFAR_RANGE * Balance.JETFAR_RANGE;
        for (ServerLevel sl : server.getAllLevels()) {
            if (sl.players().isEmpty()) continue;
            List<FarJetPayload> jets = JetDamage.farPoses(sl);
            for (FarJetPayload p : jets)
                for (ServerPlayer sp : sl.players()) {
                    double d = sp.distanceToSqr(p.x(), p.y(), p.z());
                    if (d >= near && d <= far) PacketDistributor.sendToPlayer(sp, p);
                }
            FarCrafts.tick(sl, near, far);
        }
    }
}
