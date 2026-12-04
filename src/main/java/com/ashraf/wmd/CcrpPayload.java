package com.ashraf.wmd;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CcrpPayload(BlockPos cockpit, double x, double y, double z, float along, float cross, float secs, float reach, String source) implements CustomPacketPayload {

    public static final Type<CcrpPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "ccrp"));

    public static final StreamCodec<FriendlyByteBuf, CcrpPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeBlockPos(p.cockpit()); buf.writeDouble(p.x()); buf.writeDouble(p.y()); buf.writeDouble(p.z()); buf.writeFloat(p.along()); buf.writeFloat(p.cross()); buf.writeFloat(p.secs()); buf.writeFloat(p.reach()); buf.writeUtf(p.source(), 8); },
            buf -> new CcrpPayload(buf.readBlockPos(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readUtf(8)));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
