package com.tiago.ovni.cliente;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tiago.ovni.entidade.FormaOvni;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

/**
 * Tipos de render da nave e do feixe: os mesmos do vanilla ({@code entityCutout}, {@code eyes} e
 * {@code beaconBeam}), mais uma neblina só deles.
 *
 * Com 200 blocos de diâmetro a ~140 blocos de distância, a borda de trás da nave fica a ~240 blocos na
 * horizontal, além do fim da neblina do terreno (160 blocos com 10 chunks; a neblina do vanilla é um
 * cilindro, pela distância horizontal). Sem isso, metade do disco sumia na neblina. Enquanto a nave é
 * desenhada, a neblina é esticada para que a borda mais distante fique no máximo {@link #NEBLINA_NA_BORDA}
 * apagada; depois volta ao que era. Com um shader do Iris nada disso importa (o Bliss não lê a neblina
 * do jogo), mas também não atrapalha.
 */
final class TiposNave extends RenderType {
    /** Quanto a borda mais distante da nave pode ficar coberta pela neblina (0 a 1). */
    private static final float NEBLINA_NA_BORDA = 0.35F;

    private static final TexturingStateShard NEBLINA_DA_NAVE =
            new TexturingStateShard("ovni_neblina_da_nave", TiposNave::esticarNeblina, TiposNave::restaurarNeblina);

    /** Distâncias (cilindro e esfera) do ponto mais perto e do mais longe da nave, medidas no último quadro. */
    private static float pertoCilindro, longeCilindro, pertoEsfera, longeEsfera;
    private static boolean medida;
    private static float inicioAntes, fimAntes;
    private static boolean esticada;
    /** Fim da neblina esticada no último desenho da nave (-1 se não esticou), para o log de depuração. */
    private static float ultimoFim = -1.0F;

    private TiposNave(String nome, VertexFormat formato, VertexFormat.Mode modo, int tamanho, boolean quebra,
                      boolean ordenar, Runnable preparar, Runnable limpar) {
        super(nome, formato, modo, tamanho, quebra, ordenar, preparar, limpar);
    }

    static RenderType casco(ResourceLocation textura) {
        return create("ovni_casco", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_CUTOUT_SHADER)
                        .setTextureState(new TextureStateShard(textura, false, false))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setLightmapState(LIGHTMAP)
                        .setOverlayState(OVERLAY)
                        .setTexturingState(NEBLINA_DA_NAVE)
                        .createCompositeState(true));
    }

    static RenderType luzes(ResourceLocation textura) {
        return create("ovni_luzes", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_EYES_SHADER)
                        .setTextureState(new TextureStateShard(textura, false, false))
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setTexturingState(NEBLINA_DA_NAVE)
                        .createCompositeState(false));
    }

    static RenderType feixe(ResourceLocation textura, boolean translucido) {
        return create("ovni_feixe", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 1536, false, true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_BEACON_BEAM_SHADER)
                        .setTextureState(new TextureStateShard(textura, false, false))
                        .setTransparencyState(translucido ? TRANSLUCENT_TRANSPARENCY : NO_TRANSPARENCY)
                        .setWriteMaskState(translucido ? COLOR_WRITE : COLOR_DEPTH_WRITE)
                        .setTexturingState(NEBLINA_DA_NAVE)
                        .createCompositeState(false));
    }

    /**
     * Chamado pelo renderizador a cada quadro, antes de a nave ir para o buffer: mede até onde ela vai,
     * vista da câmera. Só existe uma nave por vez, então a última medida é a que vale.
     */
    static void medir(Vec3 origem, Vec3 camera, float fundoDoFeixe) {
        double dx = origem.x - camera.x;
        double dz = origem.z - camera.z;
        double h = Math.sqrt(dx * dx + dz * dz);
        // A inclinação da carga sobe ou desce a borda; o feixe desce até o chão.
        double folga = FormaOvni.RAIO_MAXIMO * 0.18;
        double y0 = origem.y + Math.min(-folga, fundoDoFeixe) - camera.y;
        double y1 = origem.y + FormaOvni.ALTURA + folga - camera.y;
        double hPerto = Math.max(0.0, h - FormaOvni.RAIO_MAXIMO);
        double hLonge = h + FormaOvni.RAIO_MAXIMO;
        double vPerto = y0 > 0.0 ? y0 : y1 < 0.0 ? -y1 : 0.0;
        double vLonge = Math.max(Math.abs(y0), Math.abs(y1));
        float pc = (float) Math.max(hPerto, vPerto);
        float lc = (float) Math.max(hLonge, vLonge);
        float pe = (float) Math.sqrt(hPerto * hPerto + vPerto * vPerto);
        float le = (float) Math.sqrt(hLonge * hLonge + vLonge * vLonge);
        pertoCilindro = pc;
        longeCilindro = lc;
        pertoEsfera = pe;
        longeEsfera = le;
        medida = true;
    }

    private static void esticarNeblina() {
        esticada = false;
        ultimoFim = -1.0F;
        if (!medida || !podeEsticar()) return;
        float inicio = RenderSystem.getShaderFogStart();
        float fim = RenderSystem.getShaderFogEnd();
        boolean cilindro = RenderSystem.getShaderFogShape() == FogShape.CYLINDER;
        float perto = cilindro ? pertoCilindro : pertoEsfera;
        float longe = cilindro ? longeCilindro : longeEsfera;
        if (fim <= inicio || (longe - inicio) / (fim - inicio) <= NEBLINA_NA_BORDA) return;
        // A neblina começa no máximo no ponto mais perto da nave e cobre só parte da borda de trás.
        float novoInicio = Math.max(inicio, Math.min(perto, longe - 1.0F));
        float novoFim = Math.max(fim, novoInicio + (longe - novoInicio) / NEBLINA_NA_BORDA);
        inicioAntes = inicio;
        fimAntes = fim;
        RenderSystem.setShaderFogStart(novoInicio);
        RenderSystem.setShaderFogEnd(novoFim);
        esticada = true;
        ultimoFim = novoFim;
    }

    /** Para o log de depuração: se a neblina foi esticada para a nave no último quadro, e até onde. */
    static String estado() {
        if (!podeEsticar()) return "não esticada (Cegueira, Escuridão ou dentro de um líquido: a nave some junto)";
        return ultimoFim > 0.0F ? String.format("esticada até %.0f blocos", ultimoFim) : "sem mudança (já cobria a nave)";
    }

    private static void restaurarNeblina() {
        if (!esticada) return;
        RenderSystem.setShaderFogStart(inicioAntes);
        RenderSystem.setShaderFogEnd(fimAntes);
        esticada = false;
    }

    /**
     * Debaixo d'água, na lava, na neve fofa e com Cegueira ou Escuridão a neblina é de propósito: a nave
     * some junto com o resto (os pulsos de Escuridão do próprio OVNI continuam escondendo ela).
     */
    private static boolean podeEsticar() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE) return false;
        return !(mc.getCameraEntity() instanceof LivingEntity vivo)
                || (!vivo.hasEffect(MobEffects.BLINDNESS) && !vivo.hasEffect(MobEffects.DARKNESS));
    }
}
