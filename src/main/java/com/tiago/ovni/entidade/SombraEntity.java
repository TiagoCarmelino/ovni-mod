package com.tiago.ovni.entidade;

import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.evento.Sombras;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Uma figura de sombra.
 *
 * Aparece no escuro, atrás do jogador, e fica só encarando. Se o jogador olhar
 * pra ela, ela se desfaz em fumaça. Se ele NÃO olhar, ela vai chegando mais
 * perto, aos pouquinhos, sem fazer barulho...
 */
public class SombraEntity extends Mob {
    private static final int VIDA_MAXIMA = 20 * 45;

    @Nullable
    private UUID alvoId;
    private int proximoPasso = 60;
    private int proximoCoracao;

    public SombraEntity(EntityType<? extends SombraEntity> tipo, Level level) {
        super(tipo, level);
        this.xpReward = 0;
        this.setSilent(true);
    }

    public void setAlvo(Player jogador) {
        this.alvoId = jogador.getUUID();
    }

    public boolean eAlvo(Player jogador) {
        return jogador.getUUID().equals(this.alvoId);
    }

    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide) {
            // Fumacinha saindo do corpo
            if (this.random.nextInt(3) == 0) {
                this.level().addParticle(ParticleTypes.SMOKE, this.getRandomX(0.5), this.getRandomY(),
                        this.getRandomZ(0.5), 0.0, 0.01, 0.0);
            }
            return;
        }

        ServerLevel level = (ServerLevel) this.level();
        Player alvo = this.alvoId == null ? null : level.getPlayerByUUID(this.alvoId);

        if (!(alvo instanceof ServerPlayer jogador) || !jogador.isAlive() || jogador.isSpectator()
                || this.distanceToSqr(jogador) > 64.0 * 64.0 || this.tickCount > VIDA_MAXIMA) {
            desaparecer(level, false);
            return;
        }

        olharPara(jogador);

        // Olhou pra ela? Some.
        if (this.tickCount > 5 && Visao.estaOlhando(jogador, this, 15.0)) {
            desaparecer(level, true);
            return;
        }

        double distancia = this.distanceTo(jogador);
        if (distancia < 2.5) {
            assustar(level, jogador);
            return;
        }

        // Batimento cardíaco quando ela está perto
        if (distancia < 8.0 && --this.proximoCoracao <= 0) {
            this.proximoCoracao = 20;
            level.playSound(null, jogador.getX(), jogador.getY(), jogador.getZ(),
                    SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.8F, 1.0F);
        }

        // Chega mais perto enquanto você não está olhando
        if (--this.proximoPasso <= 0) {
            this.proximoPasso = 30 + this.random.nextInt(40);
            aproximar(level, jogador);
        }
    }

    private void olharPara(Player jogador) {
        this.lookAt(jogador, 360.0F, 360.0F);
        this.setYHeadRot(this.getYRot());
        this.setYBodyRot(this.getYRot());
    }

    private void aproximar(ServerLevel level, Player jogador) {
        Vec3 dir = jogador.position().subtract(this.position());
        dir = new Vec3(dir.x, 0.0, dir.z);
        double dist = dir.length();
        if (dist < 0.1) return;

        double passo = Math.min(dist - 1.5, 2.0 + this.random.nextDouble() * 2.0);
        if (passo <= 0.0) return;

        Vec3 destino = this.position().add(dir.scale(passo / dist));
        BlockPos chao = Sombras.acharChao(level, Mth.floor(destino.x), this.getBlockY(), Mth.floor(destino.z), 3);
        if (chao != null) {
            this.teleportTo(chao.getX() + 0.5, chao.getY(), chao.getZ() + 0.5);
        }
    }

    private void assustar(ServerLevel level, ServerPlayer jogador) {
        if (OvniConfig.SUSTO.get()) {
            level.playSound(null, jogador.getX(), jogador.getY(), jogador.getZ(),
                    SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 1.0F, 0.5F);
            escurecerNoSusto(jogador);
        }
        desaparecer(level, true);
    }

    /**
     * Cegueira e Escuridão do susto. Com a nave perto, só o grito: as duas deixam preto tudo além de ~14 blocos,
     * e embaixo da nave sobrava só um oval de chão no meio da tela. Público para os testes.
     */
    public static void escurecerNoSusto(ServerPlayer jogador) {
        if (OvniEntity.naveEmCimaDe(jogador)) return;
        jogador.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false, false));
        jogador.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false, false));
    }

    public void desaparecer(ServerLevel level, boolean comEfeito) {
        if (comEfeito) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0, this.getZ(),
                    25, 0.25, 0.6, 0.25, 0.02);
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 0.4F, 0.5F);
        }
        this.discard();
    }

    /** Bater nela não machuca: ela só se desfaz. */
    @Override
    public boolean hurt(DamageSource fonte, float quantidade) {
        if (fonte.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(fonte, quantidade);
        }
        if (this.level() instanceof ServerLevel level) {
            desaparecer(level, true);
        }
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean causeFallDamage(float distancia, float multiplicador, DamageSource fonte) {
        return false;
    }

    // Respirar debaixo d'água: na 1.21.1 isso vem da tag
    // data/minecraft/tags/entity_type/can_breathe_under_water.json

    @Override
    public void checkDespawn() {
    }

    @Override
    public boolean removeWhenFarAway(double distancia) {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
