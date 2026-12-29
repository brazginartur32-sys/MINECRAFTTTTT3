package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Случай из жизни колонии. Те же шаги, что у сцены, но игрок ходит сам (пока его не взяли под руки), распорядок идёт дальше,
 * а жители колонии заняты случаем и потом возвращаются к своим делам.
 */
class Event extends Scene {
    record Option(String text, String note, boolean on, Runnable then) {
    }

    final LawData.Record r;
    /** Кто из своих занят этим случаем. */
    final List<OfficerEntity> lent = new ArrayList<>();
    /** Что сейчас делать — вместо распорядка на полосе. */
    String goal;
    /** Кого сейчас ведём сами: добежит — снова ходит своими ногами. */
    private final java.util.Set<OfficerEntity> steered = new java.util.HashSet<>();
    /** Важнее распорядка и тревоги: не обрывать. */
    boolean firm;
    /** Его ведут в карцер: завоет сирена — развернут в подвал. */
    boolean convoy;
    /** Нажали на блок или ударили человека, пока идёт случай: true — случай это съел. */
    Predicate<BlockPos> onTap;
    Predicate<OfficerEntity> onHit;
    private OfficerEntity asker;
    private List<String> talk = List.of();
    private List<Option> options = List.of();
    private boolean answered;
    private int waited;
    /** Вариант, который означает молчание. */
    private int silent;
    /** Сколько раз махнул кулаком посреди этого случая и до какого такта удар не считается новым. */
    int strikes;
    int struck;

    Event(ServerPlayer p, String title) {
        super(p, title);
        this.r = Custody.rec(p);
        this.inline = true;
    }

    // ------------------------------------------------------------------ люди

    /** Взять человека колонии (номер из Colony.PEOPLE) под этот случай. */
    OfficerEntity lend(int i) {
        OfficerEntity o = Colony.person(i, this.level);
        if (o == null) {
            return null;
        }

        if (!this.lent.contains(o)) {
            this.lent.add(o);
        }

        if (o.detouring()) {
            // обходил угол сам — дальше его ведёт случай
            o.free();
        }

        Habits.drop(o);
        o.borrowed = true;
        o.calm();
        if (o.isSleeping()) {
            o.stopSleeping();
        }

        if (o.settled()) {
            o.rise();
        }

        o.act(Act.STAND);
        return o;
    }

    /** Больше не нужен: пусть живёт по распорядку. */
    void giveBack(OfficerEntity o) {
        if (o != null && this.lent.remove(o)) {
            Life.release(o);
        }
    }

    void go(OfficerEntity o, double u, double t, Direction face, double speed, int act) {
        this.go(o, u, 1.0, t, face, speed, act);
    }

    void go(OfficerEntity o, double u, double y, double t, Direction face, double speed, int act) {
        if (o != null) {
            if (this.steered.remove(o)) {
                o.free();
            }

            o.wild = false;
            o.send(BlockPos.containing(Campus.at(this.server, u, y + 0.1, t)), face.toYRot(), speed, act);
        }
    }

    /** Подойти к игроку: через двери и в обход стен, пока не окажется рядом. */
    boolean chase(OfficerEntity o, double near, double speed) {
        if (o == null || !o.isAlive()) {
            return true;
        }

        if (this.run(o, this.p.position(), near, speed)) {
            o.wild = false;
            o.stay();
            return true;
        }

        return false;
    }

    /** Добежать до места: near — на каком расстоянии хватит, speed — как у обычной ходьбы (1 — шаг, 1,6 — бегом). */
    boolean run(OfficerEntity o, Vec3 to, double near, double speed) {
        Vec3 d = o.position().subtract(to);
        boolean by = this.steered.contains(o);
        if (Math.hypot(d.x, d.z) <= near && Math.abs(d.y) < 1.5) {
            if (by) {
                this.steered.remove(o);
                o.free();
            }

            return true;
        }

        if (!o.isPuppet()) {
            o.puppet();
            this.steered.add(o);
        }

        Walk.toward(o, to, Math.min(0.42, 0.198 * speed * speed));
        return false;
    }

    /** Шаг: подходит к игроку; не дошёл за отведённое время — окажется рядом, где его видно. */
    Event come(Supplier<OfficerEntity> who, double near, double speed, int limit) {
        this.then("подходит", limit, null, () -> this.chase(who.get(), near, speed));
        this.run(() -> {
            OfficerEntity o = who.get();
            if (o != null) {
                if (o.distanceTo(this.p) > near + 6.0) {
                    Vec3 v = Life.beside(this.level, this.p, o, near);
                    o.snapTo(v.x, v.y, v.z, o.getYRot(), 0.0F);
                }

                if (this.steered.remove(o)) {
                    o.free();
                }

                o.wild = false;
                o.stay();
                o.lookAt(this.p.position());
            }
        });
        return this;
    }

    // ------------------------------------------------------------------ выбор

    static Option opt(String text, String note, Runnable then) {
        return new Option(text, note, true, then);
    }

    /** Шаг: вопрос с вариантами. Молчание — вариант def. */
    Event ask(Supplier<OfficerEntity> npc, int ticks, int def, Supplier<List<String>> lines, Supplier<List<Option>> options) {
        String[] was = new String[1];
        this.then("вопрос", ticks + 20, () -> {
            this.asker = npc.get();
            this.talk = lines.get();
            this.options = options.get();
            this.answered = false;
            this.waited = 0;
            this.silent = def;
            was[0] = this.goal;
            if (this.asker == null || this.options.isEmpty()) {
                this.answered = true;
                return;
            }

            this.asker.lookAt(this.p.position());
            this.asker.sayTo(this.p, this.talk.get(0));
            this.goal = "Ответьте: " + this.asker.title();
            Menu.open(this.p, this.asker, null);
        }, () -> {
            if (this.answered) {
                this.goal = was[0];
                return true;
            }

            if (++this.waited > ticks) {
                this.goal = was[0];
                this.choose(def);
                Menu.close(this.p);
                return true;
            }

            return false;
        });
        return this;
    }

    private void choose(int i) {
        if (!this.answered && i >= 0 && i < this.options.size()) {
            this.answered = true;
            Option o = this.options.get(i);
            this.options = List.of();
            this.asker = null;
            // продолжение ответа — сразу за вопросом, даже если остальная сцена идёт по порядку
            boolean was = this.inline;
            this.inline = true;
            try {
                this.nest(o.then);
            } finally {
                this.inline = was;
            }
        } else {
            this.answered = true;
        }
    }

    Menu menu(OfficerEntity npc) {
        if (this.answered || npc != this.asker || this.options.isEmpty()) {
            return null;
        }

        Menu m = new Menu(npc);
        for (String s : this.talk) {
            m.line(s);
        }

        for (int i = 0; i < this.options.size(); i++) {
            Option o = this.options.get(i);
            if (i == this.silent && o.text.matches("\\(?(Промолчать|Молчать)\\)?")) {
                // та же кнопка, что внизу
                continue;
            }

            m.item(Life.CHOICE, i, o.text, o.note, o.on);
        }

        return m.leave("Промолчать");
    }

    boolean answer(OfficerEntity npc, int i) {
        if (!this.answered && i == -1 && npc != null && npc == this.asker) {
            this.choose(this.silent);
            return true;
        }

        if (this.answered || npc != this.asker || i < 0 || i >= this.options.size() || !this.options.get(i).on) {
            return false;
        }

        this.choose(i);
        return true;
    }

    boolean waiting() {
        return this.asker != null && !this.answered;
    }

    // ------------------------------------------------------------------ игрок

    String line(String key, Object... more) {
        return Lines.pick(this.p, key, more);
    }

    /** Реплика в чат и над головой. */
    Event say(Supplier<? extends OfficerEntity> who, String key, int ticks, Object... more) {
        this.then("слова", ticks, () -> this.speak(who.get(), this.line(key, more)), () -> false);
        return this;
    }

    /** Реплика только над головой. */
    void mutter(OfficerEntity o, String key, Object... more) {
        if (o != null && o.isAlive()) {
            o.bubble(this.line(key, more));
        }
    }

    boolean crouch() {
        return this.p.getLastClientInput().shift();
    }

    boolean jump() {
        return this.p.getLastClientInput().jump();
    }

    /** Отпустить там, где стоит. */
    void letGo() {
        if (this.esc != null) {
            this.loose(Scene.ground(this.level, this.esc), this.p.getYRot());
        }
    }

    boolean lying() {
        return this.esc != null && EscortEntity.lying(this.esc.mode()) != 0;
    }

    @Override
    void end() {
        for (OfficerEntity o : new ArrayList<>(this.lent)) {
            this.giveBack(o);
        }

        if (this.waiting() && this.p != null) {
            Menu.close(this.p);
        }

        this.answered = true;
        super.end();
    }
}
