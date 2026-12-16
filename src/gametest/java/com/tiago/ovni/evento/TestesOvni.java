package com.tiago.ovni.evento;

import com.mojang.authlib.GameProfile;
import com.tiago.ovni.ModEntidades;
import com.tiago.ovni.ModSons;
import com.tiago.ovni.cliente.CamadasTela;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.OvniMod;
import com.tiago.ovni.entidade.Abducao;
import com.tiago.ovni.entidade.DentroDoFeixe;
import com.tiago.ovni.entidade.FormaOvni;
import com.tiago.ovni.entidade.OvniEntity;
import com.tiago.ovni.entidade.RegrasFeixe;
import com.tiago.ovni.entidade.SombraEntity;
import com.tiago.ovni.entidade.SonsDaNave;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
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

import java.io.IOException;
import java.io.InputStream;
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
 * Testes automáticos da raridade, da superfície, da regra de um OVNI por vez, da abdução, das marcas no chão,
 * do /ovni perto e da fuga com o jogador embaixo do disco.
 * Rodam no servidor de GameTest, sem janela: {@code .\gradlew.bat runGameTestServer}.
 *
 * Cada teste está num lote (batch) próprio, então eles rodam um depois do outro: todos mexem no
 * relógio do mundo, no estado salvo e na lista de jogadores, que são do servidor inteiro. Cada um
 * começa limpando o que o anterior possa ter deixado (jogadores falsos, OVNIs, sombras, chunks
 * forçados, estado salvo).
 *
 * O palco é a estrutura vazia {@code ovni:vazio} (16 x 16 x 16), num mundo plano; o teste do trigo usa
 * {@code ovni:vazio_grande} (32 x 16 x 32), onde cabe a marca com o raio padrão. O chão fica em
 * y = -1 local, então os jogadores ficam em pé em y = 0. O servidor de teste roda sem esperar entre
 * os ticks, então os 30 s da caverna passam rápido.
 */
@GameTestHolder(OvniMod.MODID)
@PrefixGameTestTemplate(false)
public final class TestesOvni {
    private static final String PALCO = "vazio";
    /** Palco de 32 x 16 x 32, para a marca com o raio padrão (12 blocos: 25 de diâmetro). */
    private static final String PALCO_GRANDE = "vazio_grande";
    /**
     * Raio usado nos testes das regras da marca, que montam o chão num palco de 16 x 16. As regras não
     * dependem do raio; o raio do config (o da nave grande) é testado no trigo, num palco maior.
     */
    private static final int RAIO_REGRAS = 5;
    private static final long DIA = EventosOvni.TICKS_POR_DIA;
    private static final long MEIA_NOITE = 18000L;
    /** Logo depois do pôr do sol: a noite já começou e o sorteio sai na próxima verificação (a cada 20 ticks). */
    private static final long COMECO_DA_NOITE = 13100L;
    private static final int ESPERA_VERIFICACAO = 25;
    private static final String NOME_FALSO = "test-mock-player";

    private static final List<ChunkPos> FORCADOS = new ArrayList<>();
    /** Animais criados pelos testes da abdução (tirados do mundo na limpeza). */
    private static final List<Mob> ANIMAIS = new ArrayList<>();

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
        // A nave fica a ~110 blocos e a fuga sobe ~400 com até ~97 na horizontal (o servidor de teste não tem
        // distância de visão, então não há limite): os chunks precisam estar ativos até lá.
        forcarChunks(h.getLevel(), jogador.blockPosition(), 16);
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
        forcarChunks(h.getLevel(), jogador.blockPosition(), 10);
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
        forcarChunks(h.getLevel(), a.blockPosition(), 10);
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
        forcarChunks(h.getLevel(), a.blockPosition(), 10);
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
    // 9. Abdução: só animais da lista branca do Minecraft, nunca os protegidos, no máximo 3 por aparição
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_9_abducao", timeoutTicks = 3600)
    public static void abducaoLevaSoAnimaisPermitidosNoMaximo3(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerLevel level = h.getLevel();
        ServerPlayer jogador = jogadorNoServidor(h, 8, 0, 8);
        forcarChunks(level, jogador.blockPosition(), 10);
        List<OvniEntity> nave = new ArrayList<>();
        List<Mob> permitidos = new ArrayList<>();
        Map<Mob, String> protegidos = new java.util.LinkedHashMap<>();
        Mob[] renomeado = {null};
        // Se o animal que ganhou nome foi visto solto e com Queda Lenta (conferido logo depois, porque o feixe
        // pode continuar ligado mais tempo que o efeito, levando os outros até a barriga, a ~80 blocos).
        boolean[] soltoComQuedaLenta = {false};
        List<String> violacoes = new ArrayList<>();

        // As regras, sem mundo: lista branca só com o namespace "minecraft".
        List<String> padrao = List.of("cow", "sheep", "pig", "chicken", "horse");
        confere(Abducao.naListaBranca(ResourceLocation.withDefaultNamespace("cow"), padrao), "minecraft:cow devia estar na lista");
        confere(Abducao.naListaBranca(ResourceLocation.withDefaultNamespace("pig"), List.of("minecraft:pig")), "\"minecraft:pig\" na lista devia valer");
        confere(!Abducao.naListaBranca(ResourceLocation.withDefaultNamespace("mooshroom"), padrao), "a vaca de cogumelo não está na lista");
        confere(!Abducao.naListaBranca(ResourceLocation.fromNamespaceAndPath("outromod", "cow"), padrao), "outromod:cow nunca pode ser levado");
        confere(!Abducao.naListaBranca(ResourceLocation.fromNamespaceAndPath("outromod", "cow"), List.of("outromod:cow", "cow")),
                "outromod:cow nunca pode ser levado, mesmo se estiver na lista");
        confere(!Abducao.naListaBranca(ResourceLocation.fromNamespaceAndPath(OvniMod.MODID, "sombra"), List.of("ovni:sombra", "sombra")),
                "ovni:sombra nunca pode ser levado, mesmo se estiver na lista");
        confere(AnimalDeOutroMod.TIPO != null, "a vaca de outro mod (outromod:cow) não foi registrada no servidor de teste");
        confere(!Abducao.podeLevar(AnimalDeOutroMod.TIPO.create(level), List.of("cow", "outromod:cow", "minecraft:cow")),
                "a vaca de outro mod nunca pode ser levada, mesmo se estiver na lista");
        confere(!Abducao.podeLevar(ModEntidades.SOMBRA.get().create(level), List.of("ovni:sombra", "sombra")), "a sombra nunca pode ser levada");
        confere(!Abducao.podeLevar(jogador, padrao), "um jogador nunca pode ser levado");

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(level))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    OvniEntity ovni = EventosOvni.invocar(jogador);
                    confere(ovni != null, "não deu para invocar o OVNI: " + descreverOvniAtivo(server));
                    nave.add(ovni);
                })
                .thenWaitUntil(() -> confere(!primeira(nave).chegando() && primeira(nave).ativa(), "o OVNI ainda está descendo"))
                .thenExecute(() -> {
                    OvniEntity ovni = primeira(nave);
                    double cx = ovni.getX();
                    double cz = ovni.getZ();
                    // Cinco permitidos, mais longe do centro (a nave pega primeiro os mais perto: se uma regra
                    // falhar, ela pega um protegido antes).
                    permitidos.add(animal(level, EntityType.COW, cx, cz, 0, 6.5));
                    permitidos.add(animal(level, EntityType.SHEEP, cx, cz, 1, 6.5));
                    permitidos.add(animal(level, EntityType.PIG, cx, cz, 2, 6.5));
                    permitidos.add(animal(level, EntityType.CHICKEN, cx, cz, 3, 6.5));
                    permitidos.add(animal(level, EntityType.HORSE, cx, cz, 4, 6.5));

                    // Protegidos, mais perto do centro do feixe.
                    Sheep comNome = animal(level, EntityType.SHEEP, cx, cz, 0, 2.5);
                    comNome.setCustomName(Component.literal("Dolly"));
                    protegidos.put(comNome, "ovelha com nome");
                    Horse domado = animal(level, EntityType.HORSE, cx, cz, 1, 2.5);
                    domado.setTamed(true);
                    domado.setOwnerUUID(jogador.getUUID());
                    protegidos.put(domado, "cavalo domado com dono");
                    Pig naCorda = animal(level, EntityType.PIG, cx, cz, 2, 2.5);
                    BlockPos cerca = BlockPos.containing(naCorda.getX() + 1.5, naCorda.getY(), naCorda.getZ());
                    level.setBlockAndUpdate(cerca, Blocks.OAK_FENCE.defaultBlockState());
                    naCorda.setLeashedTo(LeashFenceKnotEntity.getOrCreateKnot(level, cerca), true);
                    protegidos.put(naCorda, "porco preso na corda");
                    Pig montado = animal(level, EntityType.PIG, cx, cz, 3, 2.5);
                    Chicken montando = animal(level, EntityType.CHICKEN, cx, cz, 3, 2.5);
                    montando.startRiding(montado, true);
                    protegidos.put(montado, "porco montado");
                    protegidos.put(montando, "galinha montando");
                    Pig comSela = animal(level, EntityType.PIG, cx, cz, 4, 2.5);
                    comSela.equipSaddle(new ItemStack(Items.SADDLE), null);
                    protegidos.put(comSela, "porco com sela");
                    protegidos.put(animal(level, EntityType.MOOSHROOM, cx, cz, 5, 3.5), "vaca de cogumelo (fora da lista)");
                    protegidos.put(animal(level, EntityType.GOAT, cx, cz, 6, 3.5), "cabra (fora da lista)");
                    protegidos.put(animal(level, AnimalDeOutroMod.TIPO, cx, cz, 7, 3.5), "vaca de outro mod (outromod:cow, com a lista padrão)");
                    for (Mob m : protegidos.keySet()) {
                        confere(m.isAlive() && m.level() == level, "o animal de teste não entrou no mundo: " + protegidos.get(m));
                    }
                    confere(ovni.soltarFeixe(), "o OVNI não soltou o feixe");
                })
                // Enquanto o feixe estiver ligado: nenhum protegido sobe. O primeiro que começar a subir
                // ganha um nome no meio do caminho e tem de ser solto na hora.
                .thenExecuteFor(20, () -> anotarProtegidos(protegidos, violacoes))
                .thenWaitUntil(() -> {
                    anotarProtegidos(protegidos, violacoes);
                    OvniEntity ovni = primeira(nave);
                    if (renomeado[0] == null) {
                        for (Mob m : permitidos) {
                            if (m.getPersistentData().contains(Abducao.MARCA) && m.getY() > alturaDoChao(level, m) + 3.0) {
                                m.setCustomName(Component.literal("Mimosa"));
                                renomeado[0] = m;
                                break;
                            }
                        }
                    }
                    if (renomeado[0] != null && !renomeado[0].getPersistentData().contains(Abducao.MARCA)
                            && renomeado[0].hasEffect(MobEffects.SLOW_FALLING)) {
                        soltoComQuedaLenta[0] = true;
                    }
                    confere(!ovni.soltandoFeixe(), "o feixe ainda está ligado (levando " + ovni.abducao().levados() + ")");
                })
                .thenExecute(() -> {
                    anotarProtegidos(protegidos, violacoes);
                    confere(violacoes.isEmpty(), "regras da abdução quebradas: " + violacoes);
                    confere(renomeado[0] != null, "nenhum animal chegou a subir");
                    Mob mimosa = renomeado[0];
                    confere(mimosa.isAlive() && !mimosa.isRemoved(), "o animal que ganhou nome no meio da subida foi levado mesmo assim");
                    confere(soltoComQuedaLenta[0] && !mimosa.getPersistentData().contains(Abducao.MARCA),
                            "o animal que ganhou nome devia ser solto com Queda Lenta");
                    long levados = permitidos.stream().filter(Entity::isRemoved).count();
                    long sobraram = permitidos.stream().filter(m -> m.isAlive() && !m.isRemoved()).count();
                    OvniMod.LOGGER.info("[OVNI teste] abdução: {} levado(s), {} ficaram (1 deles ganhou nome no meio da subida)", levados, sobraram);
                    confere(levados == OvniConfig.ABDUCAO_MAXIMO.get(), "deviam ser levados " + OvniConfig.ABDUCAO_MAXIMO.get() + " animais, foram " + levados);
                    for (Mob m : permitidos) {
                        if (m.isRemoved()) {
                            confere(m.getRemovalReason() == Entity.RemovalReason.DISCARDED, "um animal levado não sumiu do jeito certo: " + m.getRemovalReason());
                        } else {
                            confere(!m.getPersistentData().contains(Abducao.MARCA) && !m.isNoGravity(), "um animal que ficou continua flutuando");
                        }
                    }
                    // O limite é por aparição: um feixe novo não leva mais nenhum (ainda sobra um permitido sem nome).
                    confere(permitidos.stream().anyMatch(m -> m.isAlive() && !m.isRemoved() && !m.hasCustomName()),
                            "não sobrou nenhum animal permitido para conferir o limite por aparição");
                    confere(primeira(nave).soltarFeixe(), "o OVNI não soltou o segundo feixe");
                })
                .thenExecuteFor(80, () -> {
                    for (Mob m : permitidos) {
                        confere(m.isRemoved() || !m.getPersistentData().contains(Abducao.MARCA),
                                "o segundo feixe levou mais um animal: o limite devia ser por aparição (levados: "
                                        + primeira(nave).abducao().levados() + ")");
                    }
                })
                .thenExecute(() -> {
                    // A marca no chão aparece quando ela vai embora.
                    OvniEntity ovni = primeira(nave);
                    List<BlockPos> centros = ovni.ondeOFeixeBateu();
                    confere(!centros.isEmpty(), "o OVNI não lembrou onde o feixe bateu");
                    ovni.irEmbora();
                    BlockPos c = centros.get(0);
                    int topo = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ()) - 1;
                    int podzol = 0;
                    int alcance = OvniConfig.RAIO_MARCA.get() + 1;
                    for (int dx = -alcance; dx <= alcance; dx++) {
                        for (int dz = -alcance; dz <= alcance; dz++) {
                            if (level.getBlockState(new BlockPos(c.getX() + dx, topo, c.getZ() + dz)).is(Blocks.PODZOL)) podzol++;
                        }
                    }
                    OvniMod.LOGGER.info("[OVNI teste] marca da ida embora em {}: {} bloco(s) de podzol", c.toShortString(), podzol);
                    confere(podzol >= 12, "a marca da ida embora não apareceu no chão (podzol: " + podzol + ")");
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    /** Anota (sem lançar, porque dentro de thenWaitUntil uma falha só faria tentar de novo) qualquer protegido que subiu ou sumiu. */
    private static void anotarProtegidos(Map<Mob, String> protegidos, List<String> violacoes) {
        for (Map.Entry<Mob, String> e : protegidos.entrySet()) {
            Mob m = e.getKey();
            String erro = m.isRemoved() ? "o OVNI levou um animal protegido: " + e.getValue()
                    : m.getPersistentData().contains(Abducao.MARCA) || m.isNoGravity() ? "um animal protegido começou a subir: " + e.getValue()
                    // Queda Lenta = foi pego pelo feixe e solto depois (a segunda trava), o que também não pode.
                    : m.hasEffect(MobEffects.SLOW_FALLING) ? "um animal protegido foi pego pelo feixe (e solto): " + e.getValue() : null;
            if (erro != null && !violacoes.contains(erro)) violacoes.add(erro);
        }
    }

    // =====================================================================
    // 10. Marca no chão: só grama, terra e plantas; nunca blocos colocados
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_10_marca_blocos", timeoutTicks = 200)
    public static void marcaNaoTocaEmBlocosColocados(GameTestHelper h) {
        preparar(h, 6000L);
        int raio = RAIO_REGRAS;
        chaoDeGrama(h);
        // Plantas que devem sumir.
        h.setBlock(new BlockPos(7, 0, 7), Blocks.POPPY.defaultBlockState());
        h.setBlock(new BlockPos(9, 0, 9), Blocks.DANDELION.defaultBlockState());
        h.setBlock(new BlockPos(8, 0, 6), Blocks.SHORT_GRASS.defaultBlockState());
        plantaAlta(h, new BlockPos(6, 0, 8), Blocks.ROSE_BUSH);
        plantaAlta(h, new BlockPos(10, 0, 8), Blocks.TALL_GRASS);
        // Blocos de jogador que nunca podem mudar.
        h.setBlock(new BlockPos(5, -1, 9), Blocks.OAK_PLANKS.defaultBlockState());
        h.setBlock(new BlockPos(11, -1, 7), Blocks.STONE_BRICKS.defaultBlockState());
        h.setBlock(new BlockPos(9, 0, 6), Blocks.TORCH.defaultBlockState());
        h.setBlock(new BlockPos(7, 0, 10), Blocks.OAK_PLANKS.defaultBlockState());
        h.setBlock(new BlockPos(4, 0, 8), Blocks.OAK_SAPLING.defaultBlockState());
        h.setBlock(new BlockPos(8, -1, 11), Blocks.DIRT_PATH.defaultBlockState());

        MarcasNoChao.Resultado r = MarcasNoChao.criar(h.getLevel(), h.absolutePos(new BlockPos(8, 0, 8)), raio, false);
        OvniMod.LOGGER.info("[OVNI teste] marca simples: {}", r);
        confere(r.mudados() > 40, "a marca mudou poucos blocos: " + r.mudados());

        confereBloco(h, 5, -1, 9, Blocks.OAK_PLANKS, "as tábuas do chão foram trocadas");
        confereBloco(h, 11, -1, 7, Blocks.STONE_BRICKS, "os tijolos de pedra foram trocados");
        confereBloco(h, 9, 0, 6, Blocks.TORCH, "a tocha sumiu");
        confereBloco(h, 9, -1, 6, Blocks.GRASS_BLOCK, "a grama debaixo da tocha foi trocada");
        confereBloco(h, 7, 0, 10, Blocks.OAK_PLANKS, "o bloco de tábuas sumiu");
        confereBloco(h, 7, -1, 10, Blocks.GRASS_BLOCK, "a grama debaixo do bloco de tábuas foi trocada");
        confereBloco(h, 4, 0, 8, Blocks.OAK_SAPLING, "a muda sumiu");
        confereBloco(h, 4, -1, 8, Blocks.GRASS_BLOCK, "a grama debaixo da muda foi trocada");
        confereBloco(h, 8, -1, 11, Blocks.DIRT_PATH, "o caminho de terra foi trocado");

        for (BlockPos p : List.of(new BlockPos(7, 0, 7), new BlockPos(9, 0, 9), new BlockPos(8, 0, 6),
                new BlockPos(6, 0, 8), new BlockPos(6, 1, 8), new BlockPos(10, 0, 8), new BlockPos(10, 1, 8))) {
            confere(h.getBlockState(p).isAir(), "a planta em " + p.toShortString() + " devia sumir, está " + h.getBlockState(p));
        }
        BlockState meio = h.getBlockState(new BlockPos(8, -1, 8));
        confere(meio.is(Blocks.COARSE_DIRT) || meio.is(Blocks.PODZOL), "o meio da marca devia ser terra grossa ou podzol: " + meio);
        confereBloco(h, 8, -1, 8 - raio, Blocks.PODZOL, "a borda da marca devia ser podzol");
        confereBloco(h, 8 + raio, -1, 8, Blocks.PODZOL, "a borda da marca devia ser podzol");
        confereBloco(h, 8, -1, 8 + raio + 2, Blocks.GRASS_BLOCK, "fora da marca a grama devia ficar");

        // Com desenho: o desenho e a borda mudam, as mesmas proteções valem.
        chaoDeGrama(h);
        h.setBlock(new BlockPos(5, -1, 9), Blocks.OAK_PLANKS.defaultBlockState());
        MarcasNoChao.Resultado d = MarcasNoChao.criar(h.getLevel(), h.absolutePos(new BlockPos(8, 0, 8)), raio, true);
        OvniMod.LOGGER.info("[OVNI teste] marca com desenho: {}", d);
        confereBloco(h, 5, -1, 9, Blocks.OAK_PLANKS, "as tábuas do chão foram trocadas (com desenho)");
        confereBloco(h, 8, -1, 8 - raio, Blocks.PODZOL, "a borda da marca com desenho devia ser podzol");
        confereBloco(h, 8, -1, 8, Blocks.COARSE_DIRT, "o centro do desenho devia ser terra grossa");
        terminar(h);
    }

    // =====================================================================
    // 11. Marca no chão: nada muda a até 8 blocos de baús e camas
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_11_marca_bau_cama", timeoutTicks = 200)
    public static void marcaNaoMexePertoDeBausECamas(GameTestHelper h) {
        preparar(h, 6000L);
        int raio = RAIO_REGRAS;
        BlockPos centro = h.absolutePos(new BlockPos(8, 0, 8));

        // Baú em (1, 0, 8): as colunas a até 8 blocos dele (x <= 9 na linha do meio) ficam intactas.
        chaoDeGrama(h);
        h.setBlock(new BlockPos(1, 0, 8), Blocks.CHEST.defaultBlockState());
        h.setBlock(new BlockPos(7, 0, 9), Blocks.POPPY.defaultBlockState());
        MarcasNoChao.Resultado bau = MarcasNoChao.criar(h.getLevel(), centro, raio, false);
        OvniMod.LOGGER.info("[OVNI teste] marca perto do baú: {}", bau);
        confere(bau.protegidas() > 0, "nenhuma coluna foi protegida pelo baú");
        confereBloco(h, 1, 0, 8, Blocks.CHEST, "o baú sumiu");
        for (int x = 3; x <= 9; x++) confereBloco(h, x, -1, 8, Blocks.GRASS_BLOCK, "a grama a até 8 blocos do baú foi trocada (x=" + x + ")");
        confereBloco(h, 7, 0, 9, Blocks.POPPY, "a flor a até 8 blocos do baú sumiu");
        confere(!h.getBlockState(new BlockPos(12, -1, 8)).is(Blocks.GRASS_BLOCK), "longe do baú a marca devia aparecer");

        // Cama em (14, 0, 8)-(14, 0, 7): as colunas a até 8 blocos dela (x >= 6 na linha do meio) ficam intactas.
        h.setBlock(new BlockPos(1, 0, 8), Blocks.AIR.defaultBlockState());
        chaoDeGrama(h);
        BlockState pe = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT);
        h.setBlock(new BlockPos(14, 0, 8), pe);
        h.setBlock(new BlockPos(14, 0, 7), pe.setValue(BedBlock.PART, BedPart.HEAD));
        MarcasNoChao.Resultado cama = MarcasNoChao.criar(h.getLevel(), centro, raio, false);
        OvniMod.LOGGER.info("[OVNI teste] marca perto da cama: {}", cama);
        confere(cama.protegidas() > 0, "nenhuma coluna foi protegida pela cama");
        confere(h.getBlockState(new BlockPos(14, 0, 8)).getBlock() instanceof BedBlock, "a cama sumiu");
        for (int x = 6; x <= 13; x++) confereBloco(h, x, -1, 8, Blocks.GRASS_BLOCK, "a grama a até 8 blocos da cama foi trocada (x=" + x + ")");
        confere(!h.getBlockState(new BlockPos(4, -1, 8)).is(Blocks.GRASS_BLOCK), "longe da cama a marca devia aparecer");
        terminar(h);
    }

    // =====================================================================
    // 12. /ovni marca numa plantação de trigo: deita o trigo, nunca queima
    // =====================================================================

    @GameTest(template = PALCO_GRANDE, skyAccess = true, batch = "ovni_12_marca_trigo", timeoutTicks = 200)
    public static void marcaNoTrigoDeitaEmVezDeQueimar(GameTestHelper h) {
        MinecraftServer server = preparar(h, 6000L);
        // O raio do config (12 por padrão, para a nave de 200 blocos): o palco grande tem 32 x 32.
        int raio = OvniConfig.RAIO_MARCA.get();
        int meio = 16;
        confere(meio - raio - 2 >= 1 && meio + raio + 2 <= 30, "o raio da marca (" + raio + ") não cabe no palco de teste");
        BlockState maduro = ((CropBlock) Blocks.WHEAT).getStateForAge(7);
        for (int x = 0; x <= 31; x++) {
            for (int z = 0; z <= 31; z++) {
                h.setBlock(new BlockPos(x, -2, z), Blocks.DIRT.defaultBlockState());
                h.setBlock(new BlockPos(x, -1, z), Blocks.FARMLAND.defaultBlockState());
                h.setBlock(new BlockPos(x, 0, z), maduro);
            }
        }
        ServerPlayer jogador = jogadorNoServidor(h, meio, 0, meio);
        String saida = comandoComo(server, jogador, "ovni marca desenho");
        OvniMod.LOGGER.info("[OVNI teste] /ovni marca desenho no trigo: {}", saida.trim());
        confere(saida.contains("com desenho"), "/ovni marca desenho não respondeu: " + saida);

        int deitados = 0;
        int intactos = 0;
        int anel = 0;
        // Sem as bordas do palco: no canto fica o bloco de estrutura do próprio GameTest.
        for (int x = 1; x <= 30; x++) {
            for (int z = 1; z <= 30; z++) {
                double d = Math.sqrt((x - meio) * (x - meio) + (z - meio) * (z - meio));
                BlockState solo = h.getBlockState(new BlockPos(x, -1, z));
                BlockState planta = h.getBlockState(new BlockPos(x, 0, z));
                confere(solo.is(Blocks.FARMLAND), "a terra arada em " + x + "," + z + " virou " + solo + " (não pode queimar)");
                if (d > raio + 1.0) {
                    confere(planta == maduro, "o trigo fora da marca mudou em " + x + "," + z + ": " + planta);
                    continue;
                }
                if (planta.isAir()) {
                    anel++;
                } else {
                    confere(planta.is(Blocks.WHEAT), "na marca só pode haver trigo ou terra arada, há " + planta + " em " + x + "," + z);
                    if (planta == maduro) intactos++;
                    else if (((CropBlock) Blocks.WHEAT).getAge(planta) == 0) deitados++;
                }
            }
        }
        OvniMod.LOGGER.info("[OVNI teste] trigo: {} deitado(s), {} intacto(s), {} no anel de terra arada", deitados, intactos, anel);
        confere(deitados > 0, "o desenho não deitou nenhum trigo");
        confere(intactos > 0, "o desenho deitou o trigo todo (devia deixar o fundo intacto)");
        confere(anel >= 12, "o anel da borda devia ficar só com a terra arada (" + anel + ")");
        terminar(h);
    }

    // =====================================================================
    // 13. /ovni perto: parada em cima do jogador, sem fugir, por ~60 s
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_13_perto", timeoutTicks = 3000)
    public static void pertoFicaParadaEmCimaSemFugirEDepoisVaiEmbora(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerPlayer jogador = jogadorNoServidor(h, 4, 0, 8);
        ServerPlayer outro = jogadorNoServidor(h, 12, 0, 8);
        forcarChunks(h.getLevel(), jogador.blockPosition(), 10);
        List<OvniEntity> nave = new ArrayList<>();
        Vec3[] lugar = {Vec3.ZERO};
        long[] inicio = {0L};
        int duracao = OvniEntity.DURACAO_PERTO;
        // O primeiro feixe sozinho (vem ~300 ticks depois): quando ligou e quanto durou.
        long[] feixe = {-1L, -1L};

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(h.getLevel()))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    // Um OVNI normal antes: o /ovni perto troca o do mesmo jogador.
                    confere(EventosOvni.invocar(jogador) != null, "não deu para invocar o OVNI normal: " + descreverOvniAtivo(server));
                    String saida = comandoComo(server, jogador, "ovni perto");
                    confere(saida.contains("parou em cima"), "/ovni perto não respondeu: " + saida);
                    confere(contarOvnis(server) == 1, "devia existir só 1 OVNI depois do /ovni perto, há " + contarOvnis(server));
                    OvniEntity ovni = EventosOvni.ovniAtivo(server);
                    confere(ovni != null && ovni.observando(jogador) && ovni.paradaPerto(), "o /ovni perto não deixou a nave parada observando o jogador");
                    confere(!ovni.chegando(), "a nave do /ovni perto não devia descer das nuvens");
                    nave.add(ovni);
                    double horizontal = Math.hypot(ovni.getX() - jogador.getX(), ovni.getZ() - jogador.getZ());
                    double altura = ovni.getY() - jogador.getY();
                    OvniMod.LOGGER.info("[OVNI teste] /ovni perto: {} blocos na horizontal, {} acima", String.format("%.2f", horizontal), String.format("%.1f", altura));
                    confere(horizontal < 0.5, "a nave devia ficar bem em cima do jogador, está a " + horizontal + " blocos na horizontal");
                    confere(Math.abs(altura - OvniConfig.ALTURA.get()) < 0.5, "a nave devia ficar " + OvniConfig.ALTURA.get() + " blocos acima, está " + altura);
                    lugar[0] = ovni.position();
                    inicio[0] = h.getLevel().getGameTime();
                    // Olhando direto para a barriga e embaixo dela: num encontro normal, ela fugiria nos dois casos.
                    jogador.setXRot(-90.0F);
                    String deOutro = comandoComo(server, outro, "ovni perto");
                    confere(deOutro.contains("só um por vez"), "/ovni perto para outro jogador devia falhar, saiu: " + deOutro);
                })
                .thenExecuteFor(duracao - 40, () -> {
                    OvniEntity ovni = primeira(nave);
                    long passou = h.getLevel().getGameTime() - inicio[0];
                    confere(ovni.isAlive() && ovni.ativa(), "a nave do /ovni perto fugiu cedo (" + passou + " ticks)");
                    confere(ovni.position().distanceTo(lugar[0]) < 0.01, "a nave do /ovni perto saiu do lugar");
                    if (ovni.soltandoFeixe() && feixe[0] < 0) feixe[0] = passou;
                    if (!ovni.soltandoFeixe() && feixe[0] >= 0 && feixe[1] < 0) feixe[1] = passou - feixe[0];
                })
                .thenWaitUntil(() -> confere(!primeira(nave).ativa(), "a nave do /ovni perto ainda está parada"))
                .thenExecute(() -> {
                    long passou = h.getLevel().getGameTime() - inicio[0];
                    OvniMod.LOGGER.info("[OVNI teste] /ovni perto: foi embora {} ticks depois", passou);
                    OvniMod.LOGGER.info("[OVNI teste] /ovni perto: o primeiro feixe ligou em {} e durou {} ticks", feixe[0], feixe[1]);
                    confere(feixe[1] > 0, "o primeiro feixe do /ovni perto não ligou e desligou (ligou em " + feixe[0] + ")");
                    // Com um animal do mundo subindo, o feixe espera ele chegar: aí só não pode durar menos.
                    boolean levou = primeira(nave).abducao().levados() > 0;
                    confere(feixe[1] >= RegrasFeixe.DURACAO_PERTO_TICKS - 2 && (levou || feixe[1] <= RegrasFeixe.DURACAO_PERTO_TICKS + 2),
                            "no /ovni perto o feixe devia durar " + RegrasFeixe.DURACAO_PERTO_TICKS + " ticks, durou " + feixe[1]);
                    confere(passou >= duracao - 5 && passou <= duracao + 40, "a nave devia ir embora depois de ~" + duracao + " ticks, foi depois de " + passou);
                    confere(primeira(nave).fase() == 1 || primeira(nave).fase() == 2, "a nave não entrou na fuga normal (fase " + primeira(nave).fase() + ")");
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    // =====================================================================
    // 14. Embaixo do disco: a nave foge (e não recua quando o jogador vem)
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_14_embaixo", timeoutTicks = 1000)
    public static void entrarEmbaixoDoDiscoFazFugir(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerPlayer jogador = jogadorNoServidor(h, 8, 0, 8);
        forcarChunks(h.getLevel(), jogador.blockPosition(), 10);
        List<OvniEntity> nave = new ArrayList<>();
        Vec3[] lugar = {Vec3.ZERO};
        long[] dentro = {0L};
        double raio = FormaOvni.RAIO_MAXIMO;

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(h.getLevel()))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    // Olhando para o chão: assim nunca encara a nave, e só a distância pode fazer ela fugir.
                    jogador.setXRot(90.0F);
                    OvniEntity ovni = EventosOvni.invocar(jogador);
                    confere(ovni != null, "não deu para invocar o OVNI: " + descreverOvniAtivo(server));
                    nave.add(ovni);
                })
                .thenWaitUntil(() -> confere(!primeira(nave).chegando(), "a nave ainda está descendo"))
                .thenExecute(() -> {
                    OvniEntity ovni = primeira(nave);
                    confere(ovni.ativa(), "a nave fugiu antes de o jogador se mexer");
                    double horizontal = Math.hypot(ovni.getX() - jogador.getX(), ovni.getZ() - jogador.getZ());
                    double fuga = ovni.distanciaDeFuga(jogador);
                    OvniMod.LOGGER.info("[OVNI teste] embaixo: nave a {} blocos na horizontal, foge a menos de {}",
                            String.format("%.1f", horizontal), String.format("%.1f", fuga));
                    confere(Math.abs(horizontal - OvniConfig.DISTANCIA.get()) < 2.0,
                            "a nave devia observar a " + OvniConfig.DISTANCIA.get() + " blocos, está a " + horizontal);
                    confere(Math.abs(fuga - raio) < 0.01, "o limite da fuga devia ser o raio da nave (" + raio + "), é " + fuga);
                    // Anda na direção da nave até ficar 5 blocos fora da borda.
                    lugar[0] = ovni.position();
                    moverNaDirecaoDaNave(jogador, ovni, raio + 5.0);
                })
                .thenExecuteFor(60, () -> {
                    OvniEntity ovni = primeira(nave);
                    confere(ovni.ativa(), "a nave fugiu com o jogador fora do disco (a " + distanciaHorizontal(ovni, jogador) + " blocos)");
                    double andou = Math.hypot(ovni.getX() - lugar[0].x, ovni.getZ() - lugar[0].z);
                    confere(andou < 0.5, "a nave recuou " + andou + " blocos quando o jogador veio na direção dela");
                })
                .thenExecute(() -> {
                    // Entra embaixo do disco: 5 blocos dentro da borda.
                    moverNaDirecaoDaNave(jogador, primeira(nave), raio - 5.0);
                    dentro[0] = h.getLevel().getGameTime();
                })
                .thenWaitUntil(() -> confere(!primeira(nave).ativa(), "a nave não fugiu com o jogador embaixo do disco"))
                .thenExecute(() -> {
                    long passou = h.getLevel().getGameTime() - dentro[0];
                    OvniMod.LOGGER.info("[OVNI teste] embaixo: fugiu {} tick(s) depois de o jogador entrar embaixo", passou);
                    confere(passou <= 5, "a nave demorou " + passou + " ticks para fugir com o jogador embaixo");
                    confere(primeira(nave).fase() == 1 || primeira(nave).fase() == 2, "a nave não entrou na fuga normal (fase " + primeira(nave).fase() + ")");
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    // =====================================================================
    // 15. Animal solto dentro de um bloco sobe até o lugar livre (não sufoca)
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_15_solto_no_bloco", timeoutTicks = 200)
    public static void animalSoltoDentroDeUmBlocoNaoSufoca(GameTestHelper h) {
        preparar(h, MEIA_NOITE);
        ServerLevel level = h.getLevel();
        // Um tronco de 3 blocos, e a vaca no meio dele, como se o puxão da subida a tivesse levado para dentro.
        for (int y = 0; y <= 2; y++) h.setBlock(new BlockPos(8, y, 8), Blocks.OAK_LOG.defaultBlockState());
        Cow vaca = EntityType.COW.create(level);
        confere(vaca != null, "não deu para criar a vaca");
        Vec3 dentro = h.absoluteVec(new Vec3(8.5, 0.5, 8.5));
        vaca.moveTo(dentro.x, dentro.y, dentro.z, 0.0F, 0.0F);
        CompoundTag antes = new CompoundTag();
        antes.putBoolean("semIA", false);
        antes.putBoolean("semGravidade", false);
        vaca.getPersistentData().put(Abducao.MARCA, antes);
        vaca.setNoAi(true);
        vaca.setNoGravity(true);
        level.addFreshEntity(vaca);
        ANIMAIS.add(vaca);
        confere(!level.noCollision(vaca), "a vaca devia começar dentro do tronco");

        Abducao.soltarNoLivre(vaca);
        double subiu = vaca.getY() - dentro.y;
        OvniMod.LOGGER.info("[OVNI teste] solto no bloco: subiu {} blocos até o lugar livre", String.format("%.1f", subiu));
        confere(level.noCollision(vaca), "a vaca continua dentro de um bloco depois de solta");
        confere(subiu > 2.0 && subiu < 4.0, "a vaca devia subir até logo acima do tronco, subiu " + subiu);
        confere(!vaca.isNoAi() && !vaca.isNoGravity() && vaca.hasEffect(MobEffects.SLOW_FALLING)
                && !vaca.getPersistentData().contains(Abducao.MARCA), "a vaca não foi solta direito");
        h.runAfterDelay(100, () -> {
            confere(vaca.isAlive() && !vaca.isRemoved(), "a vaca solta morreu (dano: "
                    + (vaca.getLastDamageSource() == null ? "nenhum" : vaca.getLastDamageSource().getMsgId())
                    + ", removida: " + vaca.getRemovalReason() + ", em " + vaca.blockPosition().toShortString() + ")");
            terminar(h);
        });
    }

    // =====================================================================
    // 16. Camadas de tela: nenhuma camada do mod escurece a tela, a vinheta do vanilla nem é desenhada e a
    //     neblina roxa nunca fica mais escura que a do vanilla
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_16_camadas_tela", timeoutTicks = 100)
    public static void camadasDeTelaNuncaEscurecem(GameTestHelper h) {
        preparar(h, MEIA_NOITE);
        // A vinheta roxa saiu de vez: nem a textura nem o .mcmeta existem mais.
        for (String caminho : new String[] {"/assets/ovni/textures/gui/vinheta.png", "/assets/ovni/textures/gui/vinheta.png.mcmeta"}) {
            try (InputStream in = CamadasTela.class.getResourceAsStream(caminho)) {
                confere(in == null, "a vinheta do mod voltou: " + caminho + " existe");
            } catch (IOException e) {
                throw new GameTestAssertException("não deu para conferir " + caminho + ": " + e);
            }
        }

        // A mistura das camadas do mod (halos, rastro, brilhinho, luzes na tela) só soma luz: em nenhuma
        // combinação de cor da tela, cor e alfa da camada, um canal fica mais escuro do que estava.
        float piorQueda = 0.0F;
        for (int t = 0; t <= 20; t++) {
            for (int c = 0; c <= 20; c++) {
                for (int a = 0; a <= 20; a++) {
                    float tela = t / 20.0F;
                    float depois = CamadasTela.misturar(tela, c / 20.0F, a / 20.0F);
                    piorQueda = Math.max(piorQueda, tela - depois);
                }
            }
        }
        confere(piorQueda <= 1.0E-6F, "uma camada do mod escurece a tela em " + piorQueda
                + " (mistura " + CamadasTela.MISTURA_FONTE + "/" + CamadasTela.MISTURA_DESTINO + ")");
        // Até uma camada preta e opaca por cima deixa a tela como estava.
        confere(CamadasTela.misturar(0.6F, 0.0F, 1.0F) >= 0.6F, "uma camada preta e opaca escurece a tela");

        // A vinheta do vanilla nem é desenhada: o GuiMixin cancela o Gui.renderVignette, menos com o aviso da borda.
        confereMixinDaVinheta();
        confereRegraDaBorda(h);
        // A cor roxa da neblina nunca tem menos luminância que a do vanilla, em nenhuma cor de partida nem força.
        float piorNeblina = confereCorDaNeblina();
        OvniMod.LOGGER.info("[OVNI teste] camadas: maior queda de brilho {}; maior queda de luminância da neblina {}",
                piorQueda, piorNeblina);
        terminar(h);
    }

    /**
     * O mixin está declarado no neoforge.mods.toml, a config dele lista o GuiMixin como de cliente e obrigatório,
     * e o GuiMixin cancela o Gui.renderVignette no começo. No Gui do 1.21.1 (lido do JAR, sem carregar a classe,
     * que é só de cliente), o renderVignette só desenha a textura da vinheta, e a abóbora, a luneta, as
     * sobreposições de capacete, a neve fofa e o portal ficam no renderCameraOverlays, fora do que é cancelado.
     */
    private static void confereMixinDaVinheta() {
        var arquivoDoMod = net.neoforged.fml.ModList.get().getModFileById(OvniMod.MODID).getFile();
        String toml = lerTexto(arquivoDoMod.findResource("META-INF", "neoforge.mods.toml"));
        confere(Pattern.compile("(?m)^\\[\\[mixins]]\\s*\\R\\s*config\\s*=\\s*\"ovni\\.mixins\\.json\"").matcher(toml).find(),
                "o neoforge.mods.toml não declara o ovni.mixins.json");
        com.google.gson.JsonObject config = com.google.gson.JsonParser
                .parseString(lerTexto(arquivoDoMod.findResource("ovni.mixins.json"))).getAsJsonObject();
        confere(config.get("required").getAsBoolean(), "o ovni.mixins.json não é obrigatório");
        confere("com.tiago.ovni.mixin".equals(config.get("package").getAsString()), "pacote errado no ovni.mixins.json");
        confere(config.getAsJsonArray("client").contains(new com.google.gson.JsonPrimitive("GuiMixin")),
                "o GuiMixin não está na lista de cliente do ovni.mixins.json");

        org.objectweb.asm.tree.ClassNode mixin = lerClasse(arquivoDoMod.findResource("com", "tiago", "ovni", "mixin", "GuiMixin.class"));
        boolean achou = false;
        for (org.objectweb.asm.tree.MethodNode m : mixin.methods) {
            if (m.visibleAnnotations == null) continue;
            for (org.objectweb.asm.tree.AnnotationNode a : m.visibleAnnotations) {
                if (!a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")) continue;
                var valores = valoresDa(a);
                List<?> alvos = (List<?>) valores.get("method");
                List<?> ats = (List<?>) valores.get("at");
                String at = ats == null || ats.isEmpty() ? "?"
                        : String.valueOf(valoresDa((org.objectweb.asm.tree.AnnotationNode) ats.get(0)).get("value"));
                if (alvos != null && alvos.contains("renderVignette")) {
                    confere(Boolean.TRUE.equals(valores.get("cancellable")), "o @Inject do renderVignette não é cancelável");
                    confere("HEAD".equals(at), "o @Inject do renderVignette não está no começo (está em " + at + ")");
                    confere(m.desc.equals("(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/Entity;"
                            + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V"), "assinatura errada no GuiMixin: " + m.desc);
                    achou = true;
                }
            }
        }
        confere(achou, "o GuiMixin não tem um @Inject no renderVignette");

        var arquivoDoJogo = net.neoforged.fml.ModList.get().getModFileById("minecraft").getFile();
        org.objectweb.asm.tree.ClassNode gui = lerClasse(arquivoDoJogo.findResource("net", "minecraft", "client", "gui", "Gui.class"));
        org.objectweb.asm.tree.MethodNode vinheta = metodo(gui, "renderVignette",
                "(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/Entity;)V");
        org.objectweb.asm.tree.MethodNode camera = metodo(gui, "renderCameraOverlays", null);
        Set<String> naVinheta = referencias(vinheta);
        Set<String> naCamera = referencias(camera);
        confere(naCamera.contains("renderVignette"), "o renderCameraOverlays não chama mais o renderVignette");
        confere(naVinheta.contains("VIGNETTE_LOCATION"), "o renderVignette não desenha mais a textura da vinheta");
        for (String outro : new String[] {"PUMPKIN_BLUR_LOCATION", "POWDER_SNOW_OUTLINE_LOCATION", "renderSpyglassOverlay",
                "renderPortalOverlay", "renderHelmetOverlay", "renderTextureOverlay"}) {
            confere(!naVinheta.contains(outro), "o renderVignette também desenha " + outro + ": cancelar ele tiraria isso");
            confere(naCamera.contains(outro), "o renderCameraOverlays não tem mais " + outro);
        }
    }

    /** Com uma borda do mundo de verdade: longe dela, a vinheta é cancelada; perto ou fora, o aviso vermelho fica. */
    private static void confereRegraDaBorda(GameTestHelper h) {
        ServerPlayer jogador = h.makeMockServerPlayerInLevel();
        net.minecraft.world.level.border.WorldBorder borda = new net.minecraft.world.level.border.WorldBorder();
        borda.setSize(1000.0);
        borda.setCenter(jogador.getX(), jogador.getZ());
        float longe = CamadasTela.avisoDaBorda(borda, jogador);
        confere(longe == 0.0F && !CamadasTela.desenharVinhetaVanilla(longe),
                "longe da borda do mundo a vinheta seria desenhada (aviso " + longe + ")");
        confere(!CamadasTela.desenharVinhetaVanilla(CamadasTela.avisoDaBorda(borda, null)), "sem câmera a vinheta seria desenhada");
        // A 2 blocos da borda (o aviso começa a 5): o aviso vermelho continua.
        borda.setCenter(jogador.getX() + 498.0, jogador.getZ());
        float perto = CamadasTela.avisoDaBorda(borda, jogador);
        confere(perto > 0.5F && perto < 0.7F && CamadasTela.desenharVinhetaVanilla(perto),
                "a 2 blocos da borda o aviso deveria ser ~0,6 e desenhado (deu " + perto + ")");
        // Do lado de fora da borda: aviso cheio.
        borda.setCenter(jogador.getX() + 510.0, jogador.getZ());
        float fora = CamadasTela.avisoDaBorda(borda, jogador);
        confere(fora == 1.0F && CamadasTela.desenharVinhetaVanilla(fora), "fora da borda o aviso deveria ser 1 (deu " + fora + ")");
    }

    /** Devolve a maior queda de luminância achada (tem de ser ~0). */
    private static float confereCorDaNeblina() {
        float pior = 0.0F;
        for (int r = 0; r <= 10; r++) {
            for (int g = 0; g <= 10; g++) {
                for (int b = 0; b <= 10; b++) {
                    for (int i = 0; i <= 10; i++) {
                        float[] cor = {r / 10.0F, g / 10.0F, b / 10.0F};
                        float antes = CamadasTela.luminancia(cor);
                        CamadasTela.corDaNeblina(cor, i / 10.0F);
                        for (float c : cor) confere(c >= 0.0F && c <= 1.0F, "cor da neblina fora de 0 a 1: " + c);
                        pior = Math.max(pior, antes - CamadasTela.luminancia(cor));
                    }
                }
            }
        }
        confere(pior <= 1.0E-5F, "a cor da neblina escurece a luminância em " + pior);
        // O tom continua roxo: numa noite do vanilla, com a força máxima do mod (0,8).
        float[] noite = {0.02F, 0.03F, 0.06F};
        CamadasTela.corDaNeblina(noite, 0.8F);
        confere(noite[2] > noite[1] && noite[0] > noite[1], "a neblina da noite não ficou roxa: "
                + noite[0] + ", " + noite[1] + ", " + noite[2]);
        return pior;
    }

    private static String lerTexto(Path caminho) {
        try {
            return Files.readString(caminho);
        } catch (IOException e) {
            throw new GameTestAssertException("não deu para ler " + caminho + ": " + e);
        }
    }

    private static org.objectweb.asm.tree.ClassNode lerClasse(Path caminho) {
        try {
            org.objectweb.asm.tree.ClassNode no = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(Files.readAllBytes(caminho)).accept(no, 0);
            return no;
        } catch (IOException e) {
            throw new GameTestAssertException("não deu para ler a classe " + caminho + ": " + e);
        }
    }

    private static Map<String, Object> valoresDa(org.objectweb.asm.tree.AnnotationNode a) {
        Map<String, Object> valores = new java.util.HashMap<>();
        if (a.values != null) {
            for (int k = 0; k + 1 < a.values.size(); k += 2) {
                Object v = a.values.get(k + 1);
                // Enums vêm como {descritor, nome}
                if (v instanceof String[] e && e.length == 2) v = e[1];
                valores.put((String) a.values.get(k), v);
            }
        }
        return valores;
    }

    private static org.objectweb.asm.tree.MethodNode metodo(org.objectweb.asm.tree.ClassNode classe, String nome, String desc) {
        for (org.objectweb.asm.tree.MethodNode m : classe.methods) {
            if (m.name.equals(nome) && (desc == null || m.desc.equals(desc))) return m;
        }
        throw new GameTestAssertException("o " + classe.name + " não tem mais o " + nome + (desc == null ? "" : desc));
    }

    /** Nomes dos campos e métodos que um método usa. */
    private static Set<String> referencias(org.objectweb.asm.tree.MethodNode m) {
        Set<String> nomes = new HashSet<>();
        for (var instrucao : m.instructions) {
            if (instrucao instanceof org.objectweb.asm.tree.FieldInsnNode f) nomes.add(f.name);
            else if (instrucao instanceof org.objectweb.asm.tree.MethodInsnNode c) nomes.add(c.name);
        }
        return nomes;
    }

    // =====================================================================
    // 17. Com a nave em cima: nem Escuridão nem Cegueira
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_17_sem_escuridao", timeoutTicks = 1000)
    public static void naveEmCimaNaoAplicaEscuridaoNemCegueira(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerLevel level = h.getLevel();
        ServerPlayer jogador = jogadorNoServidor(h, 8, 0, 8);
        forcarChunks(level, jogador.blockPosition(), 10);
        List<OvniEntity> nave = new ArrayList<>();

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(level))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    // Sem nave, o susto das sombras escurece normalmente (o gancho funciona).
                    SombraEntity.escurecerNoSusto(jogador);
                    confere(jogador.hasEffect(MobEffects.DARKNESS) && jogador.hasEffect(MobEffects.BLINDNESS),
                            "sem nave, o susto devia dar Escuridão e Cegueira");
                    jogador.removeAllEffects();

                    OvniEntity ovni = EventosOvni.invocarPerto(jogador);
                    confere(ovni != null, "o /ovni perto não criou a nave");
                    nave.add(ovni);
                    confere(ovni.naveEmCima(jogador), "a nave do /ovni perto devia contar como em cima");
                    for (int i = 0; i < 5; i++) ovni.efeitoSombrio(level, jogador, 0);
                    SombraEntity.escurecerNoSusto(jogador);
                    confereSemEscuro(jogador, "logo depois do /ovni perto");
                })
                // A nave agindo sozinha (efeitos, sombras, feixe) por 600 ticks: nunca escurece o jogador.
                .thenExecuteFor(600, () -> confereSemEscuro(jogador, "com a nave do /ovni perto agindo"))
                .thenExecute(() -> {
                    // Na posição normal (110 blocos), a nave também está perto: sem Escuridão.
                    primeira(nave).discard();
                    nave.clear();
                    OvniEntity ovni = EventosOvni.invocar(jogador);
                    confere(ovni != null, "não deu para invocar o OVNI normal: " + descreverOvniAtivo(server));
                    nave.add(ovni);
                })
                .thenWaitUntil(() -> confere(!primeira(nave).chegando(), "a nave ainda está descendo"))
                .thenExecute(() -> {
                    OvniEntity ovni = primeira(nave);
                    double horizontal = distanciaHorizontal(ovni, jogador);
                    confere(horizontal < OvniEntity.DISTANCIA_SEM_ESCURIDAO && ovni.naveEmCima(jogador),
                            "a 110 blocos a nave devia contar como perto (está a " + horizontal + ")");
                    ovni.efeitoSombrio(level, jogador, 0);
                    SombraEntity.escurecerNoSusto(jogador);
                    confereSemEscuro(jogador, "com a nave a " + Math.round(horizontal) + " blocos");
                    // Bem longe (a 140 blocos do centro), a Escuridão volta.
                    moverNaDirecaoDaNave(jogador, ovni, OvniEntity.DISTANCIA_SEM_ESCURIDAO + 10.0);
                    confere(!ovni.naveEmCima(jogador), "a 140 blocos a nave não devia contar como perto");
                    ovni.efeitoSombrio(level, jogador, 0);
                    confere(jogador.hasEffect(MobEffects.DARKNESS), "longe da nave, a Escuridão do OVNI devia continuar");
                    OvniMod.LOGGER.info("[OVNI teste] sem escuridão: nada a {} blocos e no /ovni perto; Escuridão a {} blocos",
                            Math.round(horizontal), Math.round(distanciaHorizontal(ovni, jogador)));
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    // =====================================================================
    // 18. Qualquer jogador a menos de 20 blocos do casco (3D) faz a nave fugir
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_18_perto_do_casco", timeoutTicks = 1000)
    public static void qualquerJogadorPertoDoCascoFazFugir(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerLevel level = h.getLevel();
        ServerPlayer observado = jogadorNoServidor(h, 8, 0, 8);
        forcarChunks(level, observado.blockPosition(), 10);
        observado.setXRot(90.0F); // olhando para o chão: nunca encara
        List<OvniEntity> nave = new ArrayList<>();
        List<ServerPlayer> outro = new ArrayList<>();
        long[] chegou = {0L};

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(level))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    OvniEntity ovni = EventosOvni.invocar(observado);
                    confere(ovni != null, "não deu para invocar o OVNI: " + descreverOvniAtivo(server));
                    nave.add(ovni);
                })
                .thenWaitUntil(() -> confere(!primeira(nave).chegando(), "a nave ainda está descendo"))
                .thenExecute(() -> {
                    // Outro jogador (não o observado) bem embaixo do centro, mas 30 blocos abaixo do casco:
                    // na horizontal está dentro do disco, em 3D está longe. Não foge.
                    OvniEntity ovni = primeira(nave);
                    ServerPlayer b = h.makeMockServerPlayerInLevel();
                    b.setXRot(90.0F);
                    outro.add(b);
                    b.moveTo(ovni.getX(), ovni.getY() - b.getBbHeight() - 30.0, ovni.getZ(), 0.0F, 90.0F);
                    confere(Math.abs(ovni.distanciaAoCasco(b) - 30.0) < 0.01, "distância ao casco devia ser 30, é " + ovni.distanciaAoCasco(b));
                })
                .thenExecuteFor(20, () -> confere(primeira(nave).ativa(),
                        "a nave fugiu com o outro jogador a " + primeira(nave).distanciaAoCasco(outro.get(0)) + " blocos do casco"))
                .thenExecute(() -> {
                    // Ao lado da borda, na altura do casco, a 25 blocos: ainda não foge.
                    OvniEntity ovni = primeira(nave);
                    ServerPlayer b = outro.get(0);
                    b.moveTo(ovni.getX() + FormaOvni.RAIO_MAXIMO + 25.0, ovni.getY() + 10.0, ovni.getZ(), 0.0F, 90.0F);
                })
                .thenExecuteFor(20, () -> confere(primeira(nave).ativa(), "a nave fugiu com o outro jogador a 25 blocos da borda"))
                .thenExecute(() -> {
                    // A 18 blocos da borda: foge na hora.
                    OvniEntity ovni = primeira(nave);
                    ServerPlayer b = outro.get(0);
                    b.moveTo(ovni.getX() + FormaOvni.RAIO_MAXIMO + 18.0, ovni.getY() + 10.0, ovni.getZ(), 0.0F, 90.0F);
                    chegou[0] = level.getGameTime();
                })
                .thenWaitUntil(() -> confere(!primeira(nave).ativa(), "a nave não fugiu com um jogador a 18 blocos do casco"))
                .thenExecute(() -> {
                    long passou = level.getGameTime() - chegou[0];
                    OvniMod.LOGGER.info("[OVNI teste] perto do casco: fugiu {} tick(s) depois de outro jogador chegar a 18 blocos", passou);
                    confere(passou <= 3, "a nave demorou " + passou + " ticks para fugir");
                    confere(primeira(nave).fase() == 1 || primeira(nave).fase() == 2, "a nave não entrou na fuga normal");
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    // =====================================================================
    // 19. /ovni perto: campo de força empurra para fora, e ninguém fica dentro do casco
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_19_campo_de_forca", timeoutTicks = 1000)
    public static void campoDeForcaEmpurraParaForaENinguemFicaDentro(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerLevel level = h.getLevel();
        ServerPlayer observado = jogadorNoServidor(h, 8, 0, 8);
        forcarChunks(level, observado.blockPosition(), 10);
        List<OvniEntity> nave = new ArrayList<>();
        List<ServerPlayer> outro = new ArrayList<>();
        double[] menor = {Double.MAX_VALUE};

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(level))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    OvniEntity ovni = EventosOvni.invocarPerto(observado);
                    confere(ovni != null, "o /ovni perto não criou a nave");
                    nave.add(ovni);
                    // Outro jogador voando 8 blocos abaixo da barriga, perto do centro.
                    ServerPlayer b = h.makeMockServerPlayerInLevel();
                    outro.add(b);
                    b.moveTo(ovni.getX() + 20.0, ovni.getY() - b.getBbHeight() - 8.0, ovni.getZ(), 0.0F, 0.0F);
                    b.setOnGround(false);
                })
                .thenIdle(1)
                .thenExecute(() -> {
                    ServerPlayer b = outro.get(0);
                    Vec3 v = b.getDeltaMovement();
                    OvniMod.LOGGER.info("[OVNI teste] campo de força: a 8 blocos, velocidade {}", v);
                    confere(v.y < -0.08, "o campo de força devia empurrar para baixo (para fora), velocidade " + v);
                    confere(b.hasEffect(MobEffects.SLOW_FALLING), "empurrado no ar, devia ganhar Queda Lenta");
                })
                // Faz o papel do cliente: o jogador anda com a velocidade que o servidor mandou.
                .thenExecuteFor(120, () -> {
                    OvniEntity ovni = primeira(nave);
                    ServerPlayer b = outro.get(0);
                    confere(ovni.ativa(), "a nave do /ovni perto fugiu por causa do campo de força");
                    double d = ovni.distanciaAoCasco(b);
                    confere(d > 0.0, "o jogador ficou dentro do casco");
                    b.setPos(b.position().add(b.getDeltaMovement()));
                })
                .thenExecute(() -> {
                    OvniEntity ovni = primeira(nave);
                    double d = ovni.distanciaAoCasco(outro.get(0));
                    OvniMod.LOGGER.info("[OVNI teste] campo de força: depois de 120 ticks, a {} blocos do casco", String.format("%.1f", d));
                    confere(d >= OvniEntity.RAIO_CAMPO_DE_FORCA - 0.5, "o campo de força devia levar o jogador até ~15 blocos do casco, está a " + d);
                    // Agora dentro do casco, no meio da barriga: sai no tick seguinte.
                    outro.get(0).moveTo(ovni.getX() + 30.0, ovni.getY() + FormaOvni.ALTURA * 0.5, ovni.getZ(), 0.0F, 0.0F);
                    confere(ovni.distanciaAoCasco(outro.get(0)) == 0.0, "o jogador devia começar dentro do casco");
                })
                .thenIdle(1)
                .thenExecute(() -> {
                    OvniEntity ovni = primeira(nave);
                    double d = ovni.distanciaAoCasco(outro.get(0));
                    OvniMod.LOGGER.info("[OVNI teste] campo de força: posto dentro do casco, saiu para {} blocos dele", String.format("%.1f", d));
                    confere(d > 0.0, "o jogador continua dentro do casco");
                    confere(ovni.ativa() && ovni.paradaPerto(), "a nave do /ovni perto não devia fugir");
                    // O mesmo vale para o observado.
                    observado.moveTo(ovni.getX(), ovni.getY() + 1.0, ovni.getZ(), 0.0F, 0.0F);
                })
                .thenIdle(1)
                .thenExecute(() -> {
                    double d = primeira(nave).distanciaAoCasco(observado);
                    confere(d > 0.0, "o observado continua dentro do casco");
                    menor[0] = d;
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    // =====================================================================
    // 20. Sons da nave: arquivos mono e completos, regras do loop, e o "travou" uma vez para o grupo
    // =====================================================================

    /** Um som que o servidor mandou a um jogador (capturado por {@link SonsDaNave#ouvinteDeTeste}). */
    private record SomOuvido(ServerPlayer jogador, ResourceLocation som, float volume, long tick) {}

    private static final ResourceLocation SOM_TRAVOU = OvniMod.id("ovni.travou");

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_20_sons", timeoutTicks = 2000)
    public static void sonsDaNaveTravouUmaVezEZumbidoSoNoCliente(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        confereArquivosDeSom();
        confereRegrasDosSons();

        ServerLevel level = h.getLevel();
        ServerPlayer observado = jogadorNoServidor(h, 8, 0, 8);
        ServerPlayer perto = jogadorNoServidor(h, 38, 0, 8);   // a 30 blocos do observado: grupo, mais baixo
        ServerPlayer longe = jogadorNoServidor(h, 108, 0, 8);  // a 100 blocos: não ouve
        forcarChunks(level, observado.blockPosition(), 10);
        List<OvniEntity> nave = new ArrayList<>();
        List<SomOuvido> ouvidos = new ArrayList<>();
        long[] marco = {0L};

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(level))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    // Todos olhando para o chão: ninguém encara a nave, então ela não foge.
                    for (ServerPlayer p : List.of(observado, perto, longe)) p.setXRot(90.0F);
                    SonsDaNave.ouvinteDeTeste = (jogador, som, volume) ->
                            ouvidos.add(new SomOuvido(jogador, som, volume, level.getGameTime()));
                    OvniEntity ovni = EventosOvni.invocar(observado);
                    confere(ovni != null, "não deu para invocar o OVNI: " + descreverOvniAtivo(server));
                    confere(ovni.chegando(), "a nave devia descer das nuvens");
                    nave.add(ovni);
                })
                .thenWaitUntil(() -> confere(!primeira(nave).chegando(), "a nave ainda está descendo"))
                .thenExecute(() -> {
                    marco[0] = level.getGameTime();
                    confere(contar(ouvidos, SOM_TRAVOU, null) == 0, "o travou tocou antes do fim da descida");
                })
                // Bem mais que o intervalo do zumbido antigo (60 a 110 ticks), para ver que o servidor não toca mais nenhum.
                .thenIdle(240)
                .thenExecute(() -> {
                    confere(primeira(nave).ativa(), "a nave fugiu durante o teste dos sons");
                    confereTravou(ouvidos, observado, perto, longe, marco[0], "na chegada");
                    for (SomOuvido s : ouvidos) {
                        String caminho = s.som().getPath();
                        confere(!caminho.equals("ovni.zumbido") && !caminho.equals("ovni.observando_mix")
                                        && !caminho.equals("ovni.sinal_distante") && !caminho.equals("ovni.zumbido_grave"),
                                "o servidor mandou " + s.som() + " (o zumbido e o sinal são só do cliente)");
                    }
                    OvniMod.LOGGER.info("[OVNI teste] sons: {} som(ns) do servidor na chegada: {}", ouvidos.size(),
                            ouvidos.stream().map(s -> s.som().getPath() + "→" + s.jogador().getGameProfile().getName()
                                    + " " + s.volume()).collect(Collectors.joining(", ")));
                    // O /ovni perto (sem descida) também trava, uma vez.
                    ouvidos.clear();
                    marco[0] = level.getGameTime();
                    String saida = comandoComo(server, observado, "ovni perto");
                    confere(saida.contains("parou em cima"), "/ovni perto não respondeu: " + saida);
                })
                .thenIdle(SonsDaNave.ATRASO_TRAVOU + 40)
                .thenExecute(() -> confereTravou(ouvidos, observado, perto, longe, marco[0], "no /ovni perto"))
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    /** O travou tocou uma vez só para o observado (volume cheio) e para o do grupo (mais baixo), no tempo certo. */
    private static void confereTravou(List<SomOuvido> ouvidos, ServerPlayer observado, ServerPlayer perto,
                                      ServerPlayer longe, long marco, String quando) {
        confere(contar(ouvidos, SOM_TRAVOU, observado) == 1,
                "o observado ouviu o travou " + contar(ouvidos, SOM_TRAVOU, observado) + " vez(es) " + quando);
        confere(contar(ouvidos, SOM_TRAVOU, perto) == 1,
                "o jogador a 30 blocos ouviu o travou " + contar(ouvidos, SOM_TRAVOU, perto) + " vez(es) " + quando);
        confere(contar(ouvidos, SOM_TRAVOU, longe) == 0, "o jogador a 100 blocos ouviu o travou " + quando);
        for (SomOuvido s : ouvidos) {
            if (!s.som().equals(SOM_TRAVOU)) continue;
            float esperado = s.jogador() == observado ? SonsDaNave.VOLUME_TRAVOU : SonsDaNave.VOLUME_TRAVOU * SonsDaNave.VOLUME_GRUPO;
            confere(Math.abs(s.volume() - esperado) < 1.0E-4F, "travou com volume " + s.volume() + " para "
                    + s.jogador().getGameProfile().getName() + " " + quando + " (esperado " + esperado + ")");
            long depois = s.tick() - marco;
            confere(depois >= SonsDaNave.ATRASO_TRAVOU - 1 && depois <= SonsDaNave.ATRASO_TRAVOU + 1,
                    "o travou tocou " + depois + " ticks depois " + quando + " (esperado " + SonsDaNave.ATRASO_TRAVOU + ")");
        }
    }

    private static long contar(List<SomOuvido> ouvidos, ResourceLocation som,
                               @org.jetbrains.annotations.Nullable ServerPlayer jogador) {
        return ouvidos.stream().filter(s -> s.som().equals(som) && (jogador == null || s.jogador() == jogador)).count();
    }

    /**
     * O sounds.json tem exatamente os sons registrados; cada evento vanilla existe; cada arquivo existe, é Ogg Vorbis
     * mono (só mono tem direção no Minecraft) e tem duração; todo .ogg da pasta é usado; as legendas existem nas duas
     * línguas; os quatro sons novos apontam para os arquivos certos, e os dois loops vão por stream.
     */
    private static void confereArquivosDeSom() {
        var arquivo = net.neoforged.fml.ModList.get().getModFileById(OvniMod.MODID).getFile();
        com.google.gson.JsonObject sons = com.google.gson.JsonParser
                .parseString(lerTexto(arquivo.findResource("assets", "ovni", "sounds.json"))).getAsJsonObject();
        com.google.gson.JsonObject pt = com.google.gson.JsonParser
                .parseString(lerTexto(arquivo.findResource("assets", "ovni", "lang", "pt_br.json"))).getAsJsonObject();
        com.google.gson.JsonObject en = com.google.gson.JsonParser
                .parseString(lerTexto(arquivo.findResource("assets", "ovni", "lang", "en_us.json"))).getAsJsonObject();

        Set<String> registrados = ModSons.SONS.getEntries().stream().map(e -> e.getId().getPath()).collect(Collectors.toSet());
        confere(registrados.equals(sons.keySet()), "o sounds.json e o ModSons não batem: registrados " + registrados
                + ", no sounds.json " + sons.keySet());

        Set<String> arquivosUsados = new HashSet<>();
        Map<String, String> arquivoDe = new java.util.HashMap<>();
        Map<String, Boolean> streamDe = new java.util.HashMap<>();
        for (String chave : sons.keySet()) {
            com.google.gson.JsonObject entrada = sons.getAsJsonObject(chave);
            if (entrada.has("subtitle")) {
                String legenda = entrada.get("subtitle").getAsString();
                confere(pt.has(legenda) && en.has(legenda), "a legenda " + legenda + " de " + chave + " falta numa das línguas");
            }
            for (var item : entrada.getAsJsonArray("sounds")) {
                com.google.gson.JsonObject som = item.getAsJsonObject();
                String nome = som.get("name").getAsString();
                if (som.has("type") && som.get("type").getAsString().equals("event")) {
                    confere(BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.parse(nome)),
                            chave + " aponta para o evento " + nome + ", que não existe");
                    continue;
                }
                ResourceLocation id = ResourceLocation.parse(nome);
                confere(id.getNamespace().equals(OvniMod.MODID), chave + " aponta para um arquivo de fora do mod: " + nome);
                Path ogg = arquivo.findResource("assets", "ovni", "sounds", id.getPath() + ".ogg");
                confere(Files.exists(ogg), chave + " aponta para " + nome + ", mas o arquivo " + ogg + " não existe");
                double[] info = infoOgg(ogg);
                confere(info[0] == 1, id.getPath() + ".ogg tem " + (int) info[0] + " canais: só mono vem de uma direção");
                confere(info[1] > 0.5, id.getPath() + ".ogg dura só " + info[1] + " s");
                OvniMod.LOGGER.info("[OVNI teste] sons: {} -> {}.ogg, mono, {} Hz, {} s", chave, id.getPath(),
                        (long) info[2], String.format("%.2f", info[1]));
                arquivosUsados.add(id.getPath());
                arquivoDe.put(chave, id.getPath());
                streamDe.put(chave, som.has("stream") && som.get("stream").getAsBoolean());
            }
        }
        confere("nave_travou".equals(arquivoDe.get("ovni.travou")), "ovni.travou não aponta para nave_travou");
        confere("nave_zumbido".equals(arquivoDe.get("ovni.zumbido")), "ovni.zumbido não aponta para nave_zumbido");
        confere("nave_sinal_distante".equals(arquivoDe.get("ovni.sinal_distante")), "ovni.sinal_distante não aponta para nave_sinal_distante");
        confere("nave_observando_mix".equals(arquivoDe.get("ovni.observando_mix")), "ovni.observando_mix não aponta para nave_observando_mix");
        confere(streamDe.get("ovni.zumbido") && streamDe.get("ovni.observando_mix"), "os loops (zumbido e mix) deviam ir por stream");

        try (var lista = Files.list(arquivo.findResource("assets", "ovni", "sounds"))) {
            for (Path p : lista.toList()) {
                String nome = p.getFileName().toString();
                if (!nome.endsWith(".ogg")) continue;
                confere(arquivosUsados.contains(nome.substring(0, nome.length() - 4)), "o arquivo " + nome + " não é usado no sounds.json");
            }
        } catch (IOException e) {
            throw new GameTestAssertException("não deu para listar os sons: " + e);
        }
    }

    /** Canais, duração (s) e taxa (Hz) de um Ogg Vorbis, lidos do cabeçalho e da última página. */
    private static double[] infoOgg(Path caminho) {
        byte[] b;
        try {
            b = Files.readAllBytes(caminho);
        } catch (IOException e) {
            throw new GameTestAssertException("não deu para ler " + caminho + ": " + e);
        }
        int i = acharBytes(b, new byte[] {1, 'v', 'o', 'r', 'b', 'i', 's'}, 0);
        confere(i >= 0 && acharBytes(b, new byte[] {'O', 'g', 'g', 'S'}, 0) == 0, caminho.getFileName() + " não é um Ogg Vorbis");
        int canais = b[i + 11] & 0xFF;
        long taxa = (b[i + 12] & 0xFFL) | (b[i + 13] & 0xFFL) << 8 | (b[i + 14] & 0xFFL) << 16 | (b[i + 15] & 0xFFL) << 24;
        int ultima = 0;
        for (int p = 0; (p = acharBytes(b, new byte[] {'O', 'g', 'g', 'S'}, p)) >= 0; p++) ultima = p;
        long amostras = 0;
        for (int k = 7; k >= 0; k--) amostras = amostras << 8 | (b[ultima + 6 + k] & 0xFF);
        return new double[] {canais, amostras / (double) Math.max(1L, taxa), taxa};
    }

    private static int acharBytes(byte[] b, byte[] x, int de) {
        fora:
        for (int i = de; i <= b.length - x.length; i++) {
            for (int j = 0; j < x.length; j++) if (b[i + j] != x[j]) continue fora;
            return i;
        }
        return -1;
    }

    /** Volumes, fade de 2 s, intervalo do sinal, escolha do loop pela opção e a direção do som. */
    private static void confereRegrasDosSons() {
        confere(SonsDaNave.peso(true, 500.0) == 1.0F, "o observado não ouve com volume cheio");
        confere(SonsDaNave.peso(false, 30.0) == SonsDaNave.VOLUME_GRUPO && SonsDaNave.VOLUME_GRUPO < 1.0F,
                "quem está a 30 blocos do observado devia ouvir mais baixo");
        confere(SonsDaNave.peso(false, OvniEntity.RAIO_GRUPO) == SonsDaNave.VOLUME_GRUPO, "a 64 blocos ainda é do grupo");
        confere(SonsDaNave.peso(false, OvniEntity.RAIO_GRUPO + 0.5) == 0.0F, "a mais de 64 blocos não devia ouvir");

        float f = 0.0F;
        for (int t = 1; t <= SonsDaNave.FADE_TICKS; t++) {
            f = SonsDaNave.fade(f, true);
            if (t < SonsDaNave.FADE_TICKS) confere(f > 0.0F && f < 1.0F, "o fade-in chegou a " + f + " no tick " + t);
        }
        confere(f == 1.0F, "o fade-in não chegou a 1 em " + SonsDaNave.FADE_TICKS + " ticks (" + f + ")");
        confere(SonsDaNave.FADE_TICKS == 40, "o fade devia durar ~2 s (40 ticks), dura " + SonsDaNave.FADE_TICKS);
        for (int t = 1; t <= SonsDaNave.FADE_TICKS; t++) {
            f = SonsDaNave.fade(f, false);
            if (t < SonsDaNave.FADE_TICKS) confere(f > 0.0F && f < 1.0F, "o fade-out chegou a " + f + " no tick " + t);
        }
        confere(f == 0.0F, "o fade-out não chegou a 0 em " + SonsDaNave.FADE_TICKS + " ticks (" + f + ")");

        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(42L);
        int menor = Integer.MAX_VALUE, maior = 0;
        for (int k = 0; k < 5000; k++) {
            int s = SonsDaNave.proximoSinal(random);
            menor = Math.min(menor, s);
            maior = Math.max(maior, s);
        }
        confere(menor >= 400 && maior <= 800 && menor <= 405 && maior >= 795,
                "o sinal distante devia vir a cada 20 a 40 s (400 a 800 ticks); deu de " + menor + " a " + maior);

        confere(!OvniConfig.SOM_MISTURADO.getDefault(), "o som misturado devia vir desligado");
        confere(SonsDaNave.loop(false).value() == ModSons.ZUMBIDO.get() && SonsDaNave.comSinal(false),
                "sem a opção, o loop devia ser o zumbido, com o sinal à parte");
        confere(SonsDaNave.loop(true).value() == ModSons.OBSERVANDO_MIX.get() && !SonsDaNave.comSinal(true),
                "com a opção, o loop devia ser o mix, sem o sinal à parte");

        Vec3 ouvido = new Vec3(10.0, 64.0, 10.0);
        Vec3 nave = new Vec3(120.0, 150.0, -30.0);
        Vec3 pos = SonsDaNave.naDirecao(ouvido, nave);
        confere(Math.abs(pos.distanceTo(ouvido) - SonsDaNave.DISTANCIA_DO_OUVIDO) < 1.0E-6, "o som não fica a 6 blocos do ouvido");
        confere(pos.subtract(ouvido).normalize().dot(nave.subtract(ouvido).normalize()) > 0.9999, "o som não vem da direção da nave");
    }

    private static void confereSemEscuro(ServerPlayer jogador, String quando) {
        confere(!jogador.hasEffect(MobEffects.DARKNESS), "o jogador recebeu Escuridão " + quando);
        confere(!jogador.hasEffect(MobEffects.BLINDNESS), "o jogador recebeu Cegueira " + quando);
    }

    /** Põe o jogador a {@code distancia} blocos do centro da nave, na horizontal, na reta entre os dois. */
    private static void moverNaDirecaoDaNave(ServerPlayer jogador, OvniEntity ovni, double distancia) {
        double dx = jogador.getX() - ovni.getX();
        double dz = jogador.getZ() - ovni.getZ();
        double d = Math.max(1.0E-3, Math.hypot(dx, dz));
        jogador.moveTo(ovni.getX() + dx / d * distancia, jogador.getY(), ovni.getZ() + dz / d * distancia, 0.0F, 90.0F);
    }

    private static double distanciaHorizontal(Entity a, Entity b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    // =====================================================================
    // 21. Dentro do feixe: detecção da câmera, transição, nada que escureça e as texturas
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_21_dentro_do_feixe", timeoutTicks = 100)
    public static void dentroDoFeixeDetectaACameraENaoEscurece(GameTestHelper h) {
        preparar(h, MEIA_NOITE);
        confereDeteccaoDoFeixe();
        confereTransicaoDoFeixe();
        float piorQueda = confereTelaDentroDoFeixe();
        confereCodigoDoFeixe();
        confereTexturasDoFeixe();
        confereEspiralEIntensidade();
        OvniMod.LOGGER.info("[OVNI teste] dentro do feixe: maior queda de brilho na tela {}", piorQueda);
        terminar(h);
    }

    /**
     * O cone do feixe (raio {@code RAIO_EMISSOR} na saída, {@code RAIO_FEIXE_NO_CHAO} no chão), com a nave a 80 blocos
     * do chão, como no padrão e no /ovni perto. A câmera é dada relativa à origem da nave.
     */
    private static void confereDeteccaoDoFeixe() {
        double fundo = -80.0;
        double olho = fundo + 1.62;
        double topo = FormaOvni.Y_EMISSOR;
        confere(DentroDoFeixe.dentro(new Vec3(0, olho, 0), fundo, false), "a câmera no centro do feixe, no chão, não conta como dentro");
        confere(DentroDoFeixe.dentro(new Vec3(20, olho, 0), fundo, false), "a câmera a 20 blocos do eixo, no chão, não conta como dentro");
        confere(DentroDoFeixe.dentro(new Vec3(0, topo - 1, 0), fundo, false), "a câmera logo abaixo do emissor não conta como dentro");
        confere(DentroDoFeixe.dentro(new Vec3(0, -40, 0), fundo, false), "a câmera no meio da coluna não conta como dentro");
        confere(!DentroDoFeixe.dentro(new Vec3(0, topo + 1, 0), fundo, false), "a câmera acima do emissor (dentro da nave) conta como dentro do feixe");
        confere(!DentroDoFeixe.dentro(new Vec3(0, fundo - 2, 0), fundo, false), "a câmera 2 blocos abaixo do chão do feixe conta como dentro");
        // É um cone: a um raio que cabe no chão, perto do emissor já é fora.
        double largo = FormaOvni.RAIO_EMISSOR + 3;
        confere(DentroDoFeixe.dentro(new Vec3(0, olho, largo), fundo, false), "a " + largo + " blocos do eixo, no chão, devia ser dentro");
        confere(!DentroDoFeixe.dentro(new Vec3(0, topo - 0.6, largo), fundo, false), "a " + largo + " blocos do eixo, perto do emissor, devia ser fora");
        // Histerese de meio bloco na borda, para não piscar.
        double borda = DentroDoFeixe.raioNaAltura(olho, fundo);
        confere(Math.abs(borda - Mth.lerp((topo - olho) / (topo - fundo), FormaOvni.RAIO_EMISSOR, FormaOvni.RAIO_FEIXE_NO_CHAO)) < 1.0E-6,
                "o raio do cone na altura do olho está errado: " + borda);
        confere(!DentroDoFeixe.dentro(new Vec3(borda + 0.3, olho, 0), fundo, false), "fora do feixe, a 0,3 bloco além da borda já conta como dentro");
        confere(DentroDoFeixe.dentro(new Vec3(borda + 0.3, olho, 0), fundo, true), "dentro do feixe, sair 0,3 bloco além da borda já conta como fora (sem histerese)");
        confere(!DentroDoFeixe.dentro(new Vec3(borda + 0.6, olho, 0), fundo, true), "a 0,6 bloco além da borda ainda conta como dentro");
        confere(!DentroDoFeixe.dentro(new Vec3(borda - 0.3, olho, 0), fundo, false), "entrar só 0,3 bloco já conta como dentro (sem histerese)");
        confere(DentroDoFeixe.dentro(new Vec3(borda - 0.6, olho, 0), fundo, false), "a 0,6 bloco para dentro da borda ainda conta como fora");
        // Sem coluna (o chão encostado no emissor), nunca é dentro.
        confere(!DentroDoFeixe.dentro(new Vec3(0, topo - 0.01, 0), topo - 0.05, false), "um feixe sem altura conta como dentro");
    }

    /** Entrada e saída em exatamente 10 ticks (~0,5 s), e as curvas de cada parte do visual e do som. */
    private static void confereTransicaoDoFeixe() {
        float f = 0.0F;
        for (int t = 1; t <= DentroDoFeixe.TRANSICAO_TICKS; t++) {
            f = DentroDoFeixe.transicao(f, true);
            if (t < DentroDoFeixe.TRANSICAO_TICKS) confere(f > 0.0F && f < 1.0F, "a entrada no feixe acabou antes da hora, no tick " + t + ": " + f);
        }
        confere(f == 1.0F, "a entrada no feixe não chegou a 1 em " + DentroDoFeixe.TRANSICAO_TICKS + " ticks: " + f);
        for (int t = 1; t <= DentroDoFeixe.TRANSICAO_TICKS; t++) {
            f = DentroDoFeixe.transicao(f, false);
            if (t < DentroDoFeixe.TRANSICAO_TICKS) confere(f > 0.0F && f < 1.0F, "a saída do feixe acabou antes da hora, no tick " + t + ": " + f);
        }
        confere(f == 0.0F, "a saída do feixe não voltou a 0 em " + DentroDoFeixe.TRANSICAO_TICKS + " ticks: " + f);
        confere(DentroDoFeixe.TRANSICAO_TICKS == 10, "a transição não é mais de ~0,5 s: " + DentroDoFeixe.TRANSICAO_TICKS + " ticks");

        // Fora: núcleo e cascas inteiros, nada de dentro, som normal. Dentro: o contrário.
        confere(DentroDoFeixe.escalaDoNucleo(0) == 1 && DentroDoFeixe.escalaDoNucleo(1) == 0, "o núcleo não vai de inteiro (fora) a sumido (dentro)");
        confere(DentroDoFeixe.alfaDaCasca(0) == 1 && DentroDoFeixe.alfaDaCasca(1) == 0, "as cascas não vão de inteiras (fora) a apagadas (dentro)");
        confere(DentroDoFeixe.brilhoDentro(0) == 0 && DentroDoFeixe.brilhoDentro(1) == 1, "as faces de dentro não vão de 0 (fora) a 1 (dentro)");
        confere(Math.abs(DentroDoFeixe.distanciaDoSom(0) - SonsDaNave.DISTANCIA_DO_OUVIDO) < 1.0E-9, "fora do feixe, o zumbido não fica a 6 blocos do ouvido");
        confere(DentroDoFeixe.distanciaDoSom(1) < 2.0, "dentro do feixe, o zumbido não chega perto do ouvido: " + DentroDoFeixe.distanciaDoSom(1));
        confere(DentroDoFeixe.tomDoSom(0) == 1.0F && DentroDoFeixe.tomDoSom(1) < 0.9F, "o zumbido não fica mais grave dentro do feixe");
        float antes = -1;
        for (int k = 0; k <= 100; k++) {
            float x = k / 100.0F;
            float brilho = DentroDoFeixe.brilhoDentro(x);
            confere(brilho >= antes, "a transição volta para trás em " + x);
            antes = brilho;
            confere(Math.abs(DentroDoFeixe.escalaDoNucleo(x) + brilho - 1) < 1.0E-6, "o núcleo e as faces de dentro não trocam juntos em " + x);
        }
    }

    /**
     * A camada de tela de dentro do feixe (brilho nas bordas e raios verticais) só soma luz: os alfas ficam entre 0 e o
     * teto de cada parte, zeram fora do feixe, e passados pela mistura aditiva das camadas, com a cor que ela usa, não
     * deixam nenhum canal mais escuro. Devolve a maior queda encontrada (tem de ser 0).
     */
    private static float confereTelaDentroDoFeixe() {
        float[] cor = {205 / 255.0F, 228 / 255.0F, 1.0F};
        float piorQueda = 0.0F;
        for (int k = 0; k <= 20; k++) {
            float fator = k / 20.0F;
            for (int d = 0; d <= 40; d++) {
                float distancia = d / 40.0F * DentroDoFeixe.LARGURA_BORDA * 1.5F;
                float borda = DentroDoFeixe.alfaDaBorda(distancia, fator);
                confere(borda >= 0 && borda <= DentroDoFeixe.ALFA_BORDA + 1.0E-6F, "brilho da borda fora do limite: " + borda);
                if (distancia >= DentroDoFeixe.LARGURA_BORDA) confere(borda == 0, "o brilho da borda passa da largura dele: " + borda);
                if (fator == 0) confere(borda == 0, "fora do feixe, a borda ainda brilha: " + borda);
                for (int l = -10; l <= 10; l++) {
                    for (int p = 0; p <= 4; p++) {
                        float raio = DentroDoFeixe.alfaDoRaio(l / 10.0F, d / 40.0F, p / 4.0F, fator);
                        confere(raio >= 0 && raio <= DentroDoFeixe.ALFA_RAIO + 1.0E-6F, "raio vertical fora do limite: " + raio);
                        if (fator == 0 || Math.abs(l) == 10) confere(raio == 0, "o raio vertical brilha onde não devia: " + raio);
                        // Pior caso: canto da tela (duas bordas) com um raio por cima, em cada canal e em cada fundo.
                        float alfa = 2 * borda + raio;
                        confere(alfa <= 1, "a camada de dentro do feixe passa de alfa 1: " + alfa);
                        for (float canal : cor) {
                            for (int t = 0; t <= 10; t++) {
                                float tela = t / 10.0F;
                                piorQueda = Math.max(piorQueda, tela - CamadasTela.misturar(tela, canal, alfa));
                            }
                        }
                    }
                }
            }
        }
        confere(piorQueda <= 1.0E-6F, "a camada de dentro do feixe escurece a tela em " + piorQueda);
        return piorQueda;
    }

    /**
     * Lido com ASM (as classes são de cliente): a camada de tela de dentro do feixe é desenhada depois de a mistura
     * aditiva ligar e antes de ela voltar ao normal, e não troca a mistura; as faces de dentro usam a textura em espiral
     * no tipo das luzes da nave (aditivo, sem gravar profundidade); o renderizador do feixe usa o fator de dentro.
     */
    private static void confereCodigoDoFeixe() {
        var arquivo = net.neoforged.fml.ModList.get().getModFileById(OvniMod.MODID).getFile();
        var fuga = lerClasse(arquivo.findResource("com", "tiago", "ovni", "cliente", "EfeitosFuga.class"));
        int liga = -1;
        int tela = -1;
        int volta = -1;
        int i = 0;
        for (var instrucao : metodo(fuga, "desenhar", null).instructions) {
            if (instrucao instanceof org.objectweb.asm.tree.MethodInsnNode c) {
                if (c.name.equals("blendFunc") && liga < 0) liga = i;
                if (c.name.equals("desenharTela") && c.owner.endsWith("DentroDoFeixeCliente")) tela = i;
                if (c.name.equals("defaultBlendFunc")) volta = i;
            }
            i++;
        }
        confere(tela >= 0, "a EfeitosFuga não desenha mais a camada de dentro do feixe");
        confere(liga >= 0 && liga < tela && tela < volta,
                "a camada de dentro do feixe não fica entre a mistura aditiva e a volta ao normal (" + liga + ", " + tela + ", " + volta + ")");

        var cliente = lerClasse(arquivo.findResource("com", "tiago", "ovni", "cliente", "DentroDoFeixeCliente.class"));
        for (var m : cliente.methods) {
            for (String nome : referencias(m)) {
                confere(!nome.startsWith("blendFunc") && !nome.equals("defaultBlendFunc") && !nome.equals("setShaderColor"),
                        "a DentroDoFeixeCliente." + m.name + " troca a mistura ou a cor da tela (" + nome + ")");
            }
        }

        var feixe = lerClasse(arquivo.findResource("com", "tiago", "ovni", "cliente", "FeixeRenderer.class"));
        var estatico = metodo(feixe, "<clinit>", null);
        boolean espiral = false;
        for (var instrucao : estatico.instructions) {
            if (instrucao instanceof org.objectweb.asm.tree.LdcInsnNode ldc && "textures/entity/ovni_feixe_espiral.png".equals(ldc.cst)) espiral = true;
        }
        confere(espiral, "o FeixeRenderer não usa mais a textura em espiral");
        confere(referencias(estatico).contains("luzes"), "as faces de dentro do feixe não usam o tipo das luzes (aditivo)");
        Set<String> desenhar = referencias(metodo(feixe, "desenhar", null));
        for (String regra : new String[] {"escalaDoNucleo", "alfaDaCasca", "brilhoDentro", "intensidade"}) {
            confere(desenhar.contains(regra), "o FeixeRenderer.desenhar não usa mais a regra " + regra);
        }
        confere(referencias(metodo(feixe, "interior", null)).contains("forcaDaEspiral"),
                "as faces de dentro não usam mais a força por vértice (forte no núcleo, sumindo na borda e na frente do casco)");
        confere(referencias(metodo(cliente, "desenharTela", null)).contains("intensidade"),
                "a camada de tela de dentro do feixe não fica mais fraca sem shader");

        var tipos = lerClasse(arquivo.findResource("com", "tiago", "ovni", "cliente", "TiposNave.class"));
        Set<String> luzes = referencias(metodo(tipos, "luzes", null));
        confere(luzes.contains("ADDITIVE_TRANSPARENCY"), "o tipo das luzes não é mais aditivo: " + luzes);
        confere(luzes.contains("COLOR_WRITE") && !luzes.contains("COLOR_DEPTH_WRITE"), "o tipo das luzes grava profundidade: " + luzes);
    }

    /**
     * A textura em espiral existe, é pré-multiplicada (nenhum canal passa do alfa, para o aditivo somar só a luz
     * certa) e emenda nos dois sentidos; o núcleo continua todo opaco (o Bliss mostra lixo com alfa parcial) e as
     * cascas não passam do alfa 0,42.
     */
    private static void confereTexturasDoFeixe() {
        var arquivo = net.neoforged.fml.ModList.get().getModFileById(OvniMod.MODID).getFile();
        java.awt.image.BufferedImage espiral = lerImagem(arquivo.findResource("assets", "ovni", "textures", "entity", "ovni_feixe_espiral.png"));
        int w = espiral.getWidth();
        int a = espiral.getHeight();
        int maiorAlfa = 0;
        int maiorSalto = 0;
        for (int y = 0; y < a; y++) {
            for (int x = 0; x < w; x++) {
                int p = espiral.getRGB(x, y);
                int alfa = p >>> 24;
                maiorAlfa = Math.max(maiorAlfa, alfa);
                int canal = Math.max(p >> 16 & 0xFF, Math.max(p >> 8 & 0xFF, p & 0xFF));
                confere(canal <= alfa + 1, "a textura em espiral não é pré-multiplicada em " + x + ", " + y);
                if (x + 1 < w) maiorSalto = Math.max(maiorSalto, Math.abs(alfa - (espiral.getRGB(x + 1, y) >>> 24)));
                if (y + 1 < a) maiorSalto = Math.max(maiorSalto, Math.abs(alfa - (espiral.getRGB(x, y + 1) >>> 24)));
            }
        }
        confere(maiorAlfa > 200, "a textura em espiral ficou apagada: alfa máximo " + maiorAlfa);
        for (int y = 0; y < a; y++) {
            int salto = Math.abs((espiral.getRGB(0, y) >>> 24) - (espiral.getRGB(w - 1, y) >>> 24));
            confere(salto <= maiorSalto, "a textura em espiral não emenda na volta, na linha " + y + " (" + salto + " > " + maiorSalto + ")");
        }
        for (int x = 0; x < w; x++) {
            int salto = Math.abs((espiral.getRGB(x, 0) >>> 24) - (espiral.getRGB(x, a - 1) >>> 24));
            confere(salto <= maiorSalto, "a textura em espiral não emenda em cima e embaixo, na coluna " + x + " (" + salto + " > " + maiorSalto + ")");
        }

        java.awt.image.BufferedImage nucleo = lerImagem(arquivo.findResource("assets", "ovni", "textures", "entity", "ovni_feixe_nucleo.png"));
        for (int y = 0; y < nucleo.getHeight(); y++) {
            for (int x = 0; x < nucleo.getWidth(); x++) {
                confere(nucleo.getRGB(x, y) >>> 24 == 255, "o núcleo do feixe tem um pixel translúcido em " + x + ", " + y);
            }
        }
        java.awt.image.BufferedImage casca = lerImagem(arquivo.findResource("assets", "ovni", "textures", "entity", "ovni_feixe.png"));
        for (int y = 0; y < casca.getHeight(); y++) {
            for (int x = 0; x < casca.getWidth(); x++) {
                confere((casca.getRGB(x, y) >>> 24) <= 108, "a casca do feixe passou do alfa 0,42 em " + x + ", " + y);
            }
        }
    }

    /**
     * A espiral de dentro: forte no núcleo e sumindo até a borda do feixe; apagada onde o casco fica atrás (para ele
     * aparecer), inteira na frente da abertura e do céu, e nada rente à câmera. Sem shader, a parte de dentro sai 40% mais
     * fraca; com shader, igual. Câmera e pontos relativos à origem da nave, com a nave a 80 blocos do chão.
     */
    private static void confereEspiralEIntensidade() {
        confere(DentroDoFeixe.intensidade(true) == 1.0F, "com shader, a parte de dentro devia ficar como está");
        confere(Math.abs(DentroDoFeixe.intensidade(false) - 0.6F) < 1.0E-6F, "sem shader, a parte de dentro devia sair ~40% mais fraca: " + DentroDoFeixe.intensidade(false));

        confere(DentroDoFeixe.forcaRadial(0.0F) == 1.0F && DentroDoFeixe.forcaRadial(DentroDoFeixe.ESPIRAL_INTEIRA_ATE) == 1.0F,
                "a espiral devia ser inteira no núcleo");
        confere(DentroDoFeixe.forcaRadial(1.0F) == 0.0F, "a espiral devia sumir na borda do feixe: " + DentroDoFeixe.forcaRadial(1.0F));
        float antes = 1.0F;
        for (int i = 0; i <= 20; i++) {
            float f = DentroDoFeixe.forcaRadial(i / 20.0F);
            confere(f <= antes + 1.0E-6F, "a espiral fica mais forte indo para a borda, em " + i / 20.0F);
            antes = f;
        }
        confere(DentroDoFeixe.forcaRadial(0.75F) < 0.3F, "a camada perto da borda (0,75) ainda é forte: " + DentroDoFeixe.forcaRadial(0.75F));

        double cy = -80.0 + 1.62;
        // Olhando pela abertura (o núcleo): nada do casco atrás.
        confere(DentroDoFeixe.cascoAtras(0, cy, 0, 2, -40, 0) == 0.0F, "a espiral na frente da abertura conta como na frente do casco");
        confere(DentroDoFeixe.forcaDaEspiral(0, cy, 0, 2, -40, 0, 0.22F) > 0.95F, "a espiral do núcleo na frente da abertura não está inteira");
        // A parede subindo na direção do casco: apagada.
        confere(DentroDoFeixe.cascoAtras(0, cy, 0, 20, -60, 0) > 0.99F, "a parede do feixe na frente do casco não conta como na frente do casco");
        confere(DentroDoFeixe.forcaDaEspiral(0, cy, 0, 20, -60, 0, 0.22F) < 0.01F, "a espiral na frente do casco não apaga");
        // De lado, para baixo e para o céu além da borda: nada atrás.
        confere(DentroDoFeixe.cascoAtras(0, cy, 0, 20, cy, 0) == 0.0F, "olhando para o lado, o casco conta como atrás");
        confere(DentroDoFeixe.cascoAtras(0, cy, 0, 20, cy - 1, 0) == 0.0F, "olhando para baixo, o casco conta como atrás");
        confere(DentroDoFeixe.cascoAtras(0, cy, 0, 20, cy + 2, 0) == 0.0F, "olhando para o céu além da borda, o casco conta como atrás");
        // Rente à câmera: some.
        confere(DentroDoFeixe.forcaDaEspiral(0, cy, 0, 1, cy, 0, 0.22F) == 0.0F, "a espiral rente à câmera não some");
        confere(Math.abs(DentroDoFeixe.forcaDaEspiral(0, cy, 0, 10, cy, 0, DentroDoFeixe.ESPIRAL_INTEIRA_ATE) - 1.0F) < 1.0E-6F, "a espiral do núcleo, de lado, não está inteira");
        // O pior caso que a espiral pode somar: núcleo inteiro e as outras camadas, nunca passa de ~1.
        float soma = DentroDoFeixe.forcaRadial(0.22F) + DentroDoFeixe.forcaRadial(0.45F) + DentroDoFeixe.forcaRadial(0.75F);
        confere(soma < 2.2F, "as camadas da espiral somam forte demais: " + soma);
    }

    // =====================================================================
    // 22. Feixe: dura o do config (10 s), a luz entra e sai suave e ele fica ligado no máximo ~1/3 do tempo
    // =====================================================================

    @GameTest(template = PALCO, skyAccess = true, batch = "ovni_22_duracao_do_feixe", timeoutTicks = 3000)
    public static void feixeDuraOConfigEALuzEntraESaiSuave(GameTestHelper h) {
        MinecraftServer server = preparar(h, MEIA_NOITE);
        ServerLevel level = h.getLevel();
        confereRegrasDoFeixe();
        confereGraoDoFeixe();
        ServerPlayer jogador = jogadorNoServidor(h, 8, 0, 8);
        forcarChunks(level, jogador.blockPosition(), 10);
        List<OvniEntity> nave = new ArrayList<>();
        int duracao = RegrasFeixe.duracaoTicks(false);
        int[] ligado = {0};
        // O nível da luz no chão a cada tick com o feixe ligado.
        List<Integer> niveis = new ArrayList<>();

        h.startSequence()
                .thenWaitUntil(() -> chunksProntos(level))
                .thenExecute(() -> confereMundoLimpo(server, "chunks prontos"))
                .thenExecute(() -> {
                    OvniEntity ovni = EventosOvni.invocar(jogador);
                    confere(ovni != null, "não deu para invocar o OVNI: " + descreverOvniAtivo(server));
                    nave.add(ovni);
                })
                .thenWaitUntil(() -> confere(!primeira(nave).chegando() && primeira(nave).ativa(), "o OVNI ainda está descendo"))
                .thenExecute(() -> {
                    // Olhando para o chão: ela não foge por ser encarada.
                    jogador.setXRot(90.0F);
                    OvniEntity ovni = primeira(nave);
                    confere(ovni.soltarFeixe(), "o OVNI não soltou o feixe");
                    niveis.add(nivelDaLuzDoFeixe(level, ovni));
                })
                .thenWaitUntil(() -> {
                    OvniEntity ovni = primeira(nave);
                    confere(ovni.ativa(), "o OVNI foi embora com o feixe ligado");
                    if (ovni.soltandoFeixe()) {
                        ligado[0]++;
                        niveis.add(nivelDaLuzDoFeixe(level, ovni));
                    }
                    confere(!ovni.soltandoFeixe(), "o feixe ainda está ligado");
                })
                .thenExecute(() -> {
                    OvniEntity ovni = primeira(nave);
                    boolean levou = ovni.abducao().levados() > 0;
                    OvniMod.LOGGER.info("[OVNI teste] feixe: ligado {} ticks (config {}), luz {}", ligado[0], duracao, niveis);
                    confere(ligado[0] >= duracao - 3 && (levou || ligado[0] <= duracao + 3),
                            "o feixe devia durar " + duracao + " ticks (" + OvniConfig.DURACAO_FEIXE.get() + " s), durou " + ligado[0]);
                    int maior = niveis.stream().mapToInt(Integer::intValue).max().orElse(0);
                    confere(maior == RegrasFeixe.NIVEL_LUZ, "a luz do feixe não chegou a " + RegrasFeixe.NIVEL_LUZ + ": " + niveis);
                    confere(niveis.get(0) > 0 && niveis.get(0) < 6, "a luz não começou fraca (entrada suave): " + niveis.get(0));
                    // Sobe na entrada sem pular direto para o máximo.
                    int degraus = 0;
                    for (int i = 1; i < niveis.size() && niveis.get(i - 1) < RegrasFeixe.NIVEL_LUZ; i++) {
                        confere(niveis.get(i) >= niveis.get(i - 1), "a luz caiu na entrada do feixe: " + niveis);
                        if (niveis.get(i) > niveis.get(i - 1)) degraus++;
                    }
                    confere(degraus >= 3, "a luz não subiu em degraus na entrada: " + niveis);
                    // Desce na saída: o último nível antes de desligar é fraco.
                    int ultimo = niveis.get(niveis.size() - 1);
                    confere(ultimo > 0 && ultimo < 6, "a luz não ficou fraca na saída do feixe: " + niveis);
                    confere(nivelDaLuzDoFeixe(level, ovni) == 0, "a luz do feixe ficou no chão depois de desligar");
                })
                .thenExecute(() -> limpar(h))
                .thenSucceed();
    }

    /** O maior nível dos blocos de luz do feixe perto do centro dele no chão (0 sem nenhum). */
    private static int nivelDaLuzDoFeixe(ServerLevel level, OvniEntity ovni) {
        int maior = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int x = ovni.getBlockX() + dx;
                int z = ovni.getBlockZ() + dz;
                BlockState estado = level.getBlockState(new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z));
                if (estado.is(Blocks.LIGHT)) maior = Math.max(maior, estado.getValue(net.minecraft.world.level.block.LightBlock.LEVEL));
            }
        }
        return maior;
    }

    /**
     * As regras de tempo, sem mundo: 10 s por padrão e 15 s no /ovni perto; o intervalo deixa o feixe ligado no máximo
     * ~1/3 do tempo, em qualquer duração do config; a entrada e a saída levam ~1 s, e a luz vai de fraca a 15 e volta.
     */
    private static void confereRegrasDoFeixe() {
        confere(OvniConfig.DURACAO_FEIXE.getDefault() == 10, "o feixe devia durar 10 s por padrão: " + OvniConfig.DURACAO_FEIXE.getDefault());
        confere(RegrasFeixe.duracaoTicks(false) == OvniConfig.DURACAO_FEIXE.get() * 20, "a duração do feixe não é a do config");
        confere(RegrasFeixe.duracaoTicks(true) == 300, "no /ovni perto o feixe devia durar 15 s: " + RegrasFeixe.duracaoTicks(true));
        for (int segundos = 3; segundos <= 30; segundos++) {
            int d = segundos * 20;
            double fracao = d / (double) (d + RegrasFeixe.intervaloMinimo(d));
            confere(fracao <= 1.0 / 3.0 + 1.0E-9, "com " + segundos + " s, o feixe fica ligado " + Math.round(fracao * 100) + "% do tempo");
            confere(RegrasFeixe.intervaloMinimo(d) >= 300, "o intervalo entre feixes ficou curto demais com " + segundos + " s");
        }
        RandomSource sorteio = RandomSource.create(42L);
        for (int i = 0; i < 200; i++) {
            int intervalo = RegrasFeixe.intervalo(200, sorteio);
            confere(intervalo >= RegrasFeixe.intervaloMinimo(200) && intervalo < RegrasFeixe.intervaloMinimo(200) + RegrasFeixe.intervaloExtra(200),
                    "intervalo sorteado fora da faixa: " + intervalo);
        }
        float f = 0.0F;
        for (int t = 1; t <= RegrasFeixe.TRANSICAO_TICKS; t++) {
            f = RegrasFeixe.transicao(f, true);
            if (t < RegrasFeixe.TRANSICAO_TICKS) confere(f > 0.0F && f < 1.0F, "a entrada do feixe acabou antes da hora, no tick " + t);
        }
        confere(f == 1.0F && RegrasFeixe.TRANSICAO_TICKS == 20, "a entrada do feixe não leva ~1 s");
        for (int t = 1; t <= RegrasFeixe.TRANSICAO_TICKS; t++) f = RegrasFeixe.transicao(f, false);
        confere(f == 0.0F, "a saída do feixe não leva ~1 s");
        confere(RegrasFeixe.forca(0, 200) == 0.0F && RegrasFeixe.forca(100, 100) == 1.0F && RegrasFeixe.forca(180, 0) == 0.0F,
                "a força do feixe no servidor não vai de 0 a 1 e volta");
        for (int t = 1; t <= RegrasFeixe.TRANSICAO_TICKS; t++) {
            confere(RegrasFeixe.forca(t, 200) >= RegrasFeixe.forca(t - 1, 200), "a força cai na entrada, no tick " + t);
        }
        confere(RegrasFeixe.nivelDaLuz(0.0F) == 1 && RegrasFeixe.nivelDaLuz(1.0F) == 15, "a luz do feixe não vai de 1 a 15");
    }

    /**
     * O grão de luz (partícula ovni:grao_feixe): a textura é pequena, branca e redonda, com a borda sumindo (sem cantos
     * acesos); o cliente não usa mais o pó do vanilla (quadrado, cinza ao envelhecer) e, em volta da câmera, só o grão.
     */
    private static void confereGraoDoFeixe() {
        var arquivo = net.neoforged.fml.ModList.get().getModFileById(OvniMod.MODID).getFile();
        confere(Files.exists(arquivo.findResource("assets", "ovni", "particles", "grao_feixe.json")), "falta assets/ovni/particles/grao_feixe.json");
        java.awt.image.BufferedImage grao = lerImagem(arquivo.findResource("assets", "ovni", "textures", "particle", "grao_feixe.png"));
        confere(grao.getWidth() <= 16 && grao.getHeight() <= 16, "a textura do grão é grande demais: " + grao.getWidth() + "x" + grao.getHeight());
        int lado = grao.getWidth();
        int meio = grao.getRGB(lado / 2, lado / 2);
        confere((meio >>> 24) > 200, "o grão não é aceso no meio");
        for (int[] canto : new int[][] {{0, 0}, {lado - 1, 0}, {0, lado - 1}, {lado - 1, lado - 1}, {0, lado / 2}, {lado / 2, 0}}) {
            confere((grao.getRGB(canto[0], canto[1]) >>> 24) == 0, "o grão não é redondo: borda acesa em " + canto[0] + ", " + canto[1]);
        }
        for (int y = 0; y < lado; y++) {
            for (int x = 0; x < lado; x++) {
                int p = grao.getRGB(x, y);
                if ((p >>> 24) > 0) confere((p & 0xFFFFFF) == 0xFFFFFF, "o grão tem cor (devia ser branco, tingido no código) em " + x + ", " + y);
            }
        }
        try {
            Path classe = arquivo.findResource("com", "tiago", "ovni", "cliente", "DentroDoFeixeCliente.class");
            String bytes = new String(Files.readAllBytes(classe), java.nio.charset.StandardCharsets.ISO_8859_1);
            confere(!bytes.contains("DustParticleOptions"), "o cliente do feixe ainda usa o pó do vanilla (borrões cinza)");
            var cliente = lerClasse(classe);
            Set<String> emVolta = referencias(metodo(cliente, "graosEmVolta", null));
            confere(emVolta.contains("GRAO_FEIXE") && !emVolta.contains("END_ROD"), "em volta da câmera devia sair só o grão pequeno: " + emVolta);
        } catch (java.io.IOException e) {
            throw new GameTestAssertException("não deu para ler a classe do cliente do feixe: " + e);
        }
    }

    private static java.awt.image.BufferedImage lerImagem(Path caminho) {
        try (InputStream in = Files.newInputStream(caminho)) {
            java.awt.image.BufferedImage imagem = javax.imageio.ImageIO.read(in);
            if (imagem == null) throw new GameTestAssertException("não deu para ler a imagem " + caminho);
            return imagem;
        } catch (IOException e) {
            throw new GameTestAssertException("não deu para ler " + caminho + ": " + e);
        }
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
        SonsDaNave.ouvinteDeTeste = null;
        for (Mob m : ANIMAIS) {
            if (m.getVehicle() != null) m.stopRiding();
            if (!m.isRemoved()) m.discard();
        }
        ANIMAIS.clear();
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

    /** Um animal parado (sem IA) a {@code dist} blocos do centro, no chão, na direção {@code indice} (de 8). */
    private static <T extends Mob> T animal(ServerLevel level, EntityType<T> tipo, double cx, double cz, int indice, double dist) {
        T m = tipo.create(level);
        if (m == null) throw new GameTestAssertException("não deu para criar " + tipo);
        double ang = indice * Math.PI / 4.0 + dist * 0.3;
        double x = cx + Math.cos(ang) * dist;
        double z = cz + Math.sin(ang) * dist;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
        m.moveTo(x, y, z, 0.0F, 0.0F);
        m.setNoAi(true);
        level.addFreshEntity(m);
        ANIMAIS.add(m);
        return m;
    }

    private static double alturaDoChao(ServerLevel level, Entity e) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, e.getBlockX(), e.getBlockZ());
    }

    /** Chão de grama (com terra embaixo) em todo o palco, em y = -1. */
    private static void chaoDeGrama(GameTestHelper h) {
        for (int x = 0; x <= 15; x++) {
            for (int z = 0; z <= 15; z++) {
                h.setBlock(new BlockPos(x, -2, z), Blocks.DIRT.defaultBlockState());
                h.setBlock(new BlockPos(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
    }

    private static void plantaAlta(GameTestHelper h, BlockPos pos, Block planta) {
        h.setBlock(pos, planta.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(pos.above(), planta.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static void confereBloco(GameTestHelper h, int x, int y, int z, Block esperado, String mensagem) {
        BlockState s = h.getBlockState(new BlockPos(x, y, z));
        confere(s.is(esperado), mensagem + " (em " + x + "," + y + "," + z + " há " + s + ")");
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

    /** Força os chunks em volta (a nave fica a ~110 blocos e só age em chunk ativo). */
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
        if (jogador != null) pilha = pilha.withEntity(jogador).withPosition(jogador.position()).withLevel(jogador.serverLevel());
        server.getCommands().performPrefixedCommand(pilha, linha);
        return saida.toString();
    }

    private static void confere(boolean condicao, String mensagem) {
        if (!condicao) throw new GameTestAssertException(mensagem);
    }
}
