import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Gera a textura da vinheta da GUI ({@code textures/gui/vinheta.png}, 512 x 512) e o
 * {@code vinheta.png.mcmeta} com filtro suave (blur), para a borda não sair serrilhada quando a
 * textura é esticada pela tela inteira.
 *
 * A textura é branca; só o alfa importa (a cor e a força vêm do {@code setColor} em EfeitosCliente).
 * O alfa é 0 no meio, ~0,70 no meio de cada lado e 1 nos cantos, numa curva suave (smoothstep) da
 * distância elíptica ao centro. A força final é limitada no código (35% somado ao escuro embaixo).
 *
 *   java ferramentas/GerarVinheta.java
 */
public class GerarVinheta {
    private static final int LADO = 512;
    /** Distância ao centro (1 = meio do lado, raiz de 2 = canto) em que a vinheta começa. */
    private static final double INICIO = 0.30;
    private static final double CANTO = Math.sqrt(2.0);

    public static void main(String[] args) throws IOException {
        Path pasta = Path.of("src/main/resources/assets/ovni/textures/gui");
        Files.createDirectories(pasta);
        BufferedImage img = new BufferedImage(LADO, LADO, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < LADO; y++) {
            for (int x = 0; x < LADO; x++) {
                // Centro do pixel, de -1 a 1 nos dois eixos (a textura é esticada até a proporção da tela).
                double u = (x + 0.5) / LADO * 2.0 - 1.0;
                double v = (y + 0.5) / LADO * 2.0 - 1.0;
                double d = Math.sqrt(u * u + v * v);
                double t = Math.min(1.0, Math.max(0.0, (d - INICIO) / (CANTO - INICIO)));
                double alfa = t * t * (3.0 - 2.0 * t);
                int a = (int) Math.round(alfa * 255.0);
                img.setRGB(x, y, a << 24 | 0xFFFFFF);
            }
        }
        ImageIO.write(img, "png", pasta.resolve("vinheta.png").toFile());
        Files.writeString(pasta.resolve("vinheta.png.mcmeta"),
                "{\n  \"texture\": {\n    \"blur\": true,\n    \"clamp\": true\n  }\n}\n");
        System.out.println("Vinheta gerada: " + new File(pasta.toFile(), "vinheta.png").getPath());
    }
}
