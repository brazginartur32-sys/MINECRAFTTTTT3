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

    private String[] info() {
        return this.npc.info().split("\\|", -1);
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
        this.shown = this.npc.info();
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
                                    Component.literal(CityLife.CityGoods.NAMES[stall][i] + " — " + price + " т"),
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
                int pay = (int)num(in, 1, 0.0);
                y += 24;
                // Биржа труда, ВНЖ, гражданство, экзамен и присяга — страница «Эльдария» в телефоне (здесь подача идёт «на месте» — быстрее).
                this.addRenderableWidget(
                    Button.builder(Component.literal("Биржа труда, ВНЖ, гражданство →"), bx -> ClientState.send("eld_open", 0, 0, 0, false))
                        .bounds(x, y - 44, w, 20)
                        .build()
                );
                this.addRenderableWidget(
                    Button.builder(Component.literal("Работа разносчиком (+" + pay + " т)"), bx -> ClientState.send("city_clerk", 0, 0, 0, false))
                        .bounds(x, y - 20, w - 82, 20)
                        .build()
                );
                this.addRenderableWidget(
                    Button.builder(Component.literal("Бросить"), bx -> ClientState.send("city_clerk", 2, 0, 0, false))
                        .bounds(x + w - 78, y - 20, 78, 20)
                        .build()
                );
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
                        Button.builder(Component.literal(CityLife.TAXI_NAMES[i] + " — " + fare + " т"), bx -> ClientState.send("city_taxi", dest, 0, 0, false))
                            .bounds(x, y - 20 + i * 22, w, 20)
                            .build()
                    );
                }

                y += CityLife.TAXI_NAMES.length * 22 - 14;
        }

        this.addRenderableWidget(Button.builder(Component.literal("Спасибо, до свидания"), bx -> this.onClose()).bounds(x, y + 8, w, 20).build());
        this.layoutDone(this.height / 2 - 40 - 62, y + 8 + 20);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.npc.isAlive() && (Minecraft.getInstance().player == null || !(Minecraft.getInstance().player.distanceTo(this.npc) > 8.0F))) {
            if (!this.npc.info().equals(this.shown)) {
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
        int copper = count(Items.COPPER_INGOT);
        String wallet = "У вас: " + talers + " т, " + copper + " меди (и другие слитки — по их цене в меди)";
        switch (this.npc.role()) {
            case 1: {
                double rate = num(in, 0, 0.0);
                double was = num(in, 1, rate);
                double spread = num(in, 2, 0.0);
                String arrow = rate > was + 0.005 ? "▲" : (rate < was - 0.005 ? "▼" : "•");
                int col = rate > was + 0.005 ? -8593284 : (rate < was - 0.005 ? -36752 : -2236963);
                g.drawCenteredString(this.font, String.format(Locale.ROOT, "Курс: 1 талер = %.2f меди %s (вчера %.2f)", rate, arrow, was), cx, top - 46, col);
                g.drawCenteredString(
                    this.font,
                    String.format(Locale.ROOT, "Продаём вам: %.2f меди · покупаем у вас: %.2f меди", rate * (1.0 + spread), rate * (1.0 - spread)),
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
                    String.format(Locale.ROOT, "Нет талеров — картой: 1 т ≈ %.2f меди (+%d%% комиссия)", rate * (1.0 + com), Math.round(com * 100.0)),
                    cx,
                    top - 36,
                    -5592406
                );
                g.drawCenteredString(this.font, wallet, cx, this.height - 44, -5592406);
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
                    String.format(Locale.ROOT, "Оплата талерами, а нет — картой (1 т ≈ %.2f меди)", rate * (1.0 + num(in, 2, 0.05))),
                    cx,
                    top - 32,
                    -5592406
                );
                g.drawCenteredString(this.font, wallet, cx, this.height - 44, -5592406);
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
