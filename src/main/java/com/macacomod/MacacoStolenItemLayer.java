package com.macacomod;

import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.layer.builtin.BlockAndItemGeoLayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public class MacacoStolenItemLayer
        extends BlockAndItemGeoLayer<MacacoEntity, Void, LivingEntityRenderState> {

    private static final String BACK_BONE = "ItemNasCostas";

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
