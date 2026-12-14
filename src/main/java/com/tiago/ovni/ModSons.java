package com.tiago.ovni;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Sons do mod. Cada um é uma camada. Por padrão, {@code assets/ovni/sounds.json} aponta cada evento
 * para um som vanilla de sinalizador, conduíte, âncora de renascimento ou ametista. Para usar
 * arquivos próprios, troque a entrada no sounds.json por um .ogg em {@code assets/ovni/sounds/}
 * (veja o README).
 */
public final class ModSons {
    public static final DeferredRegister<SoundEvent> SONS = DeferredRegister.create(Registries.SOUND_EVENT, OvniMod.MODID);

    /** Chegada: ativação do conduíte, grave. */
    public static final DeferredHolder<SoundEvent, SoundEvent> CHEGADA = registrar("ovni.chegada");
    /** Chegada: ativação do sinalizador, grave. */
    public static final DeferredHolder<SoundEvent, SoundEvent> CHEGADA_GRAVE = registrar("ovni.chegada_grave");
    /** Motor durante a descida e a carga: âncora de renascimento carregando, com o tom subindo. */
    public static final DeferredHolder<SoundEvent, SoundEvent> MOTOR = registrar("ovni.motor");
    /** Baque grave quando termina a descida. */
    public static final DeferredHolder<SoundEvent, SoundEvent> POUSO = registrar("ovni.pouso");
    /** Eco metálico do baque. */
    public static final DeferredHolder<SoundEvent, SoundEvent> POUSO_ECO = registrar("ovni.pouso_eco");
    /** Zumbido enquanto observa (sinalizador ambiente). Também sobe de tom na carga. */
    public static final DeferredHolder<SoundEvent, SoundEvent> ZUMBIDO = registrar("ovni.zumbido");
    /** Segunda camada do zumbido (conduíte ambiente). */
    public static final DeferredHolder<SoundEvent, SoundEvent> ZUMBIDO_GRAVE = registrar("ovni.zumbido_grave");
    /** O feixe acende. */
    public static final DeferredHolder<SoundEvent, SoundEvent> FEIXE = registrar("ovni.feixe");
    /** Disparo para o alto (sinalizador desligando). */
    public static final DeferredHolder<SoundEvent, SoundEvent> DISPARO = registrar("ovni.disparo");
    /** Segunda camada do disparo (conduíte desligando). */
    public static final DeferredHolder<SoundEvent, SoundEvent> DISPARO_ECO = registrar("ovni.disparo_eco");
    /** "Ting" do brilhinho no céu (sino de ametista). */
    public static final DeferredHolder<SoundEvent, SoundEvent> BRILHO = registrar("ovni.brilho");
    /** Ressonância cristalina que acompanha o "ting". */
    public static final DeferredHolder<SoundEvent, SoundEvent> BRILHO_ECO = registrar("ovni.brilho_eco");
    /** Abdução: o animal começa a subir (grave) e some na nave (agudo). */
    public static final DeferredHolder<SoundEvent, SoundEvent> ABDUCAO = registrar("ovni.abducao");

    private ModSons() {}

    private static DeferredHolder<SoundEvent, SoundEvent> registrar(String nome) {
        return SONS.register(nome, () -> SoundEvent.createVariableRangeEvent(OvniMod.id(nome)));
    }
}
