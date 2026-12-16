package com.tiago.ovni.entidade;

import com.tiago.ovni.ModSons;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Regras dos sons da presença da nave, sem nenhuma classe de cliente (o servidor, o cliente e os GameTests usam).
 *
 * <ul>
 *   <li>{@code ovni.travou}: uma vez, {@link #ATRASO_TRAVOU} ticks depois do baque da chegada (ou do /ovni perto),
 *       mandado pelo servidor a cada jogador do grupo ({@link #tocarParaOGrupo}).</li>
 *   <li>{@code ovni.zumbido}: loop do cliente ({@code cliente.SonsNave}) enquanto a nave observa (depois da descida),
 *       com fade de {@link #FADE_TICKS} ticks na entrada e na saída (fuga ou sumiço).</li>
 *   <li>{@code ovni.sinal_distante}: do cliente, a cada {@link #SINAL_MINIMO} a {@link #SINAL_MAXIMO} ticks.</li>
 *   <li>{@code ovni.observando_mix}: com a opção {@code somMisturado}, o loop passa a ser ele, e o sinal não toca.</li>
 * </ul>
 * O observado ouve com o volume cheio, e quem está a até {@link OvniEntity#RAIO_GRUPO} blocos dele com
 * {@link #VOLUME_GRUPO}; os outros não ouvem esses sons. Todos vêm da direção da nave: tocam a
 * {@link #DISTANCIA_DO_OUVIDO} blocos do ouvido, na linha até ela (como o {@link Visao#somNaDirecao}).
 */
public final class SonsDaNave {
    /** Fade-in e fade-out do loop (~2 s). */
    public static final int FADE_TICKS = 40;
    /** Volume para quem não é o observado mas está a até 64 blocos dele (o observado ouve com 1). */
    public static final float VOLUME_GRUPO = 0.4F;
    public static final float VOLUME_TRAVOU = 1.0F;
    public static final float VOLUME_ZUMBIDO = 1.0F;
    public static final float VOLUME_MIX = 1.0F;
    /** O sinal distante é mais baixo que o zumbido. */
    public static final float VOLUME_SINAL = 0.5F;
    /** O sinal distante toca a cada 20 a 40 s. */
    public static final int SINAL_MINIMO = 400;
    public static final int SINAL_MAXIMO = 800;
    /** O "travou" vem logo depois do baque da chegada (0,6 s). */
    public static final int ATRASO_TRAVOU = 12;
    /** A que distância do ouvido o som é posto, na direção da nave. */
    public static final double DISTANCIA_DO_OUVIDO = 6.0;

    /** Só para os GameTests: avisado de cada som da nave que o servidor manda a um jogador. */
    @Nullable
    public static Ouvinte ouvinteDeTeste;

    public interface Ouvinte {
        void tocou(ServerPlayer jogador, ResourceLocation som, float volume);
    }

    private SonsDaNave() {}

    /**
     * Quanto um jogador ouve dos sons da nave: 1 se é o observado, {@link #VOLUME_GRUPO} se está a até
     * {@link OvniEntity#RAIO_GRUPO} blocos do observado, 0 se não.
     */
    public static float peso(boolean ehObservado, double distanciaAoObservado) {
        if (ehObservado) return 1.0F;
        return distanciaAoObservado <= OvniEntity.RAIO_GRUPO ? VOLUME_GRUPO : 0.0F;
    }

    /** Um passo do fade (um tick): sobe até 1 com o som ligado e desce até 0 com ele desligado, em {@link #FADE_TICKS}. */
    public static float fade(float atual, boolean ligado) {
        float passo = 1.0F / FADE_TICKS;
        float r = ligado ? atual + passo : atual - passo;
        // Encosta em 0 e 1 exatos: a soma em float de 40 passos pode parar em 0,9999999.
        if (r >= 1.0F - passo * 0.01F) return 1.0F;
        if (r <= passo * 0.01F) return 0.0F;
        return r;
    }

    /** Ticks até o próximo sinal distante (de {@link #SINAL_MINIMO} a {@link #SINAL_MAXIMO}). */
    public static int proximoSinal(RandomSource random) {
        return Mth.nextInt(random, SINAL_MINIMO, SINAL_MAXIMO);
    }

    /** O som do loop: o zumbido, ou o mix com a opção {@code somMisturado}. */
    public static Holder<SoundEvent> loop(boolean misturado) {
        return misturado ? ModSons.OBSERVANDO_MIX : ModSons.ZUMBIDO;
    }

    public static float volumeDoLoop(boolean misturado) {
        return misturado ? VOLUME_MIX : VOLUME_ZUMBIDO;
    }

    /** Se o sinal distante toca à parte (com o mix, ele já está dentro do loop). */
    public static boolean comSinal(boolean misturado) {
        return !misturado;
    }

    /** Onde pôr o som para ele vir da direção de {@code origem}: a {@link #DISTANCIA_DO_OUVIDO} blocos do ouvido. */
    public static Vec3 naDirecao(Vec3 ouvido, Vec3 origem) {
        return naDirecao(ouvido, origem, DISTANCIA_DO_OUVIDO);
    }

    /** Como {@link #naDirecao(Vec3, Vec3)}, a {@code distancia} blocos do ouvido (dentro do feixe o zumbido chega mais perto). */
    public static Vec3 naDirecao(Vec3 ouvido, Vec3 origem, double distancia) {
        Vec3 dir = origem.subtract(ouvido);
        return dir.lengthSqr() < 1.0E-4 ? ouvido : ouvido.add(dir.normalize().scale(distancia));
    }

    /**
     * Manda um som da nave a cada jogador do grupo do observado, vindo da direção de {@code origem}: com
     * {@code volume} para o observado e {@code volume × VOLUME_GRUPO} para os outros. Cada um recebe o som na
     * posição certa para ele (o pacote vai só para aquele jogador).
     */
    public static void tocarParaOGrupo(ServerLevel level, ServerPlayer observado, Vec3 origem,
                                       Holder<SoundEvent> som, float volume, float tom) {
        Holder<SoundEvent> referencia = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(som.value());
        List<ServerPlayer> grupo = com.tiago.ovni.evento.EventosOvni.grupo(observado);
        for (ServerPlayer jogador : grupo) {
            float v = volume * peso(jogador == observado, jogador.distanceTo(observado));
            if (v <= 0.0F) continue;
            Vec3 pos = naDirecao(jogador.getEyePosition(), origem);
            jogador.connection.send(new ClientboundSoundPacket(referencia, SoundSource.AMBIENT,
                    pos.x, pos.y, pos.z, v, tom, level.getRandom().nextLong()));
            avisar(jogador, som, v);
        }
    }

    /** Avisa o ouvinte dos testes (se houver). Também chamado pelo {@link Visao#somNaDirecao}. */
    static void avisar(Player jogador, Holder<SoundEvent> som, float volume) {
        Ouvinte o = ouvinteDeTeste;
        if (o != null && jogador instanceof ServerPlayer sp) o.tocou(sp, som.value().getLocation(), volume);
    }
}
