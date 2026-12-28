package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record FadePayload(int mode, String text) implements CustomPacketPayload {
    public static final int OUT = 1;
    public static final int IN = 2;
    /** Не затемнение: игрок (UUID в тексте) надел робу колонии или снял её. */
    public static final int DRESS = 3;
    public static final int UNDRESS = 4;
    /** Чужая форма: побег через КПП. */
    public static final int UNIFORM = 5;
    /** Ударило об землю: насколько вздрогнет взгляд (число в тексте). */
    public static final int SHAKE = 6;
    /** Прожекторы колонии: откуда и куда светят (числа через запятую, лучи через черту). */
    public static final int BEAM = 7;
    public static final Type<FadePayload> TYPE = new Type<>(DomKredit.id("fade"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FadePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, FadePayload::mode, ByteBufCodecs.stringUtf8(256), FadePayload::text, FadePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
