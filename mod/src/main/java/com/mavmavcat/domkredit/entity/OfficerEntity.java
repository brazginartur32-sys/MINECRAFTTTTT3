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
            default -> ChatFormatting.GRAY;
        };
    }

    @Override
    protected boolean follows() {
        return false;
    }

    @Override
    protected void idleTick() {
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

        if (player instanceof ServerPlayer sp) {
            Menu.open(sp, this, null);
        }

        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}
