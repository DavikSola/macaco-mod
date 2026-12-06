package com.macacomod;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.base.GeoRenderState;

import net.minecraft.resources.Identifier;

public class MacacoGeoModel extends GeoModel<MacacoEntity> {

    private static final DataTicket<Boolean> DORMINDO =
            DataTicket.create("macaco_dormindo", Boolean.class);

    private static final DataTicket<Boolean> ESCALANDO =
            DataTicket.create("macaco_escalando", Boolean.class);

    private static final Identifier MODELO =
            Identifier.fromNamespaceAndPath("macaco-mod", "entity/macaco");

    private static final Identifier MODELO_CORRIDA =
            Identifier.fromNamespaceAndPath("macaco-mod", "entity/macaco.run.pe");

    private static final Identifier MODELO_DORMINDO =
            Identifier.fromNamespaceAndPath("macaco-mod", "entity/macaco.sleep");

    private static final Identifier ANIMACOES =
            Identifier.fromNamespaceAndPath("macaco-mod", "entity/macaco");

    private static final Identifier TEXTURA_NORMAL =
            Identifier.fromNamespaceAndPath("macaco-mod", "textures/entity/texturemonkey.png");

    private static final Identifier TEXTURA_ESCALANDO =
            Identifier.fromNamespaceAndPath("macaco-mod", "textures/entity/texturemonkeype.png");

    private static final Identifier TEXTURA_DORMINDO =
            Identifier.fromNamespaceAndPath("macaco-mod", "textures/entity/texturemonkeysleep.png");

    @Override
    public Identifier getModelResource(GeoRenderState renderState) {
        if (renderState.getOrDefaultGeckolibData(DORMINDO, false)) {
            return MODELO_DORMINDO;
        }

        if (renderState.getOrDefaultGeckolibData(ESCALANDO, false)) {
            return MODELO_CORRIDA;
        }

        return MODELO;
    }

    @Override
    public Identifier getTextureResource(GeoRenderState renderState) {
        boolean dormindo =
                renderState.getOrDefaultGeckolibData(DORMINDO, false);
        boolean escalando =
                renderState.getOrDefaultGeckolibData(ESCALANDO, false);

        if (dormindo) {
            return TEXTURA_DORMINDO;
        }

        return escalando ? TEXTURA_ESCALANDO : TEXTURA_NORMAL;
    }

    @Override
    public Identifier getAnimationResource(MacacoEntity animatable) {
        return ANIMACOES;
    }

    @Override
    public void addAdditionalStateData(
            MacacoEntity animatable,
            Object relatedObject,
            GeoRenderState renderState
    ) {
        renderState.addGeckolibData(
                DORMINDO,
                animatable.isSleepingForTexture()
        );
        renderState.addGeckolibData(
                ESCALANDO,
                animatable.isClimbingLeafWall() || animatable.onClimbable()
        );
    }
}