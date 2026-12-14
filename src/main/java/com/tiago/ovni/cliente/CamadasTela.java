package com.tiago.ovni.cliente;

/**
 * Regras das camadas de tela, sem nenhuma classe de cliente (os GameTests usam no servidor).
 *
 * <p>Desde 14/12/2026, nada que o mod desenha na tela escurece a imagem:
 * <ul>
 *   <li>a vinheta roxa, o escuro embaixo da nave e o pulso vermelho das sombras foram removidos;</li>
 *   <li>a única camada do mod ({@code EfeitosFuga}: halos, rastro, brilhinho e luzes na tela) usa a mistura
 *       aditiva {@link #MISTURA_FONTE} / {@link #MISTURA_DESTINO}: soma luz, nunca tira;</li>
 *   <li>a vinheta do próprio Minecraft fica sempre com força {@link #VINHETA_VANILLA} (0), com ou sem OVNI.</li>
 * </ul>
 */
public final class CamadasTela {
    /** {@code GL_SRC_ALPHA}: a cor da camada entra multiplicada pelo alfa dela. */
    public static final int MISTURA_FONTE = 0x0302;
    /** {@code GL_ONE}: o que já está na tela fica inteiro (nada é apagado). */
    public static final int MISTURA_DESTINO = 0x0001;

    /**
     * Força da vinheta do vanilla ({@code Gui.vignetteBrightness}) antes de cada desenho, sempre.
     * O vanilla multiplica a tela por {@code 1 - textura × força}; com 0, multiplica por 1.
     */
    public static final float VINHETA_VANILLA = 0.0F;

    private CamadasTela() {}

    /**
     * Um canal da tela depois de desenhar uma camada do mod por cima, com a mistura dela
     * ({@code tela × destino + cor × fonte}, limitado a 1, como no OpenGL).
     */
    public static float misturar(float tela, float cor, float alfa) {
        float r = tela * fator(MISTURA_DESTINO, cor, alfa) + cor * fator(MISTURA_FONTE, cor, alfa);
        return Math.min(1.0F, r);
    }

    /** O que a vinheta do vanilla faz com um ponto da tela em que a textura dela vale {@code textura} (0 a 1). */
    public static float multiplicadorDaVinhetaVanilla(float textura) {
        return 1.0F - textura * VINHETA_VANILLA;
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
