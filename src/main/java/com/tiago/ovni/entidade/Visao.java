package com.tiago.ovni.entidade;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Funções de ajuda: saber se o jogador está olhando algo, tocar sons e partículas de longe. */
public final class Visao {
    private Visao() {}

    /**
     * Verdadeiro se o jogador está olhando para a entidade, sem blocos no caminho.
     *
     * @param anguloMinimo ângulo (graus) a partir do centro da visão que já conta como "olhando".
     *                     Use 0 para exigir que ele olhe bem em cima da entidade.
     */
    public static boolean estaOlhando(Player jogador, Entity entidade, double anguloMinimo) {
        Vec3 olho = jogador.getEyePosition();
        Vec3 centro = entidade.getBoundingBox().getCenter();
        Vec3 direcao = centro.subtract(olho);
        double distancia = direcao.length();
        if (distancia < 0.01) return true;

        double raio = Math.max(entidade.getBbWidth(), entidade.getBbHeight()) * 0.5 + 0.5;
        double angulo = Math.max(Math.toRadians(anguloMinimo), Math.atan2(raio, distancia));
        double produto = jogador.getViewVector(1.0F).dot(direcao.scale(1.0 / distancia));
        if (produto < Math.cos(angulo)) return false;

        HitResult hit = jogador.level().clip(new ClipContext(olho, centro,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, jogador));
        return hit.getType() == HitResult.Type.MISS;
    }

    /**
     * Toca um som a poucos blocos do jogador, na direção de "origem".
     * Assim o jogador ouve o som vindo do lado certo mesmo que a origem esteja longe.
     */
    public static void somNaDirecao(ServerLevel level, Player jogador, Vec3 origem,
                                    SoundEvent som, float volume, float tom) {
        Vec3 pos = SonsDaNave.naDirecao(jogador.getEyePosition(), origem);
        level.playSound(null, pos.x, pos.y, pos.z, som, SoundSource.AMBIENT, volume, tom);
        SonsDaNave.avisar(jogador, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(som), volume);
    }

    /** Envia uma partícula visível de longe (as normais só aparecem até ~32 blocos). */
    public static void particulaDeLonge(ServerLevel level, ParticleOptions particula,
                                        double x, double y, double z, int quantidade,
                                        double espalhamento, double velocidade) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(x, y, z) < 256.0 * 256.0) {
                level.sendParticles(p, particula, true, x, y, z, quantidade,
                        espalhamento, espalhamento, espalhamento, velocidade);
            }
        }
    }
}
