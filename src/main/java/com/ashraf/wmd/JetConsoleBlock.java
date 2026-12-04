package com.ashraf.wmd;

import java.util.List;

import com.mojang.serialization.MapCodec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class JetConsoleBlock extends UnitBlock {

    public static final MapCodec<JetConsoleBlock> CODEC = simpleCodec(JetConsoleBlock::new);

    public JetConsoleBlock(Properties properties) { super(properties, 0, 1, 0, 1, 0, 0); }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new JetConsoleBlockEntity(pos, state); }

    @Override
    public void interact(Level level, BlockPos controller, Player player, BlockHitResult hit) { interact(level, controller, player); }

    @Override
    public void interact(Level level, BlockPos controller, Player player) {
        if (level.getBlockEntity(controller) instanceof JetConsoleBlockEntity be && gate(level, controller, player, be)) JetConsoleMenu.open(player, be);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.wmd.jet_console").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.wmd.jet_console.use").withStyle(ChatFormatting.GRAY));
    }
}
