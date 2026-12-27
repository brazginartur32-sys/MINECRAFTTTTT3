package com.mavmavcat.domkredit;

import com.mavmavcat.domkredit.car.CarKeysItem;
import com.mavmavcat.domkredit.item.HouseDeedItem;
import com.mavmavcat.domkredit.item.PhoneItem;
import com.mavmavcat.domkredit.power.Battery;
import com.mavmavcat.domkredit.power.PowerBankItem;
import com.mavmavcat.domkredit.rail.RailGoods;
import java.util.function.Function;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.component.Consumables;

public final class ModItems {
    public static final Item PHONE = register(
        "phone", PhoneItem::new, new Properties().stacksTo(1).rarity(Rarity.UNCOMMON).component(ModComponents.CHARGE, 100000)
    );
    public static final Item HOUSE_DEED = register("house_deed", HouseDeedItem::new, new Properties().stacksTo(1).rarity(Rarity.RARE));
    public static final Item CAR_KEYS = register("car_keys", CarKeysItem::new, new Properties().stacksTo(1).rarity(Rarity.RARE));
    public static final Item PARCEL = register("parcel", Item::new, new Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final Item SIGN_30 = register("sign_30", Item::new, new Properties());
    public static final Item SIGN_50 = register("sign_50", Item::new, new Properties());
    public static final Item SIGN_END30 = register("sign_end30", Item::new, new Properties());
    public static final Item SIGN_END50 = register("sign_end50", Item::new, new Properties());
    public static final Item SIGN_STOP = register("sign_stop", Item::new, new Properties());
    public static final Item SIGN_PARKING = register("sign_parking", Item::new, new Properties());
    public static final Item SIGN_NATURE = register("sign_nature", Item::new, new Properties());
    public static final Item POWERBANK = register(
        "powerbank",
        PowerBankItem::new,
        new Properties()
            .stacksTo(1)
            .component(ModComponents.CHARGE, 100000)
            .component(ModComponents.CABLE, false)
            .component(DataComponents.CUSTOM_MODEL_DATA, Battery.bankLook())
    );
    public static final Item CABLE = register("cable", Item::new, new Properties().stacksTo(16));
    public static final Item CHARGER = register("charger", Item::new, new Properties().stacksTo(16));
    public static final Item RAIL_CHIPS = register("rail_chips", Item::new, new Properties().stacksTo(16).food(new FoodProperties(3, 0.4F, false)));
    public static final Item RAIL_WATER = register(
        "rail_water", Item::new, new Properties().stacksTo(16).food(new FoodProperties(1, 0.6F, true), Consumables.DEFAULT_DRINK)
    );
    public static final Item RAIL_BATTERY = register("rail_battery", RailGoods.BatteryItem::new, new Properties().stacksTo(16));
    public static final Item RAIL_GLUE = register("rail_glue", RailGoods.GlueItem::new, new Properties().stacksTo(16));
    public static final Item TALER = register("taler", Item::new, new Properties().stacksTo(64));
    /** Кредо — деньги Кредитограда: монета и купюры. */
    public static final Item KREDO = register("kredo", Item::new, new Properties().stacksTo(64));
    public static final Item KREDO_10 = register("kredo_10", Item::new, new Properties().stacksTo(64));
    public static final Item KREDO_100 = register("kredo_100", Item::new, new Properties().stacksTo(64));
    public static final Item KREDO_1000 = register("kredo_1000", Item::new, new Properties().stacksTo(64));
    /** Переносной зенитный комплекс: выдают на время войны. */
    public static final Item IGLA = register("igla", com.mavmavcat.domkredit.item.IglaItem::new, new Properties().stacksTo(1).rarity(Rarity.RARE));
    public static final Item PASSPORT = register("passport", Item::new, new Properties().stacksTo(1));
    public static final CreativeModeTab TAB = Registry.register(
        BuiltInRegistries.CREATIVE_MODE_TAB,
        DomKredit.id("tab"),
        FabricItemGroup.builder().title(Component.literal("Дом в кредит")).icon(() -> new ItemStack(PHONE)).displayItems((params, output) -> {
            output.accept(PHONE);
            output.accept(ModBlocks.SOCKET_ITEM);
            output.accept(CHARGER);
            output.accept(POWERBANK);
            output.accept(CABLE);
            output.accept(RAIL_CHIPS);
            output.accept(RAIL_WATER);
            output.accept(RAIL_BATTERY);
            output.accept(RAIL_GLUE);
            output.accept(KREDO);
            output.accept(KREDO_10);
            output.accept(KREDO_100);
            output.accept(KREDO_1000);
            output.accept(IGLA);
            output.accept(TALER);
            output.accept(PASSPORT);
            output.accept(ModBlocks.ROUTER_ITEM);
        }).build()
    );

    private ModItems() {
    }

    private static Item register(String name, Function<Properties, Item> factory, Properties props) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, DomKredit.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
    }

    public static void init() {
    }
}
