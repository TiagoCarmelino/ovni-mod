package com.tiago.ovni;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configurações do mod. Ficam em config/ovni-common.toml (comportamento) e
 * config/ovni-client.toml (efeitos visuais) e também podem ser
 * mudadas pelo menu Mods > OVNI > Config dentro do jogo.
 */
public final class OvniConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    // ---------------- Eventos ----------------
    static { B.comment("Quando e com que frequência o OVNI aparece").push("eventos"); }

    public static final ModConfigSpec.BooleanValue ATIVO = B
            .comment("Se o OVNI pode aparecer sozinho (o comando /ovni funciona sempre)")
            .define("eventosAtivos", true);

    public static final ModConfigSpec.BooleanValue APENAS_NOITE = B
            .comment("Se o OVNI só aparece à noite (ou com o céu escuro de chuva)")
            .define("apenasANoite", true);

    public static final ModConfigSpec.DoubleValue CHANCE = B
            .comment("Chance (%) de o OVNI aparecer, testada uma vez por minuto para cada jogador")
            .defineInRange("chancePorMinuto", 6.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue INTERVALO_MIN = B
            .comment("Tempo mínimo (minutos) entre duas aparições para o mesmo jogador")
            .defineInRange("intervaloMinimoMinutos", 15, 0, 1440);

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
            .comment("Distância horizontal (blocos) de onde ele observa o jogador")
            .defineInRange("distanciaObservacao", 70, 24, 120);

    public static final ModConfigSpec.IntValue ALTURA = B
            .comment("Altura (blocos) acima do jogador onde ele fica")
            .defineInRange("alturaObservacao", 50, 8, 80);

    public static final ModConfigSpec.BooleanValue DESCER_DAS_NUVENS = B
            .comment("Quando aparece, ele desce devagar das nuvens (~5 s) com um som grave e longo, em vez de já estar lá")
            .define("descerDasNuvens", true);

    public static final ModConfigSpec.BooleanValue CHEGAR_PERTO = B
            .comment("Com o tempo, ele vai chegando mais perto do jogador, devagar, enquanto não é encarado")
            .define("chegarMaisPerto", true);

    public static final ModConfigSpec.IntValue SEGUNDOS_ATE_FUGIR = B
            .comment("Quantos segundos olhando direto para o OVNI até ele fugir")
            .defineInRange("segundosAteFugir", 3, 1, 60);

    public static final ModConfigSpec.IntValue DISTANCIA_FUGA = B
            .comment("Se o jogador chegar mais perto que isso (blocos, na horizontal), o OVNI foge")
            .defineInRange("distanciaFuga", 18, 4, 100);

    public static final ModConfigSpec.BooleanValue LUZ_FEIXE = B
            .comment("O feixe ilumina o chão e a coluna com blocos de luz invisíveis e temporários")
            .define("luzDoFeixe", true);

    static { B.pop(); }

    // ---------------- Sombras ----------------
    static { B.comment("O que acontece com as sombras enquanto o OVNI observa").push("sombras"); }

    public static final ModConfigSpec.BooleanValue ESCURIDAO = B
            .comment("Pulsos do efeito Escuridão no jogador")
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
            .comment("Máximo de figuras de sombra ao mesmo tempo por jogador")
            .defineInRange("maximoSombras", 2, 0, 8);

    public static final ModConfigSpec.IntValue LUZ_MAXIMA = B
            .comment("Nível de luz máximo de um lugar para uma sombra aparecer nele (0 a 15)")
            .defineInRange("luzMaximaSombra", 7, 0, 15);

    public static final ModConfigSpec.BooleanValue SUSTO = B
            .comment("Se uma sombra chegar perto demais sem você perceber, ela dá um susto (grito + cegueira rápida)")
            .define("sustoDaSombra", true);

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
