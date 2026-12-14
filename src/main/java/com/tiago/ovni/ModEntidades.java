package com.tiago.ovni;

import com.tiago.ovni.entidade.OvniEntity;
import com.tiago.ovni.entidade.FormaOvni;
import com.tiago.ovni.entidade.SombraEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntidades {
    public static final DeferredRegister<EntityType<?>> ENTIDADES =
            DeferredRegister.create(Registries.ENTITY_TYPE, OvniMod.MODID);

    /**
     * Nave-mãe em disco, com 200 blocos de diâmetro (FormaOvni.DIAMETRO). O alcance de rastreio (24 chunks,
     * 384 blocos) nunca é o limite: o servidor ainda corta pela distância de visão de cada jogador
     * (160 blocos com 10 chunks), e a nave fica a ~140 blocos para caber nisso.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<OvniEntity>> OVNI = ENTIDADES.register("ovni",
            () -> EntityType.Builder.<OvniEntity>of(OvniEntity::new, MobCategory.MISC)
                    .sized(FormaOvni.HITBOX_LARGURA, FormaOvni.HITBOX_ALTURA)
                    .clientTrackingRange(24)
                    .updateInterval(1)
                    .fireImmune()
                    .build("ovni"));

    /** Figura de sombra que observa o jogador e some quando é vista. */
    public static final DeferredHolder<EntityType<?>, EntityType<SombraEntity>> SOMBRA = ENTIDADES.register("sombra",
            () -> EntityType.Builder.<SombraEntity>of(SombraEntity::new, MobCategory.MISC)
                    .sized(0.6F, 2.0F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .fireImmune()
                    .build("sombra"));

    private ModEntidades() {}

    static void registrarAtributos(EntityAttributeCreationEvent event) {
        event.put(OVNI.get(), Mob.createMobAttributes().build());
        event.put(SOMBRA.get(), Mob.createMobAttributes().build());
    }
}
