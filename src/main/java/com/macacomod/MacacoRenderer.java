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
        withRenderLayer(new MacacoStolenItemLayer(context, this));
    }

    @Override
    public void extractRenderState(
            MacacoEntity entity,
            LivingEntityRenderState state,
            float partialTick
    ) {
        super.extractRenderState(entity, state, partialTick);
        state.isUpsideDown = entity.isWalkingUnderLeaves();
        // Usa esta flag apenas para girar o modelo durante a subida lateral das folhas.
        state.isAutoSpinAttack = entity.isClimbingCanopyWall();
    }

    @Override
    protected void applyRotations(
            RenderPassInfo<LivingEntityRenderState> renderPassInfo,
            PoseStack poseStack,
            float scale
    ) {
        LivingEntityRenderState state = renderPassInfo.renderState();

        boolean underLeaves = state.isUpsideDown;
        boolean climbingCanopyWall = state.isAutoSpinAttack;
        state.isUpsideDown = false;
        state.isAutoSpinAttack = false;

        try {
            super.applyRotations(renderPassInfo, poseStack, scale);
        } finally {
            state.isUpsideDown = underLeaves;
            state.isAutoSpinAttack = false;
        }

        // Gira 180 graus somente durante a animação de subida na lateral da copa.
        // Ao alcançar o topo, a flag desliga e o macaco volta à orientação normal.
        if (climbingCanopyWall) {
            poseStack.rotateDegrees(Axis.YP, 180.0F);
        }

        // Só fica invertido quando anda por baixo da copa.
        if (underLeaves) {
            poseStack.translate(
                    0.0F,
                    (state.boundingBoxHeight + 0.45F) / scale,
                    0.0F
            );
            poseStack.rotateDegrees(Axis.ZP, 180.0F);
        }
    }
}