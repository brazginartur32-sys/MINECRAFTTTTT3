package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.Furniture;
import com.mavmavcat.domkredit.metro.MetroService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.Vec3;

/** Стройка Штайнбурга: столбик за столбиком по плану (CityPlan), чертежам зданий (CityArch) и улицам (CityDecor). */
public final class CityBuilder {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    static CityPlan PLAN = new CityPlan();
    private static Set<Integer> plannedOwned = Set.of();
    private static CityDecor decor;
    /** Проверка реновации: чем подменить чертёж дома. */
    static Blueprint testDrawing;
    /** Версия города: выросла — старый город в мире перестраивается (купленные дома остаются). */
    public static final int VERSION = 6;
    /** С этой версии сам город прежний: перестраивается одна окраина. В 6-й версии исправлены дома (окна, двери, свет, гостиница). */
    static final int SHORE = 6;
    public static final int EDGE = 24;
    private static final int LOW = 8;
    private static final int HIGH = 52;

    private CityBuilder() {
    }

    static void replan(Set<Integer> owned) {
        if (!owned.equals(plannedOwned)) {
            // план меняют только дома, купленные в старом городе: их места остаются за хозяевами
            boolean old = false;
            for (int id : owned) {
                old |= PLAN.byId(id) == null;
            }

            for (int id : plannedOwned) {
                old |= !owned.contains(id) && CityPlanOld.find(id) != null && id < CityPlan.RIVER_ID;
            }

            plannedOwned = new HashSet<>(owned);
            if (old) {
                PLAN = new CityPlan(plannedOwned);
                decor = null;
                CityArch.reset();
                CityLife.replanned();
            }
        }
    }

    static synchronized CityDecor decor() {
        if (decor == null) {
            decor = new CityDecor(PLAN);
        }

        return decor;
    }

    public static boolean inCity(int a, int w) {
        return a >= -152 && a <= 152 && w >= -128 && w <= 344;
    }

    static boolean core(int a, int w) {
        return a >= -128 && a <= 128 && w >= -104 && w <= 320;
    }

    static boolean station(int a, int w) {
        return Math.abs(a) <= 36 && w >= 10 && w <= 44;
    }

    public static int[] forSaleIds() {
        return PLAN.forSale().stream().mapToInt(CityPlan.Parcel::id).toArray();
    }

    // ===================== столбик =====================

    /** g — уровень пола города, nat — первый свободный блок над природной землёй (под водой — первый блок воды), land — то же, но без провалов.
     *  sea — верх моря, если по рельефу мира здесь море (в 1.26.0 его вокруг города осушало), иначе MIN_VALUE. */
    static void column(
        ServerLevel level, int x, int z, int a, int w, int g, int nat, int land, int sea, Direction along, Direction right, MutableBlockPos pos, List<Runnable> later
    ) {
        int ground = g - 1;
        if (!core(a, w)) {
            double da = Math.max(0, Math.max(-128 - a, a - 128));
            double dw = Math.max(0, Math.max(-104 - w, w - 320));
            double f = Mth.clamp(Math.max(da, dw) / 24.0, 0.0, 1.0);
            // море, озеро, река у края города: берег плавно уходит под воду, а вода остаётся на месте —
            // иначе вокруг города стоял бы сухой ров со стенами воды
            int soil = Math.max(nat, land);
            int water = Math.max(water(level, x, z, soil, pos), soil <= sea ? sea : Integer.MIN_VALUE);
            if (water >= ground) {
                // озеро выше города: насыпь поднимается до самой воды и держит её
                soil = Math.max(soil, water + 1);
                nat = Math.max(nat, water + 1);
                water = Integer.MIN_VALUE;
            }

            int t = (int)Math.round(ground + (soil - 1 - ground) * f);
            fill(level, x, z, t, nat, water, Blocks.GRASS_BLOCK.defaultBlockState(), pos);
            return;
        }

        BlockState[] col = plan(level, x, z, a, w, g, along, right, later);
        if (col != null) {
            place(level, col, x, z, ground, nat, pos, later);
        }
    }

    /** Номер в столбике плана, который соответствует полу города (g - 1). */
    static final int FLOOR = LOW;

    /** Каким столбик центра города должен быть по чертежу: от g - 1 - LOW вверх. null — купленный дом, его не трогаем никогда: там вещи хозяина. */
    static BlockState[] plan(ServerLevel level, int x, int z, int a, int w, int g, Direction along, Direction right, List<Runnable> later) {
        CityPlan.Parcel p = PLAN.at(a, w);
        if (p != null && Country.get(level.getServer()).owners.containsKey(p.id())) {
            return null;
        }

        BlockState[] col = new BlockState[LOW + HIGH + 1];
        for (int i = 0; i < LOW - 2; i++) {
            col[i] = Blocks.STONE.defaultBlockState();
        }

        col[LOW - 2] = Blocks.DIRT.defaultBlockState();
        col[LOW - 1] = Blocks.DIRT.defaultBlockState();
        col[LOW] = CityDecor.surface(a, w);
        for (int i = LOW + 1; i <= LOW + HIGH; i++) {
            col[i] = AIR;
        }

        if (p != null) {
            parcel(level, col, x, z, a, w, g, p, along, right, later);
        } else if (station(a, w)) {
            stationHall(col, a, w, right);
        } else {
            CityDecor d = decor();
            if (w >= CityPlan.RIVER_W0 && w <= CityPlan.RIVER_W1) {
                col[LOW - 7] = CityDecor.surface(a, w);
                for (int y = -6; y <= -2; y++) {
                    col[LOW + y] = Blocks.WATER.defaultBlockState();
                }

                col[LOW - 1] = AIR;
                col[LOW] = AIR;
            }

            Rotation rot = rotation(along);
            for (int y = -7; y <= HIGH; y++) {
                if (d.has(a, y, w)) {
                    col[LOW + y] = d.at(a, y, w).rotate(rot);
                }
            }

            for (CityDecor.Board bd : d.boards(a, w)) {
                BlockPos sp = new BlockPos(x, g - 1 + bd.y(), z);
                Direction face = rot.rotate(bd.face());
                later.add(() -> sign(level, sp, face, bd.standing(), bd.text()));
            }
        }

        return col;
    }

    /** Столбик купленного дома для реновации: от пола (0) вверх, null-ов нет. */
    private static List<String> names(List<String> out) {
        java.util.Set<String> all = new java.util.TreeSet<>(List.of("Сосновка", "Заречье", "Подгорное", "Родники", "Озеро Светлое", "Смотровая «Орлиная»", "Кемпинг «Три берёзы»", "Карьер «Каменный»", "Природная зона", "Полиция", "Кредитоград",
            "район «Центр»", "дорога у Сосновки", "вход в метро «Парк»", "электростанция", "граница, КПП", "окраина Кредитограда", "пути электрички у Родников", "Рыночная площадь", "участок полиции"));
        for (CityPlan.Parcel p : PLAN.parcels) {
            all.add(p.name().isEmpty() ? (PLAN.address(p).startsWith("участок") ? p.type() + " " + p.kind() + " " : "") + PLAN.address(p).replaceAll("\\d+", "7") : p.name());
        }

        for (String s : all) {
            String l = com.mavmavcat.domkredit.war.Cases.low(s);
            out.add("падежи: " + l + " | у " + com.mavmavcat.domkredit.war.Cases.of(l, 'р') + " | над " + com.mavmavcat.domkredit.war.Cases.of(l, 'т') + " | в/на " + com.mavmavcat.domkredit.war.Cases.of(l, 'в'));
        }

        return out;
    }

    static BlockState[] house(ServerLevel level, int x, int z, int a, int w, int g, CityPlan.Parcel p, Direction along, Direction right, List<Runnable> later) {
        BlockState[] col = new BlockState[LOW + HIGH + 1];
        java.util.Arrays.fill(col, AIR);
        col[LOW] = CityDecor.surface(a, w);
        parcel(level, col, x, z, a, w, g, p, along, right, later);
        return java.util.Arrays.copyOfRange(col, LOW, col.length);
    }

    public static List<String> renovationTest(net.minecraft.server.MinecraftServer server) {
        return CityRenovation.test(server);
    }

    private static Rotation rotation(Direction along) {
        return switch (along) {
            case SOUTH -> Rotation.CLOCKWISE_90;
            case WEST -> Rotation.CLOCKWISE_180;
            case NORTH -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    private static void parcel(
        ServerLevel level, BlockState[] col, int x, int z, int a, int w, int g, CityPlan.Parcel p, Direction along, Direction right, List<Runnable> later
    ) {
        CityArch.Built built = CityArch.of(PLAN, p);
        Blueprint b = testDrawing != null ? testDrawing : built.b;
        int u = p.u(a, w);
        int t = p.t(a, w);
        Direction out = switch (p.front()) {
            case 0 -> along.getOpposite();
            case 1 -> along;
            case 2 -> right.getOpposite();
            default -> right;
        };
        Direction plusU = p.front() >= 2 ? along : right;
        Rotation rot = rotation(out.getClockWise());
        boolean mirror = rot.rotate(Direction.EAST) != plusU;
        for (int y = Math.max(-LOW + 1, Math.min(0, b.minY)); y <= Math.min(HIGH, b.height); y++) {
            if (b.has(u, y, t)) {
                col[LOW + y] = turn(b.get(u, y, t), mirror, rot);
            } else if (y == 0) {
                col[LOW] = Blocks.SMOOTH_STONE.defaultBlockState();
            }
        }

        for (CityArch.Plate pl : built.plates) {
            if (pl.x() == u && pl.z() == t) {
                BlockPos sp = new BlockPos(x, g - 1 + pl.y(), z);
                Direction f = pl.facing();
                Direction face = rot.rotate(mirror && f.getAxis() == Direction.Axis.X ? f.getOpposite() : f);
                later.add(() -> sign(level, sp, face, false, pl.text()));
            }
        }

        if ((p.kind() == CityPlan.SALE || p.kind() == CityPlan.RIVER_HOUSE) && t == 0 && u == p.width() / 2 + 2 && !Country.get(level.getServer()).owners.containsKey(p.id())) {
            col[LOW + 1] = AIR;
            BlockPos sp = new BlockPos(x, g, z);
            String[] title = CityArch.wrap(CityPlan.title(p));
            String price = CityLife.price(p) + " талеров";
            later.add(() -> sign(level, sp, out, true, new String[]{"ПРОДАЁТСЯ", title[0].isEmpty() ? title[1] : title[0] + " " + title[1], price, "в ратуше"}));
        }
    }

    /** Поворот (и отражение) блока чертежа; у ступеней сами меняем левый угол на правый — в игре это не всегда так. */
    static BlockState turn(BlockState s, boolean mirror, Rotation rot) {
        if (mirror) {
            if (s.getBlock() instanceof StairBlock) {
                Direction f = s.getValue(StairBlock.FACING);
                StairsShape sh = switch (s.getValue(StairBlock.SHAPE)) {
                    case INNER_LEFT -> StairsShape.INNER_RIGHT;
                    case INNER_RIGHT -> StairsShape.INNER_LEFT;
                    case OUTER_LEFT -> StairsShape.OUTER_RIGHT;
                    case OUTER_RIGHT -> StairsShape.OUTER_LEFT;
                    default -> StairsShape.STRAIGHT;
                };
                s = s.setValue(StairBlock.FACING, f.getAxis() == Direction.Axis.X ? f.getOpposite() : f).setValue(StairBlock.SHAPE, sh);
            } else {
                s = s.mirror(Mirror.FRONT_BACK);
            }
        }

        return s.rotate(rot);
    }

    /**
     * Столбик ставится всегда, что бы тут ни было раньше (руины на дне, старый город, вода): дом не может остаться с дырой.
     * Не трогаем только тоннель метро и сундуки с вещами.
     */
    private static void place(ServerLevel level, BlockState[] col, int x, int z, int ground, int nat, MutableBlockPos pos, List<Runnable> later) {
        for (int y = Math.min(ground - LOW, nat) - 3; y < ground - LOW; y++) {
            pos.set(x, y, z);
            BlockState cur = level.getBlockState(pos);
            if (cur.isAir() || !cur.getFluidState().isEmpty() || !cur.isCollisionShapeFullBlock(level, pos)) {
                put(level, pos, cur, Blocks.STONE.defaultBlockState());
            }
        }

        int top = Math.max(ground + HIGH, nat + 30);
        for (int y = ground - LOW; y <= top; y++) {
            int i = y - (ground - LOW);
            BlockState want = i < col.length ? col[i] : AIR;
            pos.set(x, y, z);
            BlockState cur = level.getBlockState(pos);
            if (cur != want) {
                put(level, pos, cur, want);
            }

            if (Furniture.isFurniture(want)) {
                BlockPos q = pos.immutable();
                later.add(() -> connect(level, q));
            }
        }
    }

    private static void put(ServerLevel level, BlockPos pos, BlockState cur, BlockState want) {
        if (MetroService.guarded(pos.getX(), pos.getY(), pos.getZ())) {
            return;
        }

        if (keeps(level, pos, cur)) {
            return;
        }

        // без «пересчёта соседей»: все соединения и углы уже посчитаны в чертеже, а двери и кровати не осыпаются на полпути.
        // И без реакции самого блока на установку: тыква в музее проверяла, не собрали ли голема, заглядывала в незагруженный
        // соседний чанк и роняла постройку всего чанка — в городе оставалась дыра.
        level.setBlock(pos, want, 18 | Block.UPDATE_SKIP_ON_PLACE);
    }

    /** Чужое добро не сносим: сундук с вещами игрока остаётся. Сундуки шахт и руин (с несобранной добычей) — не чьи-то. */
    static boolean keeps(ServerLevel level, BlockPos pos, BlockState cur) {
        if (!cur.hasBlockEntity()) {
            return false;
        }

        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof Container c && !(be instanceof net.minecraft.world.RandomizableContainer r && r.getLootTable() != null) && !c.isEmpty();
    }

    /** Мебель сама решает, как соединиться с соседней (диван, стол, кухня). */
    static void connect(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        BlockState u = Block.updateFromNeighbourShapes(s, level, pos);
        if (!u.equals(s) && !u.isAir()) {
            level.setBlock(pos, u, 18);
        }
    }

    /** Верх воды над дном в этой клетке или MIN_VALUE. */
    private static int water(ServerLevel level, int x, int z, int nat, MutableBlockPos pos) {
        int y = nat;
        while (y < nat + 80 && level.getBlockState(pos.set(x, y, z)).getFluidState().is(net.minecraft.tags.FluidTags.WATER)) {
            y++;
        }

        return y > nat ? y - 1 : Integer.MIN_VALUE;
    }

    private static void fill(ServerLevel level, int x, int z, int top, int nat, int water, BlockState surface, MutableBlockPos pos) {
        int from = Math.min(top, nat) - 3;
        int to = Math.max(top, nat) + 30;

        for (int y = from - 6; y <= to; y++) {
            pos.set(x, y, z);
            BlockState cur = level.getBlockState(pos);
            // глубже — только пещеры и подземные озёра: на крутом склоне они открывались сбоку, и вода текла на город
            if (y < from && cur.getFluidState().isEmpty() && cur.isCollisionShapeFullBlock(level, pos)) {
                continue;
            }

            if (!keeps(level, pos, cur)) {
                BlockState want = y < top - 2 ? Blocks.STONE.defaultBlockState() : (y < top ? Blocks.DIRT.defaultBlockState() : (y == top ? surface : AIR));
                if (y <= water && y >= top) {
                    // под водой — песок, а не трава, выше — сама вода
                    want = y == top ? (water > top ? Blocks.SAND.defaultBlockState() : surface) : Blocks.WATER.defaultBlockState();
                }

                if (cur != want) {
                    RailBuilder.put(level, pos, want, 2);
                }
            }
        }
    }

    static void sign(ServerLevel level, BlockPos pos, Direction face, boolean standing, String[] text) {
        BlockState st;
        if (standing) {
            int rot = switch (face) {
                case SOUTH -> 0;
                case WEST -> 4;
                case NORTH -> 8;
                default -> 12;
            };
            st = Blocks.DARK_OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rot);
        } else {
            st = Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, face);
        }

        level.setBlock(pos, st, 18);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sb) {
            var t = sb.getFrontText().setColor(net.minecraft.world.item.DyeColor.WHITE).setHasGlowingText(false);
            for (int i = 0; i < 4; i++) {
                t = t.setMessage(i, Component.literal(i < text.length ? text[i] : ""));
            }

            sb.setText(t, true);
            if (standing) {
                sb.setText(t, false);
            }

            sb.setWaxed(true);
            sb.setChanged();
        }
    }

    /** Вокзал: зал со стеклянным сводом и двумя башнями; пол — вровень с площадью и платформами. */
    private static void stationHall(BlockState[] col, int a, int w, Direction right) {
        int aa = Math.abs(a);
        int w0 = 10;
        int w1 = 44;
        int cornice = 16;
        double mid = (w0 + w1) / 2.0;
        double halfW = (w1 - w0) / 2.0;
        int vault = (int)Math.round(cornice + 7.0 * Math.sqrt(Math.max(0.0, 1.0 - Math.pow((w - mid) / halfW, 2.0))));
        boolean towerA = aa >= 30 && w >= w1 - 6;
        boolean perimeter = aa == 36 || w == w0 || w == w1;

        for (int dy = 0; dy <= 30; dy++) {
            BlockState st = AIR;
            if (dy == 0) {
                st = (a + w & 1) == 0 ? Blocks.POLISHED_DIORITE.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState();
                if (!perimeter && (aa % 9 == 4 && Math.abs(w - 27) % 10 == 3 || w == w0 + 4 && aa % 6 == 3)) {
                    st = Blocks.SEA_LANTERN.defaultBlockState();
                }
            } else if (towerA) {
                st = tower(aa, w, dy, w1);
            } else if (perimeter && dy <= cornice) {
                boolean portal = (w == w1 || w == w0) && aa <= 4 && dy <= 7 - Math.max(0, aa - 2);
                boolean pil = aa % 6 == 0 || aa == 36;
                if (portal) {
                    st = AIR;
                } else if (dy == 1 || dy == cornice || dy == cornice - 1) {
                    st = Blocks.CHISELED_SANDSTONE.defaultBlockState();
                } else if (pil) {
                    st = Blocks.QUARTZ_PILLAR.defaultBlockState();
                } else {
                    int ph = aa % 6;
                    int top = 12 + (ph == 3 ? 1 : 0);
                    st = dy >= 3 && dy <= top ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState();
                }

                if (w == w1 && aa <= 2 && dy >= 10 && dy <= 14) {
                    st = Blocks.SMOOTH_QUARTZ.defaultBlockState();
                }
            } else if (dy > cornice && dy <= vault + 1) {
                if (dy == vault || dy == vault + 1 && perimeter) {
                    st = aa % 6 == 0 ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.GLASS.defaultBlockState();
                } else if (perimeter && dy < vault) {
                    st = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
                }
            } else if (!perimeter && dy == 1) {
                if (w == w0 + 2 && a >= -24 && a <= -10) {
                    st = Blocks.SMOOTH_QUARTZ.defaultBlockState();
                } else if (w == w0 + 2 && a >= 10 && a <= 20) {
                    st = Blocks.DARK_OAK_PLANKS.defaultBlockState();
                } else if ((w == 24 || w == 30) && aa >= 4 && aa <= 26 && aa % 6 != 0) {
                    st = Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, right);
                }
            } else if (perimeter || dy != 2 || w != w0 + 2 || (a < -24 || a > -10) && (a < 10 || a > 20)) {
                if (!perimeter && dy == cornice - 2 && aa % 9 == 4 && Math.abs(w - 27) % 10 == 3) {
                    st = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
                } else if (!perimeter && dy == cornice - 1 && aa % 9 == 4 && Math.abs(w - 27) % 10 == 3) {
                    st = Blocks.IRON_CHAIN.defaultBlockState();
                }
            } else {
                st = Blocks.GLASS_PANE.defaultBlockState();
            }

            if (dy > vault + 1 && !towerA) {
                st = AIR;
            }

            col[LOW + dy] = st;
        }
    }

    private static BlockState tower(int aa, int w, int dy, int w1) {
        int a0 = 30;
        int top = 26;
        boolean wall = aa == a0 || aa == 36 || w == w1 - 6 || w == w1;
        if (dy <= top) {
            if (!wall) {
                return dy != 16 && dy != top ? AIR : Blocks.SMOOTH_SANDSTONE.defaultBlockState();
            }

            if (w == w1 && aa >= a0 + 2 && aa <= a0 + 4 && dy >= 20 && dy <= 23) {
                return Blocks.SMOOTH_QUARTZ.defaultBlockState();
            }

            if (aa != a0 && aa != 36 || w != w1 - 6 && w != w1) {
                if (dy < 4 || dy > 14 || aa != a0 + 3 && w != w1 - 3) {
                    return dy == top ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState();
                } else {
                    return Blocks.GLASS_PANE.defaultBlockState();
                }
            } else {
                return Blocks.QUARTZ_PILLAR.defaultBlockState();
            }
        } else {
            int r = 3 - (dy - top - 1) / 2;
            int ca = a0 + 3;
            int cw = w1 - 3;
            if (r < 0) {
                return dy <= top + 10 && aa == ca && w == cw ? Blocks.LIGHTNING_ROD.defaultBlockState() : AIR;
            } else {
                return Math.abs(aa - ca) <= r && Math.abs(w - cw) <= r ? Blocks.DEEPSLATE_TILES.defaultBlockState() : AIR;
            }
        }
    }

    // ===================== проверка готового города =====================

    /** Проверка готового города (аудит): каждый столбик сверяется с чертежом, блоки — стоят ли они законно. */
    public static List<String> audit(ServerLevel level) {
        CityLife.Frame f = CityLife.frame();
        List<String> out = new ArrayList<>();
        if (f == null) {
            return List.of("города нет");
        }

        Map<String, Integer> loose = new TreeMap<>();
        Map<String, String> where = new TreeMap<>();
        int holes = 0;
        int raw = 0;
        int doors = 0;
        int beds = 0;
        int furniture = 0;
        int cells = 0;
        String hole = "";
        for (int a = -128; a <= 128; a++) {
            for (int w = -104; w <= 320; w++) {
                Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                BlockPos base = BlockPos.containing(v.x, f.g() - 1, v.z);
                level.getChunk(base);
                cells++;
                if (Math.abs(w) <= 13 || w >= 266 && w <= 302) {
                    continue;
                }

                BlockState g0 = level.getBlockState(base);
                if (g0.isAir() || !g0.getFluidState().isEmpty() && PLAN.at(a, w) == null && Math.hypot(a, w - 60) > 7) {
                    if (RailService.debugRaw(level.getServer(), net.minecraft.world.level.ChunkPos.asLong(base))) {
                        raw++;
                        continue;
                    }

                    holes++;
                    hole = a + "," + w + " " + g0.getBlock().getName().getString();
                }

                for (int y = 0; y <= HIGH; y++) {
                    BlockPos q = base.above(y);
                    BlockState s = level.getBlockState(q);
                    if (s.isAir()) {
                        continue;
                    }

                    if (s.getBlock() instanceof DoorBlock) {
                        doors++;
                    } else if (s.getBlock() instanceof BedBlock) {
                        beds++;
                    } else if (Furniture.isFurniture(s)) {
                        furniture++;
                    }

                    if (!s.canSurvive(level, q)) {
                        String name = s.getBlock().getName().getString();
                        loose.merge(name, 1, Integer::sum);
                        CityPlan.Parcel p = PLAN.at(a, w);
                        where.putIfAbsent(name, a + "," + w + " +" + y + (p == null ? "" : " " + p.type() + " u" + p.u(a, w) + " t" + p.t(a, w) + " " + CityPlan.title(p)));
                    }
                }
            }
        }

        out.add(String.format("клеток %d, дыр в земле %d %s, ещё не построено %d, дверей %d, кроватей %d, мебели %d, участков %d", cells, holes, hole, raw, doors / 2, beds / 2, furniture, PLAN.parcels.size()));
        loose.forEach((k, n) -> out.add("не держится: " + k + " ×" + n + ", например " + where.get(k)));
        out.addAll(walk());
        out.addAll(outskirts(level, f));
        out.addAll(ways(level, f));
        out.addAll(CityFolk.report());
        out.addAll(CityFolk.spots(level, f));
        return out;
    }

    /** Проходит ногами каждое здание по чертежу: лестницы, этажи, обрывы. */
    public static List<String> walk() {
        List<String> out = new ArrayList<>();
        int ok = 0;
        for (CityPlan.Parcel p : PLAN.parcels) {
            CityArch.Built x = CityArch.of(PLAN, p);
            if (x.floors > 0) {
                List<String> bad = CityHomes.walk(x.b, p.width() / 2, CityArch.doorZ(x.b, p.width() / 2), x.floors, x.fh);
                ok += bad.isEmpty() ? 1 : 0;
                for (String s : bad) {
                    out.add("лестница: " + p.type() + " " + p.width() + "×" + p.depth() + " " + CityPlan.title(p) + ": " + s);
                }
            }
        }

        out.add("лестницы: домов без замечаний " + ok);
        return out;
    }

    /** Придирчивый осмотр каждого дома по чертежу (аудит). */
    public static List<String> check() {
        return names(CityCheck.all());
    }

    /** Планы этажей зданий буквами (аудит): по одному зданию каждого вида, дома на продажу — все. */
    public static List<String> debugFloors(String types) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (CityPlan.Parcel p : PLAN.parcels) {
            boolean sale = p.kind() == CityPlan.SALE || p.kind() == CityPlan.RIVER_HOUSE;
            if (!(types.equals("ALL") || List.of(types.split(",")).contains(p.type().name())) || !seen.add(p.type() + (sale ? "" + p.id() : "/" + p.width()))) {
                continue;
            }

            CityArch.Built x = CityArch.of(PLAN, p);
            out.add("=== " + p.type() + " " + p.id() + " " + p.width() + "×" + p.depth() + " " + CityPlan.title(p));
            int fh = Math.max(4, x.fh);
            for (int y = 1; y <= Math.max(1, x.floors) * fh; y++) {
                out.add("y=" + y);
                for (int z = 0; z < p.depth(); z++) {
                    StringBuilder sb = new StringBuilder();
                    for (int u = 0; u < p.width(); u++) {
                        sb.append(letter(x.b.get(u, y, z)));
                    }

                    out.add(String.format("%2d %s", z, sb));
                }
            }
        }

        return out;
    }

    private static char letter(BlockState s) {
        if (s.isAir()) {
            return '.';
        }

        String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (s.getBlock() instanceof StairBlock) {
            return switch (s.getValue(StairBlock.FACING)) {
                case NORTH -> '^';
                case SOUTH -> 'v';
                case EAST -> '>';
                default -> '<';
            };
        }

        String[][] key = {{"trapdoor", "|"}, {"door", "D"}, {"socket", "*"}, {"lightswitch", "!"}, {"_bed", "B"}, {"pane", "o"}, {"glass", "o"}, {"fence", "="}, {"carpet", "~"}, {"ceiling", "L"},
            {"lantern", "L"}, {"sofa", "S"}, {"chair", "h"}, {"table", "T"}, {"desk", "K"}, {"computer", "c"}, {"television", "V"}, {"fridge", "F"}, {"freezer", "F"}, {"stove", "P"}, {"sink", "M"},
            {"cabinetry", "k"}, {"storage_cabinet", "s"}, {"drawer", "d"}, {"bath", "b"}, {"toilet", "t"}, {"basin", "u"}, {"lamp", "l"}, {"generator", "G"}, {"bookshelf", "H"}, {"hedge", "\""}, {"slab", "-"}, {"mat", "m"},
            {"potted", "f"}, {"leaves", "\""}, {"log", "O"}, {"microwave", "w"}, {"hood", "n"}, {"bars", "="}};
        for (String[] k : key) {
            if (n.contains(k[0])) {
                return k[1].charAt(0);
            }
        }

        return s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? '#' : ',';
    }

    /** Окраина: полоса вокруг города без ям, обрывов и стен воды. */
    private static List<String> outskirts(ServerLevel level, CityLife.Frame f) {
        int cliffs = 0;
        int walls = 0;
        int pits = 0;
        int cells = 0;
        String cliff = "";
        String wall = "";
        String pit = "";
        int[][] tops = new int[321][489];
        for (int a = -160; a <= 160; a++) {
            for (int w = -136; w <= 352; w++) {
                Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                int x = (int)Math.floor(v.x);
                int z = (int)Math.floor(v.z);
                level.getChunk(x >> 4, z >> 4);
                int y = f.g() + 90;
                while (y > f.g() - 90) {
                    BlockState s = level.getBlockState(new BlockPos(x, y, z));
                    if (RailBuilder.firm(s) || !s.getFluidState().isEmpty()) {
                        break;
                    }

                    y--;
                }

                tops[a + 160][w + 136] = y;
            }
        }

        for (int a = -158; a <= 158; a++) {
            for (int w = -134; w <= 350; w++) {
                // полоса путей, шоссе и сама застройка проверяются отдельно
                if (core(a, w) || Math.abs(w) <= 14 || w >= 26 && w <= 50) {
                    continue;
                }

                cells++;
                int t = tops[a + 160][w + 136];
                Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                int x = (int)Math.floor(v.x);
                int z = (int)Math.floor(v.z);
                boolean inside = inCity(a, w);
                int low = 0;
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int n = tops[a + o[0] + 160][w + o[1] + 136];
                    low += n - t >= 3 ? 1 : 0;
                    if (inside && t - n > 5) {
                        cliffs++;
                        cliff = a + "," + w + " (" + x + "," + t + "," + z + ") перепад " + (t - n);
                    }

                    Vec3 u = f.world(a + o[0] + 0.5, w + o[1] + 0.5, 0.0);
                    for (int y = Math.max(n + 1, t - 20); y <= t; y++) {
                        BlockPos me = new BlockPos(x, y, z);
                        if (!level.getBlockState(me).getFluidState().isEmpty() && level.getBlockState(BlockPos.containing(u.x, y, u.z)).isAir()) {
                            walls++;
                            wall = a + "," + w + " (" + x + "," + y + "," + z + ")";
                            break;
                        }
                    }
                }

                if (inside && low >= 3) {
                    pits++;
                    pit = a + "," + w + " (" + x + "," + t + "," + z + ")";
                }
            }
        }

        return List.of(String.format("окраина: клеток %d, ям %d %s, обрывов выше 5 блоков %d %s, стен воды %d %s", cells, pits, pit, cliffs, cliff, walls, wall));
    }

    /** Все ли двери выходят на свободное место и проходимы ли улицы. */
    private static List<String> ways(ServerLevel level, CityLife.Frame f) {
        List<String> out = new ArrayList<>();
        int blocked = 0;
        for (CityPlan.Parcel p : PLAN.parcels) {
            if (!CityPlan.building(p)) {
                continue;
            }

            for (int t = -2; t <= 1; t++) {
                double[] q = p.aw(p.width() / 2, t);
                Vec3 v = f.world(q[0], q[1], 0.0);
                BlockPos bp = BlockPos.containing(v.x, f.g(), v.z);
                for (int dy = 0; dy < 2; dy++) {
                    BlockState s = level.getBlockState(bp.above(dy));
                    if (!s.getCollisionShape(level, bp.above(dy)).isEmpty() && !(s.getBlock() instanceof DoorBlock)) {
                        blocked++;
                        out.add("вход загорожен: " + CityPlan.title(p) + " " + p.type() + " t" + t + " +" + dy + " " + s.getBlock().getName().getString());
                    }
                }
            }
        }

        if (blocked == 0) {
            out.add("все входы свободны");
        }

        return out;
    }

    /** Откуда смотреть на обычный дом (для снимков автотеста): глаз и точка взгляда. */
    public static double[] debugHouseView() {
        for (CityPlan.Parcel p : PLAN.parcels) {
            if (p.type() == CityPlan.Type.TOWNHOUSE && p.depth() >= 12) {
                double[] e = p.aw(p.width() / 2.0, 2.5);
                double[] t = p.aw(p.width() / 2.0, 8);
                Vec3 a = CityLife.point(e[0], e[1], 1.6);
                Vec3 b = CityLife.point(t[0], t[1], 1.0);
                return new double[]{a.x, a.y, a.z, b.x, b.y, b.z};
            }
        }

        return null;
    }

    /** Прямоугольник города в мире: x0, z0, x1, z1. */
    public static int[] worldBox() {
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return null;
        }

        int[] out = new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int a : new int[]{-150, 150}) {
            for (int w : new int[]{-126, 342}) {
                Vec3 v = f.world(a, w, 0.0);
                out[0] = Math.min(out[0], (int)v.x);
                out[1] = Math.min(out[1], (int)v.z);
                out[2] = Math.max(out[2], (int)v.x);
                out[3] = Math.max(out[3], (int)v.z);
            }
        }

        return out;
    }
}
