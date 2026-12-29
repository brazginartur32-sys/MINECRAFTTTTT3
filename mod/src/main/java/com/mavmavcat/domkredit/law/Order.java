package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.diia.Fines;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.ResidentEntity;
import com.mavmavcat.domkredit.rail.CityNpcEntity;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.road.Zones;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Порядок за пределами домов из каталога: деревни, улицы, поля, люди и чужие коты.
 * Видели — берут сразу или по горячим следам; не видели — следствие ищет само и находит не всегда.
 */
public final class Order {
    /** Дело без свидетелей: кто, что натворил, когда решится. */
    private record Trace(UUID who, String what, long due, int chance) {
    }

    private static final List<Trace> TRACES = new ArrayList<>();
    /** За что уже выписали и до какого такта за это же не цепляются. */
    private static final Map<String, Integer> REST = new HashMap<>();
    /** Счётчики: сломано в деревне, обобрано грядок, секунд с оружием, секунд с пассажиром поневоле, секунд лихачества. */
    private static final Map<UUID, int[]> COUNT = new HashMap<>();
    private static final int BLOCKS = 0;
    private static final int CROPS = 1;
    private static final int ARMED = 2;
    private static final int RIDER = 3;
    private static final int FAST = 4;
    private static final int FADE = 5;

    private Order() {
    }

    static void reset() {
        TRACES.clear();
        REST.clear();
        COUNT.clear();
    }

    private static int[] count(ServerPlayer p) {
        return COUNT.computeIfAbsent(p.getUUID(), k -> new int[6]);
    }

    /** true — за это сейчас уже спрашивали. */
    private static boolean rested(ServerPlayer p, String what, int ticks) {
        int now = p.level().getServer().getTickCount();
        String key = p.getUUID() + what;
        if (REST.getOrDefault(key, -1) > now) {
            return true;
        }

        REST.put(key, now + ticks);
        return false;
    }

    private static boolean out(ServerPlayer p) {
        return p.isCreative() || p.isSpectator() || LawService.jailed(p) || Custody.busy(p);
    }

    /** Тяжкое в творческом режиме: законы молчат, но об этом хотя бы сказано. */
    private static boolean god(ServerPlayer p) {
        if (p.isCreative() && !rested(p, "творческий", 3600)) {
            ModChat.send(p, LawService.police("Вы в творческом режиме, поэтому закон вас не видит. Чтобы отвечать по-настоящему: /gamemode survival"));
        }

        return out(p);
    }

    // ------------------------------------------------------------------ чьё это

    static boolean village(ServerLevel level, BlockPos pos) {
        return level.structureManager().getStructureWithPieceAt(pos, StructureTags.VILLAGE).isValid();
    }

    /** Дом, стройка или улица, где игрок не хозяин. */
    private static boolean foreign(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.level();
        if (LawService.home(p, pos)) {
            return false;
        }

        if (village(level, pos) || level == level.getServer().overworld() && Zones.near(Zones.active(), pos.getX(), pos.getZ(), 2) != null) {
            return true;
        }

        // участок, вокзал, стоянка, чужой двор: где рядом люди, там и чужое
        return !level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(20.0, 8.0, 20.0), e -> e instanceof AbstractVillager || e instanceof ModNpc).isEmpty();
    }

    /** Есть чему гореть: дерево, шерсть, забор — а не камень посреди двора. */
    private static boolean burns(ServerLevel level, BlockPos pos) {
        for (BlockPos q : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 2, 1))) {
            BlockState s = level.getBlockState(q);
            if (s.ignitedByLava() && !s.canBeReplaced() && !s.is(net.minecraft.tags.BlockTags.LEAVES)) {
                return true;
            }
        }

        return false;
    }

    /** Кто это видел: жители, прохожие и просто соседи с окнами на улицу. */
    private static LivingEntity witness(ServerPlayer p, BlockPos at, Entity victim, double far) {
        LivingEntity best = null;
        for (LivingEntity e : p.level().getEntitiesOfClass(
            LivingEntity.class, p.getBoundingBox().inflate(far, 9.0, far),
            q -> q != victim && q.isAlive() && !q.isSleeping() && (q instanceof AbstractVillager v && !v.isBaby() || q instanceof ResidentEntity || q instanceof CityNpcEntity)
        )) {
            if (e.hasLineOfSight(p) && (best == null || e.distanceTo(p) < best.distanceTo(p))) {
                best = e;
            }
        }

        return best;
    }

    // ------------------------------------------------------------------ дело

    /** Натворил. victim — потерпевший (или null), seconds — запас на розыск. */
    static void deed(ServerPlayer p, String charge, BlockPos at, Entity victim) {
        if (out(p)) {
            return;
        }

        String what = loot(charge);
        if (rested(p, what, 500)) {
            return;
        }

        if (President.is(p)) {
            LawService.charge(p, what, true, 3);
            return;
        }

        if (!Country.away(p) && LawService.redhanded(p, what)) {
            return;
        }

        LivingEntity w = witness(p, at, victim, 26.0);
        if (w == null && victim instanceof AbstractVillager v && v.isAlive()) {
            // пострадавший жив — сам и заявит
            w = v;
        }

        if (w != null) {
            shout(p, w, Lines.pick(p, "order.saw"));
            LawService.charge(p, what, true, 3);
            Beat.heard(p, w);
        } else {
            long due = p.level().getServer().getTickCount() + 200L + p.getRandom().nextInt(300);
            TRACES.add(new Trace(p.getUUID(), what, due, Crime.weight(what) >= 4.0 ? 100 : 80));
            ModChat.send(p, LawService.police("Поступил сигнал: " + what + ". Свидетелей нет, но следователь уже собирает следы."));
            p.displayClientMessage(Component.literal("Свидетелей не видно. Но следы-то остались…").withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** Под сиреной кража и погром — уже мародёрство. */
    private static String loot(String what) {
        return (what.equals(Crime.THEFT) || what.equals(Crime.BREAKING)) && WarService.alert(false) ? Crime.LOOT : what;
    }

    private static void shout(ServerPlayer p, LivingEntity w, String text) {
        if (w instanceof ModNpc n) {
            n.sayTo(p, text);
        } else {
            ModChat.send(p, Component.literal("[Житель] ").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD).append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
        }
    }

    /** Мелочь без суда: протокол и штраф в Дії. */
    private static void ticket(ServerPlayer p, int amount, String ua, String text) {
        if (President.is(p)) {
            ModChat.send(p, LawService.police("Инспектор узнал вас, отдал честь и порвал квитанцию. Но записал: " + text));
            PresidentData.get(p.level().getServer()).rate(-1);
            return;
        }

        Fines.give(p, amount, Fines.POLICE, ua);
        ModChat.send(p, LawService.police(text + " Штраф " + Wallet.text(p, amount) + " — в Дії."));
    }

    private static void hint(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.YELLOW), true);
    }

    // ------------------------------------------------------------------ руками

    /** Сломал блок не в доме из каталога и не в городе. */
    static void broke(ServerPlayer p, BlockPos pos, BlockState state) {
        if (out(p)) {
            return;
        }

        boolean crop = state.getBlock() instanceof CropBlock;
        ServerLevel level = p.level();
        if (!village(level, pos) || LawService.home(p, pos)) {
            return;
        }

        int[] c = count(p);
        if (crop) {
            c[CROPS]++;
            if (c[CROPS] == 3) {
                hint(p, "Это чужая грядка. Хозяин считает морковки по вечерам (ст. 188).");
            } else if (c[CROPS] >= 9) {
                c[CROPS] = 0;
                if (witness(p, pos, null, 24.0) != null && !rested(p, "грядка", 2400)) {
                    ticket(p, 32, "Збирання чужого врожаю.", "Ст. 188 «Огород не твой»: собрали чужой урожай.");
                }
            }

            return;
        }

        // дорожки, трава и цветы — ничьи; стены, крыши, двери и мебель — чьи-то
        if (state.is(net.minecraft.tags.BlockTags.DIRT) || state.is(net.minecraft.tags.BlockTags.FLOWERS) || state.is(net.minecraft.tags.BlockTags.LEAVES) || state.is(net.minecraft.tags.BlockTags.REPLACEABLE)
            || state.is(Blocks.DIRT_PATH) || state.is(Blocks.GRAVEL) || state.is(net.minecraft.tags.BlockTags.FIRE) || state.is(net.minecraft.tags.BlockTags.SAND)) {
            return;
        }

        c[BLOCKS]++;
        if (c[BLOCKS] == 3) {
            LivingEntity w = witness(p, pos, null, 20.0);
            if (w != null) {
                shout(p, w, Lines.pick(p, "order.warn"));
            } else {
                hint(p, "Это чужой дом, а не склад стройматериалов.");
            }
        } else if (c[BLOCKS] >= 8) {
            c[BLOCKS] = 0;
            deed(p, Crime.BREAKING, pos, null);
        }
    }

    /** Огонь, лава, динамит и чужие сундуки там, где живут люди. */
    static void used(ServerPlayer p, BlockPos pos, ItemStack held, boolean chest) {
        boolean lava = held.is(Items.LAVA_BUCKET);
        boolean fire = held.is(Items.FLINT_AND_STEEL) || held.is(Items.FIRE_CHARGE);
        if (!lava && !fire && !chest || out(p) && !p.isCreative()) {
            return;
        }

        Block on = p.level().getBlockState(pos).getBlock();
        if (fire && (on == Blocks.CAMPFIRE || on == Blocks.SOUL_CAMPFIRE || on == Blocks.NETHERRACK || on == Blocks.OBSIDIAN || on == Blocks.CANDLE)) {
            return;
        }

        if (!foreign(p, pos) || (chest ? out(p) : god(p))) {
            return;
        }

        if (chest) {
            if (village(p.level(), pos)) {
                if (rested(p, "сундук", 6000) || WarService.alert(false)) {
                    deed(p, Crime.THEFT, pos, null);
                } else {
                    hint(p, "Это чужой сундук (ст. 185). Откроете ещё один — это уже кража.");
                }
            }
        } else if (lava || burns(p.level(), pos)) {
            deed(p, lava ? Crime.LAVA : Crime.ARSON, pos, null);
        }
    }

    /** Ударил жителя деревни. */
    static void punched(ServerPlayer p, Entity who) {
        if (out(p) || Country.away(p) || !(who instanceof AbstractVillager v) || !v.isAlive()) {
            return;
        }

        if (rested(p, "удар", 700)) {
            deed(p, Crime.ASSAULT, v.blockPosition(), v);
        } else if (President.is(p) || !LawService.redhanded(p, Crime.ASSAULT)) {
            // задеть локтем может каждый; второй раз — уже не локоть
            shout(p, v, Lines.pick(p, "order.punch"));
        }
    }

    /** Убил. */
    public static void killed(ServerPlayer p, Entity who) {
        if (who instanceof AbstractVillager ? god(p) : out(p)) {
            return;
        }

        if (who instanceof AbstractVillager) {
            Street.fight(p, who);
            REST.remove(p.getUUID() + Crime.MURDER);
            deed(p, Crime.MURDER, who.blockPosition(), who);
        } else if (who instanceof AbstractGolem && village(p.level(), who.blockPosition())) {
            deed(p, Crime.COP, who.blockPosition(), who);
        } else if (who instanceof TamableAnimal t && (t.isTame() ? t.getOwnerReference() == null || !p.getUUID().equals(t.getOwnerReference().getUUID()) : village(p.level(), who.blockPosition()))) {
            deed(p, Crime.PET, who.blockPosition(), who);
        }
    }

    /** Рвануло. who — чья взрывчатка. */
    static void blast(ServerPlayer p, ServerLevel level, BlockPos at) {
        if (p.level() != level || out(p) || LawService.home(p, at)) {
            return;
        }

        boolean near = village(level, at) || !level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at).inflate(16.0), e -> e instanceof AbstractVillager || e instanceof ResidentEntity).isEmpty();
        if (near) {
            deed(p, Crime.STREET, at, null);
        }
    }

    // ------------------------------------------------------------------ раз в секунду

    static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        for (Iterator<Trace> i = TRACES.iterator(); i.hasNext();) {
            Trace t = i.next();
            if (now < t.due) {
                continue;
            }

            i.remove();
            ServerPlayer p = server.getPlayerList().getPlayer(t.who);
            if (p == null || LawService.jailed(p)) {
                continue;
            }

            if (p.getRandom().nextInt(100) < t.chance) {
                ModChat.send(p, LawService.police(Lines.pick(p, "order.found", "статья", t.what)));
                LawService.charge(p, t.what, false, 1 + p.getRandom().nextInt(2));
            } else {
                ModChat.send(p, Component.literal("[Новости] ").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD).append(Component.literal(Lines.pick(p, "order.lost", "статья", t.what)).withStyle(ChatFormatting.GRAY)));
            }
        }

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!out(p) && !Country.away(p)) {
                second(p, (int)(now / 20L));
            }
        }
    }

    private static void second(ServerPlayer p, int now) {
        int[] c = count(p);
        if (++c[FADE] >= 90) {
            // давно ничего не трогал — забыли
            c[FADE] = 0;
            c[BLOCKS] = Math.max(0, c[BLOCKS] - 2);
            c[CROPS] = Math.max(0, c[CROPS] - 2);
        }

        armed(p, c);
        rider(p, c);
        fast(p, c);
    }

    private static boolean weapon(ItemStack s) {
        return s.is(ItemTags.SWORDS) || s.is(Items.BOW) || s.is(Items.CROSSBOW) || s.is(Items.TRIDENT) || s.is(Items.MACE) || s.is(Items.TNT) || s.is(ItemTags.SPEARS);
    }

    /** Меч наголо перед нарядом: просят убрать, потом просят громче. */
    private static void armed(ServerPlayer p, int[] c) {
        if (!weapon(p.getMainHandItem()) || WarService.alert(false) || President.is(p)) {
            c[ARMED] = 0;
            return;
        }

        ModNpc cop = Eyes.cop(p, 11.0);
        if (cop == null || Campus.inside(p.level().getServer(), p.getBlockX(), p.getBlockZ())) {
            c[ARMED] = Math.max(0, c[ARMED] - 1);
            return;
        }

        c[ARMED]++;
        if (c[ARMED] == 2) {
            cop.sayTo(p, Lines.pick(p, "order.arms"));
            hint(p, "Уберите оружие из рук (ст. 296)");
        } else if (c[ARMED] == 8) {
            cop.sayTo(p, Lines.pick(p, "order.arms.last"));
            hint(p, "Последнее предупреждение: уберите оружие!");
        } else if (c[ARMED] >= 13) {
            c[ARMED] = 0;
            deed(p, Crime.WEAPON, p.blockPosition(), null);
        }
    }

    /** Житель в лодке или вагонетке: экскурсия, пока он не попросится обратно. */
    private static void rider(ServerPlayer p, int[] c) {
        Entity v = p.getVehicle();
        Entity guest = v == null ? null : v.getPassengers().stream().filter(e -> e instanceof Villager).findFirst().orElse(null);
        if (guest == null) {
            c[RIDER] = Math.max(0, c[RIDER] - 1);
            return;
        }

        c[RIDER]++;
        if (c[RIDER] == 5) {
            shout(p, (LivingEntity)guest, Lines.pick(p, "order.boat"));
            hint(p, "Человек не груз: высадите пассажира (ст. 146)");
        } else if (c[RIDER] == 20) {
            shout(p, (LivingEntity)guest, Lines.pick(p, "order.boat.last"));
        } else if (c[RIDER] >= 34) {
            c[RIDER] = 0;
            deed(p, Crime.KIDNAP, p.blockPosition(), guest);
        }
    }

    /** Камера на улице, где живут люди: «письмо счастья» приходит само. */
    private static void fast(ServerPlayer p, int[] c) {
        if (!(p.getVehicle() instanceof CarEntity car) || car.getControllingPassenger() != p || Math.abs(car.speed()) < 0.62F) {
            c[FAST] = 0;
            return;
        }

        int people = p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(14.0, 6.0, 14.0), e -> e instanceof AbstractVillager || e instanceof ResidentEntity).size();
        c[FAST] = people >= 2 ? c[FAST] + 1 : 0;
        if (c[FAST] >= 2 && !rested(p, "скорость", 4800)) {
            c[FAST] = 0;
            ticket(p, 32, "Перевищення швидкості у населеному пункті.", "Ст. 286 «Педаль не в пол»: камера сняла вас среди пешеходов. Фото удачное, скорость — нет.");
        }
    }

    // ------------------------------------------------------------------ тишина

    /** Шумел ночью: блок нот, колокол, рог или салют под чужими окнами. */
    static void noise(ServerPlayer p, BlockPos at) {
        long h = Math.floorMod(com.mavmavcat.domkredit.bank.BankService.now(p.level().getServer()), 24000L);
        if (out(p) || Country.away(p) || h < 15000L || h > 23000L || WarService.alert(false) || State.quiet(p.level().getServer())) {
            return;
        }

        LivingEntity w = null;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at).inflate(22.0, 8.0, 22.0), q -> q instanceof AbstractVillager || q instanceof ResidentEntity)) {
            w = w == null || e.distanceToSqr(p) < w.distanceToSqr(p) ? e : w;
        }

        if (w == null) {
            return;
        }

        if (!rested(p, "шум", 200)) {
            int now = p.level().getServer().getTickCount();
            String key = p.getUUID() + "ночь";
            if (REST.getOrDefault(key, -1) > now) {
                REST.remove(key);
                ticket(p, 24, "Порушення тиші вночі.", "Ст. 173 «Тишина после десяти»: концерт под окнами. Соседи голосовали единогласно.");
            } else {
                REST.put(key, now + 1200);
                shout(p, w, Lines.pick(p, "order.noise"));
                hint(p, "Ночь: люди спят. Ещё раз — и протокол (ст. 173)");
            }
        }
    }

    /** Проверка: забыть, за что уже спрашивали. */
    public static void debugRest() {
        reset();
    }

    /** Проверка: сколько дел без свидетелей ждёт. */
    public static int debugTraces() {
        return TRACES.size();
    }
}
