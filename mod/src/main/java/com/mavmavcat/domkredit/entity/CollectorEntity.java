package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class CollectorEntity extends ModNpc {
    private static final String[] NAMES = new String[]{"Виктор", "Геннадий", "Эдуард", "Аркадий", "Борис", "Толик", "Вадим", "Стас"};
    private static final String[] STAGE1 = new String[]{
        "Добрый день. Служба взыскания Изумрудного банка. У вас просрочен платёж.",
        "Вы, наверное, просто забыли? Давайте оплатим прямо сейчас — нажмите на меня.",
        "Мы не торопим... Хотя нет, торопим.",
        "Банк ценит своих клиентов. Особенно платёжеспособных.",
        "Сумма к оплате: %s. Это же совсем немного.",
        "Хорошая погода сегодня, правда? Для оплаты кредита — идеальная."
    };
    private static final String[] STAGE2 = new String[]{
        "Мы звонили. Вы не брали трубку. Теперь мы здесь.",
        "Не уходите от разговора, пожалуйста.",
        "Красивый у вас дом. Будет обидно, если придётся его... переоформить.",
        "Каждый день просрочки — пеня. Считаем вместе: %s.",
        "Соседи уже спрашивают, почему мы к вам ходим.",
        "Мы же не звери. Мы просто очень настойчивые."
    };
    private static final String[] STAGE3 = new String[]{
        "Разговоры закончились. Приступаем к описи имущества.",
        "Мы работаем без выходных. В отличие от ваших платежей.",
        "Изумрудный банк всегда получает своё.",
        "Будем приходить каждый день, пока не погасите %s.",
        "Карманы, пожалуйста, выверните. Это для протокола.",
        "Вы думали, в шахте мы вас не найдём?"
    };
    private static final String[] BYE_PAID = new String[]{
        "Приятно иметь с вами дело. Всего доброго!",
        "Вот видите, это было несложно. До встречи... надеюсь, не скорой.",
        "Платёж получен. Хорошего дня и своевременных платежей!"
    };
    private static final int STAY = 600;
    private int loanId = -1;
    private int stage = 1;
    private int life = 1200;
    private int talkCooldown = 30;
    private boolean arrived;
    private boolean punished;
    private boolean lead;
    private String note;
    private boolean seizure;
    private String loanTitle = "";
    private BlockPos waitAt;
    private boolean toldWaiting;

    public CollectorEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.PAPER));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal("Коллектор " + this.personName).withStyle(ChatFormatting.DARK_RED);
    }

    @Override
    protected double walkSpeed() {
        return this.stage >= 3 ? 1.3 : 1.05;
    }

    public static void dispatch(ServerPlayer p, BankData.Loan loan, int stage, String note, boolean seizure) {
        ServerLevel level = p.level();
        RandomSource r = p.getRandom();
        String title = BankService.loanTitle(BankData.get(level.getServer()), loan);

        for (CollectorEntity c : level.getEntitiesOfClass(CollectorEntity.class, p.getBoundingBox().inflate(128.0))) {
            if (c.loanId == loan.id && c.leaveTimer < 0 && c.isAlive()) {
                c.leave(20);
            }
        }

        if (!seizure) {
            ModChat.send(
                p,
                BankService.bank("По кредиту «" + title + "» к вам выехал коллектор. К оплате: " + BankService.money(loan.amountDueNow(), loan.currency) + ".")
                    .withStyle(ChatFormatting.RED)
            );
        }

        level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.HOSTILE, 1.0F, 0.6F);
        CollectorEntity c = ModNpc.spawn(ModEntities.COLLECTOR, p, BankService.entranceNear(p, 48));
        if (c != null) {
            c.loanId = loan.id;
            c.stage = stage;
            c.lead = true;
            c.note = note;
            c.seizure = seizure;
            c.loanTitle = title;
            c.personName = NAMES[r.nextInt(NAMES.length)];
            c.talkCooldown = 20;
            c.setCustomName(Component.literal("Коллектор " + c.personName).withStyle(ChatFormatting.DARK_RED));
            c.setCustomNameVisible(true);
        }
    }

    public static void dismiss(ServerPlayer p, int loanId, boolean paid) {
        for (CollectorEntity c : p.level().getEntitiesOfClass(CollectorEntity.class, p.getBoundingBox().inflate(128.0))) {
            if (c.loanId == loanId && c.leaveTimer < 0) {
                if (paid && c.lead) {
                    c.say(p, BYE_PAID[c.random.nextInt(BYE_PAID.length)]);
                }

                c.leave(40 + c.random.nextInt(30));
                c.level().playSound(null, c.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 0.8F);
            }
        }
    }

    private String amountText() {
        BankData.Loan loan = BankData.get(this.level().getServer()).loan(this.loanId);
        return loan == null ? "" : BankService.money(loan.amountDueNow(), loan.currency);
    }

    @Override
    protected BlockPos approachSpot(ServerPlayer p) {
        if (this.tickCount % 20 == 1) {
            this.waitAt = BankService.insideOwnHouse(p) ? BankService.entranceNear(p, 48) : null;
        }

        return this.waitAt;
    }

    @Override
    protected boolean catchesUp() {
        return this.waitAt == null;
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
        if (this.waitAt != null && !this.toldWaiting && this.blockPosition().distSqr(this.waitAt) <= 9.0) {
            this.toldWaiting = true;
            this.life = Math.min(this.life, 600);
            this.say(p, "Я у вашего входа. Выйдите ко мне — или оплатите в телефоне, тогда уйду.");
        }

        if (this.seizure) {
            if (this.isNear(p) && !this.arrived) {
                this.arrived = true;
                this.say(p, this.note != null ? this.note : "Изъятие по решению банка.");
                this.life = 120;
            }

            if (--this.life <= 0) {
                this.leave(30);
            }
        } else {
            BankData.Loan loan = BankData.get(this.level().getServer()).loan(this.loanId);
            if (loan == null || loan.closed || BankService.now(this.level().getServer()) <= loan.nextDue) {
                this.leave(20);
            } else if (--this.life <= 0) {
                if (this.lead) {
                    this.say(p, "Ладно, на сегодня хватит. Но мы ещё вернёмся. Завтра.");
                }

                this.leave(30);
            } else {
                if (!this.lead && this.tickCount % 20 == 0 && !this.leadAround()) {
                    this.lead = true;
                }

                if (!this.lead) {
                    if (this.stage >= 2 && this.isNear(p) && this.tickCount % 40 == 0) {
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, this.stage >= 3 ? 1 : 0, false, false, true));
                    }
                } else {
                    if (this.isNear(p) && !this.arrived) {
                        this.arrived = true;
                        this.life = 600;

                        this.say(
                            p,
                            switch (this.stage) {
                                case 1 -> "Здравствуйте, "
                                    + p.getName().getString()
                                    + ". Я по кредиту «"
                                    + this.loanTitle
                                    + "»: к оплате "
                                    + this.amountText()
                                    + ". Нажмите на меня, чтобы оплатить.";
                                case 2 -> "Снова по кредиту «"
                                    + this.loanTitle
                                    + "». Долг сам себя не погасит: "
                                    + this.amountText()
                                    + ". Нажмите на меня, чтобы оплатить.";
                                default -> "Кредит «"
                                    + this.loanTitle
                                    + "», третий день просрочки. По решению банка изымаю то, что есть при вас, в счёт долга.";
                            }
                        );
                        this.talkCooldown = this.note != null ? 60 : 100;
                        if (this.stage >= 3) {
                            BankService.confiscate(p, this.loanId);
                        }
                    }

                    if (this.arrived && this.note != null && --this.talkCooldown <= 0) {
                        this.say(p, this.note);
                        this.note = null;
                        this.talkCooldown = 140 + this.random.nextInt(100);
                    } else {
                        if (this.stage >= 2 && this.isNear(p) && this.tickCount % 40 == 0) {
                            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, this.stage >= 3 ? 1 : 0, false, false, true));
                        }

                        if (--this.talkCooldown <= 0 && dist < 12.0) {
                            String[] lines = this.stage == 1 ? STAGE1 : (this.stage == 2 ? STAGE2 : STAGE3);
                            this.say(p, String.format(lines[this.random.nextInt(lines.length)], this.amountText()));
                            this.talkCooldown = 140 + this.random.nextInt(100);
                        }
                    }
                }
            }
        }
    }

    private boolean leadAround() {
        for (CollectorEntity c : this.level().getEntitiesOfClass(CollectorEntity.class, this.getBoundingBox().inflate(128.0))) {
            if (c != this && c.lead && c.loanId == this.loanId && c.isAlive() && c.leaveTimer < 0) {
                return true;
            }
        }

        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp && sp.getUUID().equals(this.target)) {
            String result = BankService.pay(sp, this.loanId, false);
            if (result.startsWith("Недостаточно")) {
                this.say(sp, "Денег нет? " + result + " Мы подождём... недолго.");
            }

            BankService.sync(sp, false, result);
            return InteractionResult.SUCCESS;
        } else {
            return super.mobInteract(player, hand);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof ServerPlayer sp && sp.getUUID().equals(this.target) && !this.punished) {
            this.punished = true;
            this.say(sp, "Нападение на сотрудника банка?! Это будет стоить вам дороже.");
            BankService.assault(level.getServer(), this.loanId, sp);
        }

        return super.hurtServer(level, source, amount);
    }
}
