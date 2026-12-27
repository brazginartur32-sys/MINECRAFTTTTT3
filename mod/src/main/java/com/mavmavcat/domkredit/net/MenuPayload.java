package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

/** Меню разговора с сотрудником: заголовок, строки и кнопки. Пустая строка — закрыть. */
public record MenuPayload(String json) implements CustomPacketPayload {
    public static final Type<MenuPayload> TYPE = new Type<>(DomKredit.id("menu"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MenuPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, MenuPayload::json, MenuPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
