package com.mavmavcat.domkredit.food;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.house.Furniture;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class SpoilageService {
    private SpoilageService() {
    }

    public static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 40 == 17) {
            long now = BankService.now(server);

            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                checkPlayer(p, now);
            }
        }

        if (t % 100 == 53) {
            fridges(server);
        }
    }

    public static void checkPlayer(ServerPlayer p, long now) {
        Map<String, Integer> rotten = new LinkedHashMap<>();
        Inventory inv = p.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            ItemStack out = check(st, now, rotten);
            if (out != st) {
                inv.setItem(i, out);
            }
        }

        if (p.containerMenu != p.inventoryMenu) {
            for (Slot slot : p.containerMenu.slots) {
                if (slot.container != inv) {
                    ItemStack st = slot.getItem();
                    ItemStack out = check(st, now, rotten);
                    if (out != st) {
                        slot.set(out);
                    }
                }
            }
        }

        if (!rotten.isEmpty()) {
            List<String> parts = new ArrayList<>();
            rotten.forEach((name, n) -> parts.add(name + " ×" + n));
            ModChat.send(
                p,
                Component.literal("[Продукты] ")
                    .withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD)
                    .append(
                        Component.literal("Испортилось: " + String.join(", ", parts) + ". Храните скоропортящееся в холодильнике.")
                            .withStyle(s -> s.withBold(false).withColor(ChatFormatting.GRAY))
                    )
            );
        }
    }

    private static ItemStack check(ItemStack st, long now, Map<String, Integer> rotten) {
        if (!st.isEmpty() && Spoilage.life(st.getItem()) != null) {
            Spoilage.stamp(st, now);
            if (Spoilage.state(st, now) == Spoilage.State.SPOILED) {
                rotten.merge(st.getHoverName().getString(), st.getCount(), Integer::sum);
                return Spoilage.rot(st);
            } else {
                return st;
            }
        } else {
            return st;
        }
    }

    private static void fridges(MinecraftServer server) {
        long now = BankService.now(server);
        SpoilageService.Data data = SpoilageService.Data.get(server);
        Set<String> done = new HashSet<>();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerLevel level = p.level();
            String dim = level.dimension().identifier().toString();
            int pcx = p.blockPosition().getX() >> 4;
            int pcz = p.blockPosition().getZ() >> 4;

            for (int cx = pcx - 3; cx <= pcx + 3; cx++) {
                for (int cz = pcz - 3; cz <= pcz + 3; cz++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk != null) {
                        for (Entry<BlockPos, BlockEntity> e : new ArrayList<>(chunk.getBlockEntities().entrySet())) {
                            BlockEntity be = e.getValue();
                            if (be instanceof Container c && Furniture.isFurniture(be.getBlockState())) {
                                String id = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath();
                                boolean freezer = id.endsWith("_freezer");
                                if (freezer || id.endsWith("_fridge")) {
                                    String key = dim + "|" + e.getKey().asLong();
                                    if (done.add(key)) {
                                        Long last = data.last.put(key, now);
                                        data.setDirty();
                                        long dt = last == null ? 0L : Math.max(0L, now - last);
                                        boolean cold = freezer
                                            ? Furniture.isPowered(be)
                                            : Furniture.isPowered(level.getBlockEntity(e.getKey().below()))
                                                || Furniture.isPowered(level.getBlockEntity(e.getKey().above()));

                                        for (int i = 0; i < c.getContainerSize(); i++) {
                                            ItemStack st = c.getItem(i);
                                            if (!st.isEmpty() && Spoilage.life(st.getItem()) != null) {
                                                boolean fresh = Spoilage.stamp(st, now);
                                                if (cold && !fresh) {
                                                    Spoilage.extend(st, dt, freezer);
                                                }

                                                if (Spoilage.state(st, now) == Spoilage.State.SPOILED) {
                                                    c.setItem(i, Spoilage.rot(st));
                                                }
                                            }
                                        }

                                        be.setChanged();
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public static final class Data extends SavedData {
        public static final Codec<SpoilageService.Data> CODEC = CompoundTag.CODEC.xmap(SpoilageService.Data::load, SpoilageService.Data::save);
        public static final SavedDataType<SpoilageService.Data> TYPE = new SavedDataType<>("domkredit_fridges", SpoilageService.Data::new, CODEC, null);
        final Map<String, Long> last = new HashMap<>();

        static SpoilageService.Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        private static SpoilageService.Data load(CompoundTag tag) {
            SpoilageService.Data d = new SpoilageService.Data();

            for (String k : tag.keySet()) {
                d.last.put(k, tag.getLongOr(k, 0L));
            }

            return d;
        }

        private CompoundTag save() {
            CompoundTag t = new CompoundTag();
            this.last.forEach(t::putLong);
            return t;
        }
    }
}
