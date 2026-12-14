package com.tiago.ovni.evento;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * O que precisa sobreviver a um reinício do servidor: qual noite já teve sorteio, se o sorteio caiu,
 * quando a nave deve aparecer e em que dia foi a última aparição. Fica em
 * {@code data/ovni_estado.dat} do Overworld.
 *
 * Os dias são contados pelo relógio do mundo ({@code dayTime / 24000}, começando em 0), como no F3.
 * Dormir pula a noite e conta como um dia a mais, igual para o jogador.
 */
public final class EstadoOvni extends SavedData {
    private static final String NOME = "ovni_estado";
    static final long NUNCA = Long.MIN_VALUE;

    /** Dia (índice a partir de 0) cuja noite já foi sorteada. */
    long noiteSorteada = NUNCA;
    /** Resultado do sorteio dessa noite. */
    boolean caiu;
    /** Por que essa noite não teve sorteio (vazio se teve). Só para o /ovni status. */
    String motivoSemSorteio = "";
    /** Chance usada no sorteio dessa noite, em %. */
    double chanceUsada;
    /** dayTime absoluto em que a nave deve aparecer (ou tentar de novo), ou -1. */
    long momento = -1L;
    /** Marcado por comando (/ovni sortear): vale mesmo de dia e com eventosAtivos desligado. */
    boolean forcado;
    /** Dia (índice a partir de 0) da última aparição sozinha, ou NUNCA. */
    long ultimoDia = NUNCA;

    private static final Factory<EstadoOvni> FABRICA = new Factory<>(EstadoOvni::new, EstadoOvni::carregar, null);

    public static EstadoOvni de(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FABRICA, NOME);
    }

    private static EstadoOvni carregar(CompoundTag tag, HolderLookup.Provider registros) {
        EstadoOvni estado = new EstadoOvni();
        if (tag.contains("noiteSorteada")) estado.noiteSorteada = tag.getLong("noiteSorteada");
        estado.caiu = tag.getBoolean("caiu");
        estado.motivoSemSorteio = tag.getString("motivoSemSorteio");
        estado.chanceUsada = tag.getDouble("chanceUsada");
        estado.momento = tag.contains("momento") ? tag.getLong("momento") : -1L;
        estado.forcado = tag.getBoolean("forcado");
        if (tag.contains("ultimoDia")) estado.ultimoDia = tag.getLong("ultimoDia");
        return estado;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registros) {
        if (this.noiteSorteada != NUNCA) tag.putLong("noiteSorteada", this.noiteSorteada);
        tag.putBoolean("caiu", this.caiu);
        tag.putString("motivoSemSorteio", this.motivoSemSorteio);
        tag.putDouble("chanceUsada", this.chanceUsada);
        tag.putLong("momento", this.momento);
        tag.putBoolean("forcado", this.forcado);
        if (this.ultimoDia != NUNCA) tag.putLong("ultimoDia", this.ultimoDia);
        return tag;
    }

    /** Apaga tudo: sem espera, sem sorteio desta noite. Usado pelo /ovni zerar. */
    void zerar() {
        this.noiteSorteada = NUNCA;
        this.caiu = false;
        this.motivoSemSorteio = "";
        this.chanceUsada = 0.0;
        this.forcado = false;
        this.momento = -1L;
        this.ultimoDia = NUNCA;
        setDirty();
    }
}
