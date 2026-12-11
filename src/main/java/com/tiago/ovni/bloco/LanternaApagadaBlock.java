package com.tiago.ovni.bloco;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.function.Supplier;

/**
 * Lanterna apagada. Herda da lanterna do vanilla para ter o mesmo formato,
 * ficar pendurada ou no chão (HANGING) e com água ou não (WATERLOGGED).
 */
public class LanternaApagadaBlock extends LanternBlock implements BlocoApagado {
    private final Supplier<Block> acesa;

    public LanternaApagadaBlock(Supplier<Block> acesa, Properties propriedades) {
        super(propriedades);
        this.acesa = acesa;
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
        // Sai pelo topo da lanterna (a pendurada fica 1 pixel mais alta)
        double topo = estado.getValue(HANGING) ? 0.65 : 0.6;
        BlocoApagado.fumaca(level, pos.getX() + 0.5, pos.getY() + topo, pos.getZ() + 0.5, random);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState estado) {
        return new ItemStack(acesa());
    }
}
