package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.metro.MetroClock;
import com.mavmavcat.domkredit.mobile.MobileConfig;
import com.mavmavcat.domkredit.net.SkyPayload;
import com.mavmavcat.domkredit.war.Flight;
import com.mavmavcat.domkredit.war.Kind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Небо войны на экране игрока: полёт, трассеры, дым, взрывы, звук с запаздыванием, сирена и плашка тревоги. */
@Environment(EnvType.CLIENT)
public final class SkyClient {
    private static final SoundEvent SIREN = sound("war.siren");
    private static final SoundEvent CLEAR = sound("war.clear");
    private static final SoundEvent SHAHED = sound("war.shahed");
    private static final SoundEvent JET = sound("war.jet");
    private static final SoundEvent WHISTLE = sound("war.whistle");
    private static final SoundEvent NEAR = sound("war.boom_near");
    private static final SoundEvent FAR = sound("war.boom_far");
    private static final SoundEvent LAUNCH = sound("war.launch");
    private static final SoundEvent AIRBURST = sound("war.airburst");
    private static final SoundEvent GUNS = sound("war.guns");
    private static final SoundEvent MG = sound("war.mg");
    private static final SoundEvent FLAK = sound("war.flak");
    private static final SoundEvent GLASS = sound("war.glass");
    private static final SoundEvent RUBBLE = sound("war.rubble");
    private static final SoundEvent ALARM = sound("war.alarm");
    private static final SoundEvent RUMBLE = sound("war.rumble");
    private static final SoundEvent RING = sound("war.ring");
    private static final SoundEvent FIGHTER = sound("war.fighter");
    /** Скорость звука в блоках за такт: гром приходит после вспышки. */
    private static final double SOUND = 17.0;
    private static final Map<Integer, Fly> FLYING = new LinkedHashMap<>();
    /** Дымные следы того, что уже взорвалось. */
    private static final List<Fly> GHOSTS = new ArrayList<>();
    private static final List<Blast> BLASTS = new ArrayList<>();
    private static final List<Later> LATER = new ArrayList<>();
    private static final List<Junk> JUNK = new ArrayList<>();
    private static final RandomSource RNG = RandomSource.create();
    private static final boolean MOBILE = MobileConfig.get().perfActive();
    private static boolean alert;
    private static String text = "";
    private static long until;
    private static long alertAt;
    private static long clearAt = -1000L;
    private static Voice siren;
    private static double shake;
    /** Оглушило: 1 — только что, 0 — прошло. */
    private static double stun;
    /** Сирена снова в голос: началась повторная волна. */
    private static long again = -1000L;
    private static float shakeX;
    private static float shakeY;

    private static final class Fly {
        final Flight f;
        Voice engine;
        Voice whistle;
        boolean launched;
        double ended;

        Fly(Flight f) {
            this.f = f;
        }

        void hush() {
            if (this.engine != null) {
                this.engine.end();
            }

            if (this.whistle != null) {
                this.whistle.end();
            }
        }
    }

    /** Звук, который ещё не дошёл. */
    private record Later(double at, SoundEvent ev, Vec3 pos, float volume, float pitch, double shake) {
    }

    /** Огненный шар: клубы разлетаются, остывают из белого в рыжий и дым. air — разрыв в небе. */
    private record Blast(Vec3 at, double r, double t0, int seed, boolean air, boolean water) {
        static final double LIFE = 58.0;
    }

    /** Горящий обломок сбитой цели. */
    private static final class Junk {
        double x;
        double y;
        double z;
        double vx;
        double vy;
        double vz;
        int age;
    }

    private SkyClient() {
    }

    private static SoundEvent sound(String id) {
        return SoundEvent.createVariableRangeEvent(DomKredit.id(id));
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(SkyPayload.TYPE, (p, ctx) -> accept(p));
        ClientTickEvents.END_CLIENT_TICK.register(SkyClient::tick);
        WorldRenderEvents.BEFORE_ENTITIES.register(SkyClient::render);
        HudElementRegistry.addLast(DomKredit.id("air_raid"), SkyClient::hud);
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(SkyClient::reset));
    }

    private static void reset() {
        FLYING.values().forEach(Fly::hush);
        FLYING.clear();
        GHOSTS.clear();
        LATER.clear();
        SkyGuns.reset();
        stun = 0.0;
        JUNK.clear();
        BLASTS.clear();
        if (siren != null) {
            siren.end();
            siren = null;
        }

        alert = false;
        text = "";
        shake = 0.0;
    }

    public static int debugCount() {
        return FLYING.size();
    }

    /** Идёт ли тревога там, где игрок. */
    static boolean alert() {
        return alert;
    }

    public static boolean debugAlert() {
        return alert;
    }

    private static double now(Minecraft mc) {
        return MetroClock.now(mc.level.getGameTime());
    }

    private static void accept(SkyPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        double t = now(mc);
        if (alert != (p.alert() != 0)) {
            alert = p.alert() != 0;
            if (alert) {
                alertAt = mc.level.getGameTime();
            } else {
                clearAt = mc.level.getGameTime();
                if (mc.level.dimension() == Level.OVERWORLD) {
                    mc.getSoundManager().play(new SimpleSoundInstance(CLEAR.location(), SoundSource.AMBIENT, 0.55F, 1.0F, RNG, false, 0, Attenuation.NONE, 0.0, 0.0, 0.0, true));
                }
            }
        }

        if (alert && text.startsWith("Небо") && !p.text().startsWith("Небо")) {
            again = mc.level.getGameTime();
        }

        text = p.text();
        until = p.until();
        java.util.Set<Integer> alive = new java.util.HashSet<>();
        for (Flight f : p.flights()) {
            alive.add(f.id);
            Fly old = FLYING.get(f.id);
            if (old == null) {
                if (t < end(f) + 10.0) {
                    FLYING.put(f.id, new Fly(f));
                }
            } else {
                old.f.down = f.down;
                old.f.t0 = f.t0;
                old.f.t1 = f.t1;
            }
        }

        // сервер уже забыл — но у нас ещё секунду летит: доигрываем до конца
        FLYING.values().removeIf(q -> {
            if (!alive.contains(q.f.id) && t < end(q.f) - 25.0) {
                q.hush();
                return true;
            }

            return false;
        });
    }

    static java.util.Collection<Flight> flights() {
        List<Flight> l = new ArrayList<>(FLYING.size());
        FLYING.values().forEach(q -> l.add(q.f));
        return l;
    }

    private static double end(Flight f) {
        return f.down > 0L ? Math.min(f.down, f.t1) : f.t1;
    }

    // ------------------------------------------------------------------ такт

    private static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }

        if (mc.isPaused()) {
            return;
        }

        double t = now(mc);
        Vec3 me = mc.player.getEyePosition();
        siren(mc);
        Iterator<Fly> it = FLYING.values().iterator();
        while (it.hasNext()) {
            Fly q = it.next();
            Flight f = q.f;
            if (t >= end(f)) {
                it.remove();
                q.hush();
                q.ended = t;
                if (f.kind.steep() || f.kind == Kind.SAM || f.kind == Kind.CRUISE || f.kind == Kind.DEBRIS) {
                    GHOSTS.add(q);
                }

                if (f.kind.ours()) {
                    if (f.kind == Kind.SAM && f.down == 0L) {
                        missed(level, f, t, me);
                    }

                    continue;
                }

                if (f.down > 0L && f.down < f.t1) {
                    airburst(mc, level, f, f.at(f.down), me);
                } else {
                    boom(mc, level, f, me);
                }
            } else if (t >= f.t0 && f.kind != Kind.BURST) {
                voices(mc, q, t, me);
            }
        }

        GHOSTS.removeIf(q -> t - q.ended > 50.0);
        BLASTS.removeIf(q -> t - q.t0 > Blast.LIFE || t < q.t0 - 20.0);
        Iterator<Later> li = LATER.iterator();
        while (li.hasNext()) {
            Later l = li.next();
            if (t >= l.at) {
                li.remove();
                // далёкий звук ставим ближе по тому же направлению: иначе движок его отбросит
                Vec3 v = l.pos.subtract(me);
                double d = v.length();
                Vec3 at = d > 24.0 ? me.add(v.scale(24.0 / d)) : l.pos;
                mc.getSoundManager().play(new SimpleSoundInstance(l.ev.location(), SoundSource.AMBIENT, l.volume, l.pitch, RNG, false, 0, Attenuation.LINEAR, at.x, at.y, at.z, false));
                shake = Math.max(shake, l.shake);
            }
        }

        junk(level);
        SkyGuns.tick(mc, level, t, me);
        // где-то далеко работает ПВО: тревога — это не тишина до первого взрыва
        if (alert && RNG.nextInt(190) == 0) {
            double a = RNG.nextDouble() * Math.PI * 2.0;
            mc.getSoundManager().play(new SimpleSoundInstance(
                RUMBLE.location(), SoundSource.AMBIENT, (0.12F + RNG.nextFloat() * 0.22F) * (under(mc) ? 0.4F : 1.0F), 0.85F + RNG.nextFloat() * 0.3F, RNG, false, 0, Attenuation.LINEAR, me.x + Math.cos(a) * 20.0, me.y + 4.0,
                me.z + Math.sin(a) * 20.0, false
            ));
        }

        stun = Math.max(0.0, stun - 0.012);
        shake(mc);
    }

    private static boolean under(Minecraft mc) {
        return mc.level.getBrightness(LightLayer.SKY, mc.player.blockPosition()) == 0;
    }

    private static void siren(Minecraft mc) {
        boolean on = alert && mc.level.dimension() == Level.OVERWORLD;
        if (on && (siren == null || siren.isStopped())) {
            siren = new Voice(SIREN, null);
            mc.getSoundManager().play(siren);
        }

        if (siren != null) {
            if (!on) {
                siren.end();
                siren = null;
            } else {
                long age = mc.level.getGameTime() - alertAt;
                // первые полминуты в голос, потом фоном; под землёй почти не слышно
                double v = age < 480L || mc.level.getGameTime() - again < 200L ? 0.42 : 0.13;
                siren.target(under(mc) ? v * 0.22 : v, 1.0);
            }
        }
    }

    private static void voices(Minecraft mc, Fly q, double t, Vec3 me) {
        Flight f = q.f;
        // слышим то место, где он был, когда звук вышел
        Vec3 real = f.at(t);
        double dist = real.distanceTo(me);
        Vec3 pos = f.at(Math.max(f.t0, t - Math.min(40.0, dist / SOUND)));
        Vec3 v = f.at(t).subtract(f.at(t - 1.0));
        Vec3 to = me.subtract(pos);
        double closing = to.length() < 0.1 ? 0.0 : v.dot(to.normalize());
        double doppler = SOUND / Math.max(6.0, SOUND - closing * 1.4);
        if (f.kind == Kind.SAM) {
            if (!q.launched) {
                q.launched = true;
                Vec3 from = f.at(f.t0);
                double d = from.distanceTo(me);
                LATER.add(new Later(t + d / SOUND, LAUNCH, from, vol(d, 300.0), 0.92F + RNG.nextFloat() * 0.16F, d < 60.0 ? 0.7 : 0.0));
                if (d < 220.0 && from.y < me.y + 60.0) {
                    // пуск с земли: вспышка и клуб дыма вокруг установки
                    for (int i = 0; i < (MOBILE ? 14 : 28); i++) {
                        double a = RNG.nextDouble() * Math.PI * 2.0;
                        mc.level.addParticle(i % 3 == 0 ? ParticleTypes.FLAME : ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, from.x + Math.cos(a), from.y + 0.4, from.z + Math.sin(a), Math.cos(a) * 0.16, 0.03, Math.sin(a) * 0.16);
                    }
                }
            }

            return;
        }

        if (f.kind == Kind.DEBRIS) {
            // обломки шипят и посвистывают, пока падают
            double k = Math.max(0.0, 1.0 - dist / 90.0) * (under(mc) ? 0.3 : 1.0);
            if (q.whistle == null && k > 0.0) {
                q.whistle = new Voice(WHISTLE, me);
                mc.getSoundManager().play(q.whistle);
            }

            if (q.whistle != null) {
                q.whistle.place(me, real);
                q.whistle.target(k * 0.6, 0.75);
            }

            return;
        }

        double reach = switch (f.kind) {
            case SHAHED -> 170.0;
            case JET -> 210.0;
            case CRUISE -> 190.0;
            case GLIDE -> 90.0;
            case FIGHTER -> 330.0;
            default -> 260.0;
        };
        if (dist < reach * 1.1) {
            if (q.engine == null || q.engine.isStopped()) {
                q.engine = new Voice(f.kind == Kind.SHAHED ? SHAHED : f.kind == Kind.FIGHTER ? FIGHTER : JET, me);
                mc.getSoundManager().play(q.engine);
            }

            double near = Math.max(0.0, 1.0 - dist / reach);
            q.engine.place(me, pos);
            q.engine.target(near * near * (f.kind == Kind.SHAHED ? 1.0 : 0.85) * (under(mc) ? 0.25 : 1.0), doppler * (f.kind.steep() ? 0.7 : 1.0));
        } else if (q.engine != null) {
            q.engine.end();
            q.engine = null;
        }

        if (f.kind == Kind.FIGHTER) {
            return;
        }

        // свист: последние секунды перед ударом рядом (шахед вместо свиста воет, срываясь в пике)
        double left = f.t1 - t;
        double target = Math.sqrt(Math.pow(f.x1 - me.x, 2) + Math.pow(f.z1 - me.z, 2));
        boolean whistles = f.kind != Kind.SHAHED && f.kind != Kind.JET;
        double k = 1.0 - left / 80.0;
        double fall = whistles && left < 80.0 && target < 110.0 ? (0.25 + 0.75 * k) * (1.0 - target / 130.0) : 0.0;
        // и когда проходит над самой головой (над домом): налетает высоким свистом, уходит низким
        double aside = Math.hypot(real.x - me.x, real.z - me.z);
        double pass = f.kind != Kind.SHAHED && aside < 120.0 ? Math.pow(1.0 - aside / 120.0, 0.8) * Math.max(0.35, 1.0 - Math.abs(real.y - me.y) / 420.0) * 0.9 : 0.0;
        if (fall > 0.0 || pass > 0.0) {
            if (q.whistle == null || q.whistle.isStopped()) {
                q.whistle = new Voice(WHISTLE, me);
                mc.getSoundManager().play(q.whistle);
            }

            q.whistle.place(me, real);
            q.whistle.target(Math.max(fall, pass) * (under(mc) ? 0.3 : 1.0), fall >= pass ? 1.55 - 0.85 * k : 1.0 * doppler);
        } else if (q.whistle != null) {
            q.whistle.end();
            q.whistle = null;
        }

        if (f.kind == Kind.SHAHED && left < 50.0 && q.engine != null) {
            q.engine.target(q.engine.want(), 1.05 + (1.0 - left / 50.0) * 0.55);
        }

    }

    static float vol(double d, double reach) {
        double k = Math.max(0.0, 1.0 - d / reach);
        return (float)Math.min(1.0, 0.06 + 0.94 * k * k);
    }

    // ------------------------------------------------------------------ взрывы

    /** Звук из точки: дойдёт, когда положено. */
    static void hear(SoundEvent ev, Vec3 at, double t, Vec3 me, double reach, float loud, float pitch) {
        double d = at.distanceTo(me);
        if (d < reach) {
            LATER.add(new Later(t + d / SOUND, ev, at, vol(d, reach) * loud, pitch, 0.0));
        }
    }

    static SoundEvent gunSound(int type) {
        return type == 0 ? GUNS : type == 1 ? MG : FLAK;
    }

    /** Ракета ПВО прошла мимо цели и подорвалась сама. */
    private static void missed(ClientLevel level, Flight f, double t, Vec3 me) {
        Vec3 at = new Vec3(f.x1, f.y1, f.z1);
        hear(AIRBURST, at, t, me, 340.0, 0.6F, 1.2F);
        BLASTS.add(new Blast(at, 1.3, t, f.id, true, false));
        for (int i = 0; i < 14; i++) {
            level.addParticle(ParticleTypes.LARGE_SMOKE, true, true, at.x + RNG.nextGaussian(), at.y + RNG.nextGaussian(), at.z + RNG.nextGaussian(), 0.0, 0.0, 0.0);
        }
    }

    private static void airburst(Minecraft mc, ClientLevel level, Flight f, Vec3 at, Vec3 me) {
        double d = at.distanceTo(me);
        LATER.add(new Later(now(mc) + d / SOUND, AIRBURST, at, vol(d, 420.0), 0.95F + RNG.nextFloat() * 0.1F, d < 110.0 ? 1.4 * (1.0 - d / 110.0) : 0.0));
        BLASTS.add(new Blast(at, 2.0 + f.kind.crater * 0.22, now(mc), f.id, true, false));
        for (int i = 0; i < (MOBILE ? 26 : 50); i++) {
            Vec3 v = new Vec3(RNG.nextGaussian(), RNG.nextGaussian(), RNG.nextGaussian()).scale(0.16);
            level.addParticle(i % 3 == 0 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, true, true, at.x + v.x * 4.0, at.y + v.y * 4.0, at.z + v.z * 4.0, v.x, v.y, v.z);
        }

        if (d < 300.0) {
            Vec3 v = f.at(f.down).subtract(f.at(f.down - 1.0));
            for (int i = 0; i < (MOBILE ? 7 : 14); i++) {
                Junk j = new Junk();
                j.x = at.x;
                j.y = at.y;
                j.z = at.z;
                j.vx = v.x * 0.5 + RNG.nextGaussian() * 0.3;
                j.vy = v.y * 0.3 + RNG.nextDouble() * 0.35;
                j.vz = v.z * 0.5 + RNG.nextGaussian() * 0.3;
                JUNK.add(j);
            }
        }

        flash(level, d, 2);
    }

    private static void flash(ClientLevel level, double d, int ticks) {
        long day = Math.floorMod(level.getDayTime(), 24000L);
        if (d < 420.0 && day > 12800L && day < 23200L) {
            level.setSkyFlashTime(ticks);
        }
    }

    /** Удар пришёлся в воду? Воронку сервер мог уже вырыть, поэтому смотрим и по краям. */
    private static boolean wet(ClientLevel level, Flight f, double r) {
        int hit = 0;
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI / 4.0;
            double q = i == 8 ? 0.0 : r + 1.5;
            for (int y = 1; y >= -2; y--) {
                BlockState s = level.getBlockState(BlockPos.containing(f.x1 + Math.cos(a) * q, f.y1 + y, f.z1 + Math.sin(a) * q));
                if (!s.isAir()) {
                    hit += s.getFluidState().is(net.minecraft.tags.FluidTags.WATER) ? 1 : 0;
                    break;
                }
            }
        }

        return hit >= 6;
    }

    private static void boom(Minecraft mc, ClientLevel level, Flight f, Vec3 me) {
        Vec3 at = new Vec3(f.x1, f.y1 + 0.5, f.z1);
        double r = f.crater();
        double d = at.distanceTo(me);
        double t = now(mc) + d / SOUND;
        if (f.dud()) {
            // не взорвалось: глухой удар и пыль
            hear(NEAR, at, now(mc), me, 110.0, 0.5F, 1.75F);
            for (int i = 0; i < 24 && d < 200.0; i++) {
                double a = i * Math.PI / 12.0;
                level.addParticle(ParticleTypes.POOF, true, true, at.x, at.y + 0.4, at.z, Math.cos(a) * 0.25, 0.05, Math.sin(a) * 0.25);
            }

            return;
        }

        if (f.kind == Kind.CLUSTER) {
            cluster(level, f, at, d, me, now(mc));
            return;
        }

        double power = r / 5.0;
        double hit = d < 200.0 ? Math.min(4.4, power * 80.0 / Math.max(16.0, d)) * (under(mc) ? 0.6 : 1.0) : 0.0;
        around(mc, level, f, at, d, t, power);
        if (d < 110.0) {
            LATER.add(new Later(t, NEAR, at, vol(d, 190.0) * (f.kind == Kind.DEBRIS ? 0.55F : 1.0F), (float)(1.1 - power * 0.18), hit));
        }

        if (d > 60.0 && f.kind != Kind.DEBRIS) {
            LATER.add(new Later(t, FAR, at, vol(d, 760.0), (float)(1.12 - power * 0.18), d < 160.0 ? hit : 0.0));
        }

        // упало в воду: вместо огня — столб воды и брызги
        boolean water = wet(level, f, r);
        flash(level, d, water ? 1 : 3);
        BLASTS.add(new Blast(at, r, now(mc), f.id, false, water));
        if (d > 260.0) {
            return;
        }

        int n = MOBILE ? 1 : 2;
        if (water) {
            LATER.add(new Later(t, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, at, vol(d, 120.0), 0.6F, 0.0));
            for (int i = 0; i < 120 * n; i++) {
                double a = RNG.nextDouble() * Math.PI * 2.0;
                double q = RNG.nextDouble() * r * 1.5;
                level.addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, true, true, at.x + Math.cos(a) * q, at.y + 0.4, at.z + Math.sin(a) * q, Math.cos(a) * 0.18, 0.12 + RNG.nextDouble() * 0.35, Math.sin(a) * 0.18);
            }

            return;
        }

        // столб дыма и огня
        for (int i = 0; i < 26 * n; i++) {
            double a = RNG.nextDouble() * Math.PI * 2.0;
            double q = RNG.nextDouble() * r * 0.45;
            level.addParticle(
                i % 4 == 0 ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, at.x + Math.cos(a) * q, at.y + RNG.nextDouble() * r, at.z + Math.sin(a) * q, Math.cos(a) * 0.03,
                0.09 + RNG.nextDouble() * 0.16, Math.sin(a) * 0.03
            );
            level.addParticle(ParticleTypes.LAVA, true, true, at.x + Math.cos(a) * q, at.y + 0.5, at.z + Math.sin(a) * q, 0.0, 0.0, 0.0);
        }

        // комья земли и асфальта
        BlockPos under = BlockPos.containing(f.x1, f.y1 - 0.5, f.z1);
        BlockState s = level.getBlockState(under);
        for (int k = 1; k < 8 && s.isAir(); k++) {
            s = level.getBlockState(under.below(k));
        }

        if (s.isAir()) {
            s = Blocks.DIRT.defaultBlockState();
        }

        BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, s);
        for (int i = 0; i < 70 * n; i++) {
            double a = RNG.nextDouble() * Math.PI * 2.0;
            double v = 0.15 + RNG.nextDouble() * 0.55 * power;
            level.addParticle(dirt, true, true, at.x + Math.cos(a) * r * 0.4, at.y + 0.6, at.z + Math.sin(a) * r * 0.4, Math.cos(a) * v, 0.35 + RNG.nextDouble() * 0.9, Math.sin(a) * v);
        }

        // кольцо пыли по земле
        for (int i = 0; i < 28 * n; i++) {
            double a = i * Math.PI * 2.0 / (28 * n);
            level.addParticle(ParticleTypes.POOF, true, true, at.x + Math.cos(a) * r * 0.7, at.y + 0.4, at.z + Math.sin(a) * r * 0.7, Math.cos(a) * 0.42, 0.03, Math.sin(a) * 0.42);
        }
    }

    /** Всё, что слышно и видно после взрыва рядом: стекло, обвал, сигнализации машин, летящие осколки, звон в ушах. */
    private static void around(Minecraft mc, ClientLevel level, Flight f, Vec3 at, double d, double t, double power) {
        double glass = f.kind.glass * f.power;
        float deaf = under(mc) ? 0.35F : 1.0F;
        if (d < glass * 1.7) {
            LATER.add(new Later(t + 2.0, GLASS, at, vol(d, glass * 2.2) * deaf, 0.9F + RNG.nextFloat() * 0.25F, 0.0));
        }

        if (d < 110.0 && f.kind != Kind.DEBRIS) {
            LATER.add(new Later(t + 13.0, RUBBLE, at, vol(d, 130.0) * deaf, 0.85F + RNG.nextFloat() * 0.3F, 0.0));
        }

        if (d < 150.0 && f.kind.raid() && RNG.nextInt(3) > 0) {
            LATER.add(new Later(t + 26.0 + RNG.nextInt(20), ALARM, at, vol(d, 170.0) * 0.55F * deaf, 0.94F + RNG.nextFloat() * 0.12F, 0.0));
        }

        if (d < 14.0 + power * 9.0 && f.kind != Kind.DEBRIS && !under(mc)) {
            stun = Math.max(stun, 1.0 - d / (18.0 + power * 11.0));
            mc.getSoundManager().play(new SimpleSoundInstance(RING.location(), SoundSource.AMBIENT, (float)(0.3 * stun), 1.0F, RNG, false, 0, Attenuation.NONE, 0.0, 0.0, 0.0, true));
        }

        if (d < 220.0) {
            int n = (int)((MOBILE ? 7 : 14) * Math.min(1.6, power));
            for (int i = 0; i < n; i++) {
                double a = RNG.nextDouble() * Math.PI * 2.0;
                double v = 0.35 + RNG.nextDouble() * 0.75;
                Junk j = new Junk();
                j.x = at.x + Math.cos(a);
                j.y = at.y + 1.5;
                j.z = at.z + Math.sin(a);
                j.vx = Math.cos(a) * v;
                j.vy = 0.45 + RNG.nextDouble() * 0.7;
                j.vz = Math.sin(a) * v;
                JUNK.add(j);
            }
        }
    }

    /** Кассетная: раскрывается над крышами, и вниз сыплется дробь мелких взрывов. */
    private static void cluster(ClientLevel level, Flight f, Vec3 at, double d, Vec3 me, double now) {
        hear(AIRBURST, at.add(0.0, 26.0, 0.0), now, me, 420.0, 0.9F, 1.1F);
        BLASTS.add(new Blast(at.add(0.0, 26.0, 0.0), 1.8, now, f.id, true, false));
        for (int i = 0; i < 11; i++) {
            double a = i * 2.4 + RNG.nextDouble();
            double q = 15.0 * Math.sqrt(RNG.nextDouble());
            double x = at.x + Math.cos(a) * q;
            double z = at.z + Math.sin(a) * q;
            double y = Math.min(at.y + 12.0, Math.max(at.y - 12.0, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int)Math.floor(x), (int)Math.floor(z))));
            double when = now + 1.0 + RNG.nextInt(17);
            BLASTS.add(new Blast(new Vec3(x, y + 0.6, z), 1.9, when, f.id * 31 + i, false, false));
            LATER.add(new Later(when + d / SOUND, i % 3 == 0 ? NEAR : FLAK, new Vec3(x, y, z), vol(d, 210.0) * (i % 3 == 0 ? 0.6F : 0.9F), i % 3 == 0 ? 1.45F : 0.75F, d < 90.0 ? 1.0 * (1.0 - d / 110.0) : 0.0));
            if (d < 180.0) {
                Junk j = new Junk();
                j.x = x;
                j.y = y + 1.5;
                j.z = z;
                j.vx = Math.cos(a) * 0.5;
                j.vy = 0.5 + RNG.nextDouble() * 0.4;
                j.vz = Math.sin(a) * 0.5;
                JUNK.add(j);
            }
        }

        if (d < 80.0) {
            LATER.add(new Later(now + d / SOUND + 6.0, GLASS, at, vol(d, 100.0), 1.0F, 0.0));
        }

        flash(level, d, 3);
    }

    private static void junk(ClientLevel level) {
        JUNK.removeIf(j -> {
            j.vy -= 0.035;
            j.vx *= 0.985;
            j.vz *= 0.985;
            j.x += j.vx;
            j.y += j.vy;
            j.z += j.vz;
            level.addParticle(ParticleTypes.FLAME, true, true, j.x, j.y, j.z, 0.0, 0.01, 0.0);
            if (j.age % 2 == 0) {
                level.addParticle(ParticleTypes.LARGE_SMOKE, true, true, j.x, j.y, j.z, 0.0, 0.02, 0.0);
            }

            boolean land = !level.getBlockState(BlockPos.containing(j.x, j.y, j.z)).isAir();
            if (land && j.age > 4) {
                // осколок упал и дымится
                for (int i = 0; i < 3; i++) {
                    level.addParticle(i == 0 ? ParticleTypes.LAVA : ParticleTypes.SMOKE, j.x, j.y + 0.6, j.z, 0.0, 0.04, 0.0);
                }
            }

            return ++j.age > 140 || land;
        });
    }

    /** Толчок не от взрыва: уложили на землю, приложили о капот. */
    static void jolt(String power) {
        try {
            shake = Math.max(shake, Math.min(5.0, Double.parseDouble(power)));
        } catch (NumberFormatException e) {
            // не число — не трясём
        }
    }

    private static void shake(Minecraft mc) {
        if (shake > 0.05 || shakeX != 0.0F || shakeY != 0.0F) {
            float nx = shake > 0.05 ? (float)(RNG.nextGaussian() * shake) : 0.0F;
            float ny = shake > 0.05 ? (float)(RNG.nextGaussian() * shake) : 0.0F;
            mc.player.setXRot(Math.max(-90.0F, Math.min(90.0F, mc.player.getXRot() - shakeX + nx)));
            mc.player.setYRot(mc.player.getYRot() - shakeY + ny);
            shakeX = nx;
            shakeY = ny;
            shake *= 0.88;
        }
    }

    // ------------------------------------------------------------------ картинка

    private static void render(WorldRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension() != Level.OVERWORLD || FLYING.isEmpty() && GHOSTS.isEmpty() && BLASTS.isEmpty() && SkyGuns.idle()) {
            return;
        }

        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double t = MetroClock.at(partial, mc.level.getGameTime());
        Vec3 cam = ctx.worldState().cameraRenderState.pos;
        // дальше тумана не видно: далёкую цель рисуем ближе и меньше — на экране она на том же месте
        double far = Math.max(48.0, mc.options.getEffectiveRenderDistance() * 16.0 * 0.72);
        List<Fly> all = new ArrayList<>(FLYING.values());
        ctx.commandQueue().submitCustomGeometry(ctx.matrices(), RenderTypes.entityCutoutNoCull(MetroClient.TEX), (pose, vc) -> {
            MetroGeo.Brush b = new MetroGeo.Brush();
            b.pose = pose;
            b.vc = vc;
            for (Fly q : all) {
                Flight f = q.f;
                if (t < f.t0 || t >= end(f) || f.kind == Kind.BURST) {
                    continue;
                }

                Vec3 p = f.at(t).subtract(cam);
                double d = p.length();
                if (d > 700.0) {
                    continue;
                }

                double k = d > far ? far / d : 1.0;
                // чуть крупнее настоящего: на экране телефона иначе точка
                double size = k * (f.kind == Kind.SAM ? 1.3 : 1.45);
                SkyShapes s = new SkyShapes(b, p.scale(k), f.heading(t), size);
                b.light(LightTexture.pack(3, 15));
                s.body(f.kind, t);
                b.light(LightTexture.FULL_BRIGHT);
                s.flame(f.kind, t);
            }

            SkyGuns.solid(b, mc, cam, far, partial);
        });
        ctx.commandQueue().submitCustomGeometry(ctx.matrices(), RenderTypes.entityTranslucent(MetroClient.TEX), (pose, vc) -> {
            MetroGeo.Brush b = new MetroGeo.Brush();
            b.pose = pose;
            b.vc = vc;
            b.light(LightTexture.pack(4, 15));
            for (Fly q : all) {
                if (t >= q.f.t0 && t < end(q.f)) {
                    trail(b, q.f, t, 1.0, cam, far);
                }
            }

            for (Fly q : GHOSTS) {
                trail(b, q.f, end(q.f), Math.max(0.0, 1.0 - (t - q.ended) / 50.0), cam, far);
            }

            SkyGuns.beams(b, mc, t, cam, far);
            for (Blast q : BLASTS) {
                blast(b, q, t - q.t0, cam, far);
            }
        });
    }

    private static int mix(int a, int b, double k) {
        double q = Math.max(0.0, Math.min(1.0, k));
        int r = (int)((a >> 16 & 255) * (1.0 - q) + (b >> 16 & 255) * q);
        int g = (int)((a >> 8 & 255) * (1.0 - q) + (b >> 8 & 255) * q);
        int c = (int)((a & 255) * (1.0 - q) + (b & 255) * q);
        return r << 16 | g << 8 | c;
    }

    /** Клубы огня кубиками (по-майнкрафтовски): дальние рисуются первыми, чтобы прозрачность сложилась верно. */
    private static void blast(MetroGeo.Brush b, Blast q, double age, Vec3 cam, double far) {
        if (age < 0.0 || age > Blast.LIFE) {
            return;
        }

        // большой взрыв — это больше клубов, а не огромные кубы
        double big = Math.min(q.r, 5.6);
        int n = (int)((MOBILE ? 44 : 84) * Math.max(0.5, Math.min(1.8, q.r / 5.2)));
        double[][] puff = new double[n][];
        for (int i = 0; i < n; i++) {
            RandomSource rng = RandomSource.create(q.seed * 7919L + i * 104729L);
            double a = rng.nextDouble() * Math.PI * 2.0;
            double up = q.air ? rng.nextDouble() * 2.0 - 1.0 : Math.pow(rng.nextDouble(), 0.7);
            double flat = Math.sqrt(Math.max(0.0, 1.0 - up * up));
            double reach = q.r * (0.4 + rng.nextDouble() * 1.05);
            double born = rng.nextDouble() * 4.0;
            double life = 26.0 + rng.nextDouble() * (Blast.LIFE - 31.0);
            double u = (age - born) / life;
            if (u <= 0.0 || u >= 1.0) {
                continue;
            }

            // быстро вылетает и зависает, потом дым тянет вверх
            double out = reach * (1.0 - Math.pow(1.0 - Math.min(1.0, u * 2.2), 3.0));
            double rise = q.air ? -u * u * 1.5 : u * u * q.r * 1.1;
            Vec3 p = q.at.add(Math.cos(a) * flat * out, up * out * (q.air ? 1.0 : 1.25) + rise, Math.sin(a) * flat * out).subtract(cam);
            if (q.water) {
                // вода летит вверх столбом и падает обратно
                double w = 0.25 + rng.nextDouble() * 0.6;
                p = q.at.add(Math.cos(a) * flat * out * w, Math.max(0.0, up * q.r * 9.0 * u * (1.0 - u)), Math.sin(a) * flat * out * w).subtract(cam);
            }

            double size = big * (0.08 + Math.pow(rng.nextDouble(), 1.6) * 0.17) * (0.55 + Math.min(1.0, u * 4.0) * 0.6 + u * 0.5);
            puff[i] = new double[]{p.x, p.y, p.z, size, u, a};
        }

        java.util.Arrays.sort(puff, (x, y) -> x == null ? (y == null ? 0 : 1) : y == null ? -1 : Double.compare(y[0] * y[0] + y[1] * y[1] + y[2] * y[2], x[0] * x[0] + x[1] * x[1] + x[2] * x[2]));
        for (double[] p : puff) {
            if (p == null) {
                break;
            }

            double u = p[4];
            int rgb = u < 0.22 ? mix(0xFFFFF0, 0xFFD24A, u / 0.22) : u < 0.5 ? mix(0xFFD24A, 0xFF6A1C, (u - 0.22) / 0.28) : mix(0xFF6A1C, 0x3A3533, (u - 0.5) / 0.2);
            double alpha = u < 0.6 ? 0.95 : 0.95 * (1.0 - (u - 0.6) / 0.4);
            if (q.water) {
                rgb = mix(0xF4FAFF, 0x7FB4DE, u * 1.3);
                alpha = u < 0.55 ? 0.8 : 0.8 * (1.0 - (u - 0.55) / 0.45);
            }

            b.light(u < 0.62 && !q.water ? LightTexture.FULL_BRIGHT : LightTexture.pack(4, 15));
            Vec3 at = new Vec3(p[0], p[1], p[2]);
            double d = at.length();
            double k = d > far ? far / d : 1.0;
            cube(b, at.scale(k), p[3] * k, p[5] + u, rgb, (int)(alpha * 255.0));
        }
    }

    private static void cube(MetroGeo.Brush b, Vec3 c, double s, double turn, int rgb, int alpha) {
        double x = Math.cos(turn) * s;
        double z = Math.sin(turn) * s;
        double[][] q = new double[][]{{x, z}, {-z, x}, {-x, -z}, {z, -x}};
        for (int i = 0; i < 4; i++) {
            double[] m = q[i];
            double[] n = q[(i + 1) % 4];
            // только грани, повёрнутые к камере
            if ((m[0] + n[0]) * (c.x + (m[0] + n[0]) / 2.0) + (m[1] + n[1]) * (c.z + (m[1] + n[1]) / 2.0) < 0.0) {
                b.color(SkyShapes.shade(rgb, i % 2 == 0 ? 0.94 : 0.86)).alpha(alpha);
                b.quad(c.x + m[0], c.y - s, c.z + m[1], c.x + n[0], c.y - s, c.z + n[1], c.x + n[0], c.y + s, c.z + n[1], c.x + m[0], c.y + s, c.z + m[1]);
            }
        }

        double y = c.y + s < 0.0 ? s : c.y - s > 0.0 ? -s : 0.0;
        if (y != 0.0) {
            b.color(SkyShapes.shade(rgb, y > 0.0 ? 1.0 : 0.65)).alpha(alpha);
            b.quad(c.x + q[0][0], c.y + y, c.z + q[0][1], c.x + q[1][0], c.y + y, c.z + q[1][1], c.x + q[2][0], c.y + y, c.z + q[2][1], c.x + q[3][0], c.y + y, c.z + q[3][1]);
        }
    }

    static Vec3 shrink(Vec3 p, double far) {
        double d = p.length();
        return d > far ? p.scale(far / d) : p;
    }

    /** Дымный хвост: лента вдоль пройденного пути, лицом к камере. */
    private static void trail(MetroGeo.Brush b, Flight f, double t, double fade, Vec3 cam, double far) {
        int n;
        double step;
        double w0;
        switch (f.kind) {
            case BALLISTIC:
            case CLUSTER:
                n = 26;
                step = 1.6;
                w0 = 0.7;
                break;
            case DEBRIS:
                n = 16;
                step = 1.2;
                w0 = 0.3;
                break;
            case SAM:
                n = 22;
                step = 1.4;
                w0 = 0.35;
                break;
            case CRUISE:
                n = 12;
                step = 1.4;
                w0 = 0.22;
                break;
            case JET:
                n = 8;
                step = 1.5;
                w0 = 0.16;
                break;
            default:
                return;
        }

        if (MOBILE) {
            n = n * 2 / 3;
            step *= 1.5;
        }

        Vec3 prev = null;
        Vec3 pl = null;
        double pw = 0.0;
        for (int i = 0; i <= n; i++) {
            double q = t - i * step;
            if (q < f.t0) {
                break;
            }

            Vec3 real = f.at(q).subtract(cam);
            double d = real.length();
            double k = d > far ? far / d : 1.0;
            Vec3 p = real.scale(k);
            double w = (w0 + i * 0.09 * w0 * 2.2) * k;
            Vec3 dir = f.at(q + 0.5).subtract(f.at(q - 0.5));
            Vec3 side = dir.cross(real);
            side = side.lengthSqr() < 1.0E-9 ? new Vec3(0.0, 1.0, 0.0) : side.normalize();
            if (prev != null) {
                double a = fade * 0.62 * Math.pow(1.0 - (i - 0.5) / n, 1.2);
                b.color(i < 3 ? 0xFFE2B0 : 0xDADADA).alpha((int)(a * 255.0));
                b.quad(
                    prev.x - pl.x * pw, prev.y - pl.y * pw, prev.z - pl.z * pw, prev.x + pl.x * pw, prev.y + pl.y * pw, prev.z + pl.z * pw, p.x + side.x * w, p.y + side.y * w, p.z + side.z * w,
                    p.x - side.x * w, p.y - side.y * w, p.z - side.z * w
                );
            }

            prev = p;
            pl = side;
            pw = w;
        }
    }

    // ------------------------------------------------------------------ плашка

    private static void hud(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || mc.level.dimension() != Level.OVERWORLD) {
            return;
        }

        if (stun > 0.02) {
            // оглушило: мир на секунду тускнеет
            int a = (int)(150.0 * Math.pow(stun, 1.4));
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), a << 24 | 0x2A2622);
        }

        long time = mc.level.getGameTime();
        boolean over = !alert && time - clearAt < 100L && time >= clearAt;
        if (!alert && !over) {
            return;
        }

        Font font = mc.font;
        String head = alert ? "ВОЗДУШНАЯ ТРЕВОГА" : "ОТБОЙ ТРЕВОГИ";
        String line = alert ? text : "Можно выходить из укрытия";
        double left = until > 0L ? (until - time) / 20.0 : -1.0;
        String eta = !alert ? "" : left > 0.0 ? "ближайшая цель через " + (int)Math.ceil(left) + " с" : "оставайтесь в укрытии";
        float small = 0.75F;
        int w = Math.max(font.width(head) + 26, Math.max((int)(font.width(line) * small), (int)(font.width(eta) * small)) + 12);
        // правый угол — для уведомлений телефона (они шириной 230): плашка подвигается и сужается, чтобы они её не закрывали
        w = Math.min(w, Math.max(font.width(head) + 12, g.guiWidth() - 238));
        int cut = alert && font.width(line) * small > w - 12 ? line.indexOf(" · ") : -1;
        String where = cut > 0 ? line.substring(cut + 3) : null;
        if (cut > 0) {
            line = line.substring(0, cut);
        }

        int more = where == null ? 0 : 9;
        int h = (alert ? 33 : 24) + more;
        int x = Math.max(4, Math.min((g.guiWidth() - w) / 2, g.guiWidth() - 234 - w));
        int y = 4;
        double pulse = 0.5 + 0.5 * Math.sin((time + dt.getGameTimeDeltaPartialTick(false)) * 0.28);
        int bg = alert ? 0xD0000000 | (int)(110 + 70 * pulse) << 16 | 0x0A0A : 0xD0105A28;
        g.fill(x, y, x + w, y + h, bg);
        g.fill(x, y, x + 2, y + h, alert ? 0xFFFF4B3E : 0xFF52D273);
        g.fill(x + w - 2, y, x + w, y + h, alert ? 0xFFFF4B3E : 0xFF52D273);
        g.drawString(font, head, x + (w - font.width(head)) / 2, y + 4, 0xFFFFFFFF, true);
        fit(g, font, line, x + 6, y + 14, w - 12, small, 0xFFFFE9E0);
        if (where != null) {
            fit(g, font, where, x + 6, y + 23, w - 12, small, 0xFFFFE9E0);
        }

        if (alert) {
            fit(g, font, eta, x + 6, y + 23 + more, w - 12, small, left > 0.0 && left < 8.0 ? 0xFFFFD84A : 0xFFFFFFFF);
        }
    }

    private static void fit(GuiGraphics g, Font font, String s, int x, int y, int w, float scale, int color) {
        float k = Math.min(scale, (float)w / Math.max(1, font.width(s)));
        g.pose().pushMatrix();
        g.pose().translate(x + (w - font.width(s) * k) / 2.0F, y);
        g.pose().scale(k, k);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ звук

    /** Непрерывный голос цели: сам ведёт громкость и высоту; место задаёт место на небе. */
    private static final class Voice extends AbstractTickableSoundInstance {
        private float wantVol;
        private float wantPitch = 1.0F;
        private boolean ending;

        Voice(SoundEvent ev, Vec3 at) {
            super(ev, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.0F;
            this.attenuation = at == null ? Attenuation.NONE : Attenuation.LINEAR;
            this.relative = at == null;
            if (at != null) {
                this.x = at.x;
                this.y = at.y;
                this.z = at.z;
            }
        }

        /** Направление настоящее, а расстояние — условное (громкость считаем сами). */
        void place(Vec3 me, Vec3 at) {
            Vec3 v = at.subtract(me);
            double d = v.length();
            Vec3 p = d > 4.0 ? me.add(v.scale(4.0 / d)) : at;
            this.x = p.x;
            this.y = p.y;
            this.z = p.z;
        }

        void target(double vol, double pitch) {
            this.wantVol = (float)Math.max(0.0, Math.min(1.0, vol));
            this.wantPitch = (float)Math.max(0.5, Math.min(2.0, pitch));
        }

        float want() {
            return this.wantVol;
        }

        void end() {
            this.ending = true;
            this.wantVol = 0.0F;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            this.volume = this.volume + (this.wantVol - this.volume) * (this.ending ? 0.5F : 0.3F);
            this.pitch = this.pitch + (this.wantPitch - this.pitch) * 0.3F;
            if (this.ending && this.volume < 0.02F) {
                this.stop();
            }
        }
    }

    /** Автотест: насколько громко сейчас свистит (0–100). */
    public static int debugWhistle() {
        double v = 0.0;
        for (Fly q : FLYING.values()) {
            v = Math.max(v, q.whistle == null ? 0.0 : q.whistle.want());
        }

        return (int)Math.round(v * 100.0);
    }

    /** Автотест: сколько трассеров в воздухе. */
    public static int debugGuns() {
        return SkyGuns.debugShells();
    }

    static Map<String, Integer> debug() {
        Map<String, Integer> m = new HashMap<>();
        m.put("летит", FLYING.size());
        m.put("следы", GHOSTS.size());
        m.put("звуки", LATER.size());
        return m;
    }
}
