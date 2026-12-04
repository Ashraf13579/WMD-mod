package com.ashraf.wmd;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record FarJetPayload(UUID ship, BlockPos cockpit, int frame, double x, double y, double z, float[] axes, float vx, float vy, float vz, String upgrades)
        implements CustomPacketPayload {

    public static final Type<FarJetPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "far_jet"));

    public static final StreamCodec<FriendlyByteBuf, FarJetPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUUID(p.ship()); buf.writeBlockPos(p.cockpit()); buf.writeByte(p.frame()); buf.writeDouble(p.x()); buf.writeDouble(p.y()); buf.writeDouble(p.z());
                for (int i = 0; i < 9; i++) buf.writeFloat(p.axes()[i]);
                buf.writeFloat(p.vx()); buf.writeFloat(p.vy()); buf.writeFloat(p.vz()); buf.writeUtf(p.upgrades(), 1024);
            },
            buf -> {
                UUID ship = buf.readUUID(); BlockPos cockpit = buf.readBlockPos(); int frame = buf.readByte();
                double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
                float[] a = new float[9];
                for (int i = 0; i < 9; i++) a[i] = buf.readFloat();
                return new FarJetPayload(ship, cockpit, frame, x, y, z, a, buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readUtf(1024));
            });

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
