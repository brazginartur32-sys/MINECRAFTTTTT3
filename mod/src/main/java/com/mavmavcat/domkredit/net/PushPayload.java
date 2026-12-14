package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record PushPayload(String title, String text) implements CustomPacketPayload {
    public static final Type<PushPayload> TYPE = new Type<>(DomKredit.id("push"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PushPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, PushPayload::title, ByteBufCodecs.STRING_UTF8, PushPayload::text, PushPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
