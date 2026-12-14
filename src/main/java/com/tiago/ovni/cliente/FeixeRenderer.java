package com.tiago.ovni.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tiago.ovni.OvniMod;
import com.tiago.ovni.entidade.FormaOvni;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Feixe em duas partes, como o do sinalizador.
 * <ul>
 *   <li>Núcleo opaco ({@code beaconBeam(..., false)}): grava profundidade, então shaders como o Bliss
 *       aplicam neblina e nuvens volumétricas só até ele, e não por cima.</li>
 *   <li>Brilho externo: três cones translúcidos que não gravam profundidade.</li>
 * </ul>
 */
final class FeixeRenderer {
    private static final RenderType NUCLEO = TiposNave.feixe(OvniMod.id("textures/entity/ovni_feixe_nucleo.png"), false);
    private static final RenderType BRILHO = TiposNave.feixe(OvniMod.id("textures/entity/ovni_feixe.png"), true);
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

    static void desenhar(PoseStack.Pose pose, MultiBufferSource buffers, float fundo, Vec3 camera, float tempo,
                         boolean compativel) {
        float altura = FormaOvni.Y_EMISSOR - fundo;
        if (altura < 0.1F) return;
        // O núcleo vai antes: o brilho atrás dele é descartado pelo teste de profundidade.
        nucleo(pose, buffers.getBuffer(NUCLEO), altura, camera, tempo, compativel);
        brilho(pose, buffers.getBuffer(BRILHO), altura, camera, tempo, compativel);
    }

    private static void nucleo(PoseStack.Pose pose, VertexConsumer buffer, float altura, Vec3 camera, float tempo,
                               boolean compativel) {
        float topo = compativel ? NUCLEO_TOPO_SHADER : NUCLEO_TOPO;
        float chao = compativel ? NUCLEO_CHAO_SHADER : NUCLEO_CHAO;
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
                               boolean compativel) {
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
                    float alfa = angulo * OPACIDADES[anel] * densidades[camada] * pulso;
                    // Bliss omite vértices de sinalizador com alfa menor que 1. O U escolhe a
                    // opacidade na textura e o V percorre a animação ao longo da coluna.
                    float u = (0.5F + (LARGURA_TEXTURA - 1) * Math.min(alfa / ALFA_MAXIMO, 1.0F)) / LARGURA_TEXTURA;
                    aneis[anel][i] = new Ponto(x, y, z, X[i], inclinacao, Z[i],
                            u, scroll + t * altura / REPETICAO_BRILHO, COR_BRILHO);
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
    }
}
