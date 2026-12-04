package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class IntelPayloads {

    private IntelPayloads() {}

    private static final Map<UUID, int[]> LAST = Statics.server(new HashMap<>());

    public record Ask(BlockPos from) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "intel_ask"));
        public static final StreamCodec<FriendlyByteBuf, Ask> STREAM_CODEC = StreamCodec.of((buf, p) -> buf.writeBlockPos(p.from()), buf -> new Ask(buf.readBlockPos()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Rows(List<PhotoIntel.Row> rows) implements CustomPacketPayload {
        public static final Type<Rows> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "intel_rows"));
        public static final StreamCodec<FriendlyByteBuf, Rows> STREAM_CODEC = StreamCodec.of(IntelPayloads::write, IntelPayloads::read);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private static void write(FriendlyByteBuf buf, Rows p) {
        int n = Math.min(p.rows().size(), Balance.PHOTO_LIST_MAX);
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            PhotoIntel.Row r = p.rows().get(i);
            buf.writeUtf(r.dim(), 128); buf.writeBlockPos(r.pos()); buf.writeUtf(r.block(), 128); buf.writeUtf(r.owner(), 64);
            buf.writeBoolean(r.decoy()); buf.writeByte(r.status()); buf.writeVarInt(Math.max(0, r.ageSec())); buf.writeVarInt(Math.max(0, r.leftSec()));
            buf.writeInt(r.fe()); buf.writeInt(r.feMax());
        }
    }

    private static Rows read(FriendlyByteBuf buf) {
        int n = Math.min(buf.readVarInt(), Balance.PHOTO_LIST_MAX);
        List<PhotoIntel.Row> l = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
            l.add(new PhotoIntel.Row(buf.readUtf(128), buf.readBlockPos(), buf.readUtf(128), buf.readUtf(64), buf.readBoolean(), buf.readByte(),
                    buf.readVarInt(), buf.readVarInt(), buf.readInt(), buf.readInt()));
        return new Rows(l);
    }

    public static void handleAsk(Ask p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (AirframeRecords.tooSoon(LAST, sp, 0, Balance.PHOTO_ASK_GAP)) return;
            BlockPos f = p.from();
            boolean near = f != null && f.distToCenterSqr(sp.position()) < 64.0 * 64.0;
            double fx = near ? f.getX() + 0.5 : sp.getX(), fz = near ? f.getZ() + 0.5 : sp.getZ();
            PacketDistributor.sendToPlayer(sp, new Rows(PhotoIntel.rows(sp.server, sp.getUUID(), fx, fz)));
        });
    }

    public static void handleRows(Rows p, IPayloadContext context) { context.enqueueWork(() -> Client.received(p.rows())); }

    public static final class Client {
        private Client() {}
        static final List<PhotoIntel.Row> ROWS = Statics.client(new ArrayList<>());
        static int version;

        static void received(List<PhotoIntel.Row> rows) { ROWS.clear(); ROWS.addAll(rows); version++; }
    }
}
