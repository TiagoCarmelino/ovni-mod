package com.tiago.ovni.cliente;

import com.tiago.ovni.ModSons;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.entidade.DentroDoFeixe;
import com.tiago.ovni.entidade.FormaOvni;
import com.tiago.ovni.entidade.OvniEntity;
import com.tiago.ovni.entidade.SonsDaNave;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Sons da presença da nave tocados por este cliente (as regras ficam em {@link SonsDaNave}):
 * <ul>
 *   <li>o zumbido em loop ({@code ovni.zumbido}, ou {@code ovni.observando_mix} com {@code somMisturado}) enquanto a
 *       nave observa, depois da descida, com fade-in e fade-out de ~2 s;</li>
 *   <li>o sinal distante ({@code ovni.sinal_distante}) a cada 20 a 40 s, sem o mix.</li>
 * </ul>
 * Valem para o observado (volume cheio) e para quem está a até 64 blocos dele (mais baixo). O som fica sempre a
 * 6 blocos do ouvido, na direção da nave, e acompanha a câmera a cada tick, então vem do lado certo.
 * O "travou" vem do servidor ({@code OvniEntity}).
 */
public final class SonsNave {
    /** Loop atual de cada nave (pelo id da entidade). Loops trocados (a opção mudou) terminam o fade sozinhos. */
    private static final Map<Integer, Loop> LOOPS = new HashMap<>();
    /** Ticks até o próximo sinal distante, por nave. */
    private static final Map<Integer, Integer> PROXIMO_SINAL = new HashMap<>();
    /** Se o motor de som recusar um loop, espera um pouco antes de tentar de novo (não insiste a cada tick). */
    private static final Map<Integer, Integer> ESPERA = new HashMap<>();

    private SonsNave() {}

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer jogador = mc.player;
        if (mc.level == null || jogador == null) {
            // Saiu do mundo: o motor de som já para tudo; só esquece.
            LOOPS.clear();
            PROXIMO_SINAL.clear();
            ESPERA.clear();
            return;
        }
        if (mc.isPaused()) return;

        boolean misturado = OvniConfig.SOM_MISTURADO.get();
        Set<Integer> tocando = new HashSet<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof OvniEntity ovni) || !tocaPara(jogador, ovni)) continue;
            int id = ovni.getId();
            tocando.add(id);

            Loop loop = LOOPS.get(id);
            Holder<SoundEvent> som = SonsDaNave.loop(misturado);
            boolean parado = loop == null || loop.isStopped() || !mc.getSoundManager().isActive(loop);
            if (loop != null && !loop.isStopped() && loop.som != som) {
                loop.encerrar(); // a opção mudou: o antigo sai com fade e o novo entra com fade
                parado = true;
            }
            if (parado && ESPERA.merge(id, -1, Integer::sum) <= 0) {
                ESPERA.put(id, 20);
                Loop novo = new Loop(ovni, som, SonsDaNave.volumeDoLoop(misturado));
                LOOPS.put(id, novo);
                mc.getSoundManager().play(novo);
            }

            if (SonsDaNave.comSinal(misturado)) {
                int falta = PROXIMO_SINAL.computeIfAbsent(id, k -> SonsDaNave.proximoSinal(ovni.getRandom())) - 1;
                if (falta <= 0) {
                    falta = SonsDaNave.proximoSinal(ovni.getRandom());
                    Vec3 pos = SonsDaNave.naDirecao(ouvido(mc), emissor(ovni));
                    float volume = SonsDaNave.VOLUME_SINAL * peso(jogador, ovni);
                    mc.getSoundManager().play(new SimpleSoundInstance(ModSons.SINAL_DISTANTE.get(), SoundSource.AMBIENT,
                            volume, 1.0F, SoundInstance.createUnseededRandom(), pos.x, pos.y, pos.z));
                }
                PROXIMO_SINAL.put(id, falta);
            }
        }
        // Naves que pararam de observar (fuga, sumiço, descida de novo, jogador longe): o loop faz o fade-out
        // sozinho; aqui só esquece o que já terminou e o relógio do sinal.
        LOOPS.values().removeIf(Loop::isStopped);
        PROXIMO_SINAL.keySet().retainAll(tocando);
        ESPERA.keySet().retainAll(tocando);
    }

    /** Se os sons de presença desta nave tocam para este jogador agora. */
    static boolean tocaPara(LocalPlayer jogador, OvniEntity ovni) {
        return ovni.isAlive() && ovni.ativa() && !ovni.chegando() && peso(jogador, ovni) > 0.0F;
    }

    /** 1 para o observado, {@link SonsDaNave#VOLUME_GRUPO} para quem está a até 64 blocos dele, 0 para os outros. */
    static float peso(LocalPlayer jogador, OvniEntity ovni) {
        if (!ovni.ativa()) return 0.0F;
        if (ovni.observando(jogador)) return 1.0F;
        java.util.UUID id = ovni.alvoId();
        Player alvo = id == null || jogador.level() == null ? null : jogador.level().getPlayerByUUID(id);
        return alvo == null ? 0.0F : SonsDaNave.peso(false, jogador.distanceTo(alvo));
    }

    private static Vec3 ouvido(Minecraft mc) {
        return mc.gameRenderer.getMainCamera().getPosition();
    }

    /** O centro da abertura da nave, de onde o som parece sair. */
    private static Vec3 emissor(OvniEntity ovni) {
        return ovni.position().add(0.0, FormaOvni.Y_EMISSOR, 0.0);
    }

    /** O zumbido em loop de uma nave: segue a direção dela e faz o fade de entrada e de saída. */
    private static final class Loop extends AbstractTickableSoundInstance {
        private final OvniEntity ovni;
        private final Holder<SoundEvent> som;
        private final float volumeBase;
        private float fade;
        private float peso;
        private boolean encerrado;

        Loop(OvniEntity ovni, Holder<SoundEvent> som, float volumeBase) {
            super(som.value(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.ovni = ovni;
            this.som = som;
            this.volumeBase = volumeBase;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.0F;
            this.pitch = 1.0F;
            this.relative = false;
            this.attenuation = SoundInstance.Attenuation.LINEAR;
            posicionar();
        }

        void encerrar() {
            this.encerrado = true;
        }

        /** Começa em volume 0 (o fade-in); sem isto o motor de som descarta o som. */
        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            boolean ligado = !this.encerrado && !this.ovni.isRemoved() && mc.player != null && tocaPara(mc.player, this.ovni);
            // Durante o fade-out guarda o último peso (o observado pode já ter sumido da lista).
            if (ligado) this.peso = peso(mc.player, this.ovni);
            this.fade = SonsDaNave.fade(this.fade, ligado);
            this.volume = this.volumeBase * this.peso * this.fade;
            // Sumiu do mundo: o som continua parado no último lugar até o fim do fade.
            if (!this.ovni.isRemoved()) posicionar();
            if (!ligado && this.fade <= 0.0F) this.stop();
        }

        private void posicionar() {
            // Dentro do feixe: o som chega mais perto do ouvido (mais forte) e mais grave (abafado).
            float dentro = DentroDoFeixeCliente.fatorComFeixe(this.ovni.getId(), 1.0F);
            Vec3 pos = SonsDaNave.naDirecao(ouvido(Minecraft.getInstance()), emissor(this.ovni),
                    DentroDoFeixe.distanciaDoSom(dentro));
            this.pitch = DentroDoFeixe.tomDoSom(dentro);
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
        }
    }
}
