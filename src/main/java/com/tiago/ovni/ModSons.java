package com.tiago.ovni;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Sons do mod. {@code assets/ovni/sounds.json} diz de onde vem cada um: os da presença da nave (travou, zumbido,
 * sinal distante e o mix) são arquivos .ogg próprios em {@code assets/ovni/sounds/} (Pixabay, créditos no README);
 * os outros apontam para um som vanilla de sinalizador, conduíte, âncora de renascimento ou ametista. Para trocar,
 * veja o README.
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
    /** A nave "trava" no lugar: uma vez, logo depois do baque, quando começa a observar ({@code nave_travou.ogg}). */
    public static final DeferredHolder<SoundEvent, SoundEvent> TRAVOU = registrar("ovni.travou");
    /** Zumbido em loop enquanto observa, tocado pelo cliente ({@code nave_zumbido.ogg}; veja {@code cliente.SonsNave}). */
    public static final DeferredHolder<SoundEvent, SoundEvent> ZUMBIDO = registrar("ovni.zumbido");
    /** Sinal distante, de vez em quando enquanto observa, tocado pelo cliente ({@code nave_sinal_distante.ogg}). */
    public static final DeferredHolder<SoundEvent, SoundEvent> SINAL_DISTANTE = registrar("ovni.sinal_distante");
    /** Zumbido e sinal já misturados, em loop: só com a opção {@code somMisturado} ({@code nave_observando_mix.ogg}). */
    public static final DeferredHolder<SoundEvent, SoundEvent> OBSERVANDO_MIX = registrar("ovni.observando_mix");
    /** Carga antes do disparo: sinalizador ambiente com o tom subindo (era o zumbido antigo). */
    public static final DeferredHolder<SoundEvent, SoundEvent> CARGA = registrar("ovni.carga");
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
