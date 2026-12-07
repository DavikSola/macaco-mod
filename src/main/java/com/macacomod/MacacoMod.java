package com.macacomod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.entity.MobCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MacacoMod implements ModInitializer {
    public static final String MOD_ID = "macaco-mod";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        MacacoEntities.register();
        MacacoItems.register();

        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(
                        Biomes.JUNGLE,
                        Biomes.SPARSE_JUNGLE,
                        Biomes.BAMBOO_JUNGLE
                ),
                MobCategory.CREATURE,
                MacacoEntities.MACACO,
                18,
                3,
                5
        );

        LOGGER.info("Macaco Mod carregado!");
    }
}
