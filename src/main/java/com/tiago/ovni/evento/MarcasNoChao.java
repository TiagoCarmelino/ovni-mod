package com.tiago.ovni.evento;

import com.tiago.ovni.OvniConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BedBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * A marca que fica no chão onde o feixe bateu, quando a nave vai embora: um círculo de grama
 * queimada (terra grossa, com um anel de podzol na borda), sem flores nem grama alta. Às vezes
 * ({@code chanceDesenho}) o círculo tem um desenho geométrico: anéis concêntricos e raios retos.
 * Numa plantação, nada é queimado: o desenho é feito "deitando" a plantação (volta a ser broto) e o
 * anel da borda fica só com a terra arada.
 *
 * Só mexe em grama, terra, flores e plantações, e só no bloco do topo de cada coluna. Uma coluna
 * cujo topo é qualquer outra coisa (madeira, pedra, tocha, placa, muda...) fica intacta, e nada muda
 * a até {@link #RAIO_PROTEGIDO} blocos de um baú, barril, shulker, baú do Ender ou cama.
 */
public final class MarcasNoChao {
    /** Distância (horizontal, e também na vertical) de baús e camas em que nada é mexido. */
    public static final int RAIO_PROTEGIDO = 8;
    /** A marca acompanha o relevo, mas não desce nem sobe mais do que isto em relação ao centro. */
    private static final int DESNIVEL_MAXIMO = 8;

    private MarcasNoChao() {}

    /** Resultado de uma marca: blocos trocados e colunas puladas por proteção. */
    public record Resultado(int mudados, int protegidas, boolean desenho) {}

    public static boolean sortearDesenho(RandomSource random) {
        return random.nextDouble() * 100.0 < OvniConfig.CHANCE_DESENHO.get();
    }

    /**
     * Cria a marca com centro nesta coluna (a altura de {@code centro} é ignorada: cada coluna usa o
     * próprio topo, e o topo da coluna do centro é a referência do desnível).
     */
    public static Resultado criar(ServerLevel level, BlockPos centro, int raio, boolean desenho) {
        RandomSource random = RandomSource.create(centro.asLong() ^ level.getGameTime());
        List<BlockPos> protegidos = procurarProtegidos(level, centro, raio + RAIO_PROTEGIDO);
        Desenho forma = desenho ? Desenho.sortear(random, raio) : null;
        int mudados = 0;
        int puladas = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        double limite = (raio + 0.5) * (raio + 0.5);
        int referencia = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, centro.getX(), centro.getZ()) - 1;

        for (int dx = -raio; dx <= raio; dx++) {
            for (int dz = -raio; dz <= raio; dz++) {
                double d2 = dx * dx + dz * dz;
                if (d2 > limite) continue;
                int x = centro.getX() + dx;
                int z = centro.getZ() + dz;
                if (!level.isLoaded(p.set(x, centro.getY(), z))) continue;
                int topo = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (Math.abs(topo - referencia) > DESNIVEL_MAXIMO) continue;
                if (perto(protegidos, x, topo, z)) {
                    puladas++;
                    continue;
                }
                double d = Math.sqrt(d2);
                boolean anel = d > raio - 1.0;
                boolean linha = forma != null && forma.contem(dx, dz, d);
                mudados += marcarColuna(level, new BlockPos(x, topo, z), anel, linha, forma != null, random);
            }
        }
        return new Resultado(mudados, puladas, desenho);
    }

    /** Troca o topo de uma coluna e tira a planta de cima. Devolve quantos blocos mudaram. */
    private static int marcarColuna(ServerLevel level, BlockPos chao, boolean anel, boolean linha, boolean comDesenho, RandomSource random) {
        BlockState solo = level.getBlockState(chao);
        BlockPos acima = chao.above();
        BlockState planta = level.getBlockState(acima);
        if (!soloPermitido(solo)) return 0;
        boolean temPlanta = !planta.isAir();
        if (temPlanta && !plantaPermitida(planta)) return 0; // tocha, placa, muda, tapete...: fica tudo como está

        int mudados = 0;
        // Plantação: nunca queima. O desenho e o anel "deitam" a plantação.
        if (planta.getBlock() instanceof CropBlock cultivo) {
            BlockState novo = null;
            if (anel) {
                novo = Blocks.AIR.defaultBlockState(); // anel: só a terra arada
            } else if (!comDesenho || linha) {
                novo = cultivo.getStateForAge(0); // trigo deitado
            }
            if (novo != null && novo != planta) {
                level.setBlock(acima, novo, Block.UPDATE_ALL);
                mudados++;
            }
            return mudados;
        }
        if (solo.is(Blocks.FARMLAND)) return 0; // terra arada sem nada plantado: fica

        // Flores e grama alta somem em todo o círculo.
        if (temPlanta) mudados += tirarPlanta(level, acima, planta);

        BlockState novo;
        if (anel) {
            novo = Blocks.PODZOL.defaultBlockState();
        } else if (comDesenho) {
            if (!linha) return mudados; // com desenho, a grama entre as linhas continua
            novo = Blocks.COARSE_DIRT.defaultBlockState();
        } else {
            novo = random.nextInt(7) == 0 ? Blocks.PODZOL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
        }
        if (!solo.is(novo.getBlock())) {
            level.setBlock(chao, novo, Block.UPDATE_ALL);
            mudados++;
        }
        return mudados;
    }

    private static int tirarPlanta(ServerLevel level, BlockPos pos, BlockState planta) {
        int mudados = 0;
        // Plantas de dois blocos: tira primeiro a metade de cima, sem soltar item.
        BlockPos cima = pos.above();
        if (plantaPermitida(level.getBlockState(cima)) && level.getBlockState(cima).is(planta.getBlock())) {
            level.setBlock(cima, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            mudados++;
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return mudados + 1;
    }

    /** O chão que a marca pode trocar: só grama e terra (inclusive terra arada, que nunca é queimada). */
    public static boolean soloPermitido(BlockState s) {
        return s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.PODZOL)
                || s.is(Blocks.ROOTED_DIRT) || s.is(Blocks.MYCELIUM) || s.is(Blocks.FARMLAND);
    }

    /** As plantas que a marca pode tirar ou deitar: grama, samambaia, flores e plantações. */
    public static boolean plantaPermitida(BlockState s) {
        return s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.LARGE_FERN)
                || s.is(BlockTags.SMALL_FLOWERS) || s.is(BlockTags.TALL_FLOWERS)
                || s.getBlock() instanceof CropBlock;
    }

    /** Baús, barris, shulkers, baús do Ender e camas em volta (pelos block entities dos chunks carregados). */
    private static List<BlockPos> procurarProtegidos(ServerLevel level, BlockPos centro, int alcance) {
        List<BlockPos> lista = new ArrayList<>();
        int cx0 = (centro.getX() - alcance) >> 4;
        int cx1 = (centro.getX() + alcance) >> 4;
        int cz0 = (centro.getZ() - alcance) >> 4;
        int cz1 = (centro.getZ() + alcance) >> 4;
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity
                            || be instanceof EnderChestBlockEntity || be instanceof BedBlockEntity) {
                        lista.add(be.getBlockPos());
                    }
                }
            }
        }
        return lista;
    }

    private static boolean perto(List<BlockPos> protegidos, int x, int y, int z) {
        for (BlockPos b : protegidos) {
            int dx = b.getX() - x;
            int dz = b.getZ() - z;
            if (dx * dx + dz * dz <= RAIO_PROTEGIDO * RAIO_PROTEGIDO && Math.abs(b.getY() - y) <= RAIO_PROTEGIDO) return true;
        }
        return false;
    }

    /** O desenho geométrico: um ou dois anéis internos, um ponto no centro e de 0 a 8 raios retos. */
    private record Desenho(double[] aneis, int raios, double giro, int raio) {
        static Desenho sortear(RandomSource random, int raio) {
            int quantosAneis = raio >= 7 ? 2 : 1;
            double[] aneis = new double[quantosAneis];
            for (int i = 0; i < quantosAneis; i++) {
                aneis[i] = raio * (i + 1) / (quantosAneis + 1.0) + (random.nextDouble() - 0.5) * 0.4;
            }
            int[] opcoes = {0, 3, 4, 6, 8};
            return new Desenho(aneis, opcoes[random.nextInt(opcoes.length)], random.nextDouble() * Math.PI, raio);
        }

        boolean contem(int dx, int dz, double d) {
            if (d < 0.75) return true; // ponto do centro
            for (double a : this.aneis) {
                if (Math.abs(d - a) < 0.5) return true;
            }
            for (int i = 0; i < this.raios; i++) {
                double ang = this.giro + i * Mth.TWO_PI / this.raios;
                double ux = Math.cos(ang);
                double uz = Math.sin(ang);
                double ao = dx * ux + dz * uz;          // ao longo do raio
                double lado = Math.abs(-dx * uz + dz * ux); // distância até a linha
                if (ao > 0.0 && lado < 0.5) return true;
            }
            return false;
        }
    }
}
