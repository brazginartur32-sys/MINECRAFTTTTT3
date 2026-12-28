package com.mavmavcat.domkredit.entity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;

/** Сотрудник на посту: полиция в участке, военные на границе. Стоит на месте, по касанию открывает меню. */
public class OfficerEntity extends ModNpc {
    public static final int DUTY = 0;
    public static final int CHIEF = 1;
    public static final int CLERK = 2;
    /** Солдаты: Кредитоград и Штайнбург; обычные и те, кто ведёт фильтрацию. */
    public static final int SOLDIER = 3;
    public static final int FILTER = 4;
    /** Ремонтная бригада у воронки. */
    public static final int WORKER = 5;
    /** Следователь, судья и остальные в зале, конвой, колония. */
    public static final int INVESTIGATOR = 6;
    public static final int JUDGE = 7;
    public static final int PROSECUTOR = 8;
    public static final int LAWYER = 9;
    public static final int SECRETARY = 10;
    public static final int CONVOY = 11;
    public static final int WATCH = 12;
    public static final int INMATE = 13;
    public static final int COOK = 14;
    public static final int MEDIC = 15;
    public static final int MASTER = 16;
    public static final int WARDEN = 17;
    public static final int KEEPER = 18;
    public static final int PUBLIC = 19;
    private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(OfficerEntity.class, EntityDataSerializers.INT);
    /** 0 — полиция, 1 — военные Кредитограда, 2 — военные Штайнбурга, 3 — ремонтники. */
    private static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(OfficerEntity.class, EntityDataSerializers.INT);
    private BlockPos post;
    private float yaw;
    public int slot = -1;

    public OfficerEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setInvulnerable(true);
        this.setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(Builder b) {
        super.defineSynchedData(b);
        b.define(ROLE, 0);
        b.define(SKIN, 0);
    }

    public int role() {
        return this.entityData.get(ROLE);
    }

    public int skin() {
        return this.entityData.get(SKIN);
    }

    public void setup(int role, int skin, String name, BlockPos post, float yaw) {
        this.entityData.set(ROLE, role);
        this.entityData.set(SKIN, skin);
        this.personName = name;
        this.post = post.immutable();
        this.yaw = yaw;
        this.setCustomName(Component.literal(name).withStyle(this.color()));
        this.setCustomNameVisible(true);
        this.snapTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, yaw, 0.0F);
        this.setYBodyRot(yaw);
        this.setYHeadRot(yaw);
    }

    private ChatFormatting color() {
        return switch (this.skin()) {
            case 0 -> ChatFormatting.BLUE;
            case 1 -> ChatFormatting.DARK_GREEN;
            case 3 -> ChatFormatting.GOLD;
            case 4 -> ChatFormatting.DARK_PURPLE;
            case 5 -> ChatFormatting.RED;
            case 6, 7 -> ChatFormatting.AQUA;
            case 9, 16 -> ChatFormatting.BLUE;
            case 11, 12 -> ChatFormatting.GREEN;
            default -> ChatFormatting.GRAY;
        };
    }

    @Override
    protected boolean follows() {
        return false;
    }

    private boolean roams;
    private int sentAt;
    private double pace = 0.9;
    /** Место, где он сидит, лежит или висит: сойти туда ногами нельзя, поэтому от поста он садится сам. */
    private Vec3 spot;
    private float spotYaw;
    private int spotAct;
    private boolean settled;
    /** Чем занят, пока стоит на посту. */
    private int postAct;
    /** Занят событием: распорядок его не трогает. */
    public boolean borrowed;
    /** Бежит или дерётся: им правит событие, на пост не возвращается. */
    public boolean wild;
    /** Упёрся в угол или в чужую спину: сколько тактов ещё идёт в обход, по клеткам и через двери. */
    private int detour;
    /** Ближе всего к посту за этот поход и сколько проверок подряд не стал ближе. */
    private double nearest = 1.0E9;
    private int stale;
    /** Мелочь между делом — зевнул, завязал шнурок, помахал: что и до какого такта. */
    private int quirk;
    private int quirkUntil;
    /** Сколько раз пришлось обходить и сколько — переносить: для проверки. */
    public static int detours;
    public static int jumps;

    /** Сделать что-то на пару секунд, не сходя с места; потом сам вернётся к своему делу. */
    public void quirk(int act, int ticks) {
        this.quirk = act;
        this.quirkUntil = this.tickCount + ticks;
        this.act(act);
    }

    /** Стоит без дела на своём посту: можно зевнуть, поздороваться, поболтать. */
    public boolean idle() {
        return !this.borrowed && !this.wild && !this.isPuppet() && !this.isSleeping() && !this.settled && this.roams && this.there() && this.tickCount >= this.quirkUntil;
    }

    public boolean detouring() {
        return this.detour > 0;
    }

    @Override
    public void puppet() {
        this.detour = 0;
        super.puppet();
    }

    @Override
    public void free() {
        this.detour = 0;
        this.nearest = 1.0E9;
        this.stale = 0;
        super.free();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.detour <= 0 || this.level().isClientSide()) {
            return;
        }

        if (this.post == null || this.isSleeping() || this.settled || this.wild) {
            this.free();
            return;
        }

        this.act(this.gait());
        Vec3 to = new Vec3(this.post.getX() + 0.5, this.post.getY(), this.post.getZ() + 0.5);
        if (com.mavmavcat.domkredit.law.Life.stride(this, to, Math.min(0.32, 0.17 * Math.max(0.8, this.pace))) || --this.detour <= 0) {
            this.sentAt = this.tickCount;
            this.free();
        }
    }

    /** В дороге руки свободны; под конвоем — за спиной. */
    private int gait() {
        return this.postAct == Act.CUFFED || this.postAct == Act.CARRY || this.postAct == Act.HANDS || this.postAct == Act.BACK ? this.postAct : Act.STAND;
    }

    /** Не приближается к посту уже несколько секунд подряд — значит, застрял: дальше обойдёт сам. true — пошёл в обход. */
    private boolean stuck(double far) {
        if (far < this.nearest - 0.35) {
            this.nearest = far;
            this.stale = 0;
            return false;
        }

        if (++this.stale < 5) {
            return false;
        }

        this.stale = 0;
        this.nearest = 1.0E9;
        super.puppet();
        this.detour = 500;
        detours++;
        return true;
    }

    /** Кто-нибудь из игроков это увидит? */
    private boolean watched() {
        Player p = this.level().getNearestPlayer(this, 40.0);
        return p != null && (p.distanceTo(this) < 7.0F || p.hasLineOfSight(this));
    }

    /** Лечь на койку: лежит, пока не разбудят или не пошлют в другое место. false — койки тут нет. */
    public boolean lie(BlockPos bed) {
        if (this.detour > 0) {
            this.free();
        }

        if (!(this.level().getBlockState(bed).getBlock() instanceof net.minecraft.world.level.block.BedBlock)) {
            return false;
        }

        this.getNavigation().stop();
        this.act(Act.STAND);
        this.startSleeping(bed);
        this.bunk();
        return true;
    }

    /** Лежит ровно на подушке: ни толкнуть, ни сдвинуть дорогой на пост. */
    private void bunk() {
        BlockPos bed = this.getSleepingPos().orElse(null);
        if (bed == null) {
            this.stopSleeping();
            return;
        }

        // сам опускается на матрас на пару пикселей — это не сдвинули
        if (Math.hypot(this.getX() - bed.getX() - 0.5, this.getZ() - bed.getZ() - 0.5) > 0.02 || Math.abs(this.getY() - bed.getY() - 0.6) > 0.3) {
            this.getNavigation().stop();
            this.setPos(bed.getX() + 0.5, bed.getY() + 0.6875, bed.getZ() + 0.5);
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    @Override
    public boolean isPushable() {
        return !this.isSleeping() && !this.settled && super.isPushable();
    }

    /** Остаться там, где стоит. */
    public void stay() {
        this.post = this.blockPosition();
        this.yaw = this.getYRot();
        this.spot = null;
        this.roams = true;
        this.sentAt = this.tickCount;
        this.postAct = Act.STAND;
    }

    /** Послать на новое место: идёт сам, а если застрял — окажется там через полминуты. */
    public void send(BlockPos post, float yaw, double speed) {
        if (!post.equals(this.post)) {
            this.sentAt = this.tickCount;
            this.nearest = 1.0E9;
            this.stale = 0;
        }

        if (this.isSleeping() && !post.equals(this.post)) {
            this.stopSleeping();
        }

        if (this.settled && (this.spot == null || !post.equals(this.post))) {
            this.rise();
        }

        this.spot = null;
        this.post = post.immutable();
        this.yaw = yaw;
        this.pace = speed;
        this.roams = true;
    }

    /** То же и заняться делом: act — что делает, стоя на посту. */
    public void send(BlockPos post, float yaw, double speed, int act) {
        this.send(post, yaw, speed);
        this.postAct = act;
    }

    /** Дойти до поста, а с него — на стул, под турник, на пол. */
    public void settle(BlockPos post, Vec3 spot, float yaw, int act, double speed) {
        if (this.settled && spot.equals(this.spot)) {
            if (this.spotAct != act) {
                this.spotAct = act;
                this.act(act);
            }

            return;
        }

        this.send(post, yaw, speed);
        this.spot = spot;
        this.spotYaw = yaw;
        this.spotAct = act;
    }

    public boolean settled() {
        return this.settled;
    }

    private void sit() {
        this.getNavigation().stop();
        this.settled = true;
        this.noPhysics = true;
        this.setNoAi(true);
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
        this.snapTo(this.spot.x, this.spot.y, this.spot.z, this.spotYaw, 0.0F);
        this.setYBodyRot(this.spotYaw);
        this.setYHeadRot(this.spotYaw);
        this.act(this.spotAct);
    }

    /** Встать со стула туда, откуда садился. */
    public void rise() {
        if (this.settled) {
            this.settled = false;
            this.noPhysics = false;
            this.setNoAi(false);
            this.setNoGravity(false);
            if (this.post != null) {
                this.snapTo(this.post.getX() + 0.5, this.post.getY(), this.post.getZ() + 0.5, this.getYRot(), 0.0F);
            }
        }

        this.act(Act.STAND);
    }

    /** Что в руках: дубинка, метла, книга. */
    public OfficerEntity hold(net.minecraft.world.item.Item item) {
        ItemStack it = item == null ? ItemStack.EMPTY : new ItemStack(item);
        if (!ItemStack.isSameItem(this.getMainHandItem(), it)) {
            this.setItemSlot(EquipmentSlot.MAINHAND, it);
        }

        return this;
    }

    public OfficerEntity hold(net.minecraft.world.item.Item item, net.minecraft.world.item.Item second) {
        this.hold(item);
        ItemStack it = second == null ? ItemStack.EMPTY : new ItemStack(second);
        if (!ItemStack.isSameItem(this.getOffhandItem(), it)) {
            this.setItemSlot(EquipmentSlot.OFFHAND, it);
        }

        return this;
    }

    /** Имя над головой без смены остального (кличка, звание). */
    public String title() {
        return this.personName;
    }

    /** Голова сидящего поворачивается к тому, кто подошёл; тело остаётся на месте. */
    private void glance() {
        net.minecraft.world.entity.player.Player p = this.tickCount % 4 == 0 && this.spotAct != Act.EAT && this.spotAct != Act.PUSHUP && this.spotAct != Act.PULLUP ? this.level().getNearestPlayer(this, 5.0) : null;
        if (p != null) {
            float want = (float)Math.toDegrees(Math.atan2(this.getX() - p.getX(), p.getZ() - this.getZ()));
            this.setYHeadRot(this.spotYaw + net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(want - this.spotYaw), -65.0F, 65.0F));
        }
    }

    public BlockPos post() {
        return this.post;
    }

    public boolean there() {
        return this.post != null && this.distanceToSqr(this.post.getX() + 0.5, this.post.getY(), this.post.getZ() + 0.5) < 1.6;
    }

    @Override
    protected void idleTick() {
        if (this.slot >= 200 && this.tickCount % 20 == 3 && !com.mavmavcat.domkredit.law.Colony.onRoll(this)) {
            this.discard();
            return;
        }

        if (this.isSleeping()) {
            this.bunk();
            return;
        }

        if (this.wild) {
            return;
        }

        if (this.settled) {
            this.glance();
            return;
        }

        if (this.roams && this.post != null) {
            if (this.tickCount % 20 != 0) {
                return;
            }

            double d = this.distanceToSqr(this.post.getX() + 0.5, this.post.getY(), this.post.getZ() + 0.5);
            if (d > 0.7) {
                if (this.tickCount - this.sentAt > 1200 && !this.watched()) {
                    // совсем никак — окажется на месте, но не на глазах
                    this.sentAt = this.tickCount;
                    jumps++;
                    this.snapTo(this.post.getX() + 0.5, this.post.getY(), this.post.getZ() + 0.5, this.yaw, 0.0F);
                } else if (this.stuck(Math.sqrt(d))) {
                    return;
                } else if (this.getNavigation().isDone() || this.tickCount % 80 == 0) {
                    this.getNavigation().moveTo(this.post.getX() + 0.5, this.post.getY(), this.post.getZ() + 0.5, this.pace);
                }
            } else {
                this.sentAt = this.tickCount;
                this.nearest = 1.0E9;
                this.stale = 0;
                if (this.spot != null && !this.isSleeping()) {
                    this.sit();
                    return;
                }

                if (this.tickCount < this.quirkUntil) {
                    // зевает, машет, завязывает шнурок: не сбивать
                    if (this.act() != this.quirk) {
                        this.act(this.quirk);
                    }

                    return;
                }

                if (this.act() != this.postAct) {
                    this.act(this.postAct);
                }

                if (this.postAct != Act.STAND || this.level().getNearestPlayer(this, 4.0) == null) {
                    this.setYBodyRot(this.yaw);
                    this.setYHeadRot(this.yaw);
                }

                return;
            }

            int go = this.gait();
            if (this.act() != go) {
                this.act(go);
            }

            return;
        }

        // столкнули с поста — возвращается
        if (this.post != null && this.tickCount % 40 == 0) {
            double d = this.distanceToSqr(this.post.getX() + 0.5, this.post.getY(), this.post.getZ() + 0.5);
            if (d > 36.0) {
                this.snapTo(this.post.getX() + 0.5, this.post.getY(), this.post.getZ() + 0.5, this.yaw, 0.0F);
            } else if (d > 0.6) {
                this.getNavigation().moveTo(this.post.getX() + 0.5, this.post.getY(), this.post.getZ() + 0.5, 0.9);
            } else if (this.level().getNearestPlayer(this, 12.0) == null) {
                this.setYBodyRot(this.yaw);
                this.setYHeadRot(this.yaw);
            }
        }
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal(this.personName).withStyle(this.color());
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }

        if (player instanceof ServerPlayer sp && !com.mavmavcat.domkredit.law.Life.poke(sp, this)) {
            Menu.open(sp, this, null);
        }

        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof ServerPlayer sp && !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            com.mavmavcat.domkredit.law.LawService.hitStaff(sp, this);
        }

        return false;
    }
}
