package com.tiago.ovni.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tiago.ovni.OvniMod;
import com.tiago.ovni.entidade.DentroDoFeixe;
import com.tiago.ovni.entidade.FormaOvni;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Feixe em duas partes, como o do sinalizador. Entra e sai suave (~1 s cada; {@code forca}).
 * Sem shader, a parte de dentro sai mais fraca ({@link DentroDoFeixe#intensidade}).
 * <ul>
 *   <li>Núcleo opaco ({@code beaconBeam(..., false)}): grava profundidade, então shaders como o Bliss
 *       aplicam neblina e nuvens volumétricas só até ele, e não por cima.</li>
 *   <li>Brilho externo: três cones translúcidos que não gravam profundidade.</li>
 *   <li>Por dentro ({ DentroDoFeixe}): com a câmera dentro do cone, o núcleo encolhe até sumir e as cascas
 *       apagam (com o Bliss, as duas viravam uma parede lisa em volta da câmera). No lugar, três camadas de faces
 *       internas com faixas em espiral subindo ({ ovni_feixe_espiral.png}), fortes no núcleo e sumindo na borda e
 *       na frente do casco, no tipo { eyes}: aditivo no
 *       vanilla e no Bliss (que força a mistura comum no programa do sinalizador) e sem gravar profundidade.</li>
 * </ul>
 * Por fora, o núcleo e as cascas também mostram faixas em espiral, mais sutis.
 */
final class FeixeRenderer {
    private static final RenderType NUCLEO = TiposNave.feixe(OvniMod.id("textures/entity/ovni_feixe_nucleo.png"), false);
    private static final RenderType BRILHO = TiposNave.feixe(OvniMod.id("textures/entity/ovni_feixe.png"), true);
    /** Faces de dentro: o tipo das luzes da nave ({ eyes}, aditivo, sem profundidade), com a textura em espiral. */
    private static final RenderType DENTRO = TiposNave.luzes(OvniMod.id("textures/entity/ovni_feixe_espiral.png"));
    private static final int LADOS = 32;
    /** O núcleo usa um a cada tantos lados do brilho. */
    private static final int PASSO_NUCLEO = 2;
    private static final float[] FASES = {0.0F, 0.72F, 1.0F};
    private static final float[] OPACIDADES = {1.0F, 0.91F, 0.72F};
    private static final float[] RAIOS = {0.62F, 0.82F, 1.0F};
    private static final float[] DENSIDADES = {0.37F, 0.29F, 0.19F};
    /** Com shaders a neblina já come parte do brilho; a camada interna fica um pouco mais densa. */
    private static final float[] DENSIDADES_SHADER = {0.42F, 0.27F, 0.15F};
    private static final float[] FASES_NUCLEO = {0.0F, 0.3F, 1.0F};
    /** Raio do núcleo na saída e no chão: normal e com shaders (perto do raio do núcleo da nave), já na escala da nave. */
    private static final float NUCLEO_TOPO = 1.4F * FormaOvni.ESCALA;
    private static final float NUCLEO_CHAO = 2.3F * FormaOvni.ESCALA;
    private static final float NUCLEO_TOPO_SHADER = 3.3F * FormaOvni.ESCALA;
    private static final float NUCLEO_CHAO_SHADER = 4.6F * FormaOvni.ESCALA;
    /** Blocos de coluna para cada volta da textura animada (núcleo e brilho), acompanhando a escala. */
    private static final float REPETICAO_NUCLEO = 14.0F * FormaOvni.ESCALA;
    private static final float REPETICAO_BRILHO = 22.0F * FormaOvni.ESCALA;
    /** Tem de bater com o alfa máximo no gradiente de ovni_feixe.png. */
    private static final float ALFA_MAXIMO = 0.42F;
    private static final int LARGURA_TEXTURA = 256;
    private static final int COR_BRILHO = 0xB5DBFF;
    /** Quantas voltas as faixas das cascas dão em volta da coluna (inteiro, para a emenda não aparecer). */
    private static final float VOLTAS_ESPIRAL_CASCA = 2.0F;
    /**
     * Camadas de dentro: escala do raio do cone, voltas da textura em volta e velocidade de subida. A força de cada
     * vértice vem de {@link DentroDoFeixe#forcaDaEspiral}: forte no núcleo, sumindo até a borda e onde o casco fica atrás.
     */
    private static final float[] ESCALAS_DENTRO = {0.22F, 0.45F, 0.75F};
    private static final float[] VOLTAS_DENTRO = {2.0F, 2.0F, 3.0F};
    private static final float[] VELOCIDADES_DENTRO = {0.020F, 0.014F, 0.010F};
    /** Força máxima das faces de dentro (no núcleo, com shader). */
    private static final float FORCA_DENTRO = 0.5F;
    /** Anéis ao longo da coluna: vários, para a força por vértice (o casco atrás) mudar suave. */
    private static final float[] FASES_DENTRO = {0.0F, 0.125F, 0.25F, 0.375F, 0.5F, 0.625F, 0.75F, 0.875F, 1.0F};
    /** Blocos de coluna para cada volta vertical da textura de dentro. */
    private static final float REPETICAO_DENTRO = 10.0F * FormaOvni.ESCALA;
    private static final float[] X = new float[LADOS + 1];
    private static final float[] Z = new float[LADOS + 1];

    static {
        for (int i = 0; i <= LADOS; i++) {
            double a = (i % LADOS) * 2.0 * Math.PI / LADOS;
            X[i] = (float) Math.cos(a);
            Z[i] = (float) Math.sin(a);
        }
    }

    private FeixeRenderer() {}

    /**
     * {@code dentro} é o fator de {@link DentroDoFeixeCliente} para esta nave: 0 com a câmera fora do cone, 1 dentro,
     * passando suave entre os dois em ~0,5 s. {@code forca} é a entrada e a saída do feixe (0 a 1, ~1 s cada), e
     * {@code comShader} diz se um shader do Iris está ativo (sem ele, a parte de dentro sai mais fraca).
     */
    static void desenhar(PoseStack.Pose pose, MultiBufferSource buffers, float fundo, Vec3 camera, float tempo,
                         boolean compativel, float dentro, float forca, boolean comShader) {
        float altura = FormaOvni.Y_EMISSOR - fundo;
        if (altura < 0.1F || forca <= 0.0F) return;
        // Opaco, o núcleo não pode apagar aos poucos (o Bliss precisa do alfa 255): na entrada ele cresce do nada,
        // na saída e por dentro ele encolhe até sumir.
        float escalaNucleo = DentroDoFeixe.escalaDoNucleo(dentro) * forca;
        float casca = DentroDoFeixe.alfaDaCasca(dentro) * forca;
        // O núcleo vai antes: o brilho atrás dele é descartado pelo teste de profundidade.
        if (escalaNucleo > 0.02F) nucleo(pose, buffers.getBuffer(NUCLEO), altura, camera, tempo, compativel, escalaNucleo);
        if (casca > 0.01F) brilho(pose, buffers.getBuffer(BRILHO), altura, camera, tempo, compativel, casca);
        float brilhoDentro = DentroDoFeixe.brilhoDentro(dentro) * forca * DentroDoFeixe.intensidade(comShader);
        if (brilhoDentro > 0.01F) interior(pose, buffers.getBuffer(DENTRO), altura, camera, tempo, brilhoDentro);
    }

    private static void nucleo(PoseStack.Pose pose, VertexConsumer buffer, float altura, Vec3 camera, float tempo,
                               boolean compativel, float escala) {
        float topo = (compativel ? NUCLEO_TOPO_SHADER : NUCLEO_TOPO) * escala;
        float chao = (compativel ? NUCLEO_CHAO_SHADER : NUCLEO_CHAO) * escala;
        float inclinacao = (chao - topo) / altura;
        double tamanhoNormal = Math.sqrt(1.0 + inclinacao * inclinacao);
        float scroll = (tempo * 0.023F) % 1.0F;
        float pulso = 0.94F + 0.06F * Mth.sin(tempo * 0.11F);
        int lados = LADOS / PASSO_NUCLEO;
        Ponto[][] aneis = new Ponto[FASES_NUCLEO.length][lados + 1];
        for (int anel = 0; anel < FASES_NUCLEO.length; anel++) {
            float t = FASES_NUCLEO[anel];
            float raio = Mth.lerp(t, topo, chao);
            float y = FormaOvni.Y_EMISSOR - t * altura;
            for (int j = 0; j <= lados; j++) {
                int i = j * PASSO_NUCLEO;
                float x = raio * X[i];
                float z = raio * Z[i];
                float frente = frente(camera, x, y, z, X[i], inclinacao, Z[i], tamanhoNormal);
                // Centro mais claro que as bordas: o cilindro opaco parece luz, não um cano.
                float luz = pulso * (0.6F + 0.4F * Mth.sqrt(frente)) * (1.0F - 0.18F * t);
                aneis[anel][j] = new Ponto(x, y, z, X[i], inclinacao, Z[i],
                        j / (float) lados, scroll + t * altura / REPETICAO_NUCLEO, escurecer(0xFFFFFF, luz));
            }
        }
        for (int anel = 0; anel < FASES_NUCLEO.length - 1; anel++) {
            for (int j = 0; j < lados; j++) {
                // Só a face externa: de dentro da coluna o jogador vê o brilho, não uma parede.
                quad(pose, buffer, aneis[anel][j], aneis[anel][j + 1], aneis[anel + 1][j + 1], aneis[anel + 1][j], 1);
            }
        }
    }

    private static void brilho(PoseStack.Pose pose, VertexConsumer buffer, float altura, Vec3 camera, float tempo,
                               boolean compativel, float forca) {
        float[] densidades = compativel ? DENSIDADES_SHADER : DENSIDADES;
        for (int camada = 0; camada < RAIOS.length; camada++) {
            float escala = RAIOS[camada];
            float inclinacao = escala * (FormaOvni.RAIO_FEIXE_NO_CHAO - FormaOvni.RAIO_EMISSOR) / altura;
            double tamanhoNormal = Math.sqrt(1.0 + inclinacao * inclinacao);
            float scroll = (tempo * 0.009F + camada * 0.29F) % 1.0F;
            float pulso = 0.92F + 0.08F * Mth.sin(tempo * 0.069F + camada);
            Ponto[][] aneis = new Ponto[FASES.length][LADOS + 1];
            for (int anel = 0; anel < FASES.length; anel++) {
                float t = FASES[anel];
                float raio = escala * Mth.lerp(t, FormaOvni.RAIO_EMISSOR, FormaOvni.RAIO_FEIXE_NO_CHAO);
                float y = FormaOvni.Y_EMISSOR - t * altura;
                for (int i = 0; i <= LADOS; i++) {
                    float x = raio * X[i];
                    float z = raio * Z[i];
                    // Cada camada perde opacidade nas tangentes, suavizando a silhueta do cone.
                    float angulo = frente(camera, x, y, z, X[i], inclinacao, Z[i], tamanhoNormal);
                    float alfa = angulo * OPACIDADES[anel] * densidades[camada] * pulso * forca;
                    // Bliss omite vértices de sinalizador com alfa menor que 1. O U escolhe a
                    // opacidade na textura e o V percorre a animação ao longo da coluna.
                    float u = (0.5F + (LARGURA_TEXTURA - 1) * Math.min(alfa / ALFA_MAXIMO, 1.0F)) / LARGURA_TEXTURA;
                    // As faixas do PNG correm em V; somar a volta em V (um número inteiro de vezes) as enrola em espiral.
                    float espiral = VOLTAS_ESPIRAL_CASCA * i / LADOS;
                    aneis[anel][i] = new Ponto(x, y, z, X[i], inclinacao, Z[i],
                            u, scroll + t * altura / REPETICAO_BRILHO + espiral, COR_BRILHO);
                }
            }

            for (int anel = 0; anel < FASES.length - 1; anel++) {
                for (int i = 0; i < LADOS; i++) {
                    Ponto a = aneis[anel][i];
                    Ponto b = aneis[anel][i + 1];
                    Ponto c = aneis[anel + 1][i + 1];
                    Ponto d = aneis[anel + 1][i];
                    quad(pose, buffer, a, b, c, d, 1);
                    quad(pose, buffer, d, c, b, a, -1);
                }
            }
        }
    }

    /**
     * Faces internas do cone, vistas de dentro: três camadas (do núcleo até perto da borda) com as faixas em espiral
     * subindo devagar, cada uma numa velocidade. Aditivas (tipo {@code eyes}) e só com a face virada para dentro.
     * A força sai por vértice ({@link DentroDoFeixe#forcaDaEspiral}): forte no núcleo, sumindo na borda do feixe e onde
     * o casco fica atrás, para ele aparecer.
     */
    private static void interior(PoseStack.Pose pose, VertexConsumer buffer, float altura, Vec3 camera, float tempo,
                                 float brilho) {
        for (int camada = 0; camada < ESCALAS_DENTRO.length; camada++) {
            float escala = ESCALAS_DENTRO[camada];
            float inclinacao = escala * (FormaOvni.RAIO_FEIXE_NO_CHAO - FormaOvni.RAIO_EMISSOR) / altura;
            float scroll = (tempo * VELOCIDADES_DENTRO[camada] + camada * 0.37F) % 1.0F;
            Ponto[][] aneis = new Ponto[FASES_DENTRO.length][LADOS + 1];
            for (int anel = 0; anel < FASES_DENTRO.length; anel++) {
                float t = FASES_DENTRO[anel];
                float raio = escala * Mth.lerp(t, FormaOvni.RAIO_EMISSOR, FormaOvni.RAIO_FEIXE_NO_CHAO);
                float y = FormaOvni.Y_EMISSOR - t * altura;
                for (int i = 0; i <= LADOS; i++) {
                    float x = raio * X[i];
                    float z = raio * Z[i];
                    // A cor leva a força: o eyes soma RGB × textura (o alfa do vértice fica em 1).
                    float forca = DentroDoFeixe.forcaDaEspiral(camera.x, camera.y, camera.z, x, y, z, escala);
                    int nivel = Mth.clamp((int) (255 * brilho * FORCA_DENTRO * forca), 0, 255);
                    aneis[anel][i] = new Ponto(x, y, z, -X[i], -inclinacao, -Z[i],
                            VOLTAS_DENTRO[camada] * i / LADOS, scroll + t * altura / REPETICAO_DENTRO,
                            nivel << 16 | nivel << 8 | nivel);
                }
            }
            for (int anel = 0; anel < FASES_DENTRO.length - 1; anel++) {
                for (int i = 0; i < LADOS; i++) {
                    // Ordem invertida: a face fica virada para o eixo (a de fora é descartada pelo culling).
                    Ponto a = aneis[anel][i];
                    Ponto b = aneis[anel][i + 1];
                    Ponto c = aneis[anel + 1][i + 1];
                    Ponto d = aneis[anel + 1][i];
                    d.emitirEntidade(pose, buffer);
                    c.emitirEntidade(pose, buffer);
                    b.emitirEntidade(pose, buffer);
                    a.emitirEntidade(pose, buffer);
                }
            }
        }
    }

    /** 1 quando a superfície encara a câmera, 0 na silhueta. */
    private static float frente(Vec3 camera, float x, float y, float z, float nx, float ny, float nz,
                                double tamanhoNormal) {
        double dx = camera.x - x;
        double dy = camera.y - y;
        double dz = camera.z - z;
        double distancia = Math.sqrt(dx * dx + dy * dy + dz * dz + 0.0001);
        return Mth.clamp((float) (Math.abs(dx * nx + dy * ny + dz * nz) / (distancia * tamanhoNormal)), 0.0F, 1.0F);
    }

    private static int escurecer(int cor, float fator) {
        int r = Mth.clamp((int) ((cor >> 16 & 0xFF) * fator), 0, 255);
        int g = Mth.clamp((int) ((cor >> 8 & 0xFF) * fator), 0, 255);
        int b = Mth.clamp((int) ((cor & 0xFF) * fator), 0, 255);
        return r << 16 | g << 8 | b;
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vertices, Ponto a, Ponto b, Ponto c, Ponto d, int lado) {
        a.emitir(pose, vertices, lado);
        b.emitir(pose, vertices, lado);
        c.emitir(pose, vertices, lado);
        d.emitir(pose, vertices, lado);
    }

    private record Ponto(float x, float y, float z, float nx, float ny, float nz, float u, float v, int cor) {
        private void emitir(PoseStack.Pose pose, VertexConsumer vertices, int lado) {
            // Alfa sempre 1: o Bliss usa o alfa do vértice para decidir se o pixel aparece.
            vertices.addVertex(pose, x, y, z)
                    .setColor(cor >> 16 & 0xFF, cor >> 8 & 0xFF, cor & 0xFF, 255)
                    .setUv(u, v)
                    .setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose, nx * lado, ny * lado, nz * lado);
        }

        /** Vértice no formato de entidade (o das luzes {@code eyes}): com overlay, luz cheia e a normal como está. */
        private void emitirEntidade(PoseStack.Pose pose, VertexConsumer vertices) {
            vertices.addVertex(pose, x, y, z)
                    .setColor(cor >> 16 & 0xFF, cor >> 8 & 0xFF, cor & 0xFF, 255)
                    .setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose, nx, ny, nz);
        }
    }
}
