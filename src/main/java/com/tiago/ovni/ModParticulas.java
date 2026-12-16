package com.tiago.ovni;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Partículas do mod. Só o cliente cria e desenha (o servidor não manda nenhuma), mas o tipo é registrado dos dois
 * lados, como todo registro.
 */
public final class ModParticulas {
    public static final DeferredRegister<ParticleType<?>> PARTICULAS = DeferredRegister.create(Registries.PARTICLE_TYPE, OvniMod.MODID);

    /**
     * Grão de luz do feixe: um pontinho redondo, pequeno e suave, que sobe devagar e apaga. Substitui o pó do vanilla
     * (quadrado, cinza ao envelhecer) e a vara do End perto da câmera (grande demais de perto).
     */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> GRAO_FEIXE =
            PARTICULAS.register("grao_feixe", () -> new SimpleParticleType(true));

    private ModParticulas() {}
}
