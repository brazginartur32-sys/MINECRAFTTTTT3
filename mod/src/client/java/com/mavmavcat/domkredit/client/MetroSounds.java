package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.metro.MetroCarEntity;
import com.mavmavcat.domkredit.metro.MetroClock;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroStandEntity;
import com.mavmavcat.domkredit.rail.RailCarEntity;
import com.mavmavcat.domkredit.rail.RailStandEntity;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
public final class MetroSounds {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final double JOINT = 25.0;
    private static final double AXLE = 0.95;
    private static MetroSounds.Loop ride;
    private static MetroSounds.Loop roar;
    private static MetroSounds.Loop motorLo;
    private static MetroSounds.Loop motorHi;
    private static MetroSounds.Loop bpsn;
    private static int rideKey = -1;
    private static double prevHead = Double.NaN;
    private static final Map<Integer, MetroLine.State> PREV = new HashMap<>();
    private static final Map<Integer, MetroSounds.Passing> PASSING = new HashMap<>();
    private static double pendingPolite = -1.0;

    private MetroSounds() {
    }

    static MetroSounds.Ride riding(Minecraft mc) {
        if (mc.player == null) {
            return null;
        }

        if (!(mc.player.getVehicle() instanceof RailCarEntity) && !(mc.player.getVehicle() instanceof RailStandEntity)) {
            if (mc.player.getVehicle() instanceof MetroCarEntity c) {
                return new MetroSounds.Ride(c.track(), c.train(), c.car(), c.seatOf(mc.player)[0]);
            } else {
                return mc.player.getVehicle() instanceof MetroStandEntity s ? new MetroSounds.Ride(s.track(), s.train(), s.car(), s.along()) : null;
            }
        } else {
            return null;
        }
    }

    static void tick(Minecraft mc) {
        MetroLine l = MetroClient.line;
        if (mc.player != null && mc.level != null && l != null) {
            double t = MetroClock.metroNow(mc.level.getGameTime());
            MetroSounds.Ride r = riding(mc);
            if (r != null && (r.track() > 1 || r.train() >= l.tracks[r.track()].trains)) {
                r = null;
            }

            if (r == null || r.key() != rideKey) {
                stopLayers();
                rideKey = r == null ? -1 : r.key();
                prevHead = Double.NaN;
            }

            Vec3 me = mc.player.position();

            for (int d = 0; d < 2; d++) {
                for (int j = 0; j < l.tracks[d].trains; j++) {
                    int key = d * 1000 + j;
                    MetroLine.State s = l.state(d, j, t);
                    MetroLine.State p = PREV.put(key, s);
                    boolean own = r != null && key == r.key();
                    if (own) {
                        inside(mc, l, r, s, p, t);
                        PASSING.remove(key);
                    } else {
                        outside(mc, l, d, j, key, s, p, me);
                    }
                }
            }

            PASSING.values().removeIf(AbstractTickableSoundInstance::isStopped);
        } else {
            stopAll();
        }
    }

    private static void inside(Minecraft mc, MetroLine l, MetroSounds.Ride r, MetroLine.State s, MetroLine.State p, double t) {
        double v = s.speed();
        double dv = v - l.state(r.track(), r.train(), t - 4.0).speed();
        boolean traction = dv > 0.06;
        boolean braking = dv < -0.06;
        if (ride == null || ride.isStopped()) {
            ride = loop(MetroClient.SND_RIDE, SoundSource.AMBIENT);
            roar = loop(MetroClient.SND_ROAR, SoundSource.AMBIENT);
            motorLo = loop(MetroClient.SND_MOTOR_LO, SoundSource.AMBIENT);
            motorHi = loop(MetroClient.SND_MOTOR_HI, SoundSource.AMBIENT);
            bpsn = loop(MetroClient.SND_BPSN, SoundSource.AMBIENT);
        }

        double x = Math.min(1.2, v / 40.0);
        ride.target(0.8 * smooth(v / 8.0) * (0.55 + 0.45 * Math.min(1.0, v / 35.0)), 0.62 + 0.5 * x);
        roar.target(0.42 * Math.pow(Math.min(1.0, v / 45.0), 1.5), 0.7 + 0.45 * x);
        double f = 95.0 + 17.0 * v;
        double hi = Math.max(0.0, Math.min(1.0, (f - 300.0) / 130.0));
        double g = v < 0.3 ? 0.0 : (traction ? 1.0 : (braking ? 0.8 : 0.28));
        motorLo.target(0.5 * g * (1.0 - hi), f / 200.0);
        motorHi.target(0.42 * g * hi, f / 520.0);
        bpsn.target(0.1 + 0.14 * (1.0 - Math.min(1.0, v / 10.0)), 1.0);
        clacks(mc, l, r, s.head(), v);
        boolean voiceM = r.track() == 0;
        if (p != null) {
            int st = s.station();
            if (st >= 0) {
                boolean same = p.station() == st;
                if (crossedUp(same ? p.since() : -1.0, s.since(), 0.15)) {
                    announce(mc, voiceM, slug(l.stations[st].name), "arrive", null);
                }

                if (crossedUp(same ? p.since() : -1.0, s.since(), 0.5)) {
                    oneShot(mc, MetroClient.SND_HISS, SoundSource.AMBIENT, 0.55F, 0.95F + RANDOM.nextFloat() * 0.1F, null);
                }

                if (crossedUp(same ? p.since() : -1.0, s.since(), 1.5)) {
                    oneShot(mc, MetroClient.SND_DOOR_OPEN, SoundSource.AMBIENT, 0.7F, 1.0F, null);
                }

                if (Math.floorMod(st, 3) == 1 && crossedUp(same ? p.since() : -1.0, s.since(), 2.6)) {
                    announce(mc, voiceM, "generic", "things", null);
                }

                double closeAt = 4.7;
                if (same && crossedDown(p.until(), s.until(), closeAt + 4.3)) {
                    int next = l.nextStation(r.track(), st);
                    announce(mc, voiceM, slug(l.stations[next].name), "close", "generic");
                }

                if (same && crossedDown(p.until(), s.until(), closeAt)) {
                    oneShot(mc, MetroClient.SND_DOOR_CLOSE, SoundSource.AMBIENT, 0.75F, 1.0F, null);
                }
            } else {
                if (braking && p.speed() >= 4.5 && v < 4.5 && v > 0.8) {
                    oneShot(mc, MetroClient.SND_SQUEAL, SoundSource.AMBIENT, 0.35F, 0.95F + RANDOM.nextFloat() * 0.1F, null);
                }

                if (p.station() >= 0 && Math.floorMod(p.station(), 3) == 2) {
                    pendingPolite = t + 280.0;
                }

                if (pendingPolite > 0.0 && t >= pendingPolite) {
                    pendingPolite = -1.0;
                    announce(mc, voiceM, "generic", "polite", null);
                }
            }
        }
    }

    private static void clacks(Minecraft mc, MetroLine l, MetroSounds.Ride r, double head, double v) {
        double before = prevHead;
        prevHead = head;
        if (!Double.isNaN(before) && !(head - before <= 1.0E-4) && !(head - before > 20.0)) {
            double me = MetroLine.carCenter(head, r.car()) + r.along();
            float speedGain = (float)(0.35 + 0.65 * Math.min(1.0, v / 25.0));

            for (int c = Math.max(0, r.car() - 1); c <= Math.min(4, r.car() + 1); c++) {
                double center = MetroLine.carCenter(head, c);

                for (int b : new int[]{1, -1}) {
                    double bogie = center + b * 4.3;
                    int hits = 0;

                    for (int a : new int[]{1, -1}) {
                        double s1 = bogie + a * 0.95;
                        double s0 = s1 - (head - before);
                        if (Math.floor(s1 / 25.0) > Math.floor(s0 / 25.0)) {
                            hits++;
                        }
                    }

                    if (hits != 0) {
                        double dist = Math.abs(bogie - me);
                        float vol = (float)(0.9 * Math.exp(-dist / 7.0)) * speedGain;
                        if (!(vol < 0.03)) {
                            float pitch = (float)(0.88 + 0.2 * Math.min(1.0, v / 40.0) + RANDOM.nextFloat() * 0.08);
                            oneShot(mc, hits > 1 ? MetroClient.SND_CLACK_DOUBLE : MetroClient.SND_CLACK, SoundSource.AMBIENT, vol, pitch, null);
                        }
                    }
                }
            }
        }
    }

    private static void announce(Minecraft mc, boolean male, String slug, String what, String fallback) {
        String[] voices = male ? new String[]{"m", "f"} : new String[]{"f", "m"};

        for (String name : fallback == null ? new String[]{slug} : new String[]{slug, fallback}) {
            for (String v : voices) {
                Identifier id = DomKredit.id("metro.voice." + v + "." + name + "." + what);
                if (mc.getSoundManager().getSoundEvent(id) != null) {
                    mc.getSoundManager()
                        .play(new SimpleSoundInstance(id, SoundSource.VOICE, 1.0F, 1.0F, RANDOM, false, 0, Attenuation.NONE, 0.0, 0.0, 0.0, true));
                    return;
                }
            }
        }
    }

    private static void outside(Minecraft mc, MetroLine l, int track, int train, int key, MetroLine.State s, MetroLine.State p, Vec3 me) {
        Vec3 near = null;
        double best = Double.MAX_VALUE;

        for (int c = 0; c < 5; c++) {
            MetroLine.Pose q = l.poseAt(track, MetroLine.carCenter(s.head(), c));
            double d = me.distanceToSqr(q.x(), q.y() + 1.5, q.z());
            if (d < best) {
                best = d;
                near = new Vec3(q.x(), q.y() + 1.5, q.z());
            }
        }

        if (best > 5184.0) {
            MetroSounds.Passing ps = PASSING.remove(key);
            if (ps != null) {
                ps.end();
            }
        } else {
            MetroSounds.Passing ps = PASSING.get(key);
            if (ps == null || ps.isStopped()) {
                ps = new MetroSounds.Passing(track, train);
                PASSING.put(key, ps);
                mc.getSoundManager().play(ps);
            }

            if (p != null && !(best > 1600.0)) {
                int st = s.station();
                if (st >= 0) {
                    boolean same = p.station() == st;
                    if (crossedUp(same ? p.since() : -1.0, s.since(), 0.5)) {
                        oneShot(mc, MetroClient.SND_HISS, SoundSource.AMBIENT, 0.8F, 1.0F, near);
                    }

                    if (crossedUp(same ? p.since() : -1.0, s.since(), 1.5)) {
                        oneShot(mc, MetroClient.SND_DOOR_OPEN, SoundSource.AMBIENT, 1.0F, 1.0F, near);
                    }

                    if (same && crossedDown(p.until(), s.until(), 4.7)) {
                        oneShot(mc, MetroClient.SND_DOOR_CLOSE, SoundSource.AMBIENT, 1.0F, 1.0F, near);
                    }
                } else if (p.speed() >= 4.5 && s.speed() < 4.5 && s.speed() < p.speed() && s.speed() > 0.8) {
                    oneShot(mc, MetroClient.SND_SQUEAL, SoundSource.AMBIENT, 1.2F, 1.0F, near);
                }
            }
        }
    }

    private static boolean crossedUp(double before, double now, double at) {
        return before < at && now >= at;
    }

    private static boolean crossedDown(double before, double now, double at) {
        return before > at && now <= at;
    }

    private static double smooth(double x) {
        x = Math.max(0.0, Math.min(1.0, x));
        return x * x * (3.0 - 2.0 * x);
    }

    private static void oneShot(Minecraft mc, SoundEvent ev, SoundSource src, float vol, float pitch, Vec3 at) {
        SimpleSoundInstance s = at == null
            ? new SimpleSoundInstance(ev.location(), src, vol, pitch, RANDOM, false, 0, Attenuation.NONE, 0.0, 0.0, 0.0, true)
            : new SimpleSoundInstance(ev.location(), src, vol, pitch, RANDOM, false, 0, Attenuation.LINEAR, at.x, at.y, at.z, false);
        mc.getSoundManager().play(s);
    }

    private static MetroSounds.Loop loop(SoundEvent ev, SoundSource src) {
        MetroSounds.Loop lp = new MetroSounds.Loop(ev, src);
        Minecraft.getInstance().getSoundManager().play(lp);
        return lp;
    }

    private static void stopLayers() {
        for (MetroSounds.Loop lp : new MetroSounds.Loop[]{ride, roar, motorLo, motorHi, bpsn}) {
            if (lp != null) {
                lp.end();
            }
        }

        bpsn = null;
        motorHi = null;
        motorLo = null;
        roar = null;
        ride = null;
        pendingPolite = -1.0;
    }

    static void stopAll() {
        stopLayers();
        rideKey = -1;
        prevHead = Double.NaN;
        PREV.clear();
        Iterator<MetroSounds.Passing> it = PASSING.values().iterator();

        while (it.hasNext()) {
            it.next().end();
            it.remove();
        }
    }

    public static String slug(String name) {
        String n = name.trim().replaceAll("\\s+\\d+$", "").toLowerCase(Locale.ROOT);
        String from = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя";
        String[] to = new String[]{
            "a",
            "b",
            "v",
            "g",
            "d",
            "e",
            "e",
            "zh",
            "z",
            "i",
            "y",
            "k",
            "l",
            "m",
            "n",
            "o",
            "p",
            "r",
            "s",
            "t",
            "u",
            "f",
            "h",
            "c",
            "ch",
            "sh",
            "sch",
            "",
            "y",
            "",
            "e",
            "yu",
            "ya"
        };
        StringBuilder sb = new StringBuilder();

        for (char ch : n.toCharArray()) {
            int i = from.indexOf(ch);
            if (i >= 0) {
                sb.append(to[i]);
            } else if ((ch < 'a' || ch > 'z') && (ch < '0' || ch > '9')) {
                sb.append('_');
            } else {
                sb.append(ch);
            }
        }

        return sb.toString().replaceAll("_+", "_").replaceAll("^_|_$", "");
    }

    @Environment(EnvType.CLIENT)
    private static final class Loop extends AbstractTickableSoundInstance {
        private float wantVol;
        private float wantPitch = 1.0F;
        private boolean ending;

        Loop(SoundEvent ev, SoundSource src) {
            super(ev, src, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.volume = 0.0F;
            this.pitch = 1.0F;
        }

        void target(double vol, double pitch) {
            this.wantVol = (float)Math.max(0.0, Math.min(1.0, vol));
            this.wantPitch = (float)Math.max(0.5, Math.min(2.0, pitch));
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
            float k = this.wantVol > this.volume ? 0.35F : 0.18F;
            this.volume = this.volume + (this.wantVol - this.volume) * k;
            this.pitch = this.pitch + (this.wantPitch - this.pitch) * 0.3F;
            if (this.ending && this.volume < 0.01F) {
                this.stop();
            }
        }
    }

    @Environment(EnvType.CLIENT)
    private static final class Passing extends AbstractTickableSoundInstance {
        final int track;
        final int train;
        private boolean ending;

        Passing(int track, int train) {
            super(MetroClient.SND_RIDE, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.track = track;
            this.train = train;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.0F;
            this.attenuation = Attenuation.LINEAR;
            this.place();
        }

        void end() {
            this.ending = true;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        private double place() {
            MetroLine l = MetroClient.line;
            Minecraft mc = Minecraft.getInstance();
            if (l != null && mc.level != null && this.track <= 1 && this.train < l.tracks[this.track].trains) {
                MetroLine.State s = l.state(this.track, this.train, MetroClock.metroNow(mc.level.getGameTime()));
                MetroLine.Pose q = l.poseAt(this.track, MetroLine.carCenter(s.head(), 2));
                this.x = q.x();
                this.y = q.y() + 1.5;
                this.z = q.z();
                return s.speed();
            } else {
                return 0.0;
            }
        }

        @Override
        public void tick() {
            double v = this.place();
            float want = this.ending ? 0.0F : (float)Math.min(1.0, 0.15 + v / 30.0);
            if (v < 0.5) {
                want = this.ending ? 0.0F : 0.05F;
            }

            this.volume = this.volume + (want - this.volume) * 0.25F;
            this.pitch = (float)Math.max(0.5, Math.min(2.0, 0.62 + 0.5 * Math.min(1.2, v / 40.0)));
            if (this.ending && this.volume < 0.01F) {
                this.stop();
            }
        }
    }

    @Environment(EnvType.CLIENT)
    record Ride(int track, int train, int car, double along) {
        int key() {
            return this.track * 1000 + this.train;
        }
    }
}
