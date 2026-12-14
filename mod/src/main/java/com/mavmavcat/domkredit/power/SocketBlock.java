package com.mavmavcat.domkredit.power;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.ModItems;
import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class SocketBlock extends BaseEntityBlock {
    public static final MapCodec<SocketBlock> CODEC = simpleCodec(SocketBlock::new);
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty CHARGER = BooleanProperty.create("charger");
    public static final EnumProperty<SocketBlock.Device> DEVICE = EnumProperty.create("device", SocketBlock.Device.class);
    public static final EnumProperty<SocketBlock.Led> LED = EnumProperty.create("led", SocketBlock.Led.class);
    private static final Map<Direction, VoxelShape> PLATE = Shapes.rotateHorizontal(Block.box(5.0, 3.0, 15.0, 11.0, 9.0, 16.0));
    private static final Map<Direction, VoxelShape> WITH_PLUG = Shapes.rotateHorizontal(
        Shapes.or(Block.box(5.0, 3.0, 15.0, 11.0, 9.0, 16.0), Block.box(6.0, 4.0, 12.0, 10.0, 8.0, 15.0))
    );
    private static final Map<Direction, VoxelShape> WITH_PHONE = Shapes.rotateHorizontal(
        Shapes.or(Block.box(5.0, 3.0, 15.0, 11.0, 9.0, 16.0), Block.box(6.0, 4.0, 12.0, 10.0, 8.0, 15.0), Block.box(5.5, 0.0, 1.0, 10.5, 1.0, 11.0))
    );
    private static final Map<Direction, VoxelShape> WITH_BANK = Shapes.rotateHorizontal(
        Shapes.or(Block.box(5.0, 3.0, 15.0, 11.0, 9.0, 16.0), Block.box(6.0, 4.0, 12.0, 10.0, 8.0, 15.0), Block.box(5.0, 0.0, 2.0, 11.0, 2.0, 11.0))
    );

    public SocketBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(
            this.stateDefinition
                .any()
                .setValue(FACING, Direction.NORTH)
                .setValue(CHARGER, false)
                .setValue(DEVICE, SocketBlock.Device.NONE)
                .setValue(LED, SocketBlock.Led.OFF)
        );
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
        builder.add(FACING, CHARGER, DEVICE, LED);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SocketBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, ModBlocks.SOCKET_BE, SocketBlockEntity::serverTick);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        Direction f = state.getValue(FACING);
        if (!state.getValue(CHARGER)) {
            return PLATE.get(f);
        }

        return switch ((SocketBlock.Device)state.getValue(DEVICE)) {
            case PHONE -> (VoxelShape)WITH_PHONE.get(f);
            case BANK -> (VoxelShape)WITH_BANK.get(f);
            default -> (VoxelShape)WITH_PLUG.get(f);
        };
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty();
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
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction clicked = ctx.getClickedFace();
        if (clicked.getAxis().isHorizontal()) {
            BlockState s = this.defaultBlockState().setValue(FACING, clicked);
            if (s.canSurvive(ctx.getLevel(), ctx.getClickedPos())) {
                return s;
            }
        }

        for (Direction d : ctx.getNearestLookingDirections()) {
            if (d.getAxis().isHorizontal()) {
                BlockState s = this.defaultBlockState().setValue(FACING, d.getOpposite());
                if (s.canSurvive(ctx.getLevel(), ctx.getClickedPos())) {
                    return s;
                }
            }
        }

        return null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction back = state.getValue(FACING).getOpposite();
        BlockPos wall = pos.relative(back);
        return level.getBlockState(wall).isFaceSturdy(level, wall, state.getValue(FACING));
    }

    @Override
    protected BlockState updateShape(
        BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir, BlockPos nPos, BlockState nState, RandomSource random
    ) {
        return dir == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean charger = state.getValue(CHARGER);
        if (!stack.is(ModItems.CABLE)) {
            if (stack.is(ModItems.CHARGER)) {
                if (charger) {
                    message(player, "Зарядка уже вставлена в эту розетку.", false);
                    return InteractionResult.SUCCESS;
                }

                if (level instanceof ServerLevel && RouterBlock.routerAt(level, pos) != null) {
                    message(player, "В эту розетку подключён роутер — в одну розетку одно устройство. Выберите свободную розетку.", true);
                    return InteractionResult.SUCCESS;
                }

                if (level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof SocketBlockEntity be) {
                    stack.consume(1, player);
                    level.setBlock(pos, state.setValue(CHARGER, true), 3);
                    be.refresh();
                    level.playSound(null, pos, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.8F, 1.4F);
                    PowerGrid.State pw = PowerGrid.at(sl, pos);
                    message(
                        player,
                        "Зарядка вставлена в розетку. Кладите на неё телефон или повербанк (ПКМ ими)."
                            + (pw == PowerGrid.State.ON ? "" : " Но тока нет: " + PowerGrid.why(pw, sl.getServer())),
                        pw != PowerGrid.State.ON
                    );
                }

                return InteractionResult.SUCCESS;
            } else {
                if (!Battery.isPhone(stack) && !Battery.isBank(stack)) {
                    return InteractionResult.TRY_WITH_EMPTY_HAND;
                }

                if (!charger) {
                    message(player, "Сначала вставьте в розетку зарядку (ПКМ зарядкой). Она продаётся в «Для дома» → «Электроника».", true);
                    return InteractionResult.SUCCESS;
                }

                if (state.getValue(DEVICE) != SocketBlock.Device.NONE) {
                    message(player, "На этой зарядке уже что-то лежит.", true);
                    return InteractionResult.SUCCESS;
                }

                if (level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof SocketBlockEntity be) {
                    ItemStack put = stack.copyWithCount(1);
                    stack.shrink(1);
                    be.put(put);
                    level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 0.8F, 1.2F);
                    PowerGrid.State pw = PowerGrid.at(sl, pos);
                    String what = Battery.isPhone(put) ? "Телефон" : "Повербанк";
                    if (pw != PowerGrid.State.ON) {
                        message(player, what + " на зарядке, но тока нет: " + PowerGrid.why(pw, sl.getServer()), true);
                    } else if (Battery.get(put) >= Battery.cap(put)) {
                        message(player, what + " уже заряжен на 100%.", false);
                    } else {
                        message(
                            player,
                            what
                                + " на зарядке: "
                                + Battery.percent(put)
                                + "%, до 100% — примерно "
                                + Battery.eta(Battery.ticksToFull(put))
                                + (Battery.isPhone(put) ? ". ПКМ — пользоваться прямо на зарядке, Shift+ПКМ — забрать." : ". ПКМ — забрать."),
                            false
                        );
                    }
                }

                return InteractionResult.SUCCESS;
            }
        } else {
            if (level instanceof ServerLevel) {
                String r = RouterBlock.connect(player, level, pos, stack);
                message(
                    player, r != null ? r : "Сначала ПКМ кабелем по роутеру, потом по розетке (не дальше 4 блоков).", r != null && r.startsWith("Кабель не")
                );
            }

            return InteractionResult.SUCCESS;
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof SocketBlockEntity be) {
            ItemStack dev = be.device();
            if (Battery.isPhone(dev)) {
                if (player.isSecondaryUseActive()) {
                    take(sp, be);
                } else if (Battery.get(dev) < 1000) {
                    message(player, "Телефон ещё не включился: заряд " + Battery.percent(dev) + "%. Подождите немного.", true);
                } else {
                    PhonePower.openDocked(sp, pos);
                }

                return InteractionResult.SUCCESS;
            } else if (Battery.isBank(dev)) {
                take(sp, be);
                return InteractionResult.SUCCESS;
            } else if (state.getValue(CHARGER) && player.isSecondaryUseActive()) {
                level.setBlock(pos, state.setValue(CHARGER, false).setValue(LED, SocketBlock.Led.OFF), 3);
                giveOrDrop(sp, new ItemStack(ModItems.CHARGER));
                level.playSound(null, pos, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.8F, 0.9F);
                message(player, "Зарядку вынули из розетки.", false);
                return InteractionResult.SUCCESS;
            } else {
                PowerGrid.State pw = PowerGrid.at(sl, pos);
                message(
                    player,
                    pw == PowerGrid.State.ON
                        ? "Розетка: ток есть."
                            + (
                                state.getValue(CHARGER)
                                    ? " Кладите на зарядку телефон или повербанк; Shift+ПКМ — вынуть зарядку."
                                    : " Вставьте зарядку (ПКМ зарядкой), чтобы заряжать телефон и повербанк."
                            )
                        : "Розетка: тока нет. " + PowerGrid.why(pw, sl.getServer()),
                    pw != PowerGrid.State.ON
                );
                return InteractionResult.SUCCESS;
            }
        } else {
            return InteractionResult.SUCCESS;
        }
    }

    static void take(ServerPlayer p, SocketBlockEntity be) {
        ItemStack dev = be.takeDevice();
        if (!dev.isEmpty()) {
            String what = Battery.isPhone(dev) ? "Телефон" : "Повербанк";
            int pct = Battery.percent(dev);
            if (p.getMainHandItem().isEmpty()) {
                p.setItemInHand(InteractionHand.MAIN_HAND, dev);
            } else {
                giveOrDrop(p, dev);
            }

            p.level().playSound(null, be.getBlockPos(), SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 0.8F, 1.1F);
            message(p, what + " снят с зарядки: " + pct + "%.", false);
        }
    }

    private static void giveOrDrop(ServerPlayer p, ItemStack s) {
        if (!p.getInventory().add(s)) {
            p.drop(s, false);
        }
    }

    static void message(Player p, String text, boolean warn) {
        p.displayClientMessage(Component.literal(text).withStyle(warn ? ChatFormatting.RED : ChatFormatting.WHITE), true);
    }

    public enum Device implements StringRepresentable {
        NONE("none"),
        PHONE("phone"),
        BANK("bank");

        private final String name;

        Device(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }

    public enum Led implements StringRepresentable {
        OFF("off"),
        ON("on"),
        CHARGING("charging"),
        FULL("full");

        private final String name;

        Led(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }
}
