package com.tiago.ovni.bloco;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/** O que as tochas e lanternas apagadas têm em comum: saber qual é a versão acesa e reacender. */
public interface BlocoApagado {
    /** O bloco aceso que esta versão apagada substitui (ex.: minecraft:wall_torch). */
    Block acesa();

    /**
     * Botão direito com isqueiro ou tocha na mão: reacende (com som de fogo).
     * O isqueiro gasta 1 de durabilidade; a tocha não é gasta.
     */
    static ItemInteractionResult reacender(BlocoApagado bloco, ItemStack item, BlockState estado, Level level,
                                           BlockPos pos, Player jogador, InteractionHand mao) {
        boolean isqueiro = item.is(Items.FLINT_AND_STEEL);
        if (!isqueiro && !item.is(Items.TORCH) && !item.is(Items.SOUL_TORCH)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (!level.isClientSide) {
            level.setBlock(pos, ModBlocos.trocar(estado, bloco.acesa()), Block.UPDATE_ALL_IMMEDIATE);
            RandomSource r = level.getRandom();
            if (isqueiro) {
                level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 0.9F + r.nextFloat() * 0.2F);
                item.hurtAndBreak(1, jogador, LivingEntity.getSlotForHand(mao));
            }
            level.playSound(null, pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1.0F, 0.9F + r.nextFloat() * 0.2F);
            level.gameEvent(jogador, GameEvent.BLOCK_CHANGE, pos);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Fiozinho de fumaça de vez em quando (só no cliente, chamado pelo animateTick). */
    static void fumaca(Level level, double x, double y, double z, RandomSource random) {
        if (random.nextFloat() < 0.4F) {
            level.addParticle(ParticleTypes.SMOKE, x, y, z, 0.0, 0.01, 0.0);
        }
    }
}
