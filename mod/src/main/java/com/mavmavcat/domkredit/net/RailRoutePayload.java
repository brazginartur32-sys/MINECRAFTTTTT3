package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RailRoutePayload(byte[] data, int cars) implements CustomPacketPayload {
    public static final Type<RailRoutePayload> TYPE = new Type<>(DomKredit.id("rail_route"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RailRoutePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.byteArray(4194304), RailRoutePayload::data, ByteBufCodecs.VAR_INT, RailRoutePayload::cars, RailRoutePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
