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
        // Usa este marcador apenas para identificar a subida pela borda.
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
        boolean climbingEdge = state.isAutoSpinAttack;
        state.isUpsideDown = false;
        state.isAutoSpinAttack = false;

        try {
            super.applyRotations(renderPassInfo, poseStack, scale);
        } finally {
            state.isUpsideDown = underLeaves;
            state.isAutoSpinAttack = climbingEdge;
        }

        // Embaixo da copa e durante a subida pela borda, usa 180 graus.
        if (underLeaves || climbingEdge) {
            poseStack.translate(
                    0.0F,
                    (state.boundingBoxHeight + 0.1F) / scale,
                    0.0F
            );
            poseStack.rotateDegrees(Axis.ZP, 180.0F);
        }
    }
}