package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class StickerPayloads {

    private StickerPayloads() {}

    public record Upload(String name, byte[] png) implements CustomPacketPayload {
        public static final Type<Upload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "sticker_upload"));
        public static final StreamCodec<FriendlyByteBuf, Upload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUtf(p.name, StickerStore.MAX_NAME); buf.writeByteArray(p.png); },
                buf -> new Upload(buf.readUtf(StickerStore.MAX_NAME), buf.readByteArray(StickerStore.MAX_BYTES))
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

        public static void handle(Upload p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer sp) || !AirGate.on()) return;
                StickerStore store = StickerStore.get(sp.server);
                String id = store.put(sp.getUUID(), p.name, p.png);
                if (id == null) {
                    sp.displayClientMessage(Component.translatable("message.wmd.sticker.upload_failed"), true);
                    return;
                }
                StickerStore.Entry e = store.getEntry(id);
                if (e != null) PacketDistributor.sendToPlayer(sp, new Data(e.id(), e.png()));
                sendList(sp, id);
                sp.displayClientMessage(Component.translatable("message.wmd.sticker.uploaded", e != null ? e.name() : id), true);
            });
        }
    }

    public record Delete(String id) implements CustomPacketPayload {
        public static final Type<Delete> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "sticker_delete"));
        public static final StreamCodec<FriendlyByteBuf, Delete> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> buf.writeUtf(p.id, 32),
                buf -> new Delete(buf.readUtf(32))
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

        public static void handle(Delete p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer sp) || !AirGate.on()) return;
                StickerStore store = StickerStore.get(sp.server);
                if (store.delete(sp.getUUID(), sp.hasPermissions(2), p.id)) {
                    sendList(sp, "");
                }
            });
        }
    }

    public record Request(String id) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "sticker_req"));
        public static final StreamCodec<FriendlyByteBuf, Request> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> buf.writeUtf(p.id, 32),
                buf -> new Request(buf.readUtf(32))
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

        public static void handle(Request p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer sp) || !AirGate.on()) return;
                if (p.id.isEmpty()) {
                    sendList(sp, "");
                    return;
                }
                StickerStore.Entry e = StickerStore.get(sp.server).getEntry(p.id);
                if (e != null) PacketDistributor.sendToPlayer(sp, new Data(e.id(), e.png()));
            });
        }
    }

    public record Data(String id, byte[] png) implements CustomPacketPayload {
        public static final Type<Data> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "sticker_data"));
        public static final StreamCodec<FriendlyByteBuf, Data> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUtf(p.id, 32); buf.writeByteArray(p.png); },
                buf -> new Data(buf.readUtf(32), buf.readByteArray(StickerStore.MAX_BYTES))
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ListSync(List<StickerStore.Summary> items, String selectId) implements CustomPacketPayload {
        public static final Type<ListSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "sticker_list"));
        public static final StreamCodec<FriendlyByteBuf, ListSync> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.items.size());
                    for (StickerStore.Summary s : p.items) {
                        buf.writeUtf(s.id(), 32);
                        buf.writeUtf(s.name(), StickerStore.MAX_NAME);
                    }
                    buf.writeUtf(p.selectId, 32);
                },
                buf -> {
                    int n = Math.min(buf.readVarInt(), StickerStore.MAX_PER_PLAYER);
                    List<StickerStore.Summary> out = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) out.add(new StickerStore.Summary(buf.readUtf(32), buf.readUtf(StickerStore.MAX_NAME)));
                    return new ListSync(out, buf.readUtf(32));
                }
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Config(boolean offHand, String stickerId, int scale, int rot) implements CustomPacketPayload {
        public static final Type<Config> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "decal_config"));
        public static final StreamCodec<FriendlyByteBuf, Config> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeBoolean(p.offHand); buf.writeUtf(p.stickerId, 32); buf.writeByte(p.scale); buf.writeByte(p.rot); },
                buf -> new Config(buf.readBoolean(), buf.readUtf(32), buf.readByte() & 0xFF, buf.readByte() & 0xFF)
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

        public static void handle(Config p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer sp) || !AirGate.on()) return;
                InteractionHand hand = p.offHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                ItemStack stack = sp.getItemInHand(hand);
                if (!stack.is(AirBlocks.DECAL_APPLICATOR.get())) return;
                String id = p.stickerId;
                if (!StickerStore.isBuiltin(id) && StickerStore.get(sp.server).getEntry(id) == null) return;
                DecalApplicatorItem.setConfig(stack, id, Math.max(1, Math.min(4, p.scale)), p.rot & 3);
            });
        }
    }

    static void sendList(ServerPlayer sp, String selectId) {
        List<StickerStore.Summary> list = StickerStore.get(sp.server).listFor(sp.getUUID());
        PacketDistributor.sendToPlayer(sp, new ListSync(list, selectId == null ? "" : selectId));
    }
}
