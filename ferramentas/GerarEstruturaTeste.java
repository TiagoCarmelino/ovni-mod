import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

/**
 * Gera a estrutura vazia (16 x 16 x 16, só ar) usada como palco pelos testes automáticos (GameTest).
 * Escreve o NBT na mão, sem depender das classes do Minecraft.
 *
 *   java ferramentas/GerarEstruturaTeste.java
 */
public class GerarEstruturaTeste {
    private static final int TAG_END = 0, TAG_INT = 3, TAG_STRING = 8, TAG_LIST = 9, TAG_COMPOUND = 10;
    /** Versão de dados do Minecraft 1.21.1. */
    private static final int DATA_VERSION = 3955;
    private static final int LADO = 16;

    public static void main(String[] args) throws IOException {
        Path saida = Path.of("src/gametest/resources/data/ovni/structure/vazio.nbt");
        Files.createDirectories(saida.getParent());
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(new FileOutputStream(saida.toFile())))) {
            out.writeByte(TAG_COMPOUND);
            out.writeUTF("");

            out.writeByte(TAG_INT);
            out.writeUTF("DataVersion");
            out.writeInt(DATA_VERSION);

            out.writeByte(TAG_LIST);
            out.writeUTF("size");
            out.writeByte(TAG_INT);
            out.writeInt(3);
            out.writeInt(LADO);
            out.writeInt(LADO);
            out.writeInt(LADO);

            out.writeByte(TAG_LIST);
            out.writeUTF("palette");
            out.writeByte(TAG_COMPOUND);
            out.writeInt(1);
            out.writeByte(TAG_STRING);
            out.writeUTF("Name");
            out.writeUTF("minecraft:air");
            out.writeByte(TAG_END);

            listaVazia(out, "blocks");
            listaVazia(out, "entities");

            out.writeByte(TAG_END);
        }
        System.out.println("Gerado: " + saida);
    }

    private static void listaVazia(DataOutputStream out, String nome) throws IOException {
        out.writeByte(TAG_LIST);
        out.writeUTF(nome);
        out.writeByte(TAG_END);
        out.writeInt(0);
    }
}
