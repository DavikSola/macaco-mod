package com.macacomod;

import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class BearRenderer extends GeoEntityRenderer<BearEntity, LivingEntityRenderState> {

    public BearRenderer(EntityRendererProvider.Context context) {
        super(context, new BearGeoModel());
    }

    @Override
    protected void applyRotations(
            RenderPassInfo<LivingEntityRenderState> renderPassInfo,
            PoseStack poseStack,
            float scale
    ) {
        super.applyRotations(renderPassInfo, poseStack, scale);

        // O modelo do urso foi exportado com o focinho no eixo +Z.
        // Corrige a orientação visual para acompanhar a direção da entidade.
        poseStack.rotateDegrees(Axis.YP, 180.0F);
    }
}
