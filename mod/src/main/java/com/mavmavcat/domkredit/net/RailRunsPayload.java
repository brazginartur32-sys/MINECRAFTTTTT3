package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RailRunsPayload(byte[] data) implements CustomPacketPayload {
    public static final Type<RailRunsPayload> TYPE = new Type<>(DomKredit.id("rail_runs"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RailRunsPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.byteArray(4194304), RailRunsPayload::data, RailRunsPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
