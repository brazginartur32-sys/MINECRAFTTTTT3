package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.war.Flight;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

/** Небо войны: тревога в этой стране (0 — нет, 1 — да), её подпись и всё, что сейчас летит. */
public record SkyPayload(int alert, String text, long until, List<Flight> flights) implements CustomPacketPayload {
    public static final Type<SkyPayload> TYPE = new Type<>(DomKredit.id("sky"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SkyPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeByte(p.alert);
        buf.writeUtf(p.text);
        buf.writeLong(p.until);
        buf.writeVarInt(p.flights.size());
        p.flights.forEach(f -> f.write(buf));
    }, buf -> {
        int alert = buf.readByte();
        String text = buf.readUtf();
        long until = buf.readLong();
        int n = Math.min(64, buf.readVarInt());
        List<Flight> l = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            l.add(Flight.read(buf));
        }

        return new SkyPayload(alert, text, until, l);
    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
