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
        // Marcador visual para a pose lateral durante a escalada.
        state.isAutoSpinAttack = entity.isClimbingLeafWall();
    }

    @Override
    protected void applyRotations(
            RenderPassInfo<LivingEntityRenderState> renderPassInfo,
            PoseStack poseStack,
            float scale
    ) {
        LivingEntityRenderState state = renderPassInfo.renderState();

        boolean underLeaves = state.isUpsideDown;
        boolean climbingSide = state.isAutoSpinAttack;

        // Evita que o renderizador aplique rotações automáticas por cima da pose.
        state.isUpsideDown = false;
        state.isAutoSpinAttack = false;

        try {
            super.applyRotations(renderPassInfo, poseStack, scale);
        } finally {
            state.isUpsideDown = underLeaves;
            state.isAutoSpinAttack = climbingSide;
        }

        if (underLeaves || climbingSide) {
            poseStack.translate(
                    0.0F,
                    (state.boundingBoxHeight + 0.1F) / scale,
                    0.0F
            );

            // Sob a copa: 180 graus. Na lateral: 90 graus.
            poseStack.rotateDegrees(
                    Axis.ZP,
                    climbingSide ? 90.0F : 180.0F
            );
        }
    }
}