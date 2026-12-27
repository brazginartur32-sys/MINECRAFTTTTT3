package com.mavmavcat.domkredit;

import com.mavmavcat.domkredit.grid.PylonBlock;
import com.mavmavcat.domkredit.grid.PylonBlockEntity;
import com.mavmavcat.domkredit.grid.StreetLampBlock;
import com.mavmavcat.domkredit.power.RouterBlock;
import com.mavmavcat.domkredit.power.RouterBlockEntity;
import com.mavmavcat.domkredit.power.SocketBlock;
import com.mavmavcat.domkredit.power.SocketBlockEntity;
import java.util.function.Function;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

public final class ModBlocks {
    public static final Block SOCKET = register(
        "socket",
        SocketBlock::new,
        Properties.of().mapColor(MapColor.SNOW).strength(0.4F).sound(SoundType.STONE).noCollision().noOcclusion().pushReaction(PushReaction.DESTROY)
    );
    public static final Block ROUTER = register(
        "router",
        RouterBlock::new,
        Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.5F).sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.DESTROY)
    );
    public static final Block STREET_LAMP = register(
        "street_lamp",
        StreetLampBlock::new,
        Properties.of()
            .mapColor(MapColor.COLOR_BLACK)
            .strength(0.8F)
            .sound(SoundType.LANTERN)
            .noOcclusion()
            .lightLevel(s -> s.getValue(StreetLampBlock.LIT) ? 15 : 0)
    );
    public static final Block PYLON = register(
        "pylon", PylonBlock::new, Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(1.0F).sound(SoundType.CALCITE).noOcclusion()
    );
    public static final BlockEntityType<SocketBlockEntity> SOCKET_BE = Registry.register(
        BuiltInRegistries.BLOCK_ENTITY_TYPE, DomKredit.id("socket"), FabricBlockEntityTypeBuilder.create(SocketBlockEntity::new, SOCKET).build()
    );
    public static final BlockEntityType<RouterBlockEntity> ROUTER_BE = Registry.register(
        BuiltInRegistries.BLOCK_ENTITY_TYPE, DomKredit.id("router"), FabricBlockEntityTypeBuilder.create(RouterBlockEntity::new, ROUTER).build()
    );
    public static final BlockEntityType<PylonBlockEntity> PYLON_BE = Registry.register(
        BuiltInRegistries.BLOCK_ENTITY_TYPE, DomKredit.id("pylon"), FabricBlockEntityTypeBuilder.create(PylonBlockEntity::new, PYLON).build()
    );
    public static final Item SOCKET_ITEM = item(SOCKET, new net.minecraft.world.item.Item.Properties());
    public static final Item ROUTER_ITEM = item(ROUTER, new net.minecraft.world.item.Item.Properties().stacksTo(16));
    public static final Item STREET_LAMP_ITEM = item(STREET_LAMP, new net.minecraft.world.item.Item.Properties());
    public static final Item PYLON_ITEM = item(PYLON, new net.minecraft.world.item.Item.Properties());

    private ModBlocks() {
    }

    private static Block register(String name, Function<Properties, Block> factory, Properties props) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, DomKredit.id(name));
        return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props.setId(key)));
    }

    private static Item item(Block block, net.minecraft.world.item.Item.Properties props) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, BuiltInRegistries.BLOCK.getKey(block));
        return Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(block, props.setId(key).useBlockDescriptionPrefix()));
    }

    public static void init() {
    }
}
