package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record ActionPayload(String action, int a, int b, int c, int d, boolean flag) implements CustomPacketPayload {
    public static final Type<ActionPayload> TYPE = new Type<>(DomKredit.id("action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8,
        ActionPayload::action,
        ByteBufCodecs.VAR_INT,
        ActionPayload::a,
        ByteBufCodecs.VAR_INT,
        ActionPayload::b,
        ByteBufCodecs.VAR_INT,
        ActionPayload::c,
        ByteBufCodecs.VAR_INT,
        ActionPayload::d,
        ByteBufCodecs.BOOL,
        ActionPayload::flag,
        ActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
