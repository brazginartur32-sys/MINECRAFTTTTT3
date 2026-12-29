package com.mavmavcat.domkredit.law;

import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.diia.DiiaService;
import com.mavmavcat.domkredit.entity.GuardEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.entity.ResidentEntity;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.work.SaleService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

public final class LawService {
    private static final long SEC = 20L;
    private static final long DAY = 24000L;
    private static final BlockPos JAIL = new BlockPos(0, 300, 0);
    private static final BlockPos[] CELLS = new BlockPos[]{JAIL.offset(2, 1, 2), JAIL.offset(2, 1, 6)};
    private static final String[] GUARD_NAMES = new String[]{"Дмитренко", "Остапчук"};
    private static final Map<Integer, HouseArea> AREAS = new HashMap<>();
    private static final Map<Integer, List<BlockPos>> CRATERS = new HashMap<>();
    private static Map<Entity, BlockPos> fuses = new HashMap<>();
    /** Кто бегал от наряда или дрался с ним. */
    private static final Map<UUID, Long> FLED = new HashMap<>();
    /** Сигнализация дома банка: когда сработала для этого игрока. */
    private static final Map<UUID, long[]> ALARM = new HashMap<>();
    /** Во что оценивают сломанный блок чужого дома. */
    private static final int BLOCK_PRICE = 8;
    private static final Map<UUID, Long> RESISTED = new HashMap<>();
    private static long guardSaidAt = -99999L;
    private static int guardLine = -1;
    private static final String[] LET_IN_DAY = new String[]{
        "Кто там? А, заходите в гости! Только ненадолго.", "Открыто! Проходите, чай как раз вскипел.", "Добрый день! Заходите, только обувь вытирайте."
    };
    private static final String[] LET_IN_NIGHT = new String[]{
        "Кто там так поздно? А, это вы… Заходите, но ненадолго.", "Ночь на дворе… Ладно, заходите, только тихо."
    };
    private static final String[] REFUSE_DAY = new String[]{
        "Не сейчас, я занят. Приходите в другой раз.", "Извините, я не принимаю гостей сегодня.", "Мне некогда, зайдите попозже."
    };
    private static final String[] REFUSE_NIGHT = new String[]{
        "Ночь на дворе! Никого не принимаю.", "Все спят! Приходите утром.", "Я уже лёг. Уходите, пожалуйста."
    };
    private static final String[] WARN = new String[]{
        "Эй! Вы кто такой?! Это мой дом — выйдите сейчас же, или я вызову полицию!",
        "Что вы делаете в моём доме?! Немедленно выйдите!",
        "Я вас не звал! Уходите, пока я не позвонил в полицию!"
    };
    private static final String[] AGAIN = new String[]{
        "Опять вы?! Всё, я звоню в полицию!", "Снова?! Алло, полиция? Ко мне опять вломились!", "Да сколько можно! Вызываю полицию!"
    };
    private static final String[] STAY = new String[]{
        "Вы всё ещё здесь?! Всё, вызываю полицию!", "Я же просил уйти! Алло, полиция?", "Ну всё, моё терпение кончилось — звоню в полицию!"
    };
    private static final Set<Integer> LEGACY_CHECKED = new HashSet<>();
    private static final Map<UUID, LawService.Invite> INVITES = new HashMap<>();
    private static final Map<UUID, LawService.Trespass> TRESPASS = new HashMap<>();
    private static final Map<UUID, Long> KNOCK_COOLDOWN = new HashMap<>();
    private static final List<LawService.Knock> KNOCKS = new ArrayList<>();
    private static final List<LawService.Case> CASES = new ArrayList<>();
    private static final Map<Integer, Integer> DAMAGE = new HashMap<>();
    private static final Map<Integer, LawService.Blast> BLASTS = new HashMap<>();
    private static final List<LawService.Close> CLOSE = new ArrayList<>();

    private LawService() {
    }

    private static String pick(ServerPlayer p, String[] lines) {
        return lines[p.getRandom().nextInt(lines.length)];
    }

    public static void reset() {
        AREAS.clear();
        LEGACY_CHECKED.clear();
        INVITES.clear();
        TRESPASS.clear();
        KNOCK_COOLDOWN.clear();
        KNOCKS.clear();
        CASES.clear();
        DAMAGE.clear();
        BLASTS.clear();
        CLOSE.clear();
        RESISTED.clear();
        FLED.clear();
        ALARM.clear();
        Custody.reset();
        Campus.reset();
        Rada.reset();
        Colony.reset();
        Court.reset();
        CRATERS.clear();
        fuses = new HashMap<>();
        guardSaidAt = -99999L;
        guardLine = -1;
    }

    public static void forget(int houseId) {
        AREAS.remove(houseId);
        DAMAGE.remove(houseId);
    }

    /** Сколько игровых дней даётся на оплату штрафов из Дії до розыска. */
    public static final int DIIA_FINE_DAYS = 3;
    private static final java.util.Set<java.util.UUID> REMINDED = new java.util.HashSet<>();

    /** Разыскиваемый гуляет в комендантский час: патруль комендатуры узнал и вызвал наряд. */
    public static void noticed(ServerPlayer p) {
        LawData.Record r = LawData.get(p.level().getServer()).record(p.getUUID());
        long soon = now(p.level().getServer()) + 160L;
        if (r.nextPatrol > soon + 200L && !Patrol.active(p.getUUID())) {
            r.nextPatrol = soon;
            ModChat.send(p, police("Комендантский час, пустая улица — и вы на ней один. Патруль узнал вас и вызвал наряд."));
        }
    }

    /** Узнали по ориентировке там, где стоит пост: наряд выезжает немедленно. true — узнали только что. */
    public static boolean spotted(ServerPlayer p, String who) {
        MinecraftServer server = p.level().getServer();
        LawData.Record r = LawData.get(server).record(p.getUUID());
        if (r.jailed || r.wanted.isEmpty() || Shift.why(server) != Shift.ON || Patrol.active(p.getUUID()) || r.nextPatrol <= now(server) + 120L) {
            return false;
        }

        r.nextPatrol = now(server) + 60L;
        LawData.get(server).setDirty();
        ModChat.send(p, police(who + " сверился с ориентировкой и нажал кнопку. Наряд уже едет сюда."));
        return true;
    }

    /** Полиция уже занимается игроком (или он за решёткой): другие проверки его не трогают. */
    public static boolean busy(ServerPlayer p) {
        LawData.Record r = LawData.get(p.level().getServer()).records.get(p.getUUID());
        return r != null && (r.jailed || !r.wanted.isEmpty());
    }

    public static MutableComponent police(String text) {
        return Component.literal("[Полиция] ")
            .withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    /** Часы полиции: не прыгают от сна, поэтому сроки розыска и патрулей — только по ним, а не по BankService.now. */
    static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    private static boolean synthetic(UUID owner, int id, String buyer) {
        return owner.equals(UUID.nameUUIDFromBytes(("domkredit-buyer:" + buyer + ":" + id).getBytes()));
    }

    private static String legacyBuyer(UUID owner, int id) {
        for (String b : SaleService.BUYERS) {
            if (synthetic(owner, id, b)) {
                return b;
            }
        }

        return synthetic(owner, id, "Изумрудный банк") ? "Изумрудный банк" : "";
    }

    private static List<LawService.Sold> sold(MinecraftServer server) {
        BankData data = BankData.get(server);
        List<LawService.Sold> out = new ArrayList<>();

        for (BankData.OwnedHouse h : data.houses) {
            if (h.placed && !h.building) {
                if (h.soldTo.isEmpty() && LEGACY_CHECKED.add(h.id) && server.getPlayerList().getPlayer(h.owner) == null) {
                    String legacy = legacyBuyer(h.owner, h.id);
                    if (!legacy.isEmpty()) {
                        h.soldTo = legacy;
                        data.setDirty();
                    }
                }

                if (!h.soldTo.isEmpty()) {
                    ServerLevel level = BuildManager.levelOf(server, h);
                    if (level != null && level.isLoaded(h.origin)) {
                        HouseArea a = AREAS.computeIfAbsent(h.id, k -> HouseArea.of(level, h));
                        out.add(new LawService.Sold(h.id, HouseType.byId(h.type).title, h.soldTo, h.soldTo.equals("Изумрудный банк"), level, a, h, null));
                    }
                }
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.soldTo.isEmpty() && LEGACY_CHECKED.add(s.id) && server.getPlayerList().getPlayer(s.owner) == null) {
                String legacy = legacyBuyer(s.owner, s.id);
                if (!legacy.isEmpty()) {
                    s.soldTo = legacy;
                    data.setDirty();
                }
            }

            if (!s.soldTo.isEmpty()) {
                ServerLevel level = server.getLevel(BuildManager.dimensionKey(s.dimension));
                if (level != null && level.isLoaded(s.inside)) {
                    HouseArea a = AREAS.computeIfAbsent(s.id, k -> HouseArea.of(level, s));
                    out.add(new LawService.Sold(s.id, "Дом №" + s.number, s.soldTo, s.soldTo.equals("Изумрудный банк"), level, a, null, s));
                }
            }
        }

        return out;
    }

    private static LawService.Sold soldById(MinecraftServer server, int id) {
        for (LawService.Sold s : sold(server)) {
            if (s.id == id) {
                return s;
            }
        }

        return null;
    }

    private static LawService.Sold soldDoor(MinecraftServer server, Level level, BlockPos pos) {
        for (LawService.Sold s : sold(server)) {
            if (s.level == level && s.area.doors.contains(pos.asLong())) {
                return s;
            }
        }

        return null;
    }

    private static ResidentEntity resident(LawService.Sold s) {
        BlockPos c = s.area.center;
        ResidentEntity found = null;

        for (ResidentEntity r : s.level.getEntitiesOfClass(ResidentEntity.class, new AABB(c).inflate(64.0))) {
            if (r.houseId() == s.id) {
                if (found == null) {
                    found = r;
                } else {
                    r.discard();
                }
            }
        }

        return found;
    }

    private static void ensureResidents(MinecraftServer server) {
        for (LawService.Sold s : sold(server)) {
            if (!s.bank
                && s.area.spawn != null
                && s.level.areEntitiesLoaded(ChunkPos.asLong(s.area.spawn))
                && s.level.areEntitiesLoaded(ChunkPos.asLong(s.area.center))) {
                for (Villager v : s.level
                    .getEntitiesOfClass(
                        Villager.class,
                        new AABB(s.area.center).inflate(96.0),
                        vx -> vx.hasCustomName() && vx.getCustomName().getString().startsWith("Новый хозяин")
                    )) {
                    v.discard();
                }

                if (resident(s) == null) {
                    ResidentEntity r = ModEntities.RESIDENT.create(s.level, EntitySpawnReason.EVENT);
                    if (r != null) {
                        BlockPos p = s.area.spawn;
                        int radius = Math.max(4, Math.max(s.area.max.getX() - s.area.min.getX(), s.area.max.getZ() - s.area.min.getZ()) / 2 + 2);
                        r.setup(s.id, s.owner, p, radius);
                        r.setPos(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
                        s.level.addFreshEntity(r);
                    }
                }
            }
        }
    }

    private static boolean invited(Player p, int houseId, long now) {
        LawService.Invite i = INVITES.get(p.getUUID());
        return i != null && i.houseId == houseId && now < i.until;
    }

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && !level.isClientSide()) {
            MinecraftServer server = sp.level().getServer();
            if (jailed(sp)) {
                LawData law = LawData.get(server);
                LawData.Record rec = law.records.get(sp.getUUID());
                if (rec != null && rec.stage == LawData.Record.COLONY) {
                    return Colony.use(sp, hit.getBlockPos(), hand);
                }

                if (hand != InteractionHand.MAIN_HAND || Custody.tap(sp, hit.getBlockPos())) {
                    return InteractionResult.FAIL;
                }

                if (level.getBlockState(hit.getBlockPos()).getBlock() instanceof BedBlock && !Custody.busy(sp)) {
                    if (rec != null && rec.stage == LawData.Record.HELD) {
                        Custody.nap(sp);
                    } else if (rec != null && rec.stage == LawData.Record.JAIL && rec.jailLeft > 3) {
                        rec.jailLeft = 3;
                        law.setDirty();
                        sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false));
                        Custody.bunk(sp, "Вы уснули на нарах… и проспали до конца срока.");
                    }
                }

                return InteractionResult.FAIL;
            } else {
                BlockPos pos = hit.getBlockPos();
                BlockState state = level.getBlockState(pos);
                if (hand == InteractionHand.MAIN_HAND && !sp.isCrouching() && Rada.use(sp, pos)) {
                    return InteractionResult.SUCCESS;
                }

                if (state.is(net.minecraft.world.level.block.Blocks.IRON_DOOR) && President.is(sp) && Campus.inside(server, pos.getX(), pos.getZ()) && level == server.overworld()) {
                    // президенту открывают все двери
                    Walk.open(server.overworld(), net.minecraft.world.phys.Vec3.atBottomCenterOf(pos));
                    return InteractionResult.SUCCESS;
                }

                if (state.getBlock() instanceof DoorBlock) {
                    LawService.Sold s = soldDoor(server, level, pos);
                    if (s != null && !invited(sp, s.id, now(server)) && !inside(sp, s)) {
                        sp.displayClientMessage(
                            Component.literal("Заперто: это чужой дом. Постучите — ЛКМ по двери" + (s.bank ? "." : " — или позвоните в звонок."))
                                .withStyle(ChatFormatting.YELLOW),
                            true
                        );
                        return InteractionResult.FAIL;
                    } else {
                        return InteractionResult.PASS;
                    }
                } else {
                    if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().equals("doorbell")) {
                        for (LawService.Sold s : sold(server)) {
                            if (s.level == level && (s.area.inBox(pos) || nearDoor(s, pos))) {
                                knock(sp, s, pos);
                                break;
                            }
                        }
                    }

                    if (hand == InteractionHand.MAIN_HAND && (state.is(net.minecraft.world.level.block.Blocks.NOTE_BLOCK) || state.is(net.minecraft.world.level.block.Blocks.BELL)
                        || sp.getItemInHand(hand).is(net.minecraft.world.item.Items.FIREWORK_ROCKET))) {
                        Order.noise(sp, pos);
                    }

                    if (hand == InteractionHand.MAIN_HAND) {
                        meddle(sp, pos, sp.getItemInHand(hand), !sp.isCrouching() && level.getBlockEntity(pos) instanceof net.minecraft.world.Container);
                    }

                    return InteractionResult.PASS;
                }
            }
        } else {
            return InteractionResult.PASS;
        }
    }

    private static boolean inside(ServerPlayer p, LawService.Sold s) {
        BlockPos feet = p.blockPosition();
        return p.level() == s.level && (s.area.contains(feet) || s.area.contains(feet.above()));
    }

    private static boolean nearDoor(LawService.Sold s, BlockPos pos) {
        for (long d : s.area.doors) {
            if (BlockPos.of(d).distSqr(pos) <= 9.0) {
                return true;
            }
        }

        return false;
    }

    public static InteractionResult onAttackBlock(Player player, Level level, InteractionHand hand, BlockPos pos, Direction dir) {
        if (!(player instanceof ServerPlayer sp && !level.isClientSide())) {
            return InteractionResult.PASS;
        } else {
            if (jailed(sp)) {
                return InteractionResult.FAIL;
            }

            if (!(level.getBlockState(pos).getBlock() instanceof DoorBlock)) {
                return InteractionResult.PASS;
            }

            LawService.Sold s = soldDoor(sp.level().getServer(), level, pos);
            if (s == null) {
                return InteractionResult.PASS;
            }

            knock(sp, s, pos);
            return InteractionResult.SUCCESS;
        }
    }

    private static void knock(ServerPlayer p, LawService.Sold s, BlockPos door) {
        long now = now(p.level().getServer());
        Long last = KNOCK_COOLDOWN.get(p.getUUID());
        if (last == null || now - last >= 60L) {
            KNOCK_COOLDOWN.put(p.getUUID(), now);
            p.level().playSound(null, door, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 1.0F, 0.8F);
            p.level().playSound(null, door, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 1.0F, 0.7F);
            KNOCKS.removeIf(k -> k.player.equals(p.getUUID()));
            KNOCKS.add(new LawService.Knock(p.getUUID(), s.id, door, now + 40L + p.getRandom().nextInt(40)));
        }
    }

    private static void answer(MinecraftServer server, LawService.Knock k) {
        ServerPlayer p = server.getPlayerList().getPlayer(k.player);
        LawService.Sold s = soldById(server, k.houseId);
        if (p != null && s != null) {
            if (s.bank) {
                ModChat.send(
                    p,
                    Component.literal("[Охрана Изумрудного банка] ")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                        .append(Component.literal("Объект банка. Посторонним вход воспрещён.").withStyle(ChatFormatting.WHITE))
                );
            } else {
                ResidentEntity r = resident(s);
                if (r != null && !(r.distanceToSqr(k.door.getX(), k.door.getY(), k.door.getZ()) > 1600.0)) {
                    long day = Math.floorMod(s.level.getDayTime(), 24000L);
                    boolean night = day > 12500L && day < 23500L;
                    if (p.getRandom().nextDouble() < (night ? 0.35 : 0.75)) {
                        r.sayTo(p, pick(p, night ? LET_IN_NIGHT : LET_IN_DAY));
                        INVITES.put(p.getUUID(), new LawService.Invite(s.id, now(server) + 3600L));
                        TRESPASS.remove(p.getUUID());
                        BlockState st = s.level.getBlockState(k.door);
                        if (st.getBlock() instanceof DoorBlock && !st.getValue(BlockStateProperties.OPEN)) {
                            ((DoorBlock)st.getBlock()).setOpen(r, s.level, st, k.door, true);
                            CLOSE.add(new LawService.Close(s.level, k.door, now(server) + 200L));
                        }
                    } else {
                        r.sayTo(p, pick(p, night ? REFUSE_NIGHT : REFUSE_DAY));
                    }
                } else {
                    p.displayClientMessage(Component.literal("Никто не открывает…").withStyle(ChatFormatting.GRAY), true);
                }
            }
        }
    }

    public static String greeting(ServerPlayer p, int houseId) {
        MinecraftServer server = p.level().getServer();
        if (invited(p, houseId, now(server))) {
            return Lines.pick(p, "host.guest");
        }

        LawService.Trespass t = TRESPASS.get(p.getUUID());
        return t != null && t.houseId == houseId && t.stage > 0
            ? Lines.pick(p, "host.out")
            : Lines.pick(p, "host.hello") + " Хотите в гости — постучите в дверь.";
    }

    private static void checkTrespass(ServerPlayer p, List<LawService.Sold> sold, long now) {
        LawService.Sold in = null;
        BlockPos feet = p.blockPosition();

        for (LawService.Sold s : sold) {
            if (s.level == p.level() && (s.area.contains(feet) || s.area.contains(feet.above()))) {
                in = s;
                break;
            }
        }

        LawService.Trespass t = TRESPASS.get(p.getUUID());
        if (in == null) {
            if (t != null && t.stage == 2) {
                t.exited = true;
            }

            if (t != null && now - t.lastInside > 1800L) {
                TRESPASS.remove(p.getUUID());
            }
        } else {
            LawService.Invite inv = INVITES.get(p.getUUID());
            if (inv != null && inv.houseId == in.id) {
                if (now < inv.until) {
                    return;
                }

                if (now < inv.until + 600L) {
                    if (now - inv.until < 20L) {
                        ResidentEntity r = resident(in);
                        if (r != null) {
                            r.sayTo(p, "Спасибо, что зашли, но мне пора заниматься делами. Проводить вас к выходу?");
                        }
                    }

                    return;
                }

                INVITES.remove(p.getUUID());
            }

            if (t == null || t.houseId != in.id) {
                t = new LawService.Trespass();
                t.houseId = in.id;
                TRESPASS.put(p.getUUID(), t);
            }

            t.lastInside = now;
            LawData law = LawData.get(p.level().getServer());
            LawData.Record rec = law.record(p.getUUID());
            String who = in.bank ? "Охрана Изумрудного банка" : in.owner;
            if (t.stage < 3) {
                for (LawService.Case c : new ArrayList<>(CASES)) {
                    if (c.houseId == in.id && p.getUUID().equals(c.player)) {
                        CASES.remove(c);
                        t.stage = 3;
                        speak(p, in, in.bank ? "Это он! Охрана, держите его!" : "Это вы! Вы разгромили мой дом! Полиция уже едет!");
                        makeWanted(p, c.what, c.seconds, true, 3, c.blocks);
                        repairLater(in.id, now);
                        return;
                    }
                }
            }

            if (t.stage == 0) {
                t.stage = 1;
                t.since = now;
                if (rec.fineDue > 0L || rec.offenses >= 2) {
                    t.stage = 3;
                    speak(p, in, in.bank ? "Опять вы?! Охрана банка вызывает полицию." : pick(p, AGAIN));
                    rec.offenses++;
                    law.setDirty();
                    makeWanted(p, Crime.AGAIN, 120, true);
                    return;
                }

                speak(p, in, in.bank ? "Посторонним здесь нельзя! Немедленно покиньте объект банка." : pick(p, WARN));
                if (in.bank) {
                    siren(p, in);
                }
            } else if (t.stage == 1 && now - t.since >= 120L) {
                t.stage = 2;
                t.since = now;
                rec.offenses++;
                int fine = com.mavmavcat.domkredit.bank.Wallet.FINE * Math.min(12, 4 + 2 * (rec.offenses - 1));
                com.mavmavcat.domkredit.diia.Fines.give(p.level().getServer(), p.getUUID(), fine, com.mavmavcat.domkredit.diia.Fines.POLICE, "Незаконне проникнення в чужий дім (" + (in.bank ? "Изумрудный банк" : who) + ").", p.blockPosition(), -1);
                rec.fineAmount += fine;
                rec.fineDue = now + 24000L;
                law.setDirty();
                ModChat.send(
                    p,
                    police(
                        "По вызову "
                            + (in.bank ? "охраны Изумрудного банка" : "жильца (" + who + ")")
                            + " составлен протокол: незаконное проникновение в чужое жильё. Штраф "
                            + com.mavmavcat.domkredit.bank.Wallet.text(p, fine)
                            + " — оплатите в Дії или в участке в течение суток. Покиньте дом!"
                    )
                );
            } else if (t.stage == 2 && t.exited) {
                t.stage = 3;
                speak(p, in, in.bank ? "Опять вы?! Охрана банка вызывает полицию." : pick(p, AGAIN));
                rec.offenses++;
                law.setDirty();
                makeWanted(p, Crime.AGAIN, 120, true);
            } else if (t.stage == 2 && now - t.since >= 300L) {
                t.stage = 3;
                speak(p, in, in.bank ? "Вы не покинули объект — охрана банка вызывает полицию." : pick(p, STAY));
                makeWanted(p, Crime.TRESPASS, 90, true);
            }
        }
    }

    private static void speak(ServerPlayer p, LawService.Sold s, String line) {
        ResidentEntity r = s.bank ? null : resident(s);
        if (r != null) {
            r.sayTo(p, line);
        } else {
            ModChat.send(
                p,
                Component.literal("[Охрана Изумрудного банка] ")
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                    .append(Component.literal(line).withStyle(ChatFormatting.WHITE))
            );
        }
    }

    public static void assault(ServerPlayer p, ResidentEntity r) {
        if (!jailed(p)) {
            LawData.Record rec = LawData.get(p.level().getServer()).record(p.getUUID());
            if (!rec.wanted.equals(Crime.ASSAULT)) {
                r.sayTo(p, "Помогите! Полиция!");
            }

            Street.fight(p, r);
            makeWanted(p, Crime.ASSAULT, 150, true);
            if (!onSight(p, Crime.ASSAULT)) {
                Beat.heard(p, r);
            }
        }
    }

    /** Взяли с поличным: «наряд в пути» писать поздно, он уже держит за рукав. */
    private static void caught(ServerPlayer p, String what) {
        here = true;
        try {
            makeWanted(p, what, 150, true, 3, 0);
        } finally {
            here = false;
        }
    }

    private static boolean here;

    /** Дело по статьям вне домов из каталога ({@link Order}). */
    static void charge(ServerPlayer p, String what, boolean hot, int evidence) {
        makeWanted(p, what, Crime.petty(what) ? 90 : 180, hot, evidence, 0);
    }

    static boolean redhanded(ServerPlayer p, String what) {
        return onSight(p, what);
    }

    /** Здесь чей-то дом из каталога. */
    static boolean foreignHouse(ServerPlayer p, BlockPos pos) {
        return soldAt(p, pos) != null;
    }

    /** Его ли это дом: купленный, свой или построенный им самим. */
    static boolean home(ServerPlayer p, BlockPos pos) {
        MinecraftServer server = p.level().getServer();
        return DiiaService.ownHome(server, BankData.get(server), p.getUUID(), pos);
    }

    /** Полиция видела это своими глазами: заявления не ждут, берут на месте. */
    private static boolean onSight(ServerPlayer p, String what) {
        if (p.isCreative() || p.isSpectator() || jailed(p) || Custody.busy(p) || Shift.alarm()) {
            return false;
        }

        ModNpc cop = Eyes.cop(p, 26.0);
        if (cop == null) {
            return false;
        }

        caught(p, what);
        Beat.strike(p, cop);
        return true;
    }

    /** Ударил того, кто при исполнении: дежурного, солдата на посту, следователя, бригаду у воронки. */
    public static void hitStaff(ServerPlayer p, com.mavmavcat.domkredit.entity.OfficerEntity o) {
        if (jailed(p) || p.isCreative() || Custody.busy(p) || o.isPuppet() || o.slot >= 200) {
            return;
        }

        if (com.mavmavcat.domkredit.rail.Country.away(p)) {
            Abroad.hit(p, o);
            return;
        }

        boolean badge = Eyes.police(o);
        makeWanted(p, badge ? Crime.COP : Crime.ASSAULT, 150, true);
        if (badge && !Shift.alarm()) {
            Beat.strike(p, o);
        } else if (!onSight(p, Crime.ASSAULT)) {
            o.sayTo(p, Lines.pick(p, "beat.victim"));
        }
    }

    public static boolean onBreak(Level level, Player player, BlockPos pos, BlockState state, BlockEntity be) {
        if (!(player instanceof ServerPlayer sp && !level.isClientSide())) {
            return true;
        } else {
            if (jailed(sp)) {
                return false;
            }

            if (!sp.isCreative() && level == sp.level().getServer().overworld() && Campus.inside(sp.level().getServer(), pos.getX(), pos.getZ())) {
                sp.displayClientMessage(Component.literal("Режимный объект: суд и колония. Ломать нельзя.").withStyle(ChatFormatting.RED), true);
                return false;
            }

            if (!sp.isCreative() && level == sp.level().getServer().overworld() && Rada.inside(sp.level().getServer(), pos.getX(), pos.getZ())) {
                sp.displayClientMessage(Component.literal(President.is(sp) ? "Это Верховная Рада. Ломать её нельзя даже вам." : "Верховная Рада: здесь ломают только стулья, и только депутаты.").withStyle(ChatFormatting.RED), true);
                return false;
            }

            for (LawService.Sold s : sold(sp.level().getServer())) {
                if (s.level == level && s.area.structure(pos, state)) {
                    if (s.bank) {
                        alarm(sp, s, Crime.BANK);
                    } else {
                        smash(sp, s);
                    }

                    return true;
                }
            }

            city(sp, pos, state);
            Order.broke(sp, pos, state);
            return true;
        }
    }

    private static LawService.Case caseOf(ServerPlayer p, int houseId) {
        for (LawService.Case c : CASES) {
            if (c.houseId == houseId && p.getUUID().equals(c.player)) {
                return c;
            }
        }

        return null;
    }

    /** Чужой дом: хозяин видит, слышит стук, а соседи замечают дыру в стене. */
    private static void smash(ServerPlayer p, LawService.Sold s) {
        openCase(p, s, Crime.BREAKING, 150, witnessed(p, s));
        LawService.Case c = caseOf(p, s.id);
        if (c == null) {
            return;
        }

        c.blocks++;
        if (c.blocks % 4 == 2) {
            Street.vandal(p);
        }

        if (c.blocks == 1) {
            ModNpc cop = Shift.alarm() || p.isCreative() ? null : Eyes.cop(p, 26.0);
            if (cop != null) {
                cop.sayTo(p, Lines.pick(p, "beat.warn"));
            }
        } else if (onSight(p, Crime.BREAKING)) {
            return;
        }

        ResidentEntity r = resident(s);
        if (!c.witness && c.blocks >= 4 && r != null && r.distanceTo(p) < 28.0F) {
            // грохот слышно и через стену
            CASES.remove(c);
            LawService.Case heard = new LawService.Case(c.player, c.houseId, c.what, now(p.level().getServer()) + 120L, true, c.seconds);
            heard.blocks = c.blocks;
            CASES.add(heard);
            r.sayTo(p, "Кто там стены ломает?! Я уже звоню в полицию!");
        } else if (!c.witness && c.blocks == 8) {
            c.due = Math.min(c.due, now(p.level().getServer()) + 300L);
            p.displayClientMessage(Component.literal("Соседи выглядывают из окон…").withStyle(ChatFormatting.YELLOW), true);
        }
    }

    /** Дом банка под сигнализацией: первый блок — предупреждение, второй — наряд. */
    private static void alarm(ServerPlayer p, LawService.Sold s, String what) {
        MinecraftServer server = p.level().getServer();
        long now = now(server);
        long[] a = ALARM.computeIfAbsent(p.getUUID(), k -> new long[]{-1L, 0L, 0L});
        if (a[0] != s.id || now - a[1] > 1200L) {
            a[0] = s.id;
            a[1] = now;
            a[2] = 0L;
        }

        a[2]++;
        boolean hit = !what.equals(Crime.BANK);
        siren(p, s);
        if (a[2] == 1L && !hit) {
            Scene.title(p, Component.literal("СИГНАЛИЗАЦИЯ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Это дом банка. Отойдите!").withStyle(ChatFormatting.YELLOW), 40);
            speak(p, s, "Сработала сигнализация! Вас видит камера. Ещё один блок — и к вам выедет наряд.");
            repairLater(s.id, now);
            return;
        }

        LawService.Case c = caseOf(p, s.id);
        if (c == null) {
            CASES.removeIf(q -> q.houseId == s.id && q.player == null);
            c = new LawService.Case(p.getUUID(), s.id, what, now + 60L, true, 150);
            c.blocks = (int)a[2];
            CASES.add(c);
            speak(p, s, "Наряд вызван! Камера сняла ваше лицо, номер дела уже заведён.");
            onSight(p, what);
        } else {
            c.blocks++;
        }

        LawData.Record rec = LawData.get(server).record(p.getUUID());
        if (!rec.wanted.isEmpty()) {
            rec.damage = Math.min(640, rec.damage + BLOCK_PRICE);
        }
    }

    private static void siren(ServerPlayer p, LawService.Sold s) {
        for (int i = 0; i < 4; i++) {
            p.level().playSound(null, s.area.center, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 2.5F, i % 2 == 0 ? 1.9F : 1.4F);
        }

        p.level().playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.6F);
    }

    private static LawService.Sold soldAt(ServerPlayer p, BlockPos pos) {
        for (LawService.Sold s : sold(p.level().getServer())) {
            if (s.level == p.level() && s.area.inBox(pos)) {
                return s;
            }
        }

        return null;
    }

    /** Чужие сундуки, огонь и лава у чужого дома. */
    private static void meddle(ServerPlayer p, BlockPos pos, ItemStack held, boolean chest) {
        boolean fire = held.is(net.minecraft.world.item.Items.FLINT_AND_STEEL) || held.is(net.minecraft.world.item.Items.FIRE_CHARGE) || held.is(net.minecraft.world.item.Items.LAVA_BUCKET);
        boolean tnt = held.is(net.minecraft.world.item.Items.TNT);
        if (p.isCreative() || !fire && !chest && !tnt) {
            return;
        }

        LawService.Sold s = soldAt(p, pos);
        if (s == null) {
            Order.used(p, pos, held, chest);
            return;
        }

        String what = fire ? Crime.ARSON : com.mavmavcat.domkredit.war.WarService.alert(false) ? Crime.LOOT : Crime.THEFT;
        if (tnt && !fire) {
            if (s.bank) {
                alarm(p, s, Crime.BANK);
            } else {
                speak(p, s, "Это что у вас, динамит?! Уберите немедленно!");
            }
        } else if (s.bank) {
            alarm(p, s, what);
        } else if (caseOf(p, s.id) == null) {
            openCase(p, s, what, fire ? 180 : 120, witnessed(p, s));
            onSight(p, what);
        }
    }

    /** Улицы и здания Штайнбурга: чинит сторож, а вандалу — сперва предупреждение, потом штраф. */
    private static void city(ServerPlayer p, BlockPos pos, BlockState state) {
        ServerLevel level = p.level();
        if (level != p.level().getServer().overworld() || !com.mavmavcat.domkredit.rail.CityLife.inCity(level, pos)) {
            return;
        }

        com.mavmavcat.domkredit.rail.CityKeeper.hurt(level, pos);
        if (p.isCreative() || !com.mavmavcat.domkredit.rail.CityKeeper.guards(level, pos, state)) {
            return;
        }

        long now = now(p.level().getServer());
        long[] a = ALARM.computeIfAbsent(p.getUUID(), k -> new long[]{-1L, 0L, 0L});
        if (a[0] != -2L || now - a[1] > 6000L) {
            a[0] = -2L;
            a[1] = now;
            a[2] = 0L;
        }

        a[2]++;
        if (a[2] == 2L || a[2] == 7L) {
            Street.vandal(p);
        }

        if (a[2] == 3L) {
            ModChat.send(p, com.mavmavcat.domkredit.rail.Country.tag("Полиция Штайнбурга", "Halt! Это городское имущество. Продолжите — выпишем штраф, а город всё равно всё починит."));
        } else if (a[2] == 10L) {
            a[2] = -40L;
            com.mavmavcat.domkredit.diia.Fines.give(p, 48, com.mavmavcat.domkredit.diia.Fines.POLICE, "Псування міського майна у Штайнбурзі.");
            ModChat.send(p, com.mavmavcat.domkredit.rail.Country.tag("Полиция Штайнбурга", "Протокол составлен: порча городского имущества, штраф " + com.mavmavcat.domkredit.bank.Wallet.text(p, 48) + ". Он уже в вашей Дії."));
        }
    }

    private static boolean witnessed(ServerPlayer p, LawService.Sold s) {
        ResidentEntity r = s.bank ? null : resident(s);
        return r != null && r.distanceTo(p) < 24.0F && r.hasLineOfSight(p);
    }

    private static boolean openCase(ServerPlayer p, LawService.Sold s, String what, int seconds, boolean witness) {
        return openCase(p, s, what, seconds, witness, false);
    }

    private static boolean openCase(ServerPlayer p, LawService.Sold s, String what, int seconds, boolean witness, boolean loud) {
        long now = now(p.level().getServer());
        if (jailed(p)) {
            repairLater(s.id, now);
            return false;
        }

        for (LawService.Case c : new ArrayList<>(CASES)) {
            if (c.houseId == s.id && p.getUUID().equals(c.player)) {
                if (loud && !c.what.equals(what)) {
                    // ломал, а теперь взорвал: дело становится тяжелее
                    CASES.remove(c);
                    LawService.Case worse = new LawService.Case(c.player, c.houseId, what, Math.min(c.due, now + 200L), true, Math.max(seconds, c.seconds));
                    worse.blocks = c.blocks + 20;
                    CASES.add(worse);
                }

                return true;
            }

            if (c.houseId == s.id && c.player == null) {
                CASES.remove(c);
            }
        }

        int delay = loud ? 10 + p.getRandom().nextInt(11) : (witness ? 15 + p.getRandom().nextInt(16) : 35 + p.getRandom().nextInt(56));
        LawService.Case fresh = new LawService.Case(p.getUUID(), s.id, what, now + delay * 20L, witness, seconds);
        fresh.blocks = loud ? 30 : 0;
        CASES.add(fresh);
        if (witness && !loud) {
            ResidentEntity r = resident(s);
            if (r != null) {
                r.sayTo(p, "Что вы делаете с моим домом?! Я всё видел — вызываю полицию!");
            }
        }

        return true;
    }

    private static void repairLater(int houseId, long now) {
        if (CASES.stream().noneMatch(c -> c.houseId == houseId)) {
            CASES.add(new LawService.Case(null, houseId, "", now + 2400L, false, 0));
        }
    }

    private static void trackBlasts(MinecraftServer server) {
        // всех существ мира перебираем, только пока есть проданные дома; динамит возле игроков видно и без них
        BankData bank = BankData.get(server);
        boolean all = bank.houses.stream().anyMatch(h -> !h.soldTo.isEmpty()) || bank.selfBuilt.stream().anyMatch(s -> !s.soldTo.isEmpty());
        Map<Entity, BlockPos> seen = new HashMap<>();

        for (ServerLevel level : server.getAllLevels()) {
            if (!all) {
                for (ServerPlayer p : level.players()) {
                    for (PrimedTnt e : level.getEntitiesOfClass(PrimedTnt.class, p.getBoundingBox().inflate(48.0, 24.0, 48.0))) {
                        seen.put(e, e.blockPosition());
                    }
                }
            } else if (!level.players().isEmpty()) {
                for (Entity e : level.getAllEntities()) {
                    if (e instanceof PrimedTnt || e instanceof Creeper c && c.getSwelling(1.0F) > 0.0F) {
                        seen.put(e, e.blockPosition());
                    }
                }
            }
        }

        if (!fuses.isEmpty() || !seen.isEmpty()) {
            for (Entry<Entity, BlockPos> f : fuses.entrySet()) {
                Entity e = f.getKey();
                if (!seen.containsKey(e) && e.isRemoved()) {
                    BlockPos at = f.getValue();
                    if (e instanceof PrimedTnt tnt && tnt.getOwner() instanceof ServerPlayer who && e.level() instanceof ServerLevel where && soldAt(who, at) == null) {
                        Order.blast(who, where, at);
                    }

                    for (LawService.Sold s : sold(server)) {
                        if (s.level == e.level()
                            && s.area.min.getX() - 16 <= at.getX()
                            && at.getX() <= s.area.max.getX() + 16
                            && s.area.min.getZ() - 16 <= at.getZ()
                            && at.getZ() <= s.area.max.getZ() + 16
                            && Math.abs(at.getY() - s.area.center.getY()) < 24) {
                            List<BlockPos> list = CRATERS.computeIfAbsent(s.id, k -> new ArrayList<>());
                            if (list.size() < 96) {
                                list.add(at);
                            }
                        }
                    }
                }
            }

            fuses = seen;
        }
    }

    private static int ringGround(ServerLevel level, BlockPos c, int ground) {
        List<Integer> hs = new ArrayList<>();

        for (int i = 0; i < 16; i++) {
            double a = (Math.PI * 2) * i / 16.0;
            int x = c.getX() + (int)Math.round(Math.cos(a) * 9.0);
            int z = c.getZ() + (int)Math.round(Math.sin(a) * 9.0);
            hs.add(level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1);
        }

        hs.sort(null);
        int h = hs.get(hs.size() / 2);
        return Math.max(ground - 8, Math.min(ground + 8, h));
    }

    private static void watchTnt(List<LawService.Sold> sold, long now) {
        for (LawService.Sold s : sold) {
            AABB box = new AABB(s.area.min.getX(), s.area.min.getY(), s.area.min.getZ(), s.area.max.getX() + 1, s.area.max.getY() + 1, s.area.max.getZ() + 1)
                .inflate(10.0);

            for (PrimedTnt tnt : s.level.getEntitiesOfClass(PrimedTnt.class, box)) {
                ServerPlayer who = tnt.getOwner() instanceof ServerPlayer p ? p : null;
                if (who == null) {
                    double best = 1024.0;

                    for (ServerPlayer p : s.level.players()) {
                        double d = p.distanceToSqr(tnt);
                        if (d < best && !jailed(p)) {
                            best = d;
                            who = p;
                        }
                    }
                }

                if (who != null) {
                    BLASTS.put(s.id, new LawService.Blast(who.getUUID(), now));
                }
            }
        }
    }

    private static int damage(MinecraftServer server, LawService.Sold s) {
        if (s.house != null) {
            return BuildManager.damage(s.level, s.house);
        } else {
            return s.self.snapshot == null ? -1 : DiiaService.damage(server, s.self);
        }
    }

    private static void scanDamage(MinecraftServer server, List<LawService.Sold> sold, long now, boolean all) {
        BLASTS.values().removeIf(bx -> now - bx.at > 1200L);

        for (LawService.Sold s : sold) {
            if (all || BLASTS.containsKey(s.id)) {
                if (shelled(s)) {
                    // это прилёт, а не вандалы: чинит городская бригада, искать виноватых не надо
                    DAMAGE.remove(s.id);
                    BLASTS.remove(s.id);
                    continue;
                }

                int dmg = damage(server, s);
                if (dmg >= 0) {
                    Integer before = DAMAGE.put(s.id, dmg);
                    if (before == null) {
                        if (dmg > 2 && CASES.stream().noneMatch(c -> c.houseId == s.id)) {
                            CASES.add(new LawService.Case(null, s.id, "", now + 600L, false, 0));
                        }
                    } else if (dmg > before + 2) {
                        LawService.Blast b = BLASTS.remove(s.id);
                        ServerPlayer suspect = b != null ? server.getPlayerList().getPlayer(b.player) : null;
                        ResidentEntity r = s.bank ? null : resident(s);
                        BlockPos street = streetOf(s);
                        if (r != null && street != null) {
                            r.evacuate(street);
                        }

                        if (suspect != null && s.bank && !jailed(suspect)) {
                            alarm(suspect, s, Crime.BLAST);
                        } else if (suspect != null && openCase(suspect, s, Crime.BLAST, 180, witnessed(suspect, s), true)) {
                            onSight(suspect, Crime.BLAST);
                            if (suspect.distanceToSqr(s.area.center.getX(), s.area.center.getY(), s.area.center.getZ()) < 9216.0) {
                                if (r != null) {
                                    r.sayTo(suspect, "Мой дом! Что это было?! Алло, полиция? У меня взрыв!");
                                } else {
                                    speak(suspect, s, s.bank ? "Взрыв на объекте банка! Охрана вызывает полицию." : "Взрыв! Вызываю полицию!");
                                }
                            }
                        } else {
                            repairLater(s.id, now);
                        }
                    }
                }
            }
        }
    }

    /** Дом задело обстрелом, и ремонт ещё идёт. */
    private static boolean shelled(LawService.Sold s) {
        return com.mavmavcat.domkredit.war.WarService.scarred(s.level, s.area.min.getX() - 6, s.area.min.getZ() - 6, s.area.max.getX() + 6, s.area.max.getZ() + 6);
    }

    private static void restore(MinecraftServer server, LawService.Sold s) {
        int id = s.id;
        if (shelled(s)) {
            repairLater(id, now(server));
            return;
        }

        CASES.removeIf(c -> c.houseId == id && c.player == null);
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        int ground = s.house != null ? s.house.origin.getY() : s.self.min.getY() - 1;
        Map<Long, Integer> surface = new HashMap<>();

        for (int x = s.area.min.getX() - 6; x <= s.area.max.getX() + 6; x++) {
            for (int z = s.area.min.getZ() - 6; z <= s.area.max.getZ() + 6; z++) {
                surface.put(BlockPos.asLong(x, 0, z), ground);
            }
        }

        for (BlockPos c : CRATERS.getOrDefault(id, List.of())) {
            int h = ringGround(s.level, c, ground);

            for (int dx = -7; dx <= 7; dx++) {
                for (int dz = -7; dz <= 7; dz++) {
                    if (dx * dx + dz * dz <= 50) {
                        surface.merge(BlockPos.asLong(c.getX() + dx, 0, c.getZ() + dz), h, Math::max);
                    }
                }
            }
        }

        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (Entry<Long, Integer> e : surface.entrySet()) {
            int x = BlockPos.getX(e.getKey());
            int z = BlockPos.getZ(e.getKey());
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
            boolean plot = x >= s.area.min.getX() && x <= s.area.max.getX() && z >= s.area.min.getZ() && z <= s.area.max.getZ();
            int top = plot ? s.area.min.getY() - 1 : e.getValue();

            for (int y = top; y >= Math.min(top, ground) - 10; y--) {
                BlockPos p = new BlockPos(x, y, z);
                BlockState st = s.level.getBlockState(p);
                if (st.isAir() || st.canBeReplaced() && st.getFluidState().isEmpty()) {
                    s.level.setBlock(p, y == top && !plot ? grass : dirt, 2);
                } else if (y == top && !plot && st.is(Blocks.DIRT)) {
                    s.level.setBlock(p, grass, 2);
                }
            }
        }

        CRATERS.remove(id);
        AABB area = new AABB(minX, s.area.min.getY() - 10, minZ, maxX + 1, s.area.max.getY() + 4, maxZ + 1);
        clearItems(s, area);
        Consumer<Integer> done = n -> {
            DAMAGE.remove(id);
            clearItems(s, area);
            ResidentEntity r = s.bank ? null : resident(s);
            if (r != null) {
                r.comeHome();
            }
        };
        if (s.house != null) {
            BuildManager.start(s.level, s.id, BuildManager.blueprintOf(s.level, s.house), s.house.origin, s.house.rotation, true, done);
        } else if (s.self.snapshot != null) {
            Blueprint b = DiiaService.snapshotOf(server, s.self);
            BuildManager.start(s.level, s.id, b, b.snapshotOrigin(s.self.min), 0, true, done);
        }
    }

    private static void clearItems(LawService.Sold s, AABB box) {
        for (ItemEntity it : s.level.getEntitiesOfClass(ItemEntity.class, box)) {
            it.discard();
        }
    }

    private static void restoreDamaged(MinecraftServer server) {
        for (LawService.Sold s : sold(server)) {
            if (!BuildManager.isBuilding(s.id) && !shelled(s) && damage(server, s) > 0) {
                restore(server, s);
            }
        }
    }

    private static void resolveCases(MinecraftServer server) {
        long now = now(server);

        for (LawService.Case c : new ArrayList<>(CASES)) {
            if (now >= c.due && (c.player == null || server.getPlayerList().getPlayer(c.player) != null)) {
                CASES.remove(c);
                LawService.Sold house = soldById(server, c.houseId);
                if (c.player == null) {
                    if (house != null && !BuildManager.isBuilding(house.id)) {
                        restore(server, house);
                    }
                } else {
                    LawData.Record rec = LawData.get(server).record(c.player);
                    if (rec.jailed) {
                        if (house != null && !BuildManager.isBuilding(house.id)) {
                            restore(server, house);
                        }
                    } else {
                        double chance = (c.witness ? 1.0 : c.what.equals(Crime.BLAST) ? 0.85 : 0.6 + Math.min(0.2, c.blocks * 0.02)) + 0.1 * rec.arrests;
                        ServerPlayer p = server.getPlayerList().getPlayer(c.player);
                        LawService.Sold s = house;
                        if (p != null && server.overworld().getRandom().nextDouble() < chance) {
                            ModChat.send(
                                p, police("Дело «" + c.what + "» раскрыто: " + (s != null && s.bank ? "вас сняла камера банка." : c.witness ? "вас опознал хозяин дома." : "вас узнали по записям камер."))
                            );
                            makeWanted(p, c.what, c.seconds, c.witness, c.witness ? 3 : 1 + p.getRandom().nextInt(2), c.blocks);
                        } else if (p != null) {
                            ModChat.send(
                                p,
                                Component.literal("[Новости] ")
                                    .withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD)
                                    .append(
                                        Component.literal(
                                                "Полиция так и не нашла, кто испортил дом"
                                                    + (s != null ? " «" + s.title + "»" : "")
                                                    + ". Страховая восстановила его."
                                            )
                                            .withStyle(ChatFormatting.GRAY)
                                    )
                            );
                        }

                        if (s != null && !BuildManager.isBuilding(s.id)) {
                            restore(server, s);
                        }
                    }
                }
            }
        }
    }

    public static boolean wanted(ServerPlayer p) {
        return !LawData.get(p.level().getServer()).record(p.getUUID()).wanted.isEmpty();
    }

    public static boolean jailed(ServerPlayer p) {
        LawData law = LawData.get(p.level().getServer());
        LawData.Record r = law.records.get(p.getUUID());
        return r != null && r.jailed;
    }

    private static void makeWanted(ServerPlayer p, String reason, int seconds, boolean hot) {
        makeWanted(p, reason, seconds, hot, hot ? 3 : 2, 0);
    }

    /** evidence — сила доказательств 0…3, blocks — сколько блоков сломано (ущерб). */
    private static void makeWanted(ServerPlayer p, String reason, int seconds, boolean hot, int evidence, int blocks) {
        MinecraftServer server = p.level().getServer();
        if (President.shielded(p, reason)) {
            // неприкосновенность: дело ляжет в стол и дождётся конца срока
            return;
        }

        LawData law = LawData.get(server);
        LawData.Record rec = law.record(p.getUUID());
        if (!rec.jailed) {
            boolean fresh = rec.wanted.isEmpty();
            boolean more = !fresh && (rec.deeds() & Crime.bit(reason)) == 0;
            if (fresh) {
                rec.deeds = 0;
                Abroad.clear(rec);
            }

            // каждая новая статья ложится в то же дело: от их числа зависит, кто приедет и как возьмут
            rec.deeds = rec.deeds() | Crime.bit(reason);
            if (fresh || Crime.weight(reason) >= Crime.weight(rec.wanted)) {
                // среди нескольких дел главным остаётся самое тяжёлое
                rec.wanted = reason;
            }

            rec.evidence = fresh ? evidence : Math.max(rec.evidence, evidence);
            rec.damage = Math.min(640, (fresh ? 0 : rec.damage) + blocks * BLOCK_PRICE);
            rec.sentence = Math.min(360, Math.max(rec.sentence, seconds + 30 * rec.arrests));
            long now = now(server);
            long soon = now + (hot ? 2 + p.getRandom().nextInt(3) : 20 + p.getRandom().nextInt(20)) * 20L;
            if (fresh) {
                rec.escapes = 0;
                rec.nextPatrol = soon;
                ModChat.send(p, police((here ? "С поличным: " : "Вы в розыске: ") + reason + (here ? ". Наряд уже здесь." : Shift.eta(server, hot))));
                Shift.told(p);
            } else if (hot) {
                rec.nextPatrol = Math.min(rec.nextPatrol, soon);
            }

            if (more) {
                ModChat.send(p, police(Lines.pick(p, Crime.danger(rec) >= 3 ? "case.heavy" : "case.more", "n", Integer.bitCount(rec.deeds()), "статья", reason)));
            }

            law.setDirty();
            // дело серьёзнее пустяка — где-то далеко пора готовить суд
            if (!Crime.petty(reason)) {
                Campus.want(server);
            }
        }
    }

    /** Срок президента кончился — кончилась и неприкосновенность. */
    static void file(ServerPlayer p, String reason) {
        makeWanted(p, reason, 180, false, 2, 0);
    }

    /** Проверка: объявить в розыск. */
    public static void debugWanted(ServerPlayer p, String charge, int evidence, int blocks) {
        makeWanted(p, charge, 150, true, evidence, blocks);
    }

    public static void debugFree(ServerPlayer p) {
        free(p, "Проверка: свободны.", "проверка", null);
    }

    /** Дом банка глазами проверки: заявления по дому, розыск и ущерб. */
    public static String debugCase(ServerPlayer p, int houseId) {
        LawData.Record r = LawData.get(p.level().getServer()).record(p.getUUID());
        StringBuilder b = new StringBuilder();
        for (LawService.Case c : CASES) {
            if (c.houseId == houseId) {
                b.append(c.player == null ? "[ремонт" : "[дело «" + c.what + "», блоков " + c.blocks).append(", через ").append(c.due - now(p.level().getServer())).append("]");
            }
        }

        return "розыск «" + r.wanted + "», улики " + r.evidence + ", ущерб " + r.damage + " " + b;
    }

    /** Его ищут за побег. */
    public static boolean runaway(ServerPlayer p) {
        return LawData.get(p.level().getServer()).record(p.getUUID()).wanted.equals(Crime.ESCAPE);
    }

    /** Сбежал из колонии. */
    static void hunted(ServerPlayer p) {
        makeWanted(p, Crime.ESCAPE, 240, false, 3, 0);
    }

    public static void escaped(ServerPlayer p) {
        LawData law = LawData.get(p.level().getServer());
        LawData.Record rec = law.record(p.getUUID());
        if (!rec.wanted.isEmpty() && !rec.jailed) {
            rec.escapes++;
            rec.nextPatrol = now(p.level().getServer()) + (60 + p.getRandom().nextInt(61)) * 20L;
            law.setDirty();
            if (rec.escapes >= 3 && Crime.drops(rec)) {
                drop(p, rec, "Розыск по делу «" + rec.wanted + "» приостановлен: подозреваемый не найден.", "розыск приостановлен — не нашли");
            } else {
                p.displayClientMessage(Component.literal("Вы ушли от патруля… пока что.").withStyle(ChatFormatting.GRAY), true);
            }
        }
    }

    /** Дело закрыли без него: не нашли, вышла давность, амнистия. */
    static void drop(ServerPlayer p, LawData.Record rec, String text, String note) {
        ModChat.send(p, police(text));
        rec.wanted = "";
        rec.deeds = 0;
        rec.sentence = 0;
        rec.escapes = 0;
        rec.evidence = 0;
        rec.damage = 0;
        rec.fugitive = false;
        Abroad.clear(rec);
        if (note != null) {
            rec.note(Custody.day(p.level().getServer()), note);
        }

        CASES.removeIf(c -> p.getUUID().equals(c.player));
        LawData.get(p.level().getServer()).setDirty();
    }

    public static boolean resist(ServerPlayer p) {
        LawData law = LawData.get(p.level().getServer());
        LawData.Record rec = law.record(p.getUUID());
        long now = now(p.level().getServer());
        Long last = RESISTED.get(p.getUUID());
        if (!rec.jailed && !rec.wanted.isEmpty() && (last == null || now - last >= 200L)) {
            RESISTED.put(p.getUUID(), now);
            rec.sentence = Math.min(360, rec.sentence + 45);
            law.setDirty();
            return true;
        } else {
            return false;
        }
    }

    private static void dispatch(ServerPlayer p, LawData.Record rec, long now) {
        if (Abroad.second(p, rec, now) || Shift.hold(p, rec, now) || Platform.hold(p, rec, now)) {
            return;
        }

        if (PoliceHouse.coming(p.level().getServer()) && !Patrol.active(p.getUUID())) {
            // участок достраивают: везти пока некуда, пара минут ничего не решит
            rec.nextPatrol = Math.max(rec.nextPatrol, now + 60L);
            return;
        }

        if (rec.nextPatrol > now + 9000L) {
            // так далеко выезд не назначают: часы мира перевели назад
            rec.nextPatrol = now + 600L;
        }

        if (now >= rec.nextPatrol && !Patrol.active(p.getUUID()) && p.isAlive() && p.level() == p.level().getServer().overworld() && !com.mavmavcat.domkredit.rail.Country.away(p)) {
            if (!Breakout.raid(p, rec)) {
                Patrol.send(p, rec.escapes > 0);
            }

            rec.nextPatrol = now + 3000L;
        }
    }

    private static BlockPos streetOf(LawService.Sold s) {
        for (long d : s.area.doors) {
            BlockPos door = BlockPos.of(d);

            for (Direction dir : Plane.HORIZONTAL) {
                BlockPos n = door.relative(dir);
                if (!s.area.contains(n)
                    && !s.area.doors.contains(n.asLong())
                    && s.level.getBlockState(n).getCollisionShape(s.level, n).isEmpty()
                    && s.level.getBlockState(n.above()).getCollisionShape(s.level, n.above()).isEmpty()
                    && !s.level.getBlockState(n.below()).getCollisionShape(s.level, n.below()).isEmpty()) {
                    return n;
                }
            }
        }

        return null;
    }

    static BlockPos streetDoor(ServerPlayer p) {
        for (LawService.Sold s : sold(p.level().getServer())) {
            if (inside(p, s)) {
                BlockPos best = null;
                double bd = Double.MAX_VALUE;

                for (long d : s.area.doors) {
                    BlockPos door = BlockPos.of(d);

                    for (Direction dir : Plane.HORIZONTAL) {
                        BlockPos n = door.relative(dir);
                        if (!s.area.contains(n) && !s.area.doors.contains(n.asLong()) && s.level.getBlockState(n).getCollisionShape(s.level, n).isEmpty()) {
                            double dd = n.distSqr(p.blockPosition());
                            if (dd < bd) {
                                bd = dd;
                                best = n;
                            }
                        }
                    }
                }

                return best;
            }
        }

        return null;
    }

    /** Камера: в участке, если он построен, иначе — старая тюрьма. */
    private static BlockPos cell(ServerPlayer p) {
        int i = Math.floorMod(p.getUUID().hashCode(), CELLS.length);
        MinecraftServer server = p.level().getServer();
        return PoliceHouse.fit(server) ? PoliceHouse.cell(server, i) : CELLS[i];
    }

    /** Взят под стражу: дела собраны в одно, розыск снят. Дальше — Custody. */
    static void detain(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        LawData law = LawData.get(server);
        LawData.Record rec = law.record(p.getUUID());
        rec.charge = rec.wanted.isEmpty() ? "нарушение порядка" : rec.wanted;
        rec.jailed = true;
        rec.stage = LawData.Record.TAKEN;
        if (!rec.fugitive || rec.returnPos == 0L || !Campus.near(server, p.getX(), p.getZ())) {
            // пойманного у самой колонии потом везут домой, а не к её забору
            rec.returnPos = p.blockPosition().asLong();
        }

        rec.arrests++;
        rec.wanted = "";
        rec.confessed = false;
        rec.sorry = false;
        rec.lawyer = 0;
        rec.lies = 0;
        rec.paid = false;
        rec.heard = false;
        rec.searched = false;
        rec.found = 0;
        rec.resisted = FLED.remove(p.getUUID()) != null ? 1 : 0;
        rec.deeds = rec.deeds() | Crime.bit(rec.charge);
        for (LawService.Case c : new ArrayList<>(CASES)) {
            if (p.getUUID().equals(c.player)) {
                CASES.remove(c);
                // заявления, которые ещё не дошли до розыска, подшивают туда же
                rec.deeds |= Crime.bit(c.what);
                if (Crime.weight(c.what) > Crime.weight(rec.charge)) {
                    rec.charge = c.what;
                    rec.evidence = Math.max(rec.evidence, c.witness ? 3 : 1);
                }

                rec.damage += c.blocks * BLOCK_PRICE;
                LawService.Sold h = soldById(server, c.houseId);
                if (h != null && !BuildManager.isBuilding(h.id)) {
                    restore(server, h);
                }
            }
        }

        Abroad.clear(rec);
        rec.damage = Math.min(640, rec.damage);
        BLASTS.values().removeIf(b -> b.player.equals(p.getUUID()));
        KNOCKS.removeIf(k -> k.player.equals(p.getUUID()));
        RESISTED.remove(p.getUUID());
        rec.escapes = 0;
        rec.fineDue = 0L;
        INVITES.remove(p.getUUID());
        TRESPASS.remove(p.getUUID());
        law.setDirty();
    }

    /** Срок вместо штрафов: за неуплату — всех, за остальное — полицейских. */
    static void serve(ServerPlayer p, String reason) {
        MinecraftServer server = p.level().getServer();
        LawData.Record rec = LawData.get(server).record(p.getUUID());
        BankData bank = BankData.get(server);
        // Срок за неуплату штрафа заменяет сам штраф: после него долг по штрафам (и из Дії тоже) списан,
        // иначе через три дня розыск начался бы снова.
        boolean unpaid = reason.equals(Crime.UNPAID);
        int left = unpaid ? 0 : bank.fines(p.getUUID()) - rec.fineAmount;
        if (unpaid) {
            ModChat.send(p, police("Срок за неуплату штрафа заменяет сам штраф: после отбытия долг по штрафам списан."));
        }

        if (unpaid || left <= 0) {
            bank.clearFines(p.getUUID(), BankData.Fine.SERVED);
        } else {
            bank.clearFines(p.getUUID(), com.mavmavcat.domkredit.diia.Fines.POLICE, BankData.Fine.SERVED);
        }

        rec.fineAmount = 0;
        bank.setDirty();
    }

    /** Камера участка на столько секунд. */
    static void jail(ServerPlayer p, int seconds, String reason) {
        LawData law = LawData.get(p.level().getServer());
        LawData.Record rec = law.record(p.getUUID());
        rec.jailed = true;
        rec.stage = LawData.Record.JAIL;
        rec.jailLeft = seconds;
        rec.sentence = seconds;
        serve(p, reason);
        Search.quiet(p, false);
        rec.note(Custody.day(p.level().getServer()), "арест " + time(seconds) + " — " + reason);
        law.setDirty();
        if (!inCell(p)) {
            toCell(p);
        }

        ModChat.send(
            p,
            police(
                "Вы под арестом: "
                    + reason
                    + ". Срок — "
                    + time(seconds)
                    + "."
                    + (Search.count(p) > 0 || rec.phones > 0 ? " Вещи на складе, вернут на выходе." : "")
                    + " Распорядок: подъём, прогулка по камере, отбой — ждите."
            )
        );
        p.level().playSound(null, p.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** Поставить в камеру (в участке или, пока его нет, в старой тюрьме). */
    static void toCell(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (!PoliceHouse.fit(server)) {
            buildJail(server, LawData.get(server));
        }

        if (p.isPassenger()) {
            p.stopRiding();
        }

        BlockPos cell = cell(p);
        p.teleportTo(server.overworld(), cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, Set.of(), 90.0F, 0.0F, true);
    }

    static void keepIn(ServerPlayer p) {
        if (!inCell(p)) {
            toCell(p);
        }
    }

    static int cellNumber(ServerPlayer p) {
        return Math.floorMod(p.getUUID().hashCode(), CELLS.length);
    }

    /** Побежал от наряда. */
    static void fled(ServerPlayer p) {
        FLED.put(p.getUUID(), now(p.level().getServer()));
        resist(p);
    }

    public static void hitCop(ServerPlayer p, PoliceEntity cop) {
        if (jailed(p) || p.isCreative()) {
            return;
        }

        if (cop.foreign() && President.is(p)) {
            President.scandal(p, cop);
            return;
        } else if (cop.foreign() && !wanted(p)) {
            Abroad.hit(p, cop);
            return;
        }

        if (!wanted(p) || !Patrol.active(p.getUUID())) {
            // ни с того ни с сего ударил патрульного — это уже само по себе дело, и берут за него тут же
            makeWanted(p, Crime.COP, 150, true);
            if (!Shift.alarm()) {
                Beat.strike(p, cop);
            }

            return;
        }

        {
            FLED.put(p.getUUID(), now(p.level().getServer()));
            LawData.Record rec = LawData.get(p.level().getServer()).record(p.getUUID());
            rec.deeds = rec.deeds() | Crime.bit(Crime.COP);
            if (Crime.weight(rec.wanted) < Crime.weight(Crime.COP)) {
                rec.wanted = Crime.COP;
                rec.evidence = 3;
            }

            if (resist(p)) {
                cop.sayTo(p, "Нападение на сотрудника? Это уже другая статья!");
                Patrol.shock(p);
            }
        }
    }

    static String time(int seconds) {
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    private static void release(ServerPlayer p, LawData law, LawData.Record rec) {
        rec.offenses = 0;
        free(p, "Срок окончен — вы свободны. Больше не нарушайте!", null, null);
    }

    /** Куда вернуть человека: туда, где его задержали. */
    static BlockPos home(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        // свой дом, если он есть; иначе — где задержали; иначе — точка появления
        com.mavmavcat.domkredit.bank.BankData.OwnedHouse own = null;
        for (com.mavmavcat.domkredit.bank.BankData.OwnedHouse h : com.mavmavcat.domkredit.bank.BankData.get(server).housesOf(p.getUUID())) {
            if (h.placed && !h.building && h.dimension.equals("minecraft:overworld") && !com.mavmavcat.domkredit.rail.Country.foreignAt(h.origin.getX(), h.origin.getZ())) {
                own = h;
            }
        }

        if (own != null) {
            com.mavmavcat.domkredit.house.Blueprint b = com.mavmavcat.domkredit.house.HouseType.byId(own.type).blueprint(own.furnished);
            return outside(server, com.mavmavcat.domkredit.house.BuildManager.toWorld(own.origin, own.rotation, b, b.width / 2, 1, b.depth / 2));
        }

        LawData.Record rec = LawData.get(server).record(p.getUUID());
        return back(server, rec);
    }

    /** Где задержали. Задержали у самой колонии или место забыто — точка появления: там город, а не забор с вышкой. */
    private static BlockPos back(MinecraftServer server, LawData.Record rec) {
        BlockPos at = rec.returnPos == 0L ? null : BlockPos.of(rec.returnPos);
        return at == null || Campus.near(server, at.getX(), at.getZ()) ? server.overworld().getRespawnData().pos() : outside(server, at);
    }

    /** На свободу: вещи вернуть, дело закрыть. where — куда вывести (иначе — туда, где задержали), note — строка в историю. */
    static void free(ServerPlayer p, String text, String note, BlockPos where) {
        MinecraftServer server = p.level().getServer();
        LawData law = LawData.get(server);
        LawData.Record rec = law.record(p.getUUID());
        if (rec.stage >= LawData.Record.HELD) {
            // соседи встретят
            rec.back = Custody.day(server);
        }

        rec.jailed = false;
        rec.stage = LawData.Record.FREE;
        rec.jailLeft = 0;
        rec.sentence = 0;
        rec.wanted = "";
        rec.charge = "";
        rec.evidence = 0;
        rec.damage = 0;
        rec.escapes = 0;
        rec.fineDue = 0L;
        rec.fineAmount = 0;
        rec.fugitive = false;
        rec.deeds = 0;
        rec.bribe = false;
        rec.deal = false;
        rec.called = false;
        Abroad.clear(rec);
        if (note != null) {
            rec.note(Custody.day(server), note);
        }

        CASES.removeIf(c -> p.getUUID().equals(c.player));
        BLASTS.values().removeIf(b -> b.player.equals(p.getUUID()));
        TRESPASS.remove(p.getUUID());
        INVITES.remove(p.getUUID());
        restoreDamaged(server);
        if (p.isPassenger()) {
            p.stopRiding();
        }

        BlockPos back = where != null ? where : back(server, rec);
        p.teleportTo(server.overworld(), back.getX() + 0.5, back.getY(), back.getZ() + 0.5, Set.of(), p.getYRot(), 0.0F, true);
        text += Search.giveBack(p);
        rec.searched = false;
        rec.found = 0;
        law.setDirty();
        ModChat.send(p, police(text));
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.2F);
    }

    /** Везли, а сажать некуда: отпускают под подписку. Дело то же, искать продолжат, когда отстроят участок. */
    static void bail(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        LawData law = LawData.get(server);
        LawData.Record rec = law.record(p.getUUID());
        rec.jailed = false;
        rec.stage = LawData.Record.FREE;
        rec.wanted = rec.charge;
        rec.charge = "";
        rec.arrests = Math.max(0, rec.arrests - 1);
        rec.nextPatrol = now(server) + 1200L;
        String back = Search.giveBack(p);
        rec.searched = false;
        rec.found = 0;
        law.setDirty();
        Shift.told(p);
        ModChat.send(p, police("Подписка о невыезде: «" + rec.wanted + "». Участок отстроят — за вами приедут." + back));
    }

    static BlockPos outside(MinecraftServer server, BlockPos pos) {
        ServerLevel level = server.overworld();
        List<LawService.Sold> all = sold(server);

        for (LawService.Sold s : all) {
            if (s.level == level && s.area.inBox(pos)) {
                int[][] spots = new int[][]{
                    {s.area.max.getX() + 3, pos.getZ()},
                    {s.area.min.getX() - 3, pos.getZ()},
                    {pos.getX(), s.area.min.getZ() - 3},
                    {pos.getX(), s.area.max.getZ() + 3}
                };

                // не на дерево, не на соседскую крышу и не в пруд: из четырёх сторон — та, где земля ближе всего к порогу
                BlockPos best = null;
                int cost = Integer.MAX_VALUE;
                for (int[] c : spots) {
                    level.getChunk(c[0] >> 4, c[1] >> 4);
                    int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, c[0], c[1]);
                    BlockPos out = new BlockPos(c[0], y, c[1]);
                    BlockState under = level.getBlockState(out.below());
                    int bad = Math.abs(y - s.area.min.getY() - 1) + (under.getFluidState().isEmpty() ? 0 : 60) + (under.is(net.minecraft.tags.BlockTags.LOGS) ? 40 : 0);
                    if (bad < cost && all.stream().noneMatch(o -> o.level == level && o.area.inBox(out))) {
                        cost = bad;
                        best = out;
                    }
                }

                return best != null ? best : level.getRespawnData().pos();
            }
        }

        return pos;
    }

    private static boolean inCell(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (PoliceHouse.fit(server)) {
            return PoliceHouse.cellBox(server, Math.floorMod(p.getUUID().hashCode(), CELLS.length)).contains(p.position());
        }

        for (BlockPos c : CELLS) {
            if (Math.abs(p.getX() - (c.getX() + 0.5)) < 1.8 && Math.abs(p.getZ() - (c.getZ() + 0.5)) < 1.8 && Math.abs(p.getY() - c.getY()) < 2.0) {
                return true;
            }
        }

        return false;
    }

    /**
     * В сцене — в наручниках, в машине, в лазе — человек не может ни отойти, ни закрыться, поэтому посторонний урон (зомби, стрела,
     * стена, взрыв) его не трогает. Удары самой сцены идут отдельно и насмерть не бьют.
     */
    public static boolean allowHurt(net.minecraft.world.entity.LivingEntity e, net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (e instanceof ServerPlayer p && (p.getVehicle() instanceof com.mavmavcat.domkredit.entity.EscortEntity || p.getVehicle() instanceof com.mavmavcat.domkredit.entity.PatrolCarEntity)) {
            return source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
        }

        return true;
    }

    public static void onRespawn(ServerPlayer oldPlayer, ServerPlayer p, boolean alive) {
        if (jailed(p)) {
            if (LawData.get(p.level().getServer()).record(p.getUUID()).stage == LawData.Record.COLONY) {
                Colony.toBed(p);
            } else {
                toCell(p);
            }
        }
    }

    public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
        if (player instanceof ServerPlayer sp && !level.isClientSide() && jailed(sp)) {
            ItemStack st = sp.getItemInHand(hand);
            if (st.has(DataComponents.FOOD)) {
                return InteractionResult.PASS;
            }

            sp.displayClientMessage(Component.literal("Под стражей это нельзя.").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        } else {
            if (player instanceof ServerPlayer sp && !level.isClientSide() && sp.getItemInHand(hand).is(net.minecraft.world.item.Items.GOAT_HORN)) {
                Order.noise(sp, sp.blockPosition());
            }

            if (player instanceof ServerPlayer sp && !level.isClientSide() && sp.getItemInHand(hand).is(net.minecraft.world.item.Items.LAVA_BUCKET)
                && sp.pick(5.0, 1.0F, false) instanceof BlockHitResult look && look.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                meddle(sp, look.getBlockPos().relative(look.getDirection()), sp.getItemInHand(hand), false);
            }

            return InteractionResult.PASS;
        }
    }

    public static InteractionResult onAttackEntity(Player player, Level level, InteractionHand hand, Entity entity, EntityHitResult hit) {
        if (player instanceof ServerPlayer sp && !level.isClientSide() && jailed(sp)) {
            // в колонии кулаки — это драка со всеми последствиями, но без настоящего урона
            Life.hit(sp, entity);
            return InteractionResult.FAIL;
        }

        if (player instanceof ServerPlayer sp && !level.isClientSide() && hand == InteractionHand.MAIN_HAND) {
            brawl(sp, entity);
        }

        return InteractionResult.PASS;
    }

    /** Ударил прохожего или другого игрока: заявления никто не напишет, но на глазах у полиции драться нельзя. */
    private static void brawl(ServerPlayer p, Entity who) {
        boolean person = who instanceof net.minecraft.world.entity.npc.villager.AbstractVillager v && v.isAlive() || who instanceof com.mavmavcat.domkredit.entity.CollectorEntity
            || who instanceof Player q && !q.isCreative() && !q.isSpectator();
        if (person) {
            Street.fight(p, who);
        }

        if (who instanceof net.minecraft.world.entity.npc.villager.AbstractVillager && !com.mavmavcat.domkredit.rail.Country.away(p)) {
            Order.punched(p, who);
            return;
        }

        if (person && !com.mavmavcat.domkredit.rail.Country.away(p) && !Patrol.active(p.getUUID()) && !onSight(p, Crime.ASSAULT) && !p.isCreative() && !p.isSpectator()) {
            Beat.heard(p, who);
        }
    }

    /** Прибежали на крик, а драчун ещё здесь, и побитый показывает на него. */
    static void witness(ServerPlayer p, ModNpc cop) {
        caught(p, Crime.ASSAULT);
        Beat.strike(p, cop, "beat.witness");
    }

    public static void guardTalk(GuardEntity g) {
        String[] lines = new String[]{
            "Подъём в шесть, отбой в десять. Не шуметь.",
            "Сидите тихо — срок быстрее пройдёт.",
            "Прогулка по камере разрешена. По стенам не лазить.",
            "Вещи получите на выходе, в целости и сохранности.",
            "Вели бы себя хорошо — сидели бы сейчас дома.",
            "Скоро выйдете. Главное — больше к нам не попадайте."
        };
        long now = g.level().getGameTime();
        if (now - guardSaidAt >= 1200L) {
            boolean any = false;
            int next = (guardLine + 1 + g.getRandom().nextInt(lines.length - 1)) % lines.length;

            for (ServerPlayer p : ((ServerLevel)g.level()).players()) {
                if (jailed(p) && p.distanceTo(g) < 16.0F) {
                    LawData.Record rec = LawData.get(p.level().getServer()).records.get(p.getUUID());
                    String line = rec != null && rec.jailLeft <= 30 ? "Собирайтесь, через " + rec.jailLeft + " сек. на выход." : lines[next];
                    g.sayTo(p, line);
                    any = true;
                }
            }

            if (any) {
                guardSaidAt = now;
                guardLine = next;
            }
        }
    }

    private static void buildJail(MinecraftServer server, LawData law) {
        ServerLevel level = server.overworld();
        level.getChunk(JAIL.getX() >> 4, JAIL.getZ() >> 4);
        if (law.jailBuilt && level.getBlockState(JAIL).is(Blocks.POLISHED_BLACKSTONE_BRICKS)) {
            jailLights(level);
        } else {
            BlockState wall = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
            BlockState bars = Blocks.IRON_BARS.defaultBlockState();

            for (int x = 0; x <= 8; x++) {
                for (int z = 0; z <= 8; z++) {
                    for (int y = 0; y <= 5; y++) {
                        boolean shell = x == 0 || x == 8 || z == 0 || z == 8 || y == 0 || y == 5;
                        level.setBlock(JAIL.offset(x, y, z), shell ? wall : Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }

            for (int z : new int[]{2, 6}) {
                level.setBlock(JAIL.offset(0, 3, z), bars, 2);
                level.setBlock(JAIL.offset(8, 3, z), bars, 2);
            }

            for (int y = 1; y <= 4; y++) {
                for (int x = 1; x <= 3; x++) {
                    level.setBlock(JAIL.offset(x, y, 4), wall, 2);
                }

                for (int z : new int[]{1, 2, 3, 5, 6, 7}) {
                    level.setBlock(JAIL.offset(4, y, z), y <= 3 ? bars : wall, 2);
                }

                level.setBlock(JAIL.offset(4, y, 4), wall, 2);
            }

            for (int cz : new int[]{1, 5}) {
                level.setBlock(
                    JAIL.offset(1, 1, cz),
                    Blocks.RED_BED
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
                        .setValue(BlockStateProperties.BED_PART, BedPart.FOOT),
                    2
                );
                level.setBlock(
                    JAIL.offset(1, 1, cz + 1),
                    Blocks.RED_BED
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
                        .setValue(BlockStateProperties.BED_PART, BedPart.HEAD),
                    2
                );
                level.setBlock(JAIL.offset(3, 1, cz), Blocks.CAULDRON.defaultBlockState(), 2);
            }

            jailLights(level);
            level.setBlock(JAIL.offset(7, 1, 4), Blocks.SPRUCE_SLAB.defaultBlockState(), 2);
            law.jailBuilt = true;
            law.setDirty();
        }
    }

    private static void jailLights(ServerLevel level) {
        for (BlockPos at : new BlockPos[]{JAIL.offset(2, 4, 2), JAIL.offset(2, 4, 6), JAIL.offset(6, 4, 4)}) {
            if (level.getBlockState(at.above()).is(Blocks.SEA_LANTERN)) {
                level.setBlock(at.above(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 2);
            }

            if (level.getBlockState(at).isAir()) {
                level.setBlock(at, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true), 2);
            }
        }
    }

    private static void guards(MinecraftServer server, boolean needed) {
        ServerLevel level = server.overworld();
        if (level.isLoaded(JAIL)) {
            List<GuardEntity> have = level.getEntitiesOfClass(GuardEntity.class, new AABB(JAIL).inflate(12.0));
            if (!needed) {
                have.forEach(Entity::discard);
            } else {
                for (int i = have.size(); i < 2; i++) {
                    GuardEntity g = ModEntities.GUARD.create(level, EntitySpawnReason.EVENT);
                    if (g == null) {
                        return;
                    }

                    BlockPos at = JAIL.offset(6, 1, i == 0 ? 2 : 6);
                    g.setup(GUARD_NAMES[i]);
                    g.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                    g.setYRot(90.0F);
                    level.addFreshEntity(g);
                }
            }
        }
    }

    public static void tick(MinecraftServer server) {
        trackBlasts(server);
        if (server.getTickCount() % 20 == 7) {
            long now = now(server);
            LawData law = LawData.get(server);
            BankData data = BankData.get(server);
            List<LawService.Sold> sold = sold(server);
            if (server.getTickCount() % 100 == 7) {
                ensureResidents(server);
            }

            watchTnt(sold, now);
            scanDamage(server, sold, now, server.getTickCount() % 200 == 7);

            for (LawService.Knock k : new ArrayList<>(KNOCKS)) {
                if (now >= k.at) {
                    KNOCKS.remove(k);
                    answer(server, k);
                }
            }

            resolveCases(server);

            for (LawService.Close c : new ArrayList<>(CLOSE)) {
                if (now >= c.at && (c.level.getEntitiesOfClass(Player.class, new AABB(c.pos).inflate(0.2, 1.0, 0.2)).isEmpty() || now >= c.at + 400L)) {
                    CLOSE.remove(c);
                    BlockState st = c.level.getBlockState(c.pos);
                    if (st.getBlock() instanceof DoorBlock door && st.getValue(BlockStateProperties.OPEN)) {
                        door.setOpen(null, c.level, st, c.pos, false);
                    }
                }
            }

            boolean anyJailed = false;

            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                LawData.Record rec = law.records.get(p.getUUID());
                if (rec != null) {
                    Convict.second(p, rec, now);
                }

                if (rec != null && rec.jailed && rec.stage != LawData.Record.JAIL) {
                    // задержание, допрос, суд и колония — в Custody
                    anyJailed = true;
                } else if (rec != null && rec.jailed && Custody.busy(p)) {
                    // тревога или нары: за руку его держит сцена, срок подождёт
                    anyJailed = true;
                } else if (rec != null && rec.jailed) {
                    anyJailed = true;
                    if (!inCell(p)) {
                        BlockPos cell = cell(p);
                        if (!PoliceHouse.fit(server)) {
                            buildJail(server, law);
                        }

                        p.teleportTo(server.overworld(), cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, Set.of(), p.getYRot(), 0.0F, true);
                    }

                    rec.jailLeft--;
                    law.setDirty();
                    if (rec.sentence >= 100 && rec.jailLeft == rec.sentence / 2) {
                        BankService.give(p, new ItemStack(Items.BREAD, 2));
                        ModChat.send(
                            p,
                            Component.literal("<")
                                .append(Component.literal("Охрана").withStyle(ChatFormatting.DARK_GRAY))
                                .append("> ")
                                .append(Component.literal("Обед! Хлеб на полке, приятного аппетита.").withStyle(ChatFormatting.GRAY))
                        );
                    }

                    p.displayClientMessage(Component.literal("Срок: " + time(Math.max(0, rec.jailLeft))).withStyle(ChatFormatting.GOLD), true);
                    if (rec.jailLeft <= 0) {
                        release(p, law, rec);
                    }
                } else {
                    checkTrespass(p, sold, now);
                    // Штрафы из Дії (самострой, неявка инспектору, проезд без билета) раньше просто висели.
                    // Теперь у них срок: не оплатили за DIIA_FINE_DAYS игровых дня — розыск за неуплату, как у полиции.
                    int owed = data.fines(p.getUUID());
                    if (owed > 0) {
                        if (rec == null) {
                            rec = law.record(p.getUUID());
                        }

                        if (rec.fineDue == 0L && rec.wanted.isEmpty()) {
                            rec.fineDue = now + DIIA_FINE_DAYS * 24000L;
                            law.setDirty();
                            ModChat.send(
                                p,
                                police(
                                    "Неоплаченный штраф: " + com.mavmavcat.domkredit.bank.Wallet.text(p, owed) + ". Оплатите в Дії → «Штрафи» или в участке в течение " + DIIA_FINE_DAYS
                                        + " игровых дней, иначе — розыск за неуплату и задержание."
                                )
                            );
                        } else if (rec.fineDue > 0L && rec.wanted.isEmpty() && now > rec.fineDue - 24000L && !REMINDED.contains(p.getUUID())) {
                            REMINDED.add(p.getUUID());
                            ModChat.send(p, police("Напоминание: штраф " + com.mavmavcat.domkredit.bank.Wallet.text(p, owed) + " не оплачен. Остались последние игровые сутки — потом розыск."));
                        }
                    } else {
                        REMINDED.remove(p.getUUID());
                    }

                    if (rec != null) {
                        if ((rec.fineDue > 0L || rec.fineAmount > 0) && data.fines(p.getUUID()) == 0) {
                            rec.fineDue = 0L;
                            rec.fineAmount = 0;
                            if (rec.wanted.equals(Crime.UNPAID) || rec.wanted.equals(Crime.TRESPASS)) {
                                rec.wanted = "";
                                rec.deeds = 0;
                                rec.sentence = 0;
                                rec.escapes = 0;
                                Abroad.clear(rec);
                                ModChat.send(p, police("Штрафов больше нет — дело закрыто."));
                                LawService.Trespass t = TRESPASS.get(p.getUUID());
                                if (t != null && t.stage == 3) {
                                    t.stage = 2;
                                    t.since = now;
                                    t.exited = false;
                                }
                            }

                            law.setDirty();
                        }

                        if (rec.fineDue > 0L && now > rec.fineDue - 200L && com.mavmavcat.domkredit.diia.Fines.pending(data, p.getUUID())) {
                            // жалоба ещё лежит в Дії — срок оплаты стоит
                            rec.fineDue += 1200L;
                        }

                        if (rec.fineDue > 0L && now > rec.fineDue && data.fines(p.getUUID()) > 0 && rec.wanted.isEmpty()) {
                            makeWanted(p, Crime.UNPAID, 120, false);
                        }

                        if (!rec.wanted.isEmpty()) {
                            dispatch(p, rec, now);
                        } else {
                            Shift.forget(p);
                        }
                    }
                }
            }

            if (server.getTickCount() % 100 == 7) {
                guards(server, anyJailed && !PoliceHouse.fit(server));
            }

            INVITES.values().removeIf(i -> now > i.until + 1200L);
        }
    }

    public static String debugHouse(MinecraftServer server, int id) {
        LawService.Sold s = soldById(server, id);
        if (s == null) {
            return "not sold/not loaded";
        }

        ResidentEntity r = resident(s);
        return "owner="
            + s.owner
            + " bank="
            + s.bank
            + " doors="
            + s.area.doors.size()
            + " inside="
            + s.area.inside.size()
            + " blocks="
            + s.area.blocks.size()
            + " spawn="
            + s.area.spawn
            + " resident="
            + (
                r == null
                    ? "none"
                    : r.getCustomName().getString()
                        + "@"
                        + r.blockPosition().toShortString()
                        + " insideHouse="
                        + (s.area.contains(r.blockPosition()) || s.area.contains(r.blockPosition().above()))
            );
    }

    public static BlockPos[] debugDoor(MinecraftServer server, int id) {
        LawService.Sold s = soldById(server, id);
        if (s == null) {
            return null;
        }

        for (long d : s.area.doors) {
            BlockPos door = BlockPos.of(d);
            BlockState st = s.level.getBlockState(door);
            if (st.getBlock() instanceof DoorBlock && st.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
                for (Direction dir : Plane.HORIZONTAL) {
                    BlockPos n = door.relative(dir);
                    if (!s.area.contains(n)
                        && s.level.getBlockState(n).getCollisionShape(s.level, n).isEmpty()
                        && s.level.getBlockState(n.above()).getCollisionShape(s.level, n.above()).isEmpty()
                        && !s.level.getBlockState(n.below()).getCollisionShape(s.level, n.below()).isEmpty()) {
                        return new BlockPos[]{door, n};
                    }
                }
            }
        }

        return null;
    }

    public static BlockPos debugInside(MinecraftServer server, int id) {
        LawService.Sold s = soldById(server, id);
        return s == null ? null : s.area.spawn;
    }

    public static void grace(ServerPlayer p, int id, int seconds) {
        INVITES.put(p.getUUID(), new LawService.Invite(id, now(p.level().getServer()) + seconds * 20L));
        TRESPASS.remove(p.getUUID());
    }

    public static void debugInvite(ServerPlayer p, int id, boolean on) {
        if (on) {
            INVITES.put(p.getUUID(), new LawService.Invite(id, now(p.level().getServer()) + 3600L));
        } else {
            INVITES.remove(p.getUUID());
        }

        TRESPASS.remove(p.getUUID());
    }

    public static boolean debugInvited(ServerPlayer p, int id) {
        return invited(p, id, now(p.level().getServer()));
    }

    public static int debugCraters(int id) {
        return CRATERS.getOrDefault(id, List.of()).size();
    }

    public static boolean debugRestore(MinecraftServer server, int id) {
        LawService.Sold s = soldById(server, id);
        if (s == null) {
            return false;
        }

        restore(server, s);
        return true;
    }

    public static int debugDueCases(MinecraftServer server) {
        long now = now(server);
        List<LawService.Case> all = new ArrayList<>(CASES);
        CASES.clear();

        for (LawService.Case c : all) {
            c.due = now;
            CASES.add(c);
        }

        return all.size();
    }

    public static JsonObject json(ServerPlayer p) {
        JsonObject o = new JsonObject();
        MinecraftServer server = p.level().getServer();
        LawData.Record rec = LawData.get(server).records.get(p.getUUID());
        o.addProperty("fines", BankData.get(server).fines(p.getUUID()));
        o.add("house", PoliceHouse.json(p));
        if (rec != null) {
            o.addProperty("wanted", rec.wanted);
            boolean away = !rec.wanted.isEmpty() && com.mavmavcat.domkredit.rail.Country.away(p);
            o.addProperty("halt", rec.wanted.isEmpty() ? 0 : away ? 3 : Shift.why(server));
            o.addProperty("deeds", rec.wanted.isEmpty() && !rec.jailed ? "" : String.join(", ", Crime.also(rec)));
            o.addProperty("abroad", rec.wanted.isEmpty() ? "" : Abroad.status(p, rec));
            o.addProperty("jailed", rec.jailed);
            o.addProperty("jailLeft", rec.jailLeft);
            o.addProperty("stage", rec.stage);
            o.addProperty("convictions", rec.convictions);
            o.addProperty("record", Convict.days(p));
            o.addProperty("crime", rec.crime);
            o.addProperty("mug", rec.mug);
            o.addProperty("probation", rec.probation > BankService.now(server) ? (rec.probation - BankService.now(server) + 23999L) / 24000L : 0L);
            o.addProperty("history", String.join("\n", rec.history));
            o.addProperty("arrests", rec.arrests);
            o.addProperty("offenses", rec.offenses);
            o.addProperty("fineLeft", rec.fineDue > 0L ? Math.max(0L, rec.fineDue - now(server)) : -1L);
        }

        return o;
    }

    private record Blast(UUID player, long at) {
    }

    private static final class Case {
        final UUID player;
        final int houseId;
        final String what;
        final boolean witness;
        final int seconds;
        long due;
        int blocks;

        Case(UUID player, int houseId, String what, long due, boolean witness, int seconds) {
            this.player = player;
            this.houseId = houseId;
            this.what = what;
            this.due = due;
            this.witness = witness;
            this.seconds = seconds;
        }
    }

    private record Close(ServerLevel level, BlockPos pos, long at) {
    }

    private record Invite(int houseId, long until) {
    }

    private record Knock(UUID player, int houseId, BlockPos door, long at) {
    }

    private record Sold(int id, String title, String owner, boolean bank, ServerLevel level, HouseArea area, BankData.OwnedHouse house, BankData.SelfBuilt self) {
    }

    private static final class Trespass {
        int houseId = -1;
        int stage;
        long since;
        long lastInside;
        boolean exited;
    }
}
