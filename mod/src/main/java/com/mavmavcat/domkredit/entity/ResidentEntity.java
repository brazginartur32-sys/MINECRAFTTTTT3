package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.law.LawService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class ResidentEntity extends ModNpc {
    private int houseId = -1;
    private BlockPos home = BlockPos.ZERO;
    private int radius = 7;
    private BlockPos street;

    public ResidentEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setInvulnerable(true);
        this.setPersistenceRequired();
    }

    public void setup(int houseId, String name, BlockPos home, int radius) {
        this.houseId = houseId;
        this.personName = name;
        this.home = home;
        this.radius = radius;
        this.setHomeTo(home, radius);
        this.setCustomName(Component.literal(name).withStyle(ChatFormatting.GREEN));
        this.setCustomNameVisible(true);
    }

    public int houseId() {
        return this.houseId;
    }

    public BlockPos home() {
        return this.home;
    }

    public void evacuate(BlockPos to) {
        this.street = to;
        this.getNavigation().stop();
        this.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        this.setHomeTo(to, 3);
    }

    public void comeHome() {
        this.street = null;
        this.getNavigation().stop();
        this.setHomeTo(this.home, this.radius);
        this.teleportTo(this.home.getX() + 0.5, this.home.getY(), this.home.getZ() + 0.5);
    }

    @Override
    protected boolean follows() {
        return false;
    }

    @Override
    protected boolean notices() {
        return this.random.nextInt(70) == 0 || this.level().getNearestPlayer(this, 4.5) != null;
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.6));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.45));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    protected void idleTick() {
        if (this.houseId >= 0 && this.tickCount % 40 == 0) {
            BlockPos anchor = this.street != null ? this.street : this.home;
            int r = this.street != null ? 3 : this.radius;
            if (!this.hasHome() || !this.getHomePosition().equals(anchor)) {
                this.setHomeTo(anchor, r);
            }

            if (this.distanceToSqr(anchor.getX() + 0.5, anchor.getY(), anchor.getZ() + 0.5) > (r + 6.0) * (r + 6.0)
                || this.isInWall()
                || this.getY() < anchor.getY() - 1.5) {
                this.getNavigation().stop();
                this.teleportTo(anchor.getX() + 0.5, anchor.getY(), anchor.getZ() + 0.5);
            }
        }

        if (this.houseId >= 0 && this.tickCount % 200 == 40 && !this.gesturing()) {
            this.habits();
        }
    }

    /** У калитки не стоят столбом: телефон, цветы, руки за спину, зевнул. */
    private void habits() {
        int k = this.random.nextInt(10);
        net.minecraft.world.item.Item phone = com.mavmavcat.domkredit.ModItems.PHONE;
        if (this.street != null) {
            // дома нет: стоят с узелком и смотрят туда, где была крыша
            this.habit(k < 4 ? Act.CROSSED : k < 6 ? Act.LOOKOUT : k < 8 ? Act.PHONE : Act.STAND, k >= 6 && k < 8 ? phone : null);
        } else if (k < 3) {
            this.habit(Act.PHONE, phone);
        } else if (k < 5) {
            this.habit(Act.BACK, null);
        } else if (k == 5) {
            this.habit(Act.CROSSED, null);
        } else {
            this.habit(Act.STAND, null);
            if (k == 6) {
                this.gesture(Act.YAWN, 62, null);
            }
        }
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal(this.personName).withStyle(ChatFormatting.GREEN);
    }

    @Override
    public boolean shouldBeSaved() {
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof ServerPlayer sp && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            LawService.assault(sp, this);
        }

        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp && hand == InteractionHand.MAIN_HAND && com.mavmavcat.domkredit.law.President.meet(sp, this)) {
            return InteractionResult.SUCCESS;
        }

        if (player instanceof ServerPlayer sp) {
            String war = com.mavmavcat.domkredit.war.WarService.phrase(sp, this.houseId);
            this.say(sp, war != null ? war : LawService.greeting(sp, this.houseId));
        }

        return InteractionResult.SUCCESS;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("DomHouse", this.houseId);
        out.putLong("DomHome", this.home.asLong());
        out.putInt("DomRadius", this.radius);
        out.putString("DomName", this.personName);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        this.houseId = in.getIntOr("DomHouse", -1);
        this.home = BlockPos.of(in.getLongOr("DomHome", 0L));
        this.radius = in.getIntOr("DomRadius", 7);
        this.personName = in.getStringOr("DomName", "");
        if (this.houseId >= 0) {
            this.setup(this.houseId, this.personName, this.home, this.radius);
        }
    }
}
