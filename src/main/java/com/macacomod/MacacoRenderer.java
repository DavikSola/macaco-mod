package com.macacomod;

import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class MacacoRenderer
        extends GeoEntityRenderer<MacacoEntity, LivingEntityRenderState> {

    public MacacoRenderer(EntityRendererProvider.Context context) {
        super(context, new MacacoGeoModel());
    }

    @Override
    public void extractRenderState(
            MacacoEntity entity,
            LivingEntityRenderState state,
            float partialTick
    ) {
        super.extractRenderState(entity, state, partialTick);
        state.isUpsideDown = entity.isWalkingUnderLeaves();
        // A escalada pela lateral mantém o corpo em pé, sem rotação extra.
        state.isAutoSpinAttack = false;
    }

    @Override
    protected void applyRotations(
            RenderPassInfo<LivingEntityRenderState> renderPassInfo,
            PoseStack poseStack,
            float scale
    ) {
        LivingEntityRenderState state = renderPassInfo.renderState();

        boolean underLeaves = state.isUpsideDown;
        state.isUpsideDown = false;
        state.isAutoSpinAttack = false;

        try {
            super.applyRotations(renderPassInfo, poseStack, scale);
        } finally {
            state.isUpsideDown = underLeaves;
            state.isAutoSpinAttack = false;
        }

        // Somente quando está pendurado embaixo das folhas o macaco fica invertido.
        // Durante a subida lateral, permanece em pé na orientação normal.
        if (underLeaves) {
            poseStack.translate(
                    0.0F,
                    (state.boundingBoxHeight + 0.1F) / scale,
                    0.0F
            );
            poseStack.rotateDegrees(Axis.ZP, 180.0F);
        }
    }
}