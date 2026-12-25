package com.mavmavcat.domkredit.item;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.UseOnContext;

public class HouseDeedItem extends Item {
    public HouseDeedItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(BankData.OwnedHouse h, HouseType type, String ownerName) {
        ItemStack stack = new ItemStack(ModItems.HOUSE_DEED);
        CompoundTag tag = new CompoundTag();
        tag.putInt("house", h.id);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.ITEM_NAME, Component.literal("Документ на дом: " + type.title));
        Blueprint b = type.blueprint(h.furnished);
        stack.set(
            DataComponents.LORE,
            new ItemLore(
                List.of(
                    line("Владелец: " + ownerName, ChatFormatting.GRAY),
                    line(h.furnished ? "С мебелью" : "Без мебели", ChatFormatting.GRAY),
                    line("Участок: " + b.width + " × " + b.depth + " блоков", ChatFormatting.GRAY),
                    line(h.loanId >= 0 ? "Куплен в рассрочку" : "Оплачен полностью", h.loanId >= 0 ? ChatFormatting.GOLD : ChatFormatting.GREEN),
                    line("ПКМ по земле — показать место", ChatFormatting.YELLOW),
                    line("ПКМ ещё раз — построить, Shift+ПКМ — повернуть", ChatFormatting.YELLOW)
                )
            )
        );
        return stack;
    }

    private static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(style -> style.withItalic(false).withColor(color));
    }

    public static int houseId(ItemStack stack) {
        if (!stack.is(ModItems.HOUSE_DEED)) {
            return -1;
        }

        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? -1 : data.copyTag().getIntOr("house", -1);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getPlayer() instanceof ServerPlayer p) {
            MinecraftServer server = p.level().getServer();
            BankData data = BankData.get(server);
            ItemStack stack = ctx.getItemInHand();
            BankData.OwnedHouse h = data.house(houseId(stack));
            if (h == null) {
                ModChat.send(p, BankService.bank("Этот документ недействителен."));
                return InteractionResult.FAIL;
            }

            if (!h.owner.equals(p.getUUID())) {
                ModChat.send(p, BankService.bank("Это не ваш документ. Дом оформлен на другого игрока."));
                return InteractionResult.FAIL;
            }

            if (h.placed) {
                p.setItemInHand(ctx.getHand(), ItemStack.EMPTY);
                ModChat.send(p, BankService.bank("Этот дом уже построен. Документ сдан в архив."));
                return InteractionResult.SUCCESS;
            }

            BlockPos pos = ctx.getClickedPos();
            if (p.level().getBlockState(pos).canBeReplaced()) {
                pos = pos.below();
            }

            HouseType type = HouseType.byId(h.type);
            Blueprint b = type.blueprint(h.furnished);
            if (com.mavmavcat.domkredit.rail.Country.foreignAt(pos.getX(), pos.getZ())
                || com.mavmavcat.domkredit.rail.Country.foreignAt(pos.getX() + b.width, pos.getZ() + b.depth)
                || com.mavmavcat.domkredit.rail.Country.foreignAt(pos.getX() - b.width, pos.getZ() - b.depth)) {
                BuildManager.clearPending(p);
                ModChat.send(
                    p,
                    BankService.bank(
                        "Здесь территория " + com.mavmavcat.domkredit.rail.RailConfig.get().countryOf
                            + ": строить свой дом за границей нельзя — там дом можно только купить (ратуша "
                            + com.mavmavcat.domkredit.rail.RailConfig.get().foreignCity + "). Поставьте дом у нас, до КПП."
                    )
                );
                return InteractionResult.FAIL;
            }
            long now = p.level().getGameTime();
            BuildManager.Pending pd = BuildManager.pending(p);
            if (pd == null || pd.houseId() != h.id || !pd.pos().equals(pos)) {
                int rot = BuildManager.rotationFor(p.getDirection());
                BuildManager.setPending(p, new BuildManager.Pending(h.id, pos, rot, now + 600L));
                ModChat.send(
                    p,
                    BankService.bank(
                        "Контур «"
                            + type.title
                            + "» ("
                            + b.width
                            + "×"
                            + b.depth
                            + ") показан частицами, сердечко — вход. ПКМ ещё раз по этому блоку — строить, Shift+ПКМ — повернуть."
                    )
                );
                return InteractionResult.SUCCESS;
            } else if (p.isShiftKeyDown()) {
                BuildManager.setPending(p, new BuildManager.Pending(h.id, pos, pd.rotation() + 1 & 3, now + 600L));
                ModChat.send(p, BankService.bank("Дом повёрнут. ПКМ по тому же блоку — строить."));
                return InteractionResult.SUCCESS;
            } else {
                String clash = BuildManager.overlap(server, p.level().dimension().identifier().toString(), b, pos, pd.rotation(), h.id);
                if (clash != null) {
                    ModChat.send(p, BankService.bank("Здесь уже стоит «" + clash + "». Выберите другое место или поверните дом (Shift+ПКМ)."));
                    return InteractionResult.FAIL;
                } else if (BuildManager.taken(p.level(), b, pos, pd.rotation()) instanceof String busy) {
                    ModChat.send(p, BankService.bank("Здесь строить нельзя: тут " + busy + ". Отойдите в сторону или поверните дом (Shift+ПКМ)."));
                    return InteractionResult.FAIL;
                } else {
                    BuildManager.clearPending(p);
                    h.placed = true;
                    h.origin = pos;
                    h.rotation = pd.rotation();
                    h.dimension = p.level().dimension().identifier().toString();
                    data.setDirty();
                    p.setItemInHand(ctx.getHand(), ItemStack.EMPTY);
                    ModChat.send(p, BankService.bank("Бригада строителей приступила к работе! Отойдите немного, чтобы не мешать."));
                    p.level().playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6F, 1.2F);
                    BankService.startBuild(server, h);
                    return InteractionResult.SUCCESS;
                }
            }
        } else {
            return InteractionResult.SUCCESS;
        }
    }
}
