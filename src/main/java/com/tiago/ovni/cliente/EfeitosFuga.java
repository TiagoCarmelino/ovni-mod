package com.tiago.ovni.cliente;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tiago.ovni.ModSons;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.OvniMod;
import com.tiago.ovni.entidade.FormaOvni;
import com.tiago.ovni.entidade.OvniEntity;
import com.tiago.ovni.rede.BrilhoPayload;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rastro de luz do disparo e brilhinho de quatro pontas onde a nave some.
 *
 * Os dois são desenhados numa camada da GUI, com a posição do mundo projetada na tela pelas
 * matrizes da câmera do quadro. A GUI vem depois de o Iris terminar o mundo, então nenhum shader
 * (a neblina e as nuvens do Bliss, por exemplo) cobre o brilho, e ele aparece a qualquer distância.
 */
public final class EfeitosFuga {
    private static final ResourceLocation CAMADA = OvniMod.id("brilho_da_fuga");
    private static final ResourceLocation TEXTURA_BRILHO = OvniMod.id("textures/misc/brilho_estrela.png");
    private static final ResourceLocation TEXTURA_HALO = OvniMod.id("textures/misc/brilho_halo.png");
    private static final long DURACAO_RASTRO = 550L;
    private static final long DURACAO_BRILHO = 1000L;
    /** Meia largura do brilho no auge, como fração da altura da tela. */
    private static final float TAMANHO_BRILHO = 0.11F;

    private static final Map<Integer, List<PontoRastro>> RASTROS = new HashMap<>();
    private static final List<Brilho> BRILHOS = new ArrayList<>();
    private static final Matrix4f VISTA = new Matrix4f();
    private static final Matrix4f PROJECAO = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;
    private static boolean temMatrizes;

    private record PontoRastro(Vec3 pos, long ms) {}

    private record Brilho(Vec3 pos, long inicio, float sentido) {}

    private record NaTela(float x, float y) {}

    private EfeitosFuga() {}

    /** Chamado quando o servidor avisa que a nave sumiu no céu. */
    public static void receberBrilho(BrilhoPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Vec3 pos = payload.posicao();
        BRILHOS.add(new Brilho(pos, Util.getMillis(), mc.level.random.nextBoolean() ? 1.0F : -1.0F));

        // O "ting" toca a poucos blocos do jogador, vindo da direção do brilho.
        Vec3 olho = mc.player.getEyePosition();
        Vec3 direcao = pos.subtract(olho);
        Vec3 som = direcao.lengthSqr() < 1.0E-4 ? olho : olho.add(direcao.normalize().scale(6.0));
        mc.level.playLocalSound(som.x, som.y, som.z, ModSons.BRILHO.get(), SoundSource.AMBIENT, 1.0F, 2.0F, false);
        mc.level.playLocalSound(som.x, som.y, som.z, ModSons.BRILHO_ECO.get(), SoundSource.AMBIENT, 0.6F, 2.0F, false);
    }

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            RASTROS.clear();
            BRILHOS.clear();
            return;
        }
        long agora = Util.getMillis();
        for (Entity entidade : mc.level.entitiesForRendering()) {
            if (entidade instanceof OvniEntity ovni && ovni.fase() == OvniEntity.FASE_DISPARANDO) {
                RASTROS.computeIfAbsent(ovni.getId(), id -> new ArrayList<>()).add(new PontoRastro(ovni.position(), agora));
            }
        }
        RASTROS.values().forEach(pontos -> pontos.removeIf(p -> agora - p.ms() > DURACAO_RASTRO));
        RASTROS.values().removeIf(List::isEmpty);
        BRILHOS.removeIf(b -> agora - b.inicio() > DURACAO_BRILHO);
    }

    static void capturarCamera(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage estagio = event.getStage();
        if (estagio != RenderLevelStageEvent.Stage.AFTER_SKY && estagio != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        VISTA.set(event.getModelViewMatrix());
        PROJECAO.set(event.getProjectionMatrix());
        camera = event.getCamera().getPosition();
        temMatrizes = true;
    }

    static void registrarCamada(RegisterGuiLayersEvent event) {
        // Abaixo da mira.
        event.registerBelow(VanillaGuiLayers.CROSSHAIR, CAMADA, EfeitosFuga::desenhar);
    }

    private static void desenhar(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!temMatrizes || mc.level == null) return;
        float parcial = delta.getGameTimeDeltaPartialTick(false);
        List<OvniEntity> carregando = new ArrayList<>();
        List<OvniEntity> naves = new ArrayList<>();
        boolean comShader = Shaders.shaderAtivo() && OvniConfig.LUZES_NA_TELA.get();
        for (Entity entidade : mc.level.entitiesForRendering()) {
            if (!(entidade instanceof OvniEntity ovni)) continue;
            if (ovni.progressoCarga(parcial) > 0.0F) carregando.add(ovni);
            if (comShader) naves.add(ovni);
        }
        float dentro = DentroDoFeixeCliente.fatorMaximo(parcial);
        if (RASTROS.isEmpty() && BRILHOS.isEmpty() && carregando.isEmpty() && naves.isEmpty() && dentro <= 0.0F) return;
        g.flush();
        long agora = Util.getMillis();
        Matrix4f tela = g.pose().last().pose();
        int largura = g.guiWidth();
        int altura = g.guiHeight();

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        // Aditiva: só soma luz, nunca escurece a tela (conferido pelos GameTests em CamadasTela).
        RenderSystem.blendFunc(CamadasTela.MISTURA_FONTE, CamadasTela.MISTURA_DESTINO);

        desenharLuzesNave(mc, naves, tela, largura, altura, parcial);
        desenharRastros(mc, tela, largura, altura, agora, parcial);
        desenharCargas(mc, carregando, tela, largura, altura, parcial);
        desenharBrilhos(mc, tela, largura, altura, agora);
        // Dentro do feixe: brilho nas bordas e raios verticais, na mesma mistura aditiva.
        if (dentro > 0.0F) DentroDoFeixeCliente.desenharTela(tela, largura, altura, parcial, mc.level.getGameTime() + parcial);

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /**
     * Com um shader do Iris ativo, a neblina dele apaga as luzes "eyes" da nave. Os seis propulsores e o
     * núcleo também são desenhados aqui, como pontinhos na tela, pelo mesmo método dos halos (as luzinhas
     * âmbar da borda não: ficam só no casco). Só aparecem as luzes viradas para a câmera; se o terreno
     * esconde o centro da nave, nenhuma aparece.
     */
    private static void desenharLuzesNave(Minecraft mc, List<OvniEntity> naves, Matrix4f tela, int largura, int altura,
                                          float parcial) {
        if (naves.isEmpty()) return;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TEXTURA_HALO);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vector3f cima = mc.gameRenderer.getMainCamera().getUpVector();
        for (OvniEntity ovni : naves) {
            Vec3 base = ovni.getPosition(parcial);
            if (encoberto(mc, base.add(0.0, FormaOvni.Y_VENTRE, 0.0))) continue;
            float carga = ovni.progressoCarga(parcial);
            float tempo = ovni.tickCount + parcial;
            float feixe = ovni.feixeVisivel() ? ovni.forcaDoFeixe(parcial) : 0.0F;
            for (OvniModel.LuzTela luz : OvniModel.luzesTela()) {
                Vec3 pos = base.add(OvniRenderer.inclinar(ovni, luz.posicao(), carga));
                if (luz.normal().dot(camera.subtract(pos)) <= 0.0) continue;
                float brilho = OvniModel.brilhoNaTela(luz, tempo, feixe, carga);
                if (brilho <= 0.05F) continue;
                NaTela centro = projetar(pos, largura, altura);
                if (centro == null) continue;
                double raio = luz.raio() * 1.8;
                NaTela borda = projetar(pos.add(cima.x() * raio, cima.y() * raio, cima.z() * raio), largura, altura);
                if (borda == null) continue;
                float meio = Math.max(1.3F, Mth.sqrt((borda.x() - centro.x()) * (borda.x() - centro.x())
                        + (borda.y() - centro.y()) * (borda.y() - centro.y())));
                pontoColorido(buffer, tela, centro, meio, luz.cor(), Math.min(1.0F, brilho * 1.6F));
            }
        }
        enviar(buffer);
    }

    private static void pontoColorido(BufferBuilder buffer, Matrix4f tela, NaTela c, float meio, int cor, float alfa) {
        int r = cor >> 16 & 0xFF;
        int g = cor >> 8 & 0xFF;
        int b = cor & 0xFF;
        int a = (int) (255 * Mth.clamp(alfa, 0.0F, 1.0F));
        buffer.addVertex(tela, c.x() - meio, c.y() - meio, 0).setUv(0, 0).setColor(r, g, b, a);
        buffer.addVertex(tela, c.x() - meio, c.y() + meio, 0).setUv(0, 1).setColor(r, g, b, a);
        buffer.addVertex(tela, c.x() + meio, c.y() + meio, 0).setUv(1, 1).setColor(r, g, b, a);
        buffer.addVertex(tela, c.x() + meio, c.y() - meio, 0).setUv(1, 0).setColor(r, g, b, a);
    }

    /** Faixa aditiva que afina e apaga com a idade de cada ponto. Bordas transparentes, centro claro. */
    private static void desenharRastros(Minecraft mc, Matrix4f tela, int largura, int altura, long agora, float parcial) {
        if (RASTROS.isEmpty()) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Map.Entry<Integer, List<PontoRastro>> rastro : RASTROS.entrySet()) {
            List<PontoRastro> pontos = new ArrayList<>(rastro.getValue());
            // A ponta acompanha a nave a cada quadro, não só a cada tick.
            if (mc.level.getEntity(rastro.getKey()) instanceof OvniEntity ovni && ovni.fase() == OvniEntity.FASE_DISPARANDO) {
                pontos.add(new PontoRastro(ovni.getPosition(parcial), agora));
            }
            for (int i = 0; i + 1 < pontos.size(); i++) {
                PontoRastro pa = pontos.get(i);
                PontoRastro pc = pontos.get(i + 1);
                NaTela a = projetar(pa.pos(), largura, altura);
                NaTela c = projetar(pc.pos(), largura, altura);
                if (a == null || c == null) continue;
                float dx = c.x() - a.x();
                float dy = c.y() - a.y();
                float comprimento = Mth.sqrt(dx * dx + dy * dy);
                if (comprimento < 0.01F) continue;
                float nx = -dy / comprimento;
                float ny = dx / comprimento;
                float fa = frescor(pa, agora);
                float fc = frescor(pc, agora);
                float la = 0.5F + 3.0F * fa;
                float lc = 0.5F + 3.0F * fc;
                int aa = (int) (235 * fa * fa);
                int ac = (int) (235 * fc * fc);
                for (int lado = -1; lado <= 1; lado += 2) {
                    buffer.addVertex(tela, a.x() + nx * la * lado, a.y() + ny * la * lado, 0).setColor(170, 210, 255, 0);
                    buffer.addVertex(tela, a.x(), a.y(), 0).setColor(225, 240, 255, aa);
                    buffer.addVertex(tela, c.x(), c.y(), 0).setColor(225, 240, 255, ac);
                    buffer.addVertex(tela, c.x() + nx * lc * lado, c.y() + ny * lc * lado, 0).setColor(170, 210, 255, 0);
                }
            }
        }
        enviar(buffer);
    }

    private static float frescor(PontoRastro ponto, long agora) {
        return Mth.clamp(1.0F - (agora - ponto.ms()) / (float) DURACAO_RASTRO, 0.0F, 1.0F);
    }

    /**
     * Halos das lentes durante a carga e o disparo. O "eyes" das lentes não grava profundidade e
     * fica apagado pela neblina dos shaders; aqui o brilho cresce de verdade, com ou sem Iris.
     */
    private static void desenharCargas(Minecraft mc, List<OvniEntity> naves, Matrix4f tela, int largura, int altura,
                                       float parcial) {
        if (naves.isEmpty()) return;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TEXTURA_HALO);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vector3f cima = mc.gameRenderer.getMainCamera().getUpVector();
        for (OvniEntity ovni : naves) {
            float carga = ovni.progressoCarga(parcial);
            float tremor = 0.85F + 0.15F * Mth.sin((ovni.tickCount + parcial) * 2.7F);
            Vec3 base = ovni.getPosition(parcial);
            // Bocas dos seis propulsores e o núcleo, acompanhando a inclinação do casco.
            for (OvniModel.PontoLuz luz : OvniModel.pontosDeLuz()) {
                halo(mc, buffer, tela, base.add(OvniRenderer.inclinar(ovni, luz.centro(), carga)),
                        luz.raio() * (1.0 + 1.5 * carga), carga * tremor, cima, largura, altura);
            }
            halo(mc, buffer, tela, base.add(OvniRenderer.inclinar(ovni, new Vec3(0.0, FormaOvni.Y_EMISSOR, 0.0), carga)),
                    FormaOvni.RAIO_NUCLEO * (1.0 + 1.4 * carga), carga * carga * tremor, cima, largura, altura);
        }
        enviar(buffer);
    }

    private static void halo(Minecraft mc, BufferBuilder buffer, Matrix4f tela, Vec3 pos, double raio, float alfa,
                             Vector3f cima, int largura, int altura) {
        NaTela centro = projetar(pos, largura, altura);
        NaTela borda = projetar(pos.add(cima.x() * raio, cima.y() * raio, cima.z() * raio), largura, altura);
        if (centro == null || borda == null || encoberto(mc, pos)) return;
        // Nunca menor que alguns pixels, para continuar visível de longe.
        float meio = Math.max(3.0F, Mth.sqrt((borda.x() - centro.x()) * (borda.x() - centro.x())
                + (borda.y() - centro.y()) * (borda.y() - centro.y())));
        quadGirado(buffer, tela, centro, meio, 0.0F, alfa);
    }

    /**
     * Estrela de quatro pontas: cresce rápido passando do tamanho, assenta, gira um pouco e some em ~1 s.
     */
    private static void desenharBrilhos(Minecraft mc, Matrix4f tela, int largura, int altura, long agora) {
        if (BRILHOS.isEmpty()) return;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TEXTURA_BRILHO);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Brilho brilho : BRILHOS) {
            float t = (agora - brilho.inicio()) / (float) DURACAO_BRILHO;
            if (t < 0.0F || t > 1.0F) continue;
            NaTela centro = projetar(brilho.pos(), largura, altura);
            if (centro == null || encoberto(mc, brilho.pos())) continue;

            float tamanho;
            if (t < 0.12F) {
                float k = 1.0F - t / 0.12F;
                tamanho = 1.3F * (1.0F - k * k * k);
            } else if (t < 0.3F) {
                tamanho = Mth.lerp((t - 0.12F) / 0.18F, 1.3F, 1.0F);
            } else {
                float k = (t - 0.3F) / 0.7F;
                tamanho = 1.0F - 0.6F * k * k;
            }
            float alfa = t < 0.45F ? 1.0F : 1.0F - (float) Math.pow((t - 0.45F) / 0.55F, 1.5);
            float meio = altura * TAMANHO_BRILHO * tamanho;
            float giro = brilho.sentido() * 0.45F * t;

            quadGirado(buffer, tela, centro, meio, giro, alfa);
            // Clarão no começo e uma cruz menor na diagonal, como nos brilhos de anime.
            quadGirado(buffer, tela, centro, meio * 0.85F, giro, Mth.clamp(1.0F - t / 0.35F, 0.0F, 1.0F));
            quadGirado(buffer, tela, centro, meio * 0.5F, giro + Mth.PI / 4.0F, alfa * 0.55F);
        }
        enviar(buffer);
    }

    private static void quadGirado(BufferBuilder buffer, Matrix4f tela, NaTela centro, float meio, float giro, float alfa) {
        if (alfa <= 0.0F || meio <= 0.0F) return;
        int a = (int) (255 * Mth.clamp(alfa, 0.0F, 1.0F));
        float cos = Mth.cos(giro) * meio;
        float sin = Mth.sin(giro) * meio;
        // Cantos (-1,-1), (-1,1), (1,1), (1,-1) girados.
        buffer.addVertex(tela, centro.x() - cos + sin, centro.y() - sin - cos, 0).setUv(0, 0).setColor(255, 255, 255, a);
        buffer.addVertex(tela, centro.x() - cos - sin, centro.y() - sin + cos, 0).setUv(0, 1).setColor(255, 255, 255, a);
        buffer.addVertex(tela, centro.x() + cos - sin, centro.y() + sin + cos, 0).setUv(1, 1).setColor(255, 255, 255, a);
        buffer.addVertex(tela, centro.x() + cos + sin, centro.y() + sin - cos, 0).setUv(1, 0).setColor(255, 255, 255, a);
    }

    /** Some atrás de montanhas e construções, mas não de neblina ou nuvens. */
    private static boolean encoberto(Minecraft mc, Vec3 pos) {
        HitResult hit = mc.level.clip(new ClipContext(camera, pos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                CollisionContext.empty()));
        return hit.getType() == HitResult.Type.BLOCK;
    }

    private static NaTela projetar(Vec3 pos, int largura, int altura) {
        Vector4f v = new Vector4f((float) (pos.x - camera.x), (float) (pos.y - camera.y), (float) (pos.z - camera.z), 1.0F);
        VISTA.transform(v);
        PROJECAO.transform(v);
        if (v.w < 0.05F) return null;
        return new NaTela((v.x / v.w * 0.5F + 0.5F) * largura, (0.5F - v.y / v.w * 0.5F) * altura);
    }

    private static void enviar(BufferBuilder buffer) {
        MeshData malha = buffer.build();
        if (malha != null) BufferUploader.drawWithShader(malha);
    }
}
