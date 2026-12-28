package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.car.CarType;
import com.mavmavcat.domkredit.entity.SeatEntity;
import com.mavmavcat.domkredit.food.Spoilage;
import com.mavmavcat.domkredit.net.ActionPayload;
import com.mavmavcat.domkredit.net.FadePayload;
import com.mavmavcat.domkredit.net.MarketPayload;
import com.mavmavcat.domkredit.net.RoadNetPayload;
import com.mavmavcat.domkredit.net.StatusPayload;
import com.mavmavcat.domkredit.net.SyncPayload;
import com.mavmavcat.domkredit.rail.CityNpcEntity;
import com.mavmavcat.domkredit.rail.RailNpcEntity;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

@Environment(EnvType.CLIENT)
public class DomKreditClient implements ClientModInitializer {
    public static final ModelLayerLocation COURIER_LAYER = new ModelLayerLocation(DomKredit.id("courier"), "main");

    private static LayerDefinition courierLayer() {
        MeshDefinition mesh = VillagerModel.createBodyModel();
        mesh.getRoot().getChild("head").getChild("hat").clearChild("hat_rim");
        mesh.getRoot()
            .getChild("body")
            .addOrReplaceChild("backpack", CubeListBuilder.create().texOffs(30, 47).addBox(-4.0F, 1.0F, 3.0F, 8.0F, 8.0F, 4.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static boolean ctrlDown() {
        Minecraft mc = Minecraft.getInstance();
        return mc.options.keySprint.isDown() || InputConstants.isKeyDown(mc.getWindow(), 341) || InputConstants.isKeyDown(mc.getWindow(), 345);
    }

    @Override
    public void onInitializeClient() {
        EntityModelLayerRegistry.registerModelLayer(COURIER_LAYER, DomKreditClient::courierLayer);
        EntityModelLayerRegistry.registerModelLayer(CarRenderer.layer(CarType.MINI), CarModels::mini);
        EntityModelLayerRegistry.registerModelLayer(CarRenderer.layer(CarType.SEDAN), CarModels::sedan);
        EntityModelLayerRegistry.registerModelLayer(CarRenderer.layer(CarType.SUV), CarModels::suv);
        EntityModelLayerRegistry.registerModelLayer(CarRenderer.layer(CarType.SPORT), CarModels::sport);
        EntityModelLayerRegistry.registerModelLayer(TaxiRenderer.LAYER, CarModels::taxi);
        EntityModelLayerRegistry.registerModelLayer(PersonModel.LAYER, PersonModel::layer);
        EntityModelLayerRegistry.registerModelLayer(PatrolCarRenderer.LAYER, CarModels::police);
        EntityRenderers.register(ModEntities.PATROL_CAR, PatrolCarRenderer::new);
        EntityRenderers.register(ModEntities.ESCORT, NoopRenderer::new);
        CustodyClient.init();
        EntityRenderers.register(ModEntities.TAXI, TaxiRenderer::new);
        EntityRenderers.register(ModEntities.COLLECTOR, ctx -> new NpcRenderer<>(ctx, ModelLayers.VILLAGER, DomKredit.id("textures/entity/collector.png")));
        EntityRenderers.register(ModEntities.COURIER, ctx -> new NpcRenderer<>(ctx, COURIER_LAYER, DomKredit.id("textures/entity/courier.png")));
        EntityRenderers.register(ModEntities.INSPECTOR, ctx -> new NpcRenderer<>(ctx, ModelLayers.VILLAGER, DomKredit.id("textures/entity/inspector.png")));
        EntityRenderers.register(ModEntities.APPRAISER, ctx -> new NpcRenderer<>(ctx, ModelLayers.VILLAGER, DomKredit.id("textures/entity/appraiser.png")));
        EntityRenderers.register(ModEntities.MOVER, ctx -> new NpcRenderer<>(ctx, COURIER_LAYER, DomKredit.id("textures/entity/mover.png")));
        EntityRenderers.register(ModEntities.RESIDENT, ctx -> new NpcRenderer<>(ctx, ModelLayers.VILLAGER, DomKredit.id("textures/entity/resident.png")));
        EntityRenderers.register(ModEntities.POLICE, ctx -> new PersonRenderer<>(ctx, "police"));
        EntityRenderers.register(ModEntities.OFFICER, ctx -> new PersonRenderer<>(ctx, null));
        EntityRenderers.register(ModEntities.SUSPECT, ctx -> new PersonRenderer<>(ctx, "suspect"));
        EntityRenderers.register(ModEntities.GUARD, ctx -> new PersonRenderer<>(ctx, "guard"));
        EntityRenderers.register(ModEntities.SEAT, NoopRenderer::new);
        EntityRenderers.register(ModEntities.METRO_CAR, MetroCarRenderer::new);
        EntityRenderers.register(ModEntities.METRO_STAND, NoopRenderer::new);
        MetroClient.init();
        EntityRenderers.register(ModEntities.RAIL_CAR, RailCarRenderer::new);
        EntityRenderers.register(ModEntities.RAIL_STAND, NoopRenderer::new);
        EntityRenderers.register(ModEntities.RAIL_INSPECTOR, ctx -> new NpcRenderer<>(ctx, ModelLayers.VILLAGER, DomKredit.id("textures/entity/inspector.png")));
        EntityRenderers.register(ModEntities.RAIL_VENDOR, ctx -> new NpcRenderer<>(ctx, ModelLayers.VILLAGER, DomKredit.id("textures/entity/resident.png")));
        RailNpcEntity.clientOpen = e -> Minecraft.getInstance().setScreen(new RailVendorScreen());
        EntityRenderers.register(ModEntities.CITY_NPC, CityNpcRenderer::new);
        EntityRenderers.register(ModEntities.RAIL_BORDER, ctx -> new NpcRenderer<>(ctx, ModelLayers.VILLAGER, DomKredit.id("textures/entity/city_11.png")));
        EntityRenderers.register(ModEntities.RAIL_CUSTOMS, ctx -> new NpcRenderer<>(ctx, ModelLayers.VILLAGER, DomKredit.id("textures/entity/city_12.png")));
        CityNpcEntity.clientOpen = e -> Minecraft.getInstance().setScreen(new CityScreen(e));
        RailClient.init();
        BlockEntityRenderers.register(ModBlocks.ROUTER_BE, RouterCableRenderer::new);
        BlockEntityRenderers.register(ModBlocks.PYLON_BE, PylonRenderer::new);
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                Spoilage.tooltip(stack, mc.level.getDayTime(), lines);
            }

            PowerTooltips.add(stack, lines);
        });
        ClientPlayNetworking.registerGlobalReceiver(StatusPayload.TYPE, (payload, context) -> {
            ClientState.acceptStatus(payload.json());
            if (ClientState.statusFlag("close") && context.client().screen instanceof PhoneScreen) {
                context.client().setScreen(null);
            }

            if (ClientState.phoneDead() && Gps.active()) {
                Gps.stop();
            }
        });

        for (CarType t : CarType.values()) {
            EntityRenderers.register(ModEntities.car(t), ctx -> new CarRenderer(ctx, t));
        }

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientState.reset();
            ClientRoads.reset();
            Gps.stop();
        });
        ClientPlayNetworking.registerGlobalReceiver(RoadNetPayload.TYPE, (payload, context) -> ClientRoads.accept(payload.data()));
        HudElementRegistry.addLast(DomKredit.id("gps"), Gps::render);
        SkyClient.init();
        ClientTickEvents.END_CLIENT_TICK.register(Gps::tick);
        ClientPlayNetworking.registerGlobalReceiver(MarketPayload.TYPE, (payload, context) -> ClientState.acceptMarket(payload.json()));
        ClientPlayNetworking.registerGlobalReceiver(SyncPayload.TYPE, (payload, context) -> {
            ClientState.accept(payload.json());
            if (payload.open() && !(context.client().screen instanceof PhoneScreen)) {
                context.client().setScreen(new PhoneScreen());
            }

            if (ClientState.data.has("page") && context.client().screen instanceof PhoneScreen phone) {
                phone.openPage(ClientState.data.get("page").getAsString());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(FadePayload.TYPE, (payload, context) -> {
            if (payload.mode() == FadePayload.SHAKE) {
                SkyClient.jolt(payload.text());
                return;
            }

            if (payload.mode() >= FadePayload.DRESS) {
                CustodyClient.dress(payload.mode() == FadePayload.DRESS ? 1 : payload.mode() == FadePayload.UNIFORM ? 2 : 0, payload.text());
                return;
            }

            if (payload.mode() == 1) {
                context.client().setScreen(new FadeScreen(payload.text()));
            } else if (context.client().screen instanceof FadeScreen fade) {
                fade.fadeIn();
            }
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() && hand == InteractionHand.MAIN_HAND && ctrlDown()) {
                BlockPos pos = hit.getBlockPos();
                if (!SeatEntity.isBath(level.getBlockState(pos))) {
                    return InteractionResult.PASS;
                }

                ClientPlayNetworking.send(new ActionPayload("bath", pos.getX(), pos.getY(), pos.getZ(), 0, false));
                return InteractionResult.FAIL;
            } else {
                return InteractionResult.PASS;
            }
        });
    }
}
