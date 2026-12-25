package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.metro.MetroClock;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.rail.RailCarEntity;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoute;
import com.mavmavcat.domkredit.rail.RailRun;
import com.mavmavcat.domkredit.rail.RailStandEntity;
import java.util.HashMap;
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
final class RailSounds {
    private static final RandomSource RANDOM = RandomSource.create();
    static final SoundEvent SND_HORN = SoundEvent.createVariableRangeEvent(DomKredit.id("rail.horn"));
    private static final double JOINT = 25.0;
    private static final double AXLE = 1.0;
    private static RailSounds.Loop ride;
    private static RailSounds.Loop roar;
    private static RailSounds.Loop motor;
    private static long rideKey = Long.MIN_VALUE;
    private static double prevHead = Double.NaN;
    private static final Map<Long, double[]> PREV = new HashMap<>();

    private RailSounds() {
    }

    private static double[] riding(Minecraft mc) {
        if (mc.player == null) {
            return null;
        } else if (mc.player.getVehicle() instanceof RailCarEntity c) {
            return new double[]{c.track(), c.train(), c.car(), c.seatOf(mc.player)[0]};
        } else {
            return mc.player.getVehicle() instanceof RailStandEntity s ? new double[]{s.track(), s.train(), s.car(), s.along()} : null;
        }
    }

    static void tick(Minecraft mc) {
        RailLine l = RailClient.line;
        if (mc.player != null && mc.level != null && l != null) {
            double t = MetroClock.now(mc.level.getGameTime());
            double[] ride0 = riding(mc);
            long key = ride0 == null ? Long.MIN_VALUE : RailLine.key((int)ride0[0], (int)ride0[1]);
            if (key != rideKey) {
                stopLayers();
                rideKey = key;
                prevHead = Double.NaN;
            }

            Vec3 me = mc.player.position();

            for (RailRun r : l.runs.values()) {
                if (!r.cancelled && !(t < r.appear()) && !(t > r.end())) {
                    long k = RailLine.key(r.dir, r.id);
                    RailRun.Seg seg = r.seg(t);
                    double since = seg == null ? 0.0 : (t - seg.t0()) / 20.0;
                    double[] s = new double[]{r.stop(t), since, r.until(t), r.v(t), r.halted ? 1.0 : 0.0, r.d(t)};
                    double[] p = PREV.put(k, s);
                    if (k == rideKey) {
                        inside(mc, l, r, ride0, s, p, t);
                    }

                    outside(mc, l, r, s, p, me, k == rideKey);
                }
            }

            if (PREV.size() > 64) {
                PREV.clear();
            }
        } else {
            stopAll();
        }
    }

    private static void inside(Minecraft mc, RailLine l, RailRun r, double[] ride0, double[] s, double[] p, double t) {
        double v = s[3];
        double dv = v - r.v(t - 4.0);
        boolean traction = dv > 0.05;
        boolean braking = dv < -0.05;
        if (ride == null || ride.isStopped()) {
            ride = loop(MetroClient.SND_RIDE);
            roar = loop(MetroClient.SND_ROAR);
            motor = loop(MetroClient.SND_MOTOR_LO);
        }

        double x = Math.min(1.1, v / 31.0);
        double sAxis = r.dir == 0 ? s[5] : l.route.length - s[5];
        boolean tunnel = sAxis > l.route.tunnelFrom && sAxis < l.route.tunnelTo;
        ride.target(0.7 * smooth(v / 6.0) * (0.5 + 0.5 * x), 0.55 + 0.45 * x);
        roar.target((tunnel ? 0.55 : 0.32) * Math.pow(Math.min(1.0, v / 28.0), 1.4), 0.75 + 0.35 * x);
        double g = v < 0.3 ? 0.0 : (traction ? 0.55 : (braking ? 0.45 : 0.12));
        motor.target(g, (55.0 + 8.5 * v) / 200.0);
        clacks(mc, ride0, s[5], v);
        if (p != null) {
            RailRoute.Stop[] stops = l.route.stops(r.dir);
            int st = (int)s[0];
            if (st >= 0) {
                boolean same = (int)p[0] == st;
                double ps = same ? p[1] : -1.0;
                if (st > 0 && crossedUp(ps, s[1], 0.3)) {
                    String name = slug(stops[st].name());
                    if (st == stops.length - 1) {
                        announce(mc, name, "terminal", "things");
                    } else if (stops[st].kind() == 2) {
                        announce(mc, "generic", "border", null);
                    } else {
                        announce(mc, name, "arrive", null);
                    }
                }

                if (crossedUp(ps, s[1], 0.6) && st > 0) {
                    oneShot(mc, MetroClient.SND_HISS, 0.5F, 1.0F, null);
                }

                if (crossedUp(ps, s[1], 1.5) && r.doors(t + 30.0) > 0.0) {
                    oneShot(mc, MetroClient.SND_DOOR_OPEN, 0.7F, 0.9F, null);
                }

                double closeAt = 4.7;
                if (same && s[2] < Double.MAX_VALUE && p[2] < Double.MAX_VALUE) {
                    if (st == 0 && crossedDown(p[2], s[2], closeAt + 14.0)) {
                        announce(mc, slug(stops[0].name()), "welcome", null);
                    }

                    if (crossedDown(p[2], s[2], closeAt + 4.3) && st < stops.length - 1) {
                        int nx = st + 1;

                        while (r.express && nx < stops.length - 1 && stops[nx].kind() == 1) {
                            nx++;
                        }

                        announce(mc, slug(stops[nx].name()), "close", "generic");
                    }

                    if (crossedDown(p[2], s[2], closeAt)) {
                        oneShot(mc, MetroClient.SND_DOOR_CLOSE, 0.75F, 0.9F, null);
                    }
                }
            }

            if (s[4] > 0.0 && p[4] == 0.0) {
                announce(mc, "generic", "delay", null);
            } else if (s[4] == 0.0 && p[4] > 0.0) {
                announce(mc, "generic", "resume", null);
            }
        }
    }

    private static void clacks(Minecraft mc, double[] ride0, double head, double v) {
        double before = prevHead;
        prevHead = head;
        if (!Double.isNaN(before) && !(head - before <= 1.0E-4) && !(head - before > 30.0)) {
            int car = (int)ride0[2];
            RailLine l = RailClient.line;
            double me = RailLine.carCenter(head, car) + ride0[3];
            float gain = (float)(0.35 + 0.65 * Math.min(1.0, v / 22.0));

            for (int c = Math.max(0, car - 1); c <= Math.min(l.cars - 1, car + 1); c++) {
                double center = RailLine.carCenter(head, c);

                for (int b : new int[]{1, -1}) {
                    double bogie = center + b * 5.6;
                    int hits = 0;

                    for (int a : new int[]{1, -1}) {
                        double s1 = bogie + a * 1.0;
                        double s0 = s1 - (head - before);
                        if (Math.floor(s1 / 25.0) > Math.floor(s0 / 25.0)) {
                            hits++;
                        }
                    }

                    if (hits != 0) {
                        float vol = (float)(0.85 * Math.exp(-Math.abs(bogie - me) / 8.0)) * gain;
                        if (vol > 0.03) {
                            oneShot(
                                mc,
                                hits > 1 ? MetroClient.SND_CLACK_DOUBLE : MetroClient.SND_CLACK,
                                vol,
                                (float)(0.82 + 0.15 * Math.min(1.0, v / 30.0) + RANDOM.nextFloat() * 0.08),
                                null
                            );
                        }
                    }
                }
            }
        }
    }

    private static void outside(Minecraft mc, RailLine l, RailRun r, double[] s, double[] p, Vec3 me, boolean own) {
        if (p != null) {
            MetroLine.Pose head = l.poseAt(r.dir, RailLine.carCenter(s[5], 0) + 6.0);
            Vec3 at = new Vec3(head.x(), head.y() + 3.0, head.z());
            double dist = me.distanceTo(at);
            boolean start = p[3] < 0.5 && s[3] >= 0.5;
            double sAxis = r.dir == 0 ? s[5] : l.route.length - s[5];
            double pAxis = r.dir == 0 ? p[5] : l.route.length - p[5];
            double portal = r.dir == 0 ? l.route.tunnelFrom - 160 : l.route.tunnelTo + 160;
            boolean tunnel = r.dir == 0 ? pAxis < portal && sAxis >= portal : pAxis > portal && sAxis <= portal;
            if ((start || tunnel) && dist < 220.0) {
                oneShot(mc, SND_HORN, own ? 0.45F : 2.5F, 1.0F, own ? null : at);
            }

            if (!own && !(dist > 48.0)) {
                int st = (int)s[0];
                if (st >= 0) {
                    boolean same = (int)p[0] == st;
                    double ps = same ? p[1] : -1.0;
                    if (crossedUp(ps, s[1], 1.5) && r.doors(MetroClock.now(mc.level.getGameTime()) + 30.0) > 0.0) {
                        oneShot(mc, MetroClient.SND_DOOR_OPEN, 1.0F, 0.9F, at);
                    }

                    if (same && s[2] < Double.MAX_VALUE && p[2] < Double.MAX_VALUE && crossedDown(p[2], s[2], 4.7)) {
                        oneShot(mc, MetroClient.SND_DOOR_CLOSE, 1.0F, 0.9F, at);
                    }
                }
            }
        }
    }

    private static void announce(Minecraft mc, String slug, String what, String fallback) {
        for (String name : fallback == null ? new String[]{slug} : new String[]{slug, fallback}) {
            Identifier id = DomKredit.id("rail.voice." + name + "." + what);
            if (mc.getSoundManager().getSoundEvent(id) != null) {
                mc.getSoundManager().play(new SimpleSoundInstance(id, SoundSource.VOICE, 1.0F, 1.0F, RANDOM, false, 0, Attenuation.NONE, 0.0, 0.0, 0.0, true));
                return;
            }
        }
    }

    static String slug(String name) {
        return MetroSounds.slug(name);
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

    private static void oneShot(Minecraft mc, SoundEvent ev, float vol, float pitch, Vec3 at) {
        mc.getSoundManager()
            .play(
                at == null
                    ? new SimpleSoundInstance(ev.location(), SoundSource.AMBIENT, vol, pitch, RANDOM, false, 0, Attenuation.NONE, 0.0, 0.0, 0.0, true)
                    : new SimpleSoundInstance(ev.location(), SoundSource.AMBIENT, vol, pitch, RANDOM, false, 0, Attenuation.LINEAR, at.x, at.y, at.z, false)
            );
    }

    private static RailSounds.Loop loop(SoundEvent ev) {
        RailSounds.Loop lp = new RailSounds.Loop(ev);
        Minecraft.getInstance().getSoundManager().play(lp);
        return lp;
    }

    private static void stopLayers() {
        for (RailSounds.Loop lp : new RailSounds.Loop[]{ride, roar, motor}) {
            if (lp != null) {
                lp.end();
            }
        }

        motor = null;
        roar = null;
        ride = null;
    }

    static void stopAll() {
        stopLayers();
        rideKey = Long.MIN_VALUE;
        prevHead = Double.NaN;
        PREV.clear();
    }

    @Environment(EnvType.CLIENT)
    private static final class Loop extends AbstractTickableSoundInstance {
        private float wantVol;
        private float wantPitch = 1.0F;
        private boolean ending;

        Loop(SoundEvent ev) {
            super(ev, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.volume = 0.0F;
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
            this.volume = this.volume + (this.wantVol - this.volume) * (this.wantVol > this.volume ? 0.3F : 0.15F);
            this.pitch = this.pitch + (this.wantPitch - this.pitch) * 0.3F;
            if (this.ending && this.volume < 0.01F) {
                this.stop();
            }
        }
    }
}
