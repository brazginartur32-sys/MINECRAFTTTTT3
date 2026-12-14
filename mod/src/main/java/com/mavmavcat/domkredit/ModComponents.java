package com.mavmavcat.domkredit;

import com.mojang.serialization.Codec;
import java.util.function.UnaryOperator;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponentType.Builder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;

public final class ModComponents {
    public static final DataComponentType<Integer> CHARGE = register(
        "charge", b -> b.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).ignoreSwapAnimation()
    );
    public static final DataComponentType<Boolean> CABLE = register(
        "cable", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).ignoreSwapAnimation()
    );
    public static final DataComponentType<Integer> PHONE_FLAGS = register(
        "phone_flags", b -> b.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).ignoreSwapAnimation()
    );

    private ModComponents() {
    }

    private static <T> DataComponentType<T> register(String name, UnaryOperator<Builder<T>> op) {
        return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, DomKredit.id(name), op.apply(DataComponentType.builder()).build());
    }

    public static void init() {
    }
}
