package com.mavmavcat.domkredit.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;

/** Разговор с сотрудником (полиция, военные): строки и кнопки присылает сервер. */
@Environment(EnvType.CLIENT)
public class MenuScreen extends TouchScrollScreen {
    private JsonObject data;
    private int top;
    private long sentAt;

    public MenuScreen(JsonObject data) {
        super(Component.literal(data.get("title").getAsString()));
        this.data = data;
    }

    /** Ответ сервера: открыть, обновить или закрыть. */
    public static void receive(String json) {
        Minecraft mc = Minecraft.getInstance();
        if (json.isEmpty()) {
            if (mc.screen instanceof MenuScreen) {
                mc.setScreen(null);
            }

            return;
        }

        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (o.has("toast")) {
            ClientState.toast = o.get("toast").getAsString();
            ClientState.toastUntil = System.currentTimeMillis() + 5000L;
        }

        if (mc.screen instanceof MenuScreen s && s.npc() == o.get("npc").getAsInt()) {
            s.data = o;
            s.sentAt = 0L;
            s.rebuildWidgets();
        } else if (mc.screen == null || mc.screen instanceof MenuScreen || mc.screen instanceof PhoneScreen && o.get("npc").getAsInt() == -2) {
            // читал план у койки, а тут с вопросом подошли: вопрос важнее
            mc.setScreen(new MenuScreen(o));
        }
    }

    public int npc() {
        return this.data.get("npc").getAsInt();
    }

    /** Вопрос по ходу случая: спросить могут и через весь плац; закрывает его сервер. */
    private boolean far() {
        return this.data.has("leave");
    }

    private int wide() {
        return Math.min(300, this.width - 20);
    }

    /** Что ответили на последнее нажатие. */
    private String said;

    @Override
    protected void init() {
        int w = this.wide();
        int x = (this.width - w) / 2;
        JsonArray lines = this.data.getAsJsonArray("lines");
        JsonArray items = this.data.getAsJsonArray("items");
        int text = 16;
        // ответ — отдельной строкой под именем: внизу он закрывал бы кнопки
        this.said = ClientState.toast != null && System.currentTimeMillis() < ClientState.toastUntil ? ClientState.toast : null;
        if (this.said != null) {
            text += this.font.split(Component.literal(this.said), w - 8).size() * 10 + 8;
        }

        for (int i = 0; i < lines.size(); i++) {
            text += this.font.split(Component.literal(lines.get(i).getAsString()), w).size() * 10 + 2;
        }

        int body = 0;
        for (int i = 0; i < items.size(); i++) {
            body += this.note(items.get(i).getAsJsonObject(), w).size() * 9 + 24;
        }

        this.top = Math.max(6, (this.height - text - body - 30) / 2);
        int y = this.top + text + 4;
        for (int i = 0; i < items.size(); i++) {
            JsonObject it = items.get(i).getAsJsonObject();
            int a = it.get("a").getAsInt();
            int b = it.get("b").getAsInt();
            Button btn = this.addRenderableWidget(Button.builder(Component.literal(it.get("t").getAsString()), q -> {
                // двойное касание не отправляет действие дважды
                if (System.currentTimeMillis() - this.sentAt > 700L) {
                    this.sentAt = System.currentTimeMillis();
                    ClientState.send("menu", this.npc(), a, b, false);
                }
            }).bounds(x, y, w, 20).build());
            btn.active = it.get("on").getAsBoolean();
            y += 21 + this.note(it, w).size() * 9 + 3;
        }

        this.addRenderableWidget(Button.builder(Component.literal(this.far() ? this.data.get("leave").getAsString() : "До свидания"), q -> {
            if (this.far()) {
                // промолчал — это тоже ответ, ждать незачем
                ClientState.send("menu", this.npc(), com.mavmavcat.domkredit.law.Life.CHOICE, -1, false);
            }

            this.onClose();
        }).bounds(x, y + 2, w, 20).build());
        this.layoutDone(this.top, y + 22);
    }

    private List<FormattedCharSequence> note(JsonObject it, int w) {
        String n = it.get("n").getAsString();
        return n.isEmpty() ? List.of() : this.font.split(Component.literal(n), w - 4);
    }

    @Override
    public void tick() {
        super.tick();
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(this.npc());
        if (mc.player == null || !this.far() && (e == null || mc.player.distanceTo(e) > 8.0F)) {
            this.onClose();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int w = this.wide();
        int x = (this.width - w) / 2;
        int cx = this.width / 2;
        int y = this.top - this.scrollY;
        g.drawCenteredString(this.font, this.data.get("title").getAsString(), cx, y, -11654);
        y += 14;
        if (this.said != null) {
            List<FormattedCharSequence> t = this.font.split(Component.literal(this.said), w - 8);
            g.fill(x, y - 2, x + w, y + t.size() * 10 + 2, 0x66000000);
            for (FormattedCharSequence s : t) {
                g.drawCenteredString(this.font, s, cx, y, -7798904);
                y += 10;
            }

            y += 8;
        }

        JsonArray lines = this.data.getAsJsonArray("lines");
        for (int i = 0; i < lines.size(); i++) {
            for (FormattedCharSequence s : this.font.split(Component.literal(lines.get(i).getAsString()), w)) {
                g.drawCenteredString(this.font, s, cx, y, i == 0 ? -1 : -3355444);
                y += 10;
            }

            y += 2;
        }

        y += 6;
        JsonArray items = this.data.getAsJsonArray("items");
        for (int i = 0; i < items.size(); i++) {
            y += 21;
            for (FormattedCharSequence s : this.note(items.get(i).getAsJsonObject(), w)) {
                g.drawCenteredString(this.font, s, cx, y, -5592406);
                y += 9;
            }

            y += 3;
        }

        if (ClientState.toast != null && !ClientState.toast.equals(this.said) && System.currentTimeMillis() < ClientState.toastUntil) {
            List<FormattedCharSequence> t = this.font.split(Component.literal(ClientState.toast), w);
            int ty = this.height - 12 - t.size() * 10;
            g.fill(x - 4, ty - 4, x + w + 4, this.height - 8, -872415232);
            for (FormattedCharSequence s : t) {
                g.drawCenteredString(this.font, s, cx, ty, -1);
                ty += 10;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
