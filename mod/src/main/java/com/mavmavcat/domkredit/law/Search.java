package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Обыск и склад изъятого. Забирают всё: карманы, броню, вторую руку. Законное лежит на складе и возвращается на свои места,
 * когда человек выходит на свободу; наличные сразу уходят на карту; взрывчатка и всё для поджога — вещдок, назад не отдают
 * и записывают в дело. Оружие вернут, если задержан не за нападение.
 */
public final class Search extends SavedData {
    /** Что нашли — биты в деле (LawData.Record.found). */
    public static final int BLAST = 1;
    public static final int FIRE = 2;
    public static final int WEAPON = 4;

    /** Вещь и карман, в котором она лежала. */
    record Kept(int slot, ItemStack stack) {
        static final Codec<Kept> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("slot").forGetter(Kept::slot), ItemStack.CODEC.fieldOf("item").forGetter(Kept::stack)).apply(i, Kept::new));
    }

    public static final Codec<Search> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Kept.CODEC.listOf()).xmap(Search::new, d -> d.items);
    public static final SavedDataType<Search> TYPE = new SavedDataType<>("domkredit_search", Search::new, CODEC, null);
    private final Map<UUID, List<Kept>> items = new HashMap<>();

    /** Протокол: что на склад, что в печь, сколько наличных на карту. */
    static final class Protocol {
        final List<ItemStack> kept = new ArrayList<>();
        final List<ItemStack> gone = new ArrayList<>();
        String cash = "";
        int found;

        boolean empty() {
            return this.kept.isEmpty() && this.gone.isEmpty() && this.cash.isEmpty();
        }
    }

    public Search() {
    }

    private Search(Map<UUID, List<Kept>> saved) {
        saved.forEach((k, v) -> this.items.put(k, new ArrayList<>(v)));
    }

    private static Search get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    private static List<Kept> of(ServerPlayer p) {
        return get(p.level().getServer()).items.getOrDefault(p.getUUID(), List.of());
    }

    // ------------------------------------------------------------------ что нельзя

    /** Насколько вещь запрещённая: 0 — обычная. */
    static int kind(ItemStack s) {
        if (s.is(Items.TNT) || s.is(Items.TNT_MINECART) || s.is(Items.END_CRYSTAL) || s.is(Items.GUNPOWDER)) {
            return BLAST;
        } else if (s.is(Items.FLINT_AND_STEEL) || s.is(Items.FIRE_CHARGE) || s.is(Items.LAVA_BUCKET)) {
            return FIRE;
        } else if (s.is(ItemTags.SWORDS) || s.is(ItemTags.SPEARS) || s.is(Items.BOW) || s.is(Items.CROSSBOW) || s.is(Items.TRIDENT) || s.is(Items.MACE)) {
            return WEAPON;
        }

        return 0;
    }

    /** Вещдок: не вернут. Оружие — только если задержан за нападение. */
    private static boolean evidence(int kind, String charge) {
        return kind == BLAST || kind == FIRE || kind == WEAPON && (charge.equals(Crime.ASSAULT) || charge.equals(Crime.COP));
    }

    /** Несёт ли при себе взрывчатку, хоть бы и в ящике. */
    static boolean carries(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (kind(s) == BLAST) {
                return true;
            }

            ItemContainerContents c = s.get(DataComponents.CONTAINER);
            if (c != null && c.stream().anyMatch(q -> kind(q) == BLAST)) {
                return true;
            }
        }

        return false;
    }

    /** Из ящиков и мешков запрещённое тоже вынимают. */
    private static void gut(ItemStack box, String charge, Protocol out) {
        ItemContainerContents c = box.get(DataComponents.CONTAINER);
        if (c != null) {
            List<ItemStack> left = new ArrayList<>();
            boolean any = false;
            for (ItemStack s : c.stream().toList()) {
                ItemStack q = s.copy();
                int kind = kind(q);
                if (!q.isEmpty() && evidence(kind, charge)) {
                    out.gone.add(q);
                    out.found |= kind;
                    left.add(ItemStack.EMPTY);
                    any = true;
                } else {
                    left.add(q);
                }
            }

            if (any) {
                box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(left));
            }
        }

        BundleContents b = box.get(DataComponents.BUNDLE_CONTENTS);
        if (b != null && !b.isEmpty()) {
            List<ItemStack> left = new ArrayList<>();
            boolean any = false;
            for (ItemStack q : b.itemsCopy()) {
                int kind = kind(q);
                if (evidence(kind, charge)) {
                    out.gone.add(q);
                    out.found |= kind;
                    any = true;
                } else {
                    left.add(q);
                }
            }

            if (any) {
                box.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(left));
            }
        }
    }

    // ------------------------------------------------------------------ изъять

    /** Забрать всё. food — и еду тоже: пайку, выданную в камере и колонии, оставляют. */
    static Protocol take(ServerPlayer p, boolean food) {
        MinecraftServer server = p.level().getServer();
        LawData.Record r = Custody.rec(p);
        Protocol out = new Protocol();
        r.searched = true;
        if (p.isCreative()) {
            Custody.dirty(p);
            return out;
        }

        p.closeContainer();
        out.cash = Wallet.seize(p);
        List<Kept> l = get(server).items.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        String charge = r.charge.isEmpty() ? r.wanted : r.charge;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isEmpty() || !food && s.has(DataComponents.FOOD)) {
                continue;
            }

            ItemStack q = s.copy();
            p.getInventory().setItem(i, ItemStack.EMPTY);
            int kind = kind(q);
            if (evidence(kind, charge)) {
                out.gone.add(q);
                out.found |= kind;
                continue;
            }

            gut(q, charge, out);
            out.found |= kind;
            out.kept.add(q);
            l.add(new Kept(i, q.copy()));
        }

        p.getInventory().setChanged();
        p.containerMenu.broadcastChanges();
        if (l.isEmpty()) {
            get(server).items.remove(p.getUUID());
        }

        get(server).setDirty();
        r.found |= out.found;
        if ((out.found & BLAST) != 0 && charge.equals(Crime.BLAST) || (out.found & FIRE) != 0 && charge.equals(Crime.ARSON)) {
            // нашли то самое — отпираться уже нечем
            r.evidence = 3;
        }

        if (!Crime.petty(r) && r.stage != LawData.Record.COLONY) {
            Campus.want(server);
        }

        Custody.dirty(p);
        return out;
    }

    /** Без сцены: просто протокол в чат. */
    static void quiet(ServerPlayer p, boolean food) {
        Protocol got = take(p, food);
        if (!got.empty()) {
            report(p, got);
        }
    }

    /**
     * Шаг сцены: достают вещи по одной, показывают, запрещённое — под конец и громко. Протокол — в чат.
     * by — кто обыскивает; food — забирать ли еду.
     */
    static void show(Scene s, Supplier<? extends ModNpc> by, boolean food) {
        show(s, by, food, false);
    }

    /** У стойки дежурного: только если до этого не обыскали. */
    static void desk(Scene s, Supplier<? extends ModNpc> by) {
        show(s, by, true, true);
    }

    /** Шмон в колонии: запрещённое из карманов — в печь и взыскание, остальное не трогают. */
    static void again(Event e, Supplier<? extends ModNpc> by) {
        List<ItemStack> bad = new ArrayList<>();
        e.run(() -> {
            for (int i = 0; i < e.p.getInventory().getContainerSize(); i++) {
                ItemStack s = e.p.getInventory().getItem(i);
                if (!s.isEmpty() && kind(s) != 0) {
                    bad.add(s.copy());
                    e.p.getInventory().setItem(i, ItemStack.EMPTY);
                }
            }

            if (bad.isEmpty()) {
                return;
            }

            ModNpc n = by.get();
            if (n != null) {
                n.setItemSlot(EquipmentSlot.MAINHAND, bad.get(0).copyWithCount(1));
                e.speak(n, e.line("search.again"));
            }

            Scene.title(e.p, Component.literal("ЗАПРЕЩЕНО").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), list(bad, 3, ChatFormatting.YELLOW), 34);
            Colony.bad(e.p, e.r, "запрещённое при себе");
        });
        e.then("изымает", 44, null, () -> bad.isEmpty());
        e.run(() -> {
            ModNpc n = by.get();
            if (!bad.isEmpty() && n != null) {
                n.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
            }
        });
    }

    private static void show(Scene s, Supplier<? extends ModNpc> by, boolean food, boolean once) {
        Protocol[] got = new Protocol[1];
        List<ItemStack> line = new ArrayList<>();
        ItemStack[] was = {ItemStack.EMPTY};
        s.then("опись", 170, () -> {
            if (once && Custody.rec(s.p).searched) {
                return;
            }

            got[0] = take(s.p, food);
            ModNpc n = by.get();
            was[0] = n == null ? ItemStack.EMPTY : n.getMainHandItem().copy();
            List<ItemStack> kept = new ArrayList<>(got[0].kept);
            // сперва то, что заметнее: телефон и ценности, потом прочее
            kept.sort((a, b) -> Integer.compare(rank(b), rank(a)));
            for (int i = 0; i < Math.min(3, kept.size()); i++) {
                line.add(kept.get(i));
            }

            List<ItemStack> gone = merge(got[0].gone);
            for (int i = 0; i < Math.min(3, gone.size()); i++) {
                line.add(gone.get(i));
            }

            Grab.act(n, Act.FRISK);
        }, () -> {
            if (got[0] == null) {
                return true;
            }

            ModNpc n = by.get();
            int k = (s.age - 1) / 16;
            if (s.age % 16 == 1 && k < line.size()) {
                ItemStack it = line.get(k);
                int kind = kind(it);
                boolean bad = got[0].gone.stream().anyMatch(q -> q.is(it.getItem())) && k >= line.size() - Math.min(3, merge(got[0].gone).size());
                if (n != null) {
                    n.setItemSlot(EquipmentSlot.MAINHAND, it.copyWithCount(1));
                    n.bubble(bad ? Lines.pick(s.p, kind == BLAST ? "search.blast" : kind == FIRE ? "search.fire" : "search.weapon") : name(it) + (it.getCount() > 1 ? ", " + it.getCount() + " шт." : "") + "…", 30);
                }

                s.sound(bad ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, bad ? 0.6F : 1.1F + k * 0.08F);
                if (bad) {
                    Scene.title(
                        s.p, Component.literal("ЗАПРЕЩЕНО").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                        Component.empty().append(it.getHoverName()).append(it.getCount() > 1 ? " ×" + it.getCount() : "").withStyle(ChatFormatting.YELLOW), 26
                    );
                }
            }

            if (s.age <= line.size() * 16) {
                return false;
            }

            if (n != null) {
                n.setItemSlot(EquipmentSlot.MAINHAND, was[0]);
                n.act(Act.STAND);
                if (got[0].empty()) {
                    n.bubble(Lines.pick(s.p, "search.none"), 40);
                }
            }

            if (!got[0].empty()) {
                report(s.p, got[0]);
            }

            return true;
        });
    }

    private static int rank(ItemStack s) {
        return s.is(ModItems.PHONE) ? 3 : s.is(Items.EMERALD) || s.is(Items.DIAMOND) || s.is(Items.GOLD_INGOT) ? 2 : s.isDamageableItem() ? 1 : 0;
    }

    static String name(ItemStack s) {
        return s.getHoverName().getString();
    }

    private static List<ItemStack> merge(List<ItemStack> l) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : l) {
            ItemStack have = null;
            for (ItemStack q : out) {
                if (ItemStack.isSameItemSameComponents(q, s)) {
                    have = q;
                }
            }

            if (have != null) {
                have.grow(s.getCount());
            } else {
                out.add(s.copy());
            }
        }

        return out;
    }

    private static MutableComponent list(List<ItemStack> l, int max, ChatFormatting color) {
        List<ItemStack> m = merge(l);
        MutableComponent c = Component.empty();
        for (int i = 0; i < Math.min(max, m.size()); i++) {
            ItemStack s = m.get(i);
            c.append(i == 0 ? "" : ", ").append(Component.empty().append(s.getHoverName()).append(s.getCount() > 1 ? " ×" + s.getCount() : "").withStyle(color));
        }

        return m.size() > max ? c.append(" и ещё " + (m.size() - max)) : c;
    }

    /** Протокол изъятия — в чат. */
    static void report(ServerPlayer p, Protocol got) {
        p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (!got.kept.isEmpty()) {
            ModChat.send(p, LawService.police("Протокол изъятия. На склад, вернут на выходе: ").append(list(got.kept, 9, ChatFormatting.WHITE)).append("."));
        }

        if (!got.cash.isEmpty()) {
            ModChat.send(p, LawService.police("Наличные " + got.cash + " зачислены на вашу карту."));
        }

        if (!got.gone.isEmpty()) {
            ModChat.send(p, LawService.police("Запрещено, назад не отдадут: ").append(list(got.gone, 9, ChatFormatting.RED)).append("."));
            String law = Code.found(got.found);
            if (!law.isEmpty()) {
                ModChat.send(p, LawService.police("В дело добавлено: " + law + "."));
            }
        }
    }

    // ------------------------------------------------------------------ склад

    /** Сколько стопок ждёт на складе. */
    public static int count(ServerPlayer p) {
        return of(p).size();
    }

    static boolean has(ServerPlayer p, Item item) {
        return stock(p, item) > 0;
    }

    /** Сколько таких вещей на складе: изумрудами оттуда можно заплатить адвокату и за ущерб. */
    public static int stock(ServerPlayer p, Item item) {
        int n = 0;
        for (Kept k : of(p)) {
            n += k.stack.is(item) ? k.stack.getCount() : 0;
        }

        return n;
    }

    /** Взять со склада: сколько получилось. */
    public static int draw(ServerPlayer p, Item item, int amount) {
        int left = amount;
        List<Kept> l = of(p);
        for (Kept k : l) {
            if (left > 0 && k.stack.is(item)) {
                int t = Math.min(left, k.stack.getCount());
                k.stack.shrink(t);
                left -= t;
            }
        }

        if (left < amount) {
            l.removeIf(k -> k.stack.isEmpty());
            get(p.level().getServer()).setDirty();
        }

        return amount - left;
    }

    /** Проверка: что на складе и что нашли. */
    public static String debug(ServerPlayer p) {
        StringBuilder b = new StringBuilder("на складе");
        for (Kept k : of(p)) {
            b.append(" [").append(k.slot).append("] ").append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(k.stack.getItem()).getPath()).append("×").append(k.stack.getCount());
        }

        int left = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            left += s.isEmpty() || s.has(DataComponents.FOOD) ? 0 : 1;
        }

        return b + "; при себе " + left + "; найдено " + Custody.rec(p).found + ", обыскан " + Custody.rec(p).searched;
    }

    /** Один телефон со склада (друг выкупил). */
    static boolean phone(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        int n = draw(p, ModItems.PHONE, 64) + r.phones;
        r.phones = 0;
        if (n > 0) {
            BankService.give(p, new ItemStack(ModItems.PHONE, n));
        }

        return n > 0;
    }

    /** Вернуть всё: по тем же карманам, броню — на тело. Что сказать об этом; пусто — нечего было возвращать. */
    static String giveBack(ServerPlayer p) {
        Search d = get(p.level().getServer());
        List<Kept> l = d.items.remove(p.getUUID());
        d.setDirty();
        LawData.Record r = Custody.rec(p);
        int n = 0;
        if (r.phones > 0) {
            // изъято ещё в прошлых версиях
            BankService.give(p, new ItemStack(ModItems.PHONE, r.phones));
            n += r.phones;
            r.phones = 0;
        }

        if (l != null) {
            List<ItemStack> rest = new ArrayList<>();
            for (Kept k : l) {
                n++;
                if (p.isAlive() && k.slot >= 0 && k.slot < p.getInventory().getContainerSize() && p.getInventory().getItem(k.slot).isEmpty()) {
                    p.getInventory().setItem(k.slot, k.stack);
                } else {
                    rest.add(k.stack);
                }
            }

            for (ItemStack s : rest) {
                BankService.give(p, s);
            }

            p.getInventory().setChanged();
        }

        return n == 0 ? "" : " Вещи со склада вернули.";
    }
}
