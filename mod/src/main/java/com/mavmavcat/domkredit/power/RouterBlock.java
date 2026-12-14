package com.mavmavcat.domkredit.power;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.ModItems;
import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class RouterBlock extends BaseEntityBlock {
    public static final MapCodec<RouterBlock> CODEC = simpleCodec(RouterBlock::new);
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final Map<Direction, VoxelShape> SHAPE = Shapes.rotateHorizontal(
        Shapes.or(Block.box(4.0, 0.0, 5.0, 12.0, 2.0, 11.0), Block.box(4.5, 2.0, 9.5, 5.5, 8.0, 10.5), Block.box(10.5, 2.0, 9.5, 11.5, 8.0, 10.5))
    );
    static final Map<UUID, BlockPos> PENDING = new HashMap<>();

    public RouterBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RouterBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, ModBlocks.ROUTER_BE, RouterBlockEntity::serverTick);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE.get(state.getValue(FACING));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ModItems.CABLE)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof RouterBlockEntity be) {
            if (be.link() != null) {
                SocketBlock.message(player, "Роутер уже подключён кабелем к розетке. Shift+ПКМ пустой рукой — отключить.", false);
            } else {
                PENDING.put(player.getUUID(), pos.immutable());
                SocketBlock.message(player, "Кабель подключён к роутеру — теперь ПКМ кабелем по розетке (не дальше 4 блоков).", false);
            }
        }

        return InteractionResult.SUCCESS;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof RouterBlockEntity be) {
            BlockPos sock = freeSocketNear(level, pos);
            if (sock != null) {
                be.link(sock, false);
                level.playSound(null, sock, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.8F, 1.4F);
            }

            if (placer instanceof Player p) {
                SocketBlock.message(
                    p,
                    sock != null
                        ? "Роутер включён в розетку — шнур с блоком питания протянут к ней."
                        : "Рядом нет свободной розетки (до 4 блоков): роутер включится сам, как только она появится.",
                    sock == null
                );
            }
        }
    }

    static BlockPos freeSocketNear(Level level, BlockPos router) {
        int r = 4;
        BlockPos best = null;
        double bd = Double.MAX_VALUE;

        for (BlockPos p : BlockPos.betweenClosed(router.offset(-r, -r, -r), router.offset(r, r, r))) {
            BlockState s = level.getBlockState(p);
            if (s.is(ModBlocks.SOCKET) && !s.getValue(SocketBlock.CHARGER) && routerAt(level, p) == null) {
                double d = p.distSqr(router);
                if (d < bd) {
                    bd = d;
                    best = p.immutable();
                }
            }
        }

        return best;
    }

    static BlockPos routerAt(Level level, BlockPos socket) {
        int r = 4;

        for (BlockPos p : BlockPos.betweenClosed(socket.offset(-r, -r, -r), socket.offset(r, r, r))) {
            if (level.getBlockEntity(p) instanceof RouterBlockEntity be && socket.equals(be.link())) {
                return p.immutable();
            }
        }

        return null;
    }

    static String connect(Player player, Level level, BlockPos socket, ItemStack cable) {
        BlockPos router = PENDING.get(player.getUUID());
        if (router == null) {
            return null;
        }

        if (level.getBlockEntity(router) instanceof RouterBlockEntity be) {
            if (!RouterBlockEntity.inReach(router, socket)) {
                return "Кабель не дотянется: от роутера до розетки больше 4 блоков.";
            }

            if (level.getBlockState(socket).getValue(SocketBlock.CHARGER)) {
                return "Розетка занята зарядкой — выберите свободную розетку (или выньте зарядку: Shift+ПКМ).";
            }

            if (routerAt(level, socket) != null) {
                return "В эту розетку уже подключён роутер — выберите свободную.";
            }

            PENDING.remove(player.getUUID());
            cable.consume(1, player);
            be.link(socket, true);
            level.playSound(null, socket, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.8F, 1.4F);
            return "Роутер подключён к розетке кабелем.";
        } else {
            PENDING.remove(player.getUUID());
            return null;
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof RouterBlockEntity be) {
            BlockPos socket = be.link();
            if (socket != null && player.isSecondaryUseActive()) {
                boolean bought = be.boughtCable();
                be.unplug();
                if (bought && !player.getInventory().add(new ItemStack(ModItems.CABLE))) {
                    player.drop(new ItemStack(ModItems.CABLE), false);
                }

                SocketBlock.message(player, "Роутер выключен из розетки. ПКМ по нему — включить снова.", false);
            } else if (socket == null) {
                BlockPos sock = freeSocketNear(level, pos);
                if (sock != null) {
                    be.link(sock, false);
                    level.playSound(null, sock, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.8F, 1.4F);
                    SocketBlock.message(player, "Роутер включён в розетку — шнур протянут к ней.", false);
                } else {
                    SocketBlock.message(
                        player, "Рядом нет свободной розетки (до 4 блоков, без зарядки в ней). Поставьте роутер ближе или освободите розетку.", true
                    );
                }
            } else {
                PowerGrid.State pw = PowerGrid.at(sl, socket);
                if (pw == PowerGrid.State.ON) {
                    SocketBlock.message(player, "Wi-Fi «" + Network.wifiName(pos) + "» работает: быстрый интернет примерно на 24 блоков вокруг.", false);
                } else {
                    SocketBlock.message(player, "Роутер не работает: " + PowerGrid.why(pw, sl.getServer()), true);
                }
            }
        }

        return InteractionResult.SUCCESS;
    }
}
