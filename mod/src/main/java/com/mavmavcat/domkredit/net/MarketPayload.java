package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record MarketPayload(String json) implements CustomPacketPayload {
    public static final Type<MarketPayload> TYPE = new Type<>(DomKredit.id("market"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MarketPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(262144), MarketPayload::json, MarketPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
