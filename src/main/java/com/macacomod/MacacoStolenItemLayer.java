package com.macacomod;

import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.layer.builtin.BlockAndItemGeoLayer;
import com.geckolib.cache.model.GeoBone;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public class MacacoStolenItemLayer
        extends BlockAndItemGeoLayer<MacacoEntity, Void, LivingEntityRenderState> {

    private static final String BACK_BONE = "Peito1";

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

        // Ferramentas mantêm a orientação atual. Itens como minérios,
        // armaduras, flechas e totens usam o contexto GROUND para ficarem deitados.
        ItemDisplayContext displayContext = isToolItem(stolen)
                ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                : ItemDisplayContext.GROUND;

        ItemStackRenderState itemState = new ItemStackRenderState();
        itemModelResolver.updateForTopItem(
                itemState,
                stolen,
                displayContext,
                animatable.level(),
                animatable,
                0
        );

        return List.of(RenderData.item(
                BACK_BONE,
                displayContext,
                itemState
        ));
    }

    // Reconhece ferramentas pelo identificador do item, incluindo ferramentas
    // de mods que seguem os nomes comuns do Minecraft.
    private boolean isToolItem(ItemStack stack) {
        String itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(stack.getItem()).getPath();

        return itemId.contains("pickaxe")
                || itemId.contains("axe")
                || itemId.contains("shovel")
                || itemId.contains("hoe")
                || itemId.contains("sword")
                || itemId.contains("bow")
                || itemId.contains("crossbow")
                || itemId.contains("trident")
                || itemId.contains("fishing_rod")
                || itemId.contains("shears")
                || itemId.contains("flint_and_steel");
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

        // Mantém o item preso ao osso localizado nas costas do modelo.
        poseStack.translate(0.0F, 0.13F, 0.06F);
        // Só ferramentas recebem a rotação antiga; os demais itens já usam
        // a transformação deitados do contexto GROUND.
        if (displayContext == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
            poseStack.rotateDegrees(Axis.ZP, 90.0F);
        }
        poseStack.scale(0.55F, 0.55F, 0.55F);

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
