package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.bank.BankService;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Бюро находок: вещи, которые игрок выбросил или потерял при гибели и не подобрал за пять минут, не пропадают —
 * их приносят в участок. Подобранное кем-то, сгоревшее и упавшее в бездну сюда не попадает.
 */
public final class LostFound extends SavedData {
    private static final int MAX = 54;
    private static final int LIFE = 5990;
    private static final String TAG = "dkm_lost:";
    public static final Codec<LostFound> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, ItemStack.CODEC.listOf()).xmap(LostFound::new, d -> d.items);
    public static final SavedDataType<LostFound> TYPE = new SavedDataType<>("domkredit_lost", LostFound::new, CODEC, null);
    private final Map<UUID, List<ItemStack>> items = new HashMap<>();

    public LostFound() {
    }

    private LostFound(Map<UUID, List<ItemStack>> saved) {
        saved.forEach((k, v) -> this.items.put(k, new ArrayList<>(v)));
    }

    static LostFound get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** Игрок погиб: всё, что высыпалось из инвентаря, помечается его именем. */
    public static void onDeath(ServerPlayer p) {
        for (ItemEntity e : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4.0), q -> q.getAge() <= 1)) {
            e.addTag(TAG + p.getUUID());
        }
    }

    public static void onUnload(Entity e, ServerLevel level) {
        if (e instanceof ItemEntity i && i.getRemovalReason() == Entity.RemovalReason.DISCARDED && i.getAge() >= LIFE && !i.getItem().isEmpty()) {
            UUID owner = null;
            for (String t : i.getTags()) {
                if (t.startsWith(TAG)) {
                    owner = UUID.fromString(t.substring(TAG.length()));
                }
            }

            if (owner == null && i.getOwner() instanceof ServerPlayer p) {
                owner = p.getUUID();
            }

            if (owner != null) {
                LostFound d = get(level.getServer());
                List<ItemStack> l = d.items.computeIfAbsent(owner, k -> new ArrayList<>());
                l.add(i.getItem().copy());
                while (l.size() > MAX) {
                    l.remove(0);
                }

                d.setDirty();
            }
        }
    }

    static int count(ServerPlayer p) {
        List<ItemStack> l = get(p.level().getServer()).items.get(p.getUUID());
        return l == null ? 0 : l.size();
    }

    static String take(ServerPlayer p, int max) {
        LostFound d = get(p.level().getServer());
        List<ItemStack> l = d.items.get(p.getUUID());
        if (l == null || l.isEmpty()) {
            return "Для вас ничего нет.";
        }

        int n = 0;
        while (n < max && !l.isEmpty()) {
            BankService.give(p, l.remove(l.size() - 1));
            n++;
        }

        d.setDirty();
        return l.isEmpty() ? "Вот всё, что нашли. Не теряйте больше!" : "Держите. Осталось ещё " + l.size() + " — приходите с пустыми карманами.";
    }
}
