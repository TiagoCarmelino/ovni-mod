package com.tiago.ovni.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tiago.ovni.OvniMod;
import com.tiago.ovni.entidade.SombraEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Desenha a sombra: um corpo humano escuro, meio transparente, alto e magro, com olhos que brilham. */
public class SombraRenderer extends HumanoidMobRenderer<SombraEntity, HumanoidModel<SombraEntity>> {
    private static final ResourceLocation TEXTURA = OvniMod.id("textures/entity/sombra.png");
    private static final ResourceLocation OLHOS = OvniMod.id("textures/entity/sombra_olhos.png");

    public SombraRenderer(EntityRendererProvider.Context contexto) {
        super(contexto, new HumanoidModel<>(contexto.bakeLayer(ModelLayers.PLAYER)), 0.0F);
        this.addLayer(new EyesLayer<SombraEntity, HumanoidModel<SombraEntity>>(this) {
            @Override
            public RenderType renderType() {
                return RenderType.eyes(OLHOS);
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(SombraEntity entidade) {
        return TEXTURA;
    }

    @Override
    protected void scale(SombraEntity entidade, PoseStack pose, float partialTick) {
        pose.scale(0.9F, 1.1F, 0.9F);
    }

    @Nullable
    @Override
    protected RenderType getRenderType(SombraEntity entidade, boolean visivel, boolean translucido, boolean brilhando) {
        // Meio transparente, como fumaça
        return RenderType.entityTranslucent(TEXTURA);
    }
}
