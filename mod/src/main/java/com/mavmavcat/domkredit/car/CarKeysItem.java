package com.mavmavcat.domkredit.car;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

public class CarKeysItem extends Item {
    public CarKeysItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(BankData.OwnedCar car, CarType type) {
        ItemStack stack = new ItemStack(ModItems.CAR_KEYS);
        CompoundTag tag = new CompoundTag();
        tag.putInt("car", car.id);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.ITEM_NAME, Component.literal("Ключи: " + type.title));
        stack.set(
            DataComponents.LORE,
            new ItemLore(
                List.of(
                    line("Максимум " + type.kmh() + " км/ч", ChatFormatting.GRAY),
                    line(car.loanId >= 0 ? "Куплена в кредит" : "Оплачена полностью", car.loanId >= 0 ? ChatFormatting.GOLD : ChatFormatting.GREEN),
                    line("ПКМ по земле — выгнать машину", ChatFormatting.YELLOW),
                    line("Shift+ПКМ по машине — обратно в ключи", ChatFormatting.YELLOW)
                )
            )
        );
        return stack;
    }

    private static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(style -> style.withItalic(false).withColor(color));
    }

    public static int carId(ItemStack stack) {
        if (!stack.is(ModItems.CAR_KEYS)) {
            return -1;
        }

        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? -1 : data.copyTag().getIntOr("car", -1);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getPlayer() instanceof ServerPlayer p) {
            BankData data = BankData.get(p.level().getServer());
            BankData.OwnedCar rec = data.car(carId(ctx.getItemInHand()));
            if (rec != null && rec.owner.equals(p.getUUID())) {
                CarType type = CarType.byId(rec.type);
                BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
                ServerLevel level = p.level();
                CarEntity car = ModEntities.car(type).create(level, EntitySpawnReason.SPAWN_ITEM_USE);
                if (car == null) {
                    return InteractionResult.FAIL;
                }

                boolean wasParked = rec.parked;
                BlockPos wasAt = rec.lastPos;
                rec.token++;
                rec.parked = true;
                rec.lastPos = pos;
                data.setDirty();
                car.setOwner(p.getUUID(), rec.id, rec.token);
                car.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), 0.0F);
                car.setYBodyRot(p.getYRot());
                car.setYHeadRot(p.getYRot());
                if (car.getBoundingBox().intersects(p.getBoundingBox().inflate(0.2))) {
                    Vec3 look = Vec3.directionFromRotation(0.0F, p.getYRot());
                    double push = type.width / 2.0F + 0.9;
                    car.snapTo(p.getX() + look.x * push, pos.getY(), p.getZ() + look.z * push, p.getYRot(), 0.0F);
                }

                if (!level.noCollision(car)) {
                    ModChat.send(p, BankService.bank("Здесь тесно — машина не помещается. Найдите место посвободнее."));
                    rec.token--;
                    rec.parked = wasParked;
                    rec.lastPos = wasAt;
                    return InteractionResult.FAIL;
                } else {
                    level.addFreshEntity(car);
                    p.setItemInHand(ctx.getHand(), ItemStack.EMPTY);
                    level.playSound(null, pos, SoundEvents.IRON_DOOR_OPEN, SoundSource.NEUTRAL, 1.0F, 0.8F);
                    ModChat.send(p, BankService.bank("«" + type.title + "» подана! ПКМ по машине — сесть за руль."));
                    return InteractionResult.SUCCESS;
                }
            } else {
                ModChat.send(p, BankService.bank("Эти ключи не подходят ни к одной вашей машине."));
                return InteractionResult.FAIL;
            }
        } else {
            return InteractionResult.SUCCESS;
        }
    }
}
