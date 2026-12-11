package com.tiago.ovni.entidade;

import net.minecraft.world.phys.Vec3;

/** Medidas em blocos, compartilhadas pela entidade e pelo desenho no cliente. */
public final class FormaOvni {
    /** Raio do casco: 70 blocos de diâmetro, sem contar as lâminas da borda. */
    public static final float RAIO = 35.0F;
    /** Até onde chegam as pontas das presas da borda. */
    public static final float RAIO_MAXIMO = 40.6F;
    public static final float HITBOX_LARGURA = 82.0F;
    public static final float HITBOX_ALTURA = 11.5F;
    /** Altura da barriga plana; as estruturas penduradas descem até perto de y = 0. */
    public static final float Y_VENTRE = 4.0F;
    /** Faixa vertical da borda, onde ficam as janelas e a raiz das lâminas. */
    public static final float Y_BORDA_BAIXO = 5.0F;
    public static final float Y_BORDA_CIMA = 6.6F;
    /** O núcleo fica recolhido dentro da abertura central. */
    public static final float Y_EMISSOR = 5.5F;
    public static final float RAIO_NUCLEO = 3.8F;
    /** Boca da abertura central; o feixe sai com esta largura. */
    public static final float RAIO_EMISSOR = 6.0F;
    public static final float RAIO_ABERTURA = 8.8F;
    public static final float RAIO_FEIXE_NO_CHAO = 10.0F;
    /** Faixa usada para saber se o jogador está encarando o disco. */
    private static final double RAIO_OLHAR = 36.0;
    private static final double Y_OLHAR_BAIXO = 2.5;
    private static final double Y_OLHAR_CIMA = 10.8;

    private FormaOvni() {}

    /** Primeiro ponto em que o olhar cruza o cilindro achatado da nave, ou null se passar ao lado. */
    public static Vec3 interceptarOlhar(Vec3 olho, Vec3 direcao, Vec3 centro) {
        Vec3 o = olho.subtract(centro);
        double entrada = 0.0;
        double saida = Double.POSITIVE_INFINITY;

        // Planos de baixo e de cima
        if (Math.abs(direcao.y) < 1.0E-6) {
            if (o.y < Y_OLHAR_BAIXO || o.y > Y_OLHAR_CIMA) return null;
        } else {
            double t0 = (Y_OLHAR_BAIXO - o.y) / direcao.y;
            double t1 = (Y_OLHAR_CIMA - o.y) / direcao.y;
            entrada = Math.max(entrada, Math.min(t0, t1));
            saida = Math.min(saida, Math.max(t0, t1));
        }

        // Parede do cilindro, só no plano horizontal
        double a = direcao.x * direcao.x + direcao.z * direcao.z;
        double b = 2.0 * (o.x * direcao.x + o.z * direcao.z);
        double c = o.x * o.x + o.z * o.z - RAIO_OLHAR * RAIO_OLHAR;
        if (a < 1.0E-9) {
            if (c > 0.0) return null;
        } else {
            double delta = b * b - 4.0 * a * c;
            if (delta < 0.0) return null;
            double raiz = Math.sqrt(delta);
            entrada = Math.max(entrada, (-b - raiz) / (2.0 * a));
            saida = Math.min(saida, (-b + raiz) / (2.0 * a));
        }
        if (entrada > saida) return null;
        return olho.add(direcao.scale(entrada));
    }
}
