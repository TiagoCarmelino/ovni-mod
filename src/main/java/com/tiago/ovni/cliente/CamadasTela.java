package com.tiago.ovni.cliente;

/**
 * Contas das camadas de tela do mod (vinheta roxa, escuro embaixo da nave e pulso vermelho das sombras).
 * Não usa nenhuma classe de cliente, para os testes automáticos rodarem no servidor de GameTest.
 *
 * Regras:
 * <ul>
 *   <li>somadas, as camadas nunca escurecem um ponto da tela mais que {@link #TETO_ESCURECIMENTO} (35%);</li>
 *   <li>embaixo da nave não há vinheta: sobra só o escuro uniforme de {@link #ESCURO_EMBAIXO} (8%) e,
 *       com uma sombra perto, um pulso fraco (no máximo {@link #PULSO_EMBAIXO} do que caberia);</li>
 *   <li>o centro da tela nunca recebe nada além do escuro uniforme: a textura da vinheta tem alfa 0 no meio.</li>
 * </ul>
 * Os alfas da vinheta e do pulso valem onde a textura tem alfa 1 (cantos); num ponto com alfa {@code a}
 * da textura, o escurecimento é {@link Alfas#escurecimento(float)}.
 */
public final class CamadasTela {
    /** Escurecimento máximo de um ponto da tela, com todas as camadas somadas. */
    public static final float TETO_ESCURECIMENTO = 0.35F;
    /** Preenchimento uniforme da tela inteira embaixo da nave. */
    public static final float ESCURO_EMBAIXO = 0.08F;
    /** Alfa da vinheta roxa nos cantos, de longe (antes de 14/12/2026 era 0,85 e os cantos ficavam pretos). */
    public static final float VINHETA_MAXIMA = 0.30F;
    /** Embaixo da nave, o pulso das sombras fica com no máximo esta parte do que caberia no teto. */
    public static final float PULSO_EMBAIXO = 0.4F;

    /**
     * Valor mais alto da textura da vinheta do vanilla ({@code minecraft:textures/misc/vignette.png}, 256 x 256,
     * cinza, sem filtro suave): 233/255 nos cantos, 167/255 no meio dos lados, 0 num oval no centro.
     * O vanilla multiplica a tela por {@code 1 - textura × vignetteBrightness}, e {@code vignetteBrightness}
     * vai a ~0,92 num lugar escuro (de noite, ao ar livre). Isso deixa os cantos ~84% mais escuros e sobra um
     * oval limpo no meio, com a borda em degraus de ~7 pixels (cada pixel da textura esticado na tela).
     * Era essa a "tela preta com um oval" do 14/12/2026, e não uma camada do mod.
     */
    public static final float VINHETA_VANILLA_CANTO = 233.0F / 255.0F;

    /** Alfas das três camadas: {@code embaixo} cobre a tela inteira; {@code pulso} e {@code vinheta} valem nos cantos. */
    public record Alfas(float embaixo, float pulso, float vinheta) {
        /** Escurecimento de um ponto em que a textura da vinheta tem alfa {@code a} (0 no centro, 1 nos cantos). */
        public float escurecimento(float a) {
            return 1.0F - (1.0F - this.embaixo) * (1.0F - this.pulso * a) * (1.0F - this.vinheta * a);
        }
    }

    private CamadasTela() {}

    /**
     * @param observado 0 a 1: quanto o jogador é o observado (1) ou do grupo (efeitosParaOGrupo)
     * @param embaixo   0 a 1: quanto ele está embaixo da nave (0 a ~103 blocos do centro, 1 a ~43)
     * @param sombra    0 a 1: quão perto está uma sombra
     * @param batida    0 a 1: batida do coração do pulso
     */
    public static Alfas calcular(float observado, float embaixo, float sombra, float batida) {
        float emb = limitar(embaixo);
        // O preenchimento sai com alfa de 8 bits: a conta usa o mesmo valor arredondado.
        float alfaEmbaixo = Math.round(emb * ESCURO_EMBAIXO * 255.0F) / 255.0F;
        float pulso = 0.0F;
        if (sombra > 0.001F) {
            float forca = limitar(sombra * (0.35F + 0.55F * limitar(batida)) / 0.9F);
            float perto = 1.0F - (1.0F - PULSO_EMBAIXO) * emb;
            pulso = forca * perto * restoDoTeto(1.0F - alfaEmbaixo);
        }
        // Vinheta roxa: recua com uma sombra perto (para a batida aparecer) e some embaixo da nave.
        float desejada = limitar(observado) * VINHETA_MAXIMA * (1.0F - 0.6F * limitar(sombra)) * (1.0F - emb);
        float vinheta = Math.min(desejada, restoDoTeto((1.0F - alfaEmbaixo) * (1.0F - pulso)));
        return new Alfas(alfaEmbaixo, pulso, Math.max(0.0F, vinheta));
    }

    /**
     * Força da vinheta do vanilla ({@code Gui.vignetteBrightness}) com uma nave por perto: some na mesma
     * proporção em que a nave chega ({@code presenca} 1 = nada da vinheta do vanilla). Sem nave, fica igual.
     */
    public static float vinhetaDoVanilla(float brilhoVanilla, float presenca) {
        return limitar(brilhoVanilla) * (1.0F - limitar(presenca));
    }

    /** Quanto a vinheta do vanilla escurece os cantos da tela com essa força (0 a ~0,91). */
    public static float escurecimentoVanillaNosCantos(float brilhoVanilla) {
        return limitar(brilhoVanilla) * VINHETA_VANILLA_CANTO;
    }

    /** O que ainda cabe no teto depois das camadas que deixam {@code livre} da tela sem escurecer. */
    private static float restoDoTeto(float livre) {
        return limitar(1.0F - (1.0F - TETO_ESCURECIMENTO) / Math.max(livre, 1.0F - TETO_ESCURECIMENTO));
    }

    private static float limitar(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }
}
