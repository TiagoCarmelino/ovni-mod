package com.tiago.ovni.evento;

import com.mojang.authlib.GameProfile;
import com.tiago.ovni.ModEntidades;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.OvniMod;
import com.tiago.ovni.entidade.OvniEntity;
import com.tiago.ovni.entidade.SombraEntity;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

/**
 * Testes automáticos da raridade, da superfície e da regra de um OVNI por vez.
 * Rodam no servidor de GameTest, sem janela: {@code .\gradlew.bat runGameTestServer}.
 *
 * Cada teste está num lote (batch) próprio, então eles rodam um depois do outro: todos mexem no
 * relógio do mundo, no estado salvo e na lista de jogadores, que são do servidor inteiro. Cada um
 * começa limpando o que o anterior possa ter deixado (jogadores falsos, OVNIs, sombras, chunks
 * forçados, estado salvo).
 *
 * O palco é a estrutura vazia {@code ovni:vazio} (16 x 16 x 16), num mundo plano. O chão fica em
 * y = -1 local, então os jogadores ficam em pé em y = 0. O servidor de teste roda sem esperar entre
 * os ticks, então os 30 s da caverna passam rápido.
 */
@GameTestHolder(OvniMod.MODID)
@PrefixGameTestTemplate(false)
public final class TestesOvni {
    private static final String PALCO = "vazio";
    private static final long DIA = EventosOvni.TICKS_POR_DIA;
    private static final long MEIA_NOITE = 18000L;
    /** Logo depois do pôr do sol: a noite já começou e o sorteio sai na próxima verificação (a cada 20 ticks). */
    private static final long COMECO_DA_NOITE = 13100L;
    private static final int ESPERA_VERIFICACAO = 25;
    private static final String NOME_FALSO = "test-mock-player";

    private static final List<ChunkPos> FORCADOS = new ArrayList<>();

    // ---- Rastreio de tudo o que o mod cria, para nada sobrar entre os testes ----

    /** Todo OVNI e toda sombra que entrou no mundo e ainda pode não ter sido removido. */
    private static final List<Entity> CRIADAS = new ArrayList<>();
    /** De onde veio cada OVNI: teste da vez, tick e quem chamou. Aparece no log se ele virar fantasma. */
    private static final Map<Entity, String> ORIGEM = new WeakHashMap<>();
    private static String testeAtual = "(antes do primeiro teste)";
    private static int fantasmas = 0;

    static {
        // Esta classe é carregada (e este bloco roda) quando o NeoForge registra os GameTests, o que
        // também acontece no runClient e no runServer. O rastreio só liga no servidor de GameTest.
        if (GameTestHooks.isGametestServer()) {
            NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, TestesOvni::aoEntrarNoMundo);
        }
    }

    private static void aoEntrarNoMundo(EntityJoinLevelEvent evento) {
        if (evento.getLevel().isClientSide()) return;
        Entity entidade = evento.getEntity();
        if (!(entidade instanceof OvniEntity) && !(entidade instanceof SombraEntity)) return;
        CRIADAS.add(entidade);
        if (entidade instanceof OvniEntity) {
            String quem = StackWalker.getInstance().walk(s -> s
                    .filter(q -> q.getClassName().startsWith("com.tiago.ovni") && !q.getMethodName().equals("aoEntrarNoMundo"))
                    .limit(4)
                    .map(q -> q.getClassName().substring(q.getClassName().lastIndexOf('.') + 1) + "." + q.getMethodName() + ":" + q.getLineNumber())
                    .collect(Collectors.joining(" <- ")));
            String origem = "teste " + testeAtual + ", tick " + evento.getLevel().getGameTime() + ", chamado por " + quem;
            ORIGEM.put(entidade, origem);
            OvniMod.LOGGER.info("[OVNI teste] OVNI entrou no mundo: {}", origem);
        }
    }

    private TestesOvni() {}

    // =====================================================================
    // 1. /ovni status
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_1_status", timeoutTicks = 200)
    public static void statusMostraDiaChanceEsperaESuperficie(GameTestHelper h) {
        MinecraftServer server = preparar(h, 4 * DIA + MEIA_NOITE); // dia 5, lua nova (fase 4)
        jogadorNoServidor(h, 8, 0, 8);
        EstadoOvni estado = EstadoOvni.de(server);
        estado.ultimoDia = 2; // última aparição no dia 3: faltam 2 + 5 + 1 - 4 = 4 dias
        estado.setDirty();

        String luaNova = comando(server, "ovni status");
        confere(luaNova.contains("Dia do mundo: 5"), "status não mostra o dia 5:\n" + luaNova);
        confere(Pattern.compile("Chance desta noite: 10[.,]0% \\(lua nova").matcher(luaNova).find(),
                "status não mostra a chance de 10% com a lua nova:\n" + luaNova);
        confere(luaNova.contains("Última aparição: dia 3; espera: faltam 4 dia(s)"), "status não mostra a espera:\n" + luaNova);
        confere(luaNova.contains(NOME_FALSO + " §asim"), "status não mostra o jogador na superfície:\n" + luaNova);
        confere(luaNova.contains("OVNI ativo: nenhum"), "status não mostra que não há OVNI:\n" + luaNova);

        // Lua cheia (dia 9, fase 0): chance normal de 5%.
        h.getLevel().setDayTime(8 * DIA + MEIA_NOITE);
        String luaCheia = comando(server, "ovni status");
        confere(luaCheia.contains("Dia do mundo: 9"), "status não mostra o dia 9:\n" + luaCheia);
        confere(Pattern.compile("Chance desta noite: 5[.,]0% \\(fase da lua 0").matcher(luaCheia).find(),
                "status não mostra a chance de 5% fora da lua nova:\n" + luaCheia);
        confere(luaCheia.contains("espera: acabou"), "a espera devia ter acabado no dia 9:\n" + luaCheia);
        OvniMod.LOGGER.info("[OVNI teste] /ovni status na lua nova:\n{}", luaNova);
        terminar(h);
    }

    // =====================================================================
    // 2. Dia mínimo
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_2_dia_minimo", timeoutTicks = 400)
    public static void diaMinimoSemSorteioNosDias1e2(GameTestHelper h) {
        MinecraftServer server = preparar(h, COMECO_DA_NOITE); // noite do dia 1
        EstadoOvni estado = EstadoOvni.de(server);
        h.startSequence()
                .thenExecuteAfter(ESPERA_VERIFICACAO, () -> {
                    confere(estado.noiteSorteada == 0L, "a noite do dia 1 não foi verificada");
                    confere(estado.motivoSemSorteio.contains("ainda é o dia 1"), "dia 1 devia ficar sem sorteio, motivo: '" + estado.motivoSemSorteio + "'");
                    confere(!estado.caiu && estado.momento < 0L, "dia 1 não pode marcar aparição");
                    h.getLevel().setDayTime(DIA + COMECO_DA_NOITE);
                })
                .thenExecuteAfter(ESPERA_VERIFICACAO, () -> {
                    confere(estado.noiteSorteada == 1L, "a noite do dia 2 não foi verificada");
                    confere(estado.motivoSemSorteio.contains("ainda é o dia 2"), "dia 2 devia ficar sem sorteio, motivo: '" + estado.motivoSemSorteio + "'");
                    confere(!estado.caiu && estado.momento < 0L, "dia 2 não pode marcar aparição");
                    h.getLevel().setDayTime(2 * DIA + COMECO_DA_NOITE);
                })
                .thenExecuteAfter(ESPERA_VERIFICACAO, () -> {
                    confere(estado.noiteSorteada == 2L, "a noite do dia 3 não foi verificada");
                    confere(estado.motivoSemSorteio.isEmpty(), "dia 3 devia ter sorteio, motivo: '" + estado.motivoSemSorteio + "'");
                    confere(estado.chanceUsada > 0.0, "o sorteio do dia 3 não registrou a chance");
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    // =====================================================================
    // 3. /ovni zerar + /ovni sortear agora, e a espera de 5 noites
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_3_sortear", timeoutTicks = 3000)
    public static void sortearAgoraFazAparecerEDepoisEspera5Noites(GameTestHelper h) {
        final long dia = 10L; // longe do dia mínimo, para só a espera bloquear as noites seguintes
        MinecraftServer server = preparar(h, dia * DIA + MEIA_NOITE);
        ServerPlayer jogador = jogadorNoServidor(h, 8, 0, 8);
        // A fuga sobe ~400 blocos com 36% na horizontal: os chunks precisam estar ativos até lá.
        forcarChunks(h.getLevel(), jogador.blockPosition(), 14);
        EstadoOvni estado = EstadoOvni.de(server);
        List<OvniEntity> nave = new ArrayList<>();

        var seq = h.startSequence()
                .thenWaitUntil(() -> chunksProntos(h.getLevel()))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    String zerar = comando(server, "ovni zerar");
                    confere(zerar.contains("zerado"), "/ovni zerar não respondeu: " + zerar);
                    String sortear = comando(server, "ovni sortear agora");
                    confere(sortear.contains("Sorteio forçado"), "/ovni sortear agora não respondeu: " + sortear);
                })
                .thenWaitUntil(() -> {
                    OvniEntity ovni = EventosOvni.ovniAtivo(server);
                    confere(ovni != null, "o OVNI ainda não apareceu");
                    confere(ovni.observando(jogador), "o OVNI apareceu observando outro jogador");
                    nave.add(ovni);
                })
                .thenExecute(() -> {
                    confere(estado.ultimoDia == dia, "a aparição não gravou o dia (ultimoDia = " + estado.ultimoDia + ")");
                    primeira(nave).irEmbora();
                })
                .thenWaitUntil(() -> confere(EventosOvni.ovniAtivo(server) == null && primeira(nave).isRemoved(), "o OVNI ainda não foi embora"))
                .thenExecute(() -> {
                    long faltam = EventosOvni.diasDeEsperaRestantes(estado, dia);
                    confere(faltam == OvniConfig.DIAS_DE_ESPERA.get() + 1L, "a espera no dia da aparição devia ser 6 (5 noites + hoje), deu " + faltam);
                    String status = comando(server, "ovni status");
                    confere(status.contains("espera: faltam 6 dia(s)"), "status não mostra a espera:\n" + status);
                });
        // As 5 noites seguintes ficam sem sorteio; a 6ª volta a ter.
        for (long k = 1; k <= 6; k++) {
            final long noite = dia + k;
            seq = seq.thenExecute(() -> h.getLevel().setDayTime(noite * DIA + COMECO_DA_NOITE))
                    .thenExecuteAfter(ESPERA_VERIFICACAO, () -> {
                        confere(estado.noiteSorteada == noite, "a noite do dia " + (noite + 1) + " não foi verificada");
                        if (noite - dia <= 5) {
                            confere(estado.motivoSemSorteio.contains("espera"),
                                    "noite " + (noite - dia) + " depois da aparição devia estar na espera, motivo: '" + estado.motivoSemSorteio + "'");
                        } else {
                            confere(estado.motivoSemSorteio.isEmpty(),
                                    "a 6ª noite depois da aparição devia ter sorteio, motivo: '" + estado.motivoSemSorteio + "'");
                        }
                    });
        }
        seq.thenExecute(() -> limpar(h)).thenSucceed();
    }

    // =====================================================================
    // 4. A espera fica salva no disco
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_4_salvo", timeoutTicks = 200)
    public static void esperaFicaSalvaNoMundo(GameTestHelper h) {
        final long hoje = 12L;
        MinecraftServer server = preparar(h, hoje * DIA + 6000L); // dia 13, de dia
        EstadoOvni estado = EstadoOvni.de(server);
        final long momento = 11L * DIA + 15000L;
        estado.ultimoDia = 10L;
        estado.noiteSorteada = 11L;
        estado.caiu = true;
        estado.chanceUsada = 10.0;
        estado.momento = momento;
        estado.forcado = true;
        estado.motivoSemSorteio = "";
        estado.setDirty();
        long esperaAntes = EventosOvni.diasDeEsperaRestantes(estado, hoje);
        confere(esperaAntes == 4L, "a espera antes de salvar devia ser 4, deu " + esperaAntes);

        // Grava no disco como no salvamento do mundo e lê de novo com um armazenamento novo,
        // como acontece quando o servidor abre de novo. O NeoForge grava em segundo plano,
        // então o teste espera o arquivo aparecer.
        Path pastaDados = server.getWorldPath(LevelResource.ROOT).resolve("data");
        Path arquivo = pastaDados.resolve(EstadoOvni.NOME + ".dat");
        try {
            Files.deleteIfExists(arquivo);
        } catch (java.io.IOException e) {
            throw new GameTestAssertException("não deu para apagar o arquivo antigo: " + e);
        }
        h.getLevel().getDataStorage().save();

        h.startSequence()
                .thenWaitUntil(() -> {
                    confere(Files.exists(arquivo), "o arquivo ovni_estado.dat ainda não foi gravado em " + pastaDados);
                    DimensionDataStorage novo = new DimensionDataStorage(pastaDados.toFile(), server.getFixerUpper(), server.registryAccess());
                    EstadoOvni lido;
                    try {
                        lido = novo.get(EstadoOvni.FABRICA, EstadoOvni.NOME);
                    } catch (RuntimeException e) {
                        throw new GameTestAssertException("o arquivo ainda está sendo gravado: " + e);
                    }
                    confere(lido != null, "não deu para ler o ovni_estado.dat de volta");
                    confere(lido != estado, "a leitura devolveu o mesmo objeto da memória, não o do disco");
                    confere(lido.ultimoDia == 10L, "ultimoDia não voltou do disco: " + lido.ultimoDia);
                    confere(lido.noiteSorteada == 11L, "noiteSorteada não voltou do disco: " + lido.noiteSorteada);
                    confere(lido.caiu && lido.forcado, "caiu/forcado não voltaram do disco");
                    confere(lido.momento == momento, "momento não voltou do disco: " + lido.momento);
                    confere(Math.abs(lido.chanceUsada - 10.0) < 1.0E-9, "chanceUsada não voltou do disco: " + lido.chanceUsada);
                    long esperaDepois = EventosOvni.diasDeEsperaRestantes(lido, hoje);
                    confere(esperaDepois == esperaAntes, "a espera mudou ao recarregar: " + esperaAntes + " -> " + esperaDepois);
                    OvniMod.LOGGER.info("[OVNI teste] estado relido do disco: espera de {} dia(s), última aparição no dia {}",
                            esperaDepois, lido.ultimoDia + 1);
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    // =====================================================================
    // 5. Superfície
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_5_superficie", timeoutTicks = 200)
    public static void superficieCasaArvoreCavernaENether(GameTestHelper h) {
        preparar(h, MEIA_NOITE);
        Player jogador = h.makeMockPlayer(GameType.SURVIVAL);
        Vec3 pe = h.absoluteVec(new Vec3(8.5, 0.0, 8.5));
        jogador.moveTo(pe.x, pe.y, pe.z, 0.0F, 0.0F);
        BlockPos col = jogador.blockPosition();

        // Ao ar livre
        confere(EventosOvni.naSuperficie(jogador), "ao ar livre devia contar como superfície");

        // Dentro de uma casinha: paredes de tábuas de 3 de altura e telhado.
        caixa(h, 5, 0, 5, 11, 2, 11, Blocks.OAK_PLANKS.defaultBlockState(), true);
        caixa(h, 5, 3, 5, 11, 3, 11, Blocks.OAK_PLANKS.defaultBlockState(), false);
        confere(alturaDoTerreno(h, col) > col.getY(), "a casinha não ficou sobre o jogador");
        confere(EventosOvni.naSuperficie(jogador), "dentro de casa devia contar como superfície");
        caixa(h, 5, 0, 5, 11, 3, 11, Blocks.AIR.defaultBlockState(), false);

        // Debaixo de uma árvore alta: tronco ao lado e copa de folhas 11 a 14 blocos acima.
        caixa(h, 9, 0, 8, 9, 13, 8, Blocks.OAK_LOG.defaultBlockState(), false);
        BlockState folhas = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        caixa(h, 5, 11, 5, 12, 14, 12, folhas, false);
        int comFolhas = h.getLevel().getHeight(Heightmap.Types.MOTION_BLOCKING, col.getX(), col.getZ());
        confere(comFolhas > col.getY() + OvniConfig.PROFUNDIDADE_SUPERFICIE.get(),
                "a copa devia ficar mais de 10 blocos acima, senão o teste não prova que as folhas são ignoradas");
        confere(EventosOvni.naSuperficie(jogador), "debaixo de árvore devia contar como superfície");
        caixa(h, 5, 0, 5, 12, 14, 12, Blocks.AIR.defaultBlockState(), false);

        // Caverna funda: 14 blocos de pedra por cima.
        caixa(h, 5, 2, 5, 11, 15, 11, Blocks.STONE.defaultBlockState(), false);
        confere(alturaDoTerreno(h, col) - col.getY() > OvniConfig.PROFUNDIDADE_SUPERFICIE.get(), "a caverna não ficou funda o bastante");
        confere(!EventosOvni.naSuperficie(jogador), "numa caverna funda não devia contar como superfície");
        caixa(h, 5, 2, 5, 11, 15, 11, Blocks.AIR.defaultBlockState(), false);

        // No limite: exatamente 10 blocos abaixo ainda conta, 11 não.
        int limite = OvniConfig.PROFUNDIDADE_SUPERFICIE.get();
        caixa(h, 8, limite - 1, 8, 8, limite - 1, 8, Blocks.STONE.defaultBlockState(), false);
        confere(EventosOvni.naSuperficie(jogador), "com o teto " + limite + " blocos acima ainda devia contar");
        caixa(h, 8, limite, 8, 8, limite, 8, Blocks.STONE.defaultBlockState(), false);
        confere(!EventosOvni.naSuperficie(jogador), "com o teto " + (limite + 1) + " blocos acima não devia contar");
        caixa(h, 8, limite - 1, 8, 8, limite, 8, Blocks.AIR.defaultBlockState(), false);

        // No Nether, nunca (mesmo ao ar livre lá em cima).
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        confere(nether != null, "o servidor de teste não tem o Nether");
        Player noNether = jogadorSoltoEm(nether);
        noNether.moveTo(0.5, 130.0, 0.5, 0.0F, 0.0F);
        confere(!EventosOvni.naSuperficie(noNether), "no Nether não devia contar como superfície");

        // O End também fica de fora por enquanto.
        ServerLevel end = h.getLevel().getServer().getLevel(Level.END);
        if (end != null) {
            Player noEnd = jogadorSoltoEm(end);
            noEnd.moveTo(100.5, 80.0, 100.5, 0.0F, 0.0F);
            confere(!EventosOvni.naSuperficie(noEnd), "no End não devia contar como superfície");
        }
        terminar(h);
    }

    // =====================================================================
    // 6. Caverna durante o encontro
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_6_caverna", timeoutTicks = 3000)
    public static void cavernaDuranteOEncontroFazElaEsperarEIrEmbora(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerPlayer jogador = jogadorNoServidor(h, 8, 0, 8);
        forcarChunks(h.getLevel(), jogador.blockPosition(), 9);
        List<OvniEntity> nave = new ArrayList<>();
        long[] entrou = {0L, 0L};
        int espera = OvniConfig.SEGUNDOS_FORA_DA_SUPERFICIE.get() * 20;

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(h.getLevel()))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    OvniEntity ovni = EventosOvni.invocar(jogador);
                    confere(ovni != null, "não deu para invocar o OVNI: " + descreverOvniAtivo(server));
                    nave.add(ovni);
                })
                .thenWaitUntil(() -> confere(!primeira(nave).chegando() && primeira(nave).ativa(), "o OVNI ainda está descendo"))
                .thenExecute(() -> {
                    // O jogador "desce fundo": 14 blocos de pedra por cima dele.
                    caixa(h, 5, 2, 5, 11, 15, 11, Blocks.STONE.defaultBlockState(), false);
                    confere(!EventosOvni.naSuperficie(jogador), "o jogador devia estar fora da superfície");
                    sombras(server).forEach(s -> s.discard());
                    jogador.removeAllEffects();
                    entrou[0] = h.getLevel().getGameTime();
                })
                // Enquanto espera: nada de feixe novo, sombras ou pulsos de escuridão.
                .thenExecuteFor(espera - 30, () -> {
                    OvniEntity ovni = primeira(nave);
                    long passou = h.getLevel().getGameTime() - entrou[0];
                    confere(ovni.isAlive() && ovni.ativa(), "o OVNI foi embora cedo demais (" + passou + " ticks na caverna)");
                    if (passou > 80) confere(!ovni.soltandoFeixe(), "o OVNI soltou feixe com o jogador na caverna");
                    confere(sombras(server).isEmpty(), "apareceu sombra com o jogador na caverna");
                    confere(!jogador.hasEffect(MobEffects.DARKNESS), "o jogador recebeu Escuridão na caverna");
                })
                .thenWaitUntil(() -> confere(!primeira(nave).ativa(), "o OVNI ainda está esperando"))
                .thenExecute(() -> {
                    long passou = h.getLevel().getGameTime() - entrou[0];
                    entrou[1] = passou;
                    confere(passou >= espera - 30 && passou <= espera + 40,
                            "o OVNI devia ir embora depois de ~" + espera + " ticks, foi depois de " + passou);
                    confere(primeira(nave).fase() == 1 || primeira(nave).fase() == 2, "o OVNI não entrou na fuga normal (fase " + primeira(nave).fase() + ")");
                    OvniMod.LOGGER.info("[OVNI teste] o OVNI foi embora {} ticks depois de o jogador entrar na caverna", passou);
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    // =====================================================================
    // 7. Um OVNI por vez
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_7_um_por_vez", timeoutTicks = 1500)
    public static void umOvniPorVez(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerPlayer a = jogadorNoServidor(h, 4, 0, 4);
        ServerPlayer b = jogadorNoServidor(h, 12, 0, 12);
        forcarChunks(h.getLevel(), a.blockPosition(), 9);
        List<OvniEntity> nave = new ArrayList<>();

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(h.getLevel()))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    OvniEntity ovniA = EventosOvni.invocar(a);
                    confere(ovniA != null, "não deu para invocar o OVNI para o primeiro jogador: " + descreverOvniAtivo(server));
                    nave.add(ovniA);
                    confere(EventosOvni.invocar(b) == null, "invocar para outro jogador devia falhar com um OVNI ativo");
                    confere(EventosOvni.invocar(a) == ovniA, "invocar de novo para o mesmo jogador devia devolver o mesmo OVNI");
                    String saida = comandoComo(server, b, "ovni invocar");
                    confere(saida.contains("só um por vez"), "/ovni invocar para outro jogador devia falhar, saiu: " + saida);
                    String feixe = comandoComo(server, b, "ovni feixe");
                    confere(feixe.contains("Não foi possível"), "/ovni feixe para outro jogador devia falhar, saiu: " + feixe);
                    // O sorteio forçado também respeita: tenta de novo mais tarde em vez de criar outro.
                    comando(server, "ovni sortear agora");
                })
                .thenExecuteAfter(ESPERA_VERIFICACAO, () -> {
                    confere(contarOvnis(server) == 1, "devia existir só 1 OVNI, há " + contarOvnis(server));
                    EstadoOvni estado = EstadoOvni.de(server);
                    confere(estado.momento > h.getLevel().getDayTime(), "o sorteio forçado devia ter sido adiado");
                    confere(primeira(nave).observando(a), "o OVNI trocou de jogador");
                    // Sem o primeiro OVNI, o outro jogador pode ter o dele.
                    comando(server, "ovni sumir");
                    EstadoOvni.de(server).zerar();
                    OvniEntity ovniB = EventosOvni.invocar(b);
                    confere(ovniB != null && ovniB.observando(b), "depois de sumir, o outro jogador devia poder ter o OVNI");
                    confere(contarOvnis(server) == 1, "devia existir só 1 OVNI depois de trocar, há " + contarOvnis(server));
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    // =====================================================================
    // 8. Sombras revezando no grupo, no máximo 3
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_8_sombras", timeoutTicks = 2000)
    public static void sombrasRevezamEntreDoisJogadoresENuncaPassamDe3(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerPlayer a = jogadorNoServidor(h, 4, 0, 8);
        ServerPlayer b = jogadorNoServidor(h, 12, 0, 8);
        // Um terceiro, a 100 blocos: fora do grupo, nunca recebe sombra.
        ServerPlayer longe = jogadorNoServidor(h, 108, 0, 8);
        forcarChunks(h.getLevel(), a.blockPosition(), 9);
        List<OvniEntity> nave = new ArrayList<>();
        int maximo = OvniConfig.MAX_SOMBRAS_TOTAL.get();
        int[] maiorVisto = {0};

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(h.getLevel()))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    OvniEntity ovni = EventosOvni.invocar(a);
                    confere(ovni != null, "não deu para invocar o OVNI: " + descreverOvniAtivo(server));
                    nave.add(ovni);
                    sombras(server).forEach(s -> s.discard());

                    // Seis tentativas seguidas: as sombras devem sair A, B, A e parar no limite de 3.
                    List<String> ordem = new ArrayList<>();
                    for (int i = 0; i < 6; i++) {
                        Set<UUID> antes = new HashSet<>();
                        sombras(server).forEach(s -> antes.add(s.getUUID()));
                        ovni.invocarSombraNoGrupo(a);
                        for (SombraEntity s : sombras(server)) {
                            if (antes.contains(s.getUUID())) continue;
                            ordem.add(s.eAlvo(a) ? "A" : s.eAlvo(b) ? "B" : s.eAlvo(longe) ? "LONGE" : "?");
                        }
                    }
                    OvniMod.LOGGER.info("[OVNI teste] ordem das sombras: {}", ordem);
                    confere(ordem.equals(List.of("A", "B", "A")), "as sombras deviam sair A, B, A e parar no limite; saíram " + ordem);
                    confere(sombras(server).size() == maximo, "deviam existir " + maximo + " sombras, há " + sombras(server).size());
                })
                // Depois, com a nave agindo sozinha por 600 ticks, o total nunca passa do limite.
                .thenExecuteFor(600, () -> {
                    List<SombraEntity> todas = sombras(server);
                    maiorVisto[0] = Math.max(maiorVisto[0], todas.size());
                    confere(todas.size() <= maximo, "há " + todas.size() + " sombras, mais que o limite de " + maximo);
                    confere(todas.stream().noneMatch(s -> s.eAlvo(longe)), "uma sombra apareceu para o jogador fora do grupo");
                    confere(Sombras.contar(a) <= OvniConfig.MAX_SOMBRAS.get() && Sombras.contar(b) <= OvniConfig.MAX_SOMBRAS.get(),
                            "um jogador passou do limite individual de sombras");
                })
                .thenExecute(() -> {
                    OvniMod.LOGGER.info("[OVNI teste] maior número de sombras ao mesmo tempo: {}", maiorVisto[0]);
                    limpar(h);
                })
                .thenSucceed();
    }

    // =====================================================================
    // Ajudantes
    // =====================================================================

    /**
     * Começo de todo teste: limpa o que outro teste possa ter deixado, confere que o mundo ficou limpo
     * (nenhum OVNI, nenhuma sombra, nenhum jogador, estado zerado) e acerta o relógio.
     */
    private static MinecraftServer preparar(GameTestHelper h, long dayTime) {
        MinecraftServer server = h.getLevel().getServer();
        // Os testes removem todos os jogadores: nunca rodar num jogo de verdade (por exemplo, /test no runClient).
        confere(GameTestHooks.isGametestServer(), "estes testes só rodam no .\\gradlew.bat runGameTestServer");
        String anterior = testeAtual;
        testeAtual = StackWalker.getInstance().walk(s -> s.skip(1).findFirst().map(StackWalker.StackFrame::getMethodName).orElse("?"));
        OvniMod.LOGGER.info("[OVNI teste] começando {} (antes: {})", testeAtual, anterior);
        // Tudo o que sobrar aqui é fantasma: o teste anterior limpa ao terminar.
        confereMundoLimpo(server, "início");
        limparServidor(server);
        confereMundoLimpo(server, "depois da limpeza");
        confere(server.getPlayerList().getPlayers().isEmpty(), "sobrou jogador de outro teste");
        confereEstadoZerado(EstadoOvni.de(server));
        h.getLevel().setDayTime(dayTime);
        return server;
    }

    private static void terminar(GameTestHelper h) {
        limpar(h);
        h.succeed();
    }

    private static void limpar(GameTestHelper h) {
        limparServidor(h.getLevel().getServer());
        testeAtual = "(entre testes, depois de " + testeAtual + ")";
    }

    private static void limparServidor(MinecraftServer server) {
        for (ServerPlayer p : new ArrayList<>(server.getPlayerList().getPlayers())) {
            server.getPlayerList().remove(p);
        }
        for (ServerLevel level : server.getAllLevels()) {
            level.getEntities(ModEntidades.OVNI.get(), e -> true).forEach(Entity::discard);
            level.getEntities(ModEntidades.SOMBRA.get(), e -> true).forEach(Entity::discard);
        }
        // Também as que estão em chunks que não aparecem mais na busca (descarregando), que a busca não vê.
        for (Entity e : CRIADAS) {
            if (!e.isRemoved()) e.discard();
        }
        CRIADAS.clear();
        Luzes.restaurarTudo(server);
        ServerLevel mundo = server.overworld();
        for (ChunkPos c : FORCADOS) mundo.setChunkForced(c.x, c.z, false);
        FORCADOS.clear();
        EstadoOvni.de(server).zerar();
    }

    /**
     * Confere que não há OVNI nem sombra em lugar nenhum: nem na busca do mundo, nem entre as criadas.
     * Se achar algum (um "fantasma"), avisa no log de onde ele veio, tira do mundo e segue limpo.
     * Roda no começo de cada teste e de novo depois que os chunks da nave carregam, porque um OVNI
     * escondido num chunk descarregado só reaparece na busca quando o chunk volta a carregar.
     */
    private static void confereMundoLimpo(MinecraftServer server, String momento) {
        List<String> achados = new ArrayList<>();
        Set<Entity> vistos = new HashSet<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (OvniEntity ovni : level.getEntities(ModEntidades.OVNI.get(), e -> true)) vistos.add(ovni);
            vistos.addAll(level.getEntities(ModEntidades.SOMBRA.get(), e -> true));
        }
        Set<Entity> naBusca = new HashSet<>(vistos);
        for (Entity e : CRIADAS) {
            if (!e.isRemoved()) vistos.add(e);
        }
        for (Entity e : vistos) {
            if (e.isRemoved()) continue;
            String tipo = (e instanceof OvniEntity ovni ? "OVNI fase " + ovni.fase() : "sombra")
                    + (naBusca.contains(e) ? "" : " [invisível na busca do mundo]");
            achados.add(tipo + " em " + e.blockPosition().toShortString() + " (" + e.level().dimension().location() + "), "
                    + e.tickCount + " ticks, origem: " + ORIGEM.getOrDefault(e, "desconhecida"));
            e.discard();
        }
        if (!achados.isEmpty()) {
            fantasmas++;
            OvniMod.LOGGER.warn("[OVNI teste] FANTASMA no {} de {} (fantasmas nesta rodada: {}): {}", momento, testeAtual, fantasmas, achados);
        }
        confere(EventosOvni.ovniAtivo(server) == null, "ainda há um OVNI ativo depois da limpeza (" + momento + ")");
        int sombras = 0;
        for (ServerLevel level : server.getAllLevels()) sombras += level.getEntities(ModEntidades.SOMBRA.get(), e -> true).size();
        confere(sombras == 0, "ainda há " + sombras + " sombra(s) depois da limpeza (" + momento + ")");
    }

    private static void confereEstadoZerado(EstadoOvni estado) {
        confere(estado.noiteSorteada == EstadoOvni.NUNCA && estado.ultimoDia == EstadoOvni.NUNCA
                        && !estado.caiu && !estado.forcado && estado.momento == -1L
                        && estado.chanceUsada == 0.0 && estado.motivoSemSorteio.isEmpty(),
                "o estado salvo não ficou zerado");
    }

    /** Um jogador falso de verdade no servidor (entra na lista de jogadores, como alguém conectado). */
    @SuppressWarnings("removal")
    private static ServerPlayer jogadorNoServidor(GameTestHelper h, double x, double y, double z) {
        ServerPlayer jogador = h.makeMockServerPlayerInLevel();
        Vec3 pe = h.absoluteVec(new Vec3(x + 0.5, y, z + 0.5));
        jogador.moveTo(pe.x, pe.y, pe.z, 0.0F, 0.0F);
        return jogador;
    }

    /** Um jogador solto (fora da lista de jogadores) noutro mundo, só para testar a regra de superfície. */
    private static Player jogadorSoltoEm(ServerLevel level) {
        return new Player(level, BlockPos.ZERO, 0.0F, new GameProfile(UUID.randomUUID(), NOME_FALSO)) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };
    }

    /** Força os chunks em volta (a nave fica a ~70 blocos e só age em chunk ativo). */
    private static void forcarChunks(ServerLevel level, BlockPos centro, int raio) {
        ChunkPos c = new ChunkPos(centro);
        for (int dx = -raio; dx <= raio; dx++) {
            for (int dz = -raio; dz <= raio; dz++) {
                level.setChunkForced(c.x + dx, c.z + dz, true);
                FORCADOS.add(new ChunkPos(c.x + dx, c.z + dz));
            }
        }
    }

    private static void chunksProntos(ServerLevel level) {
        for (ChunkPos c : FORCADOS) {
            if (!level.isPositionEntityTicking(c.getMiddleBlockPosition(0))) {
                throw new GameTestAssertException("chunks ainda carregando");
            }
        }
    }

    /** Preenche (ou só as paredes, com {@code soParedes}) uma caixa em coordenadas do palco. */
    private static void caixa(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, BlockState bloco, boolean soParedes) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    boolean parede = x == x0 || x == x1 || z == z0 || z == z1;
                    if (soParedes && !parede) continue;
                    h.setBlock(new BlockPos(x, y, z), bloco);
                }
            }
        }
    }

    private static int alturaDoTerreno(GameTestHelper h, BlockPos coluna) {
        return h.getLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, coluna.getX(), coluna.getZ());
    }

    private static List<SombraEntity> sombras(MinecraftServer server) {
        List<SombraEntity> lista = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            lista.addAll(level.getEntities(ModEntidades.SOMBRA.get(), e -> e.isAlive()));
        }
        return lista;
    }

    private static int contarOvnis(MinecraftServer server) {
        int n = 0;
        for (ServerLevel level : server.getAllLevels()) {
            n += level.getEntities(ModEntidades.OVNI.get(), e -> e.isAlive()).size();
        }
        return n;
    }

    /** O OVNI guardado pelo teste; falha (sem derrubar o servidor) se ele não chegou a ser criado. */
    private static OvniEntity primeira(List<OvniEntity> nave) {
        if (nave.isEmpty()) throw new GameTestAssertException("o OVNI do teste não foi criado");
        return nave.get(0);
    }

    /** Descreve o OVNI que já existe, para a mensagem de erro dizer o que atrapalhou. */
    private static String descreverOvniAtivo(MinecraftServer server) {
        OvniEntity ovni = EventosOvni.ovniAtivo(server);
        if (ovni == null) return "nenhum OVNI ativo";
        return "OVNI ativo em " + ovni.blockPosition().toShortString() + " (" + ovni.level().dimension().location()
                + "), fase " + ovni.fase() + ", observando " + ovni.alvoId() + ", criado há " + ovni.tickCount + " ticks";
    }

    /** Roda um comando como operador, no lugar do jogador (para comandos sem alvo), e devolve a resposta. */
    private static String comandoComo(MinecraftServer server, ServerPlayer jogador, String linha) {
        return executar(server, jogador, linha);
    }

    /** Roda um comando como operador e devolve tudo o que ele respondeu. */
    private static String comando(MinecraftServer server, String linha) {
        return executar(server, null, linha);
    }

    private static String executar(MinecraftServer server, @org.jetbrains.annotations.Nullable ServerPlayer jogador, String linha) {
        StringBuilder saida = new StringBuilder();
        CommandSource fonte = new CommandSource() {
            @Override
            public void sendSystemMessage(Component mensagem) {
                saida.append(mensagem.getString()).append('\n');
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        CommandSourceStack pilha = new CommandSourceStack(fonte, Vec3.ZERO, Vec2.ZERO, server.overworld(), 4,
                "teste", Component.literal("teste"), server, null);
        if (jogador != null) pilha = pilha.withEntity(jogador).withLevel(jogador.serverLevel());
        server.getCommands().performPrefixedCommand(pilha, linha);
        return saida.toString();
    }

    private static void confere(boolean condicao, String mensagem) {
        if (!condicao) throw new GameTestAssertException(mensagem);
    }
}
