package com.ashraf.wmd;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SprayGunPayload(boolean offHand, int zone, int rgb) implements CustomPacketPayload {

    public static final Type<SprayGunPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wmd.MODID, "spray_gun"));

    public static final StreamCodec<FriendlyByteBuf, SprayGunPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeBoolean(p.offHand); buf.writeByte(p.zone); buf.writeInt(p.rgb); },
            buf -> new SprayGunPayload(buf.readBoolean(), buf.readByte() & 0xFF, buf.readInt() & 0xFFFFFF)
    );

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(SprayGunPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp) || !AirGate.on()) return;
            InteractionHand hand = p.offHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            ItemStack stack = sp.getItemInHand(hand);
            if (!stack.is(AirBlocks.SPRAY_GUN.get())) return;
            int z = Math.max(0, Math.min(3, p.zone));
            SprayGunItem.setConfig(stack, z, p.rgb & 0xFFFFFF);
        });
    }
}
