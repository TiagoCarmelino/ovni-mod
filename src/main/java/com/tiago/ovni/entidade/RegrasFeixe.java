package com.tiago.ovni.entidade;

import com.tiago.ovni.OvniConfig;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Regras de tempo do feixe, sem nenhuma classe de cliente (o servidor, o cliente e os GameTests usam):
 * <ul>
 *   <li>quanto ele dura ({@code duracaoFeixeSegundos}, 10 s por padrão; 15 s no /ovni perto);</li>
 *   <li>a entrada e a saída suaves, de {@link #TRANSICAO_TICKS} (~1 s) cada: o servidor avisa o cliente quando a
 *       saída começa, e os dois seguem a mesma curva (o cliente no desenho, o servidor nos blocos de luz);</li>
 *   <li>o intervalo até o próximo feixe, que cresce com a duração, para o feixe ficar ligado no máximo ~1/3 do tempo.</li>
 * </ul>
 */
public final class RegrasFeixe {
    /** Entrada e saída do feixe, em ticks (~1 s cada). */
    public static final int TRANSICAO_TICKS = 20;
    /** No /ovni perto o feixe dura isto (~15 s). */
    public static final int DURACAO_PERTO_TICKS = 300;
    /** O intervalo entre feixes (contado a partir do fim do anterior) nunca é menor que isto (~15 s). */
    public static final int INTERVALO_MINIMO_TICKS = 300;
    /** O sorteio do intervalo soma até isto a mais (~20 s), ou até 2 vezes a duração, o que for maior. */
    public static final int INTERVALO_EXTRA_TICKS = 400;
    /** Nível dos blocos de luz com o feixe inteiro. */
    public static final int NIVEL_LUZ = 15;

    private RegrasFeixe() {}

    /** Duração de um feixe, em ticks: a do config, ou {@link #DURACAO_PERTO_TICKS} no /ovni perto. */
    public static int duracaoTicks(boolean perto) {
        return perto ? DURACAO_PERTO_TICKS : OvniConfig.DURACAO_FEIXE.get() * 20;
    }

    /** O menor intervalo depois de um feixe desta duração: 2 vezes a duração, nunca menos de ~15 s. */
    public static int intervaloMinimo(int duracao) {
        return Math.max(INTERVALO_MINIMO_TICKS, 2 * duracao);
    }

    /** Quanto o sorteio pode somar ao intervalo mínimo. */
    public static int intervaloExtra(int duracao) {
        return Math.max(INTERVALO_EXTRA_TICKS, 2 * duracao);
    }

    /** Ticks até o próximo feixe, contados a partir do fim deste. */
    public static int intervalo(int duracao, RandomSource random) {
        return intervaloMinimo(duracao) + random.nextInt(intervaloExtra(duracao));
    }

    /** Um tick da entrada (até 1) ou da saída (até 0), em {@link #TRANSICAO_TICKS}, encostando nos dois. */
    public static float transicao(float atual, boolean ligado) {
        float passo = 1.0F / TRANSICAO_TICKS;
        float r = ligado ? atual + passo : atual - passo;
        if (r >= 1.0F - passo * 0.01F) return 1.0F;
        if (r <= passo * 0.01F) return 0.0F;
        return r;
    }

    /**
     * Força do feixe no servidor, de 0 a 1, com {@code decorrido} ticks desde que ligou e {@code restante} até
     * desligar: sobe na entrada, fica em 1 e desce na saída, na mesma curva suave do cliente.
     */
    public static float forca(int decorrido, int restante) {
        float t = Math.min(1.0F, Math.min(decorrido, restante) / (float) TRANSICAO_TICKS);
        return DentroDoFeixe.suave(Math.max(0.0F, t));
    }

    /** Nível dos blocos de luz do feixe com esta força: de 1 (o bloco já fica no lugar) a {@link #NIVEL_LUZ}. */
    public static int nivelDaLuz(float forca) {
        return Mth.clamp(Math.round(NIVEL_LUZ * forca), 1, NIVEL_LUZ);
    }
}
