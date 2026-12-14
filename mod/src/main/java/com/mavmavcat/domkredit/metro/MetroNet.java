package com.mavmavcat.domkredit.metro;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class MetroNet extends SavedData {
    public static final Codec<MetroNet> CODEC = CompoundTag.CODEC.xmap(MetroNet::fromTag, MetroNet::toTag);
    public static final SavedDataType<MetroNet> TYPE = new SavedDataType<>("domkredit_metro", MetroNet::new, CODEC, null);
    public boolean planned;
    public String failure = "";
    public byte[] line = new byte[0];
    public int roadVersion = -1;
    public final LongOpenHashSet built = new LongOpenHashSet();
    public final LongOpenHashSet loading = new LongOpenHashSet();
    public int version;
    public int stations = 1;
    public int repair;

    public static MetroNet get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    static MetroNet fromTag(CompoundTag tag) {
        MetroNet d = new MetroNet();
        d.planned = tag.getBooleanOr("planned", false);
        d.failure = tag.getStringOr("failure", "");
        d.line = tag.getByteArray("line").orElse(new byte[0]);
        d.roadVersion = tag.getIntOr("roads", -1);
        d.version = tag.getIntOr("version", 0);
        d.stations = tag.getIntOr("stations", 1);
        d.repair = tag.getIntOr("repair", 0);

        for (long l : tag.getLongArray("built").orElse(new long[0])) {
            d.built.add(l);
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
        tag.putByteArray("line", this.line);
        tag.putInt("roads", this.roadVersion);
        tag.putInt("version", this.version);
        tag.putInt("stations", this.stations);
        tag.putInt("repair", this.repair);
        tag.putLongArray("built", this.built.toLongArray());
        tag.putLongArray("loading", this.loading.toLongArray());
        return tag;
    }
}
