package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.Furniture;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Реновация домов, купленных в Штайнбурге до 1.27: в них были дыры у лестниц и пустые комнаты. Дом перестраивается один раз,
 * когда в нём никого нет. Содержимое шкафов и сундуков и всё, что хозяин поставил сам, складывается в бочки у входа.
 * Ниже пола ничего не трогаем: погреб хозяина остаётся как был.
 */
final class CityRenovation {
    /** Сколько бочек помещается у входа: 4 в высоту. */
    private static final int PILE = 4;

    private CityRenovation() {
    }

    static boolean needs(Country co, CityPlan.Parcel p) {
        boolean type = p.type() == CityPlan.Type.TOWNHOUSE || p.type() == CityPlan.Type.VILLA || p.type() == CityPlan.Type.RIVER;
        return type && p.id() >= CityPlan.RIVER_ID && p.id() < 10000 && !co.renovated.contains(p.id());
    }

    /** Когда последний раз просили выйти. */
    private static long asked = Long.MIN_VALUE;

    /** Дом p сейчас можно переделать? Если внутри кто-то есть — просим выйти. true — реновация сделана или не нужна. */
    static boolean tick(MinecraftServer server, ServerLevel level, CityLife.Frame f, CityPlan.Parcel p, UUID owner) {
        Country co = Country.get(server);
        if (!needs(co, p)) {
            return true;
        }

        AABB box = box(f, p, 0.0);
        ServerPlayer op = server.getPlayerList().getPlayer(owner);
        for (ServerPlayer pl : level.players()) {
            if (box.inflate(1.5).contains(pl.position())) {
                long now = server.getTickCount();
                if (asked == Long.MIN_VALUE || now < asked || now - asked >= 1200L) {
                    asked = now;
                    say(pl, "Бригада приехала переделать дом: новые лестницы без дыр, мебель и проводка — бесплатно. Выйдите на улицу на минутку, "
                        + "вещи из шкафов и всё, что вы ставили сами, сложим в бочки у входа.");
                }

                return false;
            }
        }

        int kinds = rebuild(level, f, p);
        co.renovated.add(p.id());
        co.powered.remove(p.id());
        co.powered.remove(-1 - p.id());
        co.setDirty();
        if (op != null) {
            say(op, CityPlan.title(p) + " как новенький: лестницы без дыр, комнаты с мебелью, свет с выключателями."
                + (kinds > 0 ? " Ваши вещи (" + kinds + " стопок) — в бочках «Ваши вещи» у входа." : "") + " Кровать новая — прилягте, чтобы просыпаться дома.");
        }

        return true;
    }

    private static void say(ServerPlayer p, String text) {
        com.mavmavcat.domkredit.ModChat.send(p, Country.tag("Штайнбау", text));
    }

    private static AABB box(CityLife.Frame f, CityPlan.Parcel p, double low) {
        Vec3 u = f.world(p.a0(), p.w0(), low);
        Vec3 v = f.world(p.a1() + 1.0, p.w1() + 1.0, 40.0);
        return new AABB(u, v);
    }

    /** Перестраивает дом; возвращает, сколько стопок вещей сложено в бочки. */
    static int rebuild(ServerLevel level, CityLife.Frame f, CityPlan.Parcel p) {
        Blueprint old = CityArchOld.of(CityBuilder.PLAN, p);
        List<ItemStack> things = new ArrayList<>();
        ItemStack tool = new ItemStack(Items.NETHERITE_PICKAXE);
        tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        MutableBlockPos pos = new MutableBlockPos();
        int ground = f.g() - 1;
        int top = 52;
        // 1. что в доме — хозяйское
        for (int a = p.a0(); a <= p.a1(); a++) {
            for (int w = p.w0(); w <= p.w1(); w++) {
                Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                for (int y = 0; y <= top; y++) {
                    pos.set((int)Math.floor(v.x), ground + y, (int)Math.floor(v.z));
                    BlockState cur = level.getBlockState(pos);
                    if (cur.isAir()) {
                        continue;
                    }

                    BlockEntity be = level.getBlockEntity(pos);
                    if (be instanceof Container c) {
                        for (int i = 0; i < c.getContainerSize(); i++) {
                            add(things, c.removeItemNoUpdate(i));
                        }
                    }

                    int u = p.u(a, w);
                    int t = p.t(a, w);
                    Block was = old.has(u, y, t) ? old.get(u, y, t).getBlock() : Blocks.AIR;
                    if (cur.getBlock() != was && y > 0 && !cur.is(ModBlocks.SOCKET) && !cur.is(net.minecraft.tags.BlockTags.ALL_SIGNS)) {
                        Block.getDrops(cur, level, pos.immutable(), be, null, tool).forEach(s -> add(things, s));
                    }
                }
            }
        }

        AABB box = box(f, p, -1.0);
        for (HangingEntity h : level.getEntitiesOfClass(HangingEntity.class, box)) {
            if (h instanceof ItemFrame fr) {
                add(things, fr.getItem().copy());
                add(things, new ItemStack(Items.ITEM_FRAME));
            } else if (h instanceof Painting) {
                add(things, new ItemStack(Items.PAINTING));
            }

            h.discard();
        }

        // 2. новый дом
        Direction along = RailStations.cardinal(f.fx(), f.fz());
        Direction right = RailStations.cardinal(-f.fz(), f.fx());
        List<Runnable> later = new ArrayList<>();
        List<BlockPos> furniture = new ArrayList<>();
        for (int a = p.a0(); a <= p.a1(); a++) {
            for (int w = p.w0(); w <= p.w1(); w++) {
                Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                int x = (int)Math.floor(v.x);
                int z = (int)Math.floor(v.z);
                BlockState[] col = CityBuilder.house(level, x, z, a, w, f.g(), p, along, right, later);
                for (int y = 0; y < col.length; y++) {
                    pos.set(x, ground + y, z);
                    BlockState cur = level.getBlockState(pos);
                    if (cur != col[y]) {
                        level.setBlock(pos, col[y], 18 | Block.UPDATE_SKIP_ON_PLACE);
                    }

                    if (Furniture.isFurniture(col[y])) {
                        furniture.add(pos.immutable());
                    }
                }
            }
        }

        later.forEach(Runnable::run);
        furniture.forEach(q -> CityBuilder.connect(level, q));
        // 3. что высыпалось само (телефон из розетки, роутер)
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box, Entity::isAlive)) {
            add(things, e.getItem().copy());
            e.discard();
        }

        store(level, f, p, things);
        return things.size();
    }

    /** Проверка: старый дом с вещами хозяина → реновация → всё ли на месте. */
    static List<String> test(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        ServerLevel level = server.overworld();
        CityLife.Frame f = CityLife.frame();
        Direction along = RailStations.cardinal(f.fx(), f.fz());
        Direction right = RailStations.cardinal(-f.fz(), f.fx());
        Country co = Country.get(server);
        for (int id : new int[]{CityPlan.RIVER_ID, 9110, 9120}) {
            CityPlan.Parcel p = CityBuilder.PLAN.byId(id);
            co.owners.put(id, new UUID(7L, id));
            CityBuilder.testDrawing = CityArchOld.of(CityBuilder.PLAN, p);
            for (int a = p.a0(); a <= p.a1(); a++) {
                for (int w = p.w0(); w <= p.w1(); w++) {
                    Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                    int x = (int)Math.floor(v.x);
                    int z = (int)Math.floor(v.z);
                    BlockState[] col = CityBuilder.house(level, x, z, a, w, f.g(), p, along, right, new ArrayList<>());
                    for (int y = 0; y < col.length; y++) {
                        level.setBlock(new BlockPos(x, f.g() - 1 + y, z), col[y], 18 | Block.UPDATE_SKIP_ON_PLACE);
                    }
                }
            }

            CityBuilder.testDrawing = null;
            // вещи хозяина: сундук на крыше, шкаф, верстак и телефон в розетке
            double[] aw = p.aw(3, 6);
            Vec3 v = f.world(aw[0], aw[1], 0.0);
            BlockPos roof = BlockPos.containing(v.x, f.g() + 30, v.z);
            level.setBlock(roof, Blocks.CHEST.defaultBlockState(), 3);
            ((Container)level.getBlockEntity(roof)).setItem(3, new ItemStack(Items.DIAMOND, 41));
            level.setBlock(roof.above(2), Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
            int drawers = 0;
            for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(f.world(p.a0() + 0.5, p.w0() + 0.5, 0)), BlockPos.containing(f.world(p.a1() + 0.5, p.w1() + 0.5, 16)))) {
                if (!q.equals(roof) && level.getBlockEntity(q) instanceof Container c && c.canPlaceItem(0, new ItemStack(Items.EMERALD)) && drawers < 3) {
                    c.setItem(0, new ItemStack(Items.EMERALD, 7));
                    drawers++;
                }
            }

            rebuild(level, f, p);
            co.renovated.add(id);
            java.util.Map<String, Integer> have = new java.util.TreeMap<>();
            int barrels = 0;
            int wrong = 0;
            for (int a = p.a0(); a <= p.a1(); a++) {
                for (int w = p.w0(); w <= p.w1(); w++) {
                    Vec3 c = f.world(a + 0.5, w + 0.5, 0.0);
                    BlockState[] col = CityBuilder.house(level, (int)Math.floor(c.x), (int)Math.floor(c.z), a, w, f.g(), p, along, right, new ArrayList<>());
                    for (int y = 0; y < col.length; y++) {
                        BlockPos q = new BlockPos((int)Math.floor(c.x), f.g() - 1 + y, (int)Math.floor(c.z));
                        BlockState st = level.getBlockState(q);
                        if (st.is(Blocks.BARREL) && level.getBlockEntity(q) instanceof BarrelBlockEntity be) {
                            barrels++;
                            for (int i = 0; i < be.getContainerSize(); i++) {
                                ItemStack s = be.getItem(i);
                                if (!s.isEmpty()) {
                                    have.merge(s.getHoverName().getString(), s.getCount(), Integer::sum);
                                }
                            }
                        } else if (st.getBlock() != col[y].getBlock() && !st.is(net.minecraft.tags.BlockTags.ALL_SIGNS)) {
                            wrong++;
                        }
                    }
                }
            }

            out.add("реновация " + id + ": бочек " + barrels + ", не по чертежу " + wrong + ", положено изумрудов " + drawers * 7 + ", в бочках " + have
                + ", на земле " + level.getEntitiesOfClass(ItemEntity.class, box(f, p, -1.0)).size());
        }

        CityLife.power(server, true);
        out.add("подключены: " + co.powered);
        return out;
    }

    private static void add(List<ItemStack> out, ItemStack s) {
        if (s.isEmpty()) {
            return;
        }

        for (ItemStack o : out) {
            if (ItemStack.isSameItemSameComponents(o, s)) {
                int n = Math.min(s.getCount(), o.getMaxStackSize() - o.getCount());
                if (n > 0) {
                    o.grow(n);
                    s.shrink(n);
                    if (s.isEmpty()) {
                        return;
                    }
                }
            }
        }

        out.add(s);
    }

    /** Бочки у входа: сначала перед домом, потом — за ним; что не влезло, лежит у двери. */
    private static void store(ServerLevel level, CityLife.Frame f, CityPlan.Parcel p, List<ItemStack> things) {
        if (things.isEmpty()) {
            return;
        }

        int k = 0;
        int c = p.width() / 2;
        ItemStack barrel = new ItemStack(Items.BARREL);
        barrel.set(DataComponents.CUSTOM_NAME, Component.literal("Ваши вещи"));
        for (int row : new int[]{0, p.depth() - 1, p.depth() - 2}) {
            for (int u = 0; u < p.width() && k < things.size(); u++) {
                if (row == 0 && Math.abs(u - c) <= 1) {
                    continue;
                }

                double[] aw = p.aw(u, row);
                Vec3 v = f.world(aw[0], aw[1], 0.0);
                for (int y = 0; y < PILE && k < things.size(); y++) {
                    BlockPos q = BlockPos.containing(v.x, f.g() + y, v.z);
                    if (!level.getBlockState(q).isAir()) {
                        if (y == 0 && !level.getBlockState(q).isFaceSturdy(level, q, Direction.UP)) {
                            break;
                        }

                        continue;
                    }

                    level.setBlock(q, Blocks.BARREL.defaultBlockState(), 3);
                    if (level.getBlockEntity(q) instanceof BarrelBlockEntity be) {
                        be.applyComponentsFromItemStack(barrel);
                        for (int i = 0; i < be.getContainerSize() && k < things.size(); i++) {
                            be.setItem(i, things.get(k++));
                        }

                        be.setChanged();
                    }
                }
            }
        }

        double[] d = CityLife.door(p, false);
        Vec3 v = f.world(d[0], d[1], 0.5);
        while (k < things.size()) {
            ItemEntity e = new ItemEntity(level, v.x, v.y, v.z, things.get(k++));
            e.setUnlimitedLifetime();
            level.addFreshEntity(e);
        }
    }
}
