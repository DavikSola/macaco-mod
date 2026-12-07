package com.macacomod;

import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.layer.builtin.BlockAndItemGeoLayer;
import com.geckolib.cache.model.GeoBone;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public class MacacoStolenItemLayer
        extends BlockAndItemGeoLayer<MacacoEntity, Void, LivingEntityRenderState> {

    private static final String BACK_BONE = "Peito2";

    public MacacoStolenItemLayer(
            EntityRendererProvider.Context context,
            GeoRenderer<MacacoEntity, Void, LivingEntityRenderState> renderer
    ) {
        super(context, renderer);
    }

    @Override
    protected List<RenderData> getRelevantBones(
            MacacoEntity animatable,
            Void relatedObject,
            LivingEntityRenderState renderState,
            float partialTick
    ) {
        ItemStack stolen = animatable.getStolenItemForRender();
        if (stolen.isEmpty()) {
            return List.of();
        }

        ItemStackRenderState itemState = new ItemStackRenderState();
        itemModelResolver.updateForTopItem(
                itemState,
                stolen,
                ItemDisplayContext.FIXED,
                animatable.level(),
                animatable,
                0
        );

        return List.of(RenderData.item(
                BACK_BONE,
                ItemDisplayContext.FIXED,
                itemState
        ));
    }

    @Override
    protected void submitItemStackRender(
            PoseStack poseStack,
            GeoBone bone,
            ItemStackRenderState stackState,
            ItemDisplayContext displayContext,
            LivingEntityRenderState renderState,
            SubmitNodeCollector renderTasks,
            int packedLight
    ) {
        poseStack.pushPose();

        // Sobe o item para ficar apoiado no meio das costas, e não na região traseira inferior.
        poseStack.translate(0.0F, 0.18F, 0.30F);
        poseStack.scale(0.35F, 0.35F, 0.35F);

        super.submitItemStackRender(
                poseStack,
                bone,
                stackState,
                displayContext,
                renderState,
                renderTasks,
                packedLight
        );

        poseStack.popPose();
    }

    @Override
    public void addRenderData(
            MacacoEntity animatable,
            Void relatedObject,
            LivingEntityRenderState renderState,
            float partialTick
    ) {
        renderState.addGeckolibData(
                CONTENTS,
                getRelevantBones(animatable, relatedObject, renderState, partialTick)
        );
    }
}
