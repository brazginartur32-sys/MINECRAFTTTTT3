package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.entity.ModNpc;
import java.util.function.Consumer;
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

public class CityNpcEntity extends ModNpc {
    public static final int RESIDENT = 0;
    public static final int EXCHANGE = 1;
    public static final int MARKET = 2;
    public static final int CLERK = 3;
    public static final int TAXI = 4;
    public static final int BORDER = 5;
    public static final int CUSTOMS = 6;
    public static final int PASSENGER = 7;
    /** Начальник на работе (или Биржа труда): нанимает и выдаёт задания. */
    public static final int BOSS = 8;
    /** Продавец, официант, билетёр, врач: меню — CityService. */
    public static final int SERVICE = 9;
    /** Прибавка к номеру внешности: женщина. */
    public static final int LADY = 100;
    private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(CityNpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(CityNpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> NAME = SynchedEntityData.defineId(CityNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> INFO = SynchedEntityData.defineId(CityNpcEntity.class, EntityDataSerializers.STRING);
    public static Consumer<CityNpcEntity> clientOpen = e -> {};
    public int slot = -1;

    public CityNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setInvulnerable(true);
        this.setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROLE, 0);
        builder.define(SKIN, 0);
        builder.define(NAME, "");
        builder.define(INFO, "");
    }

    public int role() {
        return this.entityData.get(ROLE);
    }

    public int skin() {
        return this.entityData.get(SKIN);
    }

    public String name() {
        return this.entityData.get(NAME);
    }

    public String info() {
        return this.entityData.get(INFO);
    }

    public void setup(int role, int skin, String name) {
        this.entityData.set(ROLE, role);
        this.entityData.set(SKIN, skin + (lady(name) ? LADY : 0));
        this.entityData.set(NAME, name);
        this.setCustomName(Component.literal(name));
        this.setCustomNameVisible(false);
    }

    /** Имя женское: «Грета Фельдгоф», «Фрау Захер», «Провизор Анна». */
    public static boolean lady(String name) {
        String[] w = name.split(" ");
        if (w[0].equals("Дядя") || w[0].equals("Господин")) {
            return false;
        }

        if (w[0].equals("Фрау") || w[0].equals("Ингрид") || w[0].equals("Лизель")) {
            return true;
        }

        for (int i = 0; i < Math.min(2, w.length); i++) {
            if (w[i].endsWith("а") || w[i].endsWith("я")) {
                return true;
            }
        }

        return false;
    }

    /** На каждого прохожего не смотрят: только на того, кто подошёл, и изредка по сторонам. */
    @Override
    protected boolean notices() {
        return this.random.nextInt(70) == 0 || this.level().getNearestPlayer(this, 3.5) != null;
    }

    public void setInfo(String info) {
        if (!info.equals(this.info())) {
            this.entityData.set(INFO, info);
        }
    }

    @Override
    protected boolean follows() {
        return false;
    }

    @Override
    protected void idleTick() {
        if (this.role() == 7) {
            RailPassengers.idle(this);
        } else {
            CityLife.idle(this);
        }
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal(this.name());
    }

    @Override
    protected double walkSpeed() {
        return 0.8;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }

        if (this.role() == 0) {
            if (player instanceof ServerPlayer sp) {
                CityLife.talk(sp, this);
            }

            return InteractionResult.SUCCESS;
        } else if (this.role() == 7) {
            if (player instanceof ServerPlayer sp) {
                RailPassengers.talk(sp, this);
            }

            return InteractionResult.SUCCESS;
        } else {
            if (this.level().isClientSide()) {
                clientOpen.accept(this);
            } else if (player instanceof ServerPlayer sp) {
                CityLife.opened(sp, this);
            }

            return InteractionResult.SUCCESS;
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof ServerPlayer sp && !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            com.mavmavcat.domkredit.law.Abroad.hit(sp, this);
        }

        return false;
    }

    @Override
    public boolean isPushable() {
        // жители идут по своей полосе и друг друга не толкают — иначе у дверей собиралась толпа
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }
}
