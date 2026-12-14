package com.mavmavcat.domkredit.house;

import com.mavmavcat.domkredit.DomKredit;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Function;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class Furniture {
    public static final String MOD = "refurbished_furniture";
    private static Boolean present;
    private static Class<?> nodeClass;
    private static Method connect;
    private static Method connections;
    private static Method isSource;
    private static boolean reflectionFailed;
    static final BlockState NONE = Blocks.AIR.defaultBlockState();

    private Furniture() {
    }

    public static boolean present() {
        if (present == null) {
            present = FabricLoader.getInstance().isModLoaded("refurbished_furniture")
                && BuiltInRegistries.BLOCK.containsKey(Identifier.fromNamespaceAndPath("refurbished_furniture", "oak_chair"));
        }

        return present;
    }

    public static boolean isFurniture(BlockState s) {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("refurbished_furniture");
    }

    public static Block block(String name) {
        Identifier id = Identifier.fromNamespaceAndPath("refurbished_furniture", name);
        return BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : null;
    }

    public static BlockState state(String name, String props) {
        if (!present()) {
            return null;
        }

        Block block = block(name);
        if (block == null) {
            DomKredit.LOGGER.warn("Мебель {} не найдена в моде {}", name, "refurbished_furniture");
            return null;
        }

        BlockState s = block.defaultBlockState();
        if (props != null && !props.isEmpty()) {
            for (String kv : props.split(",")) {
                String[] p = kv.split("=");
                if (p.length == 2) {
                    s = with(s, p[0].trim(), p[1].trim());
                }
            }
        }

        return s;
    }

    private static BlockState with(BlockState s, String key, String value) {
        Property<?> prop = s.getBlock().getStateDefinition().getProperty(key);
        return prop == null ? s : withValue(s, prop, value);
    }

    private static <T extends Comparable<T>> BlockState withValue(BlockState s, Property<T> prop, String value) {
        Optional<T> v = prop.getValue(value);
        return v.isPresent() ? s.setValue(prop, v.get()) : s;
    }

    private static boolean loadReflection() {
        if (nodeClass != null) {
            return true;
        }

        if (!reflectionFailed && present()) {
            try {
                nodeClass = Class.forName("com.mrcrayfish.furniture.refurbished.electricity.IElectricityNode");
                connect = nodeClass.getMethod("connectToNode", nodeClass);
                connections = nodeClass.getMethod("getNodeConnections");
                isSource = nodeClass.getMethod("isSourceNode");
                return true;
            } catch (ReflectiveOperationException | LinkageError e) {
                reflectionFailed = true;
                nodeClass = null;
                DomKredit.LOGGER.warn("Не удалось подключиться к электричеству мода мебели: {}", e.toString());
                return false;
            }
        } else {
            return false;
        }
    }

    private static int links(Object node) throws ReflectiveOperationException {
        return connections.invoke(node) instanceof Collection<?> c ? c.size() : 0;
    }

    private static boolean isLight(BlockEntity be) {
        String n = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath();
        return n.endsWith("_lamp") || n.endsWith("_ceiling_light") || n.endsWith("_ceiling_fan");
    }

    private static boolean isSwitch(BlockEntity be) {
        return BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath().endsWith("_lightswitch");
    }

    public static int wire(ServerLevel level, Collection<BlockPos> positions) {
        if (!loadReflection()) {
            return 0;
        }

        List<BlockEntity> appliances = new ArrayList<>();
        List<BlockEntity> lights = new ArrayList<>();
        List<BlockEntity> switches = new ArrayList<>();
        BlockEntity source = null;

        try {
            for (BlockPos p : positions) {
                BlockEntity be = level.getBlockEntity(p);
                if (be != null && nodeClass.isInstance(be)) {
                    if ((Boolean)isSource.invoke(be)) {
                        if (source == null) {
                            source = be;
                        }
                    } else if (isSwitch(be)) {
                        switches.add(be);
                    } else if (isLight(be)) {
                        lights.add(be);
                    } else {
                        appliances.add(be);
                    }
                }
            }

            if (source == null) {
                return 0;
            }

            fuel(source);
            int made = 0;

            for (BlockEntity sw : switches) {
                if (links(source) < 12 && (Boolean)connect.invoke(source, sw)) {
                    made++;
                }
            }

            if (switches.isEmpty()) {
                appliances.addAll(lights);
                lights.clear();
            }

            made += tree(List.of(source), appliances, source);
            List<BlockPos> lightPos = new ArrayList<>();
            List<BlockPos> switchPos = new ArrayList<>();

            for (BlockEntity l : lights) {
                lightPos.add(l.getBlockPos());
            }

            for (BlockEntity sw : switches) {
                switchPos.add(sw.getBlockPos());
            }

            Map<BlockPos, BlockPos> owner = assignLights(level::getBlockState, lightPos, switchPos);

            for (BlockEntity sw : switches) {
                List<BlockEntity> mine = new ArrayList<>();

                for (BlockEntity l : lights) {
                    if (sw.getBlockPos().equals(owner.get(l.getBlockPos()))) {
                        mine.add(l);
                    }
                }

                made += tree(List.of(sw), mine, source);
            }

            return made;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            DomKredit.LOGGER.warn("Проводка дома не удалась: {}", e.toString());
            return 0;
        }
    }

    public static boolean isLightBlock(BlockState s) {
        String n = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return isFurniture(s) && (n.endsWith("_lamp") || n.endsWith("_ceiling_light") || n.endsWith("_ceiling_fan"));
    }

    public static boolean isSwitchBlock(BlockState s) {
        return isFurniture(s) && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("_lightswitch");
    }

    public static boolean blocksRoom(BlockState s) {
        if (s.isAir()) {
            return false;
        } else {
            Block k = s.getBlock();
            if (k instanceof DoorBlock || k instanceof TrapDoorBlock || k instanceof IronBarsBlock || k instanceof StairBlock || k instanceof SlabBlock) {
                return true;
            } else {
                return !isFurniture(s) && !(k instanceof FenceBlock) && !(k instanceof WallBlock)
                    ? s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                    : false;
            }
        }
    }

    public static Map<BlockPos, BlockPos> assignLights(Function<BlockPos, BlockState> get, List<BlockPos> lights, List<BlockPos> switches) {
        Map<BlockPos, BlockPos> out = new HashMap<>();
        if (switches.isEmpty()) {
            return out;
        }

        Set<Long> sw = new HashSet<>();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (BlockPos p : switches) {
            sw.add(p.asLong());
        }

        List<BlockPos> all = new ArrayList<>(lights);
        all.addAll(switches);

        for (BlockPos p : all) {
            minX = Math.min(minX, p.getX());
            minY = Math.min(minY, p.getY());
            minZ = Math.min(minZ, p.getZ());
            maxX = Math.max(maxX, p.getX());
            maxY = Math.max(maxY, p.getY());
            maxZ = Math.max(maxZ, p.getZ());
        }

        minX -= 6;
        minY -= 6;
        minZ -= 6;
        maxX += 6;
        maxY += 6;
        maxZ += 6;

        for (BlockPos light : lights) {
            PriorityQueue<long[]> q = new PriorityQueue<>((a, cx) -> Long.compare(a[0], cx[0]));
            Map<Long, Integer> dist = new HashMap<>();
            q.add(new long[]{0L, light.asLong()});
            dist.put(light.asLong(), 0);
            int found = Integer.MAX_VALUE;
            BlockPos best = null;
            int settled = 0;

            while (!q.isEmpty() && settled < 8000) {
                long[] top = q.poll();
                int d = (int)top[0];
                BlockPos c = BlockPos.of(top[1]);
                if (d <= dist.getOrDefault(top[1], Integer.MAX_VALUE)) {
                    if (d > found) {
                        break;
                    }

                    settled++;
                    if (!sw.contains(c.asLong())) {
                        for (Direction dir : Direction.values()) {
                            BlockPos n = c.relative(dir);
                            if (n.getX() >= minX
                                && n.getX() <= maxX
                                && n.getY() >= minY
                                && n.getY() <= maxY
                                && n.getZ() >= minZ
                                && n.getZ() <= maxZ
                                && (sw.contains(n.asLong()) || !blocksRoom(get.apply(n)))) {
                                int nd = d + (dir.getAxis() == Axis.Y ? 2 : 1);
                                if (nd < dist.getOrDefault(n.asLong(), Integer.MAX_VALUE)) {
                                    dist.put(n.asLong(), nd);
                                    q.add(new long[]{nd, n.asLong()});
                                }
                            }
                        }
                    } else if (best == null || d < found || tieBetter(c, best, light)) {
                        best = c;
                        found = d;
                    }
                }
            }

            if (best == null) {
                double bd = Double.MAX_VALUE;

                for (BlockPos s : switches) {
                    double dd = weighted(s, light);
                    if (dd < bd) {
                        bd = dd;
                        best = s;
                    }
                }
            }

            out.put(light, best);
        }

        return out;
    }

    private static boolean tieBetter(BlockPos a, BlockPos b, BlockPos light) {
        double da = a.distSqr(light);
        double db = b.distSqr(light);
        return da != db ? da < db : a.getY() < b.getY();
    }

    private static double weighted(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dy = (a.getY() - b.getY()) * 3;
        double dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private static int tree(List<BlockEntity> roots, List<BlockEntity> nodes, BlockEntity source) throws ReflectiveOperationException {
        List<BlockEntity> tree = new ArrayList<>(roots);
        List<BlockEntity> left = new ArrayList<>(nodes);
        int made = 0;

        while (!left.isEmpty()) {
            BlockEntity bestNode = null;
            BlockEntity bestParent = null;
            double best = Double.MAX_VALUE;

            for (BlockEntity n : left) {
                for (BlockEntity t : tree) {
                    int cap = t == source ? 12 : 6;
                    if (links(t) < cap) {
                        double d = t.getBlockPos().distSqr(n.getBlockPos());
                        if (d < best) {
                            best = d;
                            bestNode = n;
                            bestParent = t;
                        }
                    }
                }
            }

            if (bestNode == null) {
                break;
            }

            left.remove(bestNode);
            if (links(bestNode) < 6 && (Boolean)connect.invoke(bestParent, bestNode)) {
                made++;
            }

            tree.add(bestNode);
        }

        return made;
    }

    private static void fuel(BlockEntity generator) {
        if (generator instanceof Container c && c.getContainerSize() > 0 && c.getItem(0).isEmpty()) {
            c.setItem(0, new ItemStack(Items.COAL_BLOCK, 16));
        }

        try {
            Field f = findField(generator.getClass(), "enabled");
            if (f != null) {
                f.setAccessible(true);
                if (!f.getBoolean(generator)) {
                    f.setBoolean(generator, true);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            DomKredit.LOGGER.warn("Не удалось включить генератор: {}", e.toString());
        }

        generator.setChanged();
    }

    public static boolean isPowered(BlockEntity be) {
        if (be != null && loadReflection() && nodeClass.isInstance(be)) {
            try {
                return (Boolean)nodeClass.getMethod("isNodePowered").invoke(be);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        } else {
            return false;
        }
    }

    public static boolean isGenerator(BlockEntity be) {
        if (be != null && loadReflection() && nodeClass.isInstance(be)) {
            try {
                return (Boolean)isSource.invoke(be);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        } else {
            return false;
        }
    }

    public static boolean generatorEnabled(BlockEntity generator) {
        try {
            Field f = findField(generator.getClass(), "enabled");
            if (f != null) {
                f.setAccessible(true);
                return f.getBoolean(generator);
            }
        } catch (ReflectiveOperationException | RuntimeException var2) {
        }

        return true;
    }

    public static void setGeneratorEnabled(BlockEntity generator, boolean on) {
        if (on) {
            fuel(generator);
        } else {
            try {
                Field f = findField(generator.getClass(), "enabled");
                if (f != null) {
                    f.setAccessible(true);
                    f.setBoolean(generator, false);
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                DomKredit.LOGGER.warn("Не удалось отключить генератор: {}", e.toString());
            }

            generator.setChanged();
        }

        if (generator.getLevel() != null) {
            BlockState st = generator.getBlockState();
            generator.getLevel().sendBlockUpdated(generator.getBlockPos(), st, st, 3);
        }
    }

    private static Field findField(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                return k.getDeclaredField(name);
            } catch (NoSuchFieldException var4) {
            }
        }

        return null;
    }
}
