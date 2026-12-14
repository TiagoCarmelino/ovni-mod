package com.tiago.ovni;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/**
 * Configurações do mod. Ficam em config/ovni-common.toml (comportamento) e
 * config/ovni-client.toml (efeitos visuais) e também podem ser
 * mudadas pelo menu Mods > OVNI > Config dentro do jogo.
 */
public final class OvniConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    // ---------------- Eventos ----------------
    static { B.comment("Quando e com que frequência o OVNI aparece. Um sorteio por noite para o servidor inteiro,",
            "no começo da noite; se cair, ele aparece num momento aleatório daquela noite. Só no Overworld.").push("eventos"); }

    public static final ModConfigSpec.BooleanValue ATIVO = B
            .comment("Se o OVNI pode aparecer sozinho (o comando /ovni funciona sempre)")
            .define("eventosAtivos", true);

    public static final ModConfigSpec.DoubleValue CHANCE_NOITE = B
            .comment("Chance (%) de o OVNI aparecer numa noite (um sorteio por noite para o servidor inteiro)")
            .defineInRange("chancePorNoite", 5.0, 0.0, 100.0);

    public static final ModConfigSpec.DoubleValue MULTIPLICADOR_LUA_NOVA = B
            .comment("Na lua nova, a chance da noite é multiplicada por isto (2 = dobra)")
            .defineInRange("multiplicadorLuaNova", 2.0, 0.0, 20.0);

    public static final ModConfigSpec.IntValue DIA_MINIMO = B
            .comment("Primeiro dia do mundo em que ele pode aparecer sozinho (dia 1 é o primeiro dia)")
            .defineInRange("diaMinimo", 3, 1, 1000);

    public static final ModConfigSpec.IntValue DIAS_DE_ESPERA = B
            .comment("Depois de uma aparição, quantos dias seguidos ficam sem nenhuma (salvo no mundo)")
            .defineInRange("diasDeEspera", 5, 0, 1000);

    public static final ModConfigSpec.IntValue PROFUNDIDADE_SUPERFICIE = B
            .comment("Um jogador conta como \"na superfície\" se estiver no máximo estes blocos abaixo do terreno",
                    "naquele ponto (sem contar folhas). Dentro de casa ou debaixo de árvore conta; caverna e mina não.")
            .defineInRange("profundidadeMaximaSuperficie", 10, 0, 64);

    public static final ModConfigSpec.BooleanValue MENSAGENS = B
            .comment("Mostra a mensagem 'Você sente que está sendo observado...' quando ele aparece")
            .define("mostrarMensagem", true);

    static { B.pop(); }

    // ---------------- OVNI ----------------
    static { B.comment("Comportamento do OVNI").push("ovni"); }

    public static final ModConfigSpec.IntValue DURACAO = B
            .comment("Tempo máximo (segundos) que o OVNI fica observando antes de ir embora")
            .defineInRange("duracaoSegundos", 90, 10, 1200);

    public static final ModConfigSpec.IntValue DISTANCIA = B
            .comment("Distância horizontal (blocos) de onde ele observa o jogador. A nave tem 200 blocos de diâmetro;",
                    "com 110 a borda mais próxima fica a ~10 blocos de passar por cima do jogador. Se o jogador entrar",
                    "embaixo do disco (mais perto que o raio, 100 blocos), ela foge. Nunca passa da distância de visão",
                    "do servidor (menos um chunk): com 10 chunks, até 144 blocos.")
            .defineInRange("distanciaObservacao", 110, 24, 250);

    public static final ModConfigSpec.IntValue ALTURA = B
            .comment("Altura (blocos) acima do jogador onde ele fica (também a altura do /ovni perto)")
            .defineInRange("alturaObservacao", 80, 8, 160);

    public static final ModConfigSpec.BooleanValue DESCER_DAS_NUVENS = B
            .comment("Quando aparece, ele desce devagar das nuvens (~5 s) com um som grave e longo, em vez de já estar lá")
            .define("descerDasNuvens", true);

    public static final ModConfigSpec.BooleanValue CHEGAR_PERTO = B
            .comment("Com o tempo, ele vai chegando mais perto do jogador, devagar, enquanto não é encarado")
            .define("chegarMaisPerto", true);

    public static final ModConfigSpec.IntValue SEGUNDOS_ATE_FUGIR = B
            .comment("Quantos segundos olhando direto para o OVNI até ele fugir")
            .defineInRange("segundosAteFugir", 3, 1, 60);

    public static final ModConfigSpec.IntValue SEGUNDOS_FORA_DA_SUPERFICIE = B
            .comment("Se o jogador observado sair da superfície (entrar numa caverna), o OVNI espera estes segundos.",
                    "Se ele não voltar, a nave vai embora.")
            .defineInRange("segundosForaDaSuperficie", 30, 1, 600);

    public static final ModConfigSpec.BooleanValue LUZ_FEIXE = B
            .comment("O feixe ilumina o chão e a coluna com blocos de luz invisíveis e temporários")
            .define("luzDoFeixe", true);

    static { B.pop(); }

    // ---------------- Sombras ----------------
    static { B.comment("O que acontece com as sombras enquanto o OVNI observa").push("sombras"); }

    public static final ModConfigSpec.BooleanValue ESCURIDAO = B
            .comment("Pulsos do efeito Escuridão no jogador. Nunca com a nave perto (centro a menos de 130 blocos",
                    "na horizontal, ou no /ovni perto): com o padrão de 110 blocos, só acontece se ele se afastar.")
            .define("escuridao", true);

    public static final ModConfigSpec.BooleanValue APAGAR_LUZES = B
            .comment("Tochas e lanternas perto do jogador se apagam (ficam no lugar, só que apagadas)")
            .define("apagarLuzes", true);

    public static final ModConfigSpec.BooleanValue LUZES_VOLTAM = B
            .comment("Se as tochas e lanternas apagadas reacendem sozinhas depois de alguns segundos.",
                    "Se for false, ficam apagadas até você reacender com isqueiro ou com uma tocha na mão (botão direito).")
            .define("luzesVoltamSozinhas", false);

    public static final ModConfigSpec.BooleanValue SOMBRAS = B
            .comment("Figuras de sombra aparecem no escuro e observam o jogador")
            .define("figurasDeSombra", true);

    public static final ModConfigSpec.IntValue MAX_SOMBRAS = B
            .comment("Máximo de figuras de sombra ao mesmo tempo para cada jogador")
            .defineInRange("maximoSombras", 2, 0, 8);

    public static final ModConfigSpec.IntValue LUZ_MAXIMA = B
            .comment("Nível de luz máximo de um lugar para uma sombra aparecer nele (0 a 15)")
            .defineInRange("luzMaximaSombra", 7, 0, 15);

    public static final ModConfigSpec.IntValue MAX_SOMBRAS_TOTAL = B
            .comment("Máximo de figuras de sombra ao mesmo tempo para o grupo inteiro (o observado e quem estiver",
                    "a até 64 blocos dele). As sombras revezam entre os jogadores do grupo.")
            .defineInRange("maximoSombrasTotal", 3, 0, 16);

    public static final ModConfigSpec.BooleanValue SUSTO = B
            .comment("Se uma sombra chegar perto demais sem você perceber, ela dá um susto (grito + cegueira rápida)")
            .define("sustoDaSombra", true);

    static { B.pop(); }

    // ---------------- Rastros: as "provas" de que o OVNI passou ----------------
    static { B.comment("Provas de que o OVNI passou: animais abduzidos pelo feixe e marcas no chão.").push("rastros"); }

    public static final ModConfigSpec.BooleanValue ABDUCAO = B
            .comment("Animais de fazenda dentro do feixe flutuam, sobem pela luz e somem na nave.",
                    "Nunca leva animais com nome, domesticados ou com dono, presos na corda, montados ou com sela.")
            .define("abducao", true);

    public static final ModConfigSpec.IntValue ABDUCAO_MAXIMO = B
            .comment("Máximo de animais levados em cada feixe")
            .defineInRange("abducaoMaximoPorFeixe", 3, 0, 10);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> ABDUCAO_ANIMAIS = B
            .comment("Lista branca de animais que podem ser levados. Só valem animais do Minecraft vanilla",
                    "(\"cow\" ou \"minecraft:cow\"); nomes de outros mods são ignorados, mesmo se estiverem aqui.")
            .defineListAllowEmpty("abducaoAnimais", List.of("cow", "sheep", "pig", "chicken", "horse"),
                    () -> "cow", o -> o instanceof String s && !s.isBlank());

    public static final ModConfigSpec.BooleanValue MARCAS = B
            .comment("Quando a nave vai embora, fica uma marca queimada no chão onde o feixe bateu.",
                    "Só mexe em grama, terra, flores e plantações, e nunca perto (8 blocos) de baús e camas.")
            .define("marcasNoChao", true);

    public static final ModConfigSpec.DoubleValue CHANCE_DESENHO = B
            .comment("Chance (%) de a marca ter um desenho geométrico (anéis e linhas, estilo crop circle)")
            .defineInRange("chanceDesenho", 30.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue RAIO_MARCA = B
            .comment("Raio da marca no chão, em blocos (12 = um círculo de ~25 blocos de diâmetro; o feixe da nave cobre ~49 no chão)")
            .defineInRange("raioDaMarca", 12, 3, 30);

    static { B.pop(); }

    public static final ModConfigSpec SPEC = B.build();

    // ================= Cliente (config/ovni-client.toml) =================
    // Efeitos que só mudam o que VOCÊ vê; cada jogador escolhe os seus.
    private static final ModConfigSpec.Builder C = new ModConfigSpec.Builder();

    static { C.comment("Efeitos visuais enquanto o OVNI observa (só no seu cliente)").push("efeitosVisuais"); }

    public static final ModConfigSpec.BooleanValue NEBLINA = C
            .comment("A neblina fica mais fechada e arroxeada quando o OVNI está te observando")
            .define("neblina", true);

    public static final ModConfigSpec.BooleanValue VINHETA = C
            .comment("Bordas da tela escurecem quando o OVNI está te observando")
            .define("vinheta", true);

    public static final ModConfigSpec.BooleanValue PULSO_SOMBRA = C
            .comment("A tela pulsa (no ritmo do coração) e treme de leve quando uma sombra está perto")
            .define("pulsoDaSombra", true);

    public static final ModConfigSpec.BooleanValue TREMOR_CAMERA = C
            .comment("A câmera treme um pouquinho quando uma sombra está perto")
            .define("tremorDaCamera", true);

    public static final ModConfigSpec.BooleanValue TREMOR_CHEGADA = C
            .comment("A câmera treme de leve enquanto a nave desce das nuvens")
            .define("tremorNaChegada", true);

    public static final ModConfigSpec.BooleanValue ESCURO_EMBAIXO = C
            .comment("Céu e neblina ficam mais escuros quanto mais perto (embaixo) da nave você está")
            .define("escuroEmbaixo", true);

    public static final ModConfigSpec.DoubleValue FORCA_GRUPO = C
            .comment("Força da neblina e da vinheta para quem NÃO é o observado mas está a até 64 blocos dele",
                    "(1 = igual à do observado, 0 = nada)")
            .defineInRange("efeitosParaOGrupo", 0.4, 0.0, 1.0);

    public static final ModConfigSpec.EnumValue<ModoFeixe> FEIXE_COMPATIVEL = C
            .comment("Feixe preparado para shaders (Iris): núcleo mais largo e brilho externo mais discreto,",
                    "para a neblina e as nuvens volumétricas não picotarem a coluna.",
                    "AUTOMATICO liga só quando um shader pack do Iris está ativo.")
            .defineEnum("feixeCompativelComShaders", ModoFeixe.AUTOMATICO);

    static { C.pop(); }

    // Para descobrir qual efeito causa um problema visual: desligue um de cada vez.
    // O arquivo é relido com o jogo aberto, então dá para testar sem reiniciar.
    static { C.comment("Depuração: liga e desliga cada efeito separado, para achar a causa de um problema visual.",
            "Também valem as opções de cima (neblina, vinheta, escuroEmbaixo) e, em ovni-common.toml,",
            "escuridao, apagarLuzes e luzDoFeixe.").push("depuracao"); }

    public static final ModConfigSpec.BooleanValue SOMBRA_COM_SHADER = C
            .comment("A nave entra no mapa de sombras do shader (Iris). Desligado por padrão: o Bliss distorce o mapa",
                    "de sombras por vértice, e as faces grandes da nave (até 23 blocos) viravam uma sombra torta e",
                    "translúcida na neblina volumétrica, longe da nave. Sem shader esta opção não faz nada.")
            .define("sombraDaNaveComShader", false);

    public static final ModConfigSpec.BooleanValue LUZES_DA_NAVE = C
            .comment("Luzes no casco da nave (propulsores, núcleo e luzinhas âmbar)")
            .define("luzesDaNave", true);

    public static final ModConfigSpec.BooleanValue LUZES_NA_TELA = C
            .comment("Com shader, os propulsores e o núcleo também são desenhados como pontinhos na tela")
            .define("luzesNaTela", true);

    public static final ModConfigSpec.BooleanValue CAMADAS_DE_TELA = C
            .comment("Todas as camadas de tela do mod de uma vez: vinheta roxa, escuro embaixo da nave, pulso das sombras,",
                    "halos da carga, rastro, brilhinho da ida embora e luzes na tela. Desligue para conferir se algo",
                    "desenhado por cima do jogo vem do mod (a neblina, a câmera e a nave em si continuam).")
            .define("camadasDeTela", true);

    public static final ModConfigSpec.BooleanValue ESCONDER_VINHETA_VANILLA = C
            .comment("Com uma nave a até 256 blocos, a vinheta do próprio Minecraft some aos poucos. Ela só existe com",
                    "gráficos Fancy, fica mais forte no escuro (de noite deixa os cantos ~84% mais escuros) e é uma",
                    "textura de 256x256 esticada: na tela vira um oval limpo no meio, com a borda em degraus.",
                    "Desligue para ver a vinheta do vanilla como ela é.")
            .define("esconderVinhetaDoVanilla", true);

    public static final ModConfigSpec.BooleanValue NEBLINA_DISTANCIA = C
            .comment("A neblina do jogo fecha enquanto o OVNI observa (o Bliss ignora a neblina do jogo)")
            .define("neblinaDistancia", true);

    public static final ModConfigSpec.BooleanValue NEBLINA_COR = C
            .comment("A neblina do jogo fica roxo-escura enquanto o OVNI observa (o Bliss ignora a cor da neblina do jogo)")
            .define("neblinaCor", true);

    public static final ModConfigSpec.BooleanValue LOG = C
            .comment("A cada 5 segundos, com um OVNI por perto, escreve no log (logs/latest.log, linhas com [OVNI depuração])",
                    "o que está ligado: shader, efeitos do jogador, luz no chão, blocos de luz por perto, neblina e opções.")
            .define("logDepuracao", false);

    static { C.pop(); }

    public enum ModoFeixe { AUTOMATICO, LIGADO, DESLIGADO }

    public static final ModConfigSpec CLIENT_SPEC = C.build();

    private OvniConfig() {}
}
