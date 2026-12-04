package com.ashraf.wmd;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record CcrpSetPayload(BlockPos cockpit, boolean on, int gap, boolean target, int x, int z) implements CustomPacketPayload {

    public static final Type<CcrpSetPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "ccrp_set"));

    public static final StreamCodec<FriendlyByteBuf, CcrpSetPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeBlockPos(p.cockpit()); buf.writeBoolean(p.on()); buf.writeByte(p.gap()); buf.writeBoolean(p.target()); buf.writeInt(p.x()); buf.writeInt(p.z()); },
            buf -> new CcrpSetPayload(buf.readBlockPos(), buf.readBoolean(), buf.readByte(), buf.readBoolean(), buf.readInt(), buf.readInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(CcrpSetPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (AirGate.on() && ctx.player() instanceof ServerPlayer sp && sp.serverLevel().isLoaded(p.cockpit())
                    && sp.serverLevel().getBlockEntity(p.cockpit()) instanceof JetCockpitBlockEntity c)
                c.setCcrp(sp, p.on(), p.gap(), p.target(), p.x(), p.z());
        });
    }
}
