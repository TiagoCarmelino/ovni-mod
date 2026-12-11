package com.tiago.ovni.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.OvniMod;
import com.tiago.ovni.entidade.FormaOvni;
import com.tiago.ovni.entidade.OvniEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class OvniRenderer extends EntityRenderer<OvniEntity> {
    private static final ResourceLocation TEXTURA = OvniMod.id("textures/entity/ovni.png");
    private static final ResourceLocation BRILHO = OvniMod.id("textures/entity/ovni_brilho.png");
    private static final RenderType CASCO = RenderType.entityCutout(TEXTURA);
    private static final RenderType LUZES = RenderType.eyes(BRILHO);
    /** Inclinação máxima do casco no fim da carga, em radianos (~10°). */
    private static final float INCLINACAO_CARGA = 0.17F;

    public OvniRenderer(EntityRendererProvider.Context contexto) {
        super(contexto);
    }

    @Override
    public ResourceLocation getTextureLocation(OvniEntity entidade) {
        return TEXTURA;
    }

    @Override
    public void render(OvniEntity entidade, float rumo, float parcial, PoseStack pose,
                       MultiBufferSource buffers, int luz) {
        boolean sombra = Shaders.passeDeSombra();
        // Passe de sombra do shader (Iris). O Bliss distorce o mapa de sombras por vértice (log da distância);
        // as faces grandes da nave (até 23 blocos, perto do limite de 128 blocos do mapa) saíam tortas e viravam
        // uma sombra translúcida na neblina volumétrica, longe da nave. Por padrão a nave fica fora do passe.
        // No disparo ela fica sempre fora: a sombra varria centenas de blocos de céu em menos de 1 s.
        if (sombra && (!OvniConfig.SOMBRA_COM_SHADER.get() || entidade.fase() == OvniEntity.FASE_DISPARANDO)) return;
        float tempo = entidade.tickCount + parcial;
        boolean feixe = entidade.soltandoFeixe();
        float carga = entidade.progressoCarga(parcial);
        // A inclinação gira em volta do centro do emissor, mantendo a saída do feixe no lugar.
        pose.pushPose();
        pose.translate(0.0F, FormaOvni.Y_EMISSOR, 0.0F);
        Quaternionf inclinacao = inclinacao(entidade, carga);
        if (inclinacao != null) pose.mulPose(inclinacao);
        // Pesado demais para girar: só um balanço lento, quase imperceptível.
        pose.mulPose(Axis.XP.rotationDegrees(0.12F * Mth.sin(tempo * 0.017F)));
        pose.mulPose(Axis.ZP.rotationDegrees(0.15F * Mth.sin(tempo * 0.012F + 1.3F)));
        pose.translate(0.0F, -FormaOvni.Y_EMISSOR, 0.0F);
        OvniModel.casco(pose.last(), buffers.getBuffer(CASCO), luz);
        // Luz não projeta sombra: as faces "eyes" nunca entram no passe de sombra.
        if (!sombra && OvniConfig.LUZES_DA_NAVE.get()) OvniModel.luzes(pose, buffers.getBuffer(LUZES), tempo, feixe, carga);
        pose.popPose();

        // A luz não projeta sombra no mapa de sombras do shader.
        if (feixe && !sombra) {
            Vec3 origem = entidade.getPosition(parcial);
            float fundo = (float) (entidade.chaoDoFeixe() - origem.y);
            Vec3 camera = this.entityRenderDispatcher.camera.getPosition().subtract(origem);
            FeixeRenderer.desenhar(pose.last(), buffers, fundo, camera, tempo, Shaders.feixeCompativel());
        }
        super.render(entidade, rumo, parcial, pose, buffers, luz);
    }

    /** Na carga, o topo tomba para o lado da fuga, preparando o disparo em diagonal. Null sem carga. */
    private static Quaternionf inclinacao(OvniEntity entidade, float carga) {
        if (carga <= 0.0F) return null;
        float rumoFuga = entidade.rumoFuga();
        float angulo = INCLINACAO_CARGA * carga * carga;
        return new Quaternionf().rotateAxis(angulo, Mth.sin(rumoFuga), 0.0F, -Mth.cos(rumoFuga));
    }

    /** Leva um ponto do modelo (relativo à origem da nave) para onde ele fica com o casco inclinado. */
    static Vec3 inclinar(OvniEntity entidade, Vec3 local, float carga) {
        Quaternionf q = inclinacao(entidade, carga);
        if (q == null) return local;
        Vector3f v = q.transform(new Vector3f((float) local.x, (float) (local.y - FormaOvni.Y_EMISSOR), (float) local.z));
        return new Vec3(v.x, v.y + FormaOvni.Y_EMISSOR, v.z);
    }
}
