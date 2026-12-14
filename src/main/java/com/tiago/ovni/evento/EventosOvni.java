package com.tiago.ovni.evento;

import com.tiago.ovni.ModEntidades;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.OvniMod;
import com.tiago.ovni.entidade.OvniEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Decide quando o OVNI aparece sozinho.
 *
 * Um sorteio por noite para o servidor inteiro, no começo da noite. Se cair, a nave aparece num
 * momento aleatório daquela noite, para um jogador sorteado entre os que estão na superfície do
 * Overworld. Se ninguém estiver, tenta de novo um minuto depois, até a noite acabar. Nunca antes do
 * {@code diaMinimo}, e depois de uma aparição ficam {@code diasDeEspera} dias sem nenhuma. Tudo isso
 * fica salvo no mundo ({@link EstadoOvni}). Só existe um OVNI por vez.
 */
public final class EventosOvni {
    public static final long TICKS_POR_DIA = 24000L;
    /** A noite vai do pôr do sol (13000) ao amanhecer (23000), em hora do dia. */
    public static final long INICIO_NOITE = 13000L;
    public static final long FIM_NOITE = 23000L;
    /** Última hora do dia em que a nave ainda é marcada para aparecer: sobra tempo para o encontro. */
    private static final long ULTIMO_MOMENTO = 21000L;
    /** Sem ninguém na superfície, tenta de novo depois deste tempo (1 minuto). */
    private static final long ESPERA_NOVA_TENTATIVA = 1200L;
    /** Na lua nova, {@code getMoonPhase} vale 4. */
    private static final int LUA_NOVA = 4;

    private EventosOvni() {}

    public static void aCadaTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        Luzes.tick(server);
        if (server.getTickCount() % 20 != 0) return;
        verificarNoite(server);
    }

    // ---------------- Sorteio e momento da aparição ----------------

    private static void verificarNoite(MinecraftServer server) {
        ServerLevel mundo = server.overworld();
        EstadoOvni estado = EstadoOvni.de(server);
        long agora = mundo.getDayTime();
        long dia = Math.floorDiv(agora, TICKS_POR_DIA);
        long hora = Math.floorMod(agora, TICKS_POR_DIA);

        // O relógio voltou (/time set): a espera e o sorteio guardados passam a valer a partir de agora.
        if (estado.ultimoDia != EstadoOvni.NUNCA && estado.ultimoDia > dia) {
            estado.ultimoDia = EstadoOvni.NUNCA;
            estado.setDirty();
        }
        if (estado.noiteSorteada != EstadoOvni.NUNCA && estado.noiteSorteada > dia) {
            estado.noiteSorteada = EstadoOvni.NUNCA;
            estado.momento = -1L;
            estado.setDirty();
        }

        boolean noite = hora >= INICIO_NOITE && hora < FIM_NOITE;
        if (noite && estado.noiteSorteada != dia) sortearNoite(mundo, estado, dia, hora, false);

        // Um momento marcado só vale na própria noite (o forçado por comando vale até de dia).
        if (estado.momento < 0L) return;
        if (estado.noiteSorteada != dia || (!estado.forcado && hora >= FIM_NOITE)) {
            estado.momento = -1L;
            estado.forcado = false;
            estado.setDirty();
            return;
        }
        if (!estado.forcado && !noite) return;
        if (agora < estado.momento) return;
        if (!OvniConfig.ATIVO.get() && !estado.forcado) {
            estado.momento = -1L;
            estado.setDirty();
            return;
        }

        if (ovniAtivo(server) != null) {
            adiar(estado, agora);
            return;
        }
        List<ServerPlayer> elegiveis = elegiveis(server);
        if (elegiveis.isEmpty()) {
            adiar(estado, agora);
            return;
        }
        ServerPlayer escolhido = elegiveis.get(mundo.getRandom().nextInt(elegiveis.size()));
        if (invocar(escolhido) == null) {
            adiar(estado, agora);
            return;
        }
        OvniMod.LOGGER.info("OVNI apareceu sozinho para {} (dia {})", escolhido.getName().getString(), dia + 1);
        estado.ultimoDia = dia;
        estado.momento = -1L;
        estado.forcado = false;
        estado.setDirty();
    }

    private static void adiar(EstadoOvni estado, long agora) {
        estado.momento = agora + ESPERA_NOVA_TENTATIVA;
        estado.setDirty();
    }

    /**
     * O sorteio da noite deste {@code dia}. Com {@code forcar}, ignora as regras e a chance (comando).
     * Devolve a mensagem que descreve o resultado.
     */
    static String sortearNoite(ServerLevel mundo, EstadoOvni estado, long dia, long hora, boolean forcar) {
        estado.noiteSorteada = dia;
        estado.caiu = false;
        estado.momento = -1L;
        estado.forcado = forcar;
        estado.chanceUsada = chanceDaNoite(mundo);
        estado.motivoSemSorteio = forcar ? "" : motivoSemSorteio(estado, dia);
        estado.setDirty();
        if (!estado.motivoSemSorteio.isEmpty()) return "Sem sorteio esta noite: " + estado.motivoSemSorteio + ".";

        double rolagem = mundo.getRandom().nextDouble() * 100.0;
        estado.caiu = forcar || rolagem < estado.chanceUsada;
        if (!estado.caiu) {
            return String.format("Sorteio da noite: não caiu (tirou %.1f, precisava de menos de %.1f).", rolagem, estado.chanceUsada);
        }
        // Um momento aleatório entre agora (ou o pôr do sol) e o fim da janela.
        long inicio = Math.max(hora, INICIO_NOITE);
        long fim = Math.max(inicio, ULTIMO_MOMENTO);
        long horaDoMomento = inicio + (fim > inicio ? mundo.getRandom().nextInt((int) (fim - inicio)) : 0);
        estado.momento = dia * TICKS_POR_DIA + horaDoMomento;
        estado.setDirty();
        return "Sorteio da noite: caiu! A nave aparece daqui a ~" + segundos(horaDoMomento - hora) + ".";
    }

    /** Vazio se a noite pode ter sorteio; senão, o motivo. */
    static String motivoSemSorteio(EstadoOvni estado, long dia) {
        if (!OvniConfig.ATIVO.get()) return "eventosAtivos está desligado";
        if (dia + 1 < OvniConfig.DIA_MINIMO.get()) {
            return "ainda é o dia " + (dia + 1) + " (o mínimo é o dia " + OvniConfig.DIA_MINIMO.get() + ")";
        }
        long faltam = diasDeEsperaRestantes(estado, dia);
        if (faltam > 0) return "espera depois da última aparição (faltam " + faltam + " dia(s))";
        return "";
    }

    /** Quantos dias ainda faltam de espera depois da última aparição (0 = pode). */
    static long diasDeEsperaRestantes(EstadoOvni estado, long dia) {
        if (estado.ultimoDia == EstadoOvni.NUNCA) return 0L;
        return Math.max(0L, estado.ultimoDia + OvniConfig.DIAS_DE_ESPERA.get() + 1L - dia);
    }

    /** Chance desta noite, em %, já com a lua nova. */
    static double chanceDaNoite(ServerLevel mundo) {
        double chance = OvniConfig.CHANCE_NOITE.get();
        if (luaNova(mundo)) chance *= OvniConfig.MULTIPLICADOR_LUA_NOVA.get();
        return Math.min(100.0, chance);
    }

    static boolean luaNova(ServerLevel mundo) {
        return mundo.getMoonPhase() == LUA_NOVA;
    }

    static String segundos(long ticks) {
        long s = Math.max(0L, ticks / 20L);
        return s >= 60L ? (s / 60L) + " min " + (s % 60L) + " s" : s + " s";
    }

    // ---------------- Jogadores ----------------

    /** Jogadores que podem ser escolhidos agora: vivos, fora do modo espectador, na superfície do Overworld. */
    public static List<ServerPlayer> elegiveis(MinecraftServer server) {
        List<ServerPlayer> lista = new ArrayList<>();
        for (ServerPlayer jogador : server.getPlayerList().getPlayers()) {
            if (jogador.isAlive() && !jogador.isSpectator() && naSuperficie(jogador)) lista.add(jogador);
        }
        return lista;
    }

    /**
     * Na superfície do Overworld: no máximo {@code profundidadeMaximaSuperficie} blocos abaixo do terreno
     * naquele ponto, sem contar folhas. Dentro de casa ou debaixo de árvore conta; caverna e mina não.
     * O Nether e o End nunca contam.
     */
    public static boolean naSuperficie(Player jogador) {
        Level level = jogador.level();
        if (level.dimension() != Level.OVERWORLD) return false;
        int superficie = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, jogador.getBlockX(), jogador.getBlockZ());
        return jogador.getBlockY() >= superficie - OvniConfig.PROFUNDIDADE_SUPERFICIE.get();
    }

    /** O jogador observado e quem estiver a até {@link OvniEntity#RAIO_GRUPO} blocos dele, no mesmo mundo. */
    public static List<ServerPlayer> grupo(ServerPlayer observado) {
        List<ServerPlayer> lista = new ArrayList<>();
        lista.add(observado);
        double raio2 = OvniEntity.RAIO_GRUPO * OvniEntity.RAIO_GRUPO;
        for (ServerPlayer outro : observado.serverLevel().players()) {
            if (outro != observado && outro.isAlive() && !outro.isSpectator() && outro.distanceToSqr(observado) <= raio2) {
                lista.add(outro);
            }
        }
        return lista;
    }

    // ---------------- A nave ----------------

    /** O OVNI que existe agora no servidor (só pode haver um), ou null. */
    @Nullable
    public static OvniEntity ovniAtivo(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (OvniEntity ovni : level.getEntities(ModEntidades.OVNI.get(), e -> e.isAlive())) {
                return ovni;
            }
        }
        return null;
    }

    @Nullable
    public static OvniEntity encontrarOvni(ServerPlayer jogador) {
        OvniEntity ovni = ovniAtivo(jogador.server);
        return ovni != null && ovni.observando(jogador) ? ovni : null;
    }

    /**
     * Faz o OVNI aparecer para este jogador (ou devolve o que já está observando). Null se já há
     * outro OVNI no mundo: só um por vez.
     */
    @Nullable
    public static OvniEntity invocar(ServerPlayer jogador) {
        OvniEntity existente = ovniAtivo(jogador.server);
        if (existente != null) return existente.observando(jogador) ? existente : null;

        ServerLevel level = jogador.serverLevel();
        OvniEntity ovni = ModEntidades.OVNI.get().create(level);
        if (ovni == null) return null;

        ovni.comecarObservar(jogador);
        level.addFreshEntity(ovni);

        if (OvniConfig.MENSAGENS.get()) {
            jogador.displayClientMessage(Component.translatable("ovni.mensagem.observado")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        return ovni;
    }

    /**
     * Só para testes (/ovni perto): a nave aparece parada bem em cima do jogador por ~60 s, sem fugir.
     * Um OVNI que já observava este jogador, ou que estava indo embora, é trocado por ela. Null se outro
     * jogador está sendo observado: continua valendo um por vez.
     */
    @Nullable
    public static OvniEntity invocarPerto(ServerPlayer jogador) {
        OvniEntity existente = ovniAtivo(jogador.server);
        if (existente != null) {
            if (existente.ativa() && !existente.observando(jogador)) return null;
            existente.discard();
        }
        ServerLevel level = jogador.serverLevel();
        OvniEntity ovni = ModEntidades.OVNI.get().create(level);
        if (ovni == null) return null;
        ovni.ficarPerto(jogador, OvniEntity.DURACAO_PERTO);
        level.addFreshEntity(ovni);
        return ovni;
    }
}
