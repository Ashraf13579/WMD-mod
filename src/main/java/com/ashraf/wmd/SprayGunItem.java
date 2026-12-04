package com.ashraf.wmd;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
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
import org.joml.Vector3f;

@EventBusSubscriber(modid = Wmd.MODID)
public class SprayGunItem extends Item {

    public static final int DEFAULT_CFG = (PaintState.ZONE_PRIMARY << 24) | 0x7D8894;
    private static final int FLOOD_MAX = 256;

    public SprayGunItem(Properties props) {
        super(props);
    }

    public static int getZone(ItemStack stack) {
        int cfg = stack.getOrDefault(WmdComponents.SPRAY_CONFIG.get(), DEFAULT_CFG);
        int z = (cfg >>> 24) & 3;
        return z;
    }

    public static int getColor(ItemStack stack) {
        int cfg = stack.getOrDefault(WmdComponents.SPRAY_CONFIG.get(), DEFAULT_CFG);
        return cfg & 0xFFFFFF;
    }

    public static void setConfig(ItemStack stack, int zone, int rgb) {
        int z = Math.max(0, Math.min(3, zone));
        stack.set(WmdComponents.SPRAY_CONFIG.get(), (z << 24) | (rgb & 0xFFFFFF));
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
        int zone = getZone(stack);
        int rgb = getColor(stack);
        String zKey = switch (zone) {
            case PaintState.ZONE_ACCENT -> "gui.wmd.spray.zone.accent";
            case PaintState.ZONE_TRIM -> "gui.wmd.spray.zone.trim";
            case PaintState.ZONE_ALL -> "gui.wmd.spray.zone.all";
            default -> "gui.wmd.spray.zone.primary";
        };
        String colStr = rgb == 0 ? Component.translatable("gui.wmd.spray.strip").getString()
                : String.format("#%06X", rgb);
        tip.add(Component.translatable("tooltip.wmd.spray_gun.state", Component.translatable(zKey), colStr)
                .withStyle(ChatFormatting.AQUA));
        tip.add(Component.translatable("tooltip.wmd.spray_gun.use").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.wmd.spray_gun.flood").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.wmd.spray_gun.pick").withStyle(ChatFormatting.GRAY));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!AirGate.on()) return;
        ItemStack held = event.getItemStack();
        if (!held.is(AirBlocks.SPRAY_GUN.get())) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        PaintState.Target t = PaintState.resolve(level, pos);
        if (t == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (level.isClientSide || !(level instanceof ServerLevel sl)) return;
        t = onePieceJet(sl, pos, t);
        Player player = event.getEntity();
        if (!PaintState.canPaint(sl, player, t)) {
            player.displayClientMessage(Component.translatable("message.wmd.spray.denied").withStyle(ChatFormatting.RED), true);
            return;
        }
        int zone = getZone(held);
        int rgb = getColor(held);
        if (player.isShiftKeyDown()) {
            int n = PaintState.floodPaint(sl, pos, player, zone, rgb, FLOOD_MAX);
            if (n > 0) {
                playSprayFx(sl, pos, rgb);
                player.displayClientMessage(Component.translatable(
                        rgb == 0 ? "message.wmd.spray.flood_strip" : "message.wmd.spray.flood", n), true);
            } else {
                player.displayClientMessage(Component.translatable("message.wmd.spray.unchanged"), true);
            }
        } else {
            if (t.host().paint().setZone(zone, rgb)) {
                t.host().paintChanged();
                playSprayFx(sl, pos, rgb);
                player.displayClientMessage(Component.translatable(
                        rgb == 0 ? "message.wmd.spray.stripped" : "message.wmd.spray.painted"), true);
            } else {
                player.displayClientMessage(Component.translatable("message.wmd.spray.unchanged"), true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!AirGate.on()) return;
        ItemStack held = event.getItemStack();
        if (!held.is(AirBlocks.SPRAY_GUN.get())) return;
        Level level = event.getLevel();
        PaintState.Target t = PaintState.resolve(level, event.getPos());
        if (t == null) return;
        event.setCanceled(true);
        if (level.isClientSide || !(level instanceof ServerLevel sl)) return;
        t = onePieceJet(sl, event.getPos(), t);
        int zone = getZone(held);
        int sampleZone = zone == PaintState.ZONE_ALL ? PaintState.ZONE_PRIMARY : zone;
        int rgb = t.host().paint().serverZone(sampleZone);
        setConfig(held, zone, rgb);
        level.playSound(null, event.getPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5F, 1.5F);
        String colStr = rgb == 0 ? Component.translatable("gui.wmd.spray.strip").getString()
                : String.format("#%06X", rgb);
        event.getEntity().displayClientMessage(Component.translatable("message.wmd.spray.picked", colStr), true);
    }

    private static PaintState.Target onePieceJet(ServerLevel sl, BlockPos pos, PaintState.Target t) {
        BlockPos cockpit = JetDamage.frameCockpitAt(sl, pos);
        PaintState.Target c = cockpit == null ? null : PaintState.resolve(sl, cockpit);
        return c != null ? c : t;
    }

    private static void playSprayFx(ServerLevel sl, BlockPos pos, int rgb) {
        sl.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.25F, 1.85F);
        float r = rgb == 0 ? 0.75F : ((rgb >> 16) & 255) / 255.0F;
        float g = rgb == 0 ? 0.80F : ((rgb >> 8) & 255) / 255.0F;
        float b = rgb == 0 ? 0.85F : (rgb & 255) / 255.0F;
        sl.sendParticles(new DustParticleOptions(new Vector3f(r, g, b), 0.9F),
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.35, 0.35, 0.35, 0.02);
    }

    private static final class ClientOpen {
        static void open(InteractionHand hand) {
            SprayGunScreen.open(hand);
        }
    }
}
