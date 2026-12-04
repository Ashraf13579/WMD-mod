package com.ashraf.wmd;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = Wmd.MODID)
public class DecalApplicatorItem extends Item {

    public static final String DEFAULT_CFG = "builtin:star|1|0";

    public DecalApplicatorItem(Properties props) {
        super(props);
    }

    public static String getStickerId(ItemStack stack) {
        String[] parts = stack.getOrDefault(WmdComponents.DECAL_CONFIG.get(), DEFAULT_CFG).split("\\|");
        return parts.length >= 1 && !parts[0].isEmpty() ? parts[0] : "builtin:star";
    }

    public static int getScale(ItemStack stack) {
        String[] parts = stack.getOrDefault(WmdComponents.DECAL_CONFIG.get(), DEFAULT_CFG).split("\\|");
        if (parts.length >= 2) {
            try { return Math.max(1, Math.min(4, Integer.parseInt(parts[1]))); } catch (NumberFormatException ignored) {}
        }
        return 1;
    }

    public static int getRot(ItemStack stack) {
        String[] parts = stack.getOrDefault(WmdComponents.DECAL_CONFIG.get(), DEFAULT_CFG).split("\\|");
        if (parts.length >= 3) {
            try { return Integer.parseInt(parts[2]) & 3; } catch (NumberFormatException ignored) {}
        }
        return 0;
    }

    public static void setConfig(ItemStack stack, String id, int scale, int rot) {
        String safe = (id == null || id.isEmpty()) ? "builtin:star" : id;
        stack.set(WmdComponents.DECAL_CONFIG.get(), safe + "|" + Math.max(1, Math.min(4, scale)) + "|" + (rot & 3));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            ClientOpen.open(hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        String id = getStickerId(stack);
        String label = id.startsWith("builtin:") ? id.substring("builtin:".length()) : "#" + id.substring(0, Math.min(6, id.length()));
        tip.add(Component.translatable("tooltip.wmd.decal.state", label, getScale(stack), getRot(stack) * 90)
                .withStyle(ChatFormatting.AQUA));
        tip.add(Component.translatable("tooltip.wmd.decal.use").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.wmd.decal.clear").withStyle(ChatFormatting.GRAY));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!AirGate.on()) return;
        ItemStack held = event.getItemStack();
        if (!held.is(AirBlocks.DECAL_APPLICATOR.get())) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        PaintState.Target t = PaintState.resolve(level, pos);
        if (t == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (level.isClientSide || !(level instanceof ServerLevel sl)) return;
        Player player = event.getEntity();
        if (!PaintState.canPaint(sl, player, t)) {
            player.displayClientMessage(Component.translatable("message.wmd.spray.denied").withStyle(ChatFormatting.RED), true);
            return;
        }
        Direction face = event.getFace();
        if (face == null) face = Direction.UP;
        BlockPos jet = JetDamage.frameCockpitAt(sl, pos);
        if (jet != null) { jetSticker(sl, event, player, held, pos, face, jet); return; }
        if (player.isShiftKeyDown()) {
            if (t.host().paint().clearDecal(face)) {
                t.host().paintChanged();
                sl.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.6F, 1.2F);
                player.displayClientMessage(Component.translatable("message.wmd.decal.cleared"), true);
            } else {
                player.displayClientMessage(Component.translatable("message.wmd.decal.none"), true);
            }
        } else {
            String sid = getStickerId(held);
            if (!StickerStore.isBuiltin(sid) && StickerStore.get(sl.getServer()).getEntry(sid) == null) {
                player.displayClientMessage(Component.translatable("message.wmd.decal.missing").withStyle(ChatFormatting.RED), true);
                return;
            }
            if (t.host().paint().setDecal(face, sid, getRot(held), getScale(held))) {
                t.host().paintChanged();
                sl.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.6F, 1.3F);
                player.displayClientMessage(Component.translatable("message.wmd.decal.applied"), true);
            } else {
                player.displayClientMessage(Component.translatable("message.wmd.spray.unchanged"), true);
            }
        }
    }

    private static void jetSticker(ServerLevel sl, PlayerInteractEvent.RightClickBlock event, Player player, ItemStack held, BlockPos pos, Direction face, BlockPos cockpit) {
        PaintState.Target t = PaintState.resolve(sl, cockpit);
        if (t == null) return;
        if (!PaintState.canPaint(sl, player, t)) {
            player.displayClientMessage(Component.translatable("message.wmd.spray.denied").withStyle(ChatFormatting.RED), true);
            return;
        }
        net.minecraft.world.phys.Vec3 hit = event.getHitVec().getLocation();
        java.util.UUID ship = SableBridge.shipIdAt(sl, pos);
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        if (ship != null) {
            if (hit.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > 4.0) {
                net.minecraft.world.phys.Vec3 h = SableBridge.toShip(sl, ship, hit);
                if (h != null) hit = h;
            }
            net.minecraft.world.phys.Vec3 e = SableBridge.toShip(sl, ship, eye);
            if (e != null) eye = e;
        }
        net.minecraft.world.phys.Vec3 sight = hit.subtract(eye);
        double len = sight.length();
        if (!(len > 1.0E-3) || len > 16.0) sight = new net.minecraft.world.phys.Vec3(-face.getStepX(), -face.getStepY(), -face.getStepZ());
        else sight = sight.scale(1.0 / len);
        double back = Math.max(0.2, Math.min(3.0, len - 0.05));
        net.minecraft.world.phys.Vec3 p = hit.subtract(cockpit.getX(), cockpit.getY(), cockpit.getZ());
        net.minecraft.world.phys.Vec3 o = p.subtract(sight.scale(back));
        boolean changed;
        if (player.isShiftKeyDown()) {
            changed = t.host().paint().clearJetDecal((float) p.x, (float) p.y, (float) p.z);
            if (changed) sl.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.6F, 1.2F);
            player.displayClientMessage(Component.translatable(changed ? "message.wmd.decal.cleared" : "message.wmd.decal.none"), true);
        } else {
            String sid = getStickerId(held);
            if (!StickerStore.isBuiltin(sid) && StickerStore.get(sl.getServer()).getEntry(sid) == null) {
                player.displayClientMessage(Component.translatable("message.wmd.decal.missing").withStyle(ChatFormatting.RED), true);
                return;
            }
            changed = t.host().paint().setJetDecal(face, (float) p.x, (float) p.y, (float) p.z, (float) o.x, (float) o.y, (float) o.z, sid, getRot(held), getScale(held));
            if (changed) sl.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.6F, 1.3F);
            player.displayClientMessage(Component.translatable(changed ? "message.wmd.decal.applied" : "message.wmd.spray.unchanged"), true);
        }
        if (changed) t.host().paintChanged();
    }

    private static final class ClientOpen {
        static void open(InteractionHand hand) {
            StickerScreen.open(hand);
        }
    }
}
