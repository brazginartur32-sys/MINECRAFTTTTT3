package com.mavmavcat.domkredit.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.OreExchange;
import com.mavmavcat.domkredit.bank.Seizure;
import com.mavmavcat.domkredit.bank.ShopCatalog;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.car.CarType;
import com.mavmavcat.domkredit.food.FoodService;
import com.mavmavcat.domkredit.food.Spoilage;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.market.Coin;
import com.mavmavcat.domkredit.market.MarketService;
import com.mavmavcat.domkredit.metro.MetroClock;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.power.Battery;
import com.mavmavcat.domkredit.rail.RailConfig;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoute;
import com.mavmavcat.domkredit.rail.RailRun;
import com.mavmavcat.domkredit.rail.RailTickets;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.shop.FurnitureShop;
import com.mavmavcat.domkredit.work.JobType;
import com.mavmavcat.domkredit.work.ScrapService;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import com.mavmavcat.domkredit.law.Code;
import com.mavmavcat.domkredit.mobile.MobileConfig;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@Environment(EnvType.CLIENT)
public class PhoneScreen extends Screen {
    private static final int PW = 176;
    private static final int PH = 292;
    private static final int SX = 8;
    private static final int SY = 10;
    private static final int SW = 160;
    private static final int SH = 272;
    private static final int STATUS_H = 13;
    private static final int HEADER_H = 24;
    private static final int HOME_BAR_H = 10;
    private static final int CW = 136;
    private static final int GREEN = -13730510;
    private static final int GOLD = -4684277;
    private static final int BLUE = -15374912;
    private static final int RED = -2937041;
    private static final int ORANGE = -1542626;
    private static final int PURPLE = -8708190;
    private static final int CAR_RED = -3790808;
    private static final int DARK = -14671580;
    private static final int GRAY = -10525848;
    private static final int LIGHT = -920588;
    private static final int WHITE = -1;
    private static final int BROWN = -9614271;
    private static final int SCRAP_GREEN = -11171025;
    private static final int SALE_TEAL = -16742021;
    private static final int FURN = -13022805;
    private static final int FURN_LIGHT = -1512714;
    private static final int UTIL_AMBER = -1086464;
    private static final int POLICE_NAVY = -14931110;
    private static final int TAXI_YELLOW = -540134;
    private static final int TAXI_DARK = -13948114;
    private static final int DTEK_NAVY = -15457987;
    private static final int DTEK_YELLOW = -15616;
    private static final int NAV_BLUE = -14716965;
    private static final int NET_TEAL = -16743537;
    private static final int METRO_RED = -3790808;
    private static final int RAIL_GREEN = -13730510;
    private static final int MSG_BLUE = -12746794;
    private int msgChannel = -1;
    private int msgViewed = -1;
    private static final Map<Integer, Long> MSG_SEEN = new HashMap<>();
    private static final int[] PERIODS = new int[]{4, 5, 6, 7};

    private PhoneScreen.Page page = PhoneScreen.Page.HOME;
    private final Deque<PhoneScreen.Page> history = new ArrayDeque<>();
    private int detailType;
    private int carIndex;
    private int goodIndex;
    private boolean furnished = true;
    private boolean credit;
    private int termIdx = 1;
    private int period = 5;
    private int packageCar = -1;
    /** Сумма для банкомата и талеров на странице «Карта и обмен». */
    private int cashOut = 100;
    private int talerQty = 50;
    private int cashAmount;
    private boolean foodPrepaid = true;
    private final int[] foodQty = ClientState.foodCart(FoodService.menu().size());
    private int foodCat;
    private int diiaTab;
    private int mktCoin;
    private int mktTf;
    private int mktQuote = Coin.KREDO;
    private boolean mktFutures;
    private boolean mktLong = true;
    private int mktLev = 2;
    private int mktAmount = 1;
    private int walletAmt;
    private boolean mktLine = true;
    private int mktTp;
    private int mktSl;
    private int newsFilter;
    private int marketTicks;
    private int furnCat;
    private int furnProduct;
    private int furnVariant;
    private int furnQty = 1;
    private int furnTicks;
    private float scroll;
    private float homeScroll;
    private int contentHeight;
    private float scale = 1.0F;
    private int ox;
    private int oy;
    private double mouseX;
    private double mouseY;
    private final Map<CarType, CarEntity> previewCars = new EnumMap<>(CarType.class);
    private final List<PhoneScreen.Hit> hits = new ArrayList<>();
    // Сенсорное управление: нажатие срабатывает при отпускании пальца, сдвиг — прокрутка или свайп «назад».
    private boolean touchPending;
    private boolean touchDragging;
    private boolean touchSwiping;
    private boolean tapReplay;
    private MouseButtonEvent touchPress;
    private boolean touchDouble;
    private double touchAccX;
    private double touchAccY;
    private float touchVelocity;
    private long touchLastMove;
    private long lastFrameMs;
    private int frameNo;
    private int touchLastMoveFrame;
    private final List<PhoneScreen.SideButton> sideButtons = new ArrayList<>();
    /** Зона графика биржи: там палец водят вбок, чтобы смотреть цену, — это не свайп «назад». */
    private int[] noSwipe;
    private int clipTop = 0;
    private int clipBottom = 292;
    private boolean screenReported;
    private long loadingUntil;
    private boolean taxiPrepaid = true;
    private long speedAt;
    private double speedDown;
    private double speedUp;
    private int speedPing;
    private int speedLevel;
    private int swapTo = 3;
    private int swapAmount = 20;
    private static final int[] BANK_ORES = new int[]{4, 0, 1, 2, 3};
    private static final String[] TAXI_DEST = new String[]{"В горы", "На природу", "Домой", "В деревню"};
    private static final String[] TAXI_DEST_SUB = new String[]{"небольшая гора, вид сверху", "нечастый лес с полянками", "к вашему дому", "ближайшая деревня"};
    private String navSel;
    private String navName = "";
    private Runnable navGo;
    private static final String[] FURN_CAT_ICON = new String[]{
        "light_fridge", "gray_sofa", "oak_drawer", "white_bath", "light_ceiling_light", "oak_hedge", "domkredit:powerbank"
    };
    private static final int M_BG = -15724268;
    private static final int M_CARD = -14934492;
    private static final int M_LINE = -14013131;
    private static final int M_TEXT = -1381137;
    private static final int M_GRAY = -7630952;
    private static final int M_UP = -14634388;
    private static final int M_DOWN = -1096374;
    private static final int M_YELLOW = -547328;
    private final MarketChart chart = new MarketChart();
    private String lastMarketKey = "";
    private static final String[] ICON_SIGNAL = new String[]{
        "..........", "........WW", "........WW", "......WWWW", "......WWWW", "....WWWWWW", "....WWWWWW", "..WWWWWWWW", "..WWWWWWWW", "WWWWWWWWWW"
    };
    private static final String[] ICON_WIFI = new String[]{"..WWWWW..", ".W.....W.", "W..WWW..W", "..W...W..", "....W....", "...WWW...", "....W...."};
    private static final String[] ICON_WIFI_MID = new String[]{".........", ".........", "...WWW...", "..W...W..", "....W....", "...WWW...", "....W...."};
    private static final String[] ICON_HOUSE = new String[]{
        "....WW....", "...WWWW...", "..WWWWWW..", ".WWWWWWWW.", "WWWWWWWWWW", ".WWWWWWWW.", ".WDDWWDDW.", ".WDDWWDDW.", ".WWWWDDWW.", ".WWWWDDWW."
    };
    private static final String[] ICON_BANK = new String[]{
        "....WW....", "..WWWWWW..", "WWWWWWWWWW", "..........", ".WW.WW.WW.", ".WW.WW.WW.", ".WW.WW.WW.", ".WW.WW.WW.", "..........", "WWWWWWWWWW"
    };
    private static final String[] ICON_KEY = new String[]{
        "...WWWW...", "..WW..WW..", "..W....W..", "..WW..WW..", "...WWWW...", "....WW....", "....WWW...", "....WW....", "....WWW...", "....WW...."
    };
    private static final String[] ICON_PIGEON = new String[]{
        "..........", "...WW.....", "..WWWW....", "..W.WWW...", "WWWWWWWW..", "...WWWWWW.", "...WWWWWWW", "....WWWWW.", ".....W.W..", ".....W.W.."
    };
    private static final String[] ICON_TRAIN = new String[]{
        "..WWWWWW..", ".W......W.", ".W.WW.WW.W", ".W.WW.WW.W", ".W......W.", ".WWWWWWWW.", ".W.W..W.W.", ".WWWWWWWW.", "..W....W..", ".W......W."
    };
    private static final String[] ICON_METRO = new String[]{
        "..........", "WW......WW", "WWW....WWW", "WWWW..WWWW", "WW.WWWW.WW", "WW..WW..WW", "WW......WW", "WW......WW", "WW......WW", ".........."
    };
    private static final String[] ICON_NAV = new String[]{
        "..........", "........WW", "......WWW.", "....WWWWW.", "..WWWWWWW.", "WWWWWWWW..", "....WWWW..", "....WWW...", "....WW....", "....W....."
    };
    private static final String[] ICON_WAVE = new String[]{
        "..........", "..........", "..WW...WW.", ".WWWW.WWWW", "WW..WWW..W", "..........", "..WW...WW.", ".WWWW.WWWW", "WW..WWW..W", ".........."
    };
    private static final String[] ICON_PICK = new String[]{
        "..WWWWWW..", ".WW....WW.", "WW..WW..WW", "W...WW...W", "....WW....", "....WW....", "....WW....", "....WW....", "....WW....", "....WW...."
    };
    private static final String[] ICON_CITY = new String[]{
        "......WW..", "......WW..", "..WW..WW..", "..WW..WWWW", "W.WW..WWWW", "WWWWW.WWWW", "WWWWWWWWWW", "WDWDWWDWDW", "WWWWWWWWWW", "WWWWWWWWWW"
    };
    private static final String[] ICON_TENT = new String[]{
        "....WW....", "....WW....", "...WWWW...", "...WWWW...", "..WWDDWW..", "..WWDDWW..", ".WWWDDWWW.", ".WWDDDDWW.", "WWWDDDDWWW", ".........."
    };
    private static final String[] ICON_TAXI = new String[]{
        "...WWWW...", "...DWDW...", "..WWWWWW..", ".WDDDDDDW.", "WWWWWWWWWW", "WDWDWDWDWD", "WWWWWWWWWW", "WDWWWWWWDW", ".WW....WW.", ".WW....WW."
    };
    private static final String[] ICON_BOLT = new String[]{
        ".....WWW..", "....WWW...", "...WWW....", "..WWW.....", ".WWWWWWW..", ".....WWW..", "....WWW...", "...WWW....", "..WW......", ".W........"
    };
    private static final String[] ICON_MOUNTAIN = new String[]{
        "..........", "....W.....", "...WWW....", "...WDWW...", "..WWWWWW..", "..WWWWWWW.", ".WWWWWWWWW", ".WWWWWWWWW", "WWWWWWWWWW", ".........."
    };
    private static final String[] ICON_TREE = new String[]{
        "....WW....", "...WWWW...", "..WWWWWW..", "...WWWW...", "..WWWWWW..", ".WWWWWWWW.", "..WWWWWW..", "....DD....", "....DD....", "...DDDD..."
    };
    private static final String[] ICON_VILLAGE = new String[]{
        "..........", "..W.......", ".WWW...W..", "WWWWW.WWW.", ".WDW.WWWWW", ".WDW..WDW.", ".WWW..WDW.", "......WWW.", "WWWWWWWWWW", ".........."
    };
    private static final String[] ICON_CAR = new String[]{
        "..........", "...WWWW...", "..WDDDDW..", ".WDDDDDDW.", "WWWWWWWWWW", "WWWWWWWWWW", "WDWWWWWWDW", "WWWWWWWWWW", ".WW....WW.", ".WW....WW."
    };
    private static final String[] ICON_FOOD = new String[]{
        "..........", "..WWWWWW..", ".WWDWWDWW.", "WWWWWWWWWW", "DDDDDDDDDD", "WWWWWWWWWW", "DDDDDDDDDD", "WWWWWWWWWW", ".WWWWWWWW.", ".........."
    };
    private static final String[] ICON_BAG = new String[]{
        "...WWWW...", "..W....W..", "..W....W..", "WWWWWWWWWW", "WWWWWWWWWW", "WWWDWWDWWW", "WWWWWWWWWW", "WWWWWWWWWW", "WWWWWWWWWW", ".WWWWWWWW."
    };
    private static final String[] ICON_WORK = new String[]{
        "...WWWW...", "...W..W...", "WWWWWWWWWW", "WWWWWWWWWW", "WWWWWWWWWW", "DDDDWWDDDD", "WWWWWWWWWW", "WWWWWWWWWW", "WWWWWWWWWW", ".........."
    };
    private static final String[] ICON_SCRAP = new String[]{
        ".WWWWWWW..", "W.......W.", "..........", ".W.WWW.WW.", "WWWWWWWWWW", "WDDWWDDWDW", "WWWWWWWWWW", ".WDWWWDWW.", ".WWWWWWWW.", ".........."
    };
    private static final String[] ICON_SALE = new String[]{
        "....WW....", "..WWWWWW..", "WWWWWWWWWW", ".WWWWWWWW.", ".WDDWWWWW.", ".WDDWW.WW.", ".WWWWW.WW.", "......W...", ".....WWW..", "......W..."
    };
    private static final String[] ICON_CHART = new String[]{
        "........W.", ".......WW.", "..W...W...", ".WWW.W....", ".WWWWW....", "W.WW......", "..........", ".W.W.W.WW.", ".W.W.W.WW.", "WWWWWWWWWW"
    };
    private static final String[] ICON_BULB = new String[]{
        "...WWWW...", "..WWWWWW..", ".WWWDDWWW.", ".WWDWWDWW.", ".WWWDDWWW.", "..WWWWWW..", "...WWWW...", "...DDDD...", "...WWWW...", "....DD...."
    };
    private static final String[] ICON_BADGE = new String[]{
        "....WW....", "..WWWWWW..", ".WWWWWWWW.", ".WWWDDWWW.", ".WWDDDDWW.", ".WWWDDWWW.", "..WWWWWW..", "..WWWWWW..", "...WWWW...", "....WW...."
    };
    private static final String[] ICON_SIREN = new String[]{
        "....WW....", "W...WW...W", ".W......W.", "...WWWW...", "..WWWWWW..", "..WDDWWW..", "..WDWWWW..", "..WWWWWW..", ".WWWWWWWW.", ".WWWWWWWW."
    };
    private static final String[] ICON_CROWN = new String[]{
        "..........", "W...WW...W", "WW..WW..WW", "WWW.WW.WWW", "WWWWWWWWWW", "WWDWWWWDWW", "WWWWWWWWWW", "..........", "WWWWWWWWWW", ".........."
    };
    private static final String[] ICON_SOFA = new String[]{
        "..........", "..WWWWWW..", "..WWWWWW..", "WWWWWWWWWW", "WWDDDDDDWW", "WWWWWWWWWW", "WWWWWWWWWW", ".W......W.", ".W......W.", ".........."
    };
    private static final String[] ICON_HELP = new String[]{
        "...WWWW...", "..WW..WW..", "......WW..", ".....WW...", "....WW....", "....WW....", "..........", "....WW....", "....WW....", ".........."
    };

    public PhoneScreen() {
        super(Component.literal("Телефон"));
    }

    @Override
    protected void init() {
        this.scale = Math.min(1.35F, (this.height - 12) / 292.0F);
        this.ox = (int)((this.width - 176.0F * this.scale) / 2.0F);
        this.oy = (int)((this.height - 292.0F * this.scale) / 2.0F);
        if (!this.screenReported && this.minecraft != null && this.minecraft.getConnection() != null) {
            this.screenReported = true;
            ClientState.send("ph_screen", 0, 0, 0, true);
        }
    }

    @Override
    public void removed() {
        super.removed();
        if (this.screenReported && this.minecraft != null && this.minecraft.getConnection() != null) {
            this.screenReported = false;

            try {
                ClientState.send("ph_screen", 0, 0, 0, false);
            } catch (RuntimeException var2) {
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void debugShow(String name, int detail, boolean withCredit) {
        this.page = PhoneScreen.Page.valueOf(name);
        this.detailType = detail;
        this.carIndex = detail;
        this.goodIndex = detail;
        this.diiaTab = detail;
        this.mktCoin = detail;
        this.furnCat = detail;
        this.furnProduct = detail;
        this.foodCat = detail;
        this.mktFutures = withCredit;
        this.credit = withCredit;
        this.scroll = 0.0F;
    }

    public void debugMsg(int channel) {
        this.page = PhoneScreen.Page.MSG;
        this.msgChannel = channel;
        this.scroll = 0.0F;
    }

    public void debugMarket(int tf, boolean line, int filter) {
        this.mktTf = tf;
        this.mktLine = line;
        this.newsFilter = filter;
    }

    public void debugFurnItem(int product, int variant, int qty) {
        this.furnProduct = product;
        this.furnVariant = variant;
        this.furnQty = qty;
        this.resetPayment();
        this.open(PhoneScreen.Page.FURN_ITEM);
    }

    public void debugFood(int dish, int qty) {
        this.foodQty[dish] = qty;
    }

    public static void debugChartTrace(boolean on) {
        MarketChart.trace(on);
    }

    public static String debugChartStats() {
        return MarketChart.traceStats();
    }

    public void debugOpen(String name) {
        this.openPage(name);
    }

    public boolean debugLoading() {
        return System.currentTimeMillis() < this.loadingUntil;
    }

    public void debugScroll(float value) {
        this.scroll = value;
    }

    private double localX(double mx) {
        return (mx - this.ox) / this.scale;
    }

    private double localY(double my) {
        return (my - this.oy) / this.scale;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && !this.tapReplay && MobileConfig.get().touchScroll) {
            this.touchPending = true;
            this.touchDragging = false;
            this.touchSwiping = false;
            this.touchAccX = 0.0;
            this.touchAccY = 0.0;
            this.touchVelocity = 0.0F;
            this.touchPress = event;
            this.touchDouble = doubleClick;
            this.touchLastMove = Util.getMillis();
            return true;
        }

        return this.clickAt(event, doubleClick);
    }

    private boolean clickAt(MouseButtonEvent event, boolean doubleClick) {
        for (PhoneScreen.SideButton b : this.sideButtons) {
            if (b.contains(event.x(), event.y())) {
                if (b.action != null) {
                    this.clickSound();
                    b.action.run();
                }

                return true;
            }
        }

        double lx = this.localX(event.x());
        double ly = this.localY(event.y());

        for (int i = this.hits.size() - 1; i >= 0; i--) {
            PhoneScreen.Hit h = this.hits.get(i);
            if (h.contains(lx, ly)) {
                this.clickSound();
                h.action.run();
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    private void clickSound() {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.35F));
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (!this.touchPending || event.button() != 0) {
            return super.mouseDragged(event, dragX, dragY);
        }

        MobileConfig c = MobileConfig.get();
        float s = this.scale > 0.0F ? this.scale : 1.0F;
        long now = Util.getMillis();
        if (this.touchDragging) {
            float delta = (float)(-dragY / s);
            this.scrollBy(delta);
            long dt = Math.max(1L, now - this.touchLastMove);
            this.touchVelocity = this.touchVelocity * 0.5F + delta / dt * 0.5F;
            this.touchLastMove = now;
            this.touchLastMoveFrame = this.frameNo;
            return true;
        }

        this.touchAccX += dragX;
        this.touchAccY += dragY;
        if (!this.touchSwiping) {
            double ax = Math.abs(this.touchAccX) / s;
            double ay = Math.abs(this.touchAccY) / s;
            if (c.swipeBack && ax >= 16.0 && ax > ay * 2.0 && !this.pressOnChart()) {
                this.touchSwiping = true;
            } else if (Math.abs(this.touchAccY) >= c.dragThreshold && ay >= ax) {
                this.touchDragging = true;
                this.scrollBy((float)(-this.touchAccY / s));
                this.touchLastMove = now;
            }
        }

        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!this.touchPending || event.button() != 0) {
            return super.mouseReleased(event);
        }

        this.touchPending = false;
        MouseButtonEvent press = this.touchPress;
        this.touchPress = null;
        if (this.touchSwiping) {
            this.touchSwiping = false;
            float s = this.scale > 0.0F ? this.scale : 1.0F;
            if (this.touchAccX / s >= 40.0 && this.page != PhoneScreen.Page.HOME) {
                this.clickSound();
                this.back();
            }

            return true;
        }

        if (this.touchDragging) {
            this.touchDragging = false;
            // Палец остановился, если сдвига не было >90 мс И за это время успели пройти кадры
            // (при низком FPS одно лишь время не говорит, что палец стоял).
            boolean stopped = Util.getMillis() - this.touchLastMove > 90L && this.frameNo - this.touchLastMoveFrame >= 2;
            if (stopped || !MobileConfig.get().flingScroll) {
                this.touchVelocity = 0.0F;
            }

            return true;
        }

        this.touchVelocity = 0.0F;
        if (press != null) {
            this.tap(press, this.touchDouble);
        }

        return true;
    }

    private void tap(MouseButtonEvent press, boolean doubleClick) {
        boolean onSide = false;
        for (PhoneScreen.SideButton b : this.sideButtons) {
            onSide |= b.contains(press.x(), press.y());
        }

        int slop = MobileConfig.get().touchSlop;
        if (!onSide && slop > 0) {
            double lx = this.localX(press.x());
            double ly = this.localY(press.y());
            if (!this.exactHit(lx, ly)) {
                PhoneScreen.Hit near = this.nearestHit(lx, ly, slop);
                if (near != null) {
                    this.clickSound();
                    near.action.run();
                    return;
                }
            }
        }

        this.tapReplay = true;
        try {
            this.clickAt(press, doubleClick);
        } finally {
            this.tapReplay = false;
        }
    }

    private boolean exactHit(double lx, double ly) {
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            if (this.hits.get(i).contains(lx, ly)) {
                return true;
            }
        }

        return false;
    }

    /** Ближайшая кнопка в пределах slop пикселей телефона — палец толще курсора. */
    private PhoneScreen.Hit nearestHit(double lx, double ly, int slop) {
        PhoneScreen.Hit best = null;
        double bestDist = Double.MAX_VALUE;
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            PhoneScreen.Hit h = this.hits.get(i);
            if (ly < h.clipTop || ly >= h.clipBottom) {
                continue;
            }

            double dx = lx < h.x ? h.x - lx : (lx >= h.x + h.w ? lx - (h.x + h.w) + 1.0 : 0.0);
            double dy = ly < h.y ? h.y - ly : (ly >= h.y + h.h ? ly - (h.y + h.h) + 1.0 : 0.0);
            if (dx <= slop && dy <= slop) {
                double d = dx * dx + dy * dy;
                if (d < bestDist) {
                    bestDist = d;
                    best = h;
                }
            }
        }

        return best;
    }

    private boolean pressOnChart() {
        int[] r = this.noSwipe;
        if (r == null || this.touchPress == null) {
            return false;
        }

        double lx = this.localX(this.touchPress.x());
        double ly = this.localY(this.touchPress.y());
        return lx >= r[0] && lx < r[0] + r[2] && ly >= r[1] && ly < r[1] + r[3];
    }

    private void scrollBy(float delta) {
        this.scroll = Math.max(0.0F, Math.min(Math.max(0, this.contentHeight), this.scroll + delta));
    }

    /** Плавная прокрутка на ~страницу (боковые кнопки ▲/▼). */
    private void glide(float distance) {
        this.touchVelocity = distance / 325.0F;
    }

    private void fling() {
        this.frameNo++;
        long now = Util.getMillis();
        long dt = this.lastFrameMs == 0L ? 0L : Math.min(50L, now - this.lastFrameMs);
        this.lastFrameMs = now;
        if (this.touchPending || dt <= 0L || Math.abs(this.touchVelocity) < 0.01F) {
            return;
        }

        float before = this.scroll;
        this.scrollBy(this.touchVelocity * dt);
        this.touchVelocity = this.touchVelocity * (float)Math.exp(-dt / 325.0);
        if (this.scroll == before) {
            this.touchVelocity = 0.0F;
        }
    }

    /** Большие кнопки по бокам телефона: в альбомной ориентации там всё равно пусто. */
    private void drawSideButtons(GuiGraphics g, int mx, int my) {
        this.sideButtons.clear();
        if (!MobileConfig.get().sideButtonsActive()) {
            return;
        }

        int phoneW = Math.round(176.0F * this.scale);
        int free = this.ox - 8;
        if (free < 34) {
            return;
        }

        int bw = Math.min(72, free - 4);
        int bh = Math.max(24, Math.min(40, (this.height - 24) / 6));
        int gap = Math.max(4, bh / 5);
        int lx = this.ox - 6 - bw;
        int rx = this.ox + phoneW + 6;
        int cy = this.height / 2;
        boolean home = this.page == PhoneScreen.Page.HOME;
        float step = Math.max(80.0F, (this.clipBottom - this.clipTop) * 0.8F);
        int top2 = cy - bh - gap / 2;
        this.sideButton(g, lx, top2, bw, bh, "‹ Назад", home ? null : () -> this.back(), mx, my);
        this.sideButton(g, lx, cy + gap / 2, bw, bh, "⌂ Домой", home ? null : () -> this.goHome(), mx, my);
        int top3 = cy - bh - gap - bh / 2;
        boolean canUp = this.scroll > 0.5F;
        boolean canDown = this.scroll < this.contentHeight - 0.5F;
        this.sideButton(g, rx, top3, bw, bh, "▲ Вверх", canUp ? () -> this.glide(-step) : null, mx, my);
        this.sideButton(g, rx, top3 + bh + gap, bw, bh, "▼ Вниз", canDown ? () -> this.glide(step) : null, mx, my);
        this.sideButton(g, rx, top3 + (bh + gap) * 2, bw, bh, "✕ Закрыть", this::onClose, mx, my);
    }

    private void sideButton(GuiGraphics g, int x, int y, int w, int h, String label, Runnable action, int mx, int my) {
        boolean hover = action != null && mx >= x && mx < x + w && my >= y && my < y + h;
        roundRaw(g, x, y, w, h, hover ? 0xCC7A8AA0 : 0xAA4A5566, 5);
        roundRaw(g, x + 1, y + 1, w - 2, h - 2, action == null ? 0x70202630 : (hover ? 0xD0384456 : 0xC0222A36), 5);
        int tw = this.font.width(label);
        g.drawString(this.font, label, x + (w - tw) / 2, y + (h - 8) / 2, action == null ? 0xFF6B7280 : 0xFFFFFFFF, false);
        this.sideButtons.add(new PhoneScreen.SideButton(x, y, w, h, action));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        this.touchVelocity = 0.0F;
        this.scroll = (float)Math.max(0.0, Math.min(Math.max(0, this.contentHeight), this.scroll - vertical * 16.0));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256 && this.page != PhoneScreen.Page.HOME && MobileConfig.get().backNavigatesActive()) {
            this.back();
            return true;
        }

        if (event.key() == 259 && this.page != PhoneScreen.Page.HOME) {
            this.back();
            return true;
        } else {
            return super.keyPressed(event);
        }
    }

    private void open(PhoneScreen.Page p) {
        this.touchVelocity = 0.0F;
        if (this.page == PhoneScreen.Page.HOME) {
            this.homeScroll = this.scroll;
        }

        this.history.push(this.page);
        this.page = p;
        this.scroll = 0.0F;
        int s = ClientState.signal();
        if (needsNet(p) && s > 0 && s <= 2) {
            this.loadingUntil = System.currentTimeMillis() + (s == 2 ? 400L + (long)(Math.random() * 1400.0) : 2000L + (long)(Math.random() * 4000.0));
        }
    }

    private static boolean needsNet(PhoneScreen.Page p) {
        return p != PhoneScreen.Page.HOME && p != PhoneScreen.Page.NAV && p != PhoneScreen.Page.HELP && p != PhoneScreen.Page.NET;
    }

    public void openPage(String name) {
        try {
            PhoneScreen.Page p = PhoneScreen.Page.valueOf(name);
            if (this.page != p) {
                this.open(p);
            }
        } catch (IllegalArgumentException var3) {
        }
    }

    private static boolean weakSignal() {
        return ClientState.signal() <= 2;
    }

    private void back() {
        this.touchVelocity = 0.0F;
        this.page = this.history.isEmpty() ? PhoneScreen.Page.HOME : this.history.pop();
        this.scroll = this.page == PhoneScreen.Page.HOME ? this.homeScroll : 0.0F;
    }

    private void goHome() {
        this.touchVelocity = 0.0F;
        this.scroll = this.page == PhoneScreen.Page.HOME ? 0.0F : this.homeScroll;
        this.history.clear();
        this.page = PhoneScreen.Page.HOME;
    }

    private void refresh() {
        ClientState.send("sync", 0, 0, 0, false);
    }

    private void resetPayment() {
        this.credit = false;
        this.termIdx = 1;
        this.period = 5;
        this.packageCar = -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        long dkmT0 = PerfTimer.start();
        try {
        this.fling();
        long dkmBg = PerfTimer.start();
        super.render(g, mx, my, partialTick);
        PerfTimer.stop("phoneBackground", dkmBg);
        this.mouseX = this.localX(mx);
        this.mouseY = this.localY(my);
        this.hits.clear();
        this.noSwipe = null;
        g.pose().pushMatrix();
        g.pose().translate(this.ox, this.oy);
        g.pose().scale(this.scale, this.scale);
        this.drawBody(g);
        g.enableScissor(8, 10, 168, 282);
        if (needsNet(this.page) && ClientState.signal() <= 0) {
            this.drawOffline(g);
        } else if (needsNet(this.page) && System.currentTimeMillis() < this.loadingUntil) {
            this.drawLoading(g);
        } else {
            this.drawPage(g);
        }

        this.drawDockBar(g);
        this.drawStatusBar(g);
        this.drawToast(g);
        this.drawHomeBar(g);
        g.disableScissor();
        g.pose().popMatrix();
        this.drawSideButtons(g, mx, my);
    
        } finally {
            PerfTimer.stop("phone", dkmT0);
        }
    }

    private void drawPage(GuiGraphics g) {
        switch (this.page) {
            case HOME:
                this.drawHome(g);
                break;
            case CATALOG:
                this.drawCatalog(g);
                break;
            case DETAIL:
                this.drawDetail(g);
                break;
            case CARS:
                this.drawCars(g);
                break;
            case CAR_DETAIL:
                this.drawCarDetail(g);
                break;
            case BANK:
                this.drawBank(g);
                break;
            case CASH:
                this.drawCash(g);
                break;
            case SHOP:
                this.drawShop(g);
                break;
            case GOOD_DETAIL:
                this.drawGoodDetail(g);
                break;
            case PROPERTY:
                this.drawProperty(g);
                break;
            case FOOD:
                this.drawFood(g);
                break;
            case DIIA:
                this.drawDiia(g);
                break;
            case JOBS:
                this.drawJobs(g);
                break;
            case SCRAP:
                this.drawScrap(g);
                break;
            case SALE:
                this.drawSale(g);
                break;
            case MARKET:
                this.drawMarket(g);
                break;
            case COIN:
                this.drawCoin(g);
                break;
            case WALLET:
                this.drawWallet(g);
                break;
            case CWALLET:
                this.drawCWallet(g);
                break;
            case NEWS:
                this.drawNews(g);
                break;
            case FURN:
                this.drawFurn(g);
                break;
            case FURN_CAT:
                this.drawFurnCat(g);
                break;
            case FURN_ITEM:
                this.drawFurnItem(g);
                break;
            case UTIL:
                this.drawUtil(g);
                break;
            case POLICE:
                this.drawPolice(g);
                break;
            case WAR:
                this.drawWar(g);
                break;
            case FOOD_CAT:
                this.drawFoodCat(g);
                break;
            case HELP:
                this.drawHelp(g);
                break;
            case TAXI:
                this.drawTaxi(g);
                break;
            case DTEK:
                this.drawDtek(g);
                break;
            case NAV:
                this.drawNav(g);
                break;
            case FURN_CART:
                this.drawFurnCart(g);
                break;
            case NET:
                this.drawNet(g);
                break;
            case METRO:
                this.drawMetro(g);
                break;
            case RAIL:
                this.drawRail(g);
                break;
            case MSG:
                this.drawMsg(g);
                break;
            case BORDER:
                this.drawBorder(g);
                break;
            case ELDARIA:
                this.drawEldaria(g);
        }
    }

    private static String quality(int s) {
        return switch (s) {
            case 1 -> "плохая";
            case 2 -> "средняя";
            case 3 -> "хорошая";
            case 4 -> "отличная";
            default -> "нет сети";
        };
    }

    private static String mbps(double v) {
        return v >= 10.0 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v).replace('.', ',');
    }

    private void drawNet(GuiGraphics g) {
        int y = this.beginPage(g, "Связь · КубТел", -723465);
        int s = ClientState.signal();
        String type = ClientState.statusText("t");
        boolean wifi = type.equals("Wi-Fi");
        boolean air = ClientState.statusFlag("air");
        boolean eco = ClientState.statusFlag("eco");
        round(g, 14, y, 148, 58, s <= 0 ? -12232092 : -16743537, 5);

        for (int i = 0; i < 4; i++) {
            int h = 5 + i * 5;
            g.fill(21 + i * 6, y + 30 - h, 25 + i * 6, y + 30, i < s ? -1 : 1157627903);
        }

        String title = air ? "Режим полёта" : (s <= 0 ? "Нет сети" : (wifi ? "Wi-Fi" : type) + " · связь " + quality(s));
        this.fit(g, title, 50, y + 6, 106, -1);
        this.para(g, ClientState.statusText("w"), 50, y + 17, 106, -570425345, 2);
        if (s > 0) {
            this.fit(
                g,
                "≈ "
                    + mbps(ClientState.status.has("mb") ? ClientState.status.get("mb").getAsDouble() : 0.0)
                    + " Мбит/с · пинг "
                    + ClientState.statusLong("ping", 0L)
                    + " мс",
                20,
                y + 44,
                136,
                -1
            );
        } else {
            this.fit(g, air ? "Выключите режим полёта ниже" : "Навигатор работает и без сети", 20, y + 44, 136, -570425345);
        }

        y += 64;
        long t = System.currentTimeMillis() - this.speedAt;
        boolean testing = this.speedAt > 0L && t < 3200L;
        y = this.bigButton(g, y, testing ? "Идёт тест…" : "Тест скорости", testing ? -10525848 : -16743537, () -> {
            if (System.currentTimeMillis() - this.speedAt >= 3200L) {
                this.speedAt = System.currentTimeMillis();
                this.speedLevel = ClientState.signal();
                double mb = ClientState.status.has("mb") ? ClientState.status.get("mb").getAsDouble() : 0.0;
                this.speedDown = mb * (0.85 + Math.random() * 0.25);
                this.speedUp = this.speedDown * (wifi ? 0.6 : 0.35) * (0.8 + Math.random() * 0.4);
                this.speedPing = (int)Math.max(1.0, ClientState.statusLong("ping", 0L) * (0.9 + Math.random() * 0.3));
            }
        });
        if (this.speedAt > 0L) {
            round(g, 14, y, 148, 30, -1, 4);
            if (this.speedLevel <= 0) {
                this.fit(g, "Нет сети — тест не прошёл", 20, y + 11, 136, -2937041);
            } else {
                double k1 = Math.min(1.0, t / 1400.0);
                double k2 = Math.max(0.0, Math.min(1.0, (t - 1400L) / 1200.0));
                double wob = t < 2600L ? 0.93 + 0.14 * Math.sin(t / 90.0) : 1.0;
                int third = 42;
                String down = t < 100L ? "…" : mbps(this.speedDown * k1 * (k1 < 1.0 ? wob : 1.0));
                String up = t < 1400L ? "…" : mbps(this.speedUp * k2 * (k2 < 1.0 ? wob : 1.0));
                String png = t < 2700L ? "…" : this.speedPing + " мс";
                this.fit(g, "↓ загрузка", 20, y + 4, third, -10525848);
                this.fit(g, down, 20, y + 16, third, -14671580);
                this.fit(g, "↑ отдача", 24 + third, y + 4, third, -10525848);
                this.fit(g, up, 24 + third, y + 16, third, -14671580);
                this.fit(g, "пинг", 28 + third * 2, y + 4, third, -10525848);
                this.fit(g, png, 28 + third * 2, y + 16, third, -14671580);
            }

            y += 36;
        }

        round(g, 14, y, 148, 50, -1, 4);
        pixelArt(g, ICON_WIFI, 20, y + 6, 1, wifi ? -16743537 : -4341306);
        this.fit(g, "Wi-Fi", 34, y + 5, 122, -14671580);
        if (wifi) {
            String name = ClientState.statusText("wifi");
            this.para(
                g,
                "Подключено к «" + name + "» · " + ClientState.statusLong("wd", 0L) + " бл. от роутера. Быстрее любой мобильной сети.",
                20,
                y + 17,
                136,
                -13730510,
                3
            );
        } else {
            this.para(
                g,
                "Рядом нет Wi-Fi. Роутер — в «Для дома» → «Электроника»: быстрый интернет в доме (~24 блока). Работает от розетки.",
                20,
                y + 17,
                136,
                -10525848,
                3
            );
        }

        y += 56;
        int b = ClientState.battery();
        if (b >= 0) {
            boolean charging = ClientState.statusFlag("c");
            String src = ClientState.statusText("src");
            int pct = (b + 5) / 10;
            round(g, 14, y, 148, 56, -1, 4);
            this.fit(g, "Батарея · " + pct + "%" + (charging ? " ⚡" : ""), 20, y + 5, 136, -14671580);
            int col = charging ? -415707 : (pct <= 10 ? -2937041 : (pct <= 20 ? -24576 : -13730510));
            g.fill(20, y + 17, 156, y + 22, -2039584);
            g.fill(20, y + 17, 20 + 136 * pct / 100, y + 22, col);
            String l1;
            String l2;
            if (charging) {
                l1 = src.equals("bank") ? "Заряжается от повербанка" : "Заряжается от розетки";
                l2 = "До 100% — примерно " + Battery.eta(ClientState.statusLong("full", 0L));
            } else {
                l1 = "Если не пользоваться — хватит на " + Battery.eta(ClientState.statusLong("idle", 0L));
                l2 = "С включённым экраном — на " + Battery.eta(ClientState.statusLong("use", 0L));
            }

            this.fit(g, l1, 20, y + 27, 136, -10525848);
            this.fit(g, l2, 20, y + 38, 136, -10525848);
            y += 62;
        }

        y = this.toggleRow(g, y, "Режим полёта", "Связи нет, батарея держит вдвое дольше", air, () -> ClientState.send("ph_air", 0, 0, 0, false));
        y = this.toggleRow(g, y, "Энергосбережение", "−30% расхода, биржа обновляется реже", eco, () -> ClientState.send("ph_eco", 0, 0, 0, false));
        y = this.label(g, y + 2, "Карта покрытия (вы в центре)");
        int cell = 12;
        int gx = 8 + (160 - cell * 9) / 2;
        int[] cov = ClientState.coverage;
        round(g, gx - 3, y - 2, cell * 9 + 6, cell * 9 + 4, -1, 3);

        for (int j = 0; j < 9; j++) {
            for (int i = 0; i < 9; i++) {
                int v = cov.length == 81 ? cov[j * 9 + i] : -1;

                int c = switch (v) {
                    case 0 -> -4776932;
                    case 1 -> -689152;
                    case 2 -> -278483;
                    case 3 -> -8604862;
                    case 4 -> -13730510;
                    case 5 -> -14776091;
                    default -> -2433824;
                };
                g.fill(gx + i * cell, y + j * cell, gx + (i + 1) * cell - 1, y + (j + 1) * cell - 1, c);
            }
        }

        int mx = gx + 4 * cell + cell / 2;
        int my = y + 4 * cell + cell / 2;
        g.fill(mx - 2, my - 2, mx + 2, my + 2, -1);
        g.fill(mx - 1, my - 1, mx + 1, my + 1, -16777216);
        y += cell * 9 + 6;
        String[][] legend = new String[][]{
            {"5G", "FF2E7D32"}, {"4G", "FF7CB342"}, {"3G", "FFFBC02D"}, {"E", "FFF57C00"}, {"нет", "FFB71C1C"}, {"Wi-Fi", "FF1E88E5"}
        };
        int lx = 16;

        for (String[] l : legend) {
            int c = (int)Long.parseLong(l[1], 16);
            g.fill(lx, y + 1, lx + 6, y + 7, c);
            int w = Math.round(this.font.width(l[0]) * 0.7F);
            g.pose().pushMatrix();
            g.pose().translate(lx + 8, y + 1);
            g.pose().scale(0.7F, 0.7F);
            g.drawString(this.font, l[0], 0, 0, -14671580, false);
            g.pose().popMatrix();
            lx += 12 + w;
        }

        y += 12;
        y = this.bigButton(g, y, "Обновить карту", -10525848, () -> ClientState.send("net_map", 0, 0, 0, false));
        y = this.para(
                g,
                "Где ловит: дома, в деревне и на озере — хорошо; в кемпинге среди леса связь подвисает; в лесу — плохо; на смотровой вышке и высоко в горах — отлично; в пещере — слабо, глубоко под землёй сети нет. Во время отключений ДТЕК вышки на резерве — связь хуже, а Wi-Fi без света не работает.",
                16,
                y + 2,
                144,
                -10525848,
                99
            )
            + 4;
        y = this.para(
            g,
            "Тариф «Безлимит»: домашний интернет входит в коммуналку (ЖКХ) — отдельно платить не нужно. Не оплатили — роутер отключат, а мобильная связь работает.",
            16,
            y,
            144,
            -10525848,
            99
        );
        this.endPage(g, y + 8);
    }

    private int toggleRow(GuiGraphics g, int y, String title, String sub, boolean on, Runnable action) {
        round(g, 14, y, 148, 30, -1, 4);
        this.fit(g, title, 20, y + 5, 106, -14671580);
        this.fit(g, sub, 20, y + 17, 106, -10525848);
        int tx = 132;
        round(g, tx, y + 9, 24, 12, on ? -16743537 : -4341306, 6);
        round(g, on ? tx + 13 : tx + 1, y + 10, 10, 10, -1, 5);
        this.addHit(14, y, 148, 30, action);
        return y + 35;
    }

    private void drawOffline(GuiGraphics g) {
        int y = this.beginPage(g, "Нет подключения", -723465);
        int cx = 88;

        for (int i = 0; i < 4; i++) {
            g.fill(cx - 14 + i * 7, y + 30 - i * 5, cx - 9 + i * 7, y + 36, -4341306);
        }

        for (int i = 0; i < 30; i++) {
            g.fill(cx - 16 + i, y + 8 + i, cx - 14 + i, y + 10 + i, -2937041);
        }

        y += 46;
        this.centerFit(g, "Нет сети", y, -14671580);
        y += 14;
        String where = ClientState.statusText("w");
        y = this.para(g, where.isEmpty() ? "Связи нет." : where + ".", 20, y, 136, -10525848, 3) + 6;
        y = this.para(
                g,
                "Выйдите на открытое место или поднимитесь повыше. Дома поможет Wi-Fi роутер («Для дома» → «Электроника»). Навигатор работает и без интернета.",
                20,
                y,
                136,
                -10525848,
                8
            )
            + 6;
        y = this.bigButton(g, y, "Связь и Wi-Fi", -16743537, () -> this.open(PhoneScreen.Page.NET));
        this.endPage(g, y);
    }

    private void drawDockBar(GuiGraphics g) {
        if (ClientState.statusFlag("dock")) {
            int y = 256;
            round(g, 12, y, 152, 14, -534765276, 4);
            int b = Math.max(0, ClientState.battery());
            boolean charging = ClientState.statusFlag("c");
            this.fit(g, (charging ? "⚡ На зарядке · " : "На зарядке · ") + (b + 5) / 10 + "%", 17, y + 3, 90, charging ? -10929 : -8271996);
            this.smallButton(g, 110, y + 1, 50, 12, "Снять", -12232092, () -> {
                ClientState.send("dock_take", 0, 0, 0, false);
                this.onClose();
            });
        }
    }

    private void drawLoading(GuiGraphics g) {
        g.fill(8, 10, 168, 282, -723465);
        int cx = 88;
        int cy = 130;
        long t = System.currentTimeMillis() / 90L;

        for (int i = 0; i < 8; i++) {
            double a = (Math.PI * 2) * i / 8.0;
            int x = cx + (int)Math.round(Math.cos(a) * 9.0);
            int y = cy + (int)Math.round(Math.sin(a) * 9.0);
            int shade = (int)((i - t) % 8L + 8L) % 8;
            int alpha = 48 + shade * 28;
            round(g, x - 2, y - 2, 4, 4, alpha << 24 | 3948611, 2);
        }

        this.centerFit(g, "Загрузка…", cy + 18, -14671580);
        int s = ClientState.signal();
        this.centerFit(g, s <= 1 ? "Связь E — интернет" : "Связь 3G — сеть", cy + 32, -10525848);
        this.centerFit(g, s <= 1 ? "очень медленный" : "подвисает", cy + 42, -10525848);
        String where = ClientState.statusText("w");
        if (!where.isEmpty()) {
            this.para(g, where, 22, cy + 58, 132, -6643546, 3);
        }
    }

    private void drawBody(GuiGraphics g) {
        g.fill(-2, 60, 0, 78, -13882322);
        g.fill(-2, 84, 0, 102, -13882322);
        g.fill(176, 76, 178, 104, -13882322);
        round(g, 0, 0, 176, 292, -12961220, 6);
        round(g, 1, 1, 174, 290, -15658733, 6);
        round(g, 8, 10, 160, 272, -16777216, 4);
    }

    private void drawStatusBar(GuiGraphics g) {
        boolean home = this.page == PhoneScreen.Page.HOME;
        if (!home) {
            g.fill(8, 10, 168, 23, this.pageColor());
        }

        this.text(g, clock(), 14, 13, -1, false);
        round(g, 70, 12, 36, 9, -16777216, 4);
        g.fill(98, 15, 101, 18, -14800310);
        int rx = 162;
        int b = ClientState.battery();
        boolean charging = ClientState.statusFlag("c");
        int pct = b < 0 ? 100 : (b + 5) / 10;
        g.fill(rx - 14, 14, rx - 1, 19, -1);
        g.fill(rx - 1, 15, rx, 18, -1);
        g.fill(rx - 13, 15, rx - 2, 18, -15000801);
        int fillColor = charging ? -10929 : (pct <= 10 ? -1754827 : (pct <= 20 ? -24576 : -11751600));
        g.fill(rx - 13, 15, rx - 13 + Math.max(b == 0 ? 0 : 1, Math.round(11 * pct / 100.0F)), 18, fillColor);
        int x = rx - 16;
        if (b >= 0) {
            String p = (charging ? "⚡" : "") + pct + "%";
            x = this.small(g, p, x, 14, charging ? -8062 : (pct <= 10 ? -30080 : -1)) - 3;
        }

        int s = ClientState.signal();
        String type = ClientState.statusText("t");
        if (ClientState.statusFlag("air")) {
            this.small(g, "✈", x, 14, -1);
        } else if (type.equals("Wi-Fi")) {
            int wx = x - 9;
            pixelArt(g, s >= 4 ? ICON_WIFI : ICON_WIFI_MID, wx, 13, 1, -1);
        } else {
            int bx = x - 11;

            for (int i = 0; i < 4; i++) {
                g.fill(bx + i * 3, 18 - i * 1 - 1, bx + i * 3 + 2, 19, i < s ? -1 : 1157627903);
            }

            if (s <= 0) {
                this.small(g, "×", bx + 12 - 2, 13, -30080);
            } else if (!type.isEmpty()) {
                this.small(g, type, bx - 2, 14, s <= 1 ? -19712 : (s == 2 ? -8062 : -1));
            }
        }
    }

    private int small(GuiGraphics g, String s, int rightX, int y, int color) {
        float k = 0.6F;
        int w = Math.round(this.font.width(s) * k);
        g.pose().pushMatrix();
        g.pose().translate(rightX - w, y);
        g.pose().scale(k, k);
        g.drawString(this.font, s, 0, 0, color, false);
        g.pose().popMatrix();
        return rightX - w;
    }

    private int pageColor() {
        return switch (this.page) {
            case CATALOG, DETAIL -> -13730510;
            case CARS, CAR_DETAIL -> -3790808;
            case BANK, CASH, WALLET -> -4684277;
            case SHOP, GOOD_DETAIL -> -8708190;
            case PROPERTY -> -15374912;
            case FOOD, FOOD_CAT -> -1542626;
            case DIIA -> -16777216;
            case JOBS -> -9614271;
            case SCRAP -> -11171025;
            case SALE -> -16742021;
            case MARKET, COIN, CWALLET, NEWS -> -15263716;
            case FURN, FURN_CAT, FURN_ITEM, FURN_CART -> -13022805;
            case UTIL -> -1086464;
            case POLICE -> -14931110;
            case WAR -> obj("war").has("alert") && obj("war").get("alert").getAsBoolean() ? -3790808 : -12166868;
            case HELP -> -12232092;
            case TAXI -> -13948114;
            case DTEK -> -15457987;
            case NAV -> -14716965;
            case NET -> -16743537;
            case METRO -> -3790808;
            case RAIL -> -13730510;
            case MSG -> -12746794;
            case BORDER -> -14796193;
            case ELDARIA -> -15054702;
            default -> 0;
        };
    }

    private void drawHomeBar(GuiGraphics g) {
        int y = 272;
        int col = this.page != PhoneScreen.Page.HOME && !this.isMarketPage() ? -12828605 : -855638017;
        if (this.page != PhoneScreen.Page.HOME) {
            g.fill(8, y, 168, 282, this.page == PhoneScreen.Page.DIIA ? -657931 : (this.isMarketPage() ? -15724268 : -920588));
        }

        round(g, 64, y + 4, 48, 3, col, 1);
        this.addHit(58, y, 60, 10, this::goHome);
    }

    private void drawToast(GuiGraphics g) {
        if (ClientState.toast != null && System.currentTimeMillis() <= ClientState.toastUntil) {
            List<FormattedCharSequence> lines = this.font.split(Component.literal(ClientState.toast), 136);
            int h = lines.size() * 10 + 10;
            int y = 25;
            round(g, 12, y, 152, h, -266329820, 4);
            int ty = y + 5;

            for (FormattedCharSequence l : lines) {
                g.drawString(this.font, l, 20, ty, -1, false);
                ty += 10;
            }

            this.addHit(12, y, 152, h, () -> ClientState.toastUntil = 0L);
        }
    }

    private void drawHome(GuiGraphics g) {
        g.fillGradient(8, 10, 168, 282, -15781801, -10802554);
        round(g, 104, 40, 80, 80, 452984831, 30);
        round(g, -12, 180, 70, 70, 352321535, 30);
        this.clipTop = 23;
        this.clipBottom = 272;
        g.enableScissor(8, this.clipTop, 168, this.clipBottom);
        int o = -((int)this.scroll);
        g.pose().pushMatrix();
        g.pose().translate(88.0F, 32 + o);
        g.pose().scale(3.0F, 3.0F);
        String c = clock();
        g.drawString(this.font, c, -this.font.width(c) / 2, 0, -1, true);
        g.pose().popMatrix();
        this.centerFit(g, "День " + day() + " · Изумрудный банк", 62 + o, -855638017);
        int wy = 74 + o;
        JsonObject next = nearestLoan();
        round(g, 16, wy, 144, 30, next != null && left(next) < 0L ? -858575057 : 872415231, 4);
        if (next == null) {
            this.fit(g, "Кредитов нет", 24, wy + 6, 128, -1);
            this.fit(g, "Загляните в каталог домов!", 24, wy + 17, 128, -1140850689);
        } else {
            long left = left(next);
            this.fit(g, left < 0L ? "ПРОСРОЧКА! Коллекторы в пути" : "Ближайший платёж", 24, wy + 5, 128, -1);
            this.item(g, next.get("cur").getAsInt(), 24, wy + 15, 0.6F);
            this.fit(
                g, Cash.txt(next.get("due").getAsInt()) + "  " + (left < 0L ? "просрочено " + duration(-left) : "через " + duration(left)), 36, wy + 17, 116, -570425345
            );
            this.addHit(16, wy, 144, 30, () -> this.open(PhoneScreen.Page.BANK));
        }

        int ky = wy + 35;
        round(g, 16, ky, 144, 24, 872415231, 4);
        // карта: свои деньги этой страны крупно, остальное — рядом
        boolean abroad = Cash.abroad();
        String card = Cash.fmt(Cash.num(abroad ? "taler" : "card")) + " " + Cash.sign();
        String side = "нал. " + Cash.fmt(Cash.num(abroad ? "tcash" : "cash"));
        String other = abroad ? Cash.fmt(Cash.num("card")) + " " + com.mavmavcat.domkredit.bank.Wallet.SIGN : Cash.fmt(Cash.num("taler") + Cash.num("tcash")) + " " + com.mavmavcat.domkredit.bank.Wallet.TSIGN;
        this.item(g, com.mavmavcat.domkredit.bank.Wallet.CUR, 20, ky + 4, 1.0F);
        this.fit(g, card, 40, ky + 4, 62, -1);
        this.fit(g, side, 40, ky + 14, 62, -1140850689);
        this.fit(g, other, 106, ky + 8, 50, -4128832);
        this.addHit(16, ky, 144, 24, () -> this.open(PhoneScreen.Page.WALLET));

        int gap = 8;
        int[] cols = new int[]{8 + gap, 8 + gap * 2 + 30, 8 + gap * 3 + 60, 8 + gap * 4 + 90};
        int r1 = 138 + o;
        int r2 = r1 + 42;
        int r3 = r2 + 42;
        int r4 = r3 + 53;
        this.app(g, cols[0], r1, -12345273, "Дома", ICON_HOUSE, () -> this.open(PhoneScreen.Page.CATALOG), false);
        this.app(g, cols[1], r1, -3790808, "Авто", ICON_CAR, () -> this.open(PhoneScreen.Page.CARS), false);
        this.app(g, cols[2], r1, -1542626, "Еда", ICON_FOOD, () -> {
            this.open(PhoneScreen.Page.FOOD);
            this.refresh();
        }, obj("food").has("id"));
        this.app(g, cols[3], r1, -16777216, "Дія", null, () -> {
            this.open(PhoneScreen.Page.DIIA);
            this.refresh();
        }, diiaAlert());
        this.app(g, cols[0], r2, -874240, "Банк", ICON_BANK, () -> this.open(PhoneScreen.Page.BANK), hasOverdue());
        this.app(g, cols[1], r2, -8708190, "Магазин", ICON_BAG, () -> this.open(PhoneScreen.Page.SHOP), false);
        this.app(g, cols[2], r2, -14776091, "Моё", ICON_KEY, () -> {
            this.open(PhoneScreen.Page.PROPERTY);
            this.refresh();
        }, false);
        this.app(g, cols[3], r2, -10453621, "Помощь", ICON_HELP, () -> this.open(PhoneScreen.Page.HELP), false);
        this.app(g, cols[0], r3, -9614271, "Работа", ICON_WORK, () -> {
            this.open(PhoneScreen.Page.JOBS);
            this.refresh();
        }, jobsAlert());
        this.app(g, cols[1], r3, -11171025, "Хлам", ICON_SCRAP, () -> {
            this.open(PhoneScreen.Page.SCRAP);
            this.refresh();
        }, false);
        this.app(g, cols[2], r3, -16742021, "Продажа", ICON_SALE, () -> {
            this.open(PhoneScreen.Page.SALE);
            this.refresh();
        }, saleAlert());
        this.app(g, cols[3], r3, -547328, "Крипта", ICON_CHART, () -> {
            this.open(PhoneScreen.Page.MARKET);
            this.pollMarket();
        }, false);
        this.app(g, cols[0], r4, -13022805, "Для дома", ICON_SOFA, () -> {
            this.open(PhoneScreen.Page.FURN);
            this.refresh();
        }, !furnOrders().isEmpty());
        this.app(g, cols[1], r4, -1086464, "ЖКХ", ICON_BULB, () -> {
            this.open(PhoneScreen.Page.UTIL);
            this.refresh();
        }, utilAlert());
        this.app(g, cols[2], r4, -14931110, "Полиция", ICON_BADGE, () -> {
            this.open(PhoneScreen.Page.POLICE);
            this.refresh();
        }, policeAlert());
        JsonObject taxi = obj("taxi");
        this.app(g, cols[3], r4, -540134, "Такси", ICON_TAXI, () -> {
            this.open(PhoneScreen.Page.TAXI);
            this.refresh();
        }, taxi.has("state") && taxi.get("state").getAsInt() >= 0);
        int r5 = r4 + 42;
        this.app(g, cols[0], r5, -15457987, "ДТЕК", ICON_BOLT, () -> {
            this.open(PhoneScreen.Page.DTEK);
            this.refresh();
        }, dtekAlert());
        this.app(g, cols[1], r5, -14716965, "Навигатор", ICON_NAV, () -> {
            this.open(PhoneScreen.Page.NAV);
            this.refresh();
        }, false);
        int bat = ClientState.battery();
        this.app(g, cols[2], r5, -16743537, "Связь", ICON_SIGNAL, () -> {
            this.open(PhoneScreen.Page.NET);
            ClientState.send("net_map", 0, 0, 0, false);
        }, bat >= 0 && bat <= 200 && !ClientState.statusFlag("c"));
        this.app(g, cols[3], r5, -3790808, "Метро", ICON_METRO, () -> {
            this.open(PhoneScreen.Page.METRO);
            this.refresh();
        }, false);
        int r6 = r5 + 42;
        this.app(g, cols[0], r6, -13730510, "Электричка", ICON_TRAIN, () -> {
            this.open(PhoneScreen.Page.RAIL);
            this.refresh();
        }, false);
        JsonObject msg = obj("msg");
        this.app(g, cols[1], r6, -12746794, msg.has("name") ? msg.get("name").getAsString() : "Голубятня", ICON_PIGEON, () -> {
            this.open(PhoneScreen.Page.MSG);
            this.msgChannel = -1;
            this.refresh();
        }, msgUnread(msg, -1) > 0);
        this.app(g, cols[2], r6, SkyClient.alert() ? -3790808 : -12166868, "Тревога", ICON_SIREN, () -> {
            this.open(PhoneScreen.Page.WAR);
            this.refresh();
        }, SkyClient.alert() || num(obj("war"), "phase") >= 2 && num(obj("war"), "phase") <= 3);
        JsonObject pres = obj("pres");
        boolean rules = pres.has("me") && pres.get("me").getAsBoolean();
        this.app(g, cols[3], r6, rules ? -4684277 : -10453621, rules ? "Президент" : "Выборы", ICON_CROWN, () -> ClientState.send("menu", -2, 0, 0, false), pres.has("alert") && pres.get("alert").getAsBoolean());
        int bottom = r6 + 46;
        this.contentHeight = Math.max(0, bottom + (int)this.scroll - this.clipBottom);
        if (this.scroll > this.contentHeight) {
            this.scroll = this.contentHeight;
        }

        g.disableScissor();
        if (this.contentHeight > 0) {
            int visible = this.clipBottom - this.clipTop;
            int total = visible + this.contentHeight;
            int barH = Math.max(12, visible * visible / total);
            int barY = this.clipTop + (int)((visible - barH) * (this.scroll / this.contentHeight));
            g.fill(165, barY, 167, barY + barH, 1442840575);
            if (this.scroll < this.contentHeight - 1) {
                int hy = this.clipBottom - 9;
                round(g, 52, hy, 72, 9, -803923405, 4);
                String more = "▾ ещё приложения";
                g.pose().pushMatrix();
                g.pose().translate(88.0F, hy + 1.5F);
                g.pose().scale(0.75F, 0.75F);
                g.drawString(this.font, more, -this.font.width(more) / 2, 0, -285212673, false);
                g.pose().popMatrix();
                this.addHit(52, hy, 72, 9, () -> this.scroll = this.contentHeight);
            }
        }

        this.clipTop = 0;
        this.clipBottom = 292;
    }

    private void app(GuiGraphics g, int x, int y, int bg, String label, String[] icon, Runnable action, boolean badge) {
        boolean hover = this.hovered(x, y, 30, 30);
        round(g, x, y, 30, 30, bg, 6);
        if (hover) {
            round(g, x, y, 30, 30, 872415231, 6);
        }

        if (icon != null) {
            pixelArt(g, icon, x + 5, y + 5, 2, -1);
        } else {
            g.pose().pushMatrix();
            g.pose().translate(x + 15, y + 11);
            g.pose().scale(1.2F, 1.2F);
            g.drawString(this.font, "Дія", -this.font.width("Дія") / 2, 0, -1, false);
            g.pose().popMatrix();
        }

        if (badge) {
            round(g, x + 23, y - 3, 10, 10, -2937041, 4);
            this.text(g, "!", x + 27, y - 2, -1, false);
        }

        float s = Math.min(0.8F, 36.0F / Math.max(1, this.font.width(label)));
        g.pose().pushMatrix();
        g.pose().translate(x + 15, y + 33);
        g.pose().scale(s, s);
        g.drawString(this.font, label, -this.font.width(label) / 2, 0, -1, true);
        g.pose().popMatrix();
        this.addHit(x, y, 30, 42, action);
    }

    private int beginPage(GuiGraphics g, String title, int bg) {
        g.fill(8, 10, 168, 282, bg);
        int hy = 23;
        g.fill(8, hy, 168, hy + 24, this.pageColor());
        boolean hb = this.hovered(8, hy, 22, 24);
        this.text(g, "‹", 15, hy + 7, hb ? -103 : -1, false);
        this.addHit(8, hy, 24, 24, this::back);
        this.fit(g, title, 30, hy + 8, 130, -1);
        this.clipTop = hy + 24;
        this.clipBottom = 272;
        g.enableScissor(8, this.clipTop, 168, this.clipBottom);
        return this.clipTop + 6 - (int)this.scroll;
    }

    private void endPage(GuiGraphics g, int y) {
        int visible = this.clipBottom - this.clipTop;
        int total = y + (int)this.scroll - this.clipTop;
        this.contentHeight = Math.max(0, total - visible + 8);
        if (this.scroll > this.contentHeight) {
            this.scroll = this.contentHeight;
        }

        g.disableScissor();
        if (this.contentHeight > 0) {
            int barH = Math.max(12, visible * visible / Math.max(1, total));
            int barY = this.clipTop + (int)((visible - barH) * (this.scroll / Math.max(1.0F, this.contentHeight)));
            g.fill(165, barY, 167, barY + barH, 1711276032);
        }

        this.clipTop = 0;
        this.clipBottom = 292;
    }

    private int label(GuiGraphics g, int y, String s) {
        this.fit(g, s, 16, y, 144, -14671580);
        return y + 11;
    }

    private void drawCatalog(GuiGraphics g) {
        int y = this.beginPage(g, "Дома и беседки", -920588);

        for (HouseType.Tier tier : HouseType.Tier.values()) {
            this.fit(g, tier.title.toUpperCase(), 16, y + 2, 144, darker(tier.color));
            y += 13;

            for (HouseType t : HouseType.values()) {
                if (t.tier == tier) {
                    int cardH = 56;
                    boolean hover = this.hovered(14, y, 148, cardH);
                    round(g, 14, y, 148, cardH, hover ? -1509911 : -1, 4);
                    if (!offPhone(y + 3, cardH - 6)) {
                        HousePhoto.of(t, true).draw(g, 17, y + 3, 62, cardH - 6, true);
                    }

                    int tx = 83;
                    int tw = 73;
                    int ny = this.para(g, t.title, tx, y + 5, tw, -14671580, 2);
                    Blueprint b = t.blueprint(false);
                    this.fit(g, b.width + "×" + b.depth + " блоков", tx, ny + 1, tw, -10525848);
                    this.item(g, t.currency, tx, y + cardH - 18, 0.85F);
                    this.fit(g, (t.hasFurnitureOption() ? "от " : "") + Cash.txt(t.price(false)), tx + 16, y + cardH - 14, tw - 16, -14671580);
                    int idx = t.ordinal();
                    this.addHit(14, y, 148, cardH, () -> {
                        this.detailType = idx;
                        this.furnished = true;
                        this.resetPayment();
                        this.open(PhoneScreen.Page.DETAIL);
                    });
                    y += cardH + 6;
                }
            }
        }

        this.endPage(g, y);
    }

    private void drawDetail(GuiGraphics g) {
        HouseType t = HouseType.byIndex(this.detailType);
        int y = this.beginPage(g, t.title, -920588);
        HousePhoto.of(t, this.furnished).draw(g, 14, y, 148, 92, true);
        y += 98;
        y = this.para(g, t.description, 16, y, 144, -10525848, 99);
        Blueprint b = t.blueprint(this.furnished);
        y = this.para(g, "Участок: " + b.width + " × " + b.depth + ", высота " + (b.height - b.minY), 16, y + 2, 144, -14671580, 2) + 4;
        if (t.hasFurnitureOption()) {
            y = this.label(g, y, "Мебель");
            y = this.segmented(g, y, new String[]{"Без мебели", "С мебелью"}, this.furnished ? 1 : 0, i -> this.furnished = i == 1);
        } else {
            y = this.para(g, "Продаётся сразу с лавками, костром и светом. Сесть: ПКМ пустой рукой по лавке.", 16, y, 144, -13730510, 99) + 4;
        }

        int price = t.price(this.furnished);
        y = this.paySection(g, y, price, t.currency, true);
        if (this.credit && !t.isGazebo()) {
            y = this.label(g, y, "Машина в пакете (ставка −5%)");
            String[] opts = new String[]{"Нет", "1", "2", "3", "4"};
            y = this.segmented(g, y, opts, this.packageCar + 1, i -> this.packageCar = i - 1);
            if (this.packageCar >= 0) {
                CarType c = CarType.byIndex(this.packageCar);
                BankService.Plan cp = BankService.plan(c.currency, c.price, BankService.TERMS[this.termIdx], 0.05);
                y = this.para(
                        g,
                        "+ " + c.title + ": " + Cash.per(cp) + " × " + BankService.TERMS[this.termIdx],
                        16,
                        y,
                        144,
                        -3790808,
                        3
                    )
                    + 4;
            } else {
                y = this.para(g, "1 — Малютка, 2 — Седан, 3 — Внедорожник, 4 — Спорткар.", 16, y, 144, -10525848, 3) + 4;
            }
        }

        int months = this.credit ? BankService.TERMS[this.termIdx] : 0;
        int pc = this.credit ? this.packageCar : -1;
        y = this.bigButton(
            g,
            y,
            this.credit ? (pc >= 0 ? "Оформить дом + авто" : "Оформить рассрочку") : "Купить за " + Cash.txt(price),
            this.credit ? -4684277 : -13730510,
            () -> ClientState.send("buy", this.detailType, months, this.period, pc, this.furnished)
        );
        y = this.para(g, "После покупки в инвентаре появится документ — ПКМ им по земле, чтобы выбрать место.", 16, y, 144, -10525848, 99);
        this.endPage(g, y + 8);
    }

    private int paySection(GuiGraphics g, int y, int price, int currency, boolean allowCredit) {
        if (allowCredit) {
            y = this.label(g, y, "Оплата");
            y = this.segmented(g, y, new String[]{"Сразу", "В рассрочку"}, this.credit ? 1 : 0, ix -> this.credit = ix == 1);
        }

        int months = BankService.TERMS[this.termIdx];
        if (this.credit) {
            y = this.label(g, y, "Срок — «месяцев» (платежей)");
            String[] terms = new String[BankService.TERMS.length];

            for (int i = 0; i < terms.length; i++) {
                terms[i] = String.valueOf(BankService.TERMS[i]);
            }

            y = this.segmented(g, y, terms, this.termIdx, ix -> this.termIdx = ix);
            y = this.label(g, y, "Платить каждые … дней");
            String[] per = new String[PERIODS.length];
            int sel = 0;

            for (int i = 0; i < per.length; i++) {
                per[i] = String.valueOf(PERIODS[i]);
                if (PERIODS[i] == this.period) {
                    sel = i;
                }
            }

            y = this.segmented(g, y, per, sel, ix -> this.period = PERIODS[ix]);
        }

        double disc = this.credit && this.packageCar >= 0 ? 0.05 : 0.0;
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        if (!this.credit) {
            lines.add("Цена: " + Cash.txt(price));
            colors.add(-14671580);
            lines.add("У вас: " + Cash.mine());
            colors.add(Cash.enough(price) ? -13730510 : -2937041);
        } else {
            BankService.Plan pl = BankService.plan(currency, price, months, disc);
            lines.add("Платёж: " + Cash.per(pl) + " × " + months);
            colors.add(-14671580);
            lines.add("Всего: " + Cash.txt(pl.total()) + " (+" + (Cash.price(pl.total()) - Cash.price(pl.price())) + ")");
            colors.add(-10525848);
            lines.add("Раз в " + this.period + " дн. · ставка " + Math.round(Math.max(0.0, BankService.rate(months) - disc) * 100.0) + "%");
            colors.add(-10525848);
            lines.add("Сразу ваше, платите потом");
            colors.add(-13730510);
        }

        int boxH = lines.size() * 11 + 8;
        round(g, 14, y, 148, boxH, -1, 4);
        this.item(g, this.credit ? BankService.plan(currency, price, months, disc).currency() : currency, 19, y + 5, 1.0F);

        for (int i = 0; i < lines.size(); i++) {
            this.fit(g, lines.get(i), 38, y + 5 + i * 11, 118, colors.get(i));
        }

        return y + boxH + 6;
    }

    private void drawCars(GuiGraphics g) {
        int y = this.beginPage(g, "Автосалон", -920588);
        y = this.para(g, "Машины можно купить сразу, в кредит или пакетом вместе с домом (в карточке дома).", 16, y, 144, -10525848, 99) + 4;

        for (CarType t : CarType.values()) {
            int cardH = 56;
            boolean hover = this.hovered(14, y, 148, cardH);
            round(g, 14, y, 148, cardH, hover ? -5138 : -1, 4);
            g.fillGradient(17, y + 3, 79, y + cardH - 3, -2234642, -4733745);
            this.drawCar(g, t, 17, y + 3, 62, cardH - 6, 210.0F);
            int tx = 83;
            int tw = 73;
            int ny = this.para(g, t.title, tx, y + 5, tw, -14671580, 2);
            this.fit(g, "до " + t.kmh() + " км/ч", tx, ny + 1, tw, -10525848);
            this.item(g, t.currency, tx, y + cardH - 18, 0.85F);
            this.fit(g, Cash.txt(t.price), tx + 16, y + cardH - 14, tw - 16, -14671580);
            int idx = t.ordinal();
            this.addHit(14, y, 148, cardH, () -> {
                this.carIndex = idx;
                this.resetPayment();
                this.open(PhoneScreen.Page.CAR_DETAIL);
            });
            y += cardH + 6;
        }

        this.endPage(g, y);
    }

    private void drawCarDetail(GuiGraphics g) {
        CarType t = CarType.byIndex(this.carIndex);
        int y = this.beginPage(g, t.title, -920588);
        g.fillGradient(14, y, 162, y + 80, -1840400, -5654330);
        g.fill(14, y + 70, 162, y + 80, -9602426);
        float spin = (float)(System.currentTimeMillis() % 12000L) / 12000.0F * 360.0F;
        this.drawCar(g, t, 14, y, 148, 80, spin);
        y += 86;
        y = this.para(g, t.description, 16, y, 144, -10525848, 99) + 2;
        y = this.stat(g, y, "Скорость", t.kmh() + " км/ч", t.maxSpeed / 1.2F);
        y = this.stat(g, y, "Разгон", "", t.accel / 0.032F);
        y = this.stat(g, y, "Проходимость", "", t == CarType.SUV ? 1.0F : (t == CarType.SPORT ? 0.35F : 0.6F));
        y += 2;
        y = this.paySection(g, y, t.price, t.currency, true);
        int months = this.credit ? BankService.TERMS[this.termIdx] : 0;
        y = this.bigButton(
            g,
            y,
            this.credit ? "Оформить автокредит" : "Купить за " + Cash.txt(t.price),
            this.credit ? -4684277 : -3790808,
            () -> ClientState.send("car", this.carIndex, months, this.period, false)
        );
        y = this.para(
            g, "Ключи — ПКМ по земле. В машине: вперёд (W или джойстик) — газ, назад — тормоз, в стороны — руль, Shift — выйти. Заезжает на блок, дороги не нужны.", 16, y, 144, -10525848, 99
        );
        this.endPage(g, y + 8);
    }

    private int stat(GuiGraphics g, int y, String name, String value, float frac) {
        this.fit(g, name, 16, y, 64, -14671580);
        int bx = 82;
        int bw = 78;
        g.fill(bx, y + 2, bx + bw, y + 6, -2433824);
        g.fill(bx, y + 2, bx + (int)(bw * Mth.clamp(frac, 0.05F, 1.0F)), y + 6, -3790808);
        if (!value.isEmpty()) {
            this.fit(g, value, bx, y + 8, bw, -10525848);
            return y + 19;
        } else {
            return y + 11;
        }
    }

    private void drawCar(GuiGraphics g, CarType t, int x, int y, int w, int h, float angle) {
        if (this.minecraft != null && this.minecraft.level != null) {
            try {
                CarEntity e = this.previewCars.computeIfAbsent(t, k -> ModEntities.car(k).create(this.minecraft.level, EntitySpawnReason.LOAD));
                if (e == null) {
                    return;
                }

                EntityRenderState st = this.minecraft.getEntityRenderDispatcher().getRenderer(e).createRenderState(e, 1.0F);
                if (st instanceof LivingEntityRenderState ls) {
                    ls.bodyRot = angle;
                    ls.yRot = 0.0F;
                    ls.xRot = 0.0F;
                }

                st.lightCoords = 15728880;
                st.shadowPieces.clear();
                st.outlineColor = 0;
                int x0 = this.ox + Math.round(x * this.scale);
                int y0 = this.oy + Math.round(y * this.scale);
                int x1 = this.ox + Math.round((x + w) * this.scale);
                int y1 = this.oy + Math.round((y + h) * this.scale);
                float s = Math.min(w / 4.4F, h / 2.6F) * this.scale;
                Quaternionf cam = new Quaternionf().rotateX(-0.38397244F);
                Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI).mul(cam);
                g.submitEntityRenderState(st, s, new Vector3f(0.0F, st.boundingBoxHeight / 2.0F, 0.0F), rot, cam, x0, y0, x1, y1);
            } catch (RuntimeException var17) {
            }
        }
    }

    private void drawBank(GuiGraphics g) {
        int y = this.beginPage(g, "Изумрудный банк", -920588);
        int half = 72;
        y = this.cardView(g, y, true);
        this.smallButton(g, 14, y, half, 20, "Кредит деньгами", -13730510, () -> {
            this.resetPayment();
            this.credit = true;
            this.open(PhoneScreen.Page.CASH);
        });
        this.smallButton(g, 18 + half, y, half, 20, "Товары", -8708190, () -> this.open(PhoneScreen.Page.SHOP));
        y += 26;
        int score = ClientState.data.has("credit") ? ClientState.data.get("credit").getAsInt() : 100;
        int scoreColor = score >= 65 ? -13730510 : (score >= 40 ? -874240 : -2937041);
        round(g, 14, y, 148, 38, -1, 4);
        String pts = score + "/100";
        this.fit(g, "Кредитная история", 20, y + 5, 136 - this.font.width(pts) - 4, -14671580);
        g.drawString(this.font, pts, 156 - this.font.width(pts), y + 5, scoreColor, false);
        g.fill(20, y + 17, 156, y + 21, -2039584);
        g.fill(20, y + 17, 20 + 136 * score / 100, y + 21, scoreColor);
        this.fit(
            g,
            score < 40 ? "Плохая — банк отказывает" : Seizure.grade(score).substring(0, 1).toUpperCase() + Seizure.grade(score).substring(1),
            20,
            y + 25,
            136,
            scoreColor
        );
        y += 44;
        JsonArray loans = arr("loans");
        if (loans.isEmpty()) {
            y = this.emptyNote(g, y, "Кредитов нет. Дом, машину, деньги и вещи можно взять в рассрочку.");
        }

        for (JsonElement e : loans) {
            JsonObject l = e.getAsJsonObject();
            boolean closed = l.get("closed").getAsBoolean();
            int cur = l.get("cur").getAsInt();
            long left = left(l);
            boolean overdue = !closed && left < 0L;
            long seizeIn = l.has("seizeIn") ? l.get("seizeIn").getAsLong() : -1L;
            boolean seizeLine = overdue && seizeIn >= 0L;
            int cardH = closed ? 34 : (seizeLine ? 98 : 86);
            round(g, 14, y, 148, cardH, overdue ? -5138 : -1, 4);
            this.fit(g, l.get("house").getAsString(), 20, y + 6, closed ? 82 : 136, -14671580);
            int made = l.get("made").getAsInt();
            int total = l.get("total").getAsInt();
            g.fill(20, y + 18, 156, y + 22, -2039584);
            g.fill(20, y + 18, 20 + 136 * made / Math.max(1, total), y + 22, closed ? -13730510 : -874240);
            this.fit(g, "Выплачено " + made + "/" + total + (closed ? "" : " · долг " + Cash.txt(l.get("payoff").getAsInt())), 20, y + 24, 136, -10525848);
            if (closed) {
                this.fit(g, "Погашен ✔", 108, y + 6, 48, -13730510);
                y += cardH + 6;
            } else {
                int due = l.get("due").getAsInt();
                this.item(g, cur, 20, y + 33, 0.7F);
                this.fit(g, "Платёж " + Cash.txt(due) + " · раз в " + l.get("period").getAsInt() + " дн.", 34, y + 35, 122, -14671580);
                if (overdue) {
                    int pen = l.get("penalty").getAsInt();
                    this.fit(g, "Просрочка " + duration(-left) + (pen > 0 ? ", пеня " + Cash.txt(pen) : ""), 20, y + 46, 136, -2937041);
                } else {
                    this.fit(g, "Следующий — через " + duration(left), 20, y + 46, 136, -10525848);
                }

                int by = y + 60;
                if (seizeLine) {
                    this.fit(g, "⚠ Изъятие " + (seizeIn > 0L ? "через " + duration(seizeIn) : "— при визите коллектора"), 20, y + 58, 136, -2937041);
                    by += 12;
                }

                int id = l.get("id").getAsInt();
                int bh = 66;
                this.smallButton(g, 20, by, bh, 18, "Оплатить " + Cash.price(due), -13730510, () -> ClientState.send("pay", id, 0, 0, false));
                this.smallButton(g, 24 + bh, by, bh, 18, "Всё сразу", -12232092, () -> ClientState.send("payoff", id, 0, 0, false));
                y += cardH + 6;
            }
        }

        y = this.para(
            g,
            "Просрочка — пеня 10% в день и визит коллектора (один на каждый просроченный кредит). Через 4 дня просрочки банк изымает дом — он станет чужим, входить нельзя. Вещи в кредит забирают через 1–2 дня, мебель — даже поставленную, машину — через 2 дня. Накануне коллектор предупреждает. Просрочки и изъятия портят кредитную историю: ниже 40 банк отказывает. Она восстанавливается сама и от платежей вовремя. Одновременно можно иметь до 4 кредитов.",
            16,
            y + 2,
            144,
            -10525848,
            99
        );
        this.endPage(g, y + 8);
    }

    /** Банковская карта: сколько на счёте, наличными и в талерах. */
    private int cardView(GuiGraphics g, int y, boolean link) {
        round(g, 14, y, 148, 62, -15238066, 6);
        round(g, 14, y + 40, 148, 22, -15708116, 6);
        g.fill(22, y + 14, 34, y + 22, -2640576);
        g.fill(22, y + 17, 34, y + 18, -6388474);
        g.fill(27, y + 14, 28, y + 22, -6388474);
        this.fit(g, "ИЗУМРУДНЫЙ БАНК", 40, y + 6, 112, -5970228);
        g.pose().pushMatrix();
        g.pose().translate(40.0F, y + 16.0F);
        g.pose().scale(1.6F, 1.6F);
        String sum = Cash.fmt(Cash.num("card")) + " " + com.mavmavcat.domkredit.bank.Wallet.SIGN;
        if (!offPhone(y + 16, 16)) {
            g.drawString(this.font, sum, 0, 0, -1, false);
        }

        g.pose().popMatrix();
        this.fit(g, "Наличные " + Cash.fmt(Cash.num("cash")) + " " + com.mavmavcat.domkredit.bank.Wallet.SIGN, 20, y + 43, 70, -1);
        this.fit(g, "Талеры " + Cash.fmt(Cash.num("taler") + Cash.num("tcash")) + " " + com.mavmavcat.domkredit.bank.Wallet.TSIGN, 94, y + 43, 62, -4128832);
        this.fit(g, "Руды на " + Cash.fmt(Cash.num("ore")) + " " + com.mavmavcat.domkredit.bank.Wallet.SIGN, 20, y + 52, 130, -1140850689);
        if (link) {
            this.text(g, "›", 152, y + 20, -1, false);
            this.addHit(14, y, 148, 62, () -> this.open(PhoneScreen.Page.WALLET));
            y = this.bigButton(g, y + 68, "Обмен, наличные, история", -15374912, () -> this.open(PhoneScreen.Page.WALLET));
            return y;
        }

        return y + 68;
    }

    /** Карта и обмен: наличные, талеры по курсу, руда и последние операции. */
    private void drawWallet(GuiGraphics g) {
        String ks = " " + com.mavmavcat.domkredit.bank.Wallet.SIGN;
        String ts = " " + com.mavmavcat.domkredit.bank.Wallet.TSIGN;
        int y = this.cardView(g, this.beginPage(g, "Карта и обмен", -920588), false);
        int half = 72;
        y = this.label(g, y, "Наличные кредо");
        y = this.qtyStepper(g, y, this.cashOut, 64000, v -> this.cashOut = v);
        int out = this.cashOut;
        this.smallButton(g, 14, y, half, 18, "Снять " + out, Cash.num("card") >= out ? -13730510 : -5197648, () -> ClientState.send("wallet", 1, out, 0, 0, false));
        this.smallButton(g, 18 + half, y, half, 18, "Внести всё", -12232092, () -> ClientState.send("wallet", 2, 0, 0, 0, false));
        y += 26;
        y = this.label(g, y, "Талеры · 1" + ts + " = " + String.format(java.util.Locale.ROOT, "%.2f", Cash.rate()) + ks);
        y = this.qtyStepper(g, y, this.talerQty, 6400, v -> this.talerQty = v);
        int t = this.talerQty;
        int cost = Cash.talerCost(t);
        this.smallButton(g, 14, y, 148, 18, "Купить " + t + ts + " за " + cost + ks, Cash.num("able") >= cost ? -15374912 : -5197648, () -> ClientState.send("wallet", 6, t, 0, 0, false));
        y += 22;
        int have = Cash.num("taler") + Cash.num("tcash");
        this.smallButton(g, 14, y, 148, 18, "Продать " + t + ts + " за " + Cash.talerWorth(t) + ks, have >= t ? -13730510 : -5197648, () -> ClientState.send("wallet", 7, t, 0, 0, false));
        y += 22;
        this.smallButton(g, 14, y, half, 18, "Продать все", have > 0 ? -13730510 : -5197648, () -> ClientState.send("wallet", 7, -1, 0, 0, false));
        this.smallButton(g, 18 + half, y, half, 18, "Снять талеры", Cash.num("taler") > 0 ? -12232092 : -5197648, () -> ClientState.send("wallet", 3, 0, 0, 0, false));
        y += 22;
        y = this.para(g, "Обменять можно заранее, перед поездкой. В Штайнбурге цены в телефоне сами станут в талерах.", 16, y, 144, -10525848, 99) + 6;
        y = this.label(g, y, "Руда — товар, деньги за неё — сразу на карту");
        JsonArray inv = arr("have");
        for (int ore : BANK_ORES) {
            int n = inv.size() > ore ? inv.get(ore).getAsInt() : 0;
            round(g, 14, y, 148, 20, -1, 4);
            this.item(g, ore, 18, y + 2, 1.0F);
            this.fit(g, "×" + n + " · по " + BankService.COPPER_VALUE[ore] + ks, 38, y + 6, 66, n > 0 ? -14671580 : -10525848);
            this.smallButton(g, 106, y + 2, 52, 16, n > 0 ? "+" + n * BankService.COPPER_VALUE[ore] : "нет", n > 0 ? -13730510 : -5197648, () -> ClientState.send("wallet", 4, ore, -1, 0, false));
            y += 23;
        }

        y = this.bigButton(g, y, "Продать всю руду: +" + Cash.num("ore") + ks, Cash.num("ore") > 0 ? -13730510 : -5197648, () -> ClientState.send("wallet", 4, -1, -1, 0, false));
        y = this.label(g, y, "Купить руду у банка (для крафта)");
        round(g, 14, y, 148, 22, -1, 4);
        y = this.oreRow(g, y + 3, this.swapTo, i -> this.swapTo = i) + 2;
        y = this.qtyStepper(g, y, this.swapAmount, 640, v -> this.swapAmount = v);
        int ore = this.swapTo;
        int amount = this.swapAmount;
        int price = (int)Math.ceil((double)amount * BankService.COPPER_VALUE[ore] * (1.0 + com.mavmavcat.domkredit.bank.Wallet.ORE_SELL) - 1.0E-9);
        y = this.bigButton(g, y, "Купить " + amount + " за " + price + ks, Cash.num("card") + Cash.num("cash") >= price ? -4684277 : -5197648, () -> ClientState.send("wallet", 5, ore, amount, 0, false));
        boolean auto = Cash.flag("auto");
        y = this.bigButton(g, y, auto ? "Изумруд при оплате: ВКЛ" : "Изумруд при оплате: ВЫКЛ", auto ? -13730510 : -6381922, () -> ClientState.send("wallet", 8, 0, 0, 0, false));
        y = this.para(
                g,
                "Платят только кредо, а в Штайнбурге — талерами: медь, железо и золото в оплату не берут, их сначала продают банку. Если включено и на карте не хватает, банк сам купит у вас алмаз или изумруд: спишется только сумма покупки, остаток — на карту. Незерит (" + (int)Coin.ORE_VALUE[5] + ks + ") принимает только биржа «Крипта».",
                16, y, 144, -10525848, 99
            )
            + 6;
        JsonObject m = Cash.data();
        JsonArray log = m.has("log") ? m.getAsJsonArray("log") : new JsonArray();
        if (!log.isEmpty()) {
            y = this.label(g, y, "Последние операции");
            for (JsonElement e : log) {
                String line = e.getAsString();
                this.fit(g, line, 18, y, 140, line.startsWith("+") ? -13730510 : -10525848);
                y += 11;
            }
        }

        this.endPage(g, y + 8);
    }

    private int oreRow(GuiGraphics g, int y, int selected, PhoneScreen.IntAction action) {
        int colW = 27;

        for (int i = 0; i < 5; i++) {
            int ore = BANK_ORES[i];
            int x = 20 + i * colW;
            if (ore == selected) {
                round(g, x + 1, y - 1, colW - 2, 18, -3132, 3);
            } else if (this.hovered(x, y, colW, 16)) {
                round(g, x + 1, y - 1, colW - 2, 18, -920588, 3);
            }

            this.item(g, ore, x + colW / 2 - 7, y, 0.9F);
            int o = ore;
            this.addHit(x, y - 1, colW, 18, () -> action.run(o));
        }

        return y + 20;
    }

    private void drawTaxi(GuiGraphics g) {
        int y = this.beginPage(g, "Такси «Шашечки»", -1046);
        JsonObject t = obj("taxi");
        int state = t.has("state") ? t.get("state").getAsInt() : -1;
        int fare = t.has("fare") ? t.get("fare").getAsInt() : 9;
        if (state < 0) {
            y = this.shut(g, y, "TAXI");
            round(g, 14, y, 148, 40, -540134, 5);
            pixelArt(g, ICON_TAXI, 20, y + 7, 3, -15000805);
            this.fit(g, "Поездка — " + Cash.txt(fare), 56, y + 9, 100, -15000805);
            this.fit(g, "в любое из четырёх мест", 56, y + 21, 100, -10729984);
            y += 46;
            y = this.para(
                    g,
                    "Жёлтое такси подъедет к вашему дому (или прямо к вам), водитель напишет в чат. Сядьте в машину и выберите, куда ехать:",
                    16,
                    y,
                    144,
                    -10525848,
                    99
                )
                + 3;

            for (int i = 0; i < TAXI_DEST.length; i++) {
                round(g, 16, y, 16, 16, -13948114, 3);
                pixelArt(g, destIcon(i), 19, y + 3, 1, -540134);
                this.fit(g, TAXI_DEST[i], 36, y, 124, -14671580);
                this.fit(g, TAXI_DEST_SUB[i], 36, y + 9, 124, -10525848);
                y += 20;
            }

            JsonArray places = t.has("places") ? t.getAsJsonArray("places") : new JsonArray();
            if (!places.isEmpty()) {
                y = this.para(
                    g,
                    "…и в любое из " + places.size() + " мест на карте навигатора (кемпинги, озёра, смотровые, деревни) — по той же цене.",
                    16,
                    y + 2,
                    144,
                    -10525848,
                    99
                );
            }

            y = this.label(g, y + 6, "Оплата");
            y = this.segmented(g, y, new String[]{"На сайте", "Водителю"}, this.taxiPrepaid ? 0 : 1, i -> this.taxiPrepaid = i == 0);
            y = this.bigButton(g, y, "Вызвать такси", -13948114, () -> ClientState.send("taxi_order", 0, 0, 0, this.taxiPrepaid));
            this.endPage(g, y);
        } else {
            String driver = t.has("driver") ? t.get("driver").getAsString() : "";
            boolean prepaid = t.has("prepaid") && t.get("prepaid").getAsBoolean();
            boolean paid = t.has("paid") && t.get("paid").getAsBoolean();
            long eta = Math.max(0L, (t.has("eta") ? t.get("eta").getAsLong() : 0L) - ClientState.elapsed());
            long wait = Math.max(0L, (t.has("wait") ? t.get("wait").getAsLong() : 0L) - ClientState.elapsed());

            String head = switch (state) {
                case 0 -> "Водитель " + driver + " едет к вам";
                case 1 -> "Такси подъезжает…";
                case 2 -> "Такси на месте!";
                case 3 -> "Куда едем?";
                case 4 -> "В пути…";
                default -> "Приехали!";
            };

            String sub = switch (state) {
                case 0 -> "будет через " + Math.max(1L, eta / 20L) + " сек.";
                case 1 -> "водитель " + driver + " паркуется";
                case 2 -> "ждёт ещё " + wait / 1200L + ":" + String.format("%02d", wait / 20L % 60L) + " · ПКМ по машине — сесть";
                case 3 -> "выберите место ниже";
                default -> "водитель " + driver;
            };
            round(g, 14, y, 148, 40, -540134, 5);
            pixelArt(g, ICON_TAXI, 20, y + 7, 3, -15000805);
            this.fit(g, head, 56, y + 7, 100, -15000805);
            this.fit(g, sub, 56, y + 19, 100, -10729984);
            this.fit(g, prepaid ? "Оплачено на сайте" : (paid ? "Оплачено водителю" : "Оплата водителю: " + Cash.txt(fare) + "."), 56, y + 29, 100, -10729984);
            y += 46;
            if (state == 3) {
                for (int i = 0; i < TAXI_DEST.length; i++) {
                    boolean hover = this.hovered(14, y, 148, 30);
                    round(g, 14, y, 148, 30, hover ? -3917 : -1, 4);
                    round(g, 17, y + 4, 22, 22, -13948114, 4);
                    pixelArt(g, destIcon(i), 18, y + 5, 2, -540134);
                    this.fit(g, TAXI_DEST[i], 44, y + 5, 110, -14671580);
                    this.fit(g, TAXI_DEST_SUB[i], 44, y + 17, 110, -10525848);
                    int dest = i;
                    this.addHit(14, y, 148, 30, () -> ClientState.send("taxi_go", dest, 0, 0, false));
                    y += 34;
                }

                JsonArray places = t.has("places") ? t.getAsJsonArray("places") : new JsonArray();
                if (!places.isEmpty()) {
                    y = this.label(g, y + 2, "Места на карте");
                    List<JsonObject> list = new ArrayList<>();

                    for (JsonElement e : places) {
                        list.add(e.getAsJsonObject());
                    }

                    list.sort(Comparator.comparingInt(o -> o.get("dist").getAsInt()));

                    for (JsonObject pl : list) {
                        boolean hover = this.hovered(14, y, 148, 22);
                        round(g, 14, y, 148, 22, hover ? -3917 : -1, 4);
                        round(g, 17, y + 3, 16, 16, -13948114, 3);
                        pixelArt(g, placeIcon(pl.get("type").getAsInt()), 20, y + 6, 1, -540134);
                        this.fit(g, pl.get("name").getAsString(), 37, y + 3, 118, -14671580);
                        this.fit(g, "≈ " + Gps.fmt(pl.get("dist").getAsInt()) + " по прямой", 37, y + 12, 118, -10525848);
                        int id = pl.get("id").getAsInt();
                        this.addHit(14, y, 148, 22, () -> ClientState.send("taxi_go", 1000 + id, 0, 0, false));
                        y += 25;
                    }
                }

                y = this.para(g, "Дорогу не видно: экран потемнеет — и вы уже на месте. Выйти из машины — Shift.", 16, y + 2, 144, -10525848, 99);
            } else if (state <= 2) {
                y = this.para(
                        g,
                        state == 2
                            ? "Подойдите к жёлтой машине с шашечками и нажмите по ней ПКМ. Водитель ждёт 3 минуты."
                            : "Машина приедет к входу в ваш дом, если вы дома, или прямо к вам.",
                        16,
                        y,
                        144,
                        -10525848,
                        99
                    )
                    + 4;
                y = this.bigButton(g, y, "Отменить заказ", -7508381, () -> ClientState.send("taxi_cancel", 0, 0, 0, false));
            }

            this.endPage(g, y);
        }
    }

    private void drawMetro(GuiGraphics g) {
        int y = this.beginPage(g, "Метро · Кольцевая линия", -527630);
        JsonObject m = obj("metro");
        String state = m.has("state") ? m.get("state").getAsString() : "planning";
        boolean open = state.equals("open");
        int fare = m.has("fare") ? m.get("fare").getAsInt() : 4;
        MetroLine line = MetroClient.line;
        JsonArray stations = m.has("stations") ? m.getAsJsonArray("stations") : new JsonArray();
        round(g, 14, y, 148, 40, -3790808, 5);
        pixelArt(g, ICON_METRO, 20, y + 5, 3, -1);
        this.fit(g, stations.isEmpty() ? "Метро" : stations.size() + " станций по кругу", 56, y + 7, 100, -1);
        this.fit(g, "Проезд — " + Cash.txt(fare) + " с карты", 56, y + 19, 100, -10538);
        this.fit(g, "поезда в обе стороны", 56, y + 29, 100, -10538);
        y += 46;
        if (!open) {
            String msg = switch (state) {
                case "off" -> "Метро выключено в настройках (config/domkredit-roads.json, «metro»).";
                case "fail" -> "Метро здесь не построить: " + (m.has("why") ? m.get("why").getAsString() : "мало мест");
                case "building" -> "Метро строится — тоннели прокладывают по всей линии. Откроемся, когда всё будет готово.";
                default -> "Метро проектируют: линию проложат под теми же местами, что и дороги.";
            };
            if (state.equals("building")) {
                int pr = m.has("progress") ? m.get("progress").getAsInt() : 0;
                round(g, 16, y, 144, 10, -2042154, 4);
                round(g, 16, y, Math.max(6, 144 * pr / 100), 10, -3790808, 4);
                y += 13;
                this.fit(g, "Построено " + pr + "%", 16, y, 144, -14671580);
                y += 11;
            }

            y = this.para(g, msg, 16, y, 144, -10525848, 99) + 4;
        }

        Minecraft mc = Minecraft.getInstance();
        if (line != null && mc.level != null && mc.player != null && line.stations.length == stations.size() && stations.size() > 0) {
            double time = MetroClock.metroNow(mc.level.getGameTime());
            int ns = line.stations.length;
            int near = nearestMetro(stations, mc);
            JsonObject so = stations.get(near).getAsJsonObject();
            double nd = Math.hypot(so.get("x").getAsInt() - mc.player.getX(), so.get("z").getAsInt() - mc.player.getZ());
            int cx = 88;
            int cy = y + 50;
            int r = 40;

            for (int a = 0; a < 120; a++) {
                double t0 = a * Math.PI * 2.0 / 120.0;
                int px = cx + (int)Math.round(Math.cos(t0) * r);
                int py = cy + (int)Math.round(Math.sin(t0) * r);
                g.fill(px - 1, py - 1, px + 1, py + 1, -3790808);
            }

            if (open) {
                for (int d = 0; d < 2; d++) {
                    for (int j = 0; j < line.tracks[d].trains; j++) {
                        double[] b = line.between(d, line.state(d, j, time).head());
                        double a0 = schemeAngle((int)b[0], ns);
                        double step = (Math.PI * 2) / ns * ((int)b[1] == ((int)b[0] + 1) % ns ? 1 : -1);
                        double ang = a0 + step * b[2];
                        int rr = d == 0 ? r - 6 : r + 6;
                        int px = cx + (int)Math.round(Math.cos(ang) * rr);
                        int py = cy + (int)Math.round(Math.sin(ang) * rr);
                        g.fill(px - 2, py - 2, px + 2, py + 2, d == 0 ? -15374912 : -13730510);
                    }
                }
            }

            for (int i = 0; i < ns; i++) {
                double ang = schemeAngle(i, ns);
                int px = cx + (int)Math.round(Math.cos(ang) * r);
                int py = cy + (int)Math.round(Math.sin(ang) * r);
                round(g, px - 4, py - 4, 8, 8, i == near ? -14671580 : -1, 3);
                round(g, px - 2, py - 2, 4, 4, -3790808, 1);
            }

            this.centerFit(g, "«" + line.stations[near].name + "»", cy - 4, -14671580);
            y = cy + r + 10;
            if (open) {
                this.fit(g, "■ по часовой", 18, y, 66, -15374912);
                this.fit(g, "■ против часовой", 84, y, 72, -13730510);
                y += 13;
            }

            int card = open ? 54 : 32;
            round(g, 14, y, 148, card, -1, 4);
            this.fit(g, "Ближайшая станция «" + line.stations[near].name + "»", 20, y + 5, 136, -14671580);
            this.fit(g, "вход ≈ " + Gps.fmt((float)nd) + " от вас", 20, y + 16, 136, -10525848);
            if (open) {
                int yy = y + 27;

                for (int d = 0; d < 2; d++) {
                    String next = line.stations[line.nextStation(d, near)].name;
                    double wait = line.nextArrival(d, near, time);
                    this.fit(
                        g, "→ " + next + ": " + (wait <= 0.0 ? "посадка" : "через " + MetroService.clock(wait)), 20, yy, 136, d == 0 ? -15374912 : -13730510
                    );
                    yy += 11;
                }
            }

            y += card + 4;
            int sx = so.get("x").getAsInt();
            int sz = so.get("z").getAsInt();
            String sname = "Метро «" + line.stations[near].name + "»";
            y = this.bigButton(g, y, "Маршрут до входа в метро", -14716965, () -> {
                Gps.startOffroad(sx, sz, sname);
                ClientState.toast = "Навигатор ведёт ко входу: " + sname + ".";
                ClientState.toastUntil = System.currentTimeMillis() + 3000L;
            });
            y = this.label(g, y + 4, "Станции и время в пути");

            for (int i = 0; i < ns; i++) {
                double cw = line.travel(0, near, i);
                double ccw = line.travel(1, near, i);
                String sub = i == near
                    ? "вы рядом"
                    : "≈ " + Math.max(1L, Math.round(Math.min(cw, ccw) / 60.0)) + " мин · " + (cw <= ccw ? "по часовой" : "против часовой");
                round(g, 14, y, 148, 20, i == near ? -5655 : -1, 3);
                round(g, 18, y + 6, 8, 8, -3790808, 3);
                this.fit(g, line.stations[i].name, 30, y + 2, 126, -14671580);
                this.fit(g, sub, 30, y + 11, 126, -10525848);
                y += 22;
            }
        }

        y = this.para(
                g,
                "Вход — турникет в вестибюле: ПКМ по нему, "
                    + Cash.txt(fare)
                    + " с карты (выход свободный). В вагон — ПКМ, пока двери открыты: у дверей встанете, у скамейки сядете; сидя Shift — встать. Выйти — Shift на станции, когда откроются двери. Поезда ходят по расписанию весь день.",
                16,
                y + 4,
                144,
                -10525848,
                99
            )
            + 4;
        this.endPage(g, y);
    }

    private static int msgUnread(JsonObject msg, int c) {
        if (!msg.has("posts")) {
            return 0;
        }

        int n = 0;

        for (JsonElement e : msg.getAsJsonArray("posts")) {
            JsonObject q = e.getAsJsonObject();
            int ch = q.get("c").getAsInt();
            if ((c < 0 || ch == c) && q.get("id").getAsLong() > MSG_SEEN.getOrDefault(ch, 0L)) {
                n++;
            }
        }

        return n;
    }

    private static String msgTime(long t) {
        long day = Math.floorDiv(t, 24000) + 1L;
        long tod = Math.floorMod(t, 24000);
        long h = (tod / 1000L + 6L) % 24L;
        long m = tod % 1000L * 60L / 1000L;
        return String.format(Locale.ROOT, "день %d, %02d:%02d", day, h, m);
    }

    private void drawMsg(GuiGraphics g) {
        JsonObject msg = obj("msg");
        JsonArray chans = msg.has("channels") ? msg.getAsJsonArray("channels") : new JsonArray();
        JsonArray posts = msg.has("posts") ? msg.getAsJsonArray("posts") : new JsonArray();
        String app = msg.has("name") ? msg.get("name").getAsString() : "Голубятня";
        boolean online = !msg.has("online") || msg.get("online").getAsBoolean();
        if (this.msgChannel >= chans.size()) {
            this.msgChannel = -1;
        }

        if (this.msgChannel < 0) {
            this.msgViewed = -1;
            int y = this.beginPage(g, app, -1051656);
            if (!online) {
                round(g, 14, y, 148, 18, -8014, 4);
                this.fit(g, "Нет сети — новые посты не загружаются", 20, y + 5, 136, -7517440);
                y += 24;
            }

            for (int i = 0; i < chans.size(); i++) {
                JsonObject ch = chans.get(i).getAsJsonObject();
                boolean sub = ch.get("sub").getAsBoolean();
                JsonObject last = null;

                for (JsonElement e : posts) {
                    if (e.getAsJsonObject().get("c").getAsInt() == i) {
                        last = e.getAsJsonObject();
                        break;
                    }
                }

                int unread = sub ? msgUnread(msg, i) : 0;
                boolean hover = this.hovered(14, y, 148, 40);
                round(g, 14, y, 148, 40, hover ? -1839880 : -1, 5);
                round(g, 18, y + 6, 16, 16, sub ? -12746794 : -5195580, 8);
                this.centerIn(g, ch.get("name").getAsString().substring(0, 1), 18, 34, y + 10, -1);
                this.fit(g, ch.get("name").getAsString() + (ch.get("notify").getAsBoolean() && sub ? " \ud83d\udd14" : ""), 39, y + 6, 98, -14671580);
                this.fit(g, !sub ? "Вы отписаны" : (last == null ? ch.get("about").getAsString() : last.get("text").getAsString()), 39, y + 18, 114, -10525848);
                if (last != null && sub) {
                    this.fit(g, msgTime(last.get("t").getAsLong()), 39, y + 28, 114, -6643546);
                }

                if (unread > 0) {
                    String u = unread > 99 ? "99+" : String.valueOf(unread);
                    int w = Math.max(12, this.font.width(u) + 6);
                    round(g, 158 - w, y + 6, w, 11, -12746794, 5);
                    this.centerIn(g, u, 158 - w, 158, y + 8, -1);
                }

                int idx = i;
                this.addHit(14, y, 148, 40, () -> {
                    this.msgChannel = idx;
                    this.scroll = 0.0F;
                });
                y += 46;
            }

            if (chans.isEmpty()) {
                y = this.emptyNote(g, y, "Каналы загружаются…");
            }

            this.endPage(g, y + 4);
        } else {
            int chIdx = this.msgChannel;
            JsonObject ch = chans.get(chIdx).getAsJsonObject();
            boolean sub = ch.get("sub").getAsBoolean();
            boolean notify = ch.get("notify").getAsBoolean();
            int y = this.beginPage(g, ch.get("name").getAsString(), -1051656);
            this.fit(g, ch.get("about").getAsString(), 16, y, 144, -10525848);
            y += 12;
            int bw = 47;
            this.smallButton(g, 14, y, bw, 14, "‹ Каналы", -12746794, () -> {
                this.msgChannel = -1;
                this.scroll = 0.0F;
            });
            this.smallButton(
                g, 17 + bw, y, bw, 14, sub ? "Отписаться" : "Подписаться", sub ? -6643546 : -13730510, () -> ClientState.send("msg_act", 0, chIdx, 0, false)
            );
            this.smallButton(
                g,
                20 + 2 * bw,
                y,
                bw,
                14,
                notify ? "Увед.: вкл" : "Увед.: выкл",
                notify ? -1542626 : -6643546,
                () -> ClientState.send("msg_act", 1, chIdx, 0, false)
            );
            y += 20;
            if (!online) {
                this.fit(g, "Нет сети — новые посты не загружаются", 16, y, 144, -7517440);
                y += 12;
            }

            if (!sub) {
                y = this.emptyNote(g, y, "Вы отписаны от канала. Подпишитесь, чтобы видеть посты.");
                this.endPage(g, y + 4);
            } else {
                String pinned = ch.has("pinned") ? ch.get("pinned").getAsString() : "";
                if (!pinned.isEmpty()) {
                    List<FormattedCharSequence> pl = this.font.split(Component.literal(pinned), 132);
                    int h = pl.size() * 10 + 8;
                    round(g, 14, y, 148, h, -1823, 5);
                    int ty = y + 4;

                    for (FormattedCharSequence l : pl) {
                        g.drawString(this.font, l, 20, ty, -9614336, false);
                        ty += 10;
                    }

                    y += h + 5;
                }

                if (this.msgViewed != chIdx) {
                    this.msgViewed = chIdx;
                    ClientState.send("msg_act", 3, chIdx, 0, false);
                }

                long newest = MSG_SEEN.getOrDefault(chIdx, 0L);
                int shown = 0;
                String[] reacts = new String[]{"▲", "!", "▼"};

                for (JsonElement e : posts) {
                    JsonObject q = e.getAsJsonObject();
                    if (q.get("c").getAsInt() == chIdx) {
                        long id = q.get("id").getAsLong();
                        newest = Math.max(newest, id);
                        List<FormattedCharSequence> lines = this.font.split(Component.literal(q.get("text").getAsString()), 132);
                        int h = 16 + lines.size() * 10 + 18;
                        round(g, 14, y, 148, h, -1, 5);
                        this.fit(g, msgTime(q.get("t").getAsLong()), 20, y + 5, 90, -6643546);
                        String views = "просм. " + q.get("views").getAsInt();
                        g.drawString(this.font, views, 158 - this.font.width(views), y + 5, -6643546, false);
                        int ty = y + 16;

                        for (FormattedCharSequence l : lines) {
                            g.drawString(this.font, l, 20, ty, -14671580, false);
                            ty += 10;
                        }

                        JsonArray r = q.getAsJsonArray("r");
                        int my = q.get("my").getAsInt();

                        for (int k = 0; k < 3; k++) {
                            int kind = k;
                            int rx = 20 + k * 40;
                            this.smallButton(
                                g,
                                rx,
                                ty + 2,
                                36,
                                12,
                                reacts[k] + " " + r.get(k).getAsInt(),
                                my == k ? -12746794 : -5195580,
                                () -> ClientState.send("msg_act", 2, (int)id, kind, false)
                            );
                        }

                        y += h + 5;
                        shown++;
                    }
                }

                MSG_SEEN.put(chIdx, newest);
                if (shown == 0) {
                    y = this.emptyNote(g, y, "Постов пока нет — канал обновится, когда что-то случится.");
                }

                this.endPage(g, y + 4);
            }
        }
    }

    private void drawBorder(GuiGraphics g) {
        JsonObject b = obj("border");
        int stage = b.has("stage") ? b.get("stage").getAsInt() : 0;
        int y = this.beginPage(g, stage >= 3 ? "Таможенный контроль" : "Пограничный контроль", -920328);
        if (stage == 0) {
            y = this.emptyNote(g, y, "Сейчас проверки нет. Она будет в поезде на пограничной станции.");
            this.endPage(g, y + 4);
        } else {
            boolean entry = b.get("dir").getAsInt() == 0;
            round(g, 14, y, 148, 58, -1, 5);
            this.fit(g, entry ? "Въезд: " + b.get("country").getAsString() : "Выезд домой", 20, y + 5, 136, -14796193);
            this.fit(g, "Паспорт: " + b.get("passport").getAsString(), 20, y + 17, 136, -14671580);
            this.fit(g, "Виза: " + b.get("visa").getAsString(), 20, y + 28, 136, -14671580);
            String ban = b.get("ban").getAsString();
            this.fit(g, "Запрет въезда: " + ban, 20, y + 39, 136, "нет".equals(ban) ? -10525848 : -2937041);
            y += 64;
            if (stage == 1) {
                y = this.bigButton(g, y, "Предъявить документы", -14796193, () -> ClientState.send("border_show", 0, 0, 0, false));
                y = this.para(g, "Пограничник ждёт. Не предъявите — к концу стоянки проверят сами.", 16, y, 144, -10525848, 4);
                this.endPage(g, y + 4);
            } else {
                String result = b.get("result").getAsString();
                if (!result.isEmpty()) {
                    List<FormattedCharSequence> rl = this.font.split(Component.literal(result), 132);
                    int h = rl.size() * 10 + 8;
                    boolean bad = result.startsWith("Во въезде") || result.contains("депортац") || result.contains("Просрочка");
                    round(g, 14, y, 148, h, bad ? -5138 : -1509911, 5);
                    int ty = y + 4;

                    for (FormattedCharSequence l : rl) {
                        g.drawString(this.font, l, 20, ty, bad ? -2937041 : -13730510, false);
                        ty += 10;
                    }

                    y += h + 6;
                }

                if (stage == 2) {
                    y = this.para(g, "Паспортный контроль пройден. Дальше по вагону идёт таможенник.", 16, y, 144, -10525848, 4);
                    this.endPage(g, y + 4);
                } else {
                    JsonArray rows = b.getAsJsonArray("rows");
                    round(g, 14, y, 148, 14 + rows.size() * 12, -1, 5);
                    this.fit(g, "Что везёте / лимит без декларации", 20, y + 4, 136, -14796193);
                    int ry = y + 16;

                    for (JsonElement e : rows) {
                        JsonObject r = e.getAsJsonObject();
                        int have = r.get("have").getAsInt();
                        int lim = r.get("limit").getAsInt();
                        this.fit(g, r.get("name").getAsString() + ": " + have + " / " + lim, 20, ry, 136, have > lim ? -2937041 : -14671580);
                        ry += 12;
                    }

                    y += 20 + rows.size() * 12;
                    int banned = b.get("banned").getAsInt();
                    if (banned > 0) {
                        this.fit(g, "Запрещено к ввозу: " + banned + " шт. — изымут", 18, y, 136, -2937041);
                        y += 12;
                    }

                    int duty = b.get("duty").getAsInt();
                    if (stage == 3) {
                        if (duty > 0) {
                            y = this.bigButton(
                                g, y, "Задекларировать: пошлина " + Cash.txt(duty), -14796193, () -> ClientState.send("border_declare", 0, 0, 0, true)
                            );
                        }

                        y = this.bigButton(g, y, "Нечего декларировать", -10453621, () -> ClientState.send("border_declare", 0, 0, 0, false));
                        y = this.para(g, "Сверх лимита без декларации — риск досмотра: штраф, конфискация излишка и запись в Дії.", 16, y, 144, -10525848, 5);
                    } else {
                        String cus = b.get("customs").getAsString();
                        if (!cus.isEmpty()) {
                            y = this.para(g, cus, 16, y + 2, 144, -14671580, 8) + 4;
                        }
                    }

                    this.endPage(g, y + 4);
                }
            }
        }
    }

    /** «Эльдария.Онлайн»: работа в Штайнбурге, ВНЖ, гражданство, экзамен, расчётные листки. */
    private void drawEldaria(GuiGraphics g) {
        JsonObject e = obj("eld");
        int y = this.beginPage(g, "Эльдария.Онлайн", -1641478);
        if (!e.has("status")) {
            y = this.emptyNote(g, y, "Нет связи с порталом Эльдарии.");
            this.endPage(g, y);
            return;
        }

        boolean inCity = e.get("inCity").getAsBoolean();
        boolean hall = e.get("townHall").getAsBoolean();
        String city = e.get("city").getAsString();
        round(g, 14, y, 148, 40, -15054702, 5);
        this.fit(g, "Статус: " + e.get("status").getAsString(), 20, y + 5, 136, -1);
        this.fit(g, "Налог с зарплаты: " + e.get("tax").getAsLong() + " %", 20, y + 17, 136, -2690858);
        this.fit(g, String.format(java.util.Locale.ROOT, "Индекс зарплат: %.3f · %s", e.get("index").getAsDouble(), inCity ? "вы в городе" : "вы не в " + RailConfig.get().city("е")), 20, y + 28, 136, -2690858);
        y += 46;
        JsonArray jobs = e.getAsJsonArray("jobs");
        int job = e.get("job").getAsInt();
        if (e.has("shift")) {
            JsonObject sh = e.getAsJsonObject("shift");
            int sj = sh.get("job").getAsInt();
            JsonObject jo = jobs.get(sj).getAsJsonObject();
            long left = Math.max(0L, sh.get("left").getAsLong() - ClientState.elapsed());
            y = this.label(g, y, "Смена: " + jo.get("title").getAsString());
            boolean onWay = sh.get("stage").getAsInt() == 0;
            if (onWay) {
                y = this.para(g, "Идите на место: " + sh.get("place").getAsString() + ". Там получите задание и вещи, время пойдёт оттуда же.", 16, y, 144, -14671580, 7) + 4;
            } else {
            round(g, 16, y, 144, 10, -2694954, 4);
            int need = Math.max(1, sh.get("need").getAsInt());
            round(g, 16, y, Math.max(6, 144 * Math.min(need, sh.get("done").getAsInt()) / need), 10, -15054702, 4);
            y += 13;
            this.fit(g, "Сделано " + sh.get("done").getAsInt() + " из " + need + (sj == 6 ? " постов, хулиганов " + sh.get("kills").getAsInt() + " из 4" : "")
                + " · осталось " + left / 1200L + " мин " + left % 1200L / 20L + " с", 16, y, 144, -14671580);
            y += 12;
            }

            JsonArray tg = sh.getAsJsonArray("targets");
            for (int i = 0; i < Math.min(6, tg.size()); i++) {
                this.fit(g, "• " + tg.get(i).getAsString(), 18, y, 142, -10525848);
                y += 10;
            }

            if (sh.has("case")) {
                JsonObject cs = sh.getAsJsonObject("case");
                y = this.para(g, "Заявление: " + cs.get("name").getAsString() + " — " + cs.get("kind").getAsString() + ". " + cs.get("facts").getAsString() + ".", 16, y + 2, 144, -14671580, 8) + 2;
                y = this.para(g, "Правила: виза туристическая — паспорт и без депортаций; рабочая — ещё работа; ВНЖ — ещё жильё и без штрафов; гражданство — ещё экзамен.", 16, y, 144, -10525848, 6) + 2;
                this.smallButton(g, 14, y, 72, 20, "Одобрить", -13730510, () -> ClientState.send("eld", 10, 0, 0, true));
                this.smallButton(g, 90, y, 72, 20, "Отказать", -2937041, () -> ClientState.send("eld", 10, 0, 0, false));
                y += 26;
            }

            y = this.bigButton(g, y + 2, onWay ? "Не пойду сегодня" : "Бросить смену (замечание)", -10453621, () -> ClientState.send("eld", 3, 0, 0, false));
        } else if (job >= 0) {
            JsonObject jo = jobs.get(job).getAsJsonObject();
            round(g, 14, y, 148, 40, -1, 5);
            this.fit(g, jo.get("title").getAsString() + " · " + jo.get("employer").getAsString(), 20, y + 5, 136, -15054702);
            int next = jo.get("next").getAsInt();
            this.fit(g, jo.get("grade").getAsString() + ", смен " + jo.get("shifts").getAsInt() + (next > 0 ? " (повышение с " + next + ")" : ""), 20, y + 17, 136, -14671580);
            this.fit(g, "Ставка " + jo.get("pay").getAsInt() + " т/смена · сегодня ещё " + e.get("todayLeft").getAsInt() + " · замечаний " + e.get("strikes").getAsInt() + "/3", 20, y + 28, 136, -10525848);
            y += 46;
            y = this.para(g, "Место работы: " + jo.get("place").getAsString() + ".", 16, y, 144, -10525848, 5) + 4;
            if (inCity) {
                y = this.bigButton(g, y, "Начать смену", -15054702, () -> ClientState.send("eld", 2, 0, 0, false));
            } else {
                y = this.para(g, "Смена начинается в " + RailConfig.get().city("е") + ": доедьте на электричке.", 16, y, 144, -10525848, 3) + 4;
            }

            y = this.bigButton(g, y, "Уволиться", -10453621, () -> ClientState.send("eld", 4, 0, 0, false));
        }

        y = this.label(g, y + 2, "Биржа труда " + RailConfig.get().city("а"));
        int access = e.get("access").getAsInt();
        for (int i = 0; i < jobs.size(); i++) {
            JsonObject jo = jobs.get(i).getAsJsonObject();
            int need = jo.get("access").getAsInt();
            long fired = jo.get("fired").getAsLong();
            boolean mine = i == job;
            round(g, 14, y, 148, 38, mine ? -2690858 : -1, 5);
            this.fit(g, jo.get("title").getAsString() + " — " + jo.get("pay").getAsInt() + " т/смена", 20, y + 4, 136, -14671580);
            this.fit(g, jo.get("employer").getAsString() + (need == 2 ? " · граждане" : (need == 1 ? " · ВНЖ+" : "")), 20, y + 14, 136, -10525848);
            this.fit(g, jo.get("grade").getAsString() + ", смен " + jo.get("shifts").getAsInt(), 20, y + 26, 88, -10525848);
            if (!mine && fired < 0 && access >= need && inCity && !e.has("shift")) {
                int ji = i;
                this.smallButton(g, 112, y + 23, 46, 12, "Устроиться", -15054702, () -> ClientState.send("eld", 1, ji, 0, false));
            } else if (fired >= 0) {
                this.fit(g, "с дня " + fired, 112, y + 26, 46, -2937041);
            }

            y += 42;
        }

        if (access < 0) {
            y = this.para(g, "Контракт подписывают только с рабочей визой (Дія → Подорожі, по приглашению), ВНЖ или гражданством. Подписать — на месте, в " + city + ".", 16, y, 144, -2937041, 6) + 4;
        } else if (!inCity) {
            y = this.para(g, "Устроиться и начать смену можно, когда вы в " + RailConfig.get().city("е") + ".", 16, y, 144, -10525848, 3) + 4;
        }

        y = this.label(g, y + 2, "Документы");
        int apply = e.get("apply").getAsInt();
        if (apply >= 0) {
            long al = Math.max(0L, e.get("applyLeft").getAsLong() - ClientState.elapsed());
            y = this.emptyNote(g, y, "Заявление на " + (apply == 0 ? "ВНЖ" : "гражданство") + " рассматривается: ещё ~" + Math.max(1L, al / 1200L) + " мин.");
        }

        String refusal = e.get("refusal").getAsString();
        if (!refusal.isEmpty()) {
            y = this.para(g, "Последний отказ: " + refusal, 16, y, 144, -2937041, 4) + 4;
        }

        String place = hall ? "в ратуше" : "онлайн";
        if (!e.get("citizen").getAsBoolean()) {
            long res = e.get("resident").getAsLong();
            String rb = e.get("resBlock").getAsString();
            round(g, 14, y, 148, 24, -1, 5);
            this.fit(g, res > 0 ? "ВНЖ: до дня " + res : "ВНЖ: нет", 20, y + 4, 136, -14671580);
            this.fit(g, "работа по контракту + своё жильё, " + e.get("resFee").getAsInt() + " т", 20, y + 14, 136, -10525848);
            y += 28;
            if (rb.isEmpty() && apply < 0) {
                y = this.bigButton(g, y, "Подать на ВНЖ " + place, -15054702, () -> ClientState.send("eld", 5, 0, 0, false));
            } else if (!rb.isEmpty()) {
                y = this.para(g, rb, 16, y, 144, -10525848, 4) + 4;
            }
        }

        if (e.get("citizen").getAsBoolean()) {
            y = this.emptyNote(g, y, "Вы гражданин Эльдарии. Паспорт " + e.get("passport").getAsString() + ": въезд без визы и без срока, налог 6 %, работа в ратуше, дома на 10 % дешевле.");
            if (e.has("passportLost") && e.get("passportLost").getAsBoolean()) {
                y = this.para(g, "Паспорта при себе нет. Потеряли — закажите новый, старый номер аннулируют.", 16, y, 144, -2937041, 3) + 4;
                y = this.bigButton(g, y, "Новый паспорт — " + e.get("passportFee").getAsInt() + " т", -15054702, () -> ClientState.send("eld", 11, 0, 0, false));
            }
        } else if (e.get("approved").getAsBoolean()) {
            y = this.emptyNote(g, y, "Гражданство одобрено! Осталась присяга — лично, в ратуше " + RailConfig.get().city("а") + ".");
            if (hall) {
                y = this.bigButton(g, y, "Принести присягу", -13730510, () -> ClientState.send("eld", 9, 0, 0, false));
            }
        } else {
            String cb = e.get("citBlock").getAsString();
            round(g, 14, y, 148, 24, -1, 5);
            this.fit(g, "Гражданство", 20, y + 4, 136, -14671580);
            this.fit(g, "ВНЖ 7+ дней, стаж 15 смен, жильё, экзамен, " + e.get("citFee").getAsInt() + " т", 20, y + 14, 136, -10525848);
            y += 28;
            if (cb.isEmpty() && apply < 0) {
                y = this.bigButton(g, y, "Подать на гражданство " + place, -15054702, () -> ClientState.send("eld", 6, 0, 0, false));
            } else if (!cb.isEmpty()) {
                y = this.para(g, cb, 16, y, 144, -10525848, 4) + 4;
            }

            if (!e.get("exam").getAsBoolean()) {
                if (e.has("examQ")) {
                    JsonObject q = e.getAsJsonObject("examQ");
                    y = this.para(g, "Экзамен, вопрос " + q.get("n").getAsInt() + " из " + q.get("of").getAsInt() + ": " + q.get("q").getAsString(), 16, y + 2, 144, -14671580, 4) + 4;
                    JsonArray opts = q.getAsJsonArray("opts");
                    for (int i = 0; i < opts.size(); i++) {
                        int oi = i;
                        y = this.bigButton(g, y, opts.get(i).getAsString(), -12232092, () -> ClientState.send("eld", 8, oi, 0, false));
                    }
                } else if (e.get("examRetry").getAsBoolean()) {
                    y = this.para(g, "Экзамен не сдан — пересдача завтра.", 16, y, 144, -2937041, 2) + 4;
                } else {
                    y = this.bigButton(g, y, "Экзамен о стране (5 вопросов)", -12232092, () -> ClientState.send("eld", 7, 0, 0, false));
                }
            } else {
                y = this.para(g, "Экзамен о стране сдан ✔", 16, y, 144, -13730510, 2) + 4;
            }
        }

        JsonArray slips = e.getAsJsonArray("slips");
        if (slips.size() > 0) {
            y = this.label(g, y + 2, "Расчётные листки");
            for (int i = 0; i < slips.size(); i++) {
                y = this.para(g, slips.get(i).getAsString(), 16, y, 144, -10525848, 4) + 3;
            }
        }

        y = this.para(g, "Заработано всего: " + e.get("earned").getAsLong() + " т, налогов уплачено: " + e.get("taxes").getAsLong() + " т. Стаж в Эльдарии: " + e.get("total").getAsInt() + " смен.", 16, y + 2, 144, -14671580, 4);
        this.endPage(g, y + 4);
    }

    private void drawRail(GuiGraphics g) {
        int y = this.beginPage(g, "Электричка", -919823);
        JsonObject m = obj("rail");
        String city = m.has("city") ? m.get("city").getAsString() : "";
        String country = m.has("country") ? m.get("country").getAsString() : "";
        RailLine line = RailClient.line;
        round(g, 14, y, 148, 40, -13730510, 5);
        pixelArt(g, ICON_TRAIN, 20, y + 5, 3, -1);
        this.fit(g, line == null ? "Пригородные поезда" : line.route.stops[0].name() + " —", 56, y + 7, 100, -1);
        this.fit(g, line == null ? "" : line.route.stops[line.route.stops.length - 1].name(), 56, y + 18, 100, -1);
        this.fit(g, country.isEmpty() ? "" : "через границу · " + country, 56, y + 29, 100, -2690858);
        y += 46;
        Minecraft mc = Minecraft.getInstance();
        if (line != null && mc.level != null && mc.player != null) {
            int progress = m.has("progress") ? m.get("progress").getAsInt() : 100;
            if (progress < 100) {
                round(g, 16, y, 144, 10, -2694954, 4);
                round(g, 16, y, Math.max(6, 144 * progress / 100), 10, -13730510, 4);
                y += 13;
                this.fit(g, "Строится коридор: " + progress + "% (поезда уже ходят)", 16, y, 144, -14671580);
                y += 12;
            }

            RailRoute r = line.route;
            int near = 0;
            double nd = Double.MAX_VALUE;

            for (int i = 0; i < r.stops.length; i++) {
                double[] p = r.at(r.stops[i].s());
                double d = Math.hypot(p[0] - mc.player.getX(), p[2] - mc.player.getZ());
                if (d < nd) {
                    nd = d;
                    near = i;
                }
            }

            double now = MetroClock.now(mc.level.getGameTime());
            y = this.label(g, y, "Табло: «" + r.stops[near].name() + "» (" + Gps.fmt((float)nd) + ")");

            for (int dir = 0; dir < 2; dir++) {
                int idx = dir == 0 ? near : r.stops.length - 1 - near;
                if (idx < r.stops.length - 1) {
                    String to = r.stops(dir)[r.stops.length - 1].name();
                    List<double[]> deps = new ArrayList<>();
                    Map<Integer, RailRun> byId = new HashMap<>();

                    for (RailRun run : line.runs.values()) {
                        if (run.dir == dir && (!run.express || r.stops(dir)[idx].kind() != 1)) {
                            double dep = run.cancelled ? run.depart : run.leaves(idx);
                            if ((run.cancelled || dep == Double.MAX_VALUE || !(dep < now)) && (!run.cancelled || run.depart >= now)) {
                                deps.add(new double[]{dep == Double.MAX_VALUE ? now + 1.0E9 : dep, run.id});
                                byId.put(run.id, run);
                            }
                        }
                    }

                    deps.sort((a, b) -> Double.compare(a[0], b[0]));
                    boolean exRow = r.stops(dir)[idx].kind() != 1;
                    round(g, 14, y, 148, 13 + Math.max(1, Math.min(3, deps.size())) * 11 + (exRow ? 11 : 0), -1, 4);
                    this.fit(g, "до «" + to + "»", 20, y + 3, 136, dir == 0 ? -13730510 : -15374912);
                    int yy = y + 14;
                    if (deps.isEmpty()) {
                        this.fit(g, "рейсов пока нет", 22, yy, 132, -10525848);
                        yy += 11;
                    }

                    for (int i = 0; i < Math.min(3, deps.size()); i++) {
                        RailRun run = byId.get((int)deps.get(i)[1]);
                        int color = -14671580;
                        String when;
                        if (run.cancelled) {
                            when = "отменён";
                            color = -3790808;
                        } else {
                            when = RailClient.when(line, run, idx, now);
                            if (run.halted || run.late(idx) >= 30) {
                                color = -1683200;
                            }
                        }

                        this.fit(g, "№" + run.id % 1000 + (run.express ? " экспресс" : "") + "  " + when, 22, yy, 132, color);
                        yy += 11;
                    }

                    if (exRow) {
                        RailRun ex = null;

                        for (double[] dd : deps) {
                            RailRun run = byId.get((int)dd[1]);
                            if (run.express && !run.cancelled) {
                                ex = run;
                                break;
                            }
                        }

                        String exLine;
                        if (ex == null) {
                            exLine = "экспресса в ближайшее время нет";
                        } else {
                            double sec = Math.max(0.0, (ex.leaves(idx) == Double.MAX_VALUE ? 0.0 : ex.leaves(idx) - now) / 20.0);
                            exLine = "экспресс №"
                                + ex.id % 1000
                                + " (без остановок на платформах) — через "
                                + (int)(sec / 60.0)
                                + ":"
                                + String.format("%02d", (int)sec % 60);
                        }

                        this.fit(g, exLine, 22, yy, 132, ex == null ? -10525848 : -9823334);
                        yy += 11;
                    }

                    y = yy + 4;
                }
            }

            y = this.label(g, y + 2, "Купить билет");
            JsonArray prices = m.has("prices") ? m.getAsJsonArray("prices") : new JsonArray();
            String[] names = RailTickets.TITLES;

            for (int t = 0; t < names.length; t++) {
                int type = t;
                int price = prices.size() > t ? prices.get(t).getAsInt() : 0;
                y = this.bigButton(
                    g, y, names[t] + " — " + Cash.txt(price), t != 1 && t != 2 ? -13730510 : -15374912, () -> ClientState.send("rail_buy", type, 0, 0, false)
                );
            }

            y = this.label(g, y, "Мои билеты");
            JsonArray mine = m.has("tickets") ? m.getAsJsonArray("tickets") : new JsonArray();
            if (mine.isEmpty()) {
                y = this.emptyNote(g, y, "Билетов нет. Без билета контролёр выпишет штраф в Дію и высадит на ближайшей платформе.");
            }

            for (int i = 0; i < mine.size(); i++) {
                JsonObject t = mine.get(i).getAsJsonObject();
                int type = t.get("type").getAsInt();
                long left = t.get("left").getAsLong();
                int trips = t.get("trips").getAsInt();
                round(g, 14, y, 148, 22, -1, 3);
                this.fit(g, names[Math.max(0, Math.min(names.length - 1, type))], 20, y + 3, 136, -14671580);
                String sub = (trips < 0 ? "поездок без счёта" : "поездок: " + trips)
                    + " · ещё "
                    + (left >= 1200L ? left / 1200L + " игр. дн." : left / 60L + " мин");
                this.fit(g, sub, 20, y + 12, 136, -10525848);
                y += 24;
            }

            y = this.bigButton(g, y + 2, "Эльдария: работа, ВНЖ, гражданство", -15054702, () -> this.open(PhoneScreen.Page.ELDARIA));
            // Обмен талеров дома: касса вокзала «Кредитоград-Пассажирский» (раньше — только обменник в Штайнбурге).
            int talers = Minecraft.getInstance().player == null ? 0 : Minecraft.getInstance().player.getInventory().countItem(com.mavmavcat.domkredit.ModItems.TALER);
            if (talers > 0) {
                y = this.label(g, y + 2, "Обмен валюты");
                y = this.bigButton(
                    g, y, "Сдать " + talers + " талеров в кассу вокзала → кредо", -15374912, () -> ClientState.send("rail_taler_sell", 0, 0, 0, false)
                );
                y = this.para(g, "Касса меняет по курсу Нацбанка, как обменник в Штайнбурге. Нужно стоять у вокзала.", 16, y, 144, -10525848, 99) + 2;
            }

            y = this.para(
                    g,
                    "Поезд ходит в обе стороны по расписанию; поездка от вокзала до вокзала — около 5–6 минут (за границей — скоростной участок до 180 км/ч), на «Пограничной» — паспортный и таможенный контроль: нужен загранпаспорт (Дія → Подорожі). В вагон — просто зайти в открытую дверь, сесть — ПКМ по креслу. Разовый билет — до платформ по нашей стороне, за границу — международный.",
                    16,
                    y + 4,
                    144,
                    -10525848,
                    99
                )
                + 4;
            this.endPage(g, y);
        } else {
            y = this.para(
                    g,
                    "Линию проектируют: вокзал будет рядом со станцией метро в городе, поезда пойдут через границу в " + city + ".",
                    16,
                    y,
                    144,
                    -10525848,
                    99
                )
                + 4;
            this.endPage(g, y);
        }
    }

    private static double schemeAngle(int i, int ns) {
        return (-Math.PI / 2) + (Math.PI * 2) * i / ns;
    }

    private static int nearestMetro(JsonArray stations, Minecraft mc) {
        int near = 0;
        double nd = Double.MAX_VALUE;

        for (int i = 0; i < stations.size(); i++) {
            JsonObject so = stations.get(i).getAsJsonObject();
            double d = Math.hypot(so.get("x").getAsInt() - mc.player.getX(), so.get("z").getAsInt() - mc.player.getZ());
            if (d < nd) {
                nd = d;
                near = i;
            }
        }

        return near;
    }

    private static String[] placeIcon(int type) {
        return switch (type) {
            case 0 -> ICON_CITY;
            case 1 -> ICON_VILLAGE;
            case 2 -> ICON_TENT;
            case 3 -> ICON_WAVE;
            case 4 -> ICON_MOUNTAIN;
            case 5 -> ICON_PICK;
            case 6 -> ICON_BADGE;
            case 7 -> ICON_HOUSE;
            default -> ICON_NAV;
            case 10 -> ICON_TRAIN;
            case 11 -> ICON_BADGE;
            case 12 -> ICON_CITY;
        };
    }

    private int navRow(GuiGraphics g, int y, String key, String[] icon, String name, String sub, Runnable go) {
        boolean sel = key.equals(this.navSel);
        boolean hover = this.hovered(14, y, 148, 24);
        round(g, 14, y, 148, 24, sel ? -2693377 : (hover ? -1379845 : -1), 4);
        if (sel) {
            g.fill(14, y + 3, 16, y + 21, -14716965);
            this.navGo = go;
        }

        round(g, 18, y + 3, 18, 18, sel ? -14716965 : -12826020, 4);
        pixelArt(g, icon, 22, y + 7, 1, -1);
        this.fit(g, name, 40, y + 4, 114, -14671580);
        this.fit(g, sub, 40, y + 14, 114, -10525848);
        this.addHit(14, y, 148, 24, () -> {
            this.navSel = key;
            this.navName = name;
            this.navGo = go;
        });
        return y + 27;
    }

    private void drawNav(GuiGraphics g) {
        int y = this.beginPage(g, "Навигатор", -920327);
        g.disableScissor();
        this.clipBottom -= 28;
        g.enableScissor(8, this.clipTop, 168, this.clipBottom);
        LocalPlayer pl = this.minecraft.player;
        double px = pl != null ? pl.getX() : 0.0;
        double pz = pl != null ? pl.getZ() : 0.0;
        if (Gps.active()) {
            round(g, 14, y, 148, 36, -14716965, 5);
            pixelArt(g, ICON_NAV, 20, y + 8, 2, -1);
            this.fit(g, "Маршрут: " + Gps.targetName(), 46, y + 7, 110, -1);
            this.fit(g, "осталось " + Gps.fmt(Gps.remaining()), 46, y + 19, 110, -2693377);
            y += 42;
            y = this.bigButton(g, y, "Завершить маршрут", -2937041, Gps::stop);
        } else {
            y = this.para(g, "Выберите место и нажмите «Поехать» — карта с маршрутом появится справа на экране. Интернет не нужен.", 16, y, 144, -10525848, 99)
                + 4;
        }

        if (!ClientRoads.ready) {
            y = this.emptyNote(g, y, "Карта ещё составляется: сеть дорог проектируется. Загляните через минуту.");
            this.endPage(g, y);
            this.navBar(g);
        } else {
            y = this.label(g, y, "Мой дом");
            JsonArray homes = arr("homes");
            if (homes.isEmpty() && arr("cityHomes").isEmpty()) {
                y = this.emptyNote(g, y, "Своего дома нет: купите в «Дома» или зарегистрируйте в «Дії».");
            }

            for (JsonElement e : homes) {
                JsonObject h = e.getAsJsonObject();
                boolean road = h.get("state").getAsString().equals("done") && h.has("node");
                int node = road ? h.get("node").getAsInt() : -1;
                double hx = h.get("x").getAsInt() + 0.5;
                double hz = h.get("z").getAsInt() + 0.5;
                String title = homes.size() > 1 ? "Мой дом: " + h.get("title").getAsString() : "Мой дом";
                String sub = "≈ " + Gps.fmt(Math.hypot(hx - px, hz - pz)) + (road ? " · есть подъездная дорога" : " · последний отрезок без дороги");
                y = this.navRow(
                    g, y, "h" + h.get("ref").getAsInt(), ICON_HOUSE, title, sub, road ? () -> Gps.start(node, title) : () -> Gps.startOffroad(hx, hz, title)
                );
            }

            for (JsonElement e : arr("cityHomes")) {
                JsonObject h = e.getAsJsonObject();
                double hx = h.get("x").getAsInt() + 0.5;
                double hz = h.get("z").getAsInt() + 0.5;
                String title = "Мой дом в " + RailConfig.get().city("е");
                String sub = h.get("title").getAsString() + " · ≈ " + Gps.fmt(Math.hypot(hx - px, hz - pz)) + " · за границей";
                y = this.navRow(g, y, "c" + h.get("title").getAsString(), ICON_HOUSE, title, sub, () -> Gps.startOffroad(hx, hz, title));
            }

            y = this.label(g, y + 2, "Места");
            List<ClientRoads.Node> nodes = new ArrayList<>();

            for (ClientRoads.Node n : ClientRoads.NODES) {
                if (RoadNet.place(n.type) && n.type != 7) {
                    nodes.add(n);
                }
            }

            nodes.sort(Comparator.comparingDouble(nx -> Math.hypot(nx.x - px, nx.z - pz)));

            for (ClientRoads.Node n : nodes) {
                String sub = RoadNet.typeName(n.type) + " · ≈ " + Gps.fmt(Math.hypot(n.x - px, n.z - pz));
                int id = n.id;
                String name = n.name;
                y = this.navRow(g, y, "n" + id, placeIcon(n.type), name, sub, () -> Gps.start(id, name));
            }

            this.endPage(g, y);
            this.navBar(g);
        }
    }

    private void navBar(GuiGraphics g) {
        int by = 244;
        g.fill(8, by, 168, by + 28, -920327);
        g.fill(8, by, 168, by + 1, -2761757);
        boolean can = this.navSel != null && this.navGo != null;
        int bx = 14;
        int bw = 148;
        boolean hover = can && this.hovered(bx, by + 4, bw, 20);
        round(g, bx, by + 4, bw, 20, !can ? -5195837 : (hover ? lighter(-14716965) : -14716965), 5);
        this.centerIn(g, can ? "Поехать: " + this.navName : "Выберите место", bx + 4, bx + bw - 4, by + 10, -1);
        if (can) {
            this.addHit(bx, by + 4, bw, 20, this::navStart);
        }
    }

    private void navStart() {
        this.navGo.run();
        if (Gps.active()) {
            this.onClose();
        } else {
            ClientState.toast = "Не удалось проложить маршрут: карта ещё составляется.";
            ClientState.toastUntil = System.currentTimeMillis() + 3500L;
        }
    }

    public void debugNavigate(int node) {
        String name = "";
        if (node >= 0) {
            ClientRoads.Node n = ClientRoads.node(node);
            name = n != null ? n.name : "";
            String nm = name;
            this.navGo = () -> Gps.start(node, nm);
            this.navSel = "n" + node;
        } else {
            JsonArray homes = arr("homes");
            if (homes.isEmpty()) {
                return;
            }

            JsonObject h = homes.get(0).getAsJsonObject();
            boolean road = h.get("state").getAsString().equals("done") && h.has("node");
            int id = road ? h.get("node").getAsInt() : -1;
            double hx = h.get("x").getAsInt() + 0.5;
            double hz = h.get("z").getAsInt() + 0.5;
            name = "Мой дом";
            this.navGo = road ? () -> Gps.start(id, "Мой дом") : () -> Gps.startOffroad(hx, hz, "Мой дом");
            this.navSel = "h" + h.get("ref").getAsInt();
        }

        this.navName = name;
        this.navStart();
    }

    private static String[] destIcon(int i) {
        return switch (i) {
            case 0 -> ICON_MOUNTAIN;
            case 1 -> ICON_TREE;
            case 2 -> ICON_HOUSE;
            default -> ICON_VILLAGE;
        };
    }

    private static boolean dtekAlert() {
        JsonObject d = obj("dtek");
        return d.has("out") && d.get("out").getAsBoolean() || d.has("days") && !d.getAsJsonArray("days").isEmpty();
    }

    private static String clockIn(long ticks) {
        long t = Math.floorMod(timeNow() + ticks, 24000L);
        return String.format("%02d:%02d", (t / 1000L + 6L) % 24L, t % 1000L * 60L / 1000L);
    }

    private void drawDtek(GuiGraphics g) {
        int y = this.beginPage(g, "ДТЕК · графіки відключень", -723465);
        JsonObject d = obj("dtek");
        boolean out = d.has("out") && d.get("out").getAsBoolean();
        long until = (d.has("until") ? d.get("until").getAsLong() : -1L) - ClientState.elapsed();
        long next = d.has("next") ? d.get("next").getAsLong() : -1L;
        if (next >= 0L) {
            next = Math.max(0L, next - ClientState.elapsed());
        }

        round(g, 14, y, 148, 40, out ? -15000801 : -15616, 5);
        pixelArt(g, ICON_BOLT, 20, y + 10, 2, out ? -9737365 : -15000801);
        this.fit(g, out ? "Світла немає" : "Світло є", 46, y + 7, 110, out ? -1 : -15000801);
        this.fit(
            g,
            out
                ? "до " + clockIn(Math.max(0L, until)) + " · Wi-Fi не працює, мобільний гірший"
                : (next >= 0L ? "наступне відключення о " + clockIn(next) : "відключень не заплановано"),
            46,
            y + 19,
            110,
            out ? -4473925 : -11912448
        );
        if (d.has("queue") && !d.get("queue").getAsString().isEmpty() && d.has("days") && !d.getAsJsonArray("days").isEmpty()) {
            this.fit(g, "Ваша черга: " + d.get("queue").getAsString(), 46, y + 29, 110, out ? -4473925 : -11912448);
        }

        y += 46;
        JsonArray days = d.has("days") ? d.getAsJsonArray("days") : new JsonArray();
        if (days.isEmpty()) {
            y = this.emptyNote(
                g,
                y,
                "Графіків відключень немає: енергосистема працює стабільно. Графіки публікують рідко — лише коли в енергосистемі дефіцит потужності. Про відключення повідомимо в чаті за день."
            );
        } else {
            double nowH = (d.has("now") ? d.get("now").getAsDouble() : 0.0) + ClientState.elapsed() / 1000.0;

            for (JsonElement e : days) {
                JsonObject day = e.getAsJsonObject();
                boolean today = day.get("today").getAsBoolean();
                y = this.label(g, y, "День " + day.get("day").getAsInt() + (today ? " · сьогодні" : ""));
                int bx = 16;
                int bw = 144;
                round(g, bx, y, bw, 12, -15616, 2);

                for (JsonElement we : day.getAsJsonArray("w")) {
                    JsonArray w = we.getAsJsonArray();
                    int x0 = bx + (int)Math.round(w.get(0).getAsDouble() / 24.0 * bw);
                    int x1 = bx + (int)Math.round(Math.min(24.0, w.get(1).getAsDouble()) / 24.0 * bw);
                    g.fill(x0, y, x1, y + 12, -15000801);
                }

                if (today) {
                    int nx = bx + (int)Math.round(Math.min(24.0, nowH) / 24.0 * bw);
                    g.fill(nx, y - 2, nx + 1, y + 14, -2937041);
                }

                y += 14;
                String[] marks = new String[]{"06", "12", "18", "00", "06"};

                for (int i = 0; i < marks.length; i++) {
                    int mx = bx + bw * i / 4;
                    g.pose().pushMatrix();
                    g.pose().translate(mx, y);
                    g.pose().scale(0.7F, 0.7F);
                    g.drawString(this.font, marks[i], i == 0 ? 0 : (i == 4 ? -this.font.width(marks[i]) : -this.font.width(marks[i]) / 2), 0, -10525848, false);
                    g.pose().popMatrix();
                }

                y += 9;

                for (JsonElement we : day.getAsJsonArray("w")) {
                    this.fit(g, "■ " + we.getAsJsonArray().get(2).getAsString() + " — немає світла", 18, y, 140, -14671580);
                    y += 10;
                }

                y += 6;
            }
        }

        y = this.para(
            g,
            "Під час відключення в будинках не працюють світло, техніка й холодильники, а мобільний інтернет дуже повільний. Оголошення графіків — новина для біржі. Неоплачена комуналка тут ні до чого.",
            16,
            y + 2,
            144,
            -10525848,
            99
        );
        this.endPage(g, y);
    }

    private void drawCash(GuiGraphics g) {
        int y = this.beginPage(g, "Кредит деньгами", -920588);
        y = this.para(g, "Нужны деньги прямо сейчас? Банк сразу зачислит кредо на карту, а вернёте частями.", 16, y, 144, -10525848, 99) + 4;
        y = this.label(g, y, "Сумма");
        int[] amounts = ShopCatalog.CASH_AMOUNTS;
        this.cashAmount = Math.min(this.cashAmount, amounts.length - 1);
        String[] opts = new String[amounts.length];

        for (int i = 0; i < opts.length; i++) {
            opts[i] = String.valueOf(amounts[i]);
        }

        y = this.segmented(g, y, opts, this.cashAmount, i -> this.cashAmount = i);
        this.credit = true;
        y = this.paySection(g, y, amounts[this.cashAmount], com.mavmavcat.domkredit.bank.Wallet.CUR, false);
        int months = BankService.TERMS[this.termIdx];
        y = this.bigButton(
            g,
            y,
            "Получить " + amounts[this.cashAmount] + " " + com.mavmavcat.domkredit.bank.Wallet.SIGN,
            -4684277,
            () -> ClientState.send("cash", com.mavmavcat.domkredit.bank.Wallet.CUR, this.cashAmount, months, this.period, false)
        );
        this.endPage(g, y + 8);
    }

    private void drawShop(GuiGraphics g) {
        int y = this.beginPage(g, "Магазин «Всё для жизни»", -920588);
        y = this.para(g, "Нужные вещи — сразу или в кредит.", 16, y, 144, -10525848, 99) + 4;

        for (int i = 0; i < ShopCatalog.GOODS.size(); i++) {
            ShopCatalog.Good gd = ShopCatalog.GOODS.get(i);
            int cardH = 34;
            boolean hover = this.hovered(14, y, 148, cardH);
            round(g, 14, y, 148, cardH, hover ? -793099 : -1, 4);
            this.itemStack(g, gd.icon(), 19, y + 9, 1.0F);
            this.fit(g, gd.title(), 40, y + 6, 104, -14671580);
            this.item(g, gd.currency(), 40, y + 17, 0.7F);
            this.fit(g, Cash.txt(gd.price()), 53, y + 19, 60, -10525848);
            this.text(g, "›", 152, y + 13, -10525848, false);
            int idx = i;
            this.addHit(14, y, 148, cardH, () -> {
                this.goodIndex = idx;
                this.resetPayment();
                this.open(PhoneScreen.Page.GOOD_DETAIL);
            });
            y += cardH + 5;
        }

        this.endPage(g, y);
    }

    private void drawGoodDetail(GuiGraphics g) {
        ShopCatalog.Good gd = ShopCatalog.good(this.goodIndex);
        int y = this.beginPage(g, gd.title(), -920588);
        round(g, 14, y, 148, 44, -1, 4);
        this.itemStack(g, gd.icon(), 72, y + 6, 2.0F);
        y += 50;
        y = this.para(g, gd.description(), 16, y, 144, -10525848, 99) + 4;
        y = this.paySection(g, y, gd.price(), gd.currency(), true);
        int months = this.credit ? BankService.TERMS[this.termIdx] : 0;
        y = this.bigButton(
            g,
            y,
            this.credit ? "Взять в кредит" : "Купить за " + Cash.txt(gd.price()),
            this.credit ? -4684277 : -8708190,
            () -> ClientState.send("goods", this.goodIndex, months, this.period, false)
        );
        this.endPage(g, y + 8);
    }

    private static JsonArray furnOrders() {
        JsonObject f = obj("furn");
        return f.has("orders") && f.get("orders").isJsonArray() ? f.getAsJsonArray("orders") : new JsonArray();
    }

    private static boolean furnMod() {
        JsonObject f = obj("furn");
        return f.has("mod") && f.get("mod").getAsBoolean();
    }

    private static Item furnItem(String id) {
        Identifier key = id.contains(":") ? Identifier.parse(id) : Identifier.fromNamespaceAndPath("refurbished_furniture", id);
        return BuiltInRegistries.ITEM.containsKey(key) ? BuiltInRegistries.ITEM.getValue(key) : null;
    }

    private static String plural(int n, String one, String few, String many) {
        int m10 = n % 10;
        int m100 = n % 100;
        return m10 == 1 && m100 != 11 ? one : (m10 < 2 || m10 > 4 || m100 >= 12 && m100 <= 14 ? many : few);
    }

    private static String variantLabel(FurnitureShop.Variants v) {
        return switch (v) {
            case WOOD -> "Дерево";
            case COLOR -> "Цвет";
            case METAL -> "Металл";
            case LEAF -> "Листва";
            case STONE -> "Камень";
            default -> "Отделка";
        };
    }

    private String priceText(FurnitureShop.Product pr) {
        return Cash.txt(pr.price());
    }

    private void drawFurn(GuiGraphics g) {
        int y = this.beginPage(g, "Для дома", -920588);
        boolean mod = furnMod();
        if (!mod) {
            y = this.emptyNote(
                g,
                y,
                "Мебель продаётся вместе с модом Refurbished Furniture от MrCrayfish. Положите его и мод Framework в папку mods — и здесь появятся холодильники, диваны, телевизоры и всё для уюта. Электроника — уже в продаже."
            );
        }

        y = this.shut(g, y, "LOADERS");
        round(g, 14, y, 148, 42, -13022805, 5);
        this.fit(g, "Мебель на заказ", 20, y + 6, 136, -1);
        this.para(g, "Поштучно или наборами, сразу или в рассрочку. Привезём за 20–40 сек.", 20, y + 18, 136, -570425345, 2);
        y += 48;
        y = this.cartBar(g, y);
        JsonArray orders = furnOrders();
        if (!orders.isEmpty()) {
            this.fit(g, "ЗАКАЗЫ В ПУТИ", 16, y + 2, 144, -13022805);
            y += 13;

            for (JsonElement e : orders) {
                JsonObject o = e.getAsJsonObject();
                long left = Math.max(0L, o.get("left").getAsLong() - ClientState.elapsed());
                boolean sent = o.get("sent").getAsBoolean() || left == 0L;
                round(g, 14, y, 148, 30, -1, 4);
                Item icon = FurnitureShop.product(o.get("product").getAsInt()).icon(o.get("variant").getAsInt());
                if (icon != null) {
                    this.itemStack(g, icon, 18, y + 7, 1.0F);
                }

                this.fit(g, o.get("title").getAsString(), 38, y + 5, 118, -14671580);
                this.fit(g, sent ? "Грузчики уже едут к вам!" : "Привезут через " + (left / 20L + 1L) + " сек.", 38, y + 17, 118, sent ? -13730510 : -10525848);
                y += 34;
            }

            y += 2;
        }

        this.fit(g, "КАТЕГОРИИ", 16, y + 2, 144, -13022805);
        y += 13;

        for (int c = 0; c < FurnitureShop.CATEGORIES.length; c++) {
            List<Integer> list = FurnitureShop.inCategory(c);
            if (!list.isEmpty() && (mod || FurnitureShop.PRODUCTS.get(list.get(0)).own())) {
                int cardH = 34;
                boolean hover = this.hovered(14, y, 148, cardH);
                round(g, 14, y, 148, cardH, hover ? -1512714 : -1, 4);
                Item icon = furnItem(FURN_CAT_ICON[c]);
                if (icon != null) {
                    this.itemStack(g, icon, 19, y + 9, 1.0F);
                }

                this.fit(g, FurnitureShop.CATEGORIES[c], 40, y + 6, 104, -14671580);
                FurnitureShop.Product cheap = FurnitureShop.PRODUCTS.get(list.get(0));
                FurnitureShop.Product top = FurnitureShop.PRODUCTS.get(list.get(list.size() - 1));
                this.fit(
                    g,
                    list.size() + " " + plural(list.size(), "товар", "товара", "товаров") + " · " + this.priceText(cheap) + " – " + this.priceText(top),
                    40,
                    y + 19,
                    104,
                    -10525848
                );
                this.text(g, "›", 152, y + 13, -10525848, false);
                int cat = c;
                this.addHit(14, y, 148, cardH, () -> {
                    this.furnCat = cat;
                    this.open(PhoneScreen.Page.FURN_CAT);
                });
                y += cardH + 5;
            }
        }

        y = this.para(
            g,
            "Мебель ставится как обычные блоки. Вещи с пометкой «нужно электричество» работают от генератора. Электроника (розетка, зарядка, повербанк, роутер) — от сети дома: пока оплачена коммуналка и нет отключений ДТЕК.",
            16,
            y + 2,
            144,
            -10525848,
            99
        );
        this.endPage(g, y + 8);
    }

    private void drawFurnCat(GuiGraphics g) {
        int y = this.beginPage(g, FurnitureShop.CATEGORIES[Math.max(0, Math.min(FurnitureShop.CATEGORIES.length - 1, this.furnCat))], -920588);
        y = this.cartBar(g, y);
        boolean kits = false;

        for (int idx : FurnitureShop.inCategory(this.furnCat)) {
            FurnitureShop.Product pr = FurnitureShop.PRODUCTS.get(idx);
            if (!kits && FurnitureShop.kit(pr)) {
                kits = true;
                this.fit(g, "НАБОРЫ — ПО ЖЕЛАНИЮ, ДЕШЕВЛЕ", 16, y + 2, 144, -13022805);
                y += 13;
            }

            int cardH = 34;
            boolean hover = this.hovered(14, y, 148, cardH);
            round(g, 14, y, 148, cardH, hover ? -1512714 : -1, 4);
            Item icon = pr.icon(0);
            if (icon != null) {
                this.itemStack(g, icon, 19, y + 9, 1.0F);
            }

            this.fit(g, pr.title(), 40, y + 6, 104, -14671580);
            this.item(g, pr.currency(), 40, y + 17, 0.7F);
            this.fit(g, Cash.txt(pr.price()), 53, y + 19, 34, -14671580);
            int n = pr.variants().ids.length;
            if (n > 1) {
                this.fit(g, n + " " + plural(n, "вариант", "варианта", "вариантов"), 88, y + 19, 56, -10525848);
            }

            this.text(g, "›", 152, y + 13, -10525848, false);
            this.addHit(14, y, 148, cardH, () -> {
                this.furnProduct = idx;
                this.furnVariant = 0;
                this.furnQty = 1;
                this.resetPayment();
                this.open(PhoneScreen.Page.FURN_ITEM);
            });
            y += cardH + 5;
        }

        this.endPage(g, y);
    }

    private void drawFurnItem(GuiGraphics g) {
        FurnitureShop.Product pr = FurnitureShop.product(this.furnProduct);
        this.furnVariant = Math.max(0, Math.min(pr.variants().ids.length - 1, this.furnVariant));
        int y = this.beginPage(g, pr.title(), -920588);
        round(g, 14, y, 148, 48, -1, 4);
        Item icon = pr.icon(this.furnVariant);
        if (icon != null) {
            this.itemStack(g, icon, 72, y + 8, 2.0F);
        }

        y += 54;
        y = this.para(g, pr.description(), 16, y, 144, -10525848, 99) + 4;
        List<ItemStack> stacks = pr.stacks(this.furnVariant);
        if (stacks.size() > 1 || !stacks.isEmpty() && stacks.get(0).getCount() > 1) {
            y = this.label(g, y, "В комплекте");
            int per = 7;

            for (int i = 0; i < stacks.size(); i++) {
                int cx = 16 + i % per * 20;
                int cy = y + i / per * 20;
                round(g, cx, cy, 18, 18, -1, 3);
                g.pose().pushMatrix();
                g.pose().translate(cx + 1, cy + 1);
                g.renderItem(stacks.get(i), 0, 0);
                g.renderItemDecorations(this.font, stacks.get(i), 0, 0);
                g.pose().popMatrix();
            }

            y += (stacks.size() + per - 1) / per * 20 + 4;
        }

        FurnitureShop.Variants v = pr.variants();
        if (v.ids.length > 1) {
            y = this.label(g, y, variantLabel(v) + ": " + pr.variantName(this.furnVariant));
            int per = 7;

            for (int i = 0; i < v.ids.length; i++) {
                int cx = 16 + i % per * 20;
                int cy = y + i / per * 20;
                boolean sel = i == this.furnVariant;
                round(g, cx, cy, 18, 18, sel ? -13022805 : (this.hovered(cx, cy, 18, 18) ? -1512714 : -1), 3);
                if (sel) {
                    round(g, cx + 1, cy + 1, 16, 16, -1, 2);
                }

                Item vi = pr.icon(i);
                if (vi != null) {
                    this.itemStack(g, vi, cx + 1, cy + 1, 1.0F);
                }

                int idx = i;
                this.addHit(cx, cy, 18, 18, () -> this.furnVariant = idx);
            }

            y += (v.ids.length + per - 1) / per * 20 + 4;
        }

        int max = FurnitureShop.maxQty(pr);
        this.furnQty = Math.max(1, Math.min(max, this.furnQty));
        y = this.label(g, y, "Количество (до " + max + ")");
        y = this.qtyStepper(g, y, this.furnQty, max, q -> this.furnQty = q);
        int price = pr.price() * this.furnQty;
        y = this.bigButton(g, y, "В корзину · " + Cash.txt(price), -13022805, () -> {
            ClientState.furnCartAdd(this.furnProduct, this.furnVariant, this.furnQty, max);
            ClientState.toast = "В корзине: «" + pr.title() + "» ×" + this.furnQty + ". Всего вещей — " + ClientState.furnCartCount() + ".";
            ClientState.toastUntil = System.currentTimeMillis() + 3000L;
        });
        y = this.cartBar(g, y);
        y = this.label(g, y + 2, "Или купить сразу только это");
        y = this.paySection(g, y, price, pr.currency(), price >= 16);
        int months = this.credit && price >= 16 ? BankService.TERMS[this.termIdx] : 0;
        y = this.bigButton(
            g,
            y,
            months > 0 ? "Оформить в рассрочку" : "Заказать за " + Cash.txt(price),
            months > 0 ? -4684277 : -10720320,
            () -> ClientState.send("furn_buy", this.furnProduct, this.furnVariant, months << 8 | this.furnQty, this.period, false)
        );
        y = this.para(g, "Грузчики сами найдут вас и отдадут заказ в руки. Заказов в пути — до 6.", 16, y, 144, -10525848, 99);
        this.endPage(g, y + 8);
    }

    private int qtyStepper(GuiGraphics g, int y, int qty, int max, PhoneScreen.IntAction set) {
        int bx = 16;
        int[] steps = new int[]{-10, -1, 1, 10};
        String[] names = new String[]{"−10", "−", "+", "+10"};
        int w = 26;

        for (int i = 0; i < 4; i++) {
            int x = i < 2 ? bx + i * (w + 3) : 160 - (4 - i) * (w + 3) + 3;
            int d = steps[i];
            boolean can = d < 0 ? qty > 1 : qty < max;
            this.smallButton(g, x, y, w, 16, names[i], can ? -13022805 : -5195837, () -> set.run(Math.max(1, Math.min(max, qty + d))));
        }

        round(g, 72, y, 32, 16, -1, 3);
        this.centerIn(g, String.valueOf(qty), 72, 104, y + 4, -14671580);
        return y + 22;
    }

    private int cartBar(GuiGraphics g, int y) {
        int n = ClientState.furnCartCount();
        boolean hover = this.hovered(14, y, 148, 20);
        round(g, 14, y, 148, 20, n > 0 ? (hover ? lighter(-13022805) : -13022805) : -2038802, 5);
        pixelArt(g, ICON_BAG, 18, y + 5, 1, n > 0 ? -1 : -10525848);
        this.fit(
            g,
            n > 0 ? "Корзина: " + n + " " + plural(n, "вещь", "вещи", "вещей") + " · " + cartTotal() : "Корзина пуста",
            32,
            y + 6,
            116,
            n > 0 ? -1 : -10525848
        );
        if (n > 0) {
            this.text(g, "›", 152, y + 6, -1, false);
            this.addHit(14, y, 148, 20, () -> this.open(PhoneScreen.Page.FURN_CART));
        }

        return y + 26;
    }

    private static String cartTotal() {
        int sum = 0;
        for (int[] l : ClientState.FURN_CART) {
            sum += FurnitureShop.product(l[0]).price() * l[2];
        }

        return Cash.txt(sum);
    }

    private void drawFurnCart(GuiGraphics g) {
        int y = this.beginPage(g, "Корзина", -920588);
        List<int[]> cart = ClientState.FURN_CART;
        if (cart.isEmpty()) {
            y = this.emptyNote(g, y, "Корзина пуста. Откройте категорию, выберите вещь и нажмите «В корзину».");
            y = this.bigButton(g, y, "К покупкам", -13022805, () -> {
                this.history.clear();
                this.page = PhoneScreen.Page.FURN;
                this.scroll = 0.0F;
            });
            this.endPage(g, y + 8);
        } else {
            int sum = 0;

            for (int i = 0; i < cart.size(); i++) {
                int[] l = cart.get(i);
                FurnitureShop.Product pr = FurnitureShop.product(l[0]);
                sum += pr.price() * l[2];
                int cardH = 40;
                round(g, 14, y, 148, cardH, -1, 4);
                Item icon = pr.icon(l[1]);
                if (icon != null) {
                    this.itemStack(g, icon, 18, y + 5, 1.0F);
                }

                String v = pr.variants() == FurnitureShop.Variants.NONE ? "" : " · " + pr.variantName(l[1]);
                this.fit(g, pr.title() + v, 38, y + 4, 102, -14671580);
                this.fit(
                    g, Cash.txt(pr.price() * l[2]) + (l[2] > 1 ? " (" + Cash.price(pr.price()) + " × " + l[2] + ")" : ""), 38, y + 14, 102, -10525848
                );
                int idx = i;
                int max = FurnitureShop.maxQty(pr);
                this.smallButton(g, 148, y + 4, 12, 12, "×", -1739917, () -> ClientState.FURN_CART.remove(idx));
                this.smallButton(g, 38, y + 24, 14, 12, "−", -6381922, () -> l[2] = Math.max(1, l[2] - 1));
                this.fit(g, String.valueOf(l[2]), 57, y + 26, 16, -14671580);
                this.smallButton(g, 74, y + 24, 14, 12, "+", -13022805, () -> l[2] = Math.min(max, l[2] + 1));
                if (max > 4) {
                    this.smallButton(g, 92, y + 24, 22, 12, "+10", -13022805, () -> l[2] = Math.min(max, l[2] + 10));
                }

                y += cardH + 4;
            }

            y = this.label(g, y + 2, "Итого");
            round(g, 14, y, 148, 18, -1, 4);
            this.item(g, com.mavmavcat.domkredit.bank.Wallet.CUR, 18, y + 1, 1.0F);
            this.fit(g, Cash.txt(sum) + " · у вас " + Cash.mine(), 37, y + 5, 120, !this.credit && !Cash.enough(sum) ? -2937041 : -14671580);
            y += 22;
            boolean copperOnly = sum < 16;
            y = this.label(g, y + 2, "Оплата");
            y = this.segmented(g, y, new String[]{"Сразу", "В рассрочку"}, this.credit && !copperOnly ? 1 : 0, i -> this.credit = i == 1);
            if (this.credit && !copperOnly) {
                String[] terms = new String[BankService.TERMS.length];

                for (int i = 0; i < terms.length; i++) {
                    terms[i] = String.valueOf(BankService.TERMS[i]);
                }

                y = this.label(g, y, "Срок — «месяцев» (платежей)");
                y = this.segmented(g, y, terms, this.termIdx, i -> this.termIdx = i);
                String[] per = new String[PERIODS.length];
                int sel = 0;

                for (int i = 0; i < per.length; i++) {
                    per[i] = String.valueOf(PERIODS[i]);
                    if (PERIODS[i] == this.period) {
                        sel = i;
                    }
                }

                y = this.label(g, y, "Платить каждые … дней");
                y = this.segmented(g, y, per, sel, i -> this.period = PERIODS[i]);
                int months = BankService.TERMS[this.termIdx];

                BankService.Plan pl = BankService.plan(com.mavmavcat.domkredit.bank.Wallet.CUR, sum, months, 0.0);
                this.fit(g, "• " + Cash.per(pl) + " × " + months + " (всего " + Cash.txt(pl.total()) + ")", 18, y, 140, -14671580);
                y += 10;
                this.fit(g, "Раз в " + this.period + " дн.", 18, y, 140, -10525848);
                y += 14;
            }

            int months = this.credit && !copperOnly ? BankService.TERMS[this.termIdx] : 0;
            StringBuilder spec = new StringBuilder();

            for (int[] l : cart) {
                spec.append(l[0]).append('.').append(l[1]).append('.').append(l[2]).append(';');
            }

            String cartSpec = spec.toString();
            y = this.bigButton(g, y, months > 0 ? "Оформить в рассрочку" : "Оформить заказ", months > 0 ? -4684277 : -13022805, () -> {
                ClientState.furnCartSent = true;
                ClientState.send("furn_cart:" + cartSpec, months, this.period, 0, false);
            });
            y = this.bigButton(g, y, "Очистить корзину", -6381922, ClientState.FURN_CART::clear);
            y = this.para(g, "Всё из корзины привезут одним заказом. Корзина не пропадает, если закрыть телефон.", 16, y, 144, -10525848, 99);
            this.endPage(g, y + 8);
        }
    }

    private void drawProperty(GuiGraphics g) {
        int y = this.beginPage(g, "Моё имущество", -920588);
        JsonArray houses = arr("houses");
        JsonArray cars = arr("cars");
        if (houses.isEmpty() && cars.isEmpty()) {
            y = this.emptyNote(g, y, "Пока пусто. Дома, беседки и машины появятся здесь после покупки.");
            y = this.bigButton(g, y, "Открыть каталог", -13730510, () -> this.open(PhoneScreen.Page.CATALOG));
        }

        if (!houses.isEmpty()) {
            this.fit(g, "ДОМА И БЕСЕДКИ", 16, y + 2, 144, -15374912);
            y += 13;
        }

        for (JsonElement e : houses) {
            JsonObject h = e.getAsJsonObject();
            HouseType t = HouseType.byIndex(h.get("type").getAsInt());
            boolean fur = h.get("furnished").getAsBoolean();
            boolean placed = h.get("placed").getAsBoolean();
            boolean building = h.get("building").getAsBoolean();
            int cardH = !placed && !building ? 80 : 62;
            round(g, 14, y, 148, cardH, -1, 4);
            HousePhoto.of(t, fur).draw(g, 17, y + 3, 46, 40, true);
            int tx = 68;
            int tw = 88;
            int ny = this.para(g, t.title, tx, y + 5, tw, -14671580, 2);
            if (t.hasFurnitureOption()) {
                this.fit(g, fur ? "С мебелью" : "Без мебели", tx, ny, tw, -10525848);
                ny += 10;
            }

            int loan = h.get("loan").getAsInt();
            this.fit(g, loan >= 0 ? this.loanStatus(loan) : "Оплачен", tx, ny, tw, loan >= 0 ? -4684277 : -13730510);
            int sy = y + 48;
            if (building) {
                this.fit(g, "Идёт строительство...", 20, sy, 136, -15374912);
            } else if (placed) {
                this.fit(
                    g,
                    "Адрес: " + h.get("x").getAsInt() + ", " + h.get("y").getAsInt() + ", " + h.get("z").getAsInt() + dimName(h.get("dim").getAsString()),
                    20,
                    sy,
                    136,
                    -10525848
                );
            } else {
                this.fit(g, "Не построен: ПКМ документом", 20, sy, 136, -1683200);
                int id = h.get("id").getAsInt();
                this.smallButton(g, 20, sy + 12, 136, 16, "Дубликат документа", -15374912, () -> ClientState.send("deed", id, 0, 0, false));
            }

            y += cardH + 6;
        }

        if (!cars.isEmpty()) {
            this.fit(g, "МАШИНЫ", 16, y + 2, 144, -3790808);
            y += 13;
        }

        for (JsonElement e : cars) {
            JsonObject c = e.getAsJsonObject();
            CarType t = CarType.byIndex(c.get("type").getAsInt());
            boolean parked = c.get("parked").getAsBoolean();
            int cardH = 68;
            round(g, 14, y, 148, cardH, -1, 4);
            g.fillGradient(17, y + 3, 63, y + 37, -2234642, -4733745);
            this.drawCar(g, t, 17, y + 3, 46, 34, 210.0F);
            int tx = 68;
            int ny = this.para(g, t.title, tx, y + 5, 88, -14671580, 2);
            int loan = c.get("loan").getAsInt();
            this.fit(g, loan >= 0 ? this.loanStatus(loan) : "Оплачена", tx, ny, 88, loan >= 0 ? -4684277 : -13730510);
            this.fit(
                g,
                parked ? "Стоит: " + c.get("x").getAsInt() + ", " + c.get("y").getAsInt() + ", " + c.get("z").getAsInt() : "В гараже — ключи у вас",
                20,
                y + 40,
                136,
                -10525848
            );
            int id = c.get("id").getAsInt();
            this.smallButton(g, 20, y + 50, 136, 14, "Эвакуатор: вернуть ключи", -12232092, () -> ClientState.send("tow", id, 0, 0, false));
            y += cardH + 6;
        }

        this.endPage(g, y);
    }

    private String loanStatus(int loanId) {
        for (JsonElement e : arr("loans")) {
            JsonObject l = e.getAsJsonObject();
            if (l.get("id").getAsInt() == loanId) {
                if (l.get("closed").getAsBoolean()) {
                    return "Кредит погашен";
                }

                return left(l) < 0L ? "Кредит: просрочка!" : "В кредите " + l.get("made").getAsInt() + "/" + l.get("total").getAsInt();
            }
        }

        return "В кредите";
    }

    private static String dimName(String dim) {
        return switch (dim) {
            case "minecraft:overworld" -> "";
            case "minecraft:the_nether" -> " (Незер)";
            case "minecraft:the_end" -> " (Энд)";
            default -> " (" + dim + ")";
        };
    }

    private void drawFood(GuiGraphics g) {
        int y = this.beginPage(g, "Смачна доставка", -1808);
        JsonObject order = obj("food");
        if (order.has("id")) {
            long left = Math.max(0L, order.get("left").getAsLong() - ClientState.elapsed());
            boolean sent = order.get("sent").getAsBoolean() || left == 0L;
            round(g, 14, y, 148, 51, -1542626, 5);
            this.fit(g, "Заказ №" + order.get("id").getAsInt() + " · курьер " + order.get("courier").getAsString(), 20, y + 6, 136, -1);
            this.fit(g, sent ? "Курьер уже рядом с вами!" : "Будет через " + left / 20L + " сек.", 20, y + 18, 136, -1);
            this.fit(
                g,
                order.get("prepaid").getAsBoolean() ? "Оплачено на сайте" : "Оплата курьеру: " + order.get("text").getAsString(),
                20,
                y + 30,
                136,
                -3104
            );
            this.fit(g, "Итого: " + order.get("text").getAsString(), 20, y + 40, 136, -8014);
            y += 57;

            for (JsonElement e : order.getAsJsonArray("items")) {
                this.fit(g, "• " + e.getAsString(), 18, y, 140, -14671580);
                y += 10;
            }

            y = this.para(g, "Курьер подойдёт к вам сам. Если оплата курьеру — нажмите на него, когда подойдёт.", 16, y + 4, 144, -10525848, 99);
            y = this.bigButton(g, y + 4, "Обновить", -1542626, this::refresh);
            this.endPage(g, y);
        } else {
            y = this.para(
                    g,
                    "Еда с доставкой за 30–60 секунд. Выберите отдел, положите в корзину и оформите заказ. У продуктов — срок годности: скоропортящееся храните в холодильнике.",
                    16,
                    y,
                    144,
                    -10525848,
                    99
                )
                + 4;
            List<FoodService.Dish> menu = FoodService.menu();
            double war = Cash.food();
            y = this.warPrices(g, y, Cash.war());
            this.fit(g, "ОТДЕЛЫ", 16, y + 2, 144, -1542626);
            y += 13;

            for (int c = 0; c < FoodService.CATEGORIES.length; c++) {
                int count = 0;
                int inCart = 0;
                FoodService.Dish first = null;

                for (int i = 0; i < menu.size(); i++) {
                    if (menu.get(i).category() == c) {
                        count++;
                        inCart += this.foodQty[i];
                        if (first == null) {
                            first = menu.get(i);
                        }
                    }
                }

                if (first != null) {
                    int cardH = 30;
                    boolean hover = this.hovered(14, y, 148, cardH);
                    round(g, 14, y, 148, cardH, hover ? -8014 : -1, 4);
                    this.itemStack(g, first.item(), 18, y + 7, 1.0F);
                    this.fit(g, FoodService.CATEGORIES[c], 38, y + 5, 100, -14671580);
                    this.fit(
                        g,
                        count + " " + plural(count, "товар", "товара", "товаров") + (inCart > 0 ? " · в корзине " + inCart : ""),
                        38,
                        y + 17,
                        100,
                        inCart > 0 ? -1542626 : -10525848
                    );
                    this.text(g, "›", 152, y + 11, -10525848, false);
                    int cat = c;
                    this.addHit(14, y, 148, cardH, () -> {
                        this.foodCat = cat;
                        this.open(PhoneScreen.Page.FOOD_CAT);
                    });
                    y += cardH + 4;
                }
            }

            int total = 0;
            StringBuilder cart = new StringBuilder();
            y = this.label(g, y + 4, "Корзина");
            boolean any = false;

            for (int i = 0; i < menu.size(); i++) {
                cart.append(this.foodQty[i]).append(',');
                if (this.foodQty[i] != 0) {
                    any = true;
                    FoodService.Dish d = menu.get(i);
                    total += this.foodQty[i] * FoodService.price(d, war);
                    this.itemStack(g, d.item(), 16, y - 1, 0.6F);
                    this.fit(g, d.title() + " × " + this.foodQty[i], 28, y, 100, -14671580);
                    this.fit(g, this.foodQty[i] * FoodService.price(d, war) + " " + Cash.sign(), 128, y, 32, -10525848);
                    y += 10;
                }
            }

            if (!any) {
                this.fit(g, "Пока пусто — загляните в отделы.", 16, y, 144, -10525848);
                y += 10;
            }

            y += 4;
            y = this.label(g, y, "Оплата");
            y = this.segmented(g, y, new String[]{"На сайте", "Курьеру"}, this.foodPrepaid ? 0 : 1, i -> this.foodPrepaid = i == 0);
            round(g, 14, y, 148, 20, -1, 4);
            this.item(g, com.mavmavcat.domkredit.bank.Wallet.CUR, 18, y + 2, 1.0F);
            this.fit(g, "Итого: " + total + " " + Cash.sign() + " · у вас " + Cash.mine(), 37, y + 6, 120, Cash.able() >= total ? -14671580 : -2937041);
            y += 26;
            String cartStr = cart.toString();
            boolean pre = this.foodPrepaid;
            boolean empty = total == 0;
            y = this.bigButton(g, y, empty ? "Корзина пуста" : "Заказать за " + total + " " + Cash.sign(), empty ? -5197648 : -1542626, () -> {
                if (!empty) {
                    ClientState.foodCartSent = true;
                    ClientState.send("food:" + cartStr, 0, 0, 0, pre);
                }
            });
            if (!empty) {
                y = this.bigButton(g, y, "Очистить корзину", -6381922, () -> Arrays.fill(this.foodQty, 0));
            }

            this.endPage(g, y + 8);
        }
    }

    /** Плашка о военной наценке; в мирное время — ничего. */
    private int warPrices(GuiGraphics g, int y, double war) {
        if (war < 1.005) {
            return y;
        }

        round(g, 14, y, 148, 16, -5138, 4);
        this.fit(g, "Военное время: цены +" + Math.round((war - 1.0) * 100.0) + "%", 20, y + 4, 136, -4684277);
        return y + 20;
    }

    private void drawFoodCat(GuiGraphics g) {
        int c = Math.max(0, Math.min(FoodService.CATEGORIES.length - 1, this.foodCat));
        int y = this.beginPage(g, FoodService.CATEGORIES[c], -1808);
        y = this.para(g, FoodService.CATEGORY_HINTS[c], 16, y, 144, -10525848, 99) + 4;
        List<FoodService.Dish> menu = FoodService.menu();
        double war = Cash.food();
        y = this.warPrices(g, y, Cash.war());
        long now = this.minecraft.level != null ? this.minecraft.level.getDayTime() : 0L;
        int total = 0;
        int items = 0;

        for (int i = 0; i < menu.size(); i++) {
            total += this.foodQty[i] * FoodService.price(menu.get(i), war);
            items += this.foodQty[i];
            FoodService.Dish d = menu.get(i);
            if (d.category() == c) {
                int rowH = 34;
                round(g, 14, y, 148, rowH, -1, 4);
                this.itemStack(g, d.item(), 18, y + 5, 1.0F);
                this.fit(g, d.title(), 37, y + 3, 70, -14671580);
                this.item(g, com.mavmavcat.domkredit.bank.Wallet.CUR, 37, y + 12, 0.6F);
                this.fit(g, FoodService.price(d, war) + " " + Cash.sign(), 48, y + 14, 58, -10525848);
                Spoilage.Life life = Spoilage.life(d.item());
                int shelfColor = -10525848;
                String shelf;
                if (life == null) {
                    shelf = "Не портится";
                } else {
                    long exp = Math.round((now + life.outside() * 24000.0) / 1000.0) * 1000L;
                    shelf = "Годен до " + Spoilage.date(exp).replace("день ", "дня ");
                    if (life.needsFridge()) {
                        shelf = shelf + " · ❄ " + Spoilage.days(life.fridge());
                        shelfColor = -14776091;
                    }
                }

                MarketChart.small(g, this.font, shelf, 37.0F, y + 24, shelfColor, 70.0F, 0.75F);
                int idx = i;
                int bx = 112;
                this.smallButton(g, bx, y + 9, 14, 14, "−", -6381922, () -> this.foodQty[idx] = Math.max(0, this.foodQty[idx] - 1));
                this.fit(g, String.valueOf(this.foodQty[i]), bx + 19, y + 12, 10, -14671580);
                this.smallButton(g, bx + 30, y + 9, 14, 14, "+", -1542626, () -> this.foodQty[idx] = Math.min(9, this.foodQty[idx] + 1));
                y += rowH + 4;
            }
        }

        round(g, 14, y, 148, 20, -1, 4);
        this.item(g, com.mavmavcat.domkredit.bank.Wallet.CUR, 18, y + 2, 1.0F);
        this.fit(g, "В корзине " + items + " · " + total + " " + Cash.sign(), 37, y + 6, 120, -14671580);
        y += 26;
        y = this.bigButton(g, y, "К оформлению заказа", -1542626, this::back);
        this.endPage(g, y + 8);
    }

    private void drawJobs(GuiGraphics g) {
        int y = this.beginPage(g, "Робота.ua", -920588);
        y = this.para(g, "Заработок без шахты. Чем сложнее работа, тем дороже платят.", 16, y, 144, -10525848, 99) + 4;
        JsonArray jobs = arr("jobs");

        for (JobType job : JobType.values()) {
            JsonObject st = jobs.size() > job.ordinal() ? jobs.get(job.ordinal()).getAsJsonObject() : new JsonObject();
            y = this.jobCard(g, y, job, st);
        }

        y = this.bigButton(g, y, "Обновить", -9614271, this::refresh);
        this.endPage(g, y + 4);
    }

    private static int num(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsInt() : 0;
    }

    private static long lng(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsLong() : 0L;
    }

    private int jobCard(GuiGraphics g, int y, JobType job, JsonObject st) {
        boolean active = st.has("active") && st.get("active").getAsBoolean();
        long cooldown = Math.max(0L, lng(st, "cooldown") - ClientState.elapsed());
        long left = lng(st, "left") - ClientState.elapsed();
        int progress = num(st, "progress");
        int have = num(st, "have");
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();

        lines.add(switch (job.kind) {
            case QUICK -> "Разовая · сдать " + job.quota + " (" + job.unit + ")";
            case CONTRACT -> "Контракт · " + job.shifts + " смены по 4–7 дн.";
            case COURIER -> "Рейс · срок 3 дня";
        });
        colors.add(-10525848);
        if (job.kind == JobType.Kind.COURIER && active) {
            lines.add("Адрес: X " + num(st, "tx") + ", Z " + num(st, "tz"));
            colors.add(-14671580);
            boolean has = st.has("hasParcel") && st.get("hasParcel").getAsBoolean();
            lines.add(has ? num(st, "dist") + " бл. на " + (st.has("dir") ? st.get("dir").getAsString() : "?") : "Посылки нет в инвентаре!");
            colors.add(has ? -14671580 : -2937041);
            lines.add("Осталось " + duration(Math.max(0L, left)));
            colors.add(left < 24000L ? -2937041 : -10525848);
        } else if (job.kind == JobType.Kind.CONTRACT && active) {
            lines.add("Смена " + (num(st, "shifts") + 1) + "/" + job.shifts + " · зарплата через " + duration(Math.max(0L, left)));
            colors.add(-14671580);
            if (num(st, "strikes") > 0) {
                lines.add("Предупреждение: норма провалена!");
                colors.add(-2937041);
            }
        }

        if (job.handIn() && (job.kind == JobType.Kind.QUICK || active)) {
            lines.add("У вас: " + have + " (" + job.unit + ")");
            colors.add(have >= job.quota - (active ? progress : 0) ? -13730510 : -10525848);
        }

        if (!active && cooldown > 0L) {
            lines.add("Новая заявка через " + duration(cooldown));
            colors.add(-4684277);
        }

        List<FormattedCharSequence> desc = active ? List.of() : this.font.split(Component.literal(job.description), 136);
        boolean bar = active && job.kind == JobType.Kind.CONTRACT;
        int payH = this.payRowHeight(job.kind == JobType.Kind.CONTRACT ? "За смену:" : "Оплата:", job.pay);
        int h = 27 + desc.size() * 10 + lines.size() * 10 + (bar ? 17 : 0) + payH + 1 + (job.bonus.isEmpty() ? 0 : 12) + 1 + 18 + 6;
        round(g, 14, y, 148, h, active ? -1053719 : -1, 4);
        int x = 20;
        int ty = y + 6;
        this.itemStack(g, job.icon, x, ty - 2, 0.75F);
        this.fit(g, job.title, x + 15, ty, 89, -14671580);
        this.fit(g, "★".repeat(job.stars) + "☆".repeat(5 - job.stars), 126, ty, 30, -4684277);
        ty += 11;
        boolean shut = st.has("shut") && st.get("shut").getAsBoolean();
        int rep = st.has("rep") ? num(st, "rep") : 50;
        this.fit(
            g,
            job.employer + (shut ? " · с судимостью не берут" : (num(st, "completed") > 0 ? " · выполнено: " + num(st, "completed") : "") + (rep != 50 ? " · репутация " + rep : "")),
            x, ty, 136, shut || rep < 25 ? -2937041 : rep >= 65 ? -13730510 : -10525848
        );
        ty += 10;

        for (FormattedCharSequence l : desc) {
            g.drawString(this.font, l, x, ty, -10525848, false);
            ty += 10;
        }

        for (int i = 0; i < lines.size(); i++) {
            this.fit(g, lines.get(i), x, ty, 136, colors.get(i));
            ty += 10;
        }

        if (bar) {
            g.fill(x, ty + 1, x + 136, ty + 6, -2433824);
            g.fill(x, ty + 1, x + 136 * Math.min(progress, job.quota) / job.quota, ty + 6, progress >= job.quota ? -13730510 : -9614271);
            this.fit(g, "Норма: " + progress + "/" + job.quota + " " + job.unit, x, ty + 7, 136, progress >= job.quota ? -13730510 : -14671580);
            ty += 17;
        }

        this.payRow(g, x, ++ty, job.kind == JobType.Kind.CONTRACT ? "За смену:" : "Оплата:", job.pay);
        ty += payH + 1;
        if (!job.bonus.isEmpty()) {
            this.payRow(g, x, ty, "Премия:", job.bonus);
            ty += 12;
        }

        ty++;
        int idx = job.ordinal();
        if (!active) {
            boolean ready = cooldown == 0L && (job.kind != JobType.Kind.QUICK || have >= job.quota);

            String label = switch (job.kind) {
                case QUICK -> "Сдать " + job.quota + " и получить";
                case CONTRACT -> "Устроиться";
                case COURIER -> "Взять посылку";
            };
            this.smallButton(g, x, ty, 136, 18, label, ready ? -9614271 : -5197648, () -> ClientState.send("job_take", idx, 0, 0, false));
        } else {
            int half = 66;
            if (!job.handIn()) {
                this.centerIn(g, job == JobType.GUARD ? "Бейте монстров" : "Посылку — в руку", x, x + half, ty + 5, -10525848);
            } else {
                this.smallButton(
                    g, x, ty, half, 18, "Сдать", progress < job.quota && have != 0 ? -13730510 : -5197648, () -> ClientState.send("job_hand", idx, 0, 0, false)
                );
            }

            this.smallButton(
                g,
                x + half + 4,
                ty,
                136 - half - 4,
                18,
                job.kind == JobType.Kind.COURIER ? "Отказаться" : "Уволиться",
                -2937041,
                () -> ClientState.send("job_quit", idx, 0, 0, false)
            );
        }

        return y + h + 6;
    }

    private int payItemsWidth(List<JobType.Pay> pay) {
        int w = 0;

        for (JobType.Pay p : pay) {
            w += 16 + this.font.width("×" + p.count());
        }

        return w;
    }

    private int payRowHeight(String title, List<JobType.Pay> pay) {
        return Math.min(this.font.width(title), 44) + 4 + this.payItemsWidth(pay) > 136 ? 24 : 12;
    }

    private void payRow(GuiGraphics g, int x, int y, String title, List<JobType.Pay> pay) {
        int w = Math.min(this.font.width(title), 44);
        this.fit(g, title, x, y + 3, 44, -14671580);
        int px = x + w + 4;
        if (this.payRowHeight(title, pay) > 12) {
            px = x;
            y += 12;
        }

        for (JobType.Pay p : pay) {
            this.itemStack(g, p.item(), px, y, 0.75F);
            boolean kredo = p.item() == com.mavmavcat.domkredit.ModItems.KREDO;
            String n = kredo ? p.count() + " " + com.mavmavcat.domkredit.bank.Wallet.SIGN : "×" + p.count();
            this.text(g, n, px + 13, y + 3, -14671580, false);
            px += 16 + this.font.width(n);
        }
    }

    private void drawScrap(GuiGraphics g) {
        int y = this.beginPage(g, "Вторсырьё", -920588);
        y = this.para(g, "Скупаем хлам из шахты и простые руды партиями. Чем ценнее — тем выгоднее курс.", 16, y, 144, -10525848, 99) + 4;
        JsonArray have = arr("scrap");
        int total = 0;

        for (int i = 0; i < ScrapService.LOTS.size(); i++) {
            ScrapService.Lot lot = ScrapService.LOTS.get(i);
            int n = have.size() > i ? have.get(i).getAsInt() : 0;
            total += n / lot.per() * lot.amount();
        }

        String sum = total > 0 ? total + " " + com.mavmavcat.domkredit.bank.Wallet.SIGN : "";
        round(g, 14, y, 148, 20, -1, 4);
        this.fit(g, sum.isEmpty() ? "Сдавать пока нечего" : "Итого: " + sum, 20, y + 6, 136, sum.isEmpty() ? -10525848 : -14671580);
        y += 24;
        y = this.bigButton(g, y, "Сдать весь хлам", sum.isEmpty() ? -5197648 : -11171025, () -> ClientState.send("scrap", -1, 0, 0, false));

        for (int i = 0; i < ScrapService.LOTS.size(); i++) {
            ScrapService.Lot lot = ScrapService.LOTS.get(i);
            int n = have.size() > i ? have.get(i).getAsInt() : 0;
            boolean can = n >= lot.per();
            int rowH = 24;
            round(g, 14, y, 148, rowH, -1, 4);
            this.itemStack(g, lot.item(), 17, y + 4, 1.0F);
            this.fit(g, lot.title(), 36, y + 3, 78, -14671580);
            String rate = lot.per() + " шт → " + lot.amount();
            this.fit(g, rate, 36, y + 13, 44, -10525848);
            this.item(g, lot.currency(), 36 + Math.min(44, this.font.width(rate)) + 1, y + 11, 0.6F);
            String cnt = "×" + (n > 999 ? "999+" : String.valueOf(n));
            int cw = Math.min(26, this.font.width(cnt));
            this.fit(g, cnt, 118 - cw, y + 13, 26, can ? -13730510 : -10525848);
            int idx = i;
            this.smallButton(g, 122, y + 4, 36, 16, "Сдать", can ? -11171025 : -5197648, () -> ClientState.send("scrap", idx, 0, 0, false));
            y += rowH + 3;
        }

        this.endPage(g, y + 6);
    }

    private void drawUtil(GuiGraphics g) {
        int y = this.beginPage(g, "ЖКХ", -920588);
        y = this.para(
                g,
                "Свет, вода, газ и домашний интернет. Счёт — раз в 8–10 дней, на оплату сутки. Не оплатили — отключат генератор, розетки, Wi-Fi роутер, воду в кранах и плиту. Уезжаете надолго — нажмите «Приостановить»: счетов не будет, но и света в доме тоже.",
                16,
                y,
                144,
                -10525848,
                99
            )
            + 4;
        JsonObject util = obj("util");
        JsonArray homes = util.has("homes") ? util.getAsJsonArray("homes") : new JsonArray();
        if (homes.isEmpty()) {
            y = this.emptyNote(g, y, "Платить не за что: коммуналка приходит за купленные дома и свой дом, зарегистрированный в Дії.");
        }

        for (JsonElement e : homes) {
            JsonObject h = e.getAsJsonObject();
            int owed = num(h, "owed");
            boolean off = h.get("off").getAsBoolean();
            boolean city = h.has("city") && h.get("city").getAsBoolean();
            boolean paused = h.has("paused") && h.get("paused").getAsBoolean();
            int rowH = 42;
            round(g, 14, y, 148, rowH, -1, 4);
            String state = paused ? "ПАУЗА" : off ? "ОТКЛЮЧЕНО" : (owed > 0 ? "К оплате" : "Подключено");
            int sw = Math.min(60, this.font.width(state));
            this.fit(g, h.get("title").getAsString(), 20, y + 5, 130 - sw, -14671580);
            this.fit(g, state, 156 - sw, y + 5, 60, paused ? -10525848 : off ? -2937041 : (owed > 0 ? -1086464 : -13730510));
            this.fit(g, "Тариф: " + (city ? num(h, "tariff") + " ₮" : Cash.txt(num(h, "tariff"))) + " за период", 20, y + 17, 136, -10525848);
            long next = h.get("next").getAsLong();
            long cut = h.get("cutIn").getAsLong();
            String line;
            if (paused) {
                line = owed > 0 ? "Накопилось " + (city ? owed + " ₮" : Cash.txt(owed)) + " — спишем при включении" : "Счета не идут, дом обесточен";
            } else if (owed > 0) {
                line = "Долг " + (city ? owed + " ₮" : Cash.txt(owed)) + (cut >= 0L ? " · отключат через " + duration(Math.max(0L, cut - ClientState.elapsed())) : "");
            } else {
                line = next >= 0L ? "Следующий счёт через " + duration(Math.max(0L, next - ClientState.elapsed())) : "Счёт ещё не выставлен";
            }

            this.fit(g, line, 20, y + 29, 136, owed > 0 ? -2937041 : -10525848);
            y += rowH + 2;
            int id = h.get("id").getAsInt();
            y = this.bigButton(g, y, paused ? "Возобновить коммуналку" : "Приостановить (дом погаснет)", paused ? -13730510 : -8875876, () -> ClientState.send("util_pause", id, 0, 0, false)) + 2;
        }

        int total = util.has("total") ? util.get("total").getAsInt() : 0;
        int talers = util.has("talers") ? util.get("talers").getAsInt() : 0;
        if (total > 0 || talers > 0) {
            y = this.bigButton(g, y, "Оплатить всё: " + (total > 0 ? Cash.txt(total) : "") + (total > 0 && talers > 0 ? " + " : "") + (talers > 0 ? talers + " ₮" : ""), -1086464, () -> ClientState.send("util_pay", -1, 0, 0, false));
        }

        y = this.bigButton(g, y, "Обновить", -10525848, this::refresh);
        this.endPage(g, y + 4);
    }

    private int warTicks;

    private static final String[] WAR_PHASE = new String[]{"Мир", "Напряжение", "Ультиматум", "ВОЙНА", "Перемирие"};

    private static boolean flag(JsonObject o, String k) {
        return o.has(k) && o.get(k).getAsBoolean();
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) ? o.get(k).getAsString() : "";
    }

    /** Плашка «сейчас закрыто» на странице услуги. */
    private int shut(GuiGraphics g, int y, String id) {
        JsonObject h = obj("war").has("hours") ? obj("war").getAsJsonObject("hours") : new JsonObject();
        for (JsonElement e : h.has("list") ? h.getAsJsonArray("list") : new JsonArray()) {
            JsonObject q = e.getAsJsonObject();
            if (str(q, "id").equals(id) && !flag(q, "open")) {
                List<FormattedCharSequence> lines = this.font.split(Component.literal(str(q, "why")), 134);
                int cardH = lines.size() * 10 + 9;
                round(g, 14, y, 148, cardH, -5138, 4);
                for (int i = 0; i < lines.size(); i++) {
                    g.drawString(this.font, lines.get(i), 20, y + 5 + i * 10, -4684277, false);
                }

                return y + cardH + 5;
            }
        }

        return y;
    }

    /** Режим работы: что открыто прямо сейчас и когда комендантский час. */
    private int hours(GuiGraphics g, int y, JsonObject h, boolean alert) {
        if (!h.has("list") || !flag(h, "war") && !alert) {
            return y;
        }

        int red = -2937041;
        int green = -13730510;
        int dark = -14671580;
        int grey = -10525848;
        JsonArray list = h.getAsJsonArray("list");
        boolean night = flag(h, "night");
        int cardH = 45 + list.size() * 12;
        round(g, 14, y, 148, cardH, -1, 4);
        this.fit(g, "Режим работы", 20, y + 5, 136, dark);
        this.fit(g, "Комендантский час " + str(h, "curfew"), 20, y + 17, 136, night ? red : grey);
        this.fit(g, flag(h, "pass") ? "Пропуск есть — патруль пропустит" : night ? "Сейчас на улицу нельзя" : "Пропуск на ночь — в участке", 20, y + 28, 136, flag(h, "pass") ? green : night ? red : grey);
        int ry = y + 41;
        for (JsonElement e : list) {
            JsonObject q = e.getAsJsonObject();
            boolean open = flag(q, "open");
            g.fill(20, ry + 2, 24, ry + 6, open ? green : red);
            this.fit(g, str(q, "name"), 28, ry, 72, dark);
            this.fit(g, str(q, "hours"), 104, ry, 54, open ? grey : red);
            ry += 12;
        }

        return y + cardH + 4;
    }

    private void drawWar(GuiGraphics g) {
        int y = this.beginPage(g, "Тревога", -920588);
        JsonObject w = obj("war");
        int phase = Math.max(0, Math.min(4, num(w, "phase")));
        boolean alert = flag(w, "alert");
        long gone = ClientState.elapsed();
        int red = -2937041;
        int green = -13730510;
        int dark = -14671580;
        int grey = -10525848;
        round(g, 14, y, 148, 34, alert ? -2937041 : phase == 3 ? -5138 : -1509911, 4);
        this.fit(g, alert ? "ВОЗДУШНАЯ ТРЕВОГА" : "Небо чистое", 20, y + 6, 136, alert ? -1 : phase == 3 ? -4684277 : green);
        this.fit(g, alert ? str(w, "text") : phase == 3 ? "Идёт война, следите за небом" : "Угрозы нет", 20, y + 19, 136, alert ? -1 : dark);
        y += 38;
        // вторая сторона: бьют по обеим странам сразу
        String other = str(w, "other");
        if (!other.isEmpty()) {
            round(g, 14, y, 148, 16, -5138, 4);
            this.fit(g, other, 20, y + 4, 136, -4684277);
            y += 19;
        }

        JsonArray fly = w.has("fly") ? w.getAsJsonArray("fly") : new JsonArray();
        for (JsonElement e : fly) {
            JsonObject f = e.getAsJsonObject();
            long sec = Math.max(0L, lng(f, "sec") - gone / 20L);
            round(g, 14, y, 148, 28, -1, 4);
            g.fill(14, y + 4, 16, y + 24, red);
            this.fit(g, str(f, "what"), 21, y + 5, 100, dark);
            this.fit(g, str(f, "where"), 21, y + 16, 100, grey);
            this.fit(g, sec > 0L ? "~" + sec + " с" : "сейчас!", 126, y + 10, 32, red);
            y += 31;
        }

        if (alert || phase == 3) {
            boolean safe = flag(w, "safe");
            boolean metro = !safe && w.has("shelter");
            round(g, 14, y, 148, metro ? 41 : 30, safe ? -1509911 : -1, 4);
            this.fit(g, safe ? "Вы в укрытии" : "Вы не в укрытии", 20, y + 5, 136, safe ? green : red);
            if (metro) {
                this.fit(g, str(w, "shelterAt"), 20, y + 28, 136, dark);
            }

            this.fit(g, safe ? "Ждите отбоя здесь" : metro ? str(w, "shelter") : "Рядом метро нет: идите в подвал", 20, y + 17, 136, grey);
            y += metro ? 45 : 34;
            if (!safe && w.has("shelter")) {
                y = this.bigButton(g, y, "Довести до укрытия", -13730510, () -> ClientState.send("war", 5, 0, 0, false));
            }
        }

        y = this.hours(g, y, w.has("hours") ? w.getAsJsonObject("hours") : new JsonObject(), alert);

        // стройка: пока не готово — войны не будет
        String wait = str(w, "wait");
        if (!wait.isEmpty()) {
            JsonArray rd = w.has("ready") ? w.getAsJsonArray("ready") : new JsonArray();
            if (rd.size() == 3 && (rd.get(0).getAsInt() < 100 || rd.get(1).getAsInt() < 100 || rd.get(2).getAsInt() < 100)) {
                String[] names = {"Дороги", "Метро", "Электричка"};
                round(g, 14, y, 148, 58, -1, 4);
                this.fit(g, "Страна ещё строится", 20, y + 5, 136, dark);
                for (int i = 0; i < 3; i++) {
                    int v = rd.get(i).getAsInt();
                    int ry = y + 18 + i * 12;
                    this.fit(g, names[i], 20, ry, 54, grey);
                    g.fill(78, ry + 2, 128, ry + 6, -2763307);
                    g.fill(78, ry + 2, 78 + v / 2, ry + 6, v >= 100 ? green : -874240);
                    this.fit(g, v + "%", 132, ry, 26, v >= 100 ? green : dark);
                }

                y += 61;
                y = this.para(g, "Пока всё не достроено, войны не будет.", 16, y, 144, grey, 4) + 3;
            }
        }

        // политика
        int rel = num(w, "rel");
        round(g, 14, y, 148, 54, -1, 4);
        this.fit(g, phase == 3 ? "ВОЙНА · день " + lng(w, "day") : WAR_PHASE[phase], 20, y + 5, 136, phase == 3 ? red : phase == 0 || phase == 4 ? green : -4684277);
        this.fit(
            g,
            switch (phase) {
                case 0 -> "Кредитоград и Штайнбург не ссорятся";
                case 1 -> "Повод: " + str(w, "cause");
                case 2 -> str(w, "aggr") + " грозит войной · " + duration(Math.max(0L, lng(w, "left") - gone));
                case 3 -> "Начал: " + str(w, "aggr") + " · " + str(w, "cause");
                default -> "Осталось тишины: " + duration(Math.max(0L, lng(w, "left") - gone));
            },
            20,
            y + 17,
            136,
            grey
        );
        this.fit(g, "Отношения: " + rel + " из 100", 20, y + 30, 136, dark);
        g.fill(20, y + 43, 156, y + 47, -2763307);
        g.fill(20, y + 43, 20 + 136 * rel / 100, y + 47, rel < 30 ? red : rel < 60 ? -874240 : green);
        y += 58;
        // люди и президенты
        int mk = num(w, "moodK");
        int ms = num(w, "moodS");
        round(g, 14, y, 148, 66, -1, 4);
        this.fit(g, "За мир", 20, y + 5, 136, dark);
        this.fit(g, "Кредитоград", 20, y + 17, 60, grey);
        g.fill(84, y + 19, 134, y + 23, -2763307);
        g.fill(84, y + 19, 84 + mk / 2, y + 23, green);
        this.fit(g, mk + "%", 138, y + 17, 20, dark);
        this.fit(g, "Штайнбург", 20, y + 29, 60, grey);
        g.fill(84, y + 31, 134, y + 35, -2763307);
        g.fill(84, y + 31, 84 + ms / 2, y + 35, green);
        this.fit(g, ms + "%", 138, y + 29, 20, dark);
        this.fit(g, "Президент у нас: " + str(w, "presK"), 20, y + 42, 136, grey);
        this.fit(g, "Президент у них: " + str(w, "presS"), 20, y + 53, 136, grey);
        y += 70;
        for (JsonElement e : w.has("deals") ? w.getAsJsonArray("deals") : new JsonArray()) {
            round(g, 14, y, 148, 16, -1509911, 4);
            this.fit(g, e.getAsString(), 20, y + 4, 136, green);
            y += 19;
        }

        if (phase == 3 || phase == 4) {
            boolean away = flag(w, "away");
            round(g, 14, y, 148, 42, -1, 4);
            this.fit(g, "Наше ПВО: сбито " + num(w, "shot") + ", попаданий " + num(w, "hits"), 20, y + 5, 136, dark);
            this.fit(g, "Штайнбург: сбито " + num(w, "shotF") + ", попаданий " + num(w, "hitsF"), 20, y + 17, 136, dark);
            this.fit(g, "Усиление ПВО +" + num(w, "def") + "%" + (num(w, "kills") > 0 ? " · вы сбили " + num(w, "kills") : ""), 20, y + 29, 136, grey);
            y += 46;
        }

        if (phase == 2 || phase == 3) {
            y = this.bigButton(g, y, "На ПВО: " + Cash.txt(50), -14776091, () -> ClientState.send("war", 0, 50, 0, false));
            y = this.bigButton(g, y, "ПЗРК «Игла»: " + Cash.txt(num(w, "igla")), -12166868, () -> ClientState.send("war", 3, 0, 0, false));
        }

        // деньги во время войны
        int priceK = num(w, "priceK");
        int priceS = num(w, "priceS");
        if (phase >= 2 || priceK > 0 || priceS > 0 || num(w, "bonds") > 0) {
            round(g, 14, y, 148, 54, -1, 4);
            this.fit(g, "Деньги", 20, y + 5, 136, dark);
            this.fit(g, "Цены: у нас +" + priceK + "%, у соседей +" + priceS + "%", 20, y + 17, 136, priceK + priceS > 30 ? red : grey);
            this.fit(g, num(w, "wage") > 0 ? "Зарплата +" + num(w, "wage") + "%, военный сбор " + num(w, "tax") + "%" : "Зарплата обычная", 20, y + 29, 136, grey);
            this.fit(g, "Военных облигаций: " + num(w, "bonds"), 20, y + 41, 136, grey);
            y += 58;
            if (phase == 2 || phase == 3) {
                y = this.bigButton(g, y, "Облигация: " + Cash.txt(num(w, "bond")), -10453621, () -> ClientState.send("war", 6, 0, 0, false));
                y = this.para(g, "Купон " + num(w, "coupon") + " ₭ в день. После войны вернут " + num(w, "bond") + " ₭ и премию.", 16, y, 144, grey, 4) + 3;
            }
        }

        if (phase == 3) {
            y = this.bigButton(g, y, "На переговоры: " + Cash.txt(100), -13730510, () -> ClientState.send("war", 7, 0, 0, false));
            y = this.para(g, "В фонде " + num(w, "fund") + " из 400 ₭. Соберётся — приедут посредники.", 16, y, 144, grey, 4) + 3;
        }

        if (!flag(w, "vote") && phase != 4) {
            this.smallButton(g, 14, y, 72, 16, "За мир", -13730510, () -> ClientState.send("war", 2, 0, 0, false));
            this.smallButton(g, 90, y, 72, 16, "Хватит терпеть", -3790808, () -> ClientState.send("war", 2, 1, 0, false));
            y += 20;
        }

        // граница
        if (phase == 2 || phase == 3) {
            y = this.para(g, "Граница: " + str(w, "travel"), 16, y, 144, grey, 9) + 4;
            if (phase == 3 && flag(w, "away")) {
                y = this.bigButton(g, y, "Эвакуация домой", -4684277, () -> ClientState.send("war", 4, 0, 0, false));
            }
        }

        JsonArray fix = w.has("fix") ? w.getAsJsonArray("fix") : new JsonArray();
        if (!fix.isEmpty()) {
            this.fit(g, "Восстанавливают", 16, y + 2, 144, dark);
            y += 14;
            for (JsonElement e : fix) {
                JsonObject f = e.getAsJsonObject();
                boolean on = flag(f, "on");
                round(g, 14, y, 148, 38, -1, 4);
                this.fit(g, str(f, "where"), 20, y + 5, 136, dark);
                this.fit(g, (on ? "чинят, ещё " : "бригада через ") + duration(Math.max(0L, lng(f, "left") - gone)), 20, y + 16, 136, on ? green : grey);
                this.fit(g, str(f, "at"), 20, y + 27, 136, grey);
                y += 41;
            }
        }

        JsonArray past = w.has("past") ? w.getAsJsonArray("past") : new JsonArray();
        if (!past.isEmpty()) {
            this.fit(g, "Чем кончались войны", 16, y + 2, 144, dark);
            y += 14;
            for (JsonElement e : past) {
                round(g, 14, y, 148, 16, -1, 4);
                this.fit(g, e.getAsString(), 20, y + 4, 136, grey);
                y += 19;
            }
        }

        if (phase == 0 && wait.isEmpty()) {
            y = this.para(g, "Хозяин мира может начать войну сам: в чате /война начать. Закончить: /война мир.", 16, y + 2, 144, grey, 9) + 2;
        }

        y = this.para(
                g,
                "Сирена — идите в метро, подвал или за толстые стены. Тревога идёт волнами: тишина между ними — ещё не отбой. Ночью сирена поднимет с кровати, но лечь снова можно. «Монитор неба» пишет, что летит и куда, «Городские службы» после отбоя — что задето. Всё разбитое чинят: дороги — за день, электростанцию — дольше.",
                16,
                y + 2,
                144,
                grey,
                99
            )
            + 4;
        y = this.bigButton(g, y, flag(w, "off") ? "Войны: выключены" : "Войны: включены", grey, () -> ClientState.send("war", 1, 0, 0, false));
        this.endPage(g, y + 4);
    }

    /** Что развёрнуто на странице полиции: 1 — кодекс, 2 — права. */
    private int code;

    private void drawPolice(GuiGraphics g) {
        int y = this.beginPage(g, "Полиция", -920588);
        JsonObject law = obj("law");
        String wanted = law.has("wanted") ? law.get("wanted").getAsString() : "";
        int fines = law.has("fines") ? law.get("fines").getAsInt() : 0;
        boolean jailed = law.has("jailed") && law.get("jailed").getAsBoolean();
        round(g, 14, y, 148, 32, !jailed && wanted.isEmpty() ? -1509911 : -5138, 4);
        if (jailed) {
            int left = num(law, "jailLeft");
            String[] stage = {"Вы под стражей", "Везут в участок", "Изолятор", "Допрос", "Суд", "Камера участка", "Колония № 7"};
            this.fit(g, stage[Math.max(0, Math.min(stage.length - 1, num(law, "stage")))], 20, y + 5, 136, -2937041);
            this.fit(g, left > 0 ? "До освобождения " + left / 60 + ":" + String.format("%02d", left % 60) : "Дело ещё идёт", 20, y + 18, 136, -14671580);
        } else if (!wanted.isEmpty()) {
            int halt = num(law, "halt");
            this.fit(g, halt == 1 ? "В РОЗЫСКЕ · тревога, выезда нет" : halt == 2 ? "В РОЗЫСКЕ · участок чинят" : halt == 3 ? "В РОЗЫСКЕ · вы за границей" : "ВЫ В РОЗЫСКЕ", 20, y + 5, 136, -2937041);
            this.fit(g, wanted, 20, y + 18, 136, -14671580);
        } else {
            int probation = num(law, "probation");
            int record = law.has("record") ? num(law, "record") : 0;
            this.fit(g, probation > 0 ? "Условный срок" : record > 0 ? "Судимость: " + law.get("crime").getAsString() : "Нарушений нет", 20, y + 5, 136, probation > 0 || record > 0 ? -3707136 : -13730510);
            this.fit(
                g,
                probation > 0 ? "Осталось дней: " + probation + ". Не нарушайте!" : record > 0 ? "Погасится через " + record + " дн. Раньше — в участке" : "Соблюдайте порядок!", 20, y + 18, 136, -10525848
            );
        }

        y += 36;
        String deeds = law.has("deeds") ? law.get("deeds").getAsString() : "";
        if (!deeds.isEmpty()) {
            y = this.para(g, "И ещё в деле: " + deeds + ". Чем длиннее список, тем жёстче берут.", 16, y, 144, -2937041, 4) + 4;
        }

        String abroad = law.has("abroad") ? law.get("abroad").getAsString() : "";
        if (!abroad.isEmpty()) {
            y = this.para(g, abroad, 16, y, 144, -14671580, 9) + 5;
        }

        if (fines > 0) {
            long fineLeft = law.has("fineLeft") ? law.get("fineLeft").getAsLong() : -1L;
            round(g, 14, y, 148, 30, -1, 4);
            this.fit(g, "Штраф: " + fines + " ₭", 20, y + 5, 136, -14671580);
            this.fit(
                g,
                fineLeft > 0L
                    ? "Оплатить в течение " + duration(Math.max(0L, fineLeft - ClientState.elapsed()))
                    : (fineLeft == 0L ? "Срок оплаты вышел — вас ищут" : "Оплачивается через Дію"),
                20,
                y + 17,
                136,
                fineLeft == 0L ? -2937041 : -10525848
            );
            y += 34;
            y = this.bigButton(g, y, "Оплатить штраф", -14931110, () -> ClientState.send("diia_fines", 0, 0, 0, false));
        }

        JsonObject house = law.has("house") ? law.getAsJsonObject("house") : new JsonObject();
        if (house.has("where")) {
            round(g, 14, y, 148, 42, -1, 4);
            this.fit(g, "Участок: " + house.get("where").getAsString(), 20, y + 5, 136, -14671580);
            this.fit(g, "Штраф у дежурного — скидка " + num(house, "discount") + "%", 20, y + 17, 136, -13730510);
            boolean mine = house.has("volunteer") && house.get("volunteer").getAsBoolean();
            this.fit(
                g,
                mine
                    ? house.get("rank").getAsString() + " · обходов " + num(house, "patrols") + " · задержаний " + num(house, "catches")
                    : "Начальник набирает дружину — за кредо",
                20,
                y + 29,
                136,
                -10525848
            );
            y += 46;
        }

        round(g, 14, y, 148, 20, -1, 4);
        this.fit(g, "Задержаний: " + num(law, "arrests") + " · протоколов: " + num(law, "offenses") + " · приговоров: " + num(law, "convictions"), 20, y + 6, 136, -10525848);
        y += 24;
        String history = law.has("history") ? law.get("history").getAsString() : "";
        if (!history.isEmpty()) {
            y = this.para(g, "Ваше дело", 16, y, 144, -14671580, 1) + 2;
            y = this.para(g, history, 16, y, 144, -10525848, 24) + 6;
        }

        y = this.para(
                g,
                "Чужой дом заперт: постучите (ЛКМ по двери) или позвоните в звонок — хозяин может пустить. Зашли без спроса — предупреждение, потом штраф, потом наряд. Дома банка под сигнализацией: сломали второй блок — патруль уже едет. Услышали «Руки за голову!» — замрите или присядьте. Дальше участок, допрос и суд: штраф, условный срок, камера или колония. Признание, адвокат и возмещение ущерба смягчают приговор, побег и ложь — наоборот. При задержании обыск: забирают всё, законное вернут на выходе. В воздушную тревогу никого не берут, а разбитый участок только ищет.",
                16,
                y,
                144,
                -10525848,
                99
            )
            + 4;
        y = this.bigButton(g, y, this.code == 1 ? "Кодекс — свернуть" : "Кодекс: статьи и наказания", -14931110, () -> this.code = this.code == 1 ? 0 : 1);
        if (this.code == 1) {
            for (Code.Article a : Code.ARTICLES) {
                y = this.para(g, "Ст. " + a.number() + ". " + a.title(), 16, y, 144, -2937041, 3) + 1;
                y = this.para(g, a.text(), 16, y, 144, -14671580, 9) + 1;
                String price = a.punish();
                if (!price.isEmpty()) {
                    y = this.para(g, price, 16, y, 144, -13730510, 9) + 1;
                }

                y += 5;
            }

            y = this.para(g, "Мягче: " + String.join(", ", Code.SOFT) + ".", 16, y, 144, -13730510, 5) + 2;
            y = this.para(g, "Строже: " + String.join(", ", Code.HARD) + ".", 16, y, 144, -2937041, 5) + 6;
        }

        y = this.bigButton(g, y, this.code == 2 ? "Права — свернуть" : "Права задержанного", -14931110, () -> this.code = this.code == 2 ? 0 : 2);
        if (this.code == 2) {
            for (String s : Code.RIGHTS) {
                y = this.para(g, "• " + s, 16, y, 144, -14671580, 9) + 3;
            }

            y += 4;
        }

        y = this.bigButton(g, y, "Обновить", -10525848, this::refresh);
        this.endPage(g, y + 4);
    }

    private void drawSale(GuiGraphics g) {
        int y = this.beginPage(g, "АН «Ключ»", -920588);
        y = this.para(
                g,
                "Продайте дом: оценщик приедет, осмотрит и назовёт цену. Потом — объявление и покупатели. Долг по кредиту гасится из суммы сделки.",
                16,
                y,
                144,
                -10525848,
                99
            )
            + 4;
        JsonArray sales = arr("sales");
        if (sales.isEmpty()) {
            y = this.emptyNote(g, y, "Продавать нечего. Можно продать построенный дом из «Дома» или свой дом, зарегистрированный в Дії.");
        }

        for (JsonElement e : sales) {
            y = this.saleCard(g, y, e.getAsJsonObject());
        }

        y = this.bigButton(g, y, "Обновить", -16742021, this::refresh);
        this.endPage(g, y + 4);
    }

    private int saleCard(GuiGraphics g, int y, JsonObject s) {
        int id = num(s, "id");
        int state = num(s, "state");
        int debt = num(s, "debt");
        long left = lng(s, "left") - ClientState.elapsed();
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        lines.add("X " + num(s, "x") + ", Z " + num(s, "z"));
        colors.add(-10525848);
        if (debt > 0) {
            lines.add("Долг банку: " + Cash.txt(debt) + " — погасится из сделки");
            colors.add(-4684277);
        }

        String blocked = s.has("blocked") ? s.get("blocked").getAsString() : null;
        List<FormattedCharSequence> warn = blocked == null ? List.of() : this.font.split(Component.literal(blocked), 136);
        switch (state) {
            case 1:
                lines.add("Оценщик в пути — встретьте его у дома");
                colors.add(-16742021);
                break;
            case 2:
                lines.add("Оценка: " + Cash.txt(num(s, "value")));
                colors.add(-14671580);
                lines.add("Действует ещё " + duration(Math.max(0L, left)));
                colors.add(-10525848);
                break;
            case 3:
                lines.add("В продаже за " + Cash.txt(num(s, "value")));
                colors.add(-14671580);
                lines.add("Ищем покупателя…");
                colors.add(-10525848);
                break;
            case 4:
                lines.add(s.get("buyer").getAsString() + " предлагает:");
                colors.add(-14671580);
                lines.add(Cash.txt(num(s, "offer")) + " (оценка " + Cash.price(num(s, "value")) + ")");
                colors.add(-13730510);
        }

        int buttons = blocked != null ? 0 : (state == 0 ? 1 : (state == 1 ? 0 : 2));
        int photoH = num(s, "type") >= 0 ? 50 : 0;
        int h = 6 + photoH + (photoH > 0 ? 4 : 0) + 11 + lines.size() * 10 + warn.size() * 10 + buttons * 22 + 4;
        round(g, 14, y, 148, h, state == 4 ? -1509911 : -1, 4);
        int x = 20;
        int ty = y + 6;
        if (photoH > 0) {
            HousePhoto.of(HouseType.byIndex(num(s, "type")), s.get("furnished").getAsBoolean()).draw(g, x, ty, 136, photoH, true);
            ty += photoH + 4;
        }

        this.fit(g, s.get("title").getAsString(), x, ty, 136, -14671580);
        ty += 11;

        for (int i = 0; i < lines.size(); i++) {
            this.fit(g, lines.get(i), x, ty, 136, colors.get(i));
            ty += 10;
        }

        for (FormattedCharSequence l : warn) {
            g.drawString(this.font, l, x, ty, -2937041, false);
            ty += 10;
        }

        ty += 2;
        if (blocked != null) {
            return y + h + 6;
        }

        switch (state) {
            case 0:
                this.smallButton(g, x, ty, 136, 18, "Вызвать оценщика", -16742021, () -> ClientState.send("sale_appraise", id, 0, 0, false));
            case 1:
            default:
                break;
            case 2:
                this.smallButton(g, x, ty, 136, 18, "Выставить на продажу", -16742021, () -> ClientState.send("sale_list", id, 0, 0, false));
                this.smallButton(
                    g, x, ty + 22, 136, 18, "Продать банку сразу: " + Cash.txt(num(s, "bank")), -4684277, () -> ClientState.send("sale_bank", id, 0, 0, false)
                );
                break;
            case 3:
                this.smallButton(g, x, ty, 136, 18, "Снять с продажи", -6381922, () -> ClientState.send("sale_unlist", id, 0, 0, false));
                this.smallButton(
                    g, x, ty + 22, 136, 18, "Продать банку сразу: " + Cash.txt(num(s, "bank")), -4684277, () -> ClientState.send("sale_bank", id, 0, 0, false)
                );
                break;
            case 4:
                this.smallButton(g, x, ty, 136, 18, "Продать за " + Cash.txt(num(s, "offer")), -13730510, () -> ClientState.send("sale_accept", id, 0, 0, false));
                this.smallButton(g, x, ty + 22, 136, 18, "Отказать покупателю", -2937041, () -> ClientState.send("sale_decline", id, 0, 0, false));
        }

        return y + h + 6;
    }

    private boolean isMarketPage() {
        return this.page == PhoneScreen.Page.MARKET
            || this.page == PhoneScreen.Page.COIN
            || this.page == PhoneScreen.Page.CWALLET
            || this.page == PhoneScreen.Page.NEWS;
    }

    private int marketPageCode() {
        return switch (this.page) {
            case COIN -> 1;
            case CWALLET -> 2;
            case NEWS -> 3;
            default -> 0;
        };
    }

    private void pollMarket() {
        ClientState.send("mkt", this.mktCoin, this.mktTf, this.marketPageCode(), ClientState.newsVersion, false);
    }

    @Override
    public void tick() {
        super.tick();
        if ((this.page == PhoneScreen.Page.FURN || this.page == PhoneScreen.Page.HOME) && !furnOrders().isEmpty() && ++this.furnTicks % 40 == 0) {
            this.refresh();
        }

        // тревога живая: пока страница открыта, цели и секунды обновляются сами
        if (this.page == PhoneScreen.Page.WAR && ++this.warTicks % (SkyClient.alert() ? 20 : 60) == 0) {
            this.refresh();
        }

        if (!this.isMarketPage()) {
            this.lastMarketKey = "";
        } else {
            String key = this.page + "/" + this.mktCoin + "/" + this.mktTf;
            if (!key.equals(this.lastMarketKey) || ++this.marketTicks % 20 == 0) {
                this.lastMarketKey = key;
                this.pollMarket();
            }
        }
    }

    private static JsonObject mkt() {
        return ClientState.market;
    }

    private static JsonArray marr(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
    }

    private static double dbl(JsonArray a, int i) {
        return a.size() > i ? a.get(i).getAsDouble() : 0.0;
    }

    private static double dget(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsDouble() : 0.0;
    }

    private JsonObject coinData(int i) {
        JsonArray coins = marr(mkt(), "coins");
        return coins.size() > i ? coins.get(i).getAsJsonObject() : new JsonObject();
    }

    private double coinPrice(int i) {
        double head = ClientState.headPrice(i);
        return Double.isNaN(head) ? dget(this.coinData(i), "p") : head;
    }

    private static String q(double base, int ore) {
        return MarketService.fmt(base / Coin.ORE_VALUE[ore]);
    }

    private static String pct(double now, double was) {
        if (was <= 0.0) {
            return "0.00%";
        }

        double v = (now / was - 1.0) * 100.0;
        return Math.abs(v) < 0.005 ? "0.00%" : (v >= 0.0 ? "+" : "") + String.format(Locale.ROOT, Math.abs(v) >= 100.0 ? "%.0f" : "%.2f", v) + "%";
    }

    private double equity() {
        JsonObject acc = this.account();
        double eq = 0.0;
        JsonArray bal = marr(acc, "bal");

        for (int i = 0; i < Coin.ORES; i++) {
            eq += dbl(bal, i) * Coin.ORE_VALUE[i];
        }

        JsonArray hold = marr(acc, "hold");

        for (int i = 0; i < Coin.values().length; i++) {
            eq += dbl(hold, i) * this.coinPrice(i);
        }

        for (JsonElement e : marr(acc, "pos")) {
            JsonObject p = e.getAsJsonObject();
            int ore = p.get("ore").getAsInt();
            eq += (dget(p, "m") + this.livePnl(p)) * Coin.ORE_VALUE[ore];
        }

        return eq;
    }

    private double livePnl(JsonObject p) {
        double mark = this.coinPrice(p.get("c").getAsInt());
        if (mark <= 0.0) {
            return dget(p, "pnl");
        }

        int ore = p.get("ore").getAsInt();
        return dget(p, "sz") * (mark - dget(p, "e")) * (p.get("long").getAsBoolean() ? 1 : -1) / Coin.ORE_VALUE[ore];
    }

    private JsonObject account() {
        return mkt().has("acc") ? mkt().getAsJsonObject("acc") : new JsonObject();
    }

    private static long marketNow() {
        long sec = mkt().has("sec") ? mkt().get("sec").getAsLong() : 0L;
        return sec + Math.max(0L, (System.currentTimeMillis() - ClientState.marketAtMs) / 1000L);
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        // Те же пиксели, что и раньше (по одному fill 1×1), но подряд идущие в одном столбце или строке
        // склеиваются в один прямоугольник: в списке монет это тысячи вызовов за кадр вместо сотен.
        int ax = 0;
        int ay = 0;
        int bx = -1;
        int by = -1;

        for (int i = 0; i <= steps; i++) {
            int x = x0 + (steps == 0 ? 0 : (x1 - x0) * i / steps);
            int y = y0 + (steps == 0 ? 0 : (y1 - y0) * i / steps);
            if (bx >= ax) {
                boolean column = ax == bx && x == ax && y >= ay - 1 && y <= by + 1;
                boolean row = ay == by && y == ay && x >= ax - 1 && x <= bx + 1;
                if (column && (ay != by || !row || x == ax)) {
                    ay = Math.min(ay, y);
                    by = Math.max(by, y);
                    continue;
                }

                if (row) {
                    ax = Math.min(ax, x);
                    bx = Math.max(bx, x);
                    continue;
                }

                g.fill(ax, ay, bx + 1, by + 1, color);
            }

            ax = x;
            bx = x;
            ay = y;
            by = y;
        }

        if (bx >= ax) {
            g.fill(ax, ay, bx + 1, by + 1, color);
        }
    }

    private void coinBadge(GuiGraphics g, Coin c, int x, int y, int size) {
        round(g, x, y, size, size, c.color, size / 2);
        String s = c.ticker.substring(0, 1);
        this.text(g, s, x + size / 2 - this.font.width(s) / 2 + 1, y + (size - 8) / 2 + 1, -1, false);
    }

    private void oreIcon(GuiGraphics g, int ore, int x, int y, float s) {
        this.itemStack(g, Coin.oreItem(ore), x, y, s);
    }

    private int oreSelector(GuiGraphics g, int y) {
        int w = 21;

        for (int k = 0; k < Coin.ORES; k++) {
            int ore = Coin.ORE_ORDER[k];
            int x = 14 + k * w;
            boolean sel = ore == this.mktQuote;
            round(g, x + 1, y, w - 2, 18, sel ? -547328 : -14934492, 3);
            this.oreIcon(g, ore, x + w / 2 - 6, y + 3, 0.75F);
            int o = ore;
            this.addHit(x, y, w, 18, () -> this.mktQuote = o);
        }

        return y + 22;
    }

    private int darkButton(GuiGraphics g, int x, int y, int w, int h, String label, int color, Runnable action) {
        boolean hover = this.hovered(x, y, w, h);
        round(g, x, y, w, h, hover ? lighter(color) : color, 3);
        this.centerIn(g, label, x + 2, x + w - 2, y + (h - 8) / 2, color == -547328 ? -15724268 : -1);
        this.addHit(x, y, w, h, action);
        return y + h + 4;
    }

    private int darkSegmented(GuiGraphics g, int y, String[] options, int selected, int accent, PhoneScreen.IntAction action) {
        return this.darkSegmentedAt(g, 14, y, 148, options, selected, accent, action);
    }

    private int darkSegmentedAt(GuiGraphics g, int x, int y, int w, String[] options, int selected, int accent, PhoneScreen.IntAction action) {
        int n = options.length;
        round(g, x, y, w, 15, -14934492, 3);

        for (int i = 0; i < n; i++) {
            int x0 = x + w * i / n;
            int x1 = x + w * (i + 1) / n;
            if (i == selected) {
                round(g, x0 + 1, y + 1, x1 - x0 - 2, 13, accent, 3);
            }

            this.centerIn(g, options[i], x0 + 2, x1 - 2, y + 4, i == selected ? (accent == -547328 ? -15724268 : -1) : -7630952);
            int idx = i;
            this.addHit(x0, y, x1 - x0, 15, () -> action.run(idx));
        }

        return y + 19;
    }

    private void chip(GuiGraphics g, int x, int y, int w, String s, boolean up) {
        round(g, x, y, w, 11, up ? -14634388 : -1096374, 2);
        this.centerIn(g, s, x + 1, x + w - 1, y + 2, -1);
    }

    private void drawMarket(GuiGraphics g) {
        int y = this.beginPage(g, "БанкоБит", -15724268);
        if (!mkt().has("coins")) {
            y = this.para(g, "Подключение к бирже…", 16, y + 4, 144, -7630952, 2);
            this.endPage(g, y);
        } else {
            round(g, 14, y, 148, 40, -14934492, 4);
            this.fit(g, "Активы на бирже", 20, y + 5, 86, -7630952);
            this.fit(g, "≈ " + q(this.equity(), this.mktQuote) + " " + Coin.ORE_SHORT[this.mktQuote], 20, y + 16, 86, -1381137);
            double real = dget(this.account(), "real");
            this.fit(g, "Итог сделок: " + (real >= 0.0 ? "+" : "") + q(real, this.mktQuote), 20, y + 28, 86, real >= 0.0 ? -14634388 : -1096374);
            this.darkButton(g, 112, y + 4, 46, 15, "Кошелёк", -547328, () -> this.open(PhoneScreen.Page.CWALLET));
            this.darkButton(g, 112, y + 21, 46, 15, "Новости", -14013131, () -> {
                this.newsFilter = 0;
                this.open(PhoneScreen.Page.NEWS);
            });
            y += 44;
            y = this.oreSelector(g, y);
            y = this.newsPreview(g, y, -1, 2);
            this.fit(g, "Монета", 18, y, 50, -7630952);
            this.fit(g, "Цена · 1 ч", 108, y, 52, -7630952);
            y += 10;

            for (Coin c : Coin.values()) {
                JsonObject d = this.coinData(c.ordinal());
                double now = dget(d, "p");
                double was = dget(d, "h1");
                boolean up = now >= was;
                int rowH = 26;
                boolean hover = this.hovered(14, y, 148, rowH);
                round(g, 14, y, 148, rowH, hover ? -14013131 : -14934492, 3);
                this.coinBadge(g, c, 17, y + 6, 14);
                this.fit(g, c.ticker, 34, y + 4, 40, -1381137);
                this.fit(g, c.title, 34, y + 14, 40, -7630952);
                JsonArray sp = marr(d, "sp");
                if (sp.size() > 1) {
                    double lo = Double.MAX_VALUE;
                    double hi = 0.0;

                    for (JsonElement e : sp) {
                        lo = Math.min(lo, e.getAsDouble());
                        hi = Math.max(hi, e.getAsDouble());
                    }

                    int sx = 76;
                    int sw = 30;
                    int sy = y + 5;
                    int sh = 16;
                    int px = -1;
                    int py = -1;

                    for (int i = 0; i < sp.size(); i++) {
                        int xx = sx + sw * i / (sp.size() - 1);
                        int yy = sy + sh - 1 - (int)Math.round((sp.get(i).getAsDouble() - lo) / Math.max(1.0E-12, hi - lo) * (sh - 1));
                        if (px >= 0) {
                            line(g, px, py, xx, yy, up ? -14634388 : -1096374);
                        }

                        px = xx;
                        py = yy;
                    }
                }

                String price = q(now, this.mktQuote);
                int pw = Math.min(50, this.font.width(price));
                this.fit(g, price, 158 - pw, y + 4, 50, -1381137);
                this.chip(g, 116, y + 14, 42, pct(now, was), up);
                int idx = c.ordinal();
                this.addHit(14, y, 148, rowH, () -> {
                    this.mktCoin = idx;
                    this.open(PhoneScreen.Page.COIN);
                });
                y += rowH + 3;
            }

            y = this.para(g, "Цены — игровая симуляция: тренды, новости, пампы. Торгуйте тем, что не жалко потерять!", 16, y + 2, 144, -7630952, 4);
            this.endPage(g, y + 4);
        }
    }

    private void drawCoin(GuiGraphics g) {
        Coin c = Coin.byIndex(this.mktCoin);
        int y = this.beginPage(g, c.ticker + " / " + Coin.ORE_SHORT[this.mktQuote].toUpperCase(), -15724268);
        if (!mkt().has("coins")) {
            this.endPage(g, y);
        } else {
            JsonObject d = this.coinData(c.ordinal());
            MarketChart.Frame fr = MarketChart.frame(c.ordinal(), this.mktTf);
            double now = fr != null ? fr.head : this.coinPrice(c.ordinal());
            double h1 = dget(d, "h1");
            double h24 = dget(d, "h24");
            boolean tickUp = fr != null ? fr.headUp : now >= h1;
            this.coinBadge(g, c, 16, y + 1, 12);
            this.fit(g, c.title, 32, y + 3, 70, -7630952);
            this.chip(g, 108, y + 1, 52, "24ч " + pct(now, h24), now >= h24);
            y += 15;
            g.pose().pushMatrix();
            g.pose().translate(16.0F, y);
            String ps = q(now, this.mktQuote);
            float k = Math.min(1.7F, 88.0F / Math.max(1, this.font.width(ps)));
            g.pose().scale(k, k);
            g.drawString(this.font, ps, 0, 0, tickUp ? -14634388 : -1096374, false);
            g.pose().popMatrix();
            this.fit(g, "1ч " + pct(now, h1), 116, y + 3, 44, now >= h1 ? -14634388 : -1096374);
            y += 17;
            this.fit(g, "24ч: макс " + q(dget(mkt(), "hi24"), this.mktQuote) + " · мин " + q(dget(mkt(), "lo24"), this.mktQuote), 16, y, 136, -7630952);
            y += 12;
            this.darkSegmentedAt(g, 14, y, 112, MarketService.TF_NAMES, this.mktTf, -14013131, ix -> this.mktTf = ix);
            this.darkButton(g, 128, y, 34, 15, this.mktLine ? "Свечи" : "Линия", -14013131, () -> this.mktLine = !this.mktLine);
            y += 19;
            int chartH = 110;
            round(g, 14, y, 148, chartH, -14934492, 3);
            float ss = this.scale * this.minecraft.getWindow().getGuiScale();
            if (MobileConfig.get().perfActive()) {
                // График рисуется столбиками по физическим пикселям (на телефоне ~3.5 на пиксель интерфейса,
                // ~800 элементов в кадр). Внутреннее разрешение x2 выглядит так же гладко, а работы почти вдвое меньше.
                ss = Math.min(ss, MobileConfig.get().chartResolution);
            }
            JsonObject acc = this.account();
            this.noSwipe = new int[]{15, y + 1, 146, chartH - 2};
            long dkmC0 = PerfTimer.start();
            this.chart.draw(g, this.font, 15, y + 1, 146, chartH - 2, ss, this.mouseX, this.mouseY, c.ordinal(), this.mktTf, this.mktQuote, this.mktLine, acc);
            PerfTimer.stop("phoneChart", dkmC0);
            y += chartH + 4;
            y = this.newsPreview(g, y, c.ordinal(), 1);
            y = this.darkSegmented(g, y, new String[]{"Спот", "Фьючерсы"}, this.mktFutures ? 1 : 0, -547328, ix -> this.mktFutures = ix == 1);
            y = this.oreSelector(g, y);
            double bal = dbl(marr(acc, "bal"), this.mktQuote);
            this.fit(g, "Доступно: " + MarketService.fmt(bal) + " " + Coin.ORE_SHORT[this.mktQuote], 16, y, 136, -1381137);
            y += 10;
            if (!this.mktFutures) {
                double hold = dbl(marr(acc, "hold"), c.ordinal());
                this.fit(
                    g,
                    "У вас: " + MarketService.fmt(hold) + " " + c.ticker + " ≈ " + q(hold * now, this.mktQuote) + " " + Coin.ORE_SHORT[this.mktQuote],
                    16,
                    y,
                    136,
                    -7630952
                );
                y += 12;
                double entry = dbl(marr(acc, "entry"), c.ordinal());
                if (hold > 1.0E-12 && entry > 0.0) {
                    double pnl = hold * (now - entry);
                    double pc = (now / entry - 1.0) * 100.0;
                    round(g, 14, y, 148, 44, -14934492, 3);
                    this.fit(g, "Вход: " + q(entry, this.mktQuote) + " " + Coin.ORE_SHORT[this.mktQuote], 18, y + 3, 136, -1381137);
                    this.fit(
                        g,
                        "PnL: " + (pnl >= 0.0 ? "+" : "") + q(pnl, this.mktQuote) + " (" + String.format(Locale.ROOT, "%+.2f", pc) + "%)",
                        18,
                        y + 13,
                        136,
                        pnl >= 0.0 ? -14634388 : -1096374
                    );
                    JsonArray ord = marr(acc, "orders").size() > c.ordinal() ? marr(acc, "orders").get(c.ordinal()).getAsJsonArray() : new JsonArray();
                    double tp = dbl(ord, 0);
                    double sl = dbl(ord, 1);
                    this.fit(g, "TP " + (tp > 0.0 ? q(tp, this.mktQuote) : "—") + " · SL " + (sl > 0.0 ? q(sl, this.mktQuote) : "—"), 18, y + 23, 136, -7630952);
                    boolean ordered = tp > 0.0 || sl > 0.0;
                    int payIn = ordered && ord.size() > 2 ? Math.max(0, Math.min(Coin.ORE_SHORT.length - 1, ord.get(2).getAsInt())) : this.mktQuote;
                    this.fit(g, "Сработает — продам всё за " + Coin.ORE_SHORT[payIn], 18, y + 33, 136, -7630952);
                    y += 48;
                    // подсвечено то, что стоит на самой монете, а не последнее нажатое на другой
                    y = this.tpSlRows(
                        g,
                        y,
                        presetOf(tp, entry, true, MarketService.TP_PCT),
                        presetOf(sl, entry, false, MarketService.SL_PCT),
                        (tpI, slI) -> ClientState.send("mkt_spot_tpsl", this.mktCoin, tpI, slI, this.mktQuote, false)
                    );
                }

                y = this.amountStepper(g, y, bal);
                int amt = this.mktAmount;
                y = this.darkButton(
                    g,
                    14,
                    y,
                    148,
                    18,
                    "Купить " + c.ticker + " на " + amt + " " + Coin.ORE_SHORT[this.mktQuote],
                    -14634388,
                    () -> ClientState.send("mkt_buy", this.mktCoin, this.mktQuote, amt, false)
                );
                int w = 46;
                int[] pcts = new int[]{25, 50, 100};

                for (int i = 0; i < 3; i++) {
                    int pc = pcts[i];
                    this.darkButton(
                        g,
                        14 + i * (w + 4),
                        y,
                        w,
                        18,
                        "Прод. " + pc + "%",
                        -1096374,
                        () -> ClientState.send("mkt_sell", this.mktCoin, this.mktQuote, pc, false)
                    );
                }

                y += 22;
                y = this.para(g, "Комиссия спота 0,1%. Монеты хранятся на бирже, продать можно за любую руду.", 16, y, 144, -7630952, 5) + 2;
            } else {
                y = this.darkSegmented(
                    g, y, new String[]{"LONG ↑", "SHORT ↓"}, this.mktLong ? 0 : 1, this.mktLong ? -14634388 : -1096374, ix -> this.mktLong = ix == 0
                );
                String[] levs = new String[MarketService.LEVERAGES.length];

                for (int i = 0; i < levs.length; i++) {
                    levs[i] = "×" + MarketService.LEVERAGES[i];
                }

                y = this.darkSegmented(g, y, levs, this.mktLev, -547328, ix -> this.mktLev = ix);
                y = this.amountStepper(g, y, bal);
                int lev = MarketService.LEVERAGES[this.mktLev];
                double size = now > 0.0 ? this.mktAmount * Coin.ORE_VALUE[this.mktQuote] * lev / now : 0.0;
                double liq = this.mktLong ? now * (1.0 - 0.9 / lev) : now * (1.0 + 0.9 / lev);
                this.fit(g, "Размер ≈ " + MarketService.fmt(size) + " " + c.ticker, 16, y, 136, -7630952);
                this.fit(g, "Ликвидация ≈ " + q(liq, this.mktQuote), 16, y + 10, 136, -26624);
                y += 22;
                y = this.tpSlRows(g, y, this.mktTp, this.mktSl, (tpI, slI) -> {
                    this.mktTp = tpI;
                    this.mktSl = slI;
                });
                double tpP = MarketService.TP_PCT[this.mktTp] / 100.0;
                double slP = MarketService.SL_PCT[this.mktSl] / 100.0;
                if (tpP > 0.0 || slP > 0.0) {
                    String t = (
                            tpP > 0.0
                                ? "TP " + q(now * (this.mktLong ? 1.0 + tpP : 1.0 - tpP), this.mktQuote) + " (+" + Math.round(tpP * lev * 100.0) + "%)"
                                : ""
                        )
                        + (tpP > 0.0 && slP > 0.0 ? " · " : "")
                        + (
                            slP > 0.0
                                ? "SL " + q(now * (this.mktLong ? 1.0 - slP : 1.0 + slP), this.mktQuote) + " (−" + Math.round(slP * lev * 100.0) + "%)"
                                : ""
                        );
                    this.fit(g, t, 16, y, 136, -7630952);
                    y += 11;
                }

                int amt = this.mktAmount;
                int code = this.mktLev | this.mktTp << 4 | this.mktSl << 8;
                boolean lg = this.mktLong;
                y = this.darkButton(
                    g,
                    14,
                    y,
                    148,
                    18,
                    "Открыть " + (lg ? "LONG" : "SHORT") + " ×" + lev,
                    lg ? -14634388 : -1096374,
                    () -> ClientState.send("mkt_open", this.mktCoin, this.mktQuote, amt, code, lg)
                );
                y = this.para(
                        g,
                        "Маржа × плечо = размер позиции. TP — забрать прибыль, SL — ограничить убыток. Убыток дошёл до 90% маржи — ликвидация.",
                        16,
                        y,
                        144,
                        -7630952,
                        6
                    )
                    + 2;
            }

            boolean any = false;

            for (JsonElement e : marr(acc, "pos")) {
                JsonObject p = e.getAsJsonObject();
                if (p.get("c").getAsInt() == c.ordinal()) {
                    if (!any) {
                        this.fit(g, "Позиции " + c.ticker, 16, y, 136, -1381137);
                        y += 11;
                        any = true;
                    }

                    y = this.positionCard(g, y, p);
                }
            }

            this.endPage(g, y + 4);
        }
    }

    private int amountStepper(GuiGraphics g, int y, double balance) {
        int bw = 20;
        int x = 14;
        this.darkButton(g, x, y, bw, 16, "−10", -14013131, () -> this.mktAmount = Math.max(1, this.mktAmount - 10));
        this.darkButton(g, x + 22, y, bw - 4, 16, "−1", -14013131, () -> this.mktAmount = Math.max(1, this.mktAmount - 1));
        round(g, x + 40, y, 36, 16, -14934492, 3);
        this.centerIn(g, String.valueOf(this.mktAmount), x + 41, x + 75, y + 4, -1381137);
        this.darkButton(g, x + 78, y, bw - 4, 16, "+1", -14013131, () -> this.mktAmount = Math.min(99999, this.mktAmount + 1));
        this.darkButton(g, x + 96, y, bw, 16, "+10", -14013131, () -> this.mktAmount = Math.min(99999, this.mktAmount + 10));
        double k = this.mktFutures ? 1.0 + MarketService.LEVERAGES[this.mktLev] * 6.0E-4 : 1.0;
        int max = (int)Math.floor(balance / k + 1.0E-9);
        this.darkButton(g, x + 118, y, 30, 16, "Макс", -14013131, () -> this.mktAmount = Math.max(1, max));
        return y + 20;
    }

    private int tpSlRows(GuiGraphics g, int y, int tpSel, int slSel, PhoneScreen.TpSlAction action) {
        String[] tps = new String[MarketService.TP_PCT.length];

        for (int i = 0; i < tps.length; i++) {
            tps[i] = i == 0 ? "TP —" : "+" + MarketService.TP_PCT[i];
        }

        String[] sls = new String[MarketService.SL_PCT.length];

        for (int i = 0; i < sls.length; i++) {
            sls[i] = i == 0 ? "SL —" : "−" + MarketService.SL_PCT[i];
        }

        y = this.darkSegmented(g, y, tps, tpSel, -14634388, ix -> action.run(ix, slSel));
        return this.darkSegmented(g, y, sls, slSel, -1096374, ix -> action.run(tpSel, ix));
    }

    private static int presetOf(double target, double entry, boolean up, int[] table) {
        if (!(target <= 0.0) && !(entry <= 0.0)) {
            double pc = Math.abs(target / entry - 1.0) * 100.0;
            int best = 0;

            for (int i = 1; i < table.length; i++) {
                if (Math.abs(table[i] - pc) < Math.abs(table[best] - pc) || best == 0) {
                    best = i;
                }
            }

            return best;
        } else {
            return 0;
        }
    }

    private int positionCard(GuiGraphics g, int y, JsonObject p) {
        Coin c = Coin.byIndex(p.get("c").getAsInt());
        boolean lg = p.get("long").getAsBoolean();
        int ore = p.get("ore").getAsInt();
        double m = dget(p, "m");
        double pnl = this.livePnl(p);
        double roe = m > 0.0 ? pnl / m * 100.0 : 0.0;
        int h = 56;
        round(g, 14, y, 148, h, -14934492, 3);
        round(g, 18, y + 4, 34, 10, lg ? -14634388 : -1096374, 2);
        this.centerIn(g, lg ? "LONG" : "SHORT", 18, 52, y + 5, -1);
        this.fit(g, c.ticker + " ×" + p.get("lev").getAsInt(), 56, y + 5, 50, -1381137);
        String pn = (pnl >= 0.0 ? "+" : "") + MarketService.fmt(pnl) + " (" + String.format(Locale.ROOT, "%+.1f", roe) + "%)";
        this.fit(g, pn, 18, y + 17, 96, pnl >= 0.0 ? -14634388 : -1096374);
        this.item(g, ore, 18 + Math.min(96, this.font.width(pn)) + 2, y + 15, 0.6F);
        this.fit(g, "Вход " + q(dget(p, "e"), this.mktQuote) + " · Ликв. " + q(dget(p, "liq"), this.mktQuote), 18, y + 28, 96, -7630952);
        this.fit(g, "Маржа " + MarketService.fmt(m) + " " + Coin.ORE_SHORT[ore], 18, y + 37, 96, -7630952);
        double tp = dget(p, "tp");
        double sl = dget(p, "sl");
        this.fit(
            g,
            "TP " + (tp > 0.0 ? q(tp, this.mktQuote) : "—") + " · SL " + (sl > 0.0 ? q(sl, this.mktQuote) : "—"),
            18,
            y + 46,
            136,
            !(tp > 0.0) && !(sl > 0.0) ? -7630952 : -1381137
        );
        int id = p.get("id").getAsInt();
        this.darkButton(g, 122, y + 15, 36, 16, "Закрыть", -14013131, () -> ClientState.send("mkt_close", id, 0, 0, false));
        y += h + 2;
        double e = dget(p, "e");
        int tpSel = presetOf(tp, e, lg, MarketService.TP_PCT);
        int slSel = presetOf(sl, e, !lg, MarketService.SL_PCT);
        y = this.tpSlRows(g, y, tpSel, slSel, (tpI, slI) -> ClientState.send("mkt_tpsl", id, tpI, slI, false));
        return y + 2;
    }

    private static String newsAgo(long ds) {
        if (ds < 15L) {
            return "только что";
        } else if (ds < 60L) {
            return ds + " с назад";
        } else {
            return ds < 3600L ? ds / 60L + " мин назад" : ds / 3600L + " ч назад";
        }
    }

    private static String effectText(double e) {
        return (e > 0.0 ? "+" : "") + (Math.abs(e) >= 10.0 ? String.valueOf(Math.round(e)) : String.format(Locale.ROOT, "%.1f", e)) + "%";
    }

    private int newsPreview(GuiGraphics g, int y, int coin, int count) {
        List<JsonObject> items = new ArrayList<>();

        for (JsonElement e : ClientState.news) {
            JsonObject n = e.getAsJsonObject();
            int c = n.get("c").getAsInt();
            if (coin < 0 || c == coin || c == -1) {
                items.add(n);
                if (items.size() >= count) {
                    break;
                }
            }
        }

        if (items.isEmpty()) {
            return y;
        }

        int h = 14 + items.size() * 11;
        boolean hover = this.hovered(14, y, 148, h);
        round(g, 14, y, 148, h, hover ? -13423854 : -14409968, 3);
        this.fit(g, coin < 0 ? "⚡ Новости" : "⚡ Новости " + Coin.byIndex(coin).ticker, 19, y + 3, 106, -547328);
        this.fit(g, "все ›", 134, y + 3, 24, -7630952);
        int ty = y + 14;

        for (JsonObject n : items) {
            double e = n.get("e").getAsDouble();
            g.fill(19, ty + 1, 21, ty + 8, e > 0.0 ? -14634388 : (e < 0.0 ? -1096374 : -7630952));
            this.fit(g, n.get("text").getAsString(), 24, ty, 130, -1381137);
            ty += 11;
        }

        int filter = coin < 0 ? 0 : 2;
        this.addHit(14, y, 148, h, () -> {
            this.newsFilter = filter;
            this.open(PhoneScreen.Page.NEWS);
        });
        return y + h + 4;
    }

    private void drawNews(GuiGraphics g) {
        int y = this.beginPage(g, "Новости рынка", -15724268);
        Coin sel = Coin.byIndex(this.mktCoin);
        y = this.darkSegmented(g, y, new String[]{"Все", "Рынок", sel.ticker}, this.newsFilter, -547328, i -> this.newsFilter = i);
        long now = marketNow();
        int shown = 0;

        for (JsonElement e : ClientState.news) {
            JsonObject n = e.getAsJsonObject();
            int c = n.get("c").getAsInt();
            if ((this.newsFilter != 1 || c < 0) && (this.newsFilter != 2 || c == this.mktCoin)) {
                y = this.newsCard(g, y, n, now);
                shown++;
            }
        }

        if (shown == 0) {
            y = this.para(g, "Пока тихо. Новости выходят примерно раз в минуту — загляните позже.", 16, y + 4, 144, -7630952, 4) + 4;
        }

        y = this.para(g, "Новости двигают цены: хорошие — вверх, плохие — вниз. Но рынок часто отыгрывает часть движения назад.", 16, y + 2, 144, -7630952, 5);
        this.endPage(g, y + 4);
    }

    private int newsCard(GuiGraphics g, int y, JsonObject n, long now) {
        List<FormattedCharSequence> lines = this.font.split(Component.literal(n.get("text").getAsString()), 134);
        int h = 18 + lines.size() * 10 + 3;
        int c = n.get("c").getAsInt();
        boolean hover = c >= 0 && this.hovered(14, y, 148, h);
        round(g, 14, y, 148, h, hover ? -14013131 : -14934492, 3);
        int x = 19;
        if (c >= 0) {
            Coin coin = Coin.byIndex(c);
            this.coinBadge(g, coin, x, y + 4, 10);
            this.fit(g, coin.ticker, x + 13, y + 5, 34, -1381137);
            x += 13 + Math.min(34, this.font.width(coin.ticker)) + 4;
        } else {
            this.fit(g, "РЫНОК", x, y + 5, 34, -547328);
            x += Math.min(34, this.font.width("РЫНОК")) + 4;
        }

        long t = n.get("t").getAsLong();
        MarketChart.small(g, this.font, n.get("cat").getAsString() + " · " + newsAgo(Math.max(0L, now - t)), x, y + 6, -7630952, 116 - x, 0.75F);
        double e = n.get("e").getAsDouble();
        if (e != 0.0) {
            this.chip(g, 122, y + 4, 36, effectText(e), e > 0.0);
        }

        int ty = y + 18;

        for (FormattedCharSequence l : lines) {
            g.drawString(this.font, l, 19, ty, -1381137, false);
            ty += 10;
        }

        if (c >= 0) {
            this.addHit(14, y, 148, h, () -> {
                this.mktCoin = c;
                this.open(PhoneScreen.Page.COIN);
            });
        }

        return y + h + 4;
    }

    private void drawCWallet(GuiGraphics g) {
        int y = this.beginPage(g, "Кошелёк БанкоБит", -15724268);
        if (!mkt().has("acc")) {
            this.endPage(g, y);
        } else {
            JsonObject acc = this.account();
            round(g, 14, y, 148, 26, -14934492, 4);
            this.fit(g, "Всего ≈ " + q(this.equity(), this.mktQuote) + " " + Coin.ORE_SHORT[this.mktQuote], 20, y + 5, 136, -1381137);
            this.fit(g, "Карта и руда ↔ биржа", 20, y + 15, 136, -7630952);
            y += 30;
            y = this.oreSelector(g, y);
            this.fit(g, "Сколько переводить:", 16, y, 136, -7630952);
            y += 10;
            String[] amts = new String[]{"1", "10", "64", "500", "Всё"};
            y = this.darkSegmented(g, y, amts, this.walletAmt, -547328, i -> this.walletAmt = i);
            int n = new int[]{1, 10, 64, 500, -1}[this.walletAmt];
            JsonArray bal = marr(acc, "bal");
            JsonArray inv = marr(mkt(), "inv");

            for (int k = 0; k < Coin.ORES; k++) {
                int ore = Coin.ORE_ORDER[k];
                int rowH = 34;
                round(g, 14, y, 148, rowH, ore == this.mktQuote ? -14013131 : -14934492, 3);
                this.oreIcon(g, ore, 17, y + 4, 0.9F);
                this.fit(g, "Биржа: " + MarketService.fmt(dbl(bal, ore)), 34, y + 4, 70, -1381137);
                this.fit(g, (ore == Coin.KREDO ? "На карте: " : "Инвентарь: ") + (inv.size() > ore ? inv.get(ore).getAsInt() : 0), 34, y + 14, 70, -7630952);
                int o = ore;
                this.darkButton(g, 114, y + 3, 44, 13, "Внести", -14634388, () -> ClientState.send("mkt_dep", o, n, 0, false));
                this.darkButton(g, 114, y + 18, 44, 13, "Вывести", -1096374, () -> ClientState.send("mkt_wd", o, n, 0, false));
                y += rowH + 3;
            }

            round(g, 14, y, 148, 46, -14934492, 3);
            this.fit(g, "Курс руды", 18, y + 3, 136, -1381137);
            this.fit(
                g,
                "1 незерит = "
                    + Math.round(Coin.ORE_VALUE[5] / Coin.ORE_VALUE[2])
                    + " алмазов = "
                    + Math.round(Coin.ORE_VALUE[5] / Coin.ORE_VALUE[3])
                    + " изумр.",
                18,
                y + 13,
                136,
                -7630952
            );
            this.fit(
                g,
                "1 изумруд = " + Math.round(Coin.ORE_VALUE[3] / Coin.ORE_VALUE[2]) + " алмаза = " + Math.round(Coin.ORE_VALUE[3]) + " кредо",
                18,
                y + 23,
                136,
                -7630952
            );
            this.fit(
                g,
                "алмаз "
                    + Math.round(Coin.ORE_VALUE[2])
                    + " · золото "
                    + Math.round(Coin.ORE_VALUE[1])
                    + " · железо "
                    + Math.round(Coin.ORE_VALUE[0])
                    + " кредо",
                18,
                y + 33,
                136,
                -7630952
            );
            y += 50;
            JsonArray hold = marr(acc, "hold");
            JsonArray entries = marr(acc, "entry");
            boolean any = false;

            for (Coin c : Coin.values()) {
                double h = dbl(hold, c.ordinal());
                if (!(h <= 1.0E-12)) {
                    if (!any) {
                        this.fit(g, "Монеты (спот)", 16, y + 2, 136, -1381137);
                        y += 13;
                        any = true;
                    }

                    double now = this.coinPrice(c.ordinal());
                    double en = dbl(entries, c.ordinal());
                    round(g, 14, y, 148, 26, -14934492, 3);
                    this.coinBadge(g, c, 17, y + 3, 12);
                    this.fit(g, MarketService.fmt(h) + " " + c.ticker, 33, y + 3, 60, -1381137);
                    String v = "≈ " + q(h * now, this.mktQuote);
                    this.fit(g, v, 158 - Math.min(52, this.font.width(v)), y + 3, 52, -7630952);
                    if (en > 0.0) {
                        double pc = (now / en - 1.0) * 100.0;
                        this.fit(
                            g,
                            "вход " + q(en, this.mktQuote) + " · " + String.format(Locale.ROOT, "%+.1f", pc) + "%",
                            33,
                            y + 14,
                            116,
                            pc >= 0.0 ? -14634388 : -1096374
                        );
                    }

                    int idx = c.ordinal();
                    this.addHit(14, y, 148, 26, () -> {
                        this.mktCoin = idx;
                        this.mktFutures = false;
                        this.open(PhoneScreen.Page.COIN);
                    });
                    y += 29;
                }
            }

            JsonArray pos = marr(acc, "pos");
            if (!pos.isEmpty()) {
                this.fit(g, "Фьючерсные позиции", 16, y + 2, 136, -1381137);
                y += 13;

                for (JsonElement e : pos) {
                    y = this.positionCard(g, y, e.getAsJsonObject());
                }
            }

            JsonArray hist = marr(acc, "hist");
            if (!hist.isEmpty()) {
                this.fit(g, "История", 16, y + 2, 136, -1381137);
                y += 13;

                for (JsonElement e : hist) {
                    for (FormattedCharSequence l : this.font.split(Component.literal(e.getAsString()), 136)) {
                        g.drawString(this.font, l, 18, y, -7630952, false);
                        y += 9;
                    }

                    y += 3;
                }
            }

            this.endPage(g, y + 4);
        }
    }

    private void drawDiia(GuiGraphics g) {
        int y = this.beginPage(g, "Дія", -657931);
        y = this.segmented(g, y, new String[]{"Відновл.", "Мій дім", "Штрафи", "Подорожі"}, this.diiaTab, i -> {
            this.diiaTab = i;
            this.scroll = 0.0F;
        });
        JsonObject diia = obj("diia");
        int fines = diia.has("fines") ? diia.get("fines").getAsInt() : 0;
        if (fines > 0 && this.diiaTab != 2) {
            round(g, 14, y, 148, 20, -2937041, 4);
            this.fit(g, "Несплачені штрафи: " + Cash.txt(fines), 20, y + 6, 136, -1);
            this.addHit(14, y, 148, 20, () -> this.diiaTab = 2);
            y += 26;
        }
        this.endPage(g, switch (this.diiaTab) {
            case 0 -> this.diiaRestore(g, y, diia);
            case 1 -> this.diiaRegistration(g, y, diia);
            case 2 -> this.diiaFines(g, y, fines);
            default -> this.diiaTravel(g, y, diia.has("travel") ? diia.getAsJsonObject("travel") : new JsonObject());
        } + 8);
    }

    private int diiaBanner(GuiGraphics g, int y, String title, String text) {
        List<FormattedCharSequence> lines = this.font.split(Component.literal(text), 136);
        int h = 22 + lines.size() * 10 + 6;
        g.fillGradient(14, y, 162, y + h, -3807008, -2501904);
        g.pose().pushMatrix();
        g.pose().translate(20.0F, y + 6);
        float s = Math.min(1.5F, 136.0F / Math.max(1, this.font.width(title)));
        g.pose().scale(s, s);
        g.drawString(this.font, title, 0, 0, -16777216, false);
        g.pose().popMatrix();
        int ty = y + 22;

        for (FormattedCharSequence l : lines) {
            g.drawString(this.font, l, 20, ty, -14671840, false);
            ty += 10;
        }

        return y + h + 6;
    }

    private int diiaRestore(GuiGraphics g, int y, JsonObject diia) {
        y = this.diiaBanner(g, y, "єВідновлення", "Пошкоджене житло? Подайте заяву — будинок відновлять за 3–5 днів. Безкоштовно.");
        y = this.bigButton(g, y, "Оновити дані", -16777216, this::refresh);
        boolean any = false;

        for (JsonElement e : arr("houses")) {
            JsonObject h = e.getAsJsonObject();
            if (h.get("placed").getAsBoolean()) {
                any = true;
                HouseType t = HouseType.byIndex(h.get("type").getAsInt());
                y = this.restoreCard(
                    g,
                    y,
                    t.title,
                    h.get("x").getAsInt(),
                    h.get("y").getAsInt(),
                    h.get("z").getAsInt(),
                    h.get("damage").getAsInt(),
                    h.get("blocks").getAsInt(),
                    h.get("repair").getAsInt(),
                    h.get("repairLeft").getAsLong(),
                    h.get("repairNo").getAsInt(),
                    h.get("building").getAsBoolean(),
                    h.get("id").getAsInt()
                );
            }
        }

        for (JsonElement e : diia.has("self") ? diia.getAsJsonArray("self") : new JsonArray()) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("state").getAsInt() == 9) {
                any = true;
                y = this.restoreCard(
                    g,
                    y,
                    "Власний будинок №" + s.get("number").getAsInt(),
                    s.get("x").getAsInt(),
                    s.get("y").getAsInt(),
                    s.get("z").getAsInt(),
                    s.get("damage").getAsInt(),
                    s.get("blocks").getAsInt(),
                    s.get("repair").getAsInt(),
                    s.get("repairLeft").getAsLong(),
                    s.get("repairNo").getAsInt(),
                    s.get("building").getAsBoolean(),
                    s.get("id").getAsInt()
                );
            }
        }

        if (!any) {
            y = this.emptyNote(g, y, "Немає будинків для відновлення. Купіть дім у банку або зареєструйте власний у вкладці «Мій дім».");
        }

        return y;
    }

    private int restoreCard(
        GuiGraphics g, int y, String title, int x, int yy, int z, int dmg, int blocks, int repair, long repairLeft, int repairNo, boolean building, int id
    ) {
        int cardH = 78;
        round(g, 14, y, 148, cardH, -1, 5);
        this.fit(g, title, 20, y + 6, 136, -16777216);
        this.fit(g, "Адреса: " + x + ", " + yy + ", " + z, 20, y + 17, 136, -10525848);
        String state;
        int col;
        if (building) {
            state = "Йдуть будівельні роботи";
            col = -15374912;
        } else if (dmg < 0) {
            state = "Немає зв'язку з об'єктом";
            col = -10525848;
        } else if (dmg == 0) {
            state = "Пошкоджень немає ✔";
            col = -13730510;
        } else {
            state = "Пошкоджено: " + dmg + " бл. (" + Math.max(1, dmg * 100 / Math.max(1, blocks)) + "%)";
            col = -2937041;
        }

        this.fit(g, state, 20, y + 29, 136, col);
        if (repair == 1) {
            this.fit(g, "Заява №" + repairNo + " на розгляді", 20, y + 41, 136, -8708190);
            this.fit(g, "Бригада прибуде через " + durationUa(Math.max(0L, repairLeft - ClientState.elapsed())), 20, y + 51, 136, -10525848);
        } else {
            if (repair == 2) {
                this.fit(g, "Заява №" + repairNo + " виконана ✔", 20, y + 41, 136, -13730510);
            }

            boolean can = dmg > 0 && !building;
            this.smallButton(g, 20, y + 56, 136, 16, "Подати заяву", can ? -16777216 : -5197648, () -> ClientState.send("repair", id, 0, 0, false));
        }

        return y + cardH + 6;
    }

    private int diiaRegistration(GuiGraphics g, int y, JsonObject diia) {
        y = this.diiaBanner(
            g,
            y,
            "Реєстрація житла",
            "Збудували дім власноруч? Зареєструйте: заява, держмито, копії документів, розгляд, огляд інспектора і свідоцтво. Одна ночівля нічого не означає; з другої ночі Дія дає 3 дні на заяву й за день нагадує — і лише потім штраф."
        );
        y = this.para(
                g, "Вимоги: замкнені стіни й дах, двері, вікно, ліжко, світло, площа від 12, об'єм від 30. Печера не рахується.", 16, y, 144, -10525848, 99
            )
            + 4;
        y = this.bigButton(g, y, "Подати заяву (стійте в будинку)", -16777216, () -> ClientState.send("diia_apply", 0, 0, 0, false));
        String scan = diia.has("scan") ? diia.get("scan").getAsString() : "";
        if (!scan.isEmpty()) {
            List<FormattedCharSequence> lines = this.font.split(Component.literal(scan), 132);
            int h = lines.size() * 10 + 10;
            round(g, 14, y, 148, h, -537, 4);
            int ty = y + 5;

            for (FormattedCharSequence l : lines) {
                g.drawString(this.font, l, 20, ty, -14671580, false);
                ty += 10;
            }

            y += h + 6;
        }

        for (JsonElement e : diia.has("self") ? diia.getAsJsonArray("self") : new JsonArray()) {
            JsonObject s = e.getAsJsonObject();
            int state = s.get("state").getAsInt();
            int id = s.get("id").getAsInt();
            long left = s.get("left").getAsLong() - ClientState.elapsed();
            List<FormattedCharSequence> report = state == 7 ? this.font.split(Component.literal(s.get("report").getAsString()), 132) : List.of();
            int cardH = 70 + report.size() * 10;
            round(g, 14, y, 148, cardH, -1, 5);
            this.fit(g, state == 0 ? "Незареєстроване житло" : "Заява №" + s.get("number").getAsInt(), 20, y + 6, 136, -16777216);
            this.fit(g, "Адреса: " + s.get("x").getAsInt() + ", " + s.get("y").getAsInt() + ", " + s.get("z").getAsInt(), 20, y + 17, 136, -10525848);
            this.fit(g, s.get("title").getAsString(), 20, y + 28, 136, state == 9 ? -13730510 : (state != 7 && state != 0 ? -8708190 : -2937041));
            int ly = y + 39;
            if (state == 0 && s.has("nights") && s.get("nights").getAsInt() < 2) {
                this.fit(g, "Одна ніч — штраф не загрожує", 20, ly, 136, -13730510);
            } else if (state == 0) {
                this.fit(g, left > 0L ? "До штрафу: " + durationUa(left) : s.has("far") && s.get("far").getAsBoolean() ? "Термін минув — інспектор чекає вас удома" : "Термін минув — інспектор уже їде", 20, ly, 136, -2937041);
            } else if (state == 3 || state == 5) {
                this.fit(g, left > 0L ? "Залишилось: " + durationUa(left) : "Ось-ось…", 20, ly, 136, -10525848);
            }

            for (FormattedCharSequence l : report) {
                ly += 10;
                g.drawString(this.font, l, 20, ly, -2937041, false);
            }

            int by = y + cardH - 20;
            switch (state) {
                case 0:
                    this.smallButton(g, 20, by, 136, 16, "Зареєструвати (стійте в будинку)", -16777216, () -> ClientState.send("diia_apply", 0, 0, 0, false));
                    break;
                case 1:
                    this.smallButton(g, 20, by, 136, 16, "Сплатити держмито: " + Cash.txt(com.mavmavcat.domkredit.diia.DiiaService.FEE), -16777216, () -> ClientState.send("diia_fee", id, 0, 0, false));
                    break;
                case 2:
                    this.smallButton(g, 20, by, 136, 16, "Надати копії: 5 паперу", -16777216, () -> ClientState.send("diia_docs", id, 0, 0, false));
                    break;
                case 3:
                case 5:
                case 6:
                default:
                    this.fit(
                        g, state == 6 ? "Інспектор уже йде до вас!" : (state == 9 ? "Будинок під захистом Дії ✔" : "Очікуйте…"), 20, by + 4, 136, -10525848
                    );
                    break;
                case 4:
                    this.smallButton(g, 20, by, 136, 16, "Довідка з ЦНАП: " + Cash.txt(com.mavmavcat.domkredit.diia.DiiaService.CERT), -16777216, () -> ClientState.send("diia_cert", id, 0, 0, false));
                    break;
                case 7:
                    this.smallButton(g, 20, by, 136, 16, "Замовити повторний огляд", -16777216, () -> ClientState.send("diia_reinspect", id, 0, 0, false));
                    break;
                case 8:
                    this.smallButton(g, 20, by, 136, 16, "Отримати свідоцтво", -13730510, () -> ClientState.send("diia_certificate", id, 0, 0, false));
            }

            y += cardH + 6;
        }

        return this.diiaRoads(g, y);
    }

    private int diiaRoads(GuiGraphics g, int y) {
        JsonArray homes = arr("homes");
        if (homes.isEmpty()) {
            return y;
        }

        y = this.diiaBanner(
            g,
            y + 4,
            "Під'їзна дорога",
            "Дорога від вашого будинку до найближчої дороги мережі. Ціна — за довжину: 16 ₭ за 20 блоків (не менше 48 ₭). Будують 2–5 днів, потім будинок з'явиться в навігаторі."
        );

        for (JsonElement e : homes) {
            JsonObject h = e.getAsJsonObject();
            String st = h.get("state").getAsString();
            int cardH = st.equals("offer") ? 60 : (st.equals("build") ? 50 : 44);
            round(g, 14, y, 148, cardH, -1, 5);
            this.fit(g, h.get("title").getAsString(), 20, y + 6, 136, -16777216);
            this.fit(g, "Адреса: " + h.get("x").getAsInt() + ", " + h.get("z").getAsInt(), 20, y + 17, 136, -10525848);
            switch (st) {
                case "done":
                    this.fit(g, "Дорога є ✔ — будинок у навігаторі", 20, y + 29, 136, -13730510);
                    break;
                case "build":
                    int pr = h.get("progress").getAsInt();
                    this.fit(g, "Будується: " + pr + "%", 20, y + 28, 136, -15374912);
                    round(g, 20, y + 39, 136, 5, -2433824, 2);
                    round(g, 20, y + 39, Math.max(5, 136 * pr / 100), 5, -15374912, 2);
                    break;
                case "offer":
                    int len = h.get("length").getAsInt();
                    int price = h.get("price").getAsInt();
                    this.fit(g, "≈ " + len + " блоків · " + Cash.txt(price), 20, y + 29, 136, -8708190);
                    int ref = h.get("ref").getAsInt();
                    this.smallButton(g, 20, y + 40, 136, 15, "Замовити дорогу", -16777216, () -> ClientState.send("diia_road", ref, 0, 0, false));
                    break;
                case "none":
                    this.fit(g, "Поруч немає доріг мережі", 20, y + 29, 136, -10525848);
                    break;
                default:
                    this.fit(g, "Мережа доріг ще проєктується…", 20, y + 29, 136, -10525848);
            }

            y += cardH + 6;
        }

        return y;
    }

    private int diiaTravel(GuiGraphics g, int y, JsonObject t) {
        String country = t.has("country") ? t.get("country").getAsString() : "";
        y = this.diiaBanner(g, y, "Подорожі", "Закордонний паспорт, візи до країни «" + country + "» і штампи кордону — все тут.");
        String pass = t.has("passport") ? t.get("passport").getAsString() : "";
        long passLeft = t.has("passportLeft") ? t.get("passportLeft").getAsLong() : 0L;
        boolean passOk = t.has("passportOk") && t.get("passportOk").getAsBoolean();
        round(g, 14, y, 148, 44, -1, 5);
        this.fit(g, "Закордонний паспорт", 20, y + 6, 136, -16777216);
        if (pass.isEmpty()) {
            this.fit(g, "Немає", 20, y + 17, 136, -2937041);
            this.smallButton(
                g,
                20,
                y + 26,
                136,
                14,
                "Оформити: " + Cash.txt(t.get("passportFee").getAsInt()) + ", " + t.get("passportHours").getAsInt() + " год",
                -16777216,
                () -> ClientState.send("travel_passport", 0, 0, 0, false)
            );
        } else if (passLeft > 0L) {
            this.fit(g, "№ " + pass + " — готується", 20, y + 17, 136, -8708190);
            this.fit(g, "Залишилось: " + durationUa(Math.max(0L, passLeft - ClientState.elapsed())), 20, y + 28, 136, -10525848);
        } else if (passOk && t.has("passportLost") && t.get("passportLost").getAsBoolean()) {
            this.fit(g, "№ " + pass + " — немає при собі!", 20, y + 17, 136, -2937041);
            this.smallButton(
                g,
                20,
                y + 26,
                136,
                14,
                "Загубили? Переоформити: " + Cash.txt(t.get("passportFee").getAsInt()),
                -16777216,
                () -> ClientState.send("travel_passport", 0, 0, 0, false)
            );
        } else if (passOk) {
            this.fit(g, "№ " + pass + " ✔", 20, y + 17, 136, -13730510);
            this.fit(g, "Дійсний до дня " + t.get("passportUntil").getAsLong(), 20, y + 28, 136, -10525848);
        } else {
            this.fit(g, "№ " + pass + " — прострочений", 20, y + 17, 136, -2937041);
            this.smallButton(
                g,
                20,
                y + 26,
                136,
                14,
                "Оформити новий: " + Cash.txt(t.get("passportFee").getAsInt()),
                -16777216,
                () -> ClientState.send("travel_passport", 0, 0, 0, false)
            );
        }

        y += 50;
        long ban = t.has("banUntil") ? t.get("banUntil").getAsLong() : -1L;
        if (ban > 0L) {
            round(g, 14, y, 148, 20, -2937041, 4);
            this.fit(g, "Заборона в'їзду до дня " + ban + " (депортація)", 20, y + 6, 136, -1);
            y += 26;
        }

        boolean free = t.has("visaFree") && t.get("visaFree").getAsBoolean();
        int used = t.has("used") ? t.get("used").getAsInt() : 0;
        int freeDays = t.has("freeDays") ? t.get("freeDays").getAsInt() : 0;
        int window = t.has("window") ? t.get("window").getAsInt() : 0;
        round(g, 14, y, 148, 34, free ? -1509911 : -5138, 5);
        this.fit(g, free ? "Безвіз діє" : "Безвіз скасовано — потрібна віза", 20, y + 6, 136, free ? -13730510 : -2937041);
        this.fit(g, "Там: " + used + " з " + freeDays + " днів (за " + window + " днів)", 20, y + 18, 136, -14671580);
        y += 40;
        long left = t.has("left") ? t.get("left").getAsLong() : -1L;
        if (t.has("abroad") && t.get("abroad").getAsBoolean()) {
            round(g, 14, y, 148, 20, left <= 1L ? -5138 : -1838339, 4);
            this.fit(
                g, left >= 0L ? "Ви там. Дозволено ще: " + left + " дн." : "Ви там понад дозволений строк!", 20, y + 6, 136, left <= 1L ? -2937041 : -15374912
            );
            y += 26;
        }

        long grace = t.has("grace") ? t.get("grace").getAsLong() : -1L;
        if (grace > 0L) {
            this.fit(g, "Хто там по безвізу — виїхати до дня " + grace, 18, y, 136, -1542626);
            y += 12;
        }

        for (JsonElement e : t.has("visas") ? t.getAsJsonArray("visas") : new JsonArray()) {
            JsonObject v = e.getAsJsonObject();
            boolean active = v.get("active").getAsBoolean();
            round(g, 14, y, 148, 30, -1, 5);
            this.fit(g, (v.get("type").getAsInt() == 1 ? "Робоча" : "Туристична") + " віза №" + v.get("number").getAsLong(), 20, y + 6, 136, -16777216);
            this.fit(
                g,
                "Дні " + v.get("from").getAsLong() + "–" + v.get("to").getAsLong() + (active ? " — діє ✔" : " — закінчилась"),
                20,
                y + 17,
                136,
                active ? -13730510 : -10525848
            );
            y += 36;
        }

        String refusal = t.has("refusal") ? t.get("refusal").getAsString() : "";
        long reapply = t.has("reapply") ? t.get("reapply").getAsLong() : -1L;
        if (!refusal.isEmpty()) {
            round(g, 14, y, 148, 30, -5138, 5);
            this.fit(g, "Відмова: " + refusal, 20, y + 6, 136, -2937041);
            this.fit(g, reapply > 0L ? "Подати знову — з дня " + reapply : "Можна подати знову", 20, y + 17, 136, -10525848);
            y += 36;
        }

        String invite = t.has("invite") ? t.get("invite").getAsString() : "";
        int jobApplied = t.has("jobApplied") ? t.get("jobApplied").getAsInt() : -1;
        this.fit(g, "Вакансії в «" + country + "»", 18, y + 2, 136, -14671580);
        y += 14;
        if (!invite.isEmpty()) {
            round(g, 14, y, 148, 20, -1509911, 4);
            this.fit(g, "Запрошення: " + invite, 20, y + 6, 136, -13730510);
            y += 26;
        } else if (jobApplied >= 0) {
            this.fit(
                g, "Відгук надіслано — відповідь за " + durationUa(Math.max(0L, t.get("jobLeft").getAsLong() - ClientState.elapsed())), 18, y, 136, -8708190
            );
            y += 14;
        } else if (t.has("vacancies")) {
            int vi = 0;

            for (JsonElement e : t.getAsJsonArray("vacancies")) {
                int job = vi++;
                round(g, 14, y, 148, 34, -1, 5);
                this.fit(g, e.getAsString(), 20, y + 5, 136, -14671580);
                this.smallButton(g, 20, y + 17, 136, 13, "Відгукнутися", -16777216, () -> ClientState.send("travel_job", job, 0, 0, false));
                y += 39;
            }
        }

        int apply = t.has("applyType") ? t.get("applyType").getAsInt() : -1;
        if (apply >= 0) {
            round(g, 14, y, 148, 30, -537, 5);
            this.fit(g, "Заява на " + (apply == 1 ? "робочу" : "туристичну") + " візу на розгляді", 20, y + 6, 136, -8708190);
            this.fit(g, "Рішення через " + durationUa(Math.max(0L, t.get("applyLeft").getAsLong() - ClientState.elapsed())), 20, y + 17, 136, -10525848);
            y += 36;
        } else if (passOk) {
            y = this.bigButton(
                g,
                y,
                "Туристична віза: " + Cash.txt(t.get("touristFee").getAsInt()) + ", " + t.get("touristDays").getAsInt() + " дн.",
                -16777216,
                () -> ClientState.send("travel_visa", 0, 0, 0, false)
            );
            y = this.bigButton(
                g,
                y,
                "Робоча віза: " + Cash.txt(t.get("workFee").getAsInt()) + ", " + t.get("workDays").getAsInt() + " дн.",
                -16777216,
                () -> ClientState.send("travel_visa", 1, 0, 0, false)
            );
        }

        JsonArray records = t.has("records") ? t.getAsJsonArray("records") : new JsonArray();
        if (!records.isEmpty()) {
            this.fit(g, "Записи про порушення", 18, y + 2, 136, -2937041);
            y += 14;

            for (JsonElement e : records) {
                y = this.para(g, e.getAsString(), 20, y, 138, -10525848, 3) + 2;
            }
        }

        JsonArray stamps = t.has("stamps") ? t.getAsJsonArray("stamps") : new JsonArray();
        if (!stamps.isEmpty()) {
            this.fit(g, "Штампи кордону", 18, y + 2, 136, -14671580);
            y += 14;

            for (JsonElement e : stamps) {
                JsonObject st = e.getAsJsonObject();
                int k = st.get("kind").getAsInt();

                String what = switch (k) {
                    case 0 -> "виїзд";
                    case 1 -> "в'їзд";
                    case 2 -> "відмова у в'їзді";
                    default -> "депортація";
                };
                this.fit(g, "День " + st.get("day").getAsLong() + " — " + what + ", «Пограничная»", 20, y, 136, k != 1 && k != 0 ? -2937041 : -10525848);
                y += 11;
            }
        }

        return y;
    }

    private int diiaFines(GuiGraphics g, int y, int fines) {
        y = this.diiaBanner(
            g, y, "Штрафи", fines > 0 ? "До сплати: " + Cash.txt(fines) + ". Поки є штрафи, послуги Дії недоступні." : "Штрафів немає. Так тримати!"
        );
        if (fines > 0) {
            y = this.bigButton(g, y, "Сплатити " + Cash.txt(fines), -2937041, () -> ClientState.send("diia_fines", 0, 0, 0, false));
        }

        JsonObject diia = obj("diia");
        for (JsonElement e : diia.has("book") ? diia.getAsJsonArray("book") : new JsonArray()) {
            JsonObject f = e.getAsJsonObject();
            int state = f.get("state").getAsInt();
            int id = f.get("id").getAsInt();
            String where = f.get("where").getAsString();
            long wait = f.get("wait").getAsLong();
            boolean can = f.get("can").getAsBoolean();
            List<FormattedCharSequence> why = this.font.split(Component.literal(f.get("why").getAsString()), 134);
            String note = wait > 0L ? "Скаргу розглядають: ще " + durationUa(Math.max(20L, wait - ClientState.elapsed())) : f.get("note").getAsString();
            List<FormattedCharSequence> notes = note.isEmpty() ? List.of() : this.font.split(Component.literal(note), 134);
            int cardH = 32 + why.size() * 10 + notes.size() * 10 + (where.isEmpty() ? 0 : 10) + (can ? 20 : 0);
            if (!offPhone(y, cardH)) {
                round(g, 14, y, 148, cardH, -1, 5);
                String[] st = new String[]{"до сплати", "сплачено ✔", "скасовано ✔", "замінено строком"};
                this.fit(g, Cash.txt(f.get("sum").getAsInt()) + " — " + st[Math.max(0, Math.min(3, state))], 20, y + 6, 136, state == 0 ? -2937041 : -13730510);
                this.fit(g, "День " + f.get("day").getAsLong(), 20, y + 17, 136, -10525848);
                int ty = y + 28;
                if (!where.isEmpty()) {
                    this.fit(g, "Адреса: " + where, 20, ty, 136, -10525848);
                    ty += 10;
                }

                for (FormattedCharSequence l : why) {
                    g.drawString(this.font, l, 20, ty, -16777216, false);
                    ty += 10;
                }

                for (FormattedCharSequence l : notes) {
                    g.drawString(this.font, l, 20, ty, wait > 0L ? -8708190 : -10525848, false);
                    ty += 10;
                }

                if (can) {
                    this.smallButton(g, 20, ty + 1, 136, 16, "Оскаржити", -16777216, () -> ClientState.send("diia_appeal", id, 0, 0, false));
                }
            }

            y += cardH + 6;
        }

        return this.para(
            g,
            "За що штрафують: життя в незареєстрованому будинку (64 ₭ і більше за кожну перевірку), неявка на огляд (16 ₭), невідповідність нормам (32 ₭), проїзд без квитка, порушення на кордоні та протоколи поліції. Не згодні — «Оскаржити»: помилковий штраф скасують і повернуть гроші.",
            16,
            y + 4,
            144,
            -10525848,
            99
        );
    }

    private void drawHelp(GuiGraphics g) {
        int y = this.beginPage(g, "Помощь", -920588);
        String[][] items = new String[][]{
            {"Дома и беседки", "Купите в «Дома», затем ПКМ документом по земле: покажется контур. ПКМ ещё раз — стройка, Shift+ПКМ — поворот."},
            {"Сидеть", "ПКМ пустой рукой по ступеньке или плите — сесть. Shift — встать. Работает в беседках, на диванах, где угодно."},
            {"Машины", "Ключи — ПКМ по земле. Вперёд (W или джойстик) — газ, назад (S) — тормоз и задний ход, в стороны (A/D) — руль, Shift — выйти, F5 — вид сзади. Shift+ПКМ по машине — в ключи."},
            {
                    "Кредиты",
                    "Платежи раз в 4–7 игровых дней. Просрочка — пеня и коллектор (по одному на каждый просроченный кредит). Через 4 дня просрочки банк изымает дом, вещи в кредит — через 1–2 дня (накануне предупреждают). Просрочки портят кредитную историю — её видно в «Банке»."
            },
            {
                    "Такси",
                    "«Такси»: вызовите машину (оплата на сайте или водителю), она подъедет к дому или к вам. Сели (ПКМ) — выберите в телефоне: в горы, на природу, домой или в деревню. Экран потемнеет — и вы уже на месте."
            },
            {
                    "Батарея",
                    "Телефон держит 3–4 игровых дня; открытый экран, навигатор и плохая связь сажают быстрее. Зарядка: вставьте зарядное устройство в розетку (ПКМ зарядкой по розетке), потом ПКМ телефоном — он ляжет на зарядку и зарядится до 100% за 1,5 часа. Пользоваться прямо на зарядке — ПКМ пустой рукой, забрать — Shift+ПКМ или кнопкой «Снять». Розетки уже есть в каждом доме — у кухонной столешницы и у кроватей."
            },
            {
                    "Повербанк",
                    "Две зарядки телефона. Заряжается на зарядке в розетке за 5 часов. Кабелем подключается к телефону прямо в инвентаре: ПКМ повербанком (кабель в инвентаре) или положите кабель на повербанк. Телефон заряжается за 3 часа, а вы им пользуетесь. Всё продаётся в «Для дома» → «Электроника»."
            },
            {
                    "Связь",
                    "Дома, в деревне, посёлке и на озере — 4G; в кемпинге среди леса связь подвисает (3G); в лесу — E; на смотровой вышке и в горах — 5G; под землёй сети нет. Плохая связь — страницы грузятся, биржа отстаёт. Wi-Fi роутер дома — быстрее всего (~24 блока), работает от розетки. Приложение «Связь»: тест скорости, карта покрытия, режим полёта."
            },
            {
                    "ДТЕК",
                    "Изредка, при дефиците в энергосистеме, публикуют графики отключений света на завтра и послезавтра. Во время отключения в домах нет света, не работают техника, холодильники, розетки и Wi-Fi, а мобильные вышки на резерве — связь на ступень хуже. Объявление графиков двигает биржу."
            },
            {
                    "Кредо и карта",
                    "Кредо (₭) — деньги Кредитограда: ими платят за всё, ими платят зарплату. Они лежат на карте в «Банке»; наличные (монета и купюры 10, 100, 1000) снимают и вносят там же — наличные теряются при гибели, карта нет. За границей цены в телефоне сами становятся в талерах (₮) по курсу; талеры можно купить заранее в «Банке», а не хватит — спишется с карты."
            },
            {
                    "Курс руды",
                    "Руда теперь товар: банк покупает её за кредо. Медь 1 · железо 5 · золото 16 · алмаз 48 · изумруд 96 · незерит 1440 (только на бирже). Продать или купить — «Банк» → «Обмен». Если на карте не хватает, банк сам купит немного руды при оплате: с изумруда уйдёт только сумма покупки, остаток — на карту. Это можно выключить."
            },
            {
                    "Дороги",
                    "Вокруг Кредитограда — сеть дорог: шоссе к деревням, дороги и грунтовки к кемпингам, озёрам, смотровым, карьеру и полиции. «30»/«50» — ограничения скорости, на развилках — указатели с расстояниями. По асфальту машина едет быстрее, по бездорожью — медленнее, на ступеньку в блок заезжает плавно."
            },
            {
                    "Метро",
                    "Кольцевая линия под теми же местами, что и дороги: у каждого — стеклянный павильон с красной «М». Вход — турникет в вестибюле (ПКМ, 4 ₭ с карты; выход свободный). Вниз и наверх — эскалаторы по краям лестницы (Shift — стоять). Поезда ходят по расписанию в обе стороны, время до поезда — на табло и в приложении «Метро». ПКМ по вагону, пока двери открыты: у дверей — встать, у скамейки — сесть; сидя в пути Shift — встать к двери. Выйти — Shift на станции (двери — со стороны платформы). Перегон — 40–60 секунд, на длинных поезд разгоняется до ~200 км/ч. Над дверями — табло: следующая станция, сколько до неё и скорость. Диктор объявляет станции и «Осторожно, двери закрываются!» (на одном пути мужской голос, на другом — женский), слышно стук колёс, вой двигателей и тормоза. Метро строится само, когда готовы дороги."
            },
            {
                    "Электричка и граница",
                    "Идёт из Кредитограда в Штайнбург. Билет — в «Электричке» или в кассе вокзала; без билета контролёр высадит. За границу нужен загранпаспорт, а без безвиза — ещё и виза (Дія → Подорожі). На «Пограничной» проверяют документы и вещи: сверх лимитов — декларация и пошлина, запрещённое — штраф."
            },
            {
                    "Эльдария",
                    "Работа, ВНЖ и гражданство — «Электричка» → «Эльдария»: можно онлайн или в ратуше. Для работы нужна рабочая виза, ВНЖ или гражданство. Свой дом в Штайнбурге — только купить, ставить нельзя; генератор в нём уже подключён. Графики ДТЕК там не действуют. Оттуда нельзя вызвать такси домой."
            },
            {
                    "Wi-Fi роутер",
                    "Поставьте роутер рядом с розеткой (до 4 блоков) — он сам включится своим шнуром с блоком питания, провод видно. Shift+ПКМ по роутеру — выдернуть шнур, ПКМ — включить снова. В одну розетку — одно устройство."
            },
            {
                    "Навигатор",
                    "«Навигатор»: выберите место или «Мой дом» и нажмите «Поехать» — справа появится карта с маршрутом и подсказками (скрывается по F1). Интернет не нужен. Під'їзну дорогу к дому заказывают в «Дії» → «Мій дім»."
            },
            {"Ванна", "Ctrl + ПКМ по любой ванне — залезть в неё (даже если подойти можно только сбоку). Вылезти — Shift."},
            {
                    "Доставка",
                    "«Еда»: отделы — фастфуд, кулинария, для гриля, для микроволновки (и духовки, тостера), продукты, сладкое. Платите картой на сайте или курьеру. Курьер находит вас сам."
            },
            {
                    "Сроки годности",
                    "У продуктов есть дата «годен до» (наведите на предмет). Мясо, рыба, молоко, готовые блюда живут на столе сутки-двое, а в холодильнике — в разы дольше, в морозилке — неделями. Без света холодильник не работает. Испорченное превращается в гниль."
            },
            {
                    "Работа",
                    "7 вакансий. Разовые: принесли брёвна, рыбу, камень или стержни ифрита — сразу оплата. Контракты: норма за смену, зарплата раз в 4–7 дней, 2 провала — увольнение. Курьер: посылку в руку — видно расстояние."
            },
            {"Сдать хлам", "«Хлам»: булыжник, землю, кости, гнилую плоть и простые руды можно сдать партиями — деньги сразу на карту."},
            {
                    "Продажа дома",
                    "«Продажа»: вызовите оценщика (будьте у дома), затем выставьте дом на продажу — покупатель найдётся за 1–2 дня. Или продайте банку сразу за 65% оценки."
            },
            {
                    "Крипта",
                    "Биржа «БанкоБит»: заведите кредо или руду в «Кошелёк», покупайте монеты на споте или открывайте LONG/SHORT с плечом. График живой: линия или свечи, 1с–30м, наведите мышь — увидите цену. Новости двигают цены — читайте ленту. Большое плечо — быстрая ликвидация!"
            },
            {
                    "Для дома",
                    "Мебель из мода Refurbished Furniture и электроника: 7 категорий, всё поштучно (доска, тарелка, стул…), наборы — по желанию и дешевле. Кладите в корзину и оформляйте одним заказом — сразу или в рассрочку; корзина не пропадает, если закрыть телефон. Грузчики привозят заказ за 20–40 сек. Технике нужен генератор: уголь внутрь, провода — гаечным ключом (ПКМ по генератору, потом по технике). С ключом в руке провода видно."
            },
            {"Дія", "Відновлення чинить куплені й зареєстровані дома. Свій дім треба зареєструвати, інакше — штраф."},
            {"Свет", "У входа в дом справа — выключатель: весь свет идёт через него, техника (холодильник, плита) — напрямую от генератора."},
            {
                    "ЖКХ",
                    "Раз в 8–10 дней — небольшой счёт за свет, воду, газ и домашний интернет, за каждый дом, где вы живёте. Сутки на оплату, иначе отключат генератор, розетки, Wi-Fi, краны и плиту. Мобильная связь работает."
            },
            {
                    "Чужие дома",
                    "Проданный дом заперт. Постучите — ЛКМ по двери (или звонок): хозяин может пустить на 3 минуты. Зашли без спроса — штраф, не оплатили или зашли снова — участковый. Порча и подрыв чужого дома — расследование: могут найти, а могут и нет."
            },
            {"Тюрьма", "Участковый догоняет пешком — от него можно уйти. Поймал — камера на 1,5–6 минут (каждый раз дольше), телефон изымают до выхода."}
        };

        for (String[] it : items) {
            List<FormattedCharSequence> lines = this.font.split(Component.literal(it[1]), 132);
            int h = 18 + lines.size() * 10 + 4;
            round(g, 14, y, 148, h, -1, 4);
            this.fit(g, it[0], 20, y + 6, 136, -14671580);
            int ty = y + 18;

            for (FormattedCharSequence l : lines) {
                g.drawString(this.font, l, 20, ty, -10525848, false);
                ty += 10;
            }

            y += h + 6;
        }

        this.endPage(g, y);
    }

    private int segmented(GuiGraphics g, int y, String[] options, int selected, PhoneScreen.IntAction action) {
        int w = 148;
        int n = options.length;
        round(g, 14, y, w, 16, -2433824, 4);

        for (int i = 0; i < n; i++) {
            int x0 = 14 + w * i / n;
            int x1 = 14 + w * (i + 1) / n;
            if (i == selected) {
                round(g, x0 + 1, y + 1, x1 - x0 - 2, 14, -1, 3);
            } else if (this.hovered(x0, y, x1 - x0, 16)) {
                round(g, x0 + 1, y + 1, x1 - x0 - 2, 14, 1442840575, 3);
            }

            this.centerIn(g, options[i], x0 + 2, x1 - 2, y + 4, i == selected ? -14671580 : -10525848);
            int idx = i;
            this.addHit(x0, y, x1 - x0, 16, () -> action.run(idx));
        }

        return y + 22;
    }

    private int bigButton(GuiGraphics g, int y, String label, int color, Runnable action) {
        boolean hover = this.hovered(14, y, 148, 20);
        round(g, 14, y, 148, 20, hover ? lighter(color) : color, 5);
        this.centerIn(g, label, 18, 158, y + 6, -1);
        this.addHit(14, y, 148, 20, action);
        return y + 26;
    }

    private void smallButton(GuiGraphics g, int x, int y, int w, int h, String label, int color, Runnable action) {
        boolean hover = this.hovered(x, y, w, h);
        round(g, x, y, w, h, hover ? lighter(color) : color, 4);
        this.centerIn(g, label, x + 2, x + w - 2, y + (h - 8) / 2, -1);
        this.addHit(x, y, w, h, action);
    }

    private int emptyNote(GuiGraphics g, int y, String msg) {
        List<FormattedCharSequence> lines = this.font.split(Component.literal(msg), 132);
        int h = lines.size() * 10 + 12;
        round(g, 14, y, 148, h, -1, 4);
        int ty = y + 6;

        for (FormattedCharSequence l : lines) {
            g.drawString(this.font, l, 22, ty, -10525848, false);
            ty += 10;
        }

        return y + h + 8;
    }

    private void addHit(int x, int y, int w, int h, Runnable action) {
        this.hits.add(new PhoneScreen.Hit(x, y, w, h, this.clipTop, this.clipBottom, action));
    }

    private boolean hovered(int x, int y, int w, int h) {
        return this.mouseX >= x
            && this.mouseX < x + w
            && this.mouseY >= y
            && this.mouseY < y + h
            && this.mouseY >= this.clipTop
            && this.mouseY < this.clipBottom;
    }

    private void text(GuiGraphics g, String s, int x, int y, int color, boolean shadow) {
        g.drawString(this.font, s, x, y, color, shadow);
    }

    private void fit(GuiGraphics g, String s, int x, int y, int maxW, int color) {
        if (offPhone(y - 2, 12)) {
            return;
        }

        int w = this.font.width(s);
        if (w <= maxW) {
            g.drawString(this.font, s, x, y, color, false);
        } else {
            float k = (float)maxW / w;
            if (k >= 0.66F) {
                g.pose().pushMatrix();
                g.pose().translate(x, y + (1.0F - k) * 4.0F);
                g.pose().scale(k, k);
                g.drawString(this.font, s, 0, 0, color, false);
                g.pose().popMatrix();
            } else {
                String t = this.ellipsize(s, maxW);

                g.pose().pushMatrix();
                g.pose().translate(x, y + 1);
                g.pose().scale(0.66F, 0.66F);
                g.drawString(this.font, t + "…", 0, 0, color, false);
                g.pose().popMatrix();
            }
        }
    }

    private void centerIn(GuiGraphics g, String s, int x0, int x1, int y, int color) {
        int maxW = x1 - x0;
        int w = this.font.width(s);
        if (w <= maxW) {
            g.drawString(this.font, s, (x0 + x1) / 2 - w / 2, y, color, false);
        } else {
            float k = (float)maxW / w;
            if (k >= 0.66F) {
                int sw = (int)(w * k);
                this.fit(g, s, (x0 + x1) / 2 - sw / 2, y, maxW, color);
            } else {
                this.fit(g, s, x0, y, maxW, color);
            }
        }
    }

    private void centerFit(GuiGraphics g, String s, int y, int color) {
        this.centerIn(g, s, 14, 162, y, color);
    }

    private static final Map<String, String> ELLIPSIS = new HashMap<>();

    /**
     * Самое длинное начало строки, которое с «…» влезает в maxW при масштабе 0.66.
     * Раньше — посимвольное обрезание с замером всей строки на каждом шаге (сотни замеров на длинную
     * новость каждый кадр). Теперь бинарный поиск (ширина растёт с длиной — ответ тот же) и кэш.
     */
    private String ellipsize(String s, int maxW) {
        String key = maxW + "\u0000" + s;
        String cached = ELLIPSIS.get(key);
        if (cached != null) {
            return cached;
        }

        int lo = 1;
        int hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (this.font.width(s.substring(0, mid) + "…") * 0.66F > maxW) {
                hi = mid - 1;
            } else {
                lo = mid;
            }
        }

        String t = s.substring(0, lo);
        if (ELLIPSIS.size() > 512) {
            ELLIPSIS.clear();
        }

        ELLIPSIS.put(key, t);
        return t;
    }

    private int para(GuiGraphics g, String s, int x, int y, int w, int color, int maxLines) {
        List<FormattedCharSequence> lines = this.font.split(Component.literal(s), w);
        int n = Math.min(lines.size(), maxLines);

        for (int i = 0; i < n; i++) {
            if (!offPhone(y - 1, 11)) {
                g.drawString(this.font, lines.get(i), x, y, color, false);
            }

            y += 10;
        }

        return y;
    }

    private void item(GuiGraphics g, int currency, int x, int y, float s) {
        if (offPhone(y, Math.round(16.0F * s) + 1)) {
            return;
        }

        // цена в кредо за границей показана в талерах — и монета та же
        this.itemStack(g, currency == com.mavmavcat.domkredit.bank.Wallet.CUR && Cash.abroad() ? com.mavmavcat.domkredit.ModItems.TALER : HouseType.currencyItem(currency), x, y, s);
    }

    private void itemStack(GuiGraphics g, Item item, int x, int y, float s) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s, s);
        g.renderItem(new ItemStack(item), 0, 0);
        g.pose().popMatrix();
    }

    /** Экран телефона — y от 10 до 282 (в координатах телефона); всё целиком вне него всё равно обрезается. */
    private static boolean offPhone(int y, int h) {
        return y + h <= 10 || y >= 282;
    }

    private static void round(GuiGraphics g, int x, int y, int w, int h, int color, int r) {
        if (offPhone(y, h)) {
            return;
        }

        roundRaw(g, x, y, w, h, color, r);
    }

    /** Без отсечения — для координат экрана (боковые кнопки). */
    private static void roundRaw(GuiGraphics g, int x, int y, int w, int h, int color, int r) {
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color);
        } else {
            g.fill(x + r, y, x + w - r, y + h, color);

            for (int i = 0; i < r; i++) {
                double dy = r - i - 0.5;
                int inset = (int)Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
                g.fill(x + inset, y + i, x + r, y + i + 1, color);
                g.fill(x + w - r, y + i, x + w - inset, y + i + 1, color);
                g.fill(x + inset, y + h - i - 1, x + r, y + h - i, color);
                g.fill(x + w - r, y + h - i - 1, x + w - inset, y + h - i, color);
            }

            g.fill(x, y + r, x + r, y + h - r, color);
            g.fill(x + w - r, y + r, x + w, y + h - r, color);
        }
    }

    private static void pixelArt(GuiGraphics g, String[] art, int x, int y, int px, int color) {
        if (offPhone(y, art.length * px)) {
            return;
        }

        // Та же картинка, но отрезок одинаковых пикселей в строке — один прямоугольник, а не 10.
        for (int j = 0; j < art.length; j++) {
            String row = art[j];
            int n = row.length();
            int i = 0;

            while (i < n) {
                char c = row.charAt(i);
                if (c == '.') {
                    i++;
                } else {
                    boolean dark = c == 'D';
                    int start = i;

                    while (i < n) {
                        char d = row.charAt(i);
                        if (d == '.' || d == 'D' != dark) {
                            break;
                        }

                        i++;
                    }

                    g.fill(x + start * px, y + j * px, x + i * px, y + (j + 1) * px, dark ? 1711276032 : color);
                }
            }
        }
    }


    private static int lighter(int c) {
        int a = c & 0xFF000000;
        int r = Math.min(255, (c >> 16 & 0xFF) + 30);
        int gg = Math.min(255, (c >> 8 & 0xFF) + 30);
        int b = Math.min(255, (c & 0xFF) + 30);
        return a | r << 16 | gg << 8 | b;
    }

    private static int darker(int c) {
        int r = (c >> 16 & 0xFF) * 7 / 10;
        int gg = (c >> 8 & 0xFF) * 7 / 10;
        int b = (c & 0xFF) * 7 / 10;
        return 0xFF000000 | r << 16 | gg << 8 | b;
    }

    private static JsonArray arr(String key) {
        JsonObject d = ClientState.data;
        return d.has(key) && d.get(key).isJsonArray() ? d.getAsJsonArray(key) : new JsonArray();
    }

    private static JsonObject obj(String key) {
        JsonObject d = ClientState.data;
        return d.has(key) && d.get(key).isJsonObject() ? d.getAsJsonObject(key) : new JsonObject();
    }

    private static long left(JsonObject loan) {
        return loan.get("left").getAsLong() - ClientState.elapsed();
    }

    private static long timeNow() {
        JsonObject d = ClientState.data;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && d.has("day")) {
            // те же часы, что в руке и на вокзале: время суток мира, без догонялок с сервером
            return mc.level.getDayTime() - (d.get("day").getAsLong() - 1L) * 24000L;
        }

        long time = d.has("time") ? d.get("time").getAsLong() : 0L;
        return time + ClientState.elapsed();
    }

    private static long day() {
        JsonObject d = ClientState.data;
        long day = d.has("day") ? d.get("day").getAsLong() : 1L;
        return day + timeNow() / 24000L;
    }

    private static String clock() {
        long t = Math.floorMod(timeNow(), 24000L);
        long hours = (t / 1000L + 6L) % 24L;
        long minutes = t % 1000L * 60L / 1000L;
        return String.format("%02d:%02d", hours, minutes);
    }

    private static String duration(long ticks) {
        long d = ticks / 24000L;
        long h = ticks % 24000L / 1000L;
        return d > 0L ? d + " дн. " + h + " ч" : (h > 0L ? h + " ч" : "") + (h > 0L ? " " : "") + ticks % 1000L * 60L / 1000L + " мин";
    }

    private static String durationUa(long ticks) {
        long d = ticks / 24000L;
        long h = ticks % 24000L / 1000L;
        return d > 0L ? d + " дн. " + h + " год." : (h > 0L ? h + " год. " : "") + ticks % 1000L * 60L / 1000L + " хв.";
    }

    private static JsonObject nearestLoan() {
        JsonObject best = null;

        for (JsonElement e : arr("loans")) {
            JsonObject l = e.getAsJsonObject();
            if (!l.get("closed").getAsBoolean() && (best == null || l.get("left").getAsLong() < best.get("left").getAsLong())) {
                best = l;
            }
        }

        return best;
    }

    private static boolean hasOverdue() {
        JsonObject n = nearestLoan();
        return n != null && left(n) < 0L;
    }

    private static boolean jobsAlert() {
        JsonArray jobs = arr("jobs");

        for (JobType job : JobType.values()) {
            if (jobs.size() <= job.ordinal()) {
                break;
            }

            JsonObject st = jobs.get(job.ordinal()).getAsJsonObject();
            if (st.has("active") && st.get("active").getAsBoolean()) {
                long left = st.get("left").getAsLong() - ClientState.elapsed();
                if (job.kind == JobType.Kind.CONTRACT && left < 24000L && st.get("progress").getAsInt() < job.quota) {
                    return true;
                }

                if (job.kind == JobType.Kind.COURIER && st.has("hasParcel") && !st.get("hasParcel").getAsBoolean()) {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean saleAlert() {
        for (JsonElement e : arr("sales")) {
            if (e.getAsJsonObject().get("state").getAsInt() == 4) {
                return true;
            }
        }

        return false;
    }

    private static boolean utilAlert() {
        JsonObject util = obj("util");
        if (!util.has("homes")) {
            return false;
        }

        for (JsonElement e : util.getAsJsonArray("homes")) {
            JsonObject h = e.getAsJsonObject();
            if (h.get("owed").getAsInt() > 0 && !(h.has("paused") && h.get("paused").getAsBoolean())) {
                return true;
            }
        }

        return false;
    }

    private static boolean policeAlert() {
        JsonObject law = obj("law");
        return law.has("wanted") && !law.get("wanted").getAsString().isEmpty() || law.has("fines") && law.get("fines").getAsInt() > 0;
    }

    private static boolean diiaAlert() {
        JsonObject diia = obj("diia");
        if (diia.has("fines") && diia.get("fines").getAsInt() > 0) {
            return true;
        }

        if (diia.has("self")) {
            for (JsonElement e : diia.getAsJsonArray("self")) {
                int st = e.getAsJsonObject().get("state").getAsInt();
                if (st == 0 || st == 4 || st == 7 || st == 8) {
                    return true;
                }
            }
        }

        return false;
    }

    @Environment(EnvType.CLIENT)
    private record SideButton(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
        }
    }

    private record Hit(int x, int y, int w, int h, int clipTop, int clipBottom, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h && my >= this.clipTop && my < this.clipBottom;
        }
    }

    @Environment(EnvType.CLIENT)
    private interface IntAction {
        void run(int var1);
    }

    @Environment(EnvType.CLIENT)
    private enum Page {
        HOME,
        CATALOG,
        DETAIL,
        CARS,
        CAR_DETAIL,
        BANK,
        CASH,
        SHOP,
        GOOD_DETAIL,
        PROPERTY,
        FOOD,
        DIIA,
        JOBS,
        SCRAP,
        SALE,
        MARKET,
        COIN,
        CWALLET,
        NEWS,
        FURN,
        FURN_CAT,
        FURN_ITEM,
        UTIL,
        POLICE,
        WAR,
        FOOD_CAT,
        HELP,
        TAXI,
        DTEK,
        NAV,
        FURN_CART,
        NET,
        METRO,
        RAIL,
        MSG,
        BORDER,
        ELDARIA,
        /** Карта: наличные, обмен на талеры, руда, история. */
        WALLET;
    }

    @Environment(EnvType.CLIENT)
    private interface TpSlAction {
        void run(int var1, int var2);
    }
}
