package com.tiago.ovni.evento;

import com.tiago.ovni.ModEntidades;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.entidade.SombraEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Cuida de onde e quando as figuras de sombra aparecem. */
public final class Sombras {
    private Sombras() {}

    /**
     * Tenta fazer uma sombra aparecer atrás do jogador, num lugar escuro.
     *
     * @param forcar ignora o limite de sombras e o nível de luz (usado pelo comando)
     */
    public static boolean tentarInvocar(ServerPlayer alvo, boolean forcar) {
        ServerLevel level = alvo.serverLevel();
        if (!forcar && contar(alvo) >= OvniConfig.MAX_SOMBRAS.get()) return false;

        int luzMaxima = forcar ? 15 : OvniConfig.LUZ_MAXIMA.get();
        BlockPos pos = acharLugar(level, alvo, 10.0, 18.0, luzMaxima);
        if (pos == null) return false;

        SombraEntity sombra = ModEntidades.SOMBRA.get().create(level);
        if (sombra == null) return false;
        sombra.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
        sombra.setAlvo(alvo);
        level.addFreshEntity(sombra);
        return true;
    }

    public static int contar(ServerPlayer alvo) {
        return alvo.serverLevel().getEntitiesOfClass(SombraEntity.class,
                alvo.getBoundingBox().inflate(64.0), s -> s.eAlvo(alvo)).size();
    }

    /** Quantas sombras existem agora para os jogadores do grupo (perto do observado). */
    public static int contarGrupo(ServerPlayer observado, List<ServerPlayer> grupo) {
        // Cada sombra fica a até 64 blocos do seu alvo, que está a até 64 do observado.
        return observado.serverLevel().getEntitiesOfClass(SombraEntity.class,
                observado.getBoundingBox().inflate(128.0), s -> {
                    for (ServerPlayer jogador : grupo) {
                        if (s.eAlvo(jogador)) return true;
                    }
                    return false;
                }).size();
    }

    /** Procura um lugar escuro atrás do jogador, entre min e max blocos de distância. */
    @Nullable
    private static BlockPos acharLugar(ServerLevel level, Player alvo, double min, double max, int luzMaxima) {
        Vec3 olhar = alvo.getLookAngle();
        Vec3 h = new Vec3(olhar.x, 0.0, olhar.z);
        if (h.lengthSqr() < 1.0E-4) h = new Vec3(0.0, 0.0, 1.0);
        h = h.normalize();
        double atras = Math.atan2(h.z, h.x) + Math.PI;
        RandomSource r = alvo.getRandom();

        for (int i = 0; i < 30; i++) {
            double ang = atras + (r.nextDouble() - 0.5) * Math.toRadians(150.0);
            double d = min + r.nextDouble() * (max - min);
            int x = Mth.floor(alvo.getX() + Math.cos(ang) * d);
            int z = Mth.floor(alvo.getZ() + Math.sin(ang) * d);
            BlockPos chao = acharChao(level, x, alvo.getBlockY(), z, 5);
            if (chao != null && level.getRawBrightness(chao, level.getSkyDarken()) <= luzMaxima) {
                return chao;
            }
        }
        return null;
    }

    /** Procura, de cima pra baixo, um lugar onde dá pra ficar em pé perto da altura yRef. */
    @Nullable
    public static BlockPos acharChao(ServerLevel level, int x, int yRef, int z, int alcance) {
        for (int dy = alcance; dy >= -alcance - 3; dy--) {
            BlockPos p = new BlockPos(x, yRef + dy, z);
            if (podeFicar(level, p)) return p;
        }
        return null;
    }

    private static boolean podeFicar(ServerLevel level, BlockPos pos) {
        BlockPos abaixo = pos.below();
        BlockPos acima = pos.above();
        return level.getBlockState(abaixo).isFaceSturdy(level, abaixo, Direction.UP)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(acima).getCollisionShape(level, acima).isEmpty()
                && level.getFluidState(pos).isEmpty();
    }
}
