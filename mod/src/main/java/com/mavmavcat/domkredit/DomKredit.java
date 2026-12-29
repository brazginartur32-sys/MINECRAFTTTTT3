package com.mavmavcat.domkredit;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.OreExchange;
import com.mavmavcat.domkredit.bank.UtilityService;
import com.mavmavcat.domkredit.car.CarType;
import com.mavmavcat.domkredit.diia.DiiaService;
import com.mavmavcat.domkredit.entity.SeatEntity;
import com.mavmavcat.domkredit.food.FoodService;
import com.mavmavcat.domkredit.food.SpoilageService;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.house.LanternCleanup;
import com.mavmavcat.domkredit.house.Plumbing;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.market.MarketService;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.net.ActionPayload;
import com.mavmavcat.domkredit.net.FadePayload;
import com.mavmavcat.domkredit.net.MarketPayload;
import com.mavmavcat.domkredit.net.MetroPayload;
import com.mavmavcat.domkredit.net.MetroWalkPayload;
import com.mavmavcat.domkredit.net.PushPayload;
import com.mavmavcat.domkredit.net.RailRoutePayload;
import com.mavmavcat.domkredit.net.RailRunsPayload;
import com.mavmavcat.domkredit.net.RoadNetPayload;
import com.mavmavcat.domkredit.net.StatusPayload;
import com.mavmavcat.domkredit.net.SyncPayload;
import com.mavmavcat.domkredit.power.DtekService;
import com.mavmavcat.domkredit.power.Network;
import com.mavmavcat.domkredit.power.PhonePower;
import com.mavmavcat.domkredit.power.PowerGrid;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.rail.RailBorder;
import com.mavmavcat.domkredit.rail.RailCommands;
import com.mavmavcat.domkredit.rail.RailGoods;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.rail.RailTickets;
import com.mavmavcat.domkredit.rail.Travel;
import com.mavmavcat.domkredit.road.AccessRoads;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.shop.FurnitureService;
import com.mavmavcat.domkredit.taxi.TaxiService;
import com.mavmavcat.domkredit.work.JobService;
import com.mavmavcat.domkredit.work.JobType;
import com.mavmavcat.domkredit.work.SaleService;
import com.mavmavcat.domkredit.work.ScrapService;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DomKredit implements ModInitializer {
    public static final String MOD_ID = "domkredit";
    public static final Logger LOGGER = LoggerFactory.getLogger("domkredit");

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("domkredit", path);
    }

    @Override
    public void onInitialize() {
        ModComponents.init();
        ModItems.init();
        ModBlocks.init();
        ModEntities.init();
        RoadService.init();
        MetroService.init();
        com.mavmavcat.domkredit.grid.GridService.init();
        com.mavmavcat.domkredit.law.PoliceHouse.init();
        com.mavmavcat.domkredit.law.Campus.init();
        com.mavmavcat.domkredit.law.Rada.init();
        RailService.init();
        RailCommands.register();
        com.mavmavcat.domkredit.war.WarCommands.register();
        PayloadTypeRegistry.playS2C().register(SyncPayload.TYPE, SyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(StatusPayload.TYPE, StatusPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MarketPayload.TYPE, MarketPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(FadePayload.TYPE, FadePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RoadNetPayload.TYPE, RoadNetPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MetroPayload.TYPE, MetroPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(com.mavmavcat.domkredit.net.MetroTimePayload.TYPE, com.mavmavcat.domkredit.net.MetroTimePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RailRoutePayload.TYPE, RailRoutePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RailRunsPayload.TYPE, RailRunsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PushPayload.TYPE, PushPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(com.mavmavcat.domkredit.net.SkyPayload.TYPE, com.mavmavcat.domkredit.net.SkyPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(com.mavmavcat.domkredit.net.MenuPayload.TYPE, com.mavmavcat.domkredit.net.MenuPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ActionPayload.TYPE, ActionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(MetroWalkPayload.TYPE, MetroWalkPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
            MetroWalkPayload.TYPE, (payload, context) -> Safe.run("metro_walk", () -> MetroService.walkTo(context.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE, (payload, context) -> {
            try {
                handle(context.player(), payload);
            } catch (RuntimeException e) {
                // Ошибка в действии из телефона не выкидывает игрока с сервера.
                Safe.report("action:" + payload.action(), e);
                BankService.sync(context.player(), false, "Не получилось — попробуйте ещё раз.");
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Safe.run("Leave", () -> com.mavmavcat.domkredit.law.Leave.tick(server));
            Safe.run("BuildCleanup", () -> BuildCleanup.tick(server));
            Safe.run("MobFence", () -> MobFence.tick(server));
            Safe.run("Country", () -> Country.tick(server));
            Safe.run("CityLife", () -> CityLife.tick(server));
            Safe.run("Travel", () -> Travel.tick(server));
            Safe.run("Eldaria", () -> com.mavmavcat.domkredit.rail.Eldaria.tick(server));
            Safe.run("BuildManager", () -> BuildManager.tick(server));
            Safe.run("BankService", () -> BankService.tick(server));
            Safe.run("FoodService", () -> FoodService.tick(server));
            Safe.run("SpoilageService", () -> SpoilageService.tick(server));
            Safe.run("DiiaService", () -> DiiaService.tick(server));
            Safe.run("JobService", () -> JobService.tick(server));
            Safe.run("SaleService", () -> SaleService.tick(server));
            Safe.run("MarketService", () -> MarketService.tick(server));
            Safe.run("FurnitureService", () -> FurnitureService.tick(server));
            Safe.run("LawService", () -> LawService.tick(server));
            Safe.run("Custody", () -> com.mavmavcat.domkredit.law.Custody.tick(server));
            Safe.run("Campus", () -> com.mavmavcat.domkredit.law.Campus.tick(server));
            Safe.run("Rada", () -> com.mavmavcat.domkredit.law.Rada.tick(server));
            Safe.run("PoliceHouse", () -> com.mavmavcat.domkredit.law.PoliceHouse.tick(server));
            Safe.run("UtilityService", () -> UtilityService.tick(server));
            Safe.run("LanternCleanup", () -> LanternCleanup.tick(server));
            Safe.run("TaxiService", () -> TaxiService.tick(server));
            Safe.run("DtekService", () -> DtekService.tick(server));
            Safe.run("PhonePower", () -> PhonePower.tick(server));
            Safe.run("RoadService", () -> RoadService.tick(server));
            Safe.run("MetroService", () -> MetroService.tick(server));
            Safe.run("RailService", () -> RailService.tick(server));
            Safe.run("WarService", () -> com.mavmavcat.domkredit.war.WarService.tick(server));
            Safe.run("GridService", () -> com.mavmavcat.domkredit.grid.GridService.tick(server));
            com.mavmavcat.domkredit.debug.Audit.tick(server);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(BankService::resumeBuilds);
        ServerLifecycleEvents.SERVER_STARTED.register(MarketService::onStart);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> ModChat.reset());
        ServerLifecycleEvents.SERVER_STARTED.register(RoadService::onStart);
        ServerLifecycleEvents.SERVER_STOPPED.register(RoadService::onStop);
        ServerChunkEvents.CHUNK_LOAD.register(RoadService::onChunkLoad);
        ServerLifecycleEvents.SERVER_STARTED.register(MetroService::onStart);
        ServerLifecycleEvents.SERVER_STARTED.register(RailService::onStart);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> RailService.wartime(com.mavmavcat.domkredit.war.WarService.closed(server)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> com.mavmavcat.domkredit.war.WarService.onStop());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RailService.onStop());
        ServerLifecycleEvents.SERVER_STOPPED.register(MetroService::onStop);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> BuildCleanup.reset());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> CityLife.reset());
        UseBlockCallback.EVENT.register(CityLife::onUseBlock);
        ServerChunkEvents.CHUNK_LOAD.register(MetroService::onChunkLoad);
        ServerChunkEvents.CHUNK_LOAD.register(com.mavmavcat.domkredit.grid.GridService::onChunkLoad);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> com.mavmavcat.domkredit.grid.GridService.reset());
        ServerLifecycleEvents.SERVER_STOPPING.register(FoodService::refundAll);
        ServerLifecycleEvents.SERVER_STOPPING.register(TaxiService::refundAll);
        ServerLifecycleEvents.SERVER_STOPPING.register(FurnitureService::deliverAll);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            BuildManager.reset();
            DiiaService.reset();
            LawService.reset();
            com.mavmavcat.domkredit.law.Leave.reset();
            com.mavmavcat.domkredit.law.PoliceHouse.reset();
            PhonePower.reset();
            Network.reset();
            PowerGrid.reset();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            com.mavmavcat.domkredit.law.Custody.onLeave(handler.getPlayer());
            com.mavmavcat.domkredit.law.Leave.forget(handler.getPlayer());
            FoodService.onLeave(handler.getPlayer());
            TaxiService.onLeave(handler.getPlayer());
            MarketService.onLeave(handler.getPlayer());
            FurnitureService.onLeave(handler.getPlayer());
            ModChat.forget(handler.getPlayer());
            PhonePower.onLeave(handler.getPlayer());
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> BankService.onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> com.mavmavcat.domkredit.diia.Fines.onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> com.mavmavcat.domkredit.law.Life.onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> RoadService.onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> MetroService.onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> RailService.join(handler.getPlayer()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> com.mavmavcat.domkredit.war.WarService.join(handler.getPlayer()));
        UseBlockCallback.EVENT.register(LawService::onUseBlock);
        UseBlockCallback.EVENT.register(UtilityService::onUseBlock);
        AttackBlockCallback.EVENT.register(LawService::onAttackBlock);
        PlayerBlockBreakEvents.BEFORE.register(LawService::onBreak);
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> {
            BuildCleanup.breakStart();
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> BuildCleanup.breakEnd());
        PlayerBlockBreakEvents.CANCELED.register((world, player, pos, state, be) -> BuildCleanup.breakEnd());
        ServerEntityEvents.ENTITY_LOAD.register(BuildCleanup::onLoad);
        ServerEntityEvents.ENTITY_LOAD.register(com.mavmavcat.domkredit.law.Breakout::onLoad);
        ServerEntityEvents.ENTITY_LOAD.register(com.mavmavcat.domkredit.road.SignView::onLoad);
        UseItemCallback.EVENT.register(LawService::onUseItem);
        AttackEntityCallback.EVENT.register(LawService::onAttackEntity);
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // кандидат в президенты собирает подписи и у обычных жителей деревень
            boolean sign = player instanceof ServerPlayer sp && hand == net.minecraft.world.InteractionHand.MAIN_HAND && !sp.isSpectator()
                && entity instanceof net.minecraft.world.entity.npc.villager.Villager && com.mavmavcat.domkredit.law.President.meet(sp, entity);
            return sign ? net.minecraft.world.InteractionResult.SUCCESS : net.minecraft.world.InteractionResult.PASS;
        });
        ServerPlayerEvents.AFTER_RESPAWN.register(LawService::onRespawn);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(LawService::allowHurt);
        UseBlockCallback.EVENT.register(SeatEntity::onUse);
        UseBlockCallback.EVENT.register(MetroService::onUseBlock);
        UseBlockCallback.EVENT.register(RailService::onUseBlock);
        UseBlockCallback.EVENT.register(Plumbing::onUse);
        ServerEntityEvents.ENTITY_UNLOAD.register(com.mavmavcat.domkredit.law.LostFound::onUnload);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer dead) {
                com.mavmavcat.domkredit.law.LostFound.onDeath(dead);
            }

            if (source.getEntity() instanceof ServerPlayer killer) {
                JobService.onKill(killer, entity);
                com.mavmavcat.domkredit.rail.Eldaria.onKill(killer, entity);
                com.mavmavcat.domkredit.law.Order.killed(killer, entity);
            }
        });
        EntitySleepEvents.ALLOW_SLEEPING.register((player, pos) -> {
            if (player instanceof ServerPlayer p) {
                String why = com.mavmavcat.domkredit.rail.Hotel.bed(p, pos);
                if (why != null) {
                    p.displayClientMessage(net.minecraft.network.chat.Component.literal(why), true);
                    return net.minecraft.world.entity.player.Player.BedSleepingProblem.OTHER_PROBLEM;
                }
            }

            return null;
        });
        EntitySleepEvents.START_SLEEPING.register((entity, pos) -> {
            if (entity instanceof ServerPlayer p) {
                DiiaService.onSleep(p, pos);
                com.mavmavcat.domkredit.war.WarService.onSleep(p);
            }
        });
        // во время тревоги можно лежать и дремать, но утро не наступит, пока не прозвучит отбой
        EntitySleepEvents.ALLOW_RESETTING_TIME.register(player -> !(player instanceof ServerPlayer p) || !com.mavmavcat.domkredit.war.WarService.awake(p));
        EntitySleepEvents.STOP_SLEEPING.register((entity, pos) -> {
            if (entity instanceof ServerPlayer p) {
                com.mavmavcat.domkredit.rail.Hotel.woke(p, pos);
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> com.mavmavcat.domkredit.mobile.CityStatus.reset());
        ServerTickEvents.END_SERVER_TICK.register(server -> Safe.run("CityStatus", () -> com.mavmavcat.domkredit.mobile.CityStatus.tick(server)));
        com.mavmavcat.domkredit.mobile.MobileConfig mc = com.mavmavcat.domkredit.mobile.MobileConfig.get();
        LOGGER.info("Дом в кредит: банк открыт! Android: {}, мобильный режим: {}", com.mavmavcat.domkredit.mobile.Platform.isAndroid(), mc.perfActive());
    }

    private static void handle(ServerPlayer p, ActionPayload a) {
        String action = a.action();
        com.mavmavcat.domkredit.bank.Wallet.as(p);
        if (action.startsWith("mkt")) {
            MarketService.handle(p, action, a.a(), a.b(), a.c(), a.d(), a.flag());
        } else if (action.equals("bath")) {
            SeatEntity.sitInBath(p, new BlockPos(a.a(), a.b(), a.c()));
        } else if (action.equals("menu")) {
            com.mavmavcat.domkredit.entity.Menu.act(p, a.a(), a.b(), a.c());
        } else if (action.equals("ph_screen")) {
            PhonePower.setScreen(p, a.flag());
        } else if (action.equals("ph_gps")) {
            PhonePower.setGps(p, a.flag());
        } else if (action.equals("net_map")) {
            PhonePower.wantMap(p);
        } else {
            String toast;
            if (action.startsWith("food:")) {
                toast = FoodService.place(p, action.substring(5), a.flag());
            } else if (action.startsWith("furn_cart:")) {
                toast = FurnitureService.checkout(p, action.substring(10), a.a(), a.b());
            } else {
                toast = switch (action) {
                    case "buy" -> BankService.buy(p, HouseType.byIndex(a.a()), a.flag(), a.b(), a.c(), a.d());
                    case "car" -> BankService.buyCar(p, CarType.byIndex(a.a()), a.b(), a.c());
                    case "cash" -> BankService.cash(p, a.a(), a.b(), a.c(), a.d());
                    case "goods" -> BankService.goods(p, a.a(), a.b(), a.c());
                    case "pay" -> BankService.pay(p, a.a(), false);
                    case "payoff" -> BankService.pay(p, a.a(), true);
                    case "deed" -> BankService.reissueDeed(p, a.a());
                    case "tow" -> BankService.towCar(p, a.a());
                    case "repair" -> BankService.requestRepair(p, a.a());
                    case "diia_apply" -> DiiaService.apply(p);
                    case "diia_fee" -> DiiaService.payFee(p, a.a());
                    case "diia_docs" -> DiiaService.submitCopies(p, a.a());
                    case "diia_cert" -> DiiaService.payExtraCert(p, a.a());
                    case "diia_reinspect" -> DiiaService.reinspect(p, a.a());
                    case "diia_certificate" -> DiiaService.takeCertificate(p, a.a());
                    case "diia_fines" -> DiiaService.payFines(p);
                    case "diia_appeal" -> com.mavmavcat.domkredit.diia.Fines.appeal(p, a.a());
                    case "util_pay" -> UtilityService.pay(p, a.a());
                    case "util_pause" -> UtilityService.pause(p, a.a());
                    case "job_take" -> JobService.take(p, JobType.byIndex(a.a()));
                    case "job_hand" -> JobService.handIn(p, JobType.byIndex(a.a()));
                    case "job_quit" -> JobService.quit(p, JobType.byIndex(a.a()));
                    case "scrap" -> ScrapService.sell(p, a.a());
                    case "sale_appraise" -> SaleService.callAppraiser(p, a.a());
                    case "sale_list" -> SaleService.list(p, a.a());
                    case "sale_unlist" -> SaleService.unlist(p, a.a());
                    case "sale_accept" -> SaleService.accept(p, a.a());
                    case "sale_decline" -> SaleService.decline(p, a.a());
                    case "sale_bank" -> SaleService.sellToBank(p, a.a());
                    case "furn_buy" -> FurnitureService.buy(p, a.a(), a.b(), a.c() & 0xFF, a.c() >> 8, a.d());
                    case "war" -> com.mavmavcat.domkredit.war.WarService.act(p, a.a(), a.b());
                    case "taxi_order" -> TaxiService.order(p, a.flag());
                    case "taxi_cancel" -> TaxiService.cancel(p);
                    case "taxi_go" -> TaxiService.go(p, a.a());
                    case "rail_buy" -> RailTickets.buy(p, a.a());
                    case "rail_vendor" -> RailGoods.buy(p, a.a());
                    case "rail_taler_sell" -> com.mavmavcat.domkredit.rail.Country.sellAtStation(p);
                    case "city_exchange" -> CityLife.exchange(p, a.a(), a.flag());
                    case "city_buy" -> CityLife.marketBuy(p, a.a(), a.b());
                    case "city_service" -> CityLife.service(p, a.a());
                    case "city_clerk" -> CityLife.clerk(p, a.a(), a.b());
                    case "city_taxi" -> CityLife.taxi(p, a.a());
                    case "eld_open" -> {
                        BankService.sync(p, true, null, "ELDARIA");
                        yield null;
                    }
                    case "eld" -> switch (a.a()) {
                        case 1 -> com.mavmavcat.domkredit.rail.Eldaria.sign(p, a.b());
                        case 2 -> com.mavmavcat.domkredit.rail.Eldaria.startShift(p);
                        case 3 -> com.mavmavcat.domkredit.rail.Eldaria.abandonShift(p);
                        case 4 -> com.mavmavcat.domkredit.rail.Eldaria.quit(p);
                        case 5 -> com.mavmavcat.domkredit.rail.Eldaria.applyResident(p);
                        case 6 -> com.mavmavcat.domkredit.rail.Eldaria.applyCitizen(p);
                        case 7 -> com.mavmavcat.domkredit.rail.Eldaria.examStart(p);
                        case 8 -> com.mavmavcat.domkredit.rail.Eldaria.examAnswer(p, a.b());
                        case 9 -> com.mavmavcat.domkredit.rail.Eldaria.oath(p);
                        case 10 -> com.mavmavcat.domkredit.rail.Eldaria.decide(p, a.flag());
                        case 11 -> com.mavmavcat.domkredit.rail.Eldaria.reissue(p);
                        default -> null;
                    };
                    case "travel_passport" -> Travel.applyPassport(p);
                    case "travel_visa" -> Travel.applyVisa(p, a.a());
                    case "travel_job" -> Travel.applyJob(p, a.a());
                    case "border_show" -> RailBorder.show(p);
                    case "border_declare" -> RailBorder.declare(p, a.flag());
                    case "msg_act" -> Messenger.act(p, a.a(), a.b(), a.c());
                    case "diia_road" -> AccessRoads.apply(p, a.a());
                    case "wallet" -> com.mavmavcat.domkredit.bank.Wallet.act(p, a.a(), a.b(), a.c());
                    case "ore_swap" -> OreExchange.swap(p, a.a(), a.b(), a.c());
                    case "ph_air" -> PhonePower.toggle(p, 1);
                    case "ph_eco" -> PhonePower.toggle(p, 2);
                    case "dock_take" -> PhonePower.takeDocked(p);
                    default -> null;
                };
            }

            BankService.sync(p, false, toast);
        }
    }
}
