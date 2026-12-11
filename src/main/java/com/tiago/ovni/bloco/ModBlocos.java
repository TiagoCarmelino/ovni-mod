package com.tiago.ovni.bloco;

import com.tiago.ovni.OvniMod;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Tochas e lanternas apagadas pelo OVNI. Não têm item (não aparecem no criativo);
 * quebrar uma devolve a tocha/lanterna normal (loot tables em data/ovni/loot_table/blocks).
 */
public final class ModBlocos {
    public static final DeferredRegister.Blocks BLOCOS = DeferredRegister.createBlocks(OvniMod.MODID);

    public static final DeferredBlock<Block> TOCHA_APAGADA = BLOCOS.register("tocha_apagada",
            () -> new TochaApagadaBlock(() -> Blocks.TORCH, tocha()));
    public static final DeferredBlock<Block> TOCHA_APAGADA_PAREDE = BLOCOS.register("tocha_apagada_parede",
            () -> new TochaApagadaParedeBlock(() -> Blocks.WALL_TORCH, tocha()));
    public static final DeferredBlock<Block> TOCHA_APAGADA_ALMA = BLOCOS.register("tocha_apagada_alma",
            () -> new TochaApagadaBlock(() -> Blocks.SOUL_TORCH, tocha()));
    public static final DeferredBlock<Block> TOCHA_APAGADA_ALMA_PAREDE = BLOCOS.register("tocha_apagada_alma_parede",
            () -> new TochaApagadaParedeBlock(() -> Blocks.SOUL_WALL_TORCH, tocha()));
    public static final DeferredBlock<Block> LANTERNA_APAGADA = BLOCOS.register("lanterna_apagada",
            () -> new LanternaApagadaBlock(() -> Blocks.LANTERN, lanterna()));
    public static final DeferredBlock<Block> LANTERNA_APAGADA_ALMA = BLOCOS.register("lanterna_apagada_alma",
            () -> new LanternaApagadaBlock(() -> Blocks.SOUL_LANTERN, lanterna()));

    /** Bloco aceso -> versão apagada. Montado na primeira vez que for usado (depois do registro). */
    @Nullable
    private static Map<Block, Block> apagadaDe;

    private ModBlocos() {}

    /** Igual à tocha vanilla, só que sem luz. */
    private static BlockBehaviour.Properties tocha() {
        return BlockBehaviour.Properties.of().noCollission().instabreak()
                .sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY);
    }

    /** Igual à lanterna vanilla, só que sem luz. */
    private static BlockBehaviour.Properties lanterna() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).forceSolidOn()
                .requiresCorrectToolForDrops().strength(3.5F).sound(SoundType.LANTERN)
                .noOcclusion().pushReaction(PushReaction.DESTROY);
    }

    /** A versão apagada deste bloco (mesma direção, pendurada ou não, com água ou não), ou null se não tiver. */
    @Nullable
    public static BlockState apagar(BlockState acesa) {
        if (apagadaDe == null) {
            Map<Block, Block> mapa = new HashMap<>();
            for (DeferredHolder<Block, ? extends Block> h : BLOCOS.getEntries()) {
                if (h.get() instanceof BlocoApagado b) mapa.put(b.acesa(), h.get());
            }
            apagadaDe = mapa;
        }
        Block apagada = apagadaDe.get(acesa.getBlock());
        return apagada == null ? null : trocar(acesa, apagada);
    }

    /** A versão acesa deste bloco, ou null se ele não for uma tocha/lanterna apagada. */
    @Nullable
    public static BlockState acender(BlockState apagada) {
        return apagada.getBlock() instanceof BlocoApagado b ? trocar(apagada, b.acesa()) : null;
    }

    /** Troca o bloco mantendo todas as propriedades que os dois têm em comum (facing, hanging, waterlogged). */
    static BlockState trocar(BlockState de, Block para) {
        BlockState novo = para.defaultBlockState();
        for (Property<?> p : de.getProperties()) {
            if (novo.hasProperty(p)) novo = copiar(de, novo, p);
        }
        return novo;
    }

    private static <T extends Comparable<T>> BlockState copiar(BlockState de, BlockState para, Property<T> p) {
        return para.setValue(p, de.getValue(p));
    }
}
