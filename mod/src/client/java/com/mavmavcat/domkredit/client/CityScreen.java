package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.CityNpcEntity;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@Environment(EnvType.CLIENT)
public class CityScreen extends TouchScrollScreen {
    private final CityNpcEntity npc;
    private String shown = "";

    public CityScreen(CityNpcEntity npc) {
        super(Component.literal(npc.name()));
        this.npc = npc;
    }

    private static com.google.gson.JsonObject eld() {
        com.google.gson.JsonObject d = ClientState.data;
        return d.has("eld") && d.get("eld").isJsonObject() ? d.getAsJsonObject("eld") : new com.google.gson.JsonObject();
    }

    /** Состояние экрана: при изменении кнопки собираются заново. */
    private String key() {
        if (this.npc.role() != CityNpcEntity.BOSS) {
            return this.npc.info();
        }

        com.google.gson.JsonObject e = eld();
        String shift = e.has("shift") ? e.getAsJsonObject("shift").get("job") + "/" + e.getAsJsonObject("shift").get("stage") : "-";
        return this.npc.info() + e.has("status") + (e.has("job") ? e.get("job").toString() + e.get("access") + e.get("todayLeft") : "") + shift;
    }

    private Button button(String text, int x, int y, int w, Runnable run) {
        return this.addRenderableWidget(Button.builder(Component.literal(text), bx -> run.run()).bounds(x, y, w, 20).build());
    }

    /** Начальник: устроиться, начать смену, уволиться. Биржа труда: все места сразу. */
    private int boss(int x, int y, int w) {
        com.google.gson.JsonObject e = eld();
        if (!e.has("jobs")) {
            return y;
        }

        int own = (int)num(this.info(), 0, -1.0);
        com.google.gson.JsonArray jobs = e.getAsJsonArray("jobs");
        int job = e.get("job").getAsInt();
        int access = e.get("access").getAsInt();
        boolean shift = e.has("shift");
        if (own < 0) {
            // восемь мест — в две колонки, иначе на телефоне нижние кнопки уходят за край
            int cw = Math.min(170, (this.width - 24) / 2);
            int x0 = this.width / 2 - cw - 2;
            for (int i = 0; i < jobs.size(); i++) {
                com.google.gson.JsonObject j = jobs.get(i).getAsJsonObject();
                int id = i;
                String title = j.get("title").getAsString();
                if (title.length() > 17) {
                    title = title.substring(0, Math.max(title.indexOf(' '), 1));
                }

                Button b = this.button((i == job ? "✔ " : "") + title + " · " + j.get("pay").getAsInt() + " т", x0 + i % 2 * (cw + 4), y + i / 2 * 22, cw, () -> ClientState.send("eld", 1, id, 0, false));
                b.active = i != job && access >= j.get("access").getAsInt() && !shift && j.get("fired").getAsLong() < 0L;
            }

            y += (jobs.size() + 1) / 2 * 22;
            this.button("ВНЖ, гражданство, экзамен →", x, y + 4, w, () -> ClientState.send("eld_open", 0, 0, 0, false));
            return y + 26;
        }

        com.google.gson.JsonObject j = jobs.get(own).getAsJsonObject();
        y += 14;
        if (job != own) {
            Button b = this.button("Устроиться: " + j.get("pay").getAsInt() + " т за смену", x, y, w, () -> ClientState.send("eld", 1, own, 0, false));
            b.active = access >= j.get("access").getAsInt() && !shift && j.get("fired").getAsLong() < 0L;
            y += 22;
        } else if (!shift) {
            Button b = this.button("Начать смену (сегодня ещё " + e.get("todayLeft").getAsInt() + ")", x, y, w, () -> ClientState.send("eld", 2, 0, 0, false));
            b.active = e.get("todayLeft").getAsInt() > 0;
            y += 22;
            this.button("Уволиться", x, y, w, () -> ClientState.send("eld", 4, 0, 0, false));
            y += 22;
        } else {
            this.button("Бросить смену (замечание)", x, y, w, () -> ClientState.send("eld", 3, 0, 0, false));
            y += 22;
        }

        this.button("Подробно в телефоне →", x, y, w, () -> ClientState.send("eld_open", 0, 0, 0, false));
        return y + 22;
    }

    private String[] info() {
        return this.npc.info().split("\\|", -1);
    }

    private com.mavmavcat.domkredit.rail.CityService.Menu menu() {
        int k = (int)num(this.info(), 0, -1.0);
        return k >= 0 && k < com.mavmavcat.domkredit.rail.CityService.MENU.length ? com.mavmavcat.domkredit.rail.CityService.MENU[k] : null;
    }

    private static double num(String[] a, int i, double def) {
        try {
            return i < a.length ? Double.parseDouble(a[i]) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int count(Item item) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            return 0;
        }

        int n = 0;

        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(item)) {
                n += s.getCount();
            }
        }

        return n;
    }

    @Override
    protected void init() {
        this.shown = this.key();
        int w = 240;
        int x = (this.width - w) / 2;
        int y = this.height / 2 - 40;
        String[] in = this.info();
        switch (this.npc.role()) {
            case 1:
                int[] amounts = new int[]{1, 10, 50};

                for (int i = 0; i < 3; i++) {
                    int n = amounts[i];
                    this.addRenderableWidget(
                        Button.builder(Component.literal("Купить " + n), bx -> ClientState.send("city_exchange", n, 0, 0, false))
                            .bounds(x + i * 81, y, 78, 20)
                            .build()
                    );
                    int sell = i == 2 ? 0 : n;
                    this.addRenderableWidget(
                        Button.builder(Component.literal(i == 2 ? "Продать все" : "Продать " + n), bx -> ClientState.send("city_exchange", sell, 0, 0, true))
                            .bounds(x + i * 81, y + 24, 78, 20)
                            .build()
                    );
                }

                y += 54;
                break;
            case 2:
                int stall = (int)num(in, 0, 0.0);
                CityLife.CityGoods.factor = num(in, 3, 1.0);
                if (stall >= 0 && stall < CityLife.CityGoods.ITEMS.length) {
                    for (int i = 0; i < CityLife.CityGoods.ITEMS[stall].length; i++) {
                        int item = i;
                        int price = CityLife.CityGoods.price(stall, i);
                        this.addRenderableWidget(
                            Button.builder(
                                    Component.literal(CityLife.CityGoods.title(stall, i) + " — " + price + " ₮"),
                                    bx -> ClientState.send("city_buy", stall, item, 0, false)
                                )
                                .bounds(x + 22, y - 20 + i * 22, w - 22, 20)
                                .build()
                        );
                    }

                    y += CityLife.CityGoods.ITEMS[stall].length * 22 - 14;
                }
                break;
            case 3:
                String[] houses = in[0].split(";");
                y += 24;
                // Биржа труда, ВНЖ, гражданство, экзамен и присяга — страница «Эльдария» в телефоне (здесь подача идёт «на месте» — быстрее).
                this.addRenderableWidget(
                    Button.builder(Component.literal("Биржа труда, ВНЖ, гражданство →"), bx -> ClientState.send("eld_open", 0, 0, 0, false))
                        .bounds(x, y - 44, w, 20)
                        .build()
                );
                y -= 22;
                int row = 0;

                for (String h : houses) {
                    String[] f = h.split(":", -1);
                    if (f.length >= 4) {
                        int id = (int)num(f, 0, -1.0);
                        boolean river = "1".equals(f[1]);
                        String name = f.length > 4 && !f[4].isEmpty() ? f[4] : (river ? "Дом у реки" : "Дом №" + id);
                        String title = name + " — " + f[2] + " т" + (river ? " (раб. виза)" : "");
                        boolean sold = !f[3].isEmpty();
                        Button b = Button.builder(
                                Component.literal(sold ? name + ": продан — " + f[3] : "Купить: " + title),
                                bt -> ClientState.send("city_clerk", 1, id, 0, false)
                            )
                            .bounds(x, y + 6 + row * 22, w, 20)
                            .build();
                        b.active = !sold;
                        this.addRenderableWidget(b);
                        row++;
                    }
                }

                y += 6 + row * 22;
                break;
            case 4:
                int fare = (int)num(in, 0, 0.0);

                for (int i = 0; i < CityLife.TAXI_NAMES.length; i++) {
                    int dest = i;
                    this.addRenderableWidget(
                        Button.builder(Component.literal(CityLife.TAXI_NAMES[i] + " — " + fare + " ₮"), bx -> ClientState.send("city_taxi", dest, 0, 0, false))
                            .bounds(x, y - 20 + i * 22, w, 20)
                            .build()
                    );
                }

                y += CityLife.TAXI_NAMES.length * 22 - 14;
                break;
            case CityNpcEntity.SERVICE: {
                com.mavmavcat.domkredit.rail.CityService.Menu m = this.menu();
                if (m != null) {
                    y -= 10;
                    for (int i = 0; i < m.offers().length; i++) {
                        com.mavmavcat.domkredit.rail.CityService.Offer o = m.offers()[i];
                        int item = i;
                        String n = o.name() + (o.count() > 1 && o.kind() == 0 ? " ×" + o.count() : "") + " — " + com.mavmavcat.domkredit.war.WarEconomy.city(o.price(), num(in, 3, 2.0)) + " ₮";
                        this.button(n, x + 22, y + i * 22, w - 22, () -> ClientState.send("city_service", item, 0, 0, false));
                    }

                    y += m.offers().length * 22 - 6;
                }
                break;
            }
            case CityNpcEntity.BOSS:
                y = this.boss(x, y, w);
        }

        this.addRenderableWidget(Button.builder(Component.literal("Спасибо, до свидания"), bx -> this.onClose()).bounds(x, y + 8, w, 20).build());
        this.layoutDone(this.height / 2 - 40 - 62, y + 8 + 20);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.npc.isAlive() && (Minecraft.getInstance().player == null || !(Minecraft.getInstance().player.distanceTo(this.npc) > 8.0F))) {
            if (!this.key().equals(this.shown)) {
                this.rebuildWidgets();
            }
        } else {
            this.onClose();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int cx = this.width / 2;
        int top = this.height / 2 - 40 - this.scrollY;
        String[] in = this.info();
        g.drawCenteredString(this.font, this.npc.name(), cx, top - 62, -11654);
        int talers = count(ModItems.TALER);
        String wallet = "У вас: " + (talers + Cash.num("taler")) + " ₮ и " + Cash.num("card") + " ₭ на карте";
        int up = (int)num(in, this.npc.role() == 4 ? 3 : 4, 0.0);
        if (up > 0 && (this.npc.role() == 2 || this.npc.role() == 4 || this.npc.role() == CityNpcEntity.SERVICE)) {
            wallet += " · война: цены +" + up + "%";
        }
        switch (this.npc.role()) {
            case 1: {
                double rate = num(in, 0, 0.0);
                double was = num(in, 1, rate);
                double spread = num(in, 2, 0.0);
                String arrow = rate > was + 0.005 ? "▲" : (rate < was - 0.005 ? "▼" : "•");
                int col = rate > was + 0.005 ? -8593284 : (rate < was - 0.005 ? -36752 : -2236963);
                g.drawCenteredString(this.font, String.format(Locale.ROOT, "Курс: 1 ₮ = %.2f ₭ %s (вчера %.2f)", rate, arrow, was), cx, top - 46, col);
                g.drawCenteredString(
                    this.font,
                    String.format(Locale.ROOT, "Продаём вам: %.2f ₭ · покупаем у вас: %.2f ₭", rate * (1.0 + spread), rate * (1.0 - spread)),
                    cx,
                    top - 32,
                    -1
                );
                g.drawCenteredString(this.font, wallet, cx, top - 18, -5592406);
                break;
            }
            case 2: {
                int stall = (int)num(in, 0, 0.0);
                double rate = num(in, 1, 3.0);
                double com = num(in, 2, 0.05);
                if (stall >= 0 && stall < CityLife.CityGoods.ITEMS.length) {
                    g.drawCenteredString(this.font, "Палатка «" + CityLife.CityGoods.STALL[stall] + "»", cx, top - 48, -1);

                    for (int i = 0; i < CityLife.CityGoods.ITEMS[stall].length; i++) {
                        g.renderItem(new ItemStack(CityLife.CityGoods.ITEMS[stall][i]), (this.width - 240) / 2, top - 18 + i * 22);
                    }
                }

                g.drawCenteredString(
                    this.font,
                    String.format(Locale.ROOT, "Нет талеров — картой: 1 ₮ ≈ %.2f ₭ (+%d%% комиссия)", rate * (1.0 + com), Math.round(com * 100.0)),
                    cx,
                    top - 36,
                    -5592406
                );
                g.drawCenteredString(this.font, wallet, cx, this.height - 44, -5592406);
                break;
            }
            case CityNpcEntity.SERVICE: {
                com.mavmavcat.domkredit.rail.CityService.Menu m = this.menu();
                if (m != null) {
                    g.drawCenteredString(this.font, m.title(), cx, top - 48, -1);
                    g.drawCenteredString(this.font, "«" + m.hello() + "»", cx, top - 36, -5592406);
                    g.drawCenteredString(this.font, wallet, cx, top - 24, -5592406);
                    for (int i = 0; i < m.offers().length; i++) {
                        g.renderItem(com.mavmavcat.domkredit.rail.CityService.icon(m.offers()[i]), (this.width - 240) / 2, top - 8 + i * 22);
                    }
                }
                break;
            }
            case 3:
                g.drawCenteredString(this.font, "Ратуша: работа, документы и дома на продажу", cx, top - 46, -1);
                g.drawCenteredString(this.font, wallet, cx, top - 32, -5592406);
                break;
            case 4: {
                double rate = num(in, 1, 3.0);
                g.drawCenteredString(this.font, "Такси по городу — куда едем?", cx, top - 46, -1);
                g.drawCenteredString(
                    this.font,
                    String.format(Locale.ROOT, "Оплата талерами, а нет — картой (1 ₮ ≈ %.2f ₭)", rate * (1.0 + num(in, 2, 0.05))),
                    cx,
                    top - 32,
                    -5592406
                );
                g.drawCenteredString(this.font, wallet, cx, this.height - 44, -5592406);
                break;
            }
            case CityNpcEntity.BOSS: {
                com.google.gson.JsonObject e = eld();
                int own = (int)num(in, 0, -1.0);
                if (!e.has("jobs")) {
                    g.drawCenteredString(this.font, "Минутку, ищу ваши бумаги…", cx, top - 40, -1);
                } else if (own < 0) {
                    g.drawCenteredString(this.font, "Биржа труда: выберите работу — начинать у начальника", cx, top - 48, -1);
                    g.drawCenteredString(this.font, "Ваш статус: " + e.get("status").getAsString(), cx, top - 37, -5592406);
                    int ty = top - 26;
                    Component rule = Component.literal("Каменщик и сторож — с ВНЖ, ратуша — для граждан, остальные — с рабочей визой");
                    for (net.minecraft.util.FormattedCharSequence s : this.font.split(rule, Math.min(340, this.width - 24))) {
                        g.drawCenteredString(this.font, s, cx, ty, -5592406);
                        ty += 10;
                    }
                } else {
                    com.google.gson.JsonObject j = e.getAsJsonArray("jobs").get(own).getAsJsonObject();
                    g.drawCenteredString(this.font, j.get("title").getAsString() + " · " + j.get("employer").getAsString(), cx, top - 48, -1);
                    int ty = top - 36;
                    for (net.minecraft.util.FormattedCharSequence s : this.font.split(Component.literal(j.get("desc").getAsString()), 300)) {
                        g.drawCenteredString(this.font, s, cx, ty, -2236963);
                        ty += 10;
                    }

                    String mine = "Ваш разряд: " + j.get("grade").getAsString() + ", смен отработано " + j.get("shifts").getAsInt();
                    if (e.has("shift") && e.getAsJsonObject("shift").get("job").getAsInt() == own) {
                        com.google.gson.JsonObject sh = e.getAsJsonObject("shift");
                        mine = "Смена идёт: сделано " + sh.get("done").getAsInt() + " из " + sh.get("need").getAsInt();
                    }

                    g.drawCenteredString(this.font, mine, cx, ty + 2, -11654);
                }
            }
        }

        if (ClientState.toast != null && System.currentTimeMillis() < ClientState.toastUntil) {
            g.drawCenteredString(this.font, ClientState.toast, cx, this.height - 30, -1);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
