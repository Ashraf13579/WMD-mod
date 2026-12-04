package com.ashraf.wmd;

import java.util.UUID;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record FarCraftPayload(UUID ship, double x, double y, double z, float[] axes, float vx, float vy, float vz, int[] boxes)
        implements CustomPacketPayload {

    public static final Type<FarCraftPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "far_craft"));

    public static final StreamCodec<FriendlyByteBuf, FarCraftPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUUID(p.ship());
                buf.writeDouble(p.x()); buf.writeDouble(p.y()); buf.writeDouble(p.z());
                for (int i = 0; i < 9; i++) buf.writeFloat(p.axes()[i]);
                buf.writeFloat(p.vx()); buf.writeFloat(p.vy()); buf.writeFloat(p.vz());
                int[] b = p.boxes();
                int n = Math.min(b.length, 96 * 7);
                buf.writeVarInt(n);
                for (int i = 0; i < n; i++) buf.writeVarInt(b[i]);
            },
            buf -> {
                UUID ship = buf.readUUID();
                double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
                float[] a = new float[9];
                for (int i = 0; i < 9; i++) a[i] = buf.readFloat();
                float vx = buf.readFloat(), vy = buf.readFloat(), vz = buf.readFloat();
                int n = Math.min(buf.readVarInt(), 96 * 7);
                int[] b = new int[n];
                for (int i = 0; i < n; i++) b[i] = buf.readVarInt();
                return new FarCraftPayload(ship, x, y, z, a, vx, vy, vz, b);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
