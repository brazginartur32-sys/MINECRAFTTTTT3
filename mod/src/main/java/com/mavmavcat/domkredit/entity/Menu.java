package com.mavmavcat.domkredit.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.law.PoliceHouse;
import com.mavmavcat.domkredit.war.WarBorder;
import com.mavmavcat.domkredit.net.MenuPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Разговор с сотрудником: сервер собирает строки и кнопки, телефон или ПК просто рисует их (MenuScreen). */
public final class Menu {
    private final JsonObject o = new JsonObject();
    private final JsonArray lines = new JsonArray();
    private final JsonArray items = new JsonArray();

    private static final String[] WORK = new String[]{"Осторожно, край осыпается.", "К вечеру сделаем. Ну, к утру.", "Блок к блоку — как было.", "Каску бы вам. И нам по второй.", "Не мешай, командир, сами боимся."};

    public Menu(OfficerEntity npc) {
        this.o.addProperty("npc", npc.getId());
        this.o.addProperty("title", npc.getCustomName() == null ? "" : npc.getCustomName().getString());
    }

    /** Окно без собеседника со своим номером: кабинет президента. */
    public Menu(int id, String title) {
        this.o.addProperty("npc", id);
        this.o.addProperty("title", title);
    }

    /** Окно без собеседника: своя койка, тайник, план. */
    public Menu(String title) {
        this.o.addProperty("npc", -1);
        this.o.addProperty("title", title);
    }

    public Menu line(String text) {
        this.lines.add(text);
        return this;
    }

    public Menu item(int a, int b, String text, String note, boolean on) {
        JsonObject i = new JsonObject();
        i.addProperty("a", a);
        i.addProperty("b", b);
        i.addProperty("t", text);
        i.addProperty("n", note);
        i.addProperty("on", on);
        this.items.add(i);
        return this;
    }

    /** Надпись на нижней кнопке вместо «До свидания». */
    public Menu leave(String text) {
        this.o.addProperty("leave", text);
        return this;
    }

    /** Проверка: какие кнопки в окне. */
    public JsonArray debugItems() {
        return this.items;
    }

    private void send(ServerPlayer p, String toast) {
        this.o.add("lines", this.lines);
        this.o.add("items", this.items);
        if (toast != null) {
            this.o.addProperty("toast", toast);
        }

        ServerPlayNetworking.send(p, new MenuPayload(this.o.toString()));
    }

    public static void open(ServerPlayer p, Menu m, String toast) {
        m.send(p, toast);
    }

    public static void open(ServerPlayer p, OfficerEntity npc, String toast) {
        if (npc.role() == OfficerEntity.SOLDIER) {
            WarBorder.talk(p, npc);
            return;
        } else if (npc.role() == OfficerEntity.WORKER) {
            String help = com.mavmavcat.domkredit.war.WarService.help(p, npc);
            npc.sayTo(p, help != null ? help : WORK[p.getRandom().nextInt(WORK.length)]);
            return;
        }

        Menu m = build(p, npc);
        if (m != null) {
            com.mavmavcat.domkredit.law.Life.talked(p, npc);
            m.send(p, toast);
        } else if (toast != null) {
            npc.sayTo(p, toast);
        }
    }

    public static void close(ServerPlayer p) {
        ServerPlayNetworking.send(p, new MenuPayload(""));
    }

    private static Menu build(ServerPlayer p, OfficerEntity npc) {
        Menu ask = com.mavmavcat.domkredit.law.Life.menu(p, npc);
        if (ask != null) {
            return ask;
        }

        if (com.mavmavcat.domkredit.law.President.is(p)) {
            Menu visit = com.mavmavcat.domkredit.law.Visit.menu(p, npc);
            if (visit != null) {
                return visit;
            }
        }

        if (com.mavmavcat.domkredit.law.Life.taken(npc)) {
            return null;
        }

        return switch (npc.role()) {
            case OfficerEntity.DUTY, OfficerEntity.CHIEF, OfficerEntity.CLERK -> PoliceHouse.menu(p, npc);
            case OfficerEntity.FILTER -> WarBorder.menu(p, npc);
            case OfficerEntity.INVESTIGATOR -> com.mavmavcat.domkredit.law.Custody.menu(p, npc);
            case OfficerEntity.JUDGE -> com.mavmavcat.domkredit.law.Court.menu(p, npc);
            case OfficerEntity.WATCH, OfficerEntity.INMATE, OfficerEntity.COOK, OfficerEntity.MEDIC, OfficerEntity.MASTER, OfficerEntity.WARDEN, OfficerEntity.KEEPER ->
                com.mavmavcat.domkredit.law.Colony.menu(p, npc);
            default -> null;
        };
    }

    /** Люди, с которыми говорят под стражей: их окна не закрываются из-за ареста. */
    private static boolean inside(int role) {
        return role >= OfficerEntity.INVESTIGATOR;
    }

    /** Нажали кнопку: действие и снова меню со свежими строками. */
    public static void act(ServerPlayer p, int entity, int a, int b) {
        if (entity == -1) {
            com.mavmavcat.domkredit.law.Plan.act(p, a, b);
            return;
        } else if (entity == com.mavmavcat.domkredit.law.Office.ID) {
            com.mavmavcat.domkredit.law.Office.act(p, a, b);
            return;
        }

        Entity e = p.level().getEntity(entity);
        if (a != com.mavmavcat.domkredit.law.Life.CHOICE && e instanceof OfficerEntity npc && com.mavmavcat.domkredit.law.President.is(p) && com.mavmavcat.domkredit.law.Visit.act(p, npc, a, b)) {
            return;
        }

        if (a == com.mavmavcat.domkredit.law.Life.CHOICE) {
            close(p);
            if (e instanceof OfficerEntity npc) {
                com.mavmavcat.domkredit.law.Life.answer(p, npc, b);
            }
        } else if (e instanceof OfficerEntity npc && npc.isAlive() && p.distanceTo(npc) < 8.0F) {
            String toast = switch (npc.role()) {
                case OfficerEntity.DUTY, OfficerEntity.CHIEF, OfficerEntity.CLERK -> PoliceHouse.act(p, npc, a, b);
                case OfficerEntity.FILTER -> WarBorder.act(p, npc, a, b);
                case OfficerEntity.INVESTIGATOR -> com.mavmavcat.domkredit.law.Custody.act(p, npc, a, b);
                case OfficerEntity.JUDGE -> com.mavmavcat.domkredit.law.Court.act(p, npc, a, b);
                case OfficerEntity.WATCH, OfficerEntity.INMATE, OfficerEntity.COOK, OfficerEntity.MEDIC, OfficerEntity.MASTER, OfficerEntity.WARDEN, OfficerEntity.KEEPER ->
                    com.mavmavcat.domkredit.law.Colony.act(p, npc, a, b);
                default -> null;
            };
            if (p.isAlive() && npc.isAlive() && p.distanceTo(npc) < 8.0F && (inside(npc.role()) || !com.mavmavcat.domkredit.law.LawService.jailed(p))) {
                Menu m = inside(npc.role()) ? build(p, npc) : null;
                if (inside(npc.role()) && m == null) {
                    // разговор окончен: ответ — в чат
                    close(p);
                    if (toast != null) {
                        npc.sayTo(p, toast);
                    }
                } else {
                    open(p, npc, toast);
                }
            } else {
                close(p);
            }
        } else {
            close(p);
        }
    }
}
