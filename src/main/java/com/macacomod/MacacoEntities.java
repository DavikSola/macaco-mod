package com.macacomod;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.levelgen.Heightmap;

public final class MacacoEntities {

    public static final EntityType<MacacoEntity> MACACO = createMacaco();

    private MacacoEntities() {
    }

    private static EntityType<MacacoEntity> createMacaco() {
        ResourceKey<EntityType<?>> key = ResourceKey.create(
                Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(MacacoMod.MOD_ID, "macaco")
        );

        return Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                key,
                FabricEntityType.Builder.createMob(
                                MacacoEntity::new,
                                MobCategory.CREATURE,
                                builder -> builder
                                        .sized(0.80F, 0.85F)
                                        .spawnPlacement(
                                                SpawnPlacementType.ON_GROUND,
                                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                                Animal::checkAnimalSpawnRules
                                        )
                        )
                        .build(key)
        );
    }

    public static void register() {
        FabricDefaultAttributeRegistry.register(MACACO, MacacoEntity.createAttributes());
        MacacoMod.LOGGER.info("Entidade Macaco registrada!");
    }
}
