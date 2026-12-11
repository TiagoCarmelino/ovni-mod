package com.tiago.ovni.bloco;

import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.function.Supplier;

/**
 * Tocha de parede apagada. Herda da tocha de parede do vanilla para ter o mesmo formato,
 * a mesma direção (FACING) e cair se a parede sumir; só troca a chama por fumaça.
 */
public class TochaApagadaParedeBlock extends WallTorchBlock implements BlocoApagado {
    private final Supplier<Block> acesa;

    public TochaApagadaParedeBlock(Supplier<Block> acesa, Properties propriedades) {
        super(ParticleTypes.SMOKE, propriedades);
        this.acesa = acesa;
    }

    @Override
    public Block acesa() {
        return this.acesa.get();
    }

    @Override
    public String getDescriptionId() {
        // A tocha de parede do vanilla usa o nome do item; esta não tem item, então usa o próprio nome
        return Util.makeDescriptionId("block", BuiltInRegistries.BLOCK.getKey(this));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack item, BlockState estado, Level level, BlockPos pos,
                                              Player jogador, InteractionHand mao, BlockHitResult hit) {
        return BlocoApagado.reacender(this, item, estado, level, pos, jogador, mao);
    }

    @Override
    public void animateTick(BlockState estado, Level level, BlockPos pos, RandomSource random) {
        // Mesma posição da ponta da tocha de parede do vanilla
        Direction oposta = estado.getValue(FACING).getOpposite();
        BlocoApagado.fumaca(level,
                pos.getX() + 0.5 + 0.27 * oposta.getStepX(),
                pos.getY() + 0.9,
                pos.getZ() + 0.5 + 0.27 * oposta.getStepZ(), random);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState estado) {
        return new ItemStack(acesa());
    }
}
