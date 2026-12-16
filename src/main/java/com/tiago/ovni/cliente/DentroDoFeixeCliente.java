package com.tiago.ovni.cliente;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tiago.ovni.ModParticulas;
import com.tiago.ovni.entidade.DentroDoFeixe;
import com.tiago.ovni.entidade.FormaOvni;
import com.tiago.ovni.entidade.OvniEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Câmera dentro do feixe (as regras ficam em {@link DentroDoFeixe}): guarda o fator de transição de cada nave
 * (0 fora, 1 dentro, ~0,5 s para ir de um ao outro), solta os grãos de luz que sobem pelo feixe e desenha o brilho
 * das bordas e os raios verticais na camada de tela do mod (mistura aditiva: só soma luz).
 * O {@code FeixeRenderer} e o {@code SonsNave} leem o fator daqui.
 */
public final class DentroDoFeixeCliente {
    /**
     * Por nave: fator de dentro no tick anterior e no atual, e a força do feixe (entrada e saída suaves) no anterior e
     * no atual, para interpolar entre quadros.
     */
    private static final Map<Integer, float[]> FATORES = new HashMap<>();
    /** Se a câmera estava dentro no último tick (histerese na borda do cone). */
    private static final Set<Integer> DENTRO = new HashSet<>();
    /** Grãos a menos disto da câmera usam o grão pequeno; mais longe, a vara do End (o grão nem apareceria). */
    private static final double GRAO_PERTO = 24.0;

    private DentroDoFeixeCliente() {}

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            FATORES.clear();
            DENTRO.clear();
            return;
        }
        if (mc.isPaused()) return;
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        Set<Integer> vistas = new HashSet<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof OvniEntity ovni)) continue;
            int id = ovni.getId();
            vistas.add(id);
            boolean visivel = ovni.isAlive() && ovni.feixeVisivel();
            boolean dentro = visivel && DentroDoFeixe.dentro(camera.subtract(ovni.position()),
                    ovni.chaoVisivelDoFeixe() - ovni.getY(), DENTRO.contains(id));
            if (dentro) DENTRO.add(id);
            else DENTRO.remove(id);
            float forca = visivel ? ovni.forcaDoFeixe(1.0F) : 0.0F;
            avancar(id, dentro, forca);
            if (visivel && ovni.tickCount % 3 == 0) graosDoFeixe(mc, ovni, camera, forca);
        }
        // Nave que sumiu (ou saiu de vista) com a câmera dentro do feixe: o visual sai devagar mesmo assim.
        for (Integer id : new HashSet<>(FATORES.keySet())) {
            if (!vistas.contains(id)) {
                DENTRO.remove(id);
                float[] f = FATORES.get(id);
                avancar(id, false, f[3]);
            }
        }
        FATORES.values().removeIf(f -> f[0] <= 0.0F && f[1] <= 0.0F);
        DENTRO.retainAll(vistas);

        float maior = fatorMaximo(1.0F);
        if (maior > 0.0F) graosEmVolta(mc, camera, maior);
    }

    private static void avancar(int id, boolean dentro, float forca) {
        float[] f = FATORES.computeIfAbsent(id, k -> new float[4]);
        f[0] = f[1];
        f[1] = DentroDoFeixe.transicao(f[1], dentro);
        f[2] = f[3];
        f[3] = forca;
    }

    /** Fator de dentro desta nave neste quadro (0 fora, 1 dentro), sem a força do feixe. Para o {@code FeixeRenderer}. */
    static float fator(int id, float parcial) {
        float[] f = FATORES.get(id);
        return f == null ? 0.0F : Mth.lerp(parcial, f[0], f[1]);
    }

    /** Fator de dentro vezes a força do feixe: some junto quando o feixe apaga com a câmera dentro. */
    static float fatorComFeixe(int id, float parcial) {
        float[] f = FATORES.get(id);
        return f == null ? 0.0F : Mth.lerp(parcial, f[0], f[1]) * Mth.lerp(parcial, f[2], f[3]);
    }

    /** O maior fator (com a força do feixe) entre as naves: a tela e os grãos valem para qualquer feixe em que a câmera esteja. */
    static float fatorMaximo(float parcial) {
        float maior = 0.0F;
        for (float[] f : FATORES.values()) maior = Math.max(maior, Mth.lerp(parcial, f[0], f[1]) * Mth.lerp(parcial, f[2], f[3]));
        return maior;
    }

    /**
     * Poucos grãos subindo pela coluna do feixe, vistos de qualquer lugar. Perto da câmera, o grão pequeno; longe, a vara
     * do End (o grão sumiria na distância).
     */
    private static void graosDoFeixe(Minecraft mc, OvniEntity ovni, Vec3 camera, float forca) {
        RandomSource r = mc.level.random;
        if (r.nextFloat() > forca) return;
        double topo = ovni.getY() + FormaOvni.Y_EMISSOR;
        double altura = topo - ovni.chaoVisivelDoFeixe();
        if (altura < 5.0) return;
        double t = 0.10 + r.nextDouble() * 0.78;
        double a = r.nextDouble() * Mth.TWO_PI;
        double raio = Mth.lerp(t, FormaOvni.RAIO_EMISSOR, FormaOvni.RAIO_FEIXE_NO_CHAO) * r.nextDouble() * 0.75;
        double x = ovni.getX() + Math.cos(a) * raio;
        double y = topo - t * altura;
        double z = ovni.getZ() + Math.sin(a) * raio;
        double sobe = 0.045 + r.nextDouble() * 0.035;
        if (camera.distanceToSqr(x, y, z) < GRAO_PERTO * GRAO_PERTO) {
            mc.level.addParticle(ModParticulas.GRAO_FEIXE.get(), x, y, z, 0.0, sobe, 0.0);
        } else {
            mc.level.addAlwaysVisibleParticle(ParticleTypes.END_ROD, x, y, z, 0.0, sobe, 0.0);
        }
    }

    /** Dentro do feixe: alguns grãos pequenos subindo devagar em volta da câmera (em média ~1 por tick). */
    private static void graosEmVolta(Minecraft mc, Vec3 camera, float fator) {
        RandomSource r = mc.level.random;
        int quantos = Mth.floor(fator * 1.2F + r.nextFloat());
        for (int i = 0; i < quantos; i++) {
            double x = camera.x + (r.nextDouble() - 0.5) * 10.0;
            double y = camera.y - 1.5 + r.nextDouble() * 4.5;
            double z = camera.z + (r.nextDouble() - 0.5) * 10.0;
            mc.level.addParticle(ModParticulas.GRAO_FEIXE.get(), x, y, z, 0.0, 0.03 + 0.03 * r.nextDouble(), 0.0);
        }
    }

    /**
     * Brilho branco-azulado nas bordas da tela e raios verticais suaves. Chamado pela camada do {@code EfeitosFuga},
     * já com a mistura aditiva ligada ({@code CamadasTela}): tudo aqui só soma luz.
     */
    static void desenharTela(Matrix4f tela, int largura, int altura, float parcial, float tempo) {
        float fator = fatorMaximo(parcial);
        if (fator <= 0.0F) return;
        // Sem shader a soma aditiva sai mais clara: a camada inteira fica mais fraca.
        float intensidade = DentroDoFeixe.intensidade(Shaders.shaderAtivo());
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // Bordas: uma faixa por lado, da cor cheia colada na borda até sumir. Várias fatias para a queda ficar suave.
        float menor = Math.min(largura, altura);
        float faixa = DentroDoFeixe.LARGURA_BORDA * menor;
        int fatias = 6;
        for (int s = 0; s < fatias; s++) {
            float d0 = s / (float) fatias;
            float d1 = (s + 1) / (float) fatias;
            int a0 = alfa(DentroDoFeixe.alfaDaBorda(d0 * DentroDoFeixe.LARGURA_BORDA, fator) * intensidade);
            int a1 = alfa(DentroDoFeixe.alfaDaBorda(d1 * DentroDoFeixe.LARGURA_BORDA, fator) * intensidade);
            float p0 = d0 * faixa;
            float p1 = d1 * faixa;
            // em cima, embaixo, esquerda, direita
            quad(buffer, tela, 0, p0, largura, p0, largura, p1, 0, p1, a0, a0, a1, a1);
            quad(buffer, tela, 0, altura - p1, largura, altura - p1, largura, altura - p0, 0, altura - p0, a1, a1, a0, a0);
            quad(buffer, tela, p0, 0, p1, 0, p1, altura, p0, altura, a0, a1, a1, a0);
            quad(buffer, tela, largura - p1, 0, largura - p0, 0, largura - p0, altura, largura - p1, altura, a1, a0, a0, a1);
        }

        // Raios verticais que derivam devagar e pulsam, mais fortes no topo.
        float meia = DentroDoFeixe.LARGURA_RAIO * largura * 0.5F;
        for (int i = 0; i < DentroDoFeixe.RAIOS; i++) {
            float base = (i + 0.5F) / DentroDoFeixe.RAIOS;
            float x = (base + 0.04F * Mth.sin(tempo * 0.013F + i * 2.1F)) * largura;
            float pulso = 0.5F + 0.5F * Mth.sin(tempo * 0.05F + i * 1.7F);
            int topoCentro = alfa(DentroDoFeixe.alfaDoRaio(0.0F, 0.0F, pulso, fator) * intensidade);
            int baixoCentro = alfa(DentroDoFeixe.alfaDoRaio(0.0F, 1.0F, pulso, fator) * intensidade);
            // Metade esquerda e direita: centro forte, laterais em zero.
            quad(buffer, tela, x - meia, 0, x, 0, x, altura, x - meia, altura, 0, topoCentro, baixoCentro, 0);
            quad(buffer, tela, x, 0, x + meia, 0, x + meia, altura, x, altura, topoCentro, 0, 0, baixoCentro);
        }

        MeshData malha = buffer.build();
        if (malha != null) BufferUploader.drawWithShader(malha);
    }

    private static int alfa(float a) {
        return Mth.clamp(Math.round(a * 255.0F), 0, 255);
    }

    /** Quad com a cor branco-azulada e um alfa por canto (a mistura aditiva usa o alfa como força). */
    private static void quad(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2,
                             float x3, float y3, int a0, int a1, int a2, int a3) {
        b.addVertex(m, x0, y0, 0).setColor(205, 228, 255, a0);
        b.addVertex(m, x3, y3, 0).setColor(205, 228, 255, a3);
        b.addVertex(m, x2, y2, 0).setColor(205, 228, 255, a2);
        b.addVertex(m, x1, y1, 0).setColor(205, 228, 255, a1);
    }
}
