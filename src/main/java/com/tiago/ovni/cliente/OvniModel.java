package com.tiago.ovni.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tiago.ovni.entidade.FormaOvni;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Malha fixa do disco, em blocos. O casco usa as oito células de {@code ovni.png} (grade 4 x 2) e as
 * luzes, as células de {@code ovni_brilho.png} na mesma grade.
 *
 * Cada face recebe um recorte sorteado da célula, do tamanho da face em blocos
 * ({@link #BLOCOS_POR_CELULA}), então a textura mantém a mesma densidade em peças grandes e pequenas
 * e as chapas vizinhas não se repetem. O casco usa {@code entityCutout}, que descarta o verso: toda
 * face recebe a direção para onde deve virar.
 */
final class OvniModel {
    // ovni.png
    private static final int CASCO = 0;
    private static final int CHANFRO = 1;
    private static final int PAINEL = 2;
    private static final int GRADE = 3;
    private static final int TUBO = 4;
    private static final int NERVURA = 5;
    private static final int MAQUINA = 6;
    private static final int BORDA = 7;
    // ovni_brilho.png
    private static final int LUZ_JANELA = 0;
    private static final int LUZ_NUCLEO = 1;
    private static final int LUZ_PROPULSOR = 2;
    private static final int LUZ_LENTE = 3;
    private static final int LUZ_JANELA_QUENTE = 4;
    private static final int LUZ_FENDA = 5;
    /** Cores das luzes desenhadas na tela (EfeitosFuga), iguais às das texturas de brilho. */
    static final int COR_FRIA = 0xCDE4FF;
    static final int COR_QUENTE = 0xFFCC96;
    static final int COR_PROPULSOR = 0x9CCBFF;

    private static final int COLUNAS = 4;
    private static final int LINHAS = 2;
    private static final float MARGEM_U = 3.0F / 2048.0F;
    private static final float MARGEM_V = 3.0F / 1024.0F;
    /** Uma célula inteira do atlas cobre tantos blocos; faces menores usam um recorte dela. */
    private static final double BLOCOS_POR_CELULA = 8.0;
    private static final int LADOS = 96;
    private static final int LADOS_PEQUENO = 32;
    private static final double VOLTA = Math.PI * 2.0;
    private static final Vec3 CIMA = new Vec3(0, 1, 0);
    private static final Vec3 BAIXO = new Vec3(0, -1, 0);
    private static final Recorte INTEIRO = new Recorte(0.0F, 0.0F, 1.0F, 1.0F);

    private static final double Y_VENTRE = FormaOvni.Y_VENTRE;
    /** Fundo dos painéis rebaixados da barriga. */
    private static final double Y_PAINEL = 4.5;
    private static final double R_VENTRE = 31.5;
    private static final double R_BORDA = FormaOvni.RAIO;
    /** Faixas radiais dos painéis da barriga. */
    private static final double[] FAIXAS = {FormaOvni.RAIO_ABERTURA, 16.1, 23.7, R_VENTRE};
    private static final int SETORES = 12;
    private static final double MEIA_NERVURA = 0.9;
    private static final double MEIA_SECUNDARIA = 0.45;
    private static final double MOLDURA = 0.45;
    /** Brilho fixo das luzes, sem pulso chamativo. */
    private static final float BRILHO_JANELA = 0.40F;
    private static final float BRILHO_JANELA_BAIXO = 0.32F;
    private static final float BRILHO_FENDA = 0.16F;
    private static final float BRILHO_PROPULSOR = 0.50F;
    /** Propulsores: distância do centro e raio da carcaça. */
    private static final double[] DISTANCIAS_PROPULSOR = {20.4, 19.3, 20.9, 19.6, 20.7, 19.1};
    private static final double[] RAIOS_PROPULSOR = {3.3, 2.75, 3.25, 2.8, 3.35, 2.7};
    /** Anel blindado da borda: começa enterrado sob os chanfros e sai até ~37. */
    private static final double R_ANEL = 33.2;
    /** Garras: ângulo (graus), largura, comprimento a partir de r 34,5, forma e se é espelhada. */
    private static final double[][] GARRAS = {
            {4, 11.5, 6.6, 0, 0}, {55, 8.5, 5.8, 1, 1}, {101, 10.0, 6.3, 0, 1}, {157, 7.5, 5.6, 1, 0},
            {205, 12.0, 6.9, 0, 0}, {258, 9.0, 6.0, 1, 1}, {309, 10.5, 6.4, 0, 1}};
    private static final double R_GARRA = 34.5;

    /**
     * Corte do casco por revolução (raio, altura), do topo para a borda e daí para a barriga. Nesta
     * ordem, a face de cada trecho vira para (-dy, dr), ou seja, sempre para fora do casco.
     */
    private static final double[][] PERFIL = {
            {5.0, 9.35}, {11.6, 9.0}, {12.0, 8.6}, {18.6, 8.45}, {19.0, 8.05}, {25.6, 7.9}, {26.0, 7.5},
            {32.5, 7.15}, {R_BORDA, FormaOvni.Y_BORDA_CIMA}, {R_BORDA, FormaOvni.Y_BORDA_BAIXO}, {R_VENTRE, Y_VENTRE}};
    private static final int[] TEXTURAS_PERFIL = {CASCO, CHANFRO, CASCO, CHANFRO, CASCO, CHANFRO, CASCO, CHANFRO, BORDA, BORDA};
    /** Abertura central: lábio saliente, anéis concêntricos subindo para dentro do casco e o núcleo. */
    private static final double[][] ABERTURA = {
            {9.25, Y_VENTRE}, {9.25, 3.4}, {8.6, 3.4}, {8.6, 4.4}, {7.8, 4.6}, {7.2, 4.6}, {7.2, 4.3}, {6.7, 4.3},
            {6.7, 5.0}, {6.2, 5.0}, {6.2, 6.0}, {4.1, 6.0}, {4.1, FormaOvni.Y_EMISSOR}, {FormaOvni.RAIO_NUCLEO, FormaOvni.Y_EMISSOR}};
    private static final int[] TEXTURAS_ABERTURA = {CHANFRO, TUBO, CHANFRO, CHANFRO, TUBO, CHANFRO, NERVURA, CHANFRO,
            GRADE, TUBO, PAINEL, TUBO, CHANFRO};

    /** Sorteia os recortes de textura. Semente fixa: a nave é sempre igual. */
    private static final Random SORTEIO = new Random(0x0D15C0L);

    private static final List<Face> NAVE;
    private static final List<Face> JANELAS;
    private static final List<Face> JANELAS_BAIXO;
    private static final List<Face> FENDAS;
    private static final List<Piscante> PISCANTES;
    private static final List<Face> LENTES;
    private static final List<Face> NUCLEO;
    private static final List<Propulsor> PROPULSORES;
    private static final List<Face> LUZ_PROPULSORES;
    private static final List<PontoLuz> PONTOS_DE_LUZ;
    private static final List<LuzTela> LUZES_TELA;

    /** Um ponto de luz da barriga, na boca do propulsor, para os halos da carga na GUI. */
    record PontoLuz(Vec3 centro, float raio) {}

    /**
     * Luz que, com shader do Iris, também vai para a camada da tela (EfeitosFuga). {@code piscante} é o
     * índice em PISCANTES, -1 para luz fixa ou -2 para propulsor.
     */
    record LuzTela(Vec3 posicao, Vec3 normal, float raio, int cor, float brilho, int piscante) {}

    private record Propulsor(List<Face> luz, Vec3 fundo, double yBoca) {}

    private record Piscante(List<Face> faces, float base) {}

    /** Uma janelinha montada: as faces e o ponto equivalente para a tela. */
    private record Janela(List<Face> faces, LuzTela tela) {}

    private record Recorte(float u0, float v0, float largura, float altura) {}

    private record Face(Vec3[] pontos, float[] u, float[] v, Vec3 normal) {}

    static {
        List<Face> casco = new ArrayList<>();
        List<Janela> janelasBorda = new ArrayList<>();
        List<Janela> janelasBaixo = new ArrayList<>();
        List<Face> fendas = new ArrayList<>();
        List<Face> lentes = new ArrayList<>();
        List<Face> nucleo = new ArrayList<>();
        List<Propulsor> propulsores = new ArrayList<>();

        perfil(casco, PERFIL, TEXTURAS_PERFIL);
        dorso(casco);
        ventre(casco, janelasBaixo, fendas);
        abertura(casco, nucleo);
        propulsores(casco, propulsores);
        borda(casco, janelasBorda, janelasBaixo);
        penduradas(casco, lentes);

        // Poucas piscam: três na borda e seis na barriga, espalhadas.
        Random r = new Random(0x9157AL);
        List<Piscante> piscantes = new ArrayList<>();
        List<LuzTela> tela = new ArrayList<>();
        escolherPiscantes(janelasBorda, 3, BRILHO_JANELA, r, piscantes, tela);
        escolherPiscantes(janelasBaixo, 6, BRILHO_JANELA_BAIXO, r, piscantes, tela);
        List<Face> borda = new ArrayList<>();
        janelasBorda.forEach(j -> borda.addAll(j.faces()));
        List<Face> baixo = new ArrayList<>();
        janelasBaixo.forEach(j -> baixo.addAll(j.faces()));
        janelasBorda.forEach(j -> tela.add(j.tela()));
        janelasBaixo.forEach(j -> tela.add(j.tela()));

        NAVE = List.copyOf(casco);
        JANELAS = List.copyOf(borda);
        JANELAS_BAIXO = List.copyOf(baixo);
        FENDAS = List.copyOf(fendas);
        PISCANTES = List.copyOf(piscantes);
        LENTES = List.copyOf(lentes);
        NUCLEO = List.copyOf(nucleo);
        PROPULSORES = List.copyOf(propulsores);
        List<Face> luzPropulsores = new ArrayList<>();
        List<PontoLuz> pontos = new ArrayList<>();
        for (Propulsor p : propulsores) {
            luzPropulsores.addAll(p.luz());
            double raio = 0.0;
            for (Face f : p.luz()) for (Vec3 q : f.pontos()) raio = Math.max(raio, Math.hypot(q.x - p.fundo().x, q.z - p.fundo().z));
            Vec3 boca = new Vec3(p.fundo().x, p.yBoca(), p.fundo().z);
            pontos.add(new PontoLuz(boca, (float) raio));
            tela.add(new LuzTela(boca, BAIXO, (float) raio * 0.8F, COR_PROPULSOR, BRILHO_PROPULSOR, -2));
        }
        LUZ_PROPULSORES = List.copyOf(luzPropulsores);
        PONTOS_DE_LUZ = List.copyOf(pontos);
        LUZES_TELA = List.copyOf(tela);
    }

    /** Tira {@code quantas} janelas espalhadas da lista e as torna piscantes. */
    private static void escolherPiscantes(List<Janela> janelas, int quantas, float base, Random r,
                                          List<Piscante> piscantes, List<LuzTela> tela) {
        for (int i = 0; i < quantas && !janelas.isEmpty(); i++) {
            int escolhida = Math.min(janelas.size() - 1, (int) ((i + 0.2 + r.nextDouble() * 0.6) * janelas.size() / quantas));
            Janela j = janelas.remove(escolhida);
            LuzTela t = j.tela();
            tela.add(new LuzTela(t.posicao(), t.normal(), t.raio(), t.cor(), t.brilho(), piscantes.size()));
            piscantes.add(new Piscante(j.faces(), base));
        }
    }

    private OvniModel() {}

    // ---------- Desenho ----------

    static void casco(PoseStack.Pose pose, VertexConsumer vertices, int luz) {
        desenhar(NAVE, pose, vertices, luz, 1.0F);
    }

    /**
     * Janelas fracas e fixas (três piscam de vez em quando), propulsores com brilho baixo e o núcleo,
     * que acende forte com o feixe. {@code carga} vai de 0 a 1 antes do disparo: passadas aditivas
     * extras reforçam as luzes, e cópias ampliadas na boca dos propulsores formam halos que crescem.
     */
    static void luzes(PoseStack pose, VertexConsumer vertices, float tempo, boolean feixe, float carga) {
        PoseStack.Pose atual = pose.last();
        int luz = LightTexture.FULL_BRIGHT;
        desenhar(JANELAS, atual, vertices, luz, BRILHO_JANELA);
        desenhar(JANELAS_BAIXO, atual, vertices, luz, BRILHO_JANELA_BAIXO);
        desenhar(FENDAS, atual, vertices, luz, BRILHO_FENDA);
        for (int i = 0; i < PISCANTES.size(); i++) {
            desenhar(PISCANTES.get(i).faces(), atual, vertices, luz, piscar(i, tempo));
        }
        desenhar(LENTES, atual, vertices, luz, 0.45F);
        float respiro = BRILHO_PROPULSOR + 0.03F * Mth.cos(tempo * Mth.TWO_PI / 300.0F);
        desenhar(LUZ_PROPULSORES, atual, vertices, luz, respiro);
        desenhar(NUCLEO, atual, vertices, luz, feixe ? 1.0F : Math.max(0.22F, carga));
        if (carga <= 0.0F) return;
        // Tremula rápido no fim da carga, como um capacitor no limite.
        float tremor = 0.85F + 0.15F * Mth.sin(tempo * 2.7F);
        desenhar(LUZ_PROPULSORES, atual, vertices, luz, carga * tremor);
        desenhar(NUCLEO, atual, vertices, luz, carga * carga * tremor);
        desenhar(JANELAS, atual, vertices, luz, 0.4F * carga * carga);
        float escala = 1.0F + 1.1F * carga;
        for (Propulsor p : PROPULSORES) {
            halo(pose, vertices, p.luz(), p.fundo(), p.yBoca() - 0.05, escala, 0.7F * carga * tremor);
        }
        halo(pose, vertices, NUCLEO, new Vec3(0, FormaOvni.Y_EMISSOR, 0), FormaOvni.Y_EMISSOR - 0.04,
                1.0F + 0.6F * carga, 0.6F * carga * carga * tremor);
    }

    /** Bocas dos seis propulsores, relativas à origem da nave (sem a inclinação). */
    static List<PontoLuz> pontosDeLuz() {
        return PONTOS_DE_LUZ;
    }

    /** Luzes da nave em coordenadas do modelo, para a camada da tela quando há shader. */
    static List<LuzTela> luzesTela() {
        return LUZES_TELA;
    }

    /** Brilho atual de uma luz da tela (de 0 a 1), com as piscadas e o reforço da carga. */
    static float brilhoNaTela(LuzTela luz, float tempo, float carga) {
        if (luz.piscante() == -2) return Math.min(1.0F, luz.brilho() + carga);
        return luz.piscante() >= 0 ? piscar(luz.piscante(), tempo) : luz.brilho();
    }

    /** Apaga duas vezes, rápido, a cada 8 a 17 segundos; cada janela piscante tem o seu ritmo. */
    private static float piscar(int indice, float tempo) {
        int[] periodos = {173, 251, 331, 163, 211, 289, 239, 317, 197};
        float base = PISCANTES.get(indice).base();
        float fase = (tempo + indice * 57.0F) % periodos[indice % periodos.length];
        if (fase < 3.0F || (fase >= 5.0F && fase < 7.0F)) return 0.04F;
        if (fase < 5.0F) return Math.min(1.0F, base * 1.9F);
        return base;
    }

    private static void halo(PoseStack pose, VertexConsumer vertices, List<Face> faces, Vec3 fundo, double yDestino,
                             float escala, float brilho) {
        pose.pushPose();
        // Leva a cópia da luz até a boca; o tipo "eyes" não grava profundidade, então não há briga de Z.
        pose.translate(fundo.x, yDestino, fundo.z);
        pose.scale(escala, 1.0F, escala);
        pose.translate(-fundo.x, -fundo.y, -fundo.z);
        desenhar(faces, pose.last(), vertices, LightTexture.FULL_BRIGHT, brilho);
        pose.popPose();
    }

    private static void desenhar(List<Face> malha, PoseStack.Pose pose, VertexConsumer vertices, int luz, float brilho) {
        int cor = Mth.clamp((int) (brilho * 255.0F), 0, 255);
        for (Face face : malha) {
            Vec3 n = face.normal();
            for (int i = 0; i < face.pontos().length; i++) {
                Vec3 p = face.pontos()[i];
                vertices.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
                        .setColor(cor, cor, cor, 255)
                        .setUv(face.u()[i], face.v()[i])
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(luz)
                        .setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
            }
        }
    }

    // ---------- Partes da nave ----------

    /**
     * Dorso abaulado em degraus: tampa central com cubo, nervuras curtas nos patamares, chapas
     * sobrepostas e respiros perto da borda.
     */
    private static void dorso(List<Face> malha) {
        Random r = new Random(0xD0250L);
        prato(malha, circulo(Vec3.ZERO, 5.0, PERFIL[0][1], LADOS), CASCO, CIMA, null);
        caixa(malha, circulo(Vec3.ZERO, 4.2, 0, 16), PERFIL[0][1] - 0.05, PERFIL[0][1] + 0.3, 0.35, CHANFRO, MAQUINA);
        caixa(malha, circulo(Vec3.ZERO, 2.0, 0, 16), PERFIL[0][1] + 0.3, PERFIL[0][1] + 0.5, 0.2, TUBO, GRADE);

        double[][] patamares = {{12.0, 18.6}, {19.0, 25.6}, {26.0, 32.5}};
        for (int k = 0; k < SETORES; k++) {
            double rumo = k * VOLTA / SETORES + 0.06 * (r.nextDouble() - 0.5);
            for (double[] p : patamares) {
                if (r.nextFloat() < 0.2F) continue;
                double r0 = p[0] + 0.4;
                double r1 = p[1] - 0.2 - r.nextDouble() * 1.5;
                List<Face> local = new ArrayList<>();
                prisma(local, naAltura(retangulo(r0, -0.32, r1, 0.32), yDorso(r1) - 0.04),
                        naAltura(retangulo(r0 + 0.2, -0.2, r1 - 0.1, 0.2), yDorso(r0) + 0.16), CHANFRO, NERVURA);
                colocar(malha, local, rumo, Vec3.ZERO);
            }
        }

        // Chapas sobrepostas em arco, em alturas e tamanhos diferentes.
        int[] tampas = {CASCO, PAINEL, MAQUINA, CASCO};
        for (double[] p : patamares) {
            for (int i = 0; i < 11; i++) {
                double r0 = p[0] + 0.5 + r.nextDouble() * 2.5;
                double r1 = Math.min(p[1] - 0.3, r0 + 1.4 + r.nextDouble() * 2.6);
                double meio = (r0 + r1) * 0.5;
                double a0 = r.nextDouble() * VOLTA;
                double a1 = a0 + (2.5 + r.nextDouble() * 7.0) / meio;
                arco(malha, r0, r1, a0, a1, yDorso(r1) - 0.03, yDorso(r0) + 0.06 + r.nextDouble() * 0.14,
                        CHANFRO, tampas[r.nextInt(tampas.length)], -1);
            }
        }
        // Respiros escuros no patamar externo e caixas de máquina no do meio.
        for (int i = 0; i < 16; i++) {
            double a0 = r.nextDouble() * VOLTA;
            double r0 = 27.0 + r.nextDouble() * 3.5;
            arco(malha, r0, r0 + 0.9 + r.nextDouble() * 0.6, a0, a0 + (1.2 + r.nextDouble() * 2.0) / r0,
                    yDorso(r0 + 1.5) - 0.03, yDorso(r0) + 0.07, GRADE, GRADE, -1);
        }
        for (int i = 0; i < 12; i++) {
            double rr = 20.0 + r.nextDouble() * 4.5;
            double rumo = r.nextDouble() * VOLTA;
            double lr = 0.8 + r.nextDouble() * 1.6;
            double lt = 0.8 + r.nextDouble() * 2.2;
            List<Face> local = new ArrayList<>();
            caixa(local, retangulo(-lr / 2, -lt / 2, lr / 2, lt / 2), yDorso(rr + lr / 2) - 0.03,
                    yDorso(rr - lr / 2) + 0.2 + r.nextDouble() * 0.35, 0.12, CHANFRO, MAQUINA);
            colocar(malha, local, rumo, polar(rr, rumo, 0.0));
        }
    }

    /** Altura do dorso no raio dado, seguindo o perfil. */
    private static double yDorso(double raio) {
        for (int i = 0; i + 1 < PERFIL.length; i++) {
            double[] a = PERFIL[i];
            double[] b = PERFIL[i + 1];
            if (raio >= a[0] && raio <= b[0] && b[0] > a[0]) {
                return Mth.lerp((raio - a[0]) / (b[0] - a[0]), a[1], b[1]);
            }
        }
        return raio < PERFIL[0][0] ? PERFIL[0][1] : PERFIL[PERFIL.length - 1][1];
    }

    /**
     * Barriga: 12 nervuras grossas do centro à borda, nervuras finas entre as que não têm propulsor,
     * painéis rebaixados entre elas, cheios de caixas, tubos, grades e chapas.
     */
    private static void ventre(List<Face> malha, List<Janela> janelas, List<Face> fendas) {
        Random r = new Random(0x7E27EL);
        double setor = VOLTA / SETORES;
        for (int k = 0; k < SETORES; k++) {
            double a0 = k * setor;
            double a1 = a0 + setor;
            double meio = a0 + setor * 0.5;
            boolean comPropulsor = k % 2 == 0;
            for (int faixa = 0; faixa < 3; faixa++) {
                double r0 = FAIXAS[faixa];
                double r1 = FAIXAS[faixa + 1];
                boolean propulsorAqui = comPropulsor && faixa == 1;
                if (!comPropulsor && faixa >= 1) {
                    painel(malha, fendas, r, r0, r1, a0, meio, MEIA_NERVURA + MOLDURA, MEIA_SECUNDARIA + MOLDURA, 4, true);
                    painel(malha, fendas, r, r0, r1, meio, a1, MEIA_SECUNDARIA + MOLDURA, MEIA_NERVURA + MOLDURA, 4, true);
                } else {
                    painel(malha, fendas, r, r0, r1, a0, a1, MEIA_NERVURA + MOLDURA, MEIA_NERVURA + MOLDURA, 8, !propulsorAqui);
                }
            }
            // Nervura principal na linha do setor
            List<Face> local = new ArrayList<>();
            prisma(local, naAltura(retangulo(FAIXAS[0], -MEIA_NERVURA, R_VENTRE + 0.4, MEIA_NERVURA), Y_VENTRE),
                    naAltura(retangulo(FAIXAS[0] + 0.6, -0.62, R_VENTRE - 0.2, 0.62), 3.0), CHANFRO, NERVURA);
            for (double x = 11.0; x < R_VENTRE - 1.0; x += 2.4 + r.nextDouble() * 1.6) {
                double meia = 0.25 + r.nextDouble() * 0.3;
                caixa(local, retangulo(x - meia, -0.45, x + meia, 0.45), 3.0, 2.86 - r.nextDouble() * 0.12, 0.08, CHANFRO, MAQUINA);
            }
            colocar(malha, local, a0, Vec3.ZERO);
            // Nervura fina no meio dos setores sem propulsor
            if (!comPropulsor) {
                local = new ArrayList<>();
                prisma(local, naAltura(retangulo(FAIXAS[1], -MEIA_SECUNDARIA, R_VENTRE + 0.3, MEIA_SECUNDARIA), Y_VENTRE),
                        naAltura(retangulo(FAIXAS[1] + 0.4, -0.28, R_VENTRE - 0.1, 0.28), 3.45), CHANFRO, NERVURA);
                colocar(malha, local, meio, Vec3.ZERO);
            }
        }
        // Tubos em arco cruzando as nervuras, em trechos, e um anel junto à borda.
        arco(malha, R_VENTRE - 0.42, R_VENTRE - 0.02, 0.0, VOLTA, 3.62, Y_VENTRE, TUBO, -1, TUBO);
        for (int i = 0; i < 7; i++) {
            double raio = FAIXAS[1 + r.nextInt(2)] + (r.nextBoolean() ? -0.3 : 0.3);
            double a0 = r.nextDouble() * VOLTA;
            double a1 = a0 + 0.5 + r.nextDouble() * 1.3;
            arco(malha, raio - 0.2, raio + 0.2, a0, a1, 3.62 + r.nextDouble() * 0.1, Y_VENTRE, TUBO, -1, TUBO);
        }
        janelasDoVentre(janelas);
    }

    /**
     * Painel rebaixado no setor de coroa: moldura no plano da barriga, paredes para dentro e fundo
     * escuro em Y_PAINEL. Os recuos laterais estão em blocos.
     */
    private static void painel(List<Face> malha, List<Face> fendas, Random r, double r0, double r1, double a0, double a1,
                               double recuo0, double recuo1, int passos, boolean detalhes) {
        List<Vec3> fora = setor(r0, r1, a0, a1, Y_VENTRE, 0, 0, 0, 0, passos);
        List<Vec3> furo = setor(r0, r1, a0, a1, Y_VENTRE, MOLDURA, MOLDURA, recuo0, recuo1, passos);
        ligar(malha, fora, furo, CASCO, c -> BAIXO, true);
        List<Vec3> fundo = naAltura(furo, Y_PAINEL);
        Vec3 c = centro(furo);
        ligar(malha, furo, fundo, CHANFRO, f -> new Vec3(c.x - f.x, 0, c.z - f.z), true);
        prato(malha, fundo, PAINEL, BAIXO, null);
        // Brilho fraco na emenda: uma faixa no fundo, junto à parede, que some para dentro.
        double y = Y_PAINEL - 0.02;
        List<Vec3> dentro = setor(r0, r1, a0, a1, y, MOLDURA + 0.18, MOLDURA + 0.18, recuo0 + 0.18, recuo1 + 0.18, passos);
        ligarLuz(fendas, naAltura(furo, y), dentro, LUZ_FENDA, BAIXO);
        if (detalhes) detalhesPainel(malha, r, r0 + MOLDURA, r1 - MOLDURA, a0, a1, recuo0, recuo1);
    }

    /**
     * Centenas de janelinhas âmbar na barriga, em fileiras: dos dois lados de cada nervura principal,
     * nos anéis entre as faixas de painéis e em volta do lábio da abertura.
     */
    private static void janelasDoVentre(List<Janela> janelas) {
        double setor = VOLTA / SETORES;
        double y = Y_VENTRE - 0.02;
        for (int k = 0; k < SETORES; k++) {
            double a = k * setor;
            double c = Math.cos(a);
            double s = Math.sin(a);
            for (int lado = -1; lado <= 1; lado += 2) {
                for (double x = 10.2; x < R_VENTRE - 0.8; x += 1.3) {
                    if (Math.abs(x - FAIXAS[1]) < 0.6 || Math.abs(x - FAIXAS[2]) < 0.6) continue;
                    Vec3 centro = girarY(new Vec3(x, y, lado * 1.12), c, s);
                    janelas.add(janela(centro, girarY(new Vec3(0.2, 0, 0), c, s), girarY(new Vec3(0, 0, 0.1), c, s),
                            BAIXO, LUZ_JANELA_QUENTE, COR_QUENTE, BRILHO_JANELA_BAIXO));
                }
            }
        }
        for (int f = 1; f <= 2; f++) {
            double raio = FAIXAS[f];
            int n = (int) (VOLTA * raio / 1.35);
            for (int i = 0; i < n; i++) {
                double ang = (i + 0.5) * VOLTA / n;
                double rel = ang % setor;
                if (Math.min(rel, setor - rel) * raio < 1.35) continue;
                int k = (int) (ang / setor);
                if (k % 2 == 1 && Math.abs(rel - setor / 2) * raio < 0.85) continue;
                Vec3 centro = polar(raio, ang, y);
                if (pertoDePropulsor(centro, 0.4)) continue;
                janelas.add(janela(centro, polar(0.2, ang + Math.PI / 2, 0), polar(0.08, ang, 0),
                        BAIXO, LUZ_JANELA_QUENTE, COR_QUENTE, BRILHO_JANELA_BAIXO));
            }
        }
        for (int i = 0; i < 32; i++) {
            double ang = (i + 0.5) * VOLTA / 32;
            janelas.add(janela(polar(8.93, ang, 3.38), polar(0.18, ang + Math.PI / 2, 0), polar(0.09, ang, 0),
                    BAIXO, LUZ_JANELA_QUENTE, COR_QUENTE, BRILHO_JANELA_BAIXO));
        }
    }

    private static boolean pertoDePropulsor(Vec3 p, double folga) {
        for (int i = 0; i < DISTANCIAS_PROPULSOR.length; i++) {
            Vec3 c = polar(DISTANCIAS_PROPULSOR[i], (2 * i + 0.5) * VOLTA / SETORES, p.y);
            if (c.distanceTo(p) < RAIOS_PROPULSOR[i] + folga) return true;
        }
        return false;
    }

    /** Janelinha retangular: centro, meios eixos u e v e a direção para onde a luz vira. */
    private static Janela janela(Vec3 centro, Vec3 u, Vec3 v, Vec3 normal, int textura, int cor, float brilho) {
        List<Face> faces = new ArrayList<>(1);
        Vec3[] pontos = {centro.subtract(u).subtract(v), centro.add(u).subtract(v), centro.add(u).add(v), centro.subtract(u).add(v)};
        face(faces, textura, pontos, new float[]{0, 1, 1, 0}, new float[]{1, 1, 0, 0}, normal, INTEIRO);
        float raio = (float) Math.max(u.length(), v.length());
        return new Janela(faces, new LuzTela(centro, normal.normalize(), raio, cor, brilho, -1));
    }

    /** Greebles presos ao fundo do painel: nunca descem abaixo do plano da barriga. */
    private static void detalhesPainel(List<Face> malha, Random r, double r0, double r1, double a0, double a1,
                                       double recuo0, double recuo1) {
        int quantos = 2 + r.nextInt(4);
        for (int i = 0; i < quantos; i++) {
            int tipo = r.nextInt(6);
            double lr;
            double lt;
            switch (tipo) {
                case 1 -> { lr = 2.5 + r.nextDouble() * 3.0; lt = 1.3; }
                case 2 -> { lr = 1.4 + r.nextDouble() * 1.2; lt = 1.0 + r.nextDouble() * 1.0; }
                case 3 -> { lr = 1.8 + r.nextDouble() * 1.8; lt = 1.4 + r.nextDouble() * 1.6; }
                case 4 -> { lr = 0.9; lt = 2.0 + r.nextDouble() * 2.5; }
                default -> { lr = 0.7 + r.nextDouble() * 1.6; lt = 0.7 + r.nextDouble() * 1.6; }
            }
            double rMin = r0 + lr / 2 + 0.15;
            double rMax = r1 - lr / 2 - 0.15;
            if (rMax <= rMin) continue;
            double rr = rMin + r.nextDouble() * (rMax - rMin);
            double aMin = a0 + (recuo0 + lt / 2 + 0.15) / rr;
            double aMax = a1 - (recuo1 + lt / 2 + 0.15) / rr;
            if (aMax <= aMin) continue;
            double rumo = aMin + r.nextDouble() * (aMax - aMin);

            List<Face> local = new ArrayList<>();
            double y = Y_PAINEL;
            switch (tipo) {
                case 1 -> {
                    // Dois ou três tubos paralelos, no sentido do raio
                    int n = 2 + r.nextInt(2);
                    for (int t = 0; t < n; t++) {
                        double z = -lt / 2 + 0.2 + t * (lt - 0.4) / Math.max(1, n - 1);
                        caixa(local, retangulo(-lr / 2, z - 0.14, lr / 2, z + 0.14), y, y - 0.28, 0.05, TUBO, TUBO);
                    }
                }
                case 2 -> caixa(local, retangulo(-lr / 2, -lt / 2, lr / 2, lt / 2), y, y - 0.07, 0.03, CHANFRO, GRADE);
                case 3 -> {
                    caixa(local, retangulo(-lr / 2, -lt / 2, lr / 2, lt / 2), y, y - 0.1, 0.04, CHANFRO, MAQUINA);
                    double m = 0.25 + r.nextDouble() * 0.3;
                    caixa(local, retangulo(-m, -m, m, m), y - 0.1, y - 0.32 - r.nextDouble() * 0.15, 0.08, CHANFRO, PAINEL);
                }
                case 4 -> caixa(local, retangulo(-0.17, -lt / 2, 0.17, lt / 2), y, y - 0.3, 0.05, TUBO, TUBO);
                case 5 -> {
                    // Aglomerado de caixinhas
                    for (int t = 0; t < 3; t++) {
                        double cx = (r.nextDouble() - 0.5) * (lr - 0.4);
                        double cz = (r.nextDouble() - 0.5) * (lt - 0.4);
                        double m = 0.15 + r.nextDouble() * 0.2;
                        caixa(local, retangulo(cx - m, cz - m, cx + m, cz + m), y, y - 0.15 - r.nextDouble() * 0.3, 0.05, CHANFRO, MAQUINA);
                    }
                }
                default -> caixa(local, retangulo(-lr / 2, -lt / 2, lr / 2, lt / 2), y, y - 0.15 - r.nextDouble() * 0.3,
                        0.12, CHANFRO, MAQUINA);
            }
            colocar(malha, local, rumo, polar(rr, rumo, 0.0));
        }
    }

    /** Abertura circular com anéis concêntricos; o núcleo brilhante fica no fundo, em Y_EMISSOR. */
    private static void abertura(List<Face> malha, List<Face> nucleo) {
        perfil(malha, ABERTURA, TEXTURAS_ABERTURA);
        // Fundo escuro do núcleo atrás do brilho, para o céu não aparecer através da luz aditiva.
        prato(malha, circulo(Vec3.ZERO, FormaOvni.RAIO_NUCLEO, FormaOvni.Y_EMISSOR + 0.02, LADOS), PAINEL, BAIXO, null);
        pratoLuz(nucleo, circulo(Vec3.ZERO, FormaOvni.RAIO_NUCLEO, FormaOvni.Y_EMISSOR, LADOS), LUZ_NUCLEO);
        // Anel fino no patamar de fora e garras em volta do anel saliente.
        arco(malha, 7.38, 7.62, 0.0, VOLTA, 4.45, 4.6, TUBO, -1, NERVURA);
        for (int i = 0; i < 16; i++) {
            double rumo = (i + 0.5) * VOLTA / 16;
            List<Face> local = new ArrayList<>();
            caixa(local, retangulo(7.25, -0.22, 7.75, 0.22), 4.6, 4.38, 0.06, CHANFRO, MAQUINA);
            colocar(malha, local, rumo, Vec3.ZERO);
        }
    }

    /**
     * Seis anéis grandes de propulsor, nos setores entre nervuras, com raio e posição desiguais. Cada um
     * tem uma carcaça saliente, palhetas e um cubo na frente de um fundo que brilha fraco.
     */
    private static void propulsores(List<Face> malha, List<Propulsor> propulsores) {
        for (int i = 0; i < DISTANCIAS_PROPULSOR.length; i++) {
            double rumo = (2 * i + 0.5) * VOLTA / SETORES;
            double R = RAIOS_PROPULSOR[i];
            double dentro = R - 0.8;
            double yBoca = 2.6;
            double yFundo = 3.7;
            List<Face> local = new ArrayList<>();
            List<Face> luzLocal = new ArrayList<>();
            ligar(local, circulo(Vec3.ZERO, R, Y_PAINEL, LADOS_PEQUENO), circulo(Vec3.ZERO, R, 2.9, LADOS_PEQUENO), TUBO,
                    c -> horizontal(c), true);
            ligar(local, circulo(Vec3.ZERO, R, 2.9, LADOS_PEQUENO), circulo(Vec3.ZERO, R - 0.35, yBoca, LADOS_PEQUENO), CHANFRO,
                    c -> horizontal(c).add(0, -1, 0), true);
            ligar(local, circulo(Vec3.ZERO, R - 0.35, yBoca, LADOS_PEQUENO), circulo(Vec3.ZERO, dentro, yBoca, LADOS_PEQUENO), NERVURA,
                    c -> BAIXO, true);
            ligar(local, circulo(Vec3.ZERO, dentro, yBoca, LADOS_PEQUENO), circulo(Vec3.ZERO, dentro, yFundo, LADOS_PEQUENO), TUBO,
                    c -> horizontal(c).scale(-1.0), true);
            prato(local, circulo(Vec3.ZERO, dentro, yFundo + 0.02, LADOS_PEQUENO), PAINEL, BAIXO, null);
            pratoLuz(luzLocal, circulo(Vec3.ZERO, dentro, yFundo, LADOS_PEQUENO), LUZ_PROPULSOR);
            // Anel interno, palhetas e cubo central, na frente do brilho
            arco(local, dentro * 0.5, dentro * 0.5 + 0.22, 0.0, VOLTA, yFundo - 0.32, yFundo, CHANFRO, -1, NERVURA);
            for (int p = 0; p < 8; p++) {
                List<Face> palheta = new ArrayList<>();
                prisma(palheta, naAltura(retangulo(0.5, -0.07, dentro, 0.07), yFundo),
                        naAltura(retangulo(0.55, -0.05, dentro, 0.05), yFundo - 0.22), CHANFRO, CHANFRO);
                colocar(local, palheta, p * VOLTA / 8 + 0.2, Vec3.ZERO);
            }
            caixa(local, circulo(Vec3.ZERO, 0.6, 0, 12), yFundo, yFundo - 0.75, 0.2, TUBO, MAQUINA);
            // Suportes na carcaça
            for (int s = 0; s < 4; s++) {
                List<Face> suporte = new ArrayList<>();
                caixa(suporte, retangulo(R - 0.1, -0.3, R + 0.45, 0.3), Y_PAINEL, 3.15, 0.15, CHANFRO, MAQUINA);
                colocar(local, suporte, s * VOLTA / 4 + VOLTA / 8, Vec3.ZERO);
            }
            Vec3 centro = polar(DISTANCIAS_PROPULSOR[i], rumo, 0.0);
            colocar(malha, local, rumo, centro);
            List<Face> luz = new ArrayList<>();
            colocar(luz, luzLocal, rumo, centro);
            propulsores.add(new Propulsor(List.copyOf(luz), new Vec3(centro.x, yFundo, centro.z), yBoca));
        }
    }

    /**
     * Borda de máquina: um anel blindado grosso feito de segmentos retos, com recortes retos entre eles,
     * sete garras largas e angulosas de tamanhos diferentes e poucas aletas grossas inclinadas para
     * baixo (nada aponta para cima). A fileira de janelinhas corre pela parede de fora do anel.
     */
    private static void borda(List<Face> malha, List<Janela> janelas, List<Janela> janelasBaixo) {
        Random r = new Random(0xB0D5L);
        List<double[]> cobertas = new ArrayList<>();
        for (double[] g : GARRAS) {
            double rumo = Math.toRadians(g[0]);
            double meia = (g[1] / 2 + 0.4) / 36.8;
            cobertas.add(new double[]{rumo - meia, rumo + meia});
            garra(malha, janelasBaixo, rumo, g[1], g[2], (int) g[3], g[4] > 0.5);
        }

        double a = 0.0;
        while (a < VOLTA - 1.0E-6) {
            double resto = VOLTA - a;
            double da = (6.0 + r.nextDouble() * 5.0) / 36.8;
            double recorte = (1.0 + r.nextDouble() * 0.6) / 36.8;
            // Fecha a volta com um recorte, sem deixar um segmento curto demais no fim.
            if (resto - da - recorte < 4.0 / 36.8) da = resto - recorte;
            double fora = 36.5 + r.nextDouble() * 0.6;
            double y0 = 4.55 + r.nextDouble() * 0.1;
            double y1 = 6.78 + r.nextDouble() * 0.14;
            segmento(malha, a, a + da, R_ANEL, fora, y0, y1, 0.45, BORDA, CASCO, BORDA);
            janelasDoSegmento(janelas, cobertas, a, a + da, fora, y0, y1);
            // Recorte reto: um degrau baixo e recuado entre dois segmentos.
            double b1 = Math.min(VOLTA, a + da + recorte);
            segmento(malha, a + da, b1, R_ANEL, 35.75, 4.9, 6.3, 0.2, CHANFRO, CHANFRO, CHANFRO);
            a = b1;
        }

        List<double[]> ocupadas = new ArrayList<>(cobertas);
        int feitas = 0;
        for (int tentativa = 0; tentativa < 60 && feitas < 8; tentativa++) {
            double rumo = r.nextDouble() * VOLTA;
            if (coberto(ocupadas, rumo, 1.6 / 36.8)) continue;
            aleta(malha, r, rumo);
            ocupadas.add(new double[]{rumo - 1.2 / 36.8, rumo + 1.2 / 36.8});
            feitas++;
        }
    }

    /** Se o ângulo cai numa das faixas (com folga), considerando a volta completa. */
    private static boolean coberto(List<double[]> faixas, double angulo, double folga) {
        for (double[] f : faixas) {
            double meio = (f[0] + f[1]) * 0.5;
            double d = Math.abs(Mth.wrapDegrees(Math.toDegrees(angulo - meio)));
            if (Math.toRadians(d) < (f[1] - f[0]) * 0.5 + folga) return true;
        }
        return false;
    }

    /**
     * Segmento reto do anel blindado entre os ângulos a0 e a1. O perfil (topo, chanfro, parede, chanfro,
     * fundo) é puxado em linha reta de um ângulo ao outro, então a parede de fora é plana.
     */
    private static void segmento(List<Face> malha, double a0, double a1, double r0, double r1, double y0, double y1,
                                 double c, int lados, int cima, int baixo) {
        double[][] perfil = {{r0, y1}, {r1 - c, y1}, {r1, y1 - c}, {r1, y0 + c}, {r1 - c, y0}, {r0, y0}};
        int[] texturas = {cima, CHANFRO, lados, CHANFRO, baixo};
        double meio = (a0 + a1) * 0.5;
        for (int i = 0; i + 1 < perfil.length; i++) {
            double[] p = perfil[i];
            double[] q = perfil[i + 1];
            Vec3[] pontos = {polar(p[0], a0, p[1]), polar(p[0], a1, p[1]), polar(q[0], a1, q[1]), polar(q[0], a0, q[1])};
            // Mesma regra do perfil: o trecho vira para (-dy, dr).
            Vec3 direcao = polar(-(q[1] - p[1]), meio, q[0] - p[0]);
            face(malha, texturas[i], pontos, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, direcao,
                    recorte(pontos[0].distanceTo(pontos[1]), pontos[0].distanceTo(pontos[3])));
        }
        tampaPerfil(malha, perfil, a0, new Vec3(Math.sin(a0), 0, -Math.cos(a0)), lados);
        tampaPerfil(malha, perfil, a1, new Vec3(-Math.sin(a1), 0, Math.cos(a1)), lados);
    }

    /** Tampa plana na ponta de um segmento: leque do perfil no plano vertical do ângulo dado. */
    private static void tampaPerfil(List<Face> malha, double[][] perfil, double angulo, Vec3 direcao, int textura) {
        double rMin = Double.MAX_VALUE;
        double rMax = -Double.MAX_VALUE;
        double yMin = Double.MAX_VALUE;
        double yMax = -Double.MAX_VALUE;
        double rc = 0.0;
        double yc = 0.0;
        for (double[] p : perfil) {
            rMin = Math.min(rMin, p[0]);
            rMax = Math.max(rMax, p[0]);
            yMin = Math.min(yMin, p[1]);
            yMax = Math.max(yMax, p[1]);
            rc += p[0] / perfil.length;
            yc += p[1] / perfil.length;
        }
        Recorte rec = recorte(rMax - rMin, yMax - yMin);
        for (int i = 0; i < perfil.length; i++) {
            double[][] canto = {{rc, yc}, perfil[i], perfil[(i + 1) % perfil.length], perfil[(i + 1) % perfil.length]};
            Vec3[] pontos = new Vec3[4];
            float[] u = new float[4];
            float[] v = new float[4];
            for (int j = 0; j < 4; j++) {
                pontos[j] = polar(canto[j][0], angulo, canto[j][1]);
                u[j] = (float) ((canto[j][0] - rMin) / (rMax - rMin));
                v[j] = (float) ((yMax - canto[j][1]) / (yMax - yMin));
            }
            face(malha, textura, pontos, u, v, direcao, rec);
        }
    }

    /** Janelinhas frias na parede plana de fora de um segmento, fora das garras. */
    private static void janelasDoSegmento(List<Janela> janelas, List<double[]> cobertas, double a0, double a1,
                                          double fora, double y0, double y1) {
        Vec3 p0 = polar(fora + 0.03, a0, 0.0);
        Vec3 p1 = polar(fora + 0.03, a1, 0.0);
        double comprimento = p0.distanceTo(p1);
        Vec3 direcao = p1.subtract(p0).normalize();
        Vec3 normal = polar(1.0, (a0 + a1) * 0.5, 0.0);
        double y = (y0 + y1) * 0.5 + 0.08;
        int n = (int) ((comprimento - 1.0) / 1.3);
        double inicio = (comprimento - (n - 1) * 1.3) * 0.5;
        for (int i = 0; i < n; i++) {
            Vec3 c = p0.add(direcao.scale(inicio + i * 1.3)).add(0.0, y, 0.0);
            if (coberto(cobertas, Math.atan2(c.z, c.x), 0.0)) continue;
            janelas.add(janela(c, direcao.scale(0.22), new Vec3(0, 0.11, 0), normal, LUZ_JANELA, COR_FRIA, BRILHO_JANELA));
        }
    }

    /**
     * Garra larga e angulosa saindo do anel: cunha achatada, mais grossa na raiz, com uma segunda chapa
     * por cima e duas fileiras de janelinhas âmbar embaixo. A raiz fica enterrada no anel.
     */
    private static void garra(List<Face> malha, List<Janela> janelas, double rumo, double w, double l, int forma,
                              boolean espelhada) {
        double m = espelhada ? -1.0 : 1.0;
        double[][] contorno = forma == 0
                ? new double[][]{{0, -w / 2}, {l - 2.2, -w / 2}, {l, -w / 2 + 1.6}, {l, w * 0.1}, {l - 1.4, w / 2}, {0, w / 2}}
                : new double[][]{{0, -w / 2}, {l - 1.0, -w / 2 + 0.6}, {l, -w * 0.2}, {l - 0.4, w * 0.25}, {l - 2.6, w / 2}, {0, w / 2}};
        double topo0 = 7.05;
        double topo1 = 6.25;
        double base0 = 4.55;
        double base1 = 5.25;
        List<Face> local = new ArrayList<>();
        cunha(local, contorno, 1.0, 0.0, 0.0, m, l, topo0, topo1, base0, base1, BORDA, CASCO, BORDA);
        // Segunda chapa por cima, menor, um pouco mais alta.
        double cx = 0.0;
        for (double[] p : contorno) cx += p[0] / contorno.length;
        cunha(local, contorno, 0.62, cx, 0.0, m, l, topo0 + 0.28, topo1 + 0.28, topo0 - 0.05, topo1 - 0.05, CHANFRO, MAQUINA, -1);
        Vec3 posicao = polar(R_GARRA, rumo, 0.0);
        colocar(malha, local, rumo, posicao);

        double c = Math.cos(rumo);
        double s = Math.sin(rumo);
        double inclinacao = (base1 - base0) / l;
        Vec3 normal = girarY(new Vec3(inclinacao, -1.0, 0.0).normalize(), c, s);
        for (int lado = -1; lado <= 1; lado += 2) {
            for (double x = 1.0; x < l - 1.6; x += 1.1) {
                Vec3 centro = girarY(new Vec3(x, base0 + inclinacao * x - 0.03, lado * w * 0.2), c, s).add(posicao);
                janelas.add(janela(centro, girarY(new Vec3(0.2, 0.2 * inclinacao, 0.0), c, s), girarY(new Vec3(0, 0, 0.09), c, s),
                        normal, LUZ_JANELA_QUENTE, COR_QUENTE, BRILHO_JANELA_BAIXO));
            }
        }
    }

    /**
     * Cunha: o contorno (x para fora, z na tangente), escalado em volta de (cx, cz) e espelhado em z por m,
     * com topo e base inclinados de y0 (x = 0) a y1 (x = l). Laterais, topo e, se {@code baixo} não é -1, a base.
     */
    private static void cunha(List<Face> malha, double[][] contorno, double escala, double cx, double cz, double m,
                              double l, double topo0, double topo1, double base0, double base1, int lados, int cima,
                              int baixo) {
        List<Vec3> topo = new ArrayList<>();
        List<Vec3> base = new ArrayList<>();
        for (double[] p : contorno) {
            double x = cx + (p[0] - cx) * escala;
            double z = (cz + (p[1] - cz) * escala) * m;
            double t = x / l;
            topo.add(new Vec3(x, Mth.lerp(t, topo0, topo1), z));
            base.add(new Vec3(x, Mth.lerp(t, base0, base1), z));
        }
        Vec3 c = centro(base);
        ligar(malha, topo, base, lados, f -> new Vec3(f.x - c.x, 0, f.z - c.z), true);
        prato(malha, topo, cima, CIMA, null);
        if (baixo >= 0) prato(malha, base, baixo, BAIXO, null);
    }

    /** Aleta grossa e curta, sempre inclinada para baixo, presa à parede do anel. */
    private static void aleta(List<Face> malha, Random r, double rumo) {
        double l = 1.4 + r.nextDouble() * 1.0;
        double w = 1.4 + r.nextDouble() * 0.8;
        double t = 0.45 + r.nextDouble() * 0.25;
        double inclinacao = -(0.1 + r.nextDouble() * 0.25);
        double raiz = -0.8;
        List<Vec3> contorno = List.of(new Vec3(raiz, 0, -w / 2), new Vec3(l, 0, -w / 2), new Vec3(l * 0.6, 0, w / 2),
                new Vec3(raiz, 0, w / 2));
        List<Face> local = new ArrayList<>();
        bloco(local, contorno, -t / 2, t / 2, CHANFRO, BORDA, NERVURA);
        double ci = Math.cos(inclinacao);
        double si = Math.sin(inclinacao);
        double cr = Math.cos(rumo);
        double sr = Math.sin(rumo);
        UnaryOperator<Vec3> giro = p -> girarY(new Vec3(p.x * ci - p.y * si, p.x * si + p.y * ci, p.z), cr, sr);
        colocar(malha, local, giro, polar(36.5, rumo, 5.0));
    }

    /**
     * Quatro estruturas penduradas em pontos diferentes das nervuras: uma torre em degraus, um mastro de
     * antena com travessas, um módulo sextavado com uma lente fraca e um grupo de mastros com prato.
     */
    private static void penduradas(List<Face> malha, List<Face> lentes) {
        // Torre
        List<Face> torre = new ArrayList<>();
        caixa(torre, circulo(Vec3.ZERO, 2.1, 0, 8), Y_VENTRE, 2.7, 0.25, CHANFRO, MAQUINA);
        bloco(torre, retangulo(-1.3, -1.3, 1.3, 1.3), 1.5, 2.72, NERVURA, -1, PAINEL);
        bloco(torre, retangulo(-0.45, 1.3, 0.45, 1.95), 1.9, 2.6, CHANFRO, -1, MAQUINA);
        bloco(torre, retangulo(-0.6, -2.05, 0.3, -1.3), 2.0, 2.65, CHANFRO, -1, GRADE);
        caixa(torre, circulo(Vec3.ZERO, 0.8, 0, 16), 1.5, 0.7, 0.15, TUBO, CHANFRO);
        bloco(torre, retangulo(-0.12, -0.12, 0.12, 0.12), 0.05, 0.72, NERVURA, -1, NERVURA);
        colocar(malha, torre, Math.toRadians(210.0), polar(13.0, Math.toRadians(210.0), 0.0));

        // Mastro de antena com travessas
        List<Face> antena = new ArrayList<>();
        caixa(antena, retangulo(-1.0, -1.0, 1.0, 1.0), Y_VENTRE, 3.45, 0.22, CHANFRO, MAQUINA);
        bloco(antena, retangulo(-0.25, -0.25, 0.25, 0.25), 0.4, 3.46, NERVURA, -1, CHANFRO);
        double[][] travessas = {{2.9, 3.6}, {2.1, 2.6}, {1.3, 1.6}};
        for (double[] t : travessas) {
            bloco(antena, retangulo(-0.11, -t[1] / 2, 0.11, t[1] / 2), t[0] - 0.14, t[0], NERVURA, CHANFRO, CHANFRO);
        }
        colocar(malha, antena, Math.toRadians(90.0), polar(27.5, Math.toRadians(90.0), 0.0));

        // Módulo sextavado com lente
        List<Face> modulo = new ArrayList<>();
        List<Face> lenteLocal = new ArrayList<>();
        bloco(modulo, circulo(Vec3.ZERO, 0.7, 0, 8), 3.08, Y_VENTRE, TUBO, -1, -1);
        bloco(modulo, circulo(Vec3.ZERO, 2.3, 0, 6), 2.0, 3.1, CHANFRO, MAQUINA, -1);
        caixa(modulo, circulo(Vec3.ZERO, 2.3, 0, 6), 2.0, 1.2, 0.9, PAINEL, CHANFRO);
        pratoLuz(lenteLocal, circulo(Vec3.ZERO, 0.45, 1.18, 16), LUZ_LENTE);
        colocar(malha, modulo, Math.toRadians(330.0), polar(15.5, Math.toRadians(330.0), 0.0));
        colocar(lentes, lenteLocal, Math.toRadians(330.0), polar(15.5, Math.toRadians(330.0), 0.0));

        // Grupo de mastros com um prato
        List<Face> grupo = new ArrayList<>();
        caixa(grupo, retangulo(-1.2, -1.6, 1.2, 1.6), Y_VENTRE, 3.4, 0.25, CHANFRO, MAQUINA);
        bloco(grupo, retangulo(-0.15, -0.95, 0.15, -0.65), 1.4, 3.42, NERVURA, -1, CHANFRO);
        bloco(grupo, retangulo(0.29, 0.49, 0.51, 0.71), 2.7, 3.42, NERVURA, -1, CHANFRO);
        bloco(grupo, retangulo(-0.59, 0.11, -0.41, 0.29), 2.3, 3.42, NERVURA, -1, CHANFRO);
        Vec3 c = new Vec3(0, 0, -0.8);
        ligar(grupo, circulo(c, 1.3, 2.05, 16), circulo(c, 0.25, 1.75, 16), CHANFRO, f -> BAIXO, true);
        ligar(grupo, circulo(c, 1.3, 2.08, 16), circulo(c, 0.25, 1.85, 16), MAQUINA, f -> CIMA, true);
        colocar(malha, grupo, Math.toRadians(150.0), polar(30.0, Math.toRadians(150.0), 0.0));
    }

    // ---------- Construção da malha ----------

    /** Revolução de um perfil (raio, altura); cada trecho vira para (-dy, dr). */
    private static void perfil(List<Face> malha, double[][] pontos, int[] texturas) {
        for (int i = 0; i + 1 < pontos.length; i++) {
            double[] a = pontos[i];
            double[] b = pontos[i + 1];
            final double nr = -(b[1] - a[1]);
            final double ny = b[0] - a[0];
            ligar(malha, circulo(Vec3.ZERO, a[0], a[1], LADOS), circulo(Vec3.ZERO, b[0], b[1], LADOS), texturas[i],
                    c -> horizontal(c).normalize().scale(nr).add(0, ny, 0), true);
        }
    }

    /**
     * Faixa curva entre os raios r0 e r1, de a0 a a1 e de y0 a y1 (y0 &lt; y1). Paredes de fora e de dentro,
     * pontas, e as tampas de cima e de baixo quando a textura delas não é -1.
     */
    private static void arco(List<Face> malha, double r0, double r1, double a0, double a1, double y0, double y1,
                             int lados, int cima, int baixo) {
        int passos = Math.max(1, (int) Math.ceil(Math.abs(a1 - a0) / (VOLTA / LADOS)));
        List<Vec3> fora0 = arcoPontos(r1, a0, a1, y0, passos);
        List<Vec3> fora1 = arcoPontos(r1, a0, a1, y1, passos);
        List<Vec3> dentro0 = arcoPontos(r0, a0, a1, y0, passos);
        List<Vec3> dentro1 = arcoPontos(r0, a0, a1, y1, passos);
        ligar(malha, fora1, fora0, lados, c -> horizontal(c), false);
        ligar(malha, dentro1, dentro0, lados, c -> horizontal(c).scale(-1.0), false);
        if (cima >= 0) ligar(malha, fora1, dentro1, cima, c -> CIMA, false);
        if (baixo >= 0) ligar(malha, fora0, dentro0, baixo, c -> BAIXO, false);
        if (a1 - a0 < VOLTA - 1.0E-6) {
            tampaArco(malha, fora0.get(0), fora1.get(0), dentro1.get(0), dentro0.get(0), lados,
                    new Vec3(Math.sin(a0), 0, -Math.cos(a0)));
            tampaArco(malha, fora0.get(passos), fora1.get(passos), dentro1.get(passos), dentro0.get(passos), lados,
                    new Vec3(-Math.sin(a1), 0, Math.cos(a1)));
        }
    }

    private static void tampaArco(List<Face> malha, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int textura, Vec3 direcao) {
        Vec3[] pontos = {a, b, c, d};
        face(malha, textura, pontos, new float[]{0, 0, 1, 1}, new float[]{1, 0, 0, 1}, direcao,
                recorte(a.distanceTo(d), a.distanceTo(b)));
    }

    private static List<Vec3> arcoPontos(double raio, double a0, double a1, double y, int passos) {
        List<Vec3> pontos = new ArrayList<>(passos + 1);
        for (int i = 0; i <= passos; i++) pontos.add(polar(raio, Mth.lerp(i / (double) passos, a0, a1), y));
        return pontos;
    }

    /**
     * Setor de coroa: arco externo de a0 a a1, depois o interno de volta. Os recuos estão em blocos;
     * os laterais viram ângulo em cada raio, para a borda do furo ficar paralela à nervura.
     */
    private static List<Vec3> setor(double r0, double r1, double a0, double a1, double y, double recuoDentro,
                                    double recuoFora, double recuoA0, double recuoA1, int passos) {
        List<Vec3> pontos = new ArrayList<>(2 * passos + 2);
        double rf = r1 - recuoFora;
        double rd = r0 + recuoDentro;
        for (int i = 0; i <= passos; i++) {
            pontos.add(polar(rf, Mth.lerp(i / (double) passos, a0 + recuoA0 / rf, a1 - recuoA1 / rf), y));
        }
        for (int i = passos; i >= 0; i--) {
            pontos.add(polar(rd, Mth.lerp(i / (double) passos, a0 + recuoA0 / rd, a1 - recuoA1 / rd), y));
        }
        return pontos;
    }

    /**
     * Bloco preso ao casco em yFixo e saliente até yPonta. A tampa recua {@code chanfro} blocos
     * na direção do centro, deixando as laterais inclinadas.
     */
    private static void caixa(List<Face> malha, List<Vec3> contorno, double yFixo, double yPonta, double chanfro,
                              int lados, int tampa) {
        Vec3 c = centro(contorno);
        List<Vec3> topo = contorno.stream().map(p -> {
            Vec3 recuo = new Vec3(c.x - p.x, 0, c.z - p.z);
            double d = recuo.length();
            Vec3 q = d > 1.0E-6 ? p.add(recuo.scale(Math.min(chanfro, d * 0.5) / d)) : p;
            return new Vec3(q.x, yPonta, q.z);
        }).toList();
        prisma(malha, naAltura(contorno, yFixo), topo, lados, tampa);
    }

    /** Laterais entre dois contornos (viradas para fora do centro da base) e a tampa no segundo. */
    private static void prisma(List<Face> malha, List<Vec3> base, List<Vec3> ponta, int lados, int tampa) {
        Vec3 c = centro(base);
        ligar(malha, base, ponta, lados, f -> new Vec3(f.x - c.x, 0, f.z - c.z), true);
        prato(malha, ponta, tampa, ponta.get(0).y < base.get(0).y ? BAIXO : CIMA, null);
    }

    /** Peça solta de y0 a y1, com tampas em cima e embaixo quando a textura não é -1. */
    private static void bloco(List<Face> malha, List<Vec3> contorno, double y0, double y1, int lados, int cima, int baixo) {
        Vec3 c = centro(contorno);
        ligar(malha, naAltura(contorno, y1), naAltura(contorno, y0), lados, f -> new Vec3(f.x - c.x, 0, f.z - c.z), true);
        if (cima >= 0) prato(malha, naAltura(contorno, y1), cima, CIMA, null);
        if (baixo >= 0) prato(malha, naAltura(contorno, y0), baixo, BAIXO, null);
    }

    /** Gira as faces montadas em coordenadas locais (x para fora, z na tangente) e as leva até a posição. */
    private static void colocar(List<Face> destino, List<Face> local, double rumo, Vec3 posicao) {
        double c = Math.cos(rumo);
        double s = Math.sin(rumo);
        colocar(destino, local, p -> girarY(p, c, s), posicao);
    }

    private static void colocar(List<Face> destino, List<Face> local, UnaryOperator<Vec3> giro, Vec3 posicao) {
        for (Face f : local) {
            Vec3[] pontos = new Vec3[f.pontos().length];
            for (int i = 0; i < pontos.length; i++) pontos[i] = giro.apply(f.pontos()[i]).add(posicao);
            destino.add(new Face(pontos, f.u(), f.v(), giro.apply(f.normal())));
        }
    }

    /** Rotação própria em torno de y: leva +x para (cos, 0, sen) e +z para (-sen, 0, cos). */
    private static Vec3 girarY(Vec3 p, double c, double s) {
        return new Vec3(p.x * c - p.z * s, p.y, p.x * s + p.z * c);
    }

    private static Vec3 polar(double raio, double angulo, double y) {
        return new Vec3(Math.cos(angulo) * raio, y, Math.sin(angulo) * raio);
    }

    private static Vec3 horizontal(Vec3 p) {
        return new Vec3(p.x, 0, p.z);
    }

    private static List<Vec3> retangulo(double x0, double z0, double x1, double z1) {
        return List.of(new Vec3(x0, 0, z0), new Vec3(x1, 0, z0), new Vec3(x1, 0, z1), new Vec3(x0, 0, z1));
    }

    private static List<Vec3> naAltura(List<Vec3> pontos, double y) {
        return pontos.stream().map(p -> new Vec3(p.x, y, p.z)).toList();
    }

    private static Vec3 centro(List<Vec3> pontos) {
        Vec3 c = Vec3.ZERO;
        for (Vec3 p : pontos) c = c.add(p);
        return c.scale(1.0 / pontos.size());
    }

    private static Vec3 centro(Vec3[] pontos) {
        return centro(List.of(pontos));
    }

    private static List<Vec3> circulo(Vec3 centro, double raio, double y, int lados) {
        List<Vec3> pontos = new ArrayList<>(lados);
        for (int i = 0; i < lados; i++) {
            double a = i * VOLTA / lados;
            pontos.add(new Vec3(centro.x + Math.cos(a) * raio, y, centro.z + Math.sin(a) * raio));
        }
        return pontos;
    }

    /**
     * Liga dois contornos com quads, virando cada um para {@code direcao}. Em um contorno fechado, o
     * último ponto liga ao primeiro.
     */
    private static void ligar(List<Face> malha, List<Vec3> a, List<Vec3> b, int textura, Function<Vec3, Vec3> direcao,
                              boolean fechado) {
        int n = a.size();
        int quads = fechado ? n : n - 1;
        for (int i = 0; i < quads; i++) {
            int j = (i + 1) % n;
            Vec3[] p = {a.get(i), a.get(j), b.get(j), b.get(i)};
            double largura = (p[0].distanceTo(p[1]) + p[3].distanceTo(p[2])) * 0.5;
            double altura = (p[0].distanceTo(p[3]) + p[1].distanceTo(p[2])) * 0.5;
            face(malha, textura, p, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, direcao.apply(centro(p)),
                    recorte(largura, altura));
        }
    }

    /** Leque a partir do centro. Um recorte só para o prato inteiro, para a textura não emendar. */
    private static void prato(List<Face> malha, List<Vec3> borda, int textura, Vec3 direcao, Recorte recorte) {
        Vec3 c = centro(borda);
        double raio = 0.0;
        for (Vec3 p : borda) raio = Math.max(raio, Math.hypot(p.x - c.x, p.z - c.z));
        if (raio < 1.0E-6) return;
        Recorte r = recorte != null ? recorte : recorte(2.0 * raio, 2.0 * raio);
        // O buffer de entidades recebe quads; cada setor triangular duplica o último vértice.
        for (int i = 0; i < borda.size(); i++) {
            Vec3 a = borda.get(i);
            Vec3 b = borda.get((i + 1) % borda.size());
            Vec3[] pontos = {c, a, b, b};
            float[] u = new float[4];
            float[] v = new float[4];
            for (int j = 0; j < 4; j++) {
                u[j] = (float) (0.5 + (pontos[j].x - c.x) / (2.0 * raio));
                v[j] = (float) (0.5 + (pontos[j].z - c.z) / (2.0 * raio));
            }
            face(malha, textura, pontos, u, v, direcao, r);
        }
    }

    /** Luz redonda virada para baixo, com a célula inteira do atlas de brilho. */
    private static void pratoLuz(List<Face> malha, List<Vec3> borda, int textura) {
        prato(malha, borda, textura, BAIXO, INTEIRO);
    }

    /** Faixa de luz entre dois contornos fechados: U corre ao longo, V vai de {@code a} (0) a {@code b} (1). */
    private static void ligarLuz(List<Face> malha, List<Vec3> a, List<Vec3> b, int textura, Vec3 direcao) {
        int n = a.size();
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            Vec3[] p = {a.get(i), a.get(j), b.get(j), b.get(i)};
            face(malha, textura, p, new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, direcao, INTEIRO);
        }
    }

    private static Recorte recorte(double largura, double altura) {
        float w = (float) Mth.clamp(largura / BLOCOS_POR_CELULA, 0.03, 1.0);
        float h = (float) Mth.clamp(altura / BLOCOS_POR_CELULA, 0.03, 1.0);
        return new Recorte(SORTEIO.nextFloat() * (1.0F - w), SORTEIO.nextFloat() * (1.0F - h), w, h);
    }

    private static void face(List<Face> malha, int textura, Vec3[] pontos, float[] u, float[] v, Vec3 direcao,
                             Recorte recorte) {
        Vec3 normal = normal(pontos);
        if (normal == null) return;
        if (direcao != null && normal.dot(direcao) < 0.0) {
            // Inverte a ordem para a frente da face apontar para a direção pedida.
            for (int i = 0, j = pontos.length - 1; i < j; i++, j--) {
                Vec3 p = pontos[i];
                pontos[i] = pontos[j];
                pontos[j] = p;
                float t = u[i];
                u[i] = u[j];
                u[j] = t;
                t = v[i];
                v[i] = v[j];
                v[j] = t;
            }
            normal = normal.scale(-1.0);
        }
        float cantoU = (textura % COLUNAS) / (float) COLUNAS + MARGEM_U;
        float cantoV = (textura / COLUNAS) / (float) LINHAS + MARGEM_V;
        float larguraCelula = 1.0F / COLUNAS - 2.0F * MARGEM_U;
        float alturaCelula = 1.0F / LINHAS - 2.0F * MARGEM_V;
        for (int i = 0; i < pontos.length; i++) {
            u[i] = cantoU + (recorte.u0() + u[i] * recorte.largura()) * larguraCelula;
            v[i] = cantoV + (recorte.v0() + v[i] * recorte.altura()) * alturaCelula;
        }
        malha.add(new Face(pontos, u, v, normal));
    }

    /** Normal de Newell: funciona também em quads que viraram triângulo. Null se a face não tem área. */
    private static Vec3 normal(Vec3[] pontos) {
        double nx = 0.0;
        double ny = 0.0;
        double nz = 0.0;
        for (int i = 0; i < pontos.length; i++) {
            Vec3 a = pontos[i];
            Vec3 b = pontos[(i + 1) % pontos.length];
            nx += (a.y - b.y) * (a.z + b.z);
            ny += (a.z - b.z) * (a.x + b.x);
            nz += (a.x - b.x) * (a.y + b.y);
        }
        double tamanho = Math.sqrt(nx * nx + ny * ny + nz * nz);
        return tamanho < 1.0E-9 ? null : new Vec3(nx / tamanho, ny / tamanho, nz / tamanho);
    }
}
