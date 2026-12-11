package com.tiago.ovni.bloco;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.function.Supplier;

/** Tocha de chão apagada: mesmo formato da tocha, sem luz, soltando fumaça de vez em quando. */
public class TochaApagadaBlock extends BaseTorchBlock implements BlocoApagado {
    public static final MapCodec<TochaApagadaBlock> CODEC = simpleCodec(p -> new TochaApagadaBlock(() -> Blocks.TORCH, p));

    private final Supplier<Block> acesa;

    public TochaApagadaBlock(Supplier<Block> acesa, Properties propriedades) {
        super(propriedades);
        this.acesa = acesa;
    }

    @Override
    protected MapCodec<? extends BaseTorchBlock> codec() {
        return CODEC;
    }

    @Override
    public Block acesa() {
        return this.acesa.get();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack item, BlockState estado, Level level, BlockPos pos,
                                              Player jogador, InteractionHand mao, BlockHitResult hit) {
        return BlocoApagado.reacender(this, item, estado, level, pos, jogador, mao);
    }

    @Override
    public void animateTick(BlockState estado, Level level, BlockPos pos, RandomSource random) {
        BlocoApagado.fumaca(level, pos.getX() + 0.5, pos.getY() + 0.65, pos.getZ() + 0.5, random);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState estado) {
        // Botão do meio no criativo pega a tocha normal (a apagada não tem item)
        return new ItemStack(acesa());
    }
}
