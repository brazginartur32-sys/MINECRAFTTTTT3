package com.mavmavcat.domkredit.rail;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class RailNet extends SavedData {
    public static final Codec<RailNet> CODEC = CompoundTag.CODEC.xmap(RailNet::fromTag, RailNet::toTag);
    public static final SavedDataType<RailNet> TYPE = new SavedDataType<>("domkredit_rail", RailNet::new, CODEC, null);
    public boolean planned;
    public String failure = "";
    public byte[] route = new byte[0];
    public int version;
    public int built = 0;
    public final LongOpenHashSet done = new LongOpenHashSet();
    public final LongOpenHashSet loading = new LongOpenHashSet();
    public final LongOpenHashSet cross = new LongOpenHashSet();
    public int city;
    /** Город построен версией, которая осушала море у берега: окраине возвращаем воду по рельефу мира. */
    public boolean dried;
    /** Виадуки и проходы дорог под ними, см. {@link RailSpans}; null — ещё не посчитаны. */
    public int[] spans;
    public int[] passes = new int[0];
    public boolean dry;

    public static RailNet get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    static RailNet fromTag(CompoundTag tag) {
        RailNet d = new RailNet();
        d.planned = tag.getBooleanOr("planned", false);
        d.failure = tag.getStringOr("failure", "");
        d.route = tag.getByteArray("route").orElse(new byte[0]);
        d.version = tag.getIntOr("version", 0);
        d.built = tag.getIntOr("built", 0);

        for (long l : tag.getLongArray("done").orElse(new long[0])) {
            d.done.add(l);
        }

        d.city = tag.getIntOr("city", 0);
        d.dried = tag.getBooleanOr("dried", false);
        d.spans = tag.getIntArray("spans").orElse(null);
        d.passes = tag.getIntArray("passes").orElse(new int[0]);
        d.dry = tag.getBooleanOr("dry", false);

        for (long l : tag.getLongArray("cross").orElse(new long[0])) {
            d.cross.add(l);
        }

        for (long l : tag.getLongArray("loading").orElse(new long[0])) {
            d.loading.add(l);
        }

        return d;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("planned", this.planned);
        tag.putString("failure", this.failure);
        tag.putByteArray("route", this.route);
        tag.putInt("version", this.version);
        tag.putInt("built", this.built);
        tag.putLongArray("cross", this.cross.toLongArray());
        tag.putInt("city", this.city);
        tag.putBoolean("dried", this.dried);
        if (this.spans != null) {
            tag.putIntArray("spans", this.spans);
            tag.putIntArray("passes", this.passes);
            tag.putBoolean("dry", this.dry);
        }

        tag.putLongArray("done", this.done.toLongArray());
        tag.putLongArray("loading", this.loading.toLongArray());
        return tag;
    }
}
