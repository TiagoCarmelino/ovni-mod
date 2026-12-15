package com.tiago.ovni.cliente;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.border.WorldBorder;
import org.jetbrains.annotations.Nullable;

/**
 * Regras do que vai na tela, sem nenhuma classe de cliente (os GameTests usam no servidor).
 *
 * <p>Nada do mod escurece a imagem:
 * <ul>
 *   <li>a vinheta roxa, o escuro embaixo da nave e o pulso vermelho das sombras foram removidos (14/12/2026);</li>
 *   <li>a única camada do mod ({@code EfeitosFuga}: halos, rastro, brilhinho e luzes na tela) usa a mistura
 *       aditiva {@link #MISTURA_FONTE} / {@link #MISTURA_DESTINO}: soma luz, nunca tira;</li>
 *   <li>a vinheta do próprio Minecraft nem é desenhada ({@code mixin.GuiMixin}, desde 15/12/2026): só o aviso
 *       vermelho da borda do mundo continua ({@link #desenharVinhetaVanilla});</li>
 *   <li>a cor roxa da neblina nunca tem menos luminância que a do vanilla ({@link #corDaNeblina}).</li>
 * </ul>
 */
public final class CamadasTela {
    /** {@code GL_SRC_ALPHA}: a cor da camada entra multiplicada pelo alfa dela. */
    public static final int MISTURA_FONTE = 0x0302;
    /** {@code GL_ONE}: o que já está na tela fica inteiro (nada é apagado). */
    public static final int MISTURA_DESTINO = 0x0001;

    /** Roxo bem escuro para onde a cor da neblina é puxada (o tom; a luminância é a do vanilla ou mais). */
    public static final float[] ROXO = {0.07F, 0.02F, 0.11F};

    /** Contadores do {@code GuiMixin}, só para o log de depuração (quantas vezes a vinheta foi cancelada ou desenhada). */
    public static int vinhetasCanceladas, avisosDaBordaDesenhados;

    private CamadasTela() {}

    /**
     * Um canal da tela depois de desenhar uma camada do mod por cima, com a mistura dela
     * ({@code tela × destino + cor × fonte}, limitado a 1, como no OpenGL).
     */
    public static float misturar(float tela, float cor, float alfa) {
        float r = tela * fator(MISTURA_DESTINO, cor, alfa) + cor * fator(MISTURA_FONTE, cor, alfa);
        return Math.min(1.0F, r);
    }

    /**
     * Força do aviso vermelho da borda do mundo (0 a 1), a mesma conta do {@code Gui.renderVignette} do vanilla
     * 1.21.1. 0 quando a entidade da câmera está longe da borda (ou não existe).
     */
    public static float avisoDaBorda(WorldBorder borda, @Nullable Entity entidade) {
        if (entidade == null) return 0.0F;
        float distancia = (float) borda.getDistanceToBorder(entidade);
        double movendo = Math.min(borda.getLerpSpeed() * (double) borda.getWarningTime() * 1000.0,
                Math.abs(borda.getLerpTarget() - borda.getSize()));
        double limite = Math.max((double) borda.getWarningBlocks(), movendo);
        return distancia < limite ? Math.min(1.0F, 1.0F - (float) (distancia / limite)) : 0.0F;
    }

    /**
     * Se o {@code Gui.renderVignette} do vanilla pode rodar neste quadro. Só com o aviso da borda do mundo:
     * aí ele pinta a tela de vermelho pela força do aviso, sem usar o {@code vignetteBrightness}. Sem aviso,
     * ele desenharia a vinheta escura, e o {@code GuiMixin} cancela o desenho inteiro.
     */
    public static boolean desenharVinhetaVanilla(float avisoDaBorda) {
        return avisoDaBorda > 0.0F;
    }

    /**
     * Puxa a cor da neblina ({@code cor}, alterada no lugar) para o {@link #ROXO} com força {@code i} (0 a 1),
     * sem escurecer: se a luminância cair, a cor é ampliada (mesmo tom) e, se um canal passar de 1, o que faltar
     * vem do branco. A luminância final nunca é menor que a de antes.
     */
    public static void corDaNeblina(float[] cor, float i) {
        float antes = luminancia(cor);
        for (int k = 0; k < 3; k++) cor[k] = cor[k] + (ROXO[k] - cor[k]) * i;
        float depois = luminancia(cor);
        if (depois >= antes) return;
        if (depois > 0.0F) {
            float escala = antes / depois;
            for (int k = 0; k < 3; k++) cor[k] = Math.min(1.0F, cor[k] * escala);
            depois = luminancia(cor);
        }
        if (depois < antes) {
            float t = (antes - depois) / (1.0F - depois);
            for (int k = 0; k < 3; k++) cor[k] = cor[k] + (1.0F - cor[k]) * t;
        }
    }

    /** Luminância (Rec. 709) de uma cor RGB de 0 a 1. */
    public static float luminancia(float[] cor) {
        return 0.2126F * cor[0] + 0.7152F * cor[1] + 0.0722F * cor[2];
    }

    /** Fator de mistura do OpenGL para os valores que fazem sentido aqui. */
    private static float fator(int gl, float cor, float alfa) {
        return switch (gl) {
            case 0x0000 -> 0.0F;          // GL_ZERO
            case 0x0001 -> 1.0F;          // GL_ONE
            case 0x0300 -> cor;           // GL_SRC_COLOR
            case 0x0301 -> 1.0F - cor;    // GL_ONE_MINUS_SRC_COLOR
            case 0x0302 -> alfa;          // GL_SRC_ALPHA
            case 0x0303 -> 1.0F - alfa;   // GL_ONE_MINUS_SRC_ALPHA
            default -> throw new IllegalArgumentException("fator de mistura desconhecido: " + gl);
        };
    }
}
