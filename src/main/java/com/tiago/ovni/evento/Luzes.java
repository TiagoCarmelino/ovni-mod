package com.tiago.ovni.evento;

import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.bloco.ModBlocos;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Mexe com as luzes do mundo sem estragar nada:
 * <ul>
 *   <li>apaga tochas e lanternas, trocando pela versão apagada (mesmo formato e direção, sem luz).
 *       Com {@code luzesVoltamSozinhas} elas reacendem depois de alguns segundos; sem, ficam apagadas
 *       (salvas no mundo) até o jogador reacender com isqueiro ou tocha;</li>
 *   <li>coloca blocos de luz invisíveis ({@code minecraft:light}) na coluna do feixe e onde ele bate
 *       no chão, e tira quando o feixe acaba.</li>
 * </ul>
 * O que é temporário é guardado e restaurado: se o servidor fechar no meio, volta antes de salvar.
 */
public final class Luzes {
    /** Tocha/lanterna que vai reacender sozinha (só com luzesVoltamSozinhas = true). */
    private record Apagada(ResourceKey<Level> dimensao, BlockPos pos, long voltaEm) {}

    /** Mancha de luz do feixe de um OVNI: os blocos de luz (e o que tinha antes em cada um) e quando some. */
    private record LuzFeixe(ResourceKey<Level> dimensao, Map<BlockPos, BlockState> originais, long expiraEm) {}

    private static final List<Apagada> APAGADAS = new ArrayList<>();
    /** Uma mancha por OVNI (chave = UUID do OVNI). */
    private static final Map<UUID, LuzFeixe> LUZES_FEIXE = new HashMap<>();

    private Luzes() {}

    // ------------------------------------------------------------------
    // Tochas e lanternas
    // ------------------------------------------------------------------

    /**
     * Apaga tochas e lanternas (normais e de alma) em volta do centro, trocando pela versão apagada.
     * Tochas de outros mods não são mexidas.
     */
    public static int piscar(ServerLevel level, BlockPos centro, int raio, int maximo) {
        long agora = level.getGameTime();
        boolean voltam = OvniConfig.LUZES_VOLTAM.get();
        int apagadas = 0;

        for (BlockPos p : BlockPos.betweenClosed(centro.offset(-raio, -raio, -raio), centro.offset(raio, raio, raio))) {
            if (apagadas >= maximo) break;
            // Só o que tem versão apagada; uma tocha já apagada não entra aqui
            BlockState apagada = ModBlocos.apagar(level.getBlockState(p));
            if (apagada == null) continue;
            if (level.random.nextFloat() > 0.7F) continue;

            BlockPos fixo = p.immutable();
            level.setBlock(fixo, apagada, Block.UPDATE_ALL);
            if (voltam) {
                APAGADAS.add(new Apagada(level.dimension(), fixo, agora + 60 + level.random.nextInt(100)));
            }
            apagadas++;
        }

        if (apagadas > 0) {
            level.playSound(null, centro, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 0.6F);
        }
        return apagadas;
    }

    // ------------------------------------------------------------------
    // Luz do feixe
    // ------------------------------------------------------------------

    /**
     * Coloca (ou mantém) a mancha de luz do feixe deste OVNI nas posições dadas.
     * Luzes que continuam no mesmo lugar só têm o prazo renovado; as que saíram da lista
     * (o OVNI andou) são tiradas e as novas são colocadas.
     * Só coloca em blocos de ar; onde não for ar, aquele ponto fica sem luz nesse momento.
     *
     * @param duracaoTicks por quanto tempo a mancha fica se ninguém chamar de novo (rede de segurança)
     */
    public static void luzDoFeixe(ServerLevel level, UUID dono, List<BlockPos> posicoes, int nivel, int duracaoTicks) {
        long expira = level.getGameTime() + duracaoTicks;
        LuzFeixe atual = LUZES_FEIXE.remove(dono);
        if (atual != null && !atual.dimensao().equals(level.dimension())) {
            removerLuzes(level.getServer(), atual);
            atual = null;
        }

        Set<BlockPos> novas = new HashSet<>();
        for (BlockPos p : posicoes) novas.add(p.immutable());

        BlockState luz = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, nivel);
        // Mantém as que continuam (e ainda são luz nossa), tira as que saíram. As que ficam mudam de nível
        // na entrada e na saída suaves do feixe.
        Map<BlockPos, BlockState> nossas = new HashMap<>();
        if (atual != null) {
            for (Map.Entry<BlockPos, BlockState> e : atual.originais().entrySet()) {
                BlockState agora = level.getBlockState(e.getKey());
                if (novas.contains(e.getKey()) && agora.is(Blocks.LIGHT)) {
                    if (agora.getValue(LightBlock.LEVEL) != nivel) level.setBlock(e.getKey(), luz, Block.UPDATE_ALL);
                    nossas.put(e.getKey(), e.getValue());
                } else {
                    removerLuz(level, e.getKey(), e.getValue());
                }
            }
        }

        // Coloca as novas. Não ocupa o lugar da luz de outro OVNI
        // (tochas apagadas não são ar, então já ficam de fora)
        for (BlockPos p : novas) {
            if (nossas.containsKey(p)) continue;
            if (!level.isLoaded(p) || ocupadaPorLuzDoFeixe(level.dimension(), p)) continue;
            BlockState original = level.getBlockState(p);
            if (!original.isAir()) continue;
            if (level.setBlock(p, luz, Block.UPDATE_ALL)) {
                nossas.put(p, original);
            }
        }

        if (!nossas.isEmpty()) {
            LUZES_FEIXE.put(dono, new LuzFeixe(level.dimension(), nossas, expira));
        }
    }

    /** Tira a mancha de luz do feixe deste OVNI na hora (feixe acabou, OVNI fugiu ou sumiu). */
    public static void apagarLuzDoFeixe(MinecraftServer server, UUID dono) {
        LuzFeixe luz = LUZES_FEIXE.remove(dono);
        if (luz != null) removerLuzes(server, luz);
    }

    private static void removerLuzes(MinecraftServer server, LuzFeixe mancha) {
        ServerLevel level = server.getLevel(mancha.dimensao());
        if (level == null) return;
        mancha.originais().forEach((pos, original) -> removerLuz(level, pos, original));
    }

    private static void removerLuz(ServerLevel level, BlockPos pos, BlockState original) {
        // Só desfaz se ainda for a nossa luz (alguém pode ter colocado outro bloco ali)
        if (level.getBlockState(pos).is(Blocks.LIGHT)) {
            level.setBlock(pos, original, Block.UPDATE_ALL);
        }
    }

    private static boolean ocupadaPorLuzDoFeixe(ResourceKey<Level> dimensao, BlockPos pos) {
        for (LuzFeixe l : LUZES_FEIXE.values()) {
            if (l.dimensao().equals(dimensao) && l.originais().containsKey(pos)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Tick e restauração
    // ------------------------------------------------------------------

    public static void tick(MinecraftServer server) {
        if (!APAGADAS.isEmpty()) {
            Iterator<Apagada> it = APAGADAS.iterator();
            while (it.hasNext()) {
                Apagada a = it.next();
                ServerLevel level = server.getLevel(a.dimensao());
                if (level == null) {
                    it.remove();
                } else if (level.getGameTime() >= a.voltaEm()) {
                    restaurar(level, a);
                    it.remove();
                }
            }
        }

        if (!LUZES_FEIXE.isEmpty()) {
            Iterator<LuzFeixe> it = LUZES_FEIXE.values().iterator();
            while (it.hasNext()) {
                LuzFeixe l = it.next();
                ServerLevel level = server.getLevel(l.dimensao());
                if (level == null) {
                    it.remove();
                } else if (level.getGameTime() >= l.expiraEm()) {
                    it.remove();
                    removerLuzes(server, l);
                }
            }
        }
    }

    /**
     * Devolve o que é temporário ao normal: tochas marcadas para voltar sozinhas reacendem e as luzes do
     * feixe somem. Chamado ao fechar o servidor. Tochas apagadas "de vez" ficam como estão (salvas no mundo).
     */
    public static void restaurarTudo(MinecraftServer server) {
        for (Apagada a : APAGADAS) {
            ServerLevel level = server.getLevel(a.dimensao());
            if (level != null) restaurar(level, a);
        }
        APAGADAS.clear();

        List<LuzFeixe> luzes = new ArrayList<>(LUZES_FEIXE.values());
        LUZES_FEIXE.clear();
        for (LuzFeixe l : luzes) removerLuzes(server, l);
    }

    private static void restaurar(ServerLevel level, Apagada a) {
        if (!level.isLoaded(a.pos())) return; // Fica apagada no mundo; dá pra reacender na mão
        // Se o jogador já reacendeu ou quebrou, não é mais uma tocha apagada: não faz nada
        BlockState acesa = ModBlocos.acender(level.getBlockState(a.pos()));
        if (acesa != null) {
            level.setBlock(a.pos(), acesa, Block.UPDATE_ALL);
        }
    }
}
