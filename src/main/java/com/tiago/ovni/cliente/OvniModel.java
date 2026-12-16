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
 * Malha fixa do disco, nas medidas de {@link FormaOvni.Modelo} (o renderizador amplia por {@link FormaOvni#ESCALA}). O casco usa as oito células de {@code ovni.png} (grade 4 x 2) e as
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
    // Célula 0 (janela fria) fica no atlas, mas a nave atual não usa mais.
    private static final int LUZ_NUCLEO = 1;
    private static final int LUZ_PROPULSOR = 2;
    private static final int LUZ_LENTE = 3;
    private static final int LUZ_AMBAR = 4;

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

    private static final double Y_VENTRE = FormaOvni.Modelo.Y_VENTRE;
    /** Fundo dos painéis rebaixados da barriga. */
    private static final double Y_PAINEL = 4.5;
    private static final double R_VENTRE = 31.5;
    private static final double R_BORDA = FormaOvni.Modelo.RAIO;
    /** Faixas radiais dos painéis da barriga. */
    private static final double[] FAIXAS = {FormaOvni.Modelo.RAIO_ABERTURA, 16.1, 23.7, R_VENTRE};
    private static final int SETORES = 12;
    private static final double MEIA_NERVURA = 0.9;
    private static final double MEIA_SECUNDARIA = 0.45;
    private static final double MOLDURA = 0.45;
    /** Poucas luzes: luzinhas âmbar bem fracas na borda e propulsores com brilho baixo, sem pulso chamativo. */
    private static final float BRILHO_AMBAR = 0.12F;
    private static final float BRILHO_PROPULSOR = 0.30F;
    private static final float BRILHO_NUCLEO = 0.22F;
    /** Quantas luzinhas âmbar ficam na borda, e quantas delas apagam de vez em quando. */
    private static final int LUZES_AMBAR = 7;
    private static final int PISCANTES_AMBAR = 2;
    /** Cor dos pontos desenhados na tela (EfeitosFuga), igual à das texturas de brilho. */
    private static final int COR_PROPULSOR = 0xA0CDFF;
    private static final int COR_NUCLEO = 0xDAEFFF;

    /**
     * Corte do casco por revolução (raio, altura), do topo para a borda e daí para a barriga. Nesta
     * ordem, a face de cada trecho vira para (-dy, dr), ou seja, sempre para fora do casco.
     */
    private static final double[][] PERFIL = {
            {5.0, 10.62}, {11.6, 10.0}, {12.0, 9.45}, {18.6, 9.2}, {19.0, 8.6}, {25.6, 8.3}, {26.0, 7.7},
            {32.5, 7.3}, {R_BORDA, FormaOvni.Modelo.Y_BORDA_CIMA}, {R_BORDA, FormaOvni.Modelo.Y_BORDA_BAIXO}, {R_VENTRE, Y_VENTRE}};
    private static final int[] TEXTURAS_PERFIL = {CASCO, CHANFRO, CASCO, CHANFRO, CASCO, CHANFRO, CASCO, CHANFRO, BORDA, BORDA};
    /** Abertura central: lábio saliente, anéis concêntricos subindo para dentro do casco e o núcleo. */
    private static final double[][] ABERTURA = {
            {9.25, Y_VENTRE}, {9.25, 3.4}, {8.6, 3.4}, {8.6, 4.4}, {7.8, 4.6}, {7.2, 4.6}, {7.2, 4.3}, {6.7, 4.3},
            {6.7, 5.0}, {6.2, 5.0}, {6.2, 6.0}, {4.1, 6.0}, {4.1, FormaOvni.Modelo.Y_EMISSOR}, {FormaOvni.Modelo.RAIO_NUCLEO, FormaOvni.Modelo.Y_EMISSOR}};
    private static final int[] TEXTURAS_ABERTURA = {CHANFRO, TUBO, CHANFRO, CHANFRO, TUBO, CHANFRO, NERVURA, CHANFRO,
            GRADE, TUBO, PAINEL, TUBO, CHANFRO};

    /** Sorteia os recortes de textura. Semente fixa: a nave é sempre igual. */
    private static final Random SORTEIO = new Random(0x0D15C0L);

    private static final List<Face> NAVE;
    private static final List<Face> JANELAS;
    private static final List<List<Face>> PISCANTES;
    /** Lente do módulo pendurado: fica apagada (só o fundo escuro aparece), para sobrar pouca luz. */
    private static final List<Face> LENTES;
    private static final List<Face> NUCLEO;
    private static final List<Propulsor> PROPULSORES;
    private static final List<Face> LUZ_PROPULSORES;
    private static final List<PontoLuz> PONTOS_DE_LUZ;
    private static final List<LuzTela> LUZES_TELA;

    /** Um ponto de luz da barriga, na boca do propulsor, para os halos da carga na GUI. */
    record PontoLuz(Vec3 centro, float raio) {}

    /**
     * Uma luz desenhada também na camada da tela quando há shader: só os propulsores e o núcleo.
     * {@code nucleo} diz se o brilho segue o feixe (núcleo) ou o respiro (propulsor).
     */
    record LuzTela(Vec3 posicao, Vec3 normal, float raio, int cor, boolean nucleo) {}

    private record Propulsor(List<Face> luz, Vec3 fundo, double yBoca) {}

    private record Recorte(float u0, float v0, float largura, float altura) {}

    private record Face(Vec3[] pontos, float[] u, float[] v, Vec3 normal) {}

    static {
        List<Face> casco = new ArrayList<>();
        List<Face> janelas = new ArrayList<>();
        List<List<Face>> piscantes = new ArrayList<>();
        List<Face> lentes = new ArrayList<>();
        List<Face> nucleo = new ArrayList<>();
        List<Propulsor> propulsores = new ArrayList<>();

        perfil(casco, PERFIL, TEXTURAS_PERFIL);
        dorso(casco);
        ventre(casco);
        abertura(casco, nucleo);
        propulsores(casco, propulsores);
        borda(casco, janelas, piscantes);
        penduradas(casco, lentes);

        NAVE = List.copyOf(casco);
        JANELAS = List.copyOf(janelas);
        PISCANTES = List.copyOf(piscantes);
        LENTES = List.copyOf(lentes);
        NUCLEO = List.copyOf(nucleo);
        PROPULSORES = List.copyOf(propulsores);
        List<Face> luzPropulsores = new ArrayList<>();
        List<PontoLuz> pontos = new ArrayList<>();
        // Os pontos para a camada da tela já saem em blocos do mundo (com a ESCALA da nave).
        float escala = FormaOvni.ESCALA;
        for (Propulsor p : propulsores) {
            luzPropulsores.addAll(p.luz());
            double raio = 0.0;
            for (Face f : p.luz()) for (Vec3 q : f.pontos()) raio = Math.max(raio, Math.hypot(q.x - p.fundo().x, q.z - p.fundo().z));
            pontos.add(new PontoLuz(new Vec3(p.fundo().x, p.yBoca(), p.fundo().z).scale(escala), (float) raio * escala));
        }
        LUZ_PROPULSORES = List.copyOf(luzPropulsores);
        PONTOS_DE_LUZ = List.copyOf(pontos);
        List<LuzTela> tela = new ArrayList<>();
        for (PontoLuz p : pontos) tela.add(new LuzTela(p.centro(), BAIXO, p.raio() * 0.8F, COR_PROPULSOR, false));
        tela.add(new LuzTela(new Vec3(0, FormaOvni.Y_EMISSOR, 0), BAIXO, FormaOvni.RAIO_NUCLEO * 0.55F, COR_NUCLEO, true));
        LUZES_TELA = List.copyOf(tela);
    }

    private OvniModel() {}

    // ---------- Desenho ----------

    static void casco(PoseStack.Pose pose, VertexConsumer vertices, int luz) {
        desenhar(NAVE, pose, vertices, luz, 1.0F);
    }

    /**
     * Poucas luzinhas âmbar bem fracas na borda (duas apagam de vez em quando), propulsores com brilho baixo e o núcleo,
     * que acende forte com o feixe ({@code feixe}: a força dele, de 0 a 1, com a entrada e a saída suaves). {@code carga} vai de 0 a 1 antes do disparo: passadas aditivas
     * extras reforçam as luzes, e cópias ampliadas na boca dos propulsores formam halos que crescem.
     */
    static void luzes(PoseStack pose, VertexConsumer vertices, float tempo, float feixe, float carga) {
        PoseStack.Pose atual = pose.last();
        int luz = LightTexture.FULL_BRIGHT;
        desenhar(JANELAS, atual, vertices, luz, BRILHO_AMBAR);
        for (int i = 0; i < PISCANTES.size(); i++) {
            desenhar(PISCANTES.get(i), atual, vertices, luz, piscar(i, tempo));
        }
        float respiro = BRILHO_PROPULSOR + 0.03F * Mth.cos(tempo * Mth.TWO_PI / 300.0F);
        desenhar(LUZ_PROPULSORES, atual, vertices, luz, respiro);
        desenhar(NUCLEO, atual, vertices, luz, Mth.lerp(feixe, Math.max(BRILHO_NUCLEO, carga), 1.0F));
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
        halo(pose, vertices, NUCLEO, new Vec3(0, FormaOvni.Modelo.Y_EMISSOR, 0), FormaOvni.Modelo.Y_EMISSOR - 0.04,
                1.0F + 0.6F * carga, 0.6F * carga * carga * tremor);
    }

    /** Bocas dos seis propulsores, em blocos do mundo, relativas à origem da nave (sem a inclinação). */
    static List<PontoLuz> pontosDeLuz() {
        return PONTOS_DE_LUZ;
    }

    /** Pontos dos propulsores e do núcleo para a camada da tela, em blocos do mundo, relativos à origem da nave. */
    static List<LuzTela> luzesTela() {
        return LUZES_TELA;
    }

    /** Brilho do ponto na tela, igual ao da luz no casco: o núcleo só fica forte com o feixe. */
    static float brilhoNaTela(LuzTela luz, float tempo, float feixe, float carga) {
        if (luz.nucleo()) return Mth.lerp(feixe, Math.max(BRILHO_NUCLEO, carga * carga), 1.0F);
        float respiro = BRILHO_PROPULSOR + 0.03F * Mth.cos(tempo * Mth.TWO_PI / 300.0F);
        return Math.min(1.0F, respiro + carga);
    }

    /** Apaga devagar por ~1 s a cada 11 a 17 segundos, sem clarão; cada luzinha tem o seu ritmo. */
    private static float piscar(int indice, float tempo) {
        int[] periodos = {227, 331};
        float fase = (tempo + indice * 97.0F) % periodos[indice % periodos.length];
        if (fase < 20.0F) return BRILHO_AMBAR * Math.abs(fase - 10.0F) / 10.0F;
        return BRILHO_AMBAR;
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
        prato(malha, circulo(Vec3.ZERO, 5.0, 10.62, LADOS), CASCO, CIMA, null);
        caixa(malha, circulo(Vec3.ZERO, 4.2, 0, 16), 10.55, 10.95, 0.35, CHANFRO, MAQUINA);
        caixa(malha, circulo(Vec3.ZERO, 2.0, 0, 16), 10.95, 11.2, 0.2, TUBO, GRADE);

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
    private static void ventre(List<Face> malha) {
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
                    painel(malha, r, r0, r1, a0, meio, MEIA_NERVURA + MOLDURA, MEIA_SECUNDARIA + MOLDURA, 4, true);
                    painel(malha, r, r0, r1, meio, a1, MEIA_SECUNDARIA + MOLDURA, MEIA_NERVURA + MOLDURA, 4, true);
                } else {
                    painel(malha, r, r0, r1, a0, a1, MEIA_NERVURA + MOLDURA, MEIA_NERVURA + MOLDURA, 8, !propulsorAqui);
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
            double raio = FAIXAS[1 + r.nextInt(2)] + (r.nextBoolean() ? -0.22 : 0.22);
            double a0 = r.nextDouble() * VOLTA;
            double a1 = a0 + 0.5 + r.nextDouble() * 1.3;
            arco(malha, raio - 0.2, raio + 0.2, a0, a1, 3.62 + r.nextDouble() * 0.1, Y_VENTRE, TUBO, -1, TUBO);
        }
    }

    /**
     * Painel rebaixado no setor de coroa: moldura no plano da barriga, paredes para dentro e fundo
     * escuro em Y_PAINEL. Os recuos laterais estão em blocos.
     */
    private static void painel(List<Face> malha, Random r, double r0, double r1, double a0, double a1,
                               double recuo0, double recuo1, int passos, boolean detalhes) {
        List<Vec3> fora = setor(r0, r1, a0, a1, Y_VENTRE, 0, 0, 0, 0, passos);
        List<Vec3> furo = setor(r0, r1, a0, a1, Y_VENTRE, MOLDURA, MOLDURA, recuo0, recuo1, passos);
        ligar(malha, fora, furo, CASCO, c -> BAIXO, true);
        List<Vec3> fundo = naAltura(furo, Y_PAINEL);
        Vec3 c = centro(furo);
        ligar(malha, furo, fundo, CHANFRO, f -> new Vec3(c.x - f.x, 0, c.z - f.z), true);
        prato(malha, fundo, PAINEL, BAIXO, null);
        if (detalhes) detalhesPainel(malha, r, r0 + MOLDURA, r1 - MOLDURA, a0, a1, recuo0, recuo1);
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
        prato(malha, circulo(Vec3.ZERO, FormaOvni.Modelo.RAIO_NUCLEO, FormaOvni.Modelo.Y_EMISSOR + 0.02, LADOS), PAINEL, BAIXO, null);
        pratoLuz(nucleo, circulo(Vec3.ZERO, FormaOvni.Modelo.RAIO_NUCLEO, FormaOvni.Modelo.Y_EMISSOR, LADOS), LUZ_NUCLEO);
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
        double[] distancias = {20.4, 19.3, 20.9, 19.6, 20.7, 19.1};
        double[] raios = {3.3, 2.75, 3.25, 2.8, 3.35, 2.7};
        for (int i = 0; i < 6; i++) {
            double rumo = (2 * i + 0.5) * VOLTA / SETORES;
            double R = raios[i];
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
            Vec3 centro = polar(distancias[i], rumo, 0.0);
            colocar(malha, local, rumo, centro);
            List<Face> luz = new ArrayList<>();
            colocar(luz, luzLocal, rumo, centro);
            propulsores.add(new Propulsor(List.copyOf(luz), new Vec3(centro.x, yFundo, centro.z), yBoca));
        }
    }

    /**
     * Borda serrilhada: blindagens salientes, grupos de lâminas em comprimentos e ângulos diferentes,
     * algumas presas compridas e uma fileira de janelinhas entre as duas fileiras de lâminas.
     */
    private static void borda(List<Face> malha, List<Face> janelas, List<List<Face>> piscantes) {
        Random r = new Random(0xB0D4L);
        List<double[]> semJanela = new ArrayList<>();
        double a = 0.0;
        while (a < VOLTA - 0.03) {
            double comprimento = 1.8 + r.nextDouble() * 3.4;
            double da = Math.min(comprimento / R_BORDA, VOLTA - 0.01 - a);
            double sorteio = r.nextDouble();
            if (sorteio < 0.36) {
                blindagem(malha, r, a, a + da);
                semJanela.add(new double[]{a - 0.008, a + da + 0.008});
            } else if (sorteio < 0.9) {
                int quantas = 1 + r.nextInt(3);
                for (int i = 0; i < quantas; i++) {
                    lamina(malha, r, a + da * (i + 0.5) / quantas, false);
                }
            }
            a += da + (0.15 + r.nextDouble() * 0.5) / R_BORDA;
        }
        for (int i = 0; i < 10; i++) {
            lamina(malha, r, r.nextDouble() * VOLTA, true);
        }

        // Só umas poucas luzinhas âmbar, espalhadas sem padrão, nunca atrás de uma blindagem.
        // O sorteio usa outro gerador para não mudar as lâminas e as presas acima.
        Random sorteioLuz = new Random(0xA3B1L);
        List<List<Face>> todas = new ArrayList<>();
        for (int i = 0; i < LUZES_AMBAR; i++) {
            double ang = (i + 0.15 + sorteioLuz.nextDouble() * 0.7) * VOLTA / LUZES_AMBAR;
            for (int tentativa = 0; tentativa < 40 && coberta(semJanela, ang); tentativa++) ang += 0.6 / R_BORDA;
            if (coberta(semJanela, ang)) continue;
            double meia = 0.26 / R_BORDA;
            double raio = R_BORDA + 0.04;
            Vec3[] pontos = {polar(raio, ang - meia, 5.66), polar(raio, ang + meia, 5.66),
                    polar(raio, ang + meia, 5.96), polar(raio, ang - meia, 5.96)};
            List<Face> janela = new ArrayList<>();
            face(janela, LUZ_AMBAR, pontos, new float[]{0, 1, 1, 0}, new float[]{1, 1, 0, 0},
                    polar(1.0, ang, 0.0), INTEIRO);
            todas.add(janela);
        }
        // Duas delas apagam devagar de vez em quando; as outras ficam fixas.
        for (int i = 0; i < PISCANTES_AMBAR && !todas.isEmpty(); i++) {
            piscantes.add(todas.remove(sorteioLuz.nextInt(todas.size())));
        }
        todas.forEach(janelas::addAll);
    }

    private static boolean coberta(List<double[]> semJanela, double ang) {
        double a = ang % VOLTA;
        for (double[] faixa : semJanela) {
            if (a >= faixa[0] && a <= faixa[1]) return true;
        }
        return false;
    }

    /** Placa de blindagem saliente sobre a faixa da borda, às vezes com uma segunda camada. */
    private static void blindagem(List<Face> malha, Random r, double a0, double a1) {
        double saliencia = 0.3 + r.nextDouble() * 1.1;
        double y0 = 4.72 + r.nextDouble() * 0.2;
        double y1 = 6.35 + r.nextDouble() * 0.55;
        arco(malha, R_BORDA - 0.6, R_BORDA + saliencia, a0, a1, y0, y1, BORDA, CHANFRO, BORDA);
        if (r.nextFloat() < 0.55F) {
            double recuo = (0.3 + r.nextDouble() * 0.5) / R_BORDA;
            double extra = 0.2 + r.nextDouble() * 0.5;
            arco(malha, R_BORDA + saliencia - 0.05, R_BORDA + saliencia + extra, a0 + recuo, a1 - recuo,
                    y0 + 0.2 + r.nextDouble() * 0.3, y1 - 0.15 - r.nextDouble() * 0.4, CHANFRO, MAQUINA, BORDA);
        }
    }

    /** Lâmina fina saindo da borda: ponta assimétrica, cinzel ou agulha, inclinada e desviada. */
    private static void lamina(List<Face> malha, Random r, double rumo, boolean comprida) {
        boolean baixa = r.nextBoolean();
        double y = baixa ? 5.18 : 6.42;
        double l = comprida ? 4.2 + r.nextDouble() * 1.4 : 1.2 + r.nextDouble() * 2.8;
        double w = comprida ? 0.9 + r.nextDouble() * 0.8 : 0.5 + r.nextDouble() * 1.6;
        double t = 0.2 + r.nextDouble() * 0.25;
        double inclinacao = baixa ? -(0.12 + r.nextDouble() * 0.38) : 0.05 - r.nextDouble() * 0.25;
        double desvio = (r.nextDouble() - 0.5) * 0.5;
        double ponta = (r.nextDouble() - 0.5) * w * 0.8;
        double raiz = -0.8;
        List<Vec3> contorno = switch (r.nextInt(3)) {
            case 0 -> List.of(new Vec3(raiz, 0, -w / 2), new Vec3(l * 0.55, 0, -w / 2), new Vec3(l, 0, ponta),
                    new Vec3(l * 0.7, 0, w / 2), new Vec3(raiz, 0, w / 2));
            case 1 -> List.of(new Vec3(raiz, 0, -w / 2), new Vec3(l, 0, -w / 2), new Vec3(l * 0.62, 0, w / 2),
                    new Vec3(raiz, 0, w / 2));
            default -> List.of(new Vec3(raiz, 0, -w / 2), new Vec3(l, 0, ponta * 0.5), new Vec3(raiz, 0, w / 2));
        };
        List<Face> local = new ArrayList<>();
        bloco(local, contorno, -t / 2, t / 2, CHANFRO, BORDA, NERVURA);
        double ci = Math.cos(inclinacao);
        double si = Math.sin(inclinacao);
        double cd = Math.cos(desvio);
        double sd = Math.sin(desvio);
        double cr = Math.cos(rumo);
        double sr = Math.sin(rumo);
        UnaryOperator<Vec3> giro = p -> {
            Vec3 q = new Vec3(p.x * ci - p.y * si, p.x * si + p.y * ci, p.z);
            return girarY(girarY(q, cd, sd), cr, sr);
        };
        colocar(malha, local, giro, polar(R_BORDA, rumo, y));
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
