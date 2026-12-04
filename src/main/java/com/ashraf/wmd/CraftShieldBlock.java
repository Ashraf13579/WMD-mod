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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

public class CraftShieldBlock extends UnitBlock {

    public static final MapCodec<CraftShieldBlock> CODEC = simpleCodec(CraftShieldBlock::new);

    public static final BooleanProperty NESTED = BooleanProperty.create("nested");

    public CraftShieldBlock(Properties properties) {
        super(properties, -1, 1, 0, 1, -1, 1);
        registerDefaultState(defaultBlockState().setValue(NESTED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(NESTED);
    }

    @Override
    protected List<BlockPos> footprint(BlockState state) {
        if (!state.hasProperty(NESTED) || !state.getValue(NESTED)) return footprint();
        return footprint().stream().filter(p -> p.getY() == 0).toList();
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape machineCollision(net.minecraft.world.level.BlockGetter level, BlockPos controller, BlockPos local, net.minecraft.core.Direction facing) {
        if (level != null && level.getBlockState(controller).hasProperty(NESTED) && level.getBlockState(controller).getValue(NESTED))
            return net.minecraft.world.phys.shapes.Shapes.empty();
        return super.machineCollision(level, controller, local, facing);
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new CraftShieldBlockEntity(pos, state); }

    @Override
    protected net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        return state.getValue(NESTED) ? net.minecraft.world.phys.shapes.Shapes.empty() : super.getCollisionShape(state, level, pos, context);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        ghostParts(level, pos, state);
    }

    void ghostParts(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide || !state.getValue(NESTED)) return;
        for (BlockPos l : footprint(state)) {
            BlockPos p = Machines.toWorld(pos, state.getValue(FACING), Machines.mount(state), l.getX(), l.getY(), l.getZ());
            BlockState part = level.getBlockState(p);
            if (!p.equals(pos) && part.is(Wmd.MACHINE_PART.get()) && !part.getValue(MachinePartBlock.GHOST)
                    && level.getBlockEntity(p) instanceof MachinePartBlockEntity be && pos.equals(be.getController()))
                level.setBlock(p, part.setValue(MachinePartBlock.GHOST, true), 3);
        }
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, IonBlocks.SHIELD_BE.get(), CraftShieldBlockEntity::clientTickShield)
                : createTickerHelper(type, IonBlocks.SHIELD_BE.get(), ProcessUnitBlockEntity::serverTick);
    }

    @Override
    public void interact(Level level, BlockPos controller, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(controller) instanceof CraftShieldBlockEntity be) {
            if (!gate(level, controller, player, be)) return;
            if (CopycatState.interact(level, player, hit.getBlockPos(), be)) return;
        }
        interact(level, controller, player);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.wmd.craft_shield", String.format("%,d", Balance.CSH_FE), Math.round(Balance.CSH_FLOOR * 100.0),
                Balance.CSH_COOLDOWN / 20).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.wmd.copycat_skin").withStyle(ChatFormatting.GRAY));
        if (!SableBridge.loaded()) tip.add(Component.translatable("tooltip.wmd.needs_sable").withStyle(ChatFormatting.RED));
    }
}
