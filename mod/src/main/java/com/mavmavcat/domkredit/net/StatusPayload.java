package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record StatusPayload(String json) implements CustomPacketPayload {
    public static final Type<StatusPayload> TYPE = new Type<>(DomKredit.id("status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StatusPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(65536), StatusPayload::json, StatusPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
