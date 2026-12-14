package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record SyncPayload(String json, boolean open) implements CustomPacketPayload {
    public static final Type<SyncPayload> TYPE = new Type<>(DomKredit.id("sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(262144), SyncPayload::json, ByteBufCodecs.BOOL, SyncPayload::open, SyncPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
