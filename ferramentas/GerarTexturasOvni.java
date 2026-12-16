import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Gera os atlas da nave, as texturas do feixe e do brilho e os blocos apagados.
 * Rodar da raiz com o JDK 21: java ferramentas/GerarTexturasOvni.java
 *
 * Os dois atlas da nave usam a mesma grade de 4 x 2 células, na ordem que OvniModel usa:
 *   ovni.png        (2048x1024, células de 512) casco, chanfro, painel, grade,
 *                                               tubo, nervura, máquina, borda
 *   ovni_brilho.png (1024x512, células de 256)  janela, núcleo, propulsor, lente, âmbar, vazio...
 *
 * O metal é grafite escuro, sujo e gasto: chapas de tamanhos desencontrados, cada uma com seu tom,
 * linhas de painel com filete claro, rebites, painéis de serviço rebaixados, manchas escuras,
 * escorridos verticais, bordas gastas e riscos.
 */
public class GerarTexturasOvni {
    private static final int CELULA = 512;
    private static final int CELULA_BRILHO = 256;
    private static final int COLUNAS = 4;
    private static final int LINHAS = 2;

    public static void main(String[] args) throws Exception {
        String raiz = args.length > 0 ? args[0] : "src/main/resources/assets/ovni/textures";
        File entidades = new File(raiz, "entity");
        entidades.mkdirs();
        BufferedImage base = new BufferedImage(COLUNAS * CELULA, LINHAS * CELULA, BufferedImage.TYPE_INT_ARGB);
        BufferedImage brilho = new BufferedImage(COLUNAS * CELULA_BRILHO, LINHAS * CELULA_BRILHO, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < brilho.getHeight(); y++) {
            for (int x = 0; x < brilho.getWidth(); x++) brilho.setRGB(x, y, 0xFF000000);
        }

        //               célula tom semente  min  max serviço rebites sujeira
        escrever(base, 0, chapas(64, 11, 70, 230, 0.12, true, 1.0));
        escrever(base, 1, chapas(54, 12, 40, 150, 0.08, true, 1.2));
        escrever(base, 2, chapas(36, 13, 36, 130, 0.30, false, 1.5));
        escrever(base, 3, grade(46, 14));
        escrever(base, 4, tubo(60, 15));
        escrever(base, 5, nervura(84, 16));
        escrever(base, 6, maquina(62, 17));
        escrever(base, 7, borda(58, 18));

        janela(brilho, 0);
        nucleo(brilho, 1);
        propulsor(brilho, 2);
        lente(brilho, 3);
        janelaQuente(brilho, 4);

        ImageIO.write(base, "png", new File(entidades, "ovni.png"));
        ImageIO.write(brilho, "png", new File(entidades, "ovni_brilho.png"));
        ImageIO.write(feixe(), "png", new File(entidades, "ovni_feixe.png"));
        ImageIO.write(nucleoFeixe(), "png", new File(entidades, "ovni_feixe_nucleo.png"));
        ImageIO.write(espiralFeixe(), "png", new File(entidades, "ovni_feixe_espiral.png"));
        File misc = new File(raiz, "misc");
        misc.mkdirs();
        ImageIO.write(estrela(), "png", new File(misc, "brilho_estrela.png"));
        ImageIO.write(halo(), "png", new File(misc, "brilho_halo.png"));
        File particulas = new File(raiz, "particle");
        particulas.mkdirs();
        ImageIO.write(grao(), "png", new File(particulas, "grao_feixe.png"));

        File blocos = new File(raiz, "block");
        blocos.mkdirs();
        ImageIO.write(tocha(false), "png", new File(blocos, "tocha_apagada.png"));
        ImageIO.write(tocha(true), "png", new File(blocos, "tocha_apagada_alma.png"));
        ImageIO.write(lanterna(false), "png", new File(blocos, "lanterna_apagada.png"));
        ImageIO.write(lanterna(true), "png", new File(blocos, "lanterna_apagada_alma.png"));

        System.out.println("Texturas geradas em " + raiz);
    }

    // ---------- Metal ----------

    /** Luminância de uma célula e a distância de cada pixel até a emenda mais próxima. */
    private static final class Celula {
        final float[] tom = new float[CELULA * CELULA];
        final int[] borda = new int[CELULA * CELULA];

        void somar(int x, int y, double valor) {
            if (x >= 0 && y >= 0 && x < CELULA && y < CELULA) tom[y * CELULA + x] += (float) valor;
        }
    }

    /** Escreve a célula no atlas com um leve tom azulado frio. */
    private static void escrever(BufferedImage atlas, int indice, Celula celula) {
        int x0 = indice % COLUNAS * CELULA;
        int y0 = indice / COLUNAS * CELULA;
        Random grao = new Random(indice * 31L + 7);
        for (int y = 0; y < CELULA; y++) {
            for (int x = 0; x < CELULA; x++) {
                int c = Math.round(celula.tom[y * CELULA + x] + (float) (grao.nextGaussian() * 0.8));
                atlas.setRGB(x0 + x, y0 + y, cor(c, c + 2, c + 5));
            }
        }
    }

    /** Chapas por subdivisão: tamanhos desencontrados entre min e max pixels. */
    private static Celula chapas(int tom, long semente, int min, int max, double servico, boolean rebites, double sujeira) {
        Random r = new Random(semente);
        Celula c = new Celula();
        List<int[]> placas = new ArrayList<>();
        dividir(placas, r, 0, 0, CELULA, CELULA, min, max);
        for (int[] p : placas) placa(c, r, p, tom + r.nextGaussian() * 4.5, r.nextDouble() < servico, rebites);
        sujar(c, semente, sujeira);
        return c;
    }

    private static void dividir(List<int[]> saida, Random r, int x, int y, int w, int h, int min, int max) {
        boolean podeV = w >= 2 * min;
        boolean podeH = h >= 2 * min;
        if ((!podeV && !podeH) || (w <= max && h <= max && r.nextDouble() < 0.3)) {
            saida.add(new int[]{x, y, w, h});
            return;
        }
        boolean vertical = podeV && (!podeH || (w > h ? r.nextDouble() < 0.8 : r.nextDouble() < 0.25));
        if (vertical) {
            int corte = min + r.nextInt(w - 2 * min + 1);
            dividir(saida, r, x, y, corte, h, min, max);
            dividir(saida, r, x + corte, y, w - corte, h, min, max);
        } else {
            int corte = min + r.nextInt(h - 2 * min + 1);
            dividir(saida, r, x, y, w, corte, min, max);
            dividir(saida, r, x, y + corte, w, h - corte, min, max);
        }
    }

    /**
     * Uma chapa: emenda escura com filete claro em cima e à esquerda, sombra embaixo e à direita;
     * painel de serviço rebaixado com bisel; rebites ao longo das bordas.
     */
    private static void placa(Celula c, Random r, int[] p, double tom, boolean servico, boolean rebites) {
        int x0 = p[0], y0 = p[1], w = p[2], h = p[3];
        double gradiente = r.nextGaussian() * 2.0;
        for (int ly = 0; ly < h; ly++) {
            for (int lx = 0; lx < w; lx++) {
                int d = Math.min(Math.min(lx, ly), Math.min(w - 1 - lx, h - 1 - ly));
                double v = tom + gradiente * (ly / (double) h - 0.5);
                if (d < 2) v -= 15;
                else if (d == 2) v += (lx == 2 || ly == 2) ? 8 : -5;
                else if (servico && d >= 7) {
                    if (d == 7) v += (lx == 7 || ly == 7) ? -9 : 7;
                    else v -= 6;
                }
                int i = (y0 + ly) * CELULA + x0 + lx;
                c.tom[i] = (float) v;
                c.borda[i] = d;
            }
        }
        if (rebites && w > 24 && h > 24) {
            int passo = 11 + r.nextInt(5);
            for (int lx = 8; lx < w - 8; lx += passo) {
                rebite(c, x0 + lx, y0 + 5);
                rebite(c, x0 + lx, y0 + h - 6);
            }
            for (int ly = 8 + passo; ly < h - 8; ly += passo) {
                rebite(c, x0 + 5, y0 + ly);
                rebite(c, x0 + w - 6, y0 + ly);
            }
        }
    }

    private static void rebite(Celula c, int x, int y) {
        c.somar(x, y, 10);
        c.somar(x - 1, y, 6);
        c.somar(x, y - 1, 6);
        c.somar(x + 1, y, -2);
        c.somar(x, y + 1, -2);
        c.somar(x + 1, y + 1, -7);
    }

    /**
     * Sujeira e desgaste por cima das chapas: manchas grandes, escorridos verticais, pintas escuras,
     * bordas gastas (mais claras) e riscos finos.
     */
    private static void sujar(Celula c, long semente, double forca) {
        Ruido manchas = new Ruido(semente * 7 + 1);
        Ruido escorridos = new Ruido(semente * 7 + 2);
        Ruido pintas = new Ruido(semente * 7 + 3);
        Ruido gasto = new Ruido(semente * 7 + 4);
        for (int y = 0; y < CELULA; y++) {
            for (int x = 0; x < CELULA; x++) {
                int i = y * CELULA + x;
                double v = 0.0;
                v -= forca * 9.0 * suavizar(0.42, 0.8, manchas.fractal(x / 95.0, y / 95.0, 4));
                v -= forca * 7.0 * suavizar(0.55, 0.85, escorridos.fractal(x / 5.0, y / 80.0, 3));
                double p = pintas.fractal(x / 22.0, y / 22.0, 3);
                if (p > 0.7) v -= forca * 16.0 * (p - 0.7) / 0.3;
                if (c.borda[i] >= 3 && c.borda[i] < 7 && gasto.fractal(x / 6.0, y / 6.0, 2) > 0.66) v += 6.0;
                c.tom[i] += (float) v;
            }
        }
        Random r = new Random(semente * 7 + 5);
        for (int k = 0; k < 70; k++) {
            double x = r.nextDouble() * CELULA;
            double y = r.nextDouble() * CELULA;
            double a = r.nextDouble() * Math.PI;
            int comprimento = 8 + r.nextInt(50);
            double claro = 4 + r.nextDouble() * 6;
            for (int s = 0; s < comprimento; s++) {
                c.somar((int) (x + Math.cos(a) * s), (int) (y + Math.sin(a) * s), claro * (1.0 - s / (double) comprimento));
            }
        }
    }

    /** Grelha: moldura com parafusos e venezianas escuras, divididas em dois ou três quadros. */
    private static Celula grade(int tom, long semente) {
        Celula c = chapas(tom, semente, 128, 256, 0.0, true, 0.6);
        Random r = new Random(semente + 99);
        int quadros = 3;
        int largura = CELULA / quadros;
        for (int q = 0; q < quadros; q++) {
            int x0 = q * largura + 14;
            int x1 = (q + 1) * largura - 14;
            int passo = 12 + r.nextInt(4);
            for (int y = 16; y < CELULA - 16; y++) {
                int fase = (y - 16) % passo;
                for (int x = x0; x < x1; x++) {
                    int i = y * CELULA + x;
                    double v;
                    if (fase < passo / 2) v = 9 + fase;            // fenda escura
                    else if (fase == passo / 2) v = tom + 10;      // lábio claro da lâmina
                    else v = tom - 2 - (fase - passo / 2);         // lâmina descendo para a próxima fenda
                    c.tom[i] = (float) v;
                    c.borda[i] = 10;
                }
            }
        }
        sujar(c, semente + 1, 0.9);
        return c;
    }

    /**
     * Tubo nervurado: gomos ao longo de U com colares de junção, sombreado cilíndrico ao longo de V
     * e estrias finas.
     */
    private static Celula tubo(int tom, long semente) {
        Celula c = new Celula();
        Random r = new Random(semente);
        int[] juntas = new int[CELULA];
        int x = 0;
        while (x < CELULA) {
            int gomo = 50 + r.nextInt(70);
            for (int k = 0; k < 9 && x + k < CELULA; k++) juntas[x + k] = k + 1;
            x += gomo;
        }
        for (int y = 0; y < CELULA; y++) {
            double v = (y % 128) / 128.0;
            double cilindro = 11.0 * Math.sin(Math.PI * v) - 6.0;
            for (x = 0; x < CELULA; x++) {
                double t = tom + cilindro + ((x % 6 < 2) ? -2.5 : 0.5);
                int j = juntas[x];
                if (j == 1 || j == 9) t -= 12;
                else if (j == 2) t += 9;
                else if (j > 2) t += 3;
                if (y % 128 < 2) t -= 10;
                int i = y * CELULA + x;
                c.tom[i] = (float) t;
                c.borda[i] = j > 0 ? 4 : 10;
            }
        }
        sujar(c, semente, 1.1);
        return c;
    }

    /** Metal das nervuras: chapas compridas ao longo de U, fileiras de rebites e bordas gastas. */
    private static Celula nervura(int tom, long semente) {
        Celula c = new Celula();
        Random r = new Random(semente);
        for (int faixa = 0; faixa < CELULA / 64; faixa++) {
            int x = 0;
            while (x < CELULA) {
                int comprimento = Math.min(CELULA - x, 120 + r.nextInt(200));
                placa(c, r, new int[]{x, faixa * 64, comprimento, 64}, tom + r.nextGaussian() * 3.5, false, true);
                x += comprimento;
            }
        }
        sujar(c, semente, 1.0);
        return c;
    }

    /** Máquina: chapinhas miúdas, escotilhas, parafusos sextavados e grelhas pequenas. */
    private static Celula maquina(int tom, long semente) {
        Celula c = chapas(tom, semente, 20, 96, 0.4, true, 1.0);
        Random r = new Random(semente + 5);
        for (int k = 0; k < 26; k++) {
            int x0 = r.nextInt(CELULA - 40);
            int y0 = r.nextInt(CELULA - 30);
            int w = 14 + r.nextInt(26);
            int h = 10 + r.nextInt(20);
            for (int y = y0; y < y0 + h; y++) {
                for (int x = x0; x < x0 + w; x++) {
                    c.tom[y * CELULA + x] = (float) (((y - y0) % 4 < 2) ? 12 : tom - 4);
                }
            }
        }
        for (int k = 0; k < 120; k++) {
            int x = 3 + r.nextInt(CELULA - 6);
            int y = 3 + r.nextInt(CELULA - 6);
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    if (Math.abs(dx) + Math.abs(dy) > 3) continue;
                    c.somar(x + dx, y + dy, dx + dy < 0 ? 8 : -6);
                }
            }
        }
        sujar(c, semente + 2, 0.7);
        return c;
    }

    /** Blindagem da borda: chapas grandes com escorridos fortes, como metal exposto ao tempo. */
    private static Celula borda(int tom, long semente) {
        Celula c = chapas(tom, semente, 60, 220, 0.1, true, 1.6);
        Ruido escorrido = new Ruido(semente + 40);
        for (int y = 0; y < CELULA; y++) {
            for (int x = 0; x < CELULA; x++) {
                double e = escorrido.fractal(x / 3.0, y / 120.0, 3);
                c.tom[y * CELULA + x] -= (float) (9.0 * suavizar(0.5, 0.9, e) * (0.4 + 0.6 * y / CELULA));
            }
        }
        return c;
    }

    /** Ruído de valor fracionário, com semente. */
    private static final class Ruido {
        private final long semente;

        Ruido(long semente) {
            this.semente = semente;
        }

        private double valor(int x, int y) {
            long h = semente ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL);
            h ^= h >>> 33;
            h *= 0xFF51AFD7ED558CCDL;
            h ^= h >>> 33;
            h *= 0xC4CEB9FE1A85EC53L;
            h ^= h >>> 33;
            return (h >>> 11) * 0x1.0p-53;
        }

        private double suave(double x, double y) {
            int ix = (int) Math.floor(x);
            int iy = (int) Math.floor(y);
            double fx = x - ix;
            double fy = y - iy;
            fx = fx * fx * (3 - 2 * fx);
            fy = fy * fy * (3 - 2 * fy);
            double a = valor(ix, iy) + (valor(ix + 1, iy) - valor(ix, iy)) * fx;
            double b = valor(ix, iy + 1) + (valor(ix + 1, iy + 1) - valor(ix, iy + 1)) * fx;
            return a + (b - a) * fy;
        }

        double fractal(double x, double y, int oitavas) {
            double soma = 0.0;
            double peso = 0.5;
            double total = 0.0;
            for (int o = 0; o < oitavas; o++) {
                soma += suave(x, y) * peso;
                total += peso;
                x *= 2.03;
                y *= 2.03;
                peso *= 0.5;
            }
            return soma / total;
        }
    }

    // ---------- Luzes ----------

    private static void pintarBrilho(BufferedImage atlas, int indice, double vermelho, double verde, double azul,
                                     java.util.function.DoubleBinaryOperator intensidade) {
        int x0 = indice % COLUNAS * CELULA_BRILHO;
        int y0 = indice / COLUNAS * CELULA_BRILHO;
        for (int y = 0; y < CELULA_BRILHO; y++) {
            for (int x = 0; x < CELULA_BRILHO; x++) {
                double px = (x + 0.5) / (CELULA_BRILHO / 2.0) - 1.0;
                double py = (y + 0.5) / (CELULA_BRILHO / 2.0) - 1.0;
                double i = Math.max(0.0, Math.min(1.0, intensidade.applyAsDouble(px, py)));
                atlas.setRGB(x0 + x, y0 + y, cor((int) (vermelho * i), (int) (verde * i), (int) (azul * i)));
            }
        }
    }

    /** Janelinha retangular de cantos arredondados, branco-azulada, com um caixilho no meio. */
    private static void janela(BufferedImage atlas, int indice) {
        pintarBrilho(atlas, indice, 205, 228, 255, (px, py) -> {
            double dx = Math.max(0.0, Math.abs(px) - 0.62);
            double dy = Math.max(0.0, Math.abs(py) - 0.5);
            double fora = Math.hypot(dx, dy);
            double i = (1.0 - suavizar(0.12, 0.26, fora)) * (0.82 + 0.18 * (1.0 - Math.abs(py)));
            if (Math.abs(px) < 0.05) i *= 0.35;
            return i;
        });
    }

    /** Núcleo: centro forte e anéis concêntricos segmentados. */
    private static void nucleo(BufferedImage atlas, int indice) {
        pintarBrilho(atlas, indice, 218, 239, 255, (px, py) -> {
            double r = Math.hypot(px, py);
            double a = Math.atan2(py, px);
            double centro = 1.0 - suavizar(0.18, 0.55, r);
            double aneis = faixa(r, 0.66, 0.035) * 0.55 + faixa(r, 0.8, 0.04) * (0.7 + 0.3 * Math.cos(16 * a))
                    + faixa(r, 0.93, 0.03) * 0.8;
            return Math.max(centro, aneis) + 0.12 * (1.0 - suavizar(0.0, 0.95, r));
        });
    }

    /** Fundo do propulsor: brilho fraco em anel, mais forte perto da parede, centro apagado. */
    private static void propulsor(BufferedImage atlas, int indice) {
        pintarBrilho(atlas, indice, 160, 205, 255, (px, py) -> {
            double r = Math.hypot(px, py);
            double anel = Math.exp(-Math.pow((r - 0.74) / 0.2, 2.0));
            return (0.25 + 0.75 * anel) * (1.0 - suavizar(0.94, 1.0, r));
        });
    }

    /** Lente pequena do módulo pendurado. */
    private static void lente(BufferedImage atlas, int indice) {
        pintarBrilho(atlas, indice, 218, 239, 255, (px, py) -> {
            double r = Math.hypot(px, py);
            return Math.max(1.0 - 0.8 * suavizar(0.5, 1.0, r), 0.64 * faixa(r, 0.92, 0.035));
        });
    }

    /** Luzinha âmbar da borda: branco quente, sem caixilho. */
    private static void janelaQuente(BufferedImage atlas, int indice) {
        pintarBrilho(atlas, indice, 255, 204, 150, (px, py) -> {
            double dx = Math.max(0.0, Math.abs(px) - 0.55);
            double dy = Math.max(0.0, Math.abs(py) - 0.55);
            double fora = Math.hypot(dx, dy);
            return (1.0 - suavizar(0.14, 0.3, fora)) * (0.8 + 0.2 * (1.0 - Math.hypot(px, py) / 1.42));
        });
    }

    /**
     * U escolhe a densidade; V contém as faixas suaves que sobem pelo feixe. O {@code FeixeRenderer} soma a volta
     * em V, e as faixas (periódicas em V) viram uma espiral sutil. O alfa máximo continua 0,42.
     */
    private static BufferedImage feixe() {
        int largura = 256;
        int altura = 128;
        BufferedImage textura = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < altura; y++) {
            double v = y * 2.0 * Math.PI / altura;
            for (int x = 0; x < largura; x++) {
                double u = x / (double) (largura - 1);
                double faixa = 0.5 + 0.5 * Math.sin(2 * v);
                int alfa = (int) Math.round(0.42 * 255 * u * (0.8 + 0.2 * faixa * faixa));
                int c = (int) (228 + 11 * Math.sin(v + 4 * u) + 9 * Math.cos(3 * v - 2 * u)
                        + 6 * Math.sin(2 * v + 5 * u));
                textura.setRGB(x, y, alfa << 24 | c << 16 | c << 8 | c);
            }
        }
        return textura;
    }

    /**
     * Núcleo opaco do feixe: U dá a volta na coluna e V sobe com a animação. Faixas diagonais sutis (frequências
     * inteiras nos dois eixos, então a textura emenda) fazem uma espiral subindo.
     * O alfa fica sempre em 255, porque o núcleo grava profundidade e não pode ter buracos.
     */
    private static BufferedImage nucleoFeixe() {
        int largura = 64;
        int altura = 128;
        BufferedImage textura = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < altura; y++) {
            double v = y * 2.0 * Math.PI / altura;
            for (int x = 0; x < largura; x++) {
                double u = x * 2.0 * Math.PI / largura;
                double espiral = 0.5 + 0.5 * Math.sin(2 * u + 3 * v);
                double i = 0.86 + 0.1 * espiral * espiral + 0.03 * Math.sin(2 * v + u) + 0.02 * Math.cos(5 * v - 2 * u);
                textura.setRGB(x, y, cor((int) (206 * i), (int) (231 * i), (int) Math.min(255, 262 * i)));
            }
        }
        return textura;
    }

    /**
     * Faces de dentro do feixe: faixas de luz branco-azuladas em diagonal (U dá a volta, V sobe), riscos finos e
     * pontinhos de brilho. Desenhada aditiva (tipo {@code eyes}): RGB já multiplicado pela intensidade e alfa =
     * intensidade (o Bliss descarta alfa abaixo de 0,102, então o fundo escuro some e fica só a luz). Todas as
     * frequências são inteiras e os pontinhos dão a volta nas bordas, então a textura emenda nos dois sentidos.
     */
    private static BufferedImage espiralFeixe() {
        int largura = 128;
        int altura = 256;
        BufferedImage textura = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_ARGB);
        double[][] brilhos = new double[largura][altura];
        Random r = new Random(4242);
        for (int n = 0; n < 70; n++) {
            int cx = r.nextInt(largura);
            int cy = r.nextInt(altura);
            double forca = 0.35 + 0.55 * r.nextDouble();
            for (int dy = -3; dy <= 3; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    double d = Math.hypot(dx * 1.3, dy * 0.8);
                    brilhos[Math.floorMod(cx + dx, largura)][Math.floorMod(cy + dy, altura)] += forca * Math.exp(-d * d);
                }
            }
        }
        for (int y = 0; y < altura; y++) {
            double v = y * 2.0 * Math.PI / altura;
            for (int x = 0; x < largura; x++) {
                double u = x * 2.0 * Math.PI / largura;
                double larga = Math.pow(0.5 + 0.5 * Math.sin(u + 2 * v), 3);
                double fina = Math.pow(0.5 + 0.5 * Math.sin(3 * u + 6 * v + 1.3), 12);
                double risco = Math.pow(0.5 + 0.5 * Math.sin(2 * u + 9 * v + 0.7 * Math.sin(u + v)), 24);
                double i = 0.06 + 0.5 * larga + 0.32 * fina + 0.22 * risco + brilhos[x][y];
                i = Math.min(1.0, i);
                int alfa = (int) Math.round(255 * i);
                // Mais branco onde é mais forte, azulado no resto.
                int vermelho = (int) Math.round(i * (190 + 55 * i));
                int verde = (int) Math.round(i * (218 + 32 * i));
                int azul = (int) Math.round(i * 255);
                textura.setRGB(x, y, alfa << 24 | lim(vermelho) << 16 | lim(verde) << 8 | lim(azul));
            }
        }
        return textura;
    }

    /**
     * Brilhinho estilo anime ("✦"): quatro pontas finas e longas, quatro diagonais curtas e um
     * miolo redondo. Desenhado aditivo, então o alfa é a intensidade. O centro é branco e as
     * pontas puxam para o azul frio.
     */
    private static BufferedImage estrela() {
        int lado = 128;
        BufferedImage textura = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < lado; y++) {
            for (int x = 0; x < lado; x++) {
                double px = (x + 0.5) / (lado / 2.0) - 1.0;
                double py = (y + 0.5) / (lado / 2.0) - 1.0;
                double r = Math.hypot(px, py);
                double pontas = ponta(Math.abs(px), Math.abs(py), 1.0) + ponta(Math.abs(py), Math.abs(px), 1.0);
                double du = Math.abs(px + py) / Math.sqrt(2.0);
                double dv = Math.abs(px - py) / Math.sqrt(2.0);
                double diagonais = 0.55 * (ponta(du, dv, 0.42) + ponta(dv, du, 0.42));
                double miolo = Math.exp(-Math.pow(r / 0.11, 2.0)) + 0.35 * Math.exp(-Math.pow(r / 0.32, 2.0));
                double i = Math.min(1.0, pontas + diagonais + miolo);
                // Some antes da borda para o quad não aparecer.
                i *= 1.0 - suavizar(0.9, 1.0, r);
                double branco = Math.min(1.0, miolo * 1.6 + 0.35);
                int vermelho = (int) (186 + 69 * branco);
                int verde = (int) (220 + 35 * branco);
                textura.setRGB(x, y, (int) Math.round(255 * i) << 24 | lim(vermelho) << 16 | lim(verde) << 8 | 255);
            }
        }
        return textura;
    }

    /** Halo redondo das lentes na carga: miolo branco e borda azul fria que some suave. */
    private static BufferedImage halo() {
        int lado = 64;
        BufferedImage textura = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < lado; y++) {
            for (int x = 0; x < lado; x++) {
                double r = Math.hypot((x + 0.5) / (lado / 2.0) - 1.0, (y + 0.5) / (lado / 2.0) - 1.0);
                double miolo = Math.exp(-Math.pow(r / 0.22, 2.0));
                double i = Math.min(1.0, miolo + 0.55 * Math.exp(-Math.pow(r / 0.55, 2.0))) * (1.0 - suavizar(0.85, 1.0, r));
                int vermelho = (int) (190 + 65 * miolo);
                int verde = (int) (222 + 33 * miolo);
                textura.setRGB(x, y, (int) Math.round(255 * i) << 24 | lim(vermelho) << 16 | lim(verde) << 8 | 255);
            }
        }
        return textura;
    }

    /**
     * Grão de luz do feixe (partícula ovni:grao_feixe): um pontinho redondo, branco, com a borda sumindo suave no alfa.
     * 16 × 16, sem nada de quadrado (o pó do vanilla é quadrado e fica cinza ao envelhecer).
     */
    private static BufferedImage grao() {
        int lado = 16;
        BufferedImage textura = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < lado; y++) {
            for (int x = 0; x < lado; x++) {
                double r = Math.hypot((x + 0.5) / (lado / 2.0) - 1.0, (y + 0.5) / (lado / 2.0) - 1.0);
                double i = Math.exp(-Math.pow(r / 0.45, 2.0)) * (1.0 - suavizar(0.7, 0.92, r));
                textura.setRGB(x, y, (int) Math.round(255 * i) << 24 | 0xFFFFFF);
            }
        }
        return textura;
    }

    /** Uma ponta afinando ao longo de um eixo: larga e forte no centro, fio no fim. */
    private static double ponta(double ao, double lateral, double comprimento) {
        double resto = 1.0 - ao / comprimento;
        if (resto <= 0.0) return 0.0;
        double largura = 0.012 + 0.075 * resto * resto;
        return Math.pow(resto, 1.6) * Math.exp(-Math.pow(lateral / largura, 2.0));
    }

    private static double faixa(double valor, double centro, double largura) {
        return 1.0 - suavizar(0.0, largura, Math.abs(valor - centro));
    }

    private static double suavizar(double inicio, double fim, double valor) {
        double t = Math.max(0.0, Math.min(1.0, (valor - inicio) / (fim - inicio)));
        return t * t * (3.0 - 2.0 * t);
    }

    /**
     * Tocha apagada: só a coluna x 7..8, y 6..15 é usada pelo modelo.
     * Pavio queimado em cima (carvão e cinza; azulada na de alma), madeira embaixo.
     */
    static BufferedImage tocha(boolean alma) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Random r = new Random(alma ? 77 : 76);
        for (int y = 9; y < 16; y++) {
            int v = r.nextInt(8) - 4;
            img.setRGB(7, y, cor(122 + v, 90 + v, 51 + v / 2));   // lado claro da madeira
            img.setRGB(8, y, cor(78 + v, 56 + v, 31 + v / 2));    // lado escuro
        }
        // Madeira chamuscada logo abaixo do pavio
        img.setRGB(7, 8, cor(62, 44, 28));
        img.setRGB(8, 8, cor(46, 33, 22));
        // Carvão
        img.setRGB(7, 7, alma ? cor(26, 32, 38) : cor(36, 28, 23));
        img.setRGB(8, 7, alma ? cor(18, 22, 27) : cor(26, 20, 17));
        // Ponta: cinza
        img.setRGB(7, 6, alma ? cor(58, 72, 82) : cor(74, 69, 66));
        img.setRGB(8, 6, alma ? cor(32, 40, 48) : cor(40, 36, 34));
        return img;
    }

    /**
     * Lanterna apagada (um quadro só, sem animação). Mapa:
     *   (1..4, 0..1) lado da tampa   (0..5, 2..8) lado do corpo   (0..5, 9..14) topo/fundo
     *   (11..13, 1..4) e (11..13, 6..11) alça/corrente
     */
    static BufferedImage lanterna(boolean alma) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Random r = new Random(alma ? 91 : 90);
        int f0 = cor(24, 25, 30), f1 = cor(40, 42, 50), f2 = cor(56, 59, 69), f3 = cor(72, 76, 88);

        // Tampa
        for (int x = 1; x <= 4; x++) {
            img.setRGB(x, 0, x == 1 ? f1 : f2);
            img.setRGB(x, 1, f1);
        }
        // Corpo: moldura de ferro e vidro escurecido de fuligem
        for (int x = 0; x <= 5; x++) {
            img.setRGB(x, 2, (x == 0 || x == 5) ? f0 : f2);
            img.setRGB(x, 8, (x == 0 || x == 5) ? f0 : f1);
        }
        int[] fuligem = {16, 22, 28, 25, 19}; // linhas 3..7: mais escuro em cima, onde a fumaça grudou
        for (int y = 3; y <= 7; y++) {
            img.setRGB(0, y, y % 2 == 0 ? f1 : f0);
            img.setRGB(5, y, y % 2 == 0 ? f0 : f1);
            for (int x = 1; x <= 4; x++) {
                int c = fuligem[y - 3] + r.nextInt(4);
                img.setRGB(x, y, alma ? cor(c - 4, c + 2, c + 7) : cor(c + 3, c, c - 2));
            }
        }
        // Pavio queimado no meio
        img.setRGB(2, 6, alma ? cor(42, 56, 66) : cor(58, 52, 48));
        img.setRGB(3, 6, alma ? cor(30, 40, 48) : cor(44, 38, 34));
        img.setRGB(2, 7, cor(12, 10, 10));
        img.setRGB(3, 7, cor(12, 10, 10));
        // Topo/fundo
        for (int y = 9; y <= 14; y++) {
            for (int x = 0; x <= 5; x++) {
                boolean borda = x == 0 || x == 5 || y == 9 || y == 14;
                img.setRGB(x, y, borda ? f1 : (r.nextInt(3) == 0 ? f3 : f2));
            }
        }
        // Alça (em pé) e corrente (pendurada)
        String[] alca = {
                "###", "# #", "# #", "###",       // linhas 1..4
                "...",                            // linha 5
                "###", "# #", "# #", "# #", "###", "# #" // linhas 6..11
        };
        for (int i = 0; i < alca.length; i++) {
            for (int j = 0; j < 3; j++) {
                if (alca[i].charAt(j) == '#') img.setRGB(11 + j, 1 + i, j == 1 ? f2 : f1);
            }
        }
        return img;
    }

    static int cor(int r, int g, int b) {
        return 0xFF000000 | lim(r) << 16 | lim(g) << 8 | lim(b);
    }

    static int lim(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
