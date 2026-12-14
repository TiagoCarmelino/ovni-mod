package com.tiago.ovni.evento;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tiago.ovni.ModEntidades;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.entidade.OvniEntity;
import com.tiago.ovni.entidade.SombraEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Comandos (precisam de permissão de operador / cheats ligados):
 *   /ovni invocar [jogador]  - faz o OVNI aparecer
 *   /ovni sombra [jogador]   - faz uma sombra aparecer atrás do jogador
 *   /ovni luzes [jogador]    - apaga as luzes em volta do jogador
 *   /ovni feixe [jogador]    - o OVNI solta o feixe na hora (invoca um se não houver)
 *   /ovni embora             - manda todos os OVNIs embora (com a fuga)
 *   /ovni perto [jogador]   - (teste) a nave aparece parada bem em cima do jogador por ~60 s, sem fugir
 *   /ovni sumir              - remove na hora todos os OVNIs e sombras
 *   /ovni status             - dia do mundo, sorteio e chance da noite, espera, OVNI ativo
 *   /ovni sortear [agora]    - força o sorteio desta noite a cair (com "agora", aparece em até 1 s)
 *   /ovni zerar              - apaga a espera e o sorteio salvos no mundo
 *   /ovni marca [desenho|simples] - cria a marca do feixe no chão, na sua posição
 */
public final class ComandoOvni {
    private ComandoOvni() {}

    public static void registrar(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ovni")
                .requires(fonte -> fonte.hasPermission(2))
                .then(Commands.literal("invocar")
                        .executes(c -> invocar(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("jogador", EntityArgument.player())
                                .executes(c -> invocar(c.getSource(), EntityArgument.getPlayer(c, "jogador")))))
                .then(Commands.literal("sombra")
                        .executes(c -> sombra(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("jogador", EntityArgument.player())
                                .executes(c -> sombra(c.getSource(), EntityArgument.getPlayer(c, "jogador")))))
                .then(Commands.literal("luzes")
                        .executes(c -> luzes(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("jogador", EntityArgument.player())
                                .executes(c -> luzes(c.getSource(), EntityArgument.getPlayer(c, "jogador")))))
                .then(Commands.literal("feixe")
                        .executes(c -> feixe(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("jogador", EntityArgument.player())
                                .executes(c -> feixe(c.getSource(), EntityArgument.getPlayer(c, "jogador")))))
                .then(Commands.literal("perto")
                        .executes(c -> perto(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("jogador", EntityArgument.player())
                                .executes(c -> perto(c.getSource(), EntityArgument.getPlayer(c, "jogador")))))
                .then(Commands.literal("status").executes(c -> status(c.getSource())))
                .then(Commands.literal("sortear")
                        .executes(c -> sortear(c.getSource(), false))
                        .then(Commands.literal("agora").executes(c -> sortear(c.getSource(), true))))
                .then(Commands.literal("zerar").executes(c -> zerar(c.getSource())))
                .then(Commands.literal("embora").executes(c -> embora(c.getSource())))
                .then(Commands.literal("marca")
                        .executes(c -> marca(c.getSource(), null))
                        .then(Commands.literal("desenho").executes(c -> marca(c.getSource(), true)))
                        .then(Commands.literal("simples").executes(c -> marca(c.getSource(), false))))
                .then(Commands.literal("sumir").executes(c -> sumir(c.getSource()))));
    }

    private static int invocar(CommandSourceStack fonte, ServerPlayer jogador) {
        OvniEntity ovni = EventosOvni.invocar(jogador);
        if (ovni == null) {
            fonte.sendFailure(Component.literal(jaExiste(fonte) ? "Já há um OVNI observando outro jogador (só um por vez). Use /ovni sumir ou /ovni embora."
                    : "Não foi possível invocar o OVNI."));
            return 0;
        }
        fonte.sendSuccess(() -> Component.literal("O OVNI está observando " + jogador.getName().getString() + "..."), true);
        return 1;
    }

    /**
     * Só para testes: a nave aparece parada bem em cima do jogador, a alturaObservacao blocos (90 por padrão),
     * e fica ~60 s sem fugir, para comparar o estilo "cobrindo o céu" com o de longe. Depois vai embora.
     */
    private static int perto(CommandSourceStack fonte, ServerPlayer jogador) {
        OvniEntity ovni = EventosOvni.invocarPerto(jogador);
        if (ovni == null) {
            fonte.sendFailure(Component.literal(jaExiste(fonte) ? "Já há um OVNI observando outro jogador (só um por vez). Use /ovni sumir."
                    : "Não foi possível invocar o OVNI."));
            return 0;
        }
        int altura = (int) Math.round(ovni.getY() - jogador.getY());
        int segundos = OvniEntity.DURACAO_PERTO / 20;
        fonte.sendSuccess(() -> Component.literal("O OVNI parou em cima de " + jogador.getName().getString() + ", " + altura
                + " blocos acima. Fica " + segundos + " s sem fugir e depois vai embora (/ovni embora antes, se quiser)."), true);
        return 1;
    }

    private static boolean jaExiste(CommandSourceStack fonte) {
        return EventosOvni.ovniAtivo(fonte.getServer()) != null;
    }

    /**
     * Mostra o dia do mundo, o sorteio desta noite, a chance (com a lua), a espera que falta,
     * o OVNI ativo e quem está na superfície agora.
     */
    private static int status(CommandSourceStack fonte) {
        MinecraftServer server = fonte.getServer();
        ServerLevel mundo = server.overworld();
        EstadoOvni estado = EstadoOvni.de(server);
        long agora = mundo.getDayTime();
        long dia = Math.floorDiv(agora, EventosOvni.TICKS_POR_DIA);
        long hora = Math.floorMod(agora, EventosOvni.TICKS_POR_DIA);
        boolean noite = hora >= EventosOvni.INICIO_NOITE && hora < EventosOvni.FIM_NOITE;

        List<String> linhas = new ArrayList<>();
        linhas.add("§6OVNI – status");
        linhas.add("Dia do mundo: " + (dia + 1) + " (hora " + hora + ", " + (noite ? "noite" : "dia") + ")"
                + (OvniConfig.ATIVO.get() ? "" : " §c[eventosAtivos desligado]"));

        String lua = EventosOvni.luaNova(mundo) ? "lua nova, chance ×" + OvniConfig.MULTIPLICADOR_LUA_NOVA.get()
                : "fase da lua " + mundo.getMoonPhase() + " (lua nova é a 4)";
        linhas.add(String.format("Chance desta noite: %.1f%% (%s)", EventosOvni.chanceDaNoite(mundo), lua));

        String sorteio;
        if (estado.noiteSorteada != dia) {
            sorteio = noite ? "ainda não feito" : "à noite (começa na hora " + EventosOvni.INICIO_NOITE + ", daqui a ~"
                    + EventosOvni.segundos(EventosOvni.INICIO_NOITE - hora) + ")";
        } else if (!estado.motivoSemSorteio.isEmpty()) {
            sorteio = "sem sorteio hoje: " + estado.motivoSemSorteio;
        } else if (!estado.caiu) {
            sorteio = String.format("feito, não caiu (chance %.1f%%)", estado.chanceUsada);
        } else if (estado.momento >= 0L) {
            sorteio = (estado.forcado ? "forçado por comando" : "caiu") + ", a nave aparece daqui a ~"
                    + EventosOvni.segundos(estado.momento - agora);
        } else {
            sorteio = "caiu, a nave já apareceu";
        }
        linhas.add("Sorteio de hoje: " + sorteio);

        int minimo = OvniConfig.DIA_MINIMO.get();
        if (dia + 1 < minimo) linhas.add("Dia mínimo: " + minimo + " (faltam " + (minimo - dia - 1) + " dia(s))");
        long espera = EventosOvni.diasDeEsperaRestantes(estado, dia);
        linhas.add(estado.ultimoDia == EstadoOvni.NUNCA ? "Última aparição: nenhuma ainda"
                : "Última aparição: dia " + (estado.ultimoDia + 1) + "; espera: "
                        + (espera > 0 ? "faltam " + espera + " dia(s)" : "acabou"));

        OvniEntity ovni = EventosOvni.ovniAtivo(server);
        if (ovni == null) {
            linhas.add("OVNI ativo: nenhum");
        } else {
            UUID alvoId = ovni.alvoId();
            ServerPlayer alvo = alvoId == null ? null : server.getPlayerList().getPlayer(alvoId);
            String nome = alvo == null ? "ninguém" : alvo.getName().getString();
            String fase = ovni.ativa() ? "observando " + nome + (ovni.paradaPerto() ? ", parada em cima pelo /ovni perto" : "") : "indo embora";
            linhas.add("OVNI ativo: sim, " + fase + " (" + ovni.level().dimension().location() + ")");
        }

        StringBuilder superficie = new StringBuilder();
        for (ServerPlayer jogador : server.getPlayerList().getPlayers()) {
            if (!superficie.isEmpty()) superficie.append(", ");
            superficie.append(jogador.getName().getString()).append(EventosOvni.naSuperficie(jogador) ? " §asim§r" : " §cnão§r");
        }
        linhas.add("Na superfície do Overworld: " + (superficie.isEmpty() ? "ninguém online" : superficie));

        Component texto = Component.literal(String.join("\n", linhas));
        fonte.sendSuccess(() -> texto, false);
        return 1;
    }

    /** Força o sorteio desta noite a cair, ignorando dia mínimo, espera e chance. */
    private static int sortear(CommandSourceStack fonte, boolean agoraMesmo) {
        MinecraftServer server = fonte.getServer();
        ServerLevel mundo = server.overworld();
        EstadoOvni estado = EstadoOvni.de(server);
        long agora = mundo.getDayTime();
        long dia = Math.floorDiv(agora, EventosOvni.TICKS_POR_DIA);
        long hora = Math.floorMod(agora, EventosOvni.TICKS_POR_DIA);
        String msg = EventosOvni.sortearNoite(mundo, estado, dia, hora, true);
        if (agoraMesmo) {
            estado.momento = agora;
            estado.setDirty();
            msg = "Sorteio forçado: a nave aparece em até 1 s para um jogador na superfície (sorteado).";
        }
        final String texto = msg;
        fonte.sendSuccess(() -> Component.literal(texto), true);
        return 1;
    }

    /** Apaga o estado salvo: sem espera e sem sorteio desta noite (a noite atual será sorteada de novo). */
    private static int zerar(CommandSourceStack fonte) {
        EstadoOvni.de(fonte.getServer()).zerar();
        fonte.sendSuccess(() -> Component.literal("Estado do OVNI zerado: sem espera, e a noite atual será sorteada de novo."), true);
        return 1;
    }

    private static int sombra(CommandSourceStack fonte, ServerPlayer jogador) {
        if (!Sombras.tentarInvocar(jogador, true)) {
            fonte.sendFailure(Component.literal("Não achei um lugar para a sombra aparecer atrás de você."));
            return 0;
        }
        fonte.sendSuccess(() -> Component.literal("Uma sombra apareceu atrás de " + jogador.getName().getString() + "..."), true);
        return 1;
    }

    /** Faz o OVNI que observa o jogador soltar o feixe na hora (invoca um se não houver). */
    private static int feixe(CommandSourceStack fonte, ServerPlayer jogador) {
        boolean jaTinha = EventosOvni.encontrarOvni(jogador) != null;
        OvniEntity ovni = EventosOvni.invocar(jogador);
        if (ovni == null || !ovni.soltarFeixe()) {
            fonte.sendFailure(Component.literal("Não foi possível soltar o feixe (o OVNI está indo embora, ou já observa outro jogador?)."));
            return 0;
        }
        String msg = jaTinha
                ? "O OVNI soltou o feixe."
                : "Não havia OVNI: invoquei um e ele soltou o feixe (vire para procurar).";
        fonte.sendSuccess(() -> Component.literal(msg), true);
        return 1;
    }

    private static int luzes(CommandSourceStack fonte, ServerPlayer jogador) {
        int n = Luzes.piscar(jogador.serverLevel(), jogador.blockPosition(), 8, 20);
        fonte.sendSuccess(() -> Component.literal(n + " luz(es) apagada(s)."), true);
        return n;
    }

    private static int embora(CommandSourceStack fonte) {
        int n = 0;
        for (ServerLevel level : fonte.getServer().getAllLevels()) {
            for (OvniEntity ovni : level.getEntities(ModEntidades.OVNI.get(), e -> true)) {
                ovni.irEmbora();
                n++;
            }
        }
        final int total = n;
        fonte.sendSuccess(() -> Component.literal(total + " OVNI(s) foram embora."), true);
        return total;
    }

    /**
     * Cria a marca do feixe no chão, centrada na posição de quem rodou o comando. Sem argumento,
     * o desenho sai com a chance do config. Vale mesmo com {@code marcasNoChao} desligado (é para testar).
     */
    private static int marca(CommandSourceStack fonte, Boolean desenho) {
        ServerLevel level = fonte.getLevel();
        BlockPos centro = BlockPos.containing(fonte.getPosition());
        boolean comDesenho = desenho != null ? desenho : MarcasNoChao.sortearDesenho(level.getRandom());
        MarcasNoChao.Resultado r = MarcasNoChao.criar(level, centro, OvniConfig.RAIO_MARCA.get(), comDesenho);
        String texto = "Marca " + (r.desenho() ? "com desenho" : "simples") + " em " + centro.getX() + " " + centro.getZ()
                + ": " + r.mudados() + " bloco(s) mudado(s)"
                + (r.protegidas() > 0 ? ", " + r.protegidas() + " coluna(s) protegida(s) por baú ou cama" : "") + ".";
        fonte.sendSuccess(() -> Component.literal(texto), true);
        return r.mudados();
    }

    private static int sumir(CommandSourceStack fonte) throws CommandSyntaxException {
        int n = 0;
        for (ServerLevel level : fonte.getServer().getAllLevels()) {
            for (OvniEntity ovni : level.getEntities(ModEntidades.OVNI.get(), e -> true)) {
                ovni.discard();
                n++;
            }
            for (SombraEntity sombra : level.getEntities(ModEntidades.SOMBRA.get(), e -> true)) {
                sombra.discard();
                n++;
            }
        }
        Luzes.restaurarTudo(fonte.getServer());
        final int total = n;
        fonte.sendSuccess(() -> Component.literal(total + " entidade(s) removida(s) e luzes temporárias restauradas."), true);
        return total;
    }
}
