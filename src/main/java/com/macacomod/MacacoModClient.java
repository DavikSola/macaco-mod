package com.macacomod;

import com.geckolib.renderer.GeoEntityRenderer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class MacacoModClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(
                MacacoEntities.MACACO,
                context -> new GeoEntityRenderer<>(context, MacacoEntities.MACACO)
        );
    }
}
