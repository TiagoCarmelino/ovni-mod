package com.tiago.ovni.evento;

import com.tiago.ovni.OvniMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Uma "vaca de outro mod" ({@code outromod:cow}, o mesmo nome da vaca vanilla), só para os testes: é uma vaca de verdade (herda de
 * {@link Cow}), mas com o namespace de outro mod. A abdução nunca pode levá-la: só a regra do namespace
 * "minecraft" a separa da vaca da lista branca.
 *
 * Só é registrada no servidor de GameTest: no runClient e no runServer (que também carregam as classes
 * de teste) ela não existe, então o cliente nunca precisa de um desenho para ela.
 */
@EventBusSubscriber(modid = OvniMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class AnimalDeOutroMod {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("outromod", "cow");
    public static EntityType<VacaDeOutroMod> TIPO;

    private AnimalDeOutroMod() {}

    @SubscribeEvent
    static void registrar(RegisterEvent evento) {
        if (!GameTestHooks.isGametestServer()) return;
        evento.register(Registries.ENTITY_TYPE, ID, () -> {
            TIPO = EntityType.Builder.<VacaDeOutroMod>of(VacaDeOutroMod::new, MobCategory.CREATURE)
                    .sized(0.9F, 1.4F).clientTrackingRange(10).build(ID.toString());
            return TIPO;
        });
    }

    @SubscribeEvent
    static void atributos(EntityAttributeCreationEvent evento) {
        if (TIPO != null) evento.put(TIPO, Cow.createAttributes().build());
    }

    public static class VacaDeOutroMod extends Cow {
        public VacaDeOutroMod(EntityType<? extends Cow> tipo, Level level) {
            super(tipo, level);
        }
    }
}
