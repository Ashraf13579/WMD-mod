package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AwacsContactsPayload(UUID aircraft, List<Contact> contacts) implements CustomPacketPayload {

    public static final int MAX = 16;

    public record Contact(String name, float x, float y, float z, float dist) {}

    public static final Type<AwacsContactsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "awacs_contacts"));

    public static final StreamCodec<FriendlyByteBuf, AwacsContactsPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUUID(p.aircraft);
                int n = Math.min(MAX, p.contacts.size());
                buf.writeVarInt(n);
                for (int i = 0; i < n; i++) {
                    Contact c = p.contacts.get(i);
                    buf.writeUtf(c.name(), 32);
                    buf.writeFloat(c.x()); buf.writeFloat(c.y()); buf.writeFloat(c.z());
                    buf.writeFloat(c.dist());
                }
            },
            buf -> {
                UUID id = buf.readUUID();
                int n = Math.min(MAX, buf.readVarInt());
                List<Contact> l = new ArrayList<>(n);
                for (int i = 0; i < n; i++) l.add(new Contact(buf.readUtf(32), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
                return new AwacsContactsPayload(id, List.copyOf(l));
            });

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(AwacsContactsPayload p, IPayloadContext ctx) { ctx.enqueueWork(() -> ClientAwacs.onReceive(p)); }
}
