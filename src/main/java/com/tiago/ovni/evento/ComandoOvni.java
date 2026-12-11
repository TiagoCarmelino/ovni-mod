package com.tiago.ovni.evento;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tiago.ovni.ModEntidades;
import com.tiago.ovni.entidade.OvniEntity;
import com.tiago.ovni.entidade.SombraEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Comandos (precisam de permissão de operador / cheats ligados):
 *   /ovni invocar [jogador]  - faz o OVNI aparecer
 *   /ovni sombra [jogador]   - faz uma sombra aparecer atrás do jogador
 *   /ovni luzes [jogador]    - apaga as luzes em volta do jogador
 *   /ovni feixe [jogador]    - o OVNI solta o feixe na hora (invoca um se não houver)
 *   /ovni embora             - manda todos os OVNIs embora (com a fuga)
 *   /ovni sumir              - remove na hora todos os OVNIs e sombras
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
                .then(Commands.literal("embora").executes(c -> embora(c.getSource())))
                .then(Commands.literal("sumir").executes(c -> sumir(c.getSource()))));
    }

    private static int invocar(CommandSourceStack fonte, ServerPlayer jogador) {
        OvniEntity ovni = EventosOvni.invocar(jogador);
        if (ovni == null) {
            fonte.sendFailure(Component.literal("Não foi possível invocar o OVNI."));
            return 0;
        }
        fonte.sendSuccess(() -> Component.literal("O OVNI está observando " + jogador.getName().getString() + "..."), true);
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
            fonte.sendFailure(Component.literal("Não foi possível soltar o feixe (o OVNI está indo embora?)."));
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
