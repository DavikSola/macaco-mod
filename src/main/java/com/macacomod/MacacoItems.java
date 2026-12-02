package com.macacomod;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.CreativeModeTabs;

public final class MacacoItems {

    private static final ResourceKey<Item> MACACO_OVO_KEY =
            ResourceKey.create(
                    Registries.ITEM,
                    Identifier.fromNamespaceAndPath(
                            MacacoMod.MOD_ID,
                            "macaco_ovo"
                    )
            );

    public static final Item MACACO_OVO = Registry.register(
            BuiltInRegistries.ITEM,
            MACACO_OVO_KEY,
            new SpawnEggItem(
                    new Item.Properties()
                            .setId(MACACO_OVO_KEY)
                            .spawnEgg(MacacoEntities.MACACO)
            )
    );

    private MacacoItems() {
    }

    public static void register() {
        CreativeModeTabEvents.modifyOutputEvent(
                CreativeModeTabs.SPAWN_EGGS
        ).register(tab -> tab.accept(MACACO_OVO));

        MacacoMod.LOGGER.info("Ovo do macaco registrado!");
    }
}
