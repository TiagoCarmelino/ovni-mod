package com.tiago.ovni.evento;

import com.tiago.ovni.ModEntidades;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.entidade.OvniEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Decide quando o OVNI aparece sozinho. */
public final class EventosOvni {
    private static final Map<UUID, Long> ULTIMA_APARICAO = new HashMap<>();

    private EventosOvni() {}

    public static void aCadaTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        Luzes.tick(server);

        // Testa uma vez por minuto
        if (server.getTickCount() % 1200 != 0) return;
        if (!OvniConfig.ATIVO.get()) return;

        for (ServerPlayer jogador : server.getPlayerList().getPlayers()) {
            if (podeAparecer(jogador) && jogador.getRandom().nextDouble() * 100.0 < OvniConfig.CHANCE.get()) {
                invocar(jogador);
            }
        }
    }

    private static boolean podeAparecer(ServerPlayer jogador) {
        ServerLevel level = jogador.serverLevel();
        if (jogador.isSpectator()) return false;
        if (level.dimension() != Level.OVERWORLD) return false;
        if (OvniConfig.APENAS_NOITE.get() && level.isDay()) return false;
        // Precisa estar a céu aberto, senão não teria como ver o OVNI
        if (!level.canSeeSky(BlockPos.containing(jogador.getEyePosition()))) return false;

        Long ultima = ULTIMA_APARICAO.get(jogador.getUUID());
        if (ultima != null && level.getGameTime() - ultima < OvniConfig.INTERVALO_MIN.get() * 1200L) return false;

        return encontrarOvni(jogador) == null;
    }

    @Nullable
    public static OvniEntity encontrarOvni(ServerPlayer jogador) {
        List<OvniEntity> lista = jogador.serverLevel().getEntitiesOfClass(OvniEntity.class,
                jogador.getBoundingBox().inflate(256.0), o -> o.observando(jogador));
        return lista.isEmpty() ? null : lista.get(0);
    }

    /** Faz o OVNI aparecer para este jogador (ou devolve o que já está observando). */
    @Nullable
    public static OvniEntity invocar(ServerPlayer jogador) {
        OvniEntity existente = encontrarOvni(jogador);
        if (existente != null) return existente;

        ServerLevel level = jogador.serverLevel();
        OvniEntity ovni = ModEntidades.OVNI.get().create(level);
        if (ovni == null) return null;

        ovni.comecarObservar(jogador);
        level.addFreshEntity(ovni);
        ULTIMA_APARICAO.put(jogador.getUUID(), level.getGameTime());

        if (OvniConfig.MENSAGENS.get()) {
            jogador.displayClientMessage(Component.translatable("ovni.mensagem.observado")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        return ovni;
    }
}
