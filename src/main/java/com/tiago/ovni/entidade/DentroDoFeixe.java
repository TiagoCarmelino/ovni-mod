package com.tiago.ovni.entidade;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Regras do visual de quando a câmera está DENTRO do feixe, sem nenhuma classe de cliente (o cliente e os GameTests
 * usam). O cliente ({@code cliente.DentroDoFeixeCliente}) guarda um fator de 0 (fora) a 1 (dentro) por nave, que
 * anda em {@link #TRANSICAO_TICKS} ticks (~0,5 s), e todo o resto sai dele:
 * <ul>
 *   <li>o núcleo opaco encolhe até sumir ({@link #escalaDoNucleo}) e as cascas translúcidas apagam
 *       ({@link #alfaDaCasca}): com o Bliss, as duas viravam uma parede lisa em volta da câmera (o núcleo grava
 *       profundidade, e o Bliss liga {@code beacon.beam.depth}, que faz as cascas gravarem também);</li>
 *   <li>entram as faces internas com as faixas em espiral, aditivas ({@link #brilhoDentro});</li>
 *   <li>a camada de tela soma um brilho nas bordas e raios verticais ({@link #alfaDaBorda}, {@link #alfaDoRaio});</li>
 *   <li>o zumbido chega mais perto do ouvido (mais forte) e desce o tom (abafado):
 *       {@link #distanciaDoSom}, {@link #tomDoSom}.</li>
 * </ul>
 * O feixe é um cone: raio {@link FormaOvni#RAIO_EMISSOR} na saída e {@link FormaOvni#RAIO_FEIXE_NO_CHAO} no chão.
 */
public final class DentroDoFeixe {
    /** Entrada e saída em ~0,5 s. */
    public static final int TRANSICAO_TICKS = 10;
    /** Histerese na borda do cone (blocos): entra a meio bloco para dentro e sai a meio bloco para fora. */
    public static final double FOLGA = 0.5;
    /** Quanto abaixo do chão do feixe ainda conta (o olho fica acima, mas a câmera pode descer um pouco). */
    public static final double ABAIXO_DO_CHAO = 1.0;

    /** Brilho das bordas da tela: até onde ele entra (fração do lado menor) e a força máxima. */
    public static final float LARGURA_BORDA = 0.22F;
    public static final float ALFA_BORDA = 0.20F;
    /** Raios verticais: quantos, a largura (fração da largura da tela) e a força máxima no centro de cada um. */
    public static final int RAIOS = 7;
    public static final float LARGURA_RAIO = 0.05F;
    public static final float ALFA_RAIO = 0.07F;

    /** O som do zumbido, fora e dentro do feixe: distância do ouvido (blocos) e tom. */
    public static final double DISTANCIA_SOM_FORA = SonsDaNave.DISTANCIA_DO_OUVIDO;
    public static final double DISTANCIA_SOM_DENTRO = 1.5;
    public static final float TOM_DENTRO = 0.8F;

    private DentroDoFeixe() {}

    /**
     * Raio do cone na altura {@code y}, com {@code y} e {@code fundo} (o chão do feixe) relativos à origem da nave.
     */
    public static double raioNaAltura(double y, double fundo) {
        double altura = FormaOvni.Y_EMISSOR - fundo;
        double t = altura < 0.1 ? 1.0 : Mth.clamp((FormaOvni.Y_EMISSOR - y) / altura, 0.0, 1.0);
        return Mth.lerp(t, FormaOvni.RAIO_EMISSOR, FormaOvni.RAIO_FEIXE_NO_CHAO);
    }

    /**
     * Se a câmera está dentro do cone do feixe. {@code relativo} é a câmera menos a origem da nave, {@code fundo} o
     * chão do feixe relativo à origem, e {@code estavaDentro} dá a histerese ({@link #FOLGA}) para não piscar na borda.
     */
    public static boolean dentro(Vec3 relativo, double fundo, boolean estavaDentro) {
        if (FormaOvni.Y_EMISSOR - fundo < 0.1) return false;
        double margem = estavaDentro ? FOLGA : -FOLGA;
        if (relativo.y > FormaOvni.Y_EMISSOR + margem || relativo.y < fundo - ABAIXO_DO_CHAO - margem) return false;
        double horizontal = Math.sqrt(relativo.x * relativo.x + relativo.z * relativo.z);
        return horizontal < raioNaAltura(relativo.y, fundo) + margem;
    }

    /** Um tick da transição: sobe até 1 dentro e desce até 0 fora, em {@link #TRANSICAO_TICKS}, encostando nos dois. */
    public static float transicao(float atual, boolean dentro) {
        float passo = 1.0F / TRANSICAO_TICKS;
        float r = dentro ? atual + passo : atual - passo;
        if (r >= 1.0F - passo * 0.01F) return 1.0F;
        if (r <= passo * 0.01F) return 0.0F;
        return r;
    }

    /** Curva suave (smoothstep) do fator: começa e termina devagar. */
    public static float suave(float fator) {
        float t = Mth.clamp(fator, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Escala do raio do núcleo opaco: 1 fora, 0 dentro (aí ele nem é desenhado). */
    public static float escalaDoNucleo(float fator) {
        return 1.0F - suave(fator);
    }

    /** Força das três cascas translúcidas de fora: 1 fora, 0 dentro. */
    public static float alfaDaCasca(float fator) {
        return 1.0F - suave(fator);
    }

    /** Força das faces internas em espiral: 0 fora, 1 dentro. */
    public static float brilhoDentro(float fator) {
        return suave(fator);
    }

    /**
     * Força do brilho da borda da tela num ponto a {@code distancia} da borda mais perto (fração do lado menor da
     * tela): {@link #ALFA_BORDA} colado na borda, sumindo suave até {@link #LARGURA_BORDA}.
     */
    public static float alfaDaBorda(float distancia, float fator) {
        float k = Mth.clamp(distancia / LARGURA_BORDA, 0.0F, 1.0F);
        float queda = 1.0F - k * k * (3.0F - 2.0F * k);
        return ALFA_BORDA * suave(fator) * queda;
    }

    /**
     * Força de um raio vertical num ponto a {@code lado} do centro dele (-1 a 1, em meias larguras), na altura
     * {@code descida} (0 no topo da tela, 1 embaixo), com {@code pulso} de 0 a 1: mais forte no topo, some nas laterais.
     */
    public static float alfaDoRaio(float lado, float descida, float pulso, float fator) {
        float l = 1.0F - Mth.clamp(Math.abs(lado), 0.0F, 1.0F);
        float topo = 1.0F - 0.6F * Mth.clamp(descida, 0.0F, 1.0F);
        return ALFA_RAIO * suave(fator) * l * l * topo * (0.55F + 0.45F * Mth.clamp(pulso, 0.0F, 1.0F));
    }

    /**
     * Sem shader, a camada de tela e as faces de dentro saem com esta fração do brilho (no vanilla a soma aditiva
     * fica mais clara que com o Bliss, que passa o {@code eyes} pela exposição dele).
     */
    public static final float INTENSIDADE_SEM_SHADER = 0.6F;

    /** Fração do brilho da parte de dentro: 1 com um shader do Iris ativo, {@link #INTENSIDADE_SEM_SHADER} sem. */
    public static float intensidade(boolean comShader) {
        return comShader ? 1.0F : INTENSIDADE_SEM_SHADER;
    }

    /** A espiral é inteira até esta fração do raio do cone (o núcleo) e some até a borda do feixe. */
    public static final float ESPIRAL_INTEIRA_ATE = 0.2F;
    /** Faces de dentro mais perto da câmera que isto somem (não passam rente ao rosto). */
    public static final double ESPIRAL_PERTO_MINIMO = 2.5;
    public static final double ESPIRAL_PERTO_INTEIRA = 7.0;
    /** A espiral apaga onde, olhando por ela, o casco está atrás: da boca da abertura até isto vezes o raio dela. */
    public static final double ESPIRAL_CASCO_APAGA_ATE = 1.6;

    /**
     * Força da espiral numa camada de faces internas com raio {@code escala} vezes o do cone: inteira perto do centro
     * (até {@link #ESPIRAL_INTEIRA_ATE}) e sumindo até a borda do feixe (0 na borda).
     */
    public static float forcaRadial(float escala) {
        float t = Mth.clamp((escala - ESPIRAL_INTEIRA_ATE) / (1.0F - ESPIRAL_INTEIRA_ATE), 0.0F, 1.0F);
        return 1.0F - t * t * (3.0F - 2.0F * t);
    }

    /**
     * Quanto o casco fica atrás deste ponto do feixe, visto da câmera: 0 quando atrás dele está a abertura (o núcleo)
     * ou o céu, 1 quando está o casco. Câmera e ponto relativos à origem da nave. A linha da câmera pelo ponto
     * continua até o plano da barriga; se ela não sobe (olhando para o lado ou para baixo), nada fica atrás.
     */
    public static float cascoAtras(double cx, double cy, double cz, double px, double py, double pz) {
        double rx;
        double rz;
        if (py >= FormaOvni.Y_VENTRE) {
            rx = px;
            rz = pz;
        } else {
            double sobe = py - cy;
            if (sobe <= 1.0E-3 || cy >= FormaOvni.Y_VENTRE) return 0.0F;
            double k = (FormaOvni.Y_VENTRE - cy) / sobe;
            rx = cx + (px - cx) * k;
            rz = cz + (pz - cz) * k;
        }
        double r = Math.sqrt(rx * rx + rz * rz);
        double entra = suave(FormaOvni.RAIO_EMISSOR, FormaOvni.RAIO_EMISSOR * ESPIRAL_CASCO_APAGA_ATE, r);
        double sai = suave(FormaOvni.RAIO_MAXIMO, FormaOvni.RAIO_MAXIMO * 1.25, r);
        return (float) (entra * (1.0 - sai));
    }

    /**
     * Força da espiral num vértice das faces internas (de 0 a 1): {@link #forcaRadial} da camada, menos onde o casco
     * fica atrás ({@link #cascoAtras}, para o casco aparecer) e nada rente à câmera.
     */
    public static float forcaDaEspiral(double cx, double cy, double cz, double px, double py, double pz, float escala) {
        double dx = px - cx;
        double dy = py - cy;
        double dz = pz - cz;
        double perto = suave(ESPIRAL_PERTO_MINIMO, ESPIRAL_PERTO_INTEIRA, Math.sqrt(dx * dx + dy * dy + dz * dz));
        return (float) (forcaRadial(escala) * perto * (1.0 - cascoAtras(cx, cy, cz, px, py, pz)));
    }

    private static double suave(double inicio, double fim, double valor) {
        double t = Mth.clamp((valor - inicio) / (fim - inicio), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    /** Distância do zumbido até o ouvido: 6 blocos fora (vem da direção da nave), 1,5 dentro (envolve e fica mais forte). */
    public static double distanciaDoSom(float fator) {
        return Mth.lerp(suave(fator), DISTANCIA_SOM_FORA, DISTANCIA_SOM_DENTRO);
    }

    /** Tom do zumbido: 1 fora, {@link #TOM_DENTRO} dentro (mais grave, abafado). */
    public static float tomDoSom(float fator) {
        return Mth.lerp(suave(fator), 1.0F, TOM_DENTRO);
    }
}
