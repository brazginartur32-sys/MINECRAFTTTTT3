package com.mavmavcat.domkredit;

import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.car.CarType;
import com.mavmavcat.domkredit.entity.AppraiserEntity;
import com.mavmavcat.domkredit.entity.CollectorEntity;
import com.mavmavcat.domkredit.entity.CourierEntity;
import com.mavmavcat.domkredit.entity.GuardEntity;
import com.mavmavcat.domkredit.entity.InspectorEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.MoverEntity;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.entity.ResidentEntity;
import com.mavmavcat.domkredit.entity.SeatEntity;
import com.mavmavcat.domkredit.metro.MetroCarEntity;
import com.mavmavcat.domkredit.metro.MetroStandEntity;
import com.mavmavcat.domkredit.rail.CityNpcEntity;
import com.mavmavcat.domkredit.rail.RailCarEntity;
import com.mavmavcat.domkredit.rail.RailNpcEntity;
import com.mavmavcat.domkredit.rail.RailStandEntity;
import com.mavmavcat.domkredit.taxi.TaxiEntity;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType.Builder;
import net.minecraft.world.phys.Vec3;

public final class ModEntities {
    public static final EntityType<CollectorEntity> COLLECTOR = register(
        "collector", Builder.of(CollectorEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10)
    );
    public static final EntityType<CourierEntity> COURIER = register(
        "courier", Builder.of(CourierEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10)
    );
    public static final EntityType<InspectorEntity> INSPECTOR = register(
        "inspector", Builder.of(InspectorEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10)
    );
    public static final EntityType<AppraiserEntity> APPRAISER = register(
        "appraiser", Builder.of(AppraiserEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10)
    );
    public static final EntityType<MoverEntity> MOVER = register(
        "mover", Builder.of(MoverEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10)
    );
    public static final EntityType<ResidentEntity> RESIDENT = register(
        "resident", Builder.of(ResidentEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10)
    );
    public static final EntityType<PoliceEntity> POLICE = register(
        "police", Builder.of(PoliceEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10)
    );
    public static final EntityType<GuardEntity> GUARD = register(
        "guard", Builder.of(GuardEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10)
    );
    public static final EntityType<com.mavmavcat.domkredit.entity.OfficerEntity> OFFICER = register(
        "officer",
        Builder.of(com.mavmavcat.domkredit.entity.OfficerEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).noSummon()
    );
    public static final EntityType<com.mavmavcat.domkredit.entity.SuspectEntity> SUSPECT = register(
        "suspect",
        Builder.of(com.mavmavcat.domkredit.entity.SuspectEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).noSummon()
    );
    public static final EntityType<SeatEntity> SEAT = register(
        "seat",
        Builder.of(SeatEntity::new, MobCategory.MISC).sized(0.2F, 0.2F).noSummon().clientTrackingRange(10).passengerAttachments(new Vec3(0.0, 0.05, 0.0))
    );
    public static final EntityType<TaxiEntity> TAXI = register(
        "taxi",
        Builder.of(TaxiEntity::new, MobCategory.MISC)
            .sized(1.85F, 1.8F)
            .eyeHeight(1.4F)
            .clientTrackingRange(10)
            .noSummon()
            .passengerAttachments(new Vec3(-0.34, 0.45, -0.125))
    );
    public static final EntityType<com.mavmavcat.domkredit.entity.PatrolCarEntity> PATROL_CAR = register(
        "patrol_car",
        Builder.of(com.mavmavcat.domkredit.entity.PatrolCarEntity::new, MobCategory.MISC).sized(1.85F, 1.8F).eyeHeight(1.4F).clientTrackingRange(12).updateInterval(1).noSummon()
    );
    public static final EntityType<com.mavmavcat.domkredit.entity.EscortEntity> ESCORT = register(
        "escort", Builder.of(com.mavmavcat.domkredit.entity.EscortEntity::new, MobCategory.MISC).sized(0.4F, 0.2F).clientTrackingRange(12).updateInterval(1).noSummon()
    );
    public static final EntityType<MetroCarEntity> METRO_CAR = register(
        "metro_car", Builder.of(MetroCarEntity::new, MobCategory.MISC).sized(2.8F, 3.8F).clientTrackingRange(16).updateInterval(100).noSummon()
    );
    public static final EntityType<MetroStandEntity> METRO_STAND = register(
        "metro_stand", Builder.of(MetroStandEntity::new, MobCategory.MISC).sized(0.4F, 0.2F).clientTrackingRange(16).updateInterval(100).noSummon()
    );
    public static final EntityType<RailCarEntity> RAIL_CAR = register(
        "rail_car", Builder.of(RailCarEntity::new, MobCategory.MISC).sized(3.0F, 4.0F).clientTrackingRange(16).updateInterval(100).noSummon()
    );
    public static final EntityType<RailNpcEntity> RAIL_INSPECTOR = register(
        "rail_inspector", Builder.of(RailNpcEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).noSummon()
    );
    public static final EntityType<RailNpcEntity> RAIL_VENDOR = register(
        "rail_vendor", Builder.of(RailNpcEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).noSummon()
    );
    public static final EntityType<RailNpcEntity> RAIL_BORDER = register(
        "rail_border", Builder.of(RailNpcEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).noSummon()
    );
    public static final EntityType<RailNpcEntity> RAIL_CUSTOMS = register(
        "rail_customs", Builder.of(RailNpcEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).noSummon()
    );
    public static final EntityType<CityNpcEntity> CITY_NPC = register(
        "city_npc", Builder.of(CityNpcEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).noSummon()
    );
    public static final EntityType<RailStandEntity> RAIL_STAND = register(
        "rail_stand", Builder.of(RailStandEntity::new, MobCategory.MISC).sized(0.4F, 0.2F).clientTrackingRange(16).updateInterval(100).noSummon()
    );
    private static final Map<CarType, EntityType<CarEntity>> CARS = new EnumMap<>(CarType.class);

    private ModEntities() {
    }

    private static <T extends Entity> EntityType<T> register(String name, Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, DomKredit.id(name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }

    public static EntityType<CarEntity> car(CarType t) {
        return CARS.get(t);
    }

    public static void init() {
        FabricDefaultAttributeRegistry.register(COLLECTOR, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(COURIER, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(INSPECTOR, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(APPRAISER, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(MOVER, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(RESIDENT, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(POLICE, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(GUARD, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(OFFICER, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(SUSPECT, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(RAIL_INSPECTOR, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(RAIL_VENDOR, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(CITY_NPC, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(RAIL_BORDER, ModNpc.createAttributes());
        FabricDefaultAttributeRegistry.register(RAIL_CUSTOMS, ModNpc.createAttributes());

        for (EntityType<CarEntity> t : CARS.values()) {
            FabricDefaultAttributeRegistry.register(t, CarEntity.createAttributes());
        }

        FabricDefaultAttributeRegistry.register(TAXI, TaxiEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(PATROL_CAR, TaxiEntity.createAttributes());
    }

    static {
        for (CarType t : CarType.values()) {
            CARS.put(
                t,
                register(
                    "car_" + t.id,
                    Builder.<CarEntity>of((type, level) -> new CarEntity(type, level, t), MobCategory.MISC)
                        .sized(t.width, t.height)
                        .eyeHeight(t.height * 0.8F)
                        .clientTrackingRange(10)
                        .noSummon()
                        .passengerAttachments(new Vec3(t.seatX, t.seatY, t.seatZ))
                )
            );
        }
    }
}
