package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.ModChat;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public abstract class ModNpc extends PathfinderMob {
    /** Чем занят (Act) и что сейчас говорит: реплика висит над головой. */
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(ModNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> SPEECH = SynchedEntityData.defineId(ModNpc.class, EntityDataSerializers.STRING);
    private int speechLeft;
    protected UUID target;
    protected int leaveTimer = -1;
    protected String personName = "";
    private double lastDist = 999.0;
    private int stuckChecks;

    protected ModNpc(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.getNavigation().setCanOpenDoors(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACT, Act.STAND);
        b.define(SPEECH, "");
    }

    public int act() {
        return this.entityData.get(ACT);
    }

    public void act(int a) {
        this.entityData.set(ACT, a);
    }

    /** Клиент: какая поза была до этой и когда сменилась — чтобы ложиться и вставать плавно. */
    private int actNow = Act.STAND;
    private int actWas = Act.STAND;
    private int actAt;

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACT.equals(key) && this.act() != this.actNow) {
            this.actWas = this.actNow;
            this.actNow = this.act();
            this.actAt = this.tickCount;
        }
    }

    public int actWas() {
        return this.actWas;
    }

    /** 0 — только сменил позу, 1 — уже принял её. */
    public float actEase(float partial) {
        return net.minecraft.util.Mth.clamp((this.tickCount - this.actAt + partial) / 7.0F, 0.0F, 1.0F);
    }

    public String speech() {
        return this.entityData.get(SPEECH);
    }

    /** Сказать вслух: реплика над головой, без строки в чате. */
    public void bubble(String line) {
        this.bubble(line, 44 + line.length() * 3 / 2);
    }

    public void bubble(String line, int ticks) {
        this.entityData.set(SPEECH, line.length() > 160 ? line.substring(0, 157) + "…" : line);
        this.speechLeft = ticks;
    }

    public boolean speaking() {
        return this.speechLeft > 0;
    }

    // ------------------------------------------------------------------ живой человек

    /** Обычное занятие и вещь в руках: к ним возвращается после жеста. */
    private int habit = Act.STAND;
    private net.minecraft.world.item.Item thing;
    private int gesture;
    private net.minecraft.world.entity.Entity seen;
    private int stare;
    /** До скольки блоков подойти к тому, на кого смотрит; 0 — стоять на месте. */
    private double close;

    /** Чем занят обычно: поза и вещь в руках (null — пусто). */
    public void habit(int act, net.minecraft.world.item.Item item) {
        this.habit = act;
        this.thing = item;
        if (this.gesture <= 0) {
            this.show(act, item);
        }
    }

    /** Жест на время: помахал, снял на телефон, закрыл лицо. Потом вернётся к своему делу. */
    public void gesture(int act, int ticks, net.minecraft.world.item.Item item) {
        this.gesture = ticks;
        this.show(act, item);
    }

    public boolean gesturing() {
        return this.gesture > 0;
    }

    private void show(int act, net.minecraft.world.item.Item item) {
        this.act(act);
        net.minecraft.world.item.ItemStack it = item == null ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(item);
        if (!net.minecraft.world.item.ItemStack.isSameItem(this.getMainHandItem(), it)) {
            this.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, it);
        }
    }

    /** Остановился и смотрит: крутят кого-то, кричат, собеседник говорит. */
    public void gape(net.minecraft.world.entity.Entity at, int ticks) {
        if (this.stare <= 0) {
            this.getNavigation().stop();
            this.getMoveControl().setWantedPosition(this.getX(), this.getY(), this.getZ(), 0.0);
        }

        this.seen = at;
        this.stare = ticks;
        this.close = 0.0;
    }

    /** Подойти к знакомому и остановиться в шаге: сейчас заговорят. */
    public void approach(net.minecraft.world.entity.Entity at, double near, int ticks) {
        this.gape(at, ticks);
        this.close = near;
    }

    public boolean gaping() {
        return this.stare > 0;
    }

    private void stares() {
        this.stare--;
        if (this.seen == null || this.seen.isRemoved()) {
            this.stare = 0;
            return;
        }

        this.getLookControl().setLookAt(this.seen, 14.0F, 30.0F);
        if (this.close > 0.0 && this.distanceTo(this.seen) > this.close) {
            if (this.getNavigation().isDone() || this.stare % 20 == 0) {
                this.getNavigation().moveTo(this.seen, 0.8);
            }

            return;
        }

        this.close = 0.0;
        this.getNavigation().stop();
        float yaw = (float)Math.toDegrees(Math.atan2(this.getX() - this.seen.getX(), this.seen.getZ() - this.getZ()));
        float off = net.minecraft.util.Mth.wrapDegrees(yaw - this.getYRot());
        if (Math.abs(off) > 20.0F) {
            float y = this.getYRot() + net.minecraft.util.Mth.clamp(off, -11.0F, 11.0F);
            this.setYRot(y);
            this.setYBodyRot(y);
        }
    }

    /** Поднять ли глаза на прохожего. */
    protected boolean notices() {
        return true;
    }

    public static Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new ModNpc.ApproachGoal());
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 12.0F, 1.0F) {
            @Override
            public boolean canUse() {
                return !ModNpc.this.steady() && ModNpc.this.notices() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !ModNpc.this.steady() && super.canContinueToUse();
            }
        });
    }

    /** Сам решает, куда смотреть: взгляд за каждым прохожим не водит. */
    protected boolean steady() {
        return false;
    }

    /** Корпус стоит туда, куда поставили, а не тянется за головой: сидящий не поворачивается вместе со стулом. */
    protected boolean square() {
        return this.isNoAi();
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                if (ModNpc.this.square()) {
                    ModNpc.this.yBodyRot = ModNpc.this.getYRot();
                    ModNpc.this.yHeadRot = net.minecraft.util.Mth.rotateIfNecessary(ModNpc.this.yHeadRot, ModNpc.this.yBodyRot, 75.0F);
                } else {
                    super.clientTick();
                }
            }
        };
    }

    protected double stopDistance() {
        return 2.5;
    }

    protected BlockPos approachSpot(ServerPlayer p) {
        return null;
    }

    protected double walkSpeed() {
        return 1.05;
    }

    protected abstract void serverTick(ServerPlayer var1, double var2);

    protected abstract MutableComponent speakerName();

    public UUID target() {
        return this.target;
    }

    protected ServerPlayer targetPlayer() {
        MinecraftServer server = this.level().getServer();
        if (server != null && this.target != null) {
            ServerPlayer p = server.getPlayerList().getPlayer(this.target);
            return p != null && p.level() == this.level() ? p : null;
        } else {
            return null;
        }
    }

    public void sayTo(ServerPlayer p, String line) {
        this.say(p, line);
    }

    protected void say(ServerPlayer p, String line) {
        this.bubble(line);
        ModChat.send(p, Component.literal("<").append(this.speakerName()).append("> ").append(Component.literal(line).withStyle(ChatFormatting.GRAY)));
        this.level().playSound(null, this.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1.0F, 0.9F);
    }

    protected void leave(int ticks) {
        if (this.leaveTimer < 0) {
            this.leaveTimer = ticks;
        }
    }

    protected void vanish() {
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.0, this.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
        }

        this.discard();
    }

    protected boolean follows() {
        return true;
    }

    private boolean puppet;

    /** Участник сцены (задержание, конвой, суд): сам не ходит, его ведёт сценарий. */
    public void puppet() {
        this.puppet = true;
        this.noPhysics = true;
        this.setNoAi(true);
        this.setNoGravity(true);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
    }

    public boolean isPuppet() {
        return this.puppet;
    }

    /** Снова живёт сам: ходит, поворачивается, держится на земле. */
    public void free() {
        this.puppet = false;
        this.aim = Float.NaN;
        this.noPhysics = false;
        this.setNoAi(false);
        this.setNoGravity(false);
    }

    public void stand(Vec3 p, float yaw) {
        this.setPos(p);
        this.look(yaw, 0.0F);
    }

    /** Куда смотреть в сцене: повернуться просят один раз, а поворот идёт несколько тактов. */
    private float aim = Float.NaN;

    public void look(float yaw, float pitch) {
        this.aim = yaw;
        this.turn(yaw, pitch);
    }

    private void turn(float yaw, float pitch) {
        float y = this.getYRot() + net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(yaw - this.getYRot()), -18.0F, 18.0F);
        this.setYRot(y);
        this.setYHeadRot(y);
        this.setYBodyRot(y);
        this.setXRot(pitch);
    }

    public void lookAt(Vec3 at) {
        double dx = at.x - this.getX();
        double dz = at.z - this.getZ();
        if (dx * dx + dz * dz > 0.01) {
            this.look((float)Math.toDegrees(Math.atan2(-dx, dz)), (float)Math.toDegrees(-Math.atan2(at.y - this.getY(), Math.hypot(dx, dz))));
        }
    }

    protected boolean catchesUp() {
        return true;
    }

    protected void idleTick() {
    }

    @Override
    public void tick() {
        super.tick();
        if (this.speechLeft > 0 && --this.speechLeft == 0) {
            this.entityData.set(SPEECH, "");
        }

        if (this.puppet && !this.level().isClientSide() && !Float.isNaN(this.aim) && !this.isPassenger() && Math.abs(net.minecraft.util.Mth.wrapDegrees(this.aim - this.getYRot())) > 0.5F) {
            this.turn(this.aim, this.getXRot());
        }

        if (this.level() instanceof ServerLevel && !this.puppet) {
            if (this.gesture > 0 && --this.gesture == 0) {
                this.show(this.habit, this.thing);
            }

            if (!this.follows()) {
                if (this.stare > 0) {
                    this.stares();
                } else {
                    this.idleTick();
                }
            } else {
                ServerPlayer p = this.targetPlayer();
                if (p == null || this.distanceTo(p) > 128.0F) {
                    this.vanish();
                } else if (this.leaveTimer >= 0) {
                    if (this.leaveTimer-- == 0) {
                        this.vanish();
                    }
                } else {
                    double dist = this.distanceTo(p);
                    if (this.catchesUp() && this.tickCount % 40 == 0 && !this.isNear(p)) {
                        boolean pathOver = this.getNavigation().isDone() || this.getNavigation().isStuck();
                        boolean noProgress = dist > 8.0 && dist > this.lastDist - 0.5;
                        this.stuckChecks = !pathOver && !noProgress ? 0 : this.stuckChecks + 1;
                        this.lastDist = dist;
                        if (this.stuckChecks >= 3 || this.tickCount > 600) {
                            this.stuckChecks = 0;
                            BlockPos spot = sightSpot((ServerLevel)this.level(), p);
                            ((ServerLevel)this.level()).sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
                            this.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
                            this.getNavigation().stop();
                        }
                    }

                    this.serverTick(p, dist);
                }
            }
        }
    }

    protected boolean isNear(ServerPlayer p) {
        return this.distanceTo(p) < this.stopDistance() + 1.5 && this.hasLineOfSight(p);
    }

    protected static BlockPos sightSpot(ServerLevel level, ServerPlayer p) {
        RandomSource r = p.getRandom();
        BlockPos home = p.blockPosition();

        for (int i = 0; i < 60; i++) {
            BlockPos c = home.offset(r.nextInt(7) - 3, r.nextInt(3) - 1, r.nextInt(7) - 3);
            if (!c.equals(home) && standable(level, c)) {
                Vec3 eye = new Vec3(c.getX() + 0.5, c.getY() + 1.6, c.getZ() + 0.5);
                BlockHitResult hit = level.clip(new ClipContext(eye, p.getEyePosition(), Block.COLLIDER, Fluid.NONE, p));
                if (hit.getType() == Type.MISS) {
                    return c;
                }
            }
        }

        return home;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
    }

    public static <T extends ModNpc> T spawn(EntityType<T> type, ServerPlayer p, BlockPos prefer) {
        ServerLevel level = p.level();
        T npc = (T)type.create(level, EntitySpawnReason.EVENT);
        if (npc == null) {
            return null;
        }

        npc.target = p.getUUID();
        BlockPos spot = findSpot(level, npc, p, prefer, 8, 14, true);
        npc.setPos(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        npc.setYRot(p.getRandom().nextFloat() * 360.0F);
        level.addFreshEntity(npc);
        level.sendParticles(ParticleTypes.POOF, npc.getX(), npc.getY() + 1.0, npc.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
        return npc;
    }

    private static boolean outdoors(ServerLevel level, BlockPos pos) {
        return level.getHeight(Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY();
    }

    private static boolean standable(ServerLevel level, BlockPos pos) {
        BlockState at = level.getBlockState(pos);
        BlockState above = level.getBlockState(pos.above());
        BlockState below = level.getBlockState(pos.below());
        return at.getCollisionShape(level, pos).isEmpty()
            && at.getFluidState().isEmpty()
            && above.getCollisionShape(level, pos.above()).isEmpty()
            && below.isFaceSturdy(level, pos.below(), Direction.UP);
    }

    public static BlockPos findSpot(ServerLevel level, Mob probe, ServerPlayer p, BlockPos prefer, int minR, int maxR, boolean checkPath) {
        RandomSource r = p.getRandom();
        BlockPos home = p.blockPosition();
        int pathChecks = 0;
        if (prefer != null) {
            for (int i = 0; i < 25; i++) {
                BlockPos c = i == 0 ? prefer : prefer.offset(r.nextInt(5) - 2, r.nextInt(5) - 2, r.nextInt(5) - 2);
                if (standable(level, c) && outdoors(level, c) && (!checkPath || reachable(probe, c, home))) {
                    return c;
                }
            }
        }

        for (int attempt = 0; attempt < 60 && pathChecks < 16; attempt++) {
            double angle = r.nextDouble() * Math.PI * 2.0;
            int dist = minR + r.nextInt(Math.max(1, maxR - minR + 1));
            int x = home.getX() + (int)Math.round(Math.cos(angle) * dist);
            int z = home.getZ() + (int)Math.round(Math.sin(angle) * dist);

            for (int dy = 4; dy >= -6; dy--) {
                BlockPos c = new BlockPos(x, home.getY() + dy, z);
                if (standable(level, c)) {
                    if (!checkPath) {
                        return c;
                    }

                    pathChecks++;
                    if (reachable(probe, c, home)) {
                        return c;
                    }
                    break;
                }
            }
        }

        for (int i = 0; i < 40; i++) {
            BlockPos c = home.offset(r.nextInt(5) - 2, r.nextInt(3) - 1, r.nextInt(5) - 2);
            if (!c.equals(home) && standable(level, c)) {
                return c;
            }
        }

        return home;
    }

    private static boolean reachable(Mob probe, BlockPos from, BlockPos to) {
        probe.setPos(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        probe.setOnGround(true);
        Path path = probe.getNavigation().createPath(to, 1);
        return path != null && path.canReach();
    }

    private class ApproachGoal extends Goal {
        ApproachGoal() {
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            ServerPlayer p = ModNpc.this.targetPlayer();
            if (p != null && ModNpc.this.leaveTimer < 0) {
                BlockPos spot = ModNpc.this.approachSpot(p);
                return spot != null ? ModNpc.this.blockPosition().distSqr(spot) > 2.0 : ModNpc.this.distanceTo(p) > ModNpc.this.stopDistance();
            } else {
                return false;
            }
        }

        @Override
        public boolean canContinueToUse() {
            return this.canUse();
        }

        @Override
        public void tick() {
            ServerPlayer p = ModNpc.this.targetPlayer();
            if (p != null && ModNpc.this.tickCount % 10 == 0) {
                BlockPos spot = ModNpc.this.approachSpot(p);
                if (spot != null) {
                    ModNpc.this.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, ModNpc.this.walkSpeed());
                } else {
                    ModNpc.this.getNavigation().moveTo(p, ModNpc.this.walkSpeed());
                }
            }
        }

        @Override
        public void stop() {
            ModNpc.this.getNavigation().stop();
        }
    }
}
