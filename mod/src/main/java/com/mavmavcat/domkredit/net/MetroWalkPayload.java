package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record MetroWalkPayload(int stand, float along, float lat) implements CustomPacketPayload {
    public static final Type<MetroWalkPayload> TYPE = new Type<>(DomKredit.id("metro_walk"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MetroWalkPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT,
        MetroWalkPayload::stand,
        ByteBufCodecs.FLOAT,
        MetroWalkPayload::along,
        ByteBufCodecs.FLOAT,
        MetroWalkPayload::lat,
        MetroWalkPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
