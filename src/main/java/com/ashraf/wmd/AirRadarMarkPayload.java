package com.ashraf.wmd;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AirRadarMarkPayload(BlockPos pos, UUID ship, int mode) implements CustomPacketPayload {

    public static final Type<AirRadarMarkPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "air_radar_mark"));

    public static final StreamCodec<FriendlyByteBuf, AirRadarMarkPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, AirRadarMarkPayload::pos,
            UUIDUtil.STREAM_CODEC, AirRadarMarkPayload::ship,
            ByteBufCodecs.VAR_INT, AirRadarMarkPayload::mode,
            AirRadarMarkPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(AirRadarMarkPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (p.mode() < 0 || p.mode() > 2) return;
            if (context.player().containerMenu instanceof MachineMenu menu && menu.machine() instanceof AirSearchRadarBlockEntity r && r.getBlockPos().equals(p.pos())
                    && Access.mayUse(r, context.player())) r.setMark(p.ship(), p.mode());
        });
    }
}
