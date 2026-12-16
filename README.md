# OVNI – O Observador (NeoForge 1.21.1)

Um disco gigante de 200 blocos de diâmetro desce das nuvens à noite. O casco é de metal grafite escuro e gasto, com a borda serrilhada de lâminas e placas, poucas luzinhas âmbar fracas, seis anéis de propulsor e uma abertura circular embaixo. Ele fica no céu **observando você** e chega mais perto enquanto você não olha.
Se você encarar por alguns segundos, entrar embaixo do disco ou chegar a menos de 20 blocos do casco (qualquer jogador, em qualquer direção), ele carrega por um instante (os propulsores e o núcleo ficam mais fortes, o zumbido sobe e o casco inclina), dispara pro alto em diagonal deixando um rastro de luz e some no céu com um brilhinho de quatro pontas e um "ting" cristalino.
Enquanto ele está lá, **as sombras ganham vida**:

- **Escuridão**: pulsos do efeito Escuridão, só com a nave longe (a mais de 130 blocos). Com ela perto ou em cima, nada escurece a tela. O mod não desenha nenhuma vinheta nem nenhum escurecimento na tela, e a vinheta do próprio Minecraft (as bordas escuras dos gráficos "Fancy" em lugares escuros) fica sempre desligada com o mod instalado.
- **Luzes que apagam**: tochas e lanternas em volta se apagam e ficam no lugar, só que apagadas, soltando fumaça. Para reacender, clique com o botão direito usando um isqueiro ou uma tocha. Quebrar uma tocha apagada devolve a tocha normal.
- **Figuras de sombra**: aparecem no escuro, atrás de você, e ficam encarando. Se você olha, elas se desfazem em fumaça. Se você **não** olha, elas vão chegando mais perto... e quando estão perto você ouve um coração batendo. Se uma chegar colada em você, ela te dá um susto.
- **Feixe**. De vez em quando, o núcleo se acende e projeta uma coluna branco-azulada, da largura da abertura, até o terreno, por ~10 s (15 s no `/ovni perto`). Ela acende e apaga suave, em ~1 s, e entre um feixe e outro passam pelo menos 20 s (o feixe fica ligado no máximo ~1/3 do tempo). Blocos de luz invisíveis iluminam a coluna e um círculo de ~49 blocos de diâmetro no chão, acendendo e apagando junto com o feixe. Por fora, faixas de luz sobem pela coluna em espiral, devagar.
- **Dentro do feixe**: quem entra na luz (a câmera dentro do cone) não vê mais o miolo sólido da coluna. Em ~0,5 s, ele dá lugar a faixas branco-azuladas subindo em espiral, fortes perto do meio da coluna e sumindo na borda e na frente do casco (para a nave aparecer), grãozinhos de luz subindo em volta, um brilho leve nas bordas da tela e raios verticais suaves. O zumbido fica mais forte e mais grave. Sem shader, a espiral e o brilho da tela saem mais fracos (o vanilla soma luz mais forte). Tudo isso só soma luz, nunca escurece a tela. Ao sair, volta ao normal no mesmo tempo.

Ele também deixa **provas** de que passou:

- **Abdução**: com o feixe ligado, vacas, ovelhas, porcos, galinhas e cavalos sem dono que estão na luz flutuam devagar, girando, sobem pela coluna e somem ao chegar na nave, com um brilho e um som curto. No máximo 3 por aparição (somando todos os feixes). Ele nunca leva animais com nome, domesticados ou com dono, presos na corda, montados ou com sela, nem bichos de outros mods.
- **Marcas no chão**: quando ele vai embora, onde o feixe bateu fica um círculo de grama queimada (terra grossa, com um anel de podzol na borda), sem flores nem grama alta. Às vezes (30%) o círculo tem um desenho de anéis e linhas retas. Numa plantação nada queima: o desenho "deita" o trigo (vira broto de novo) e o anel fica só com a terra arada. A marca só mexe em grama, terra, flores e plantações, nunca em blocos colocados, e nada muda a até 8 blocos de baús e camas.

Nada disso machuca você nem destrói construções. É só clima de terror.

## Como abrir e testar

1. Instale o **Java 21 (JDK)**. O Temurin, da Adoptium, funciona bem.
2. Instale o **IntelliJ IDEA Community**.
3. Extraia esta pasta e, no IntelliJ, vá em **File → Open** e escolha a pasta `ovni-mod`.
4. Espere o Gradle sincronizar. Na primeira vez ele baixa o Minecraft e o NeoForge, então demora alguns minutos.
5. Para abrir o jogo com o mod, use a aba **Gradle** (lado direito) → `Tasks` → `mod development` → **runClient**.
   Ou pelo terminal: `.\gradlew.bat runClient` no Windows, ou `./gradlew runClient` no Linux/Mac.

No PowerShell desta máquina, defina `$env:JAVA_HOME = 'C:\Users\tiago\.jdks\jdk-21.0.13.1+2'` antes de rodar o Gradle.

Num mundo com cheats ligados:

```
/time set night
/ovni invocar        -> o OVNI aparece atrás de você (vire pra procurar)
/ovni sombra         -> uma sombra aparece atrás de você
/ovni luzes          -> apaga as luzes em volta
/ovni feixe          -> o OVNI solta o feixe na hora (invoca um se não houver)
/ovni embora         -> manda o OVNI embora
/ovni sumir          -> remove tudo na hora e restaura as luzes
/ovni status         -> dia do mundo, sorteio e chance da noite, espera e OVNI ativo
/ovni sortear        -> força o sorteio desta noite a cair (a nave vem num momento aleatório da noite)
/ovni sortear agora  -> força o sorteio e a nave vem em até 1 s
/ovni zerar          -> apaga a espera e o sorteio salvos no mundo
/ovni marca          -> cria a marca do feixe no chão onde você está (com ou sem desenho, pela chance)
/ovni marca desenho  -> a marca sempre com desenho (/ovni marca simples: sempre sem)
/ovni perto          -> (teste) a nave para bem em cima de você, a 80 blocos, por ~60 s sem fugir; um campo de força empurra para fora quem chegar a 15 blocos do casco
```

`invocar`, `sombra`, `luzes` e `feixe` aceitam um jogador no final, por exemplo `/ovni invocar Tiago`. Só existe um OVNI por vez: `invocar` falha se já houver outro observando alguém.

## Multiplayer no próprio PC

Abra três terminais, nesta ordem: `.\gradlew.bat runServer` (espere o "Done"), `.\gradlew.bat runClient` (jogador "Dev", operador; entre por Multijogador > Conexão direta > `localhost`) e `.\gradlew.bat runClient2` (jogador "Amigo", sem permissão de comandos; entra sozinho em `localhost`). O servidor fica em `run-server/` e o segundo cliente em `run-cliente2/`. No ambiente de desenvolvimento não é preciso aceitar o EULA.

## Testes automáticos

`.\gradlew.bat runGameTestServer` roda 22 testes da raridade, da superfície, de um OVNI por vez, das sombras no grupo, da abdução, das marcas no chão, do `/ovni perto`, da fuga, do casco, da tela, dos sons, de dentro do feixe e da duração do feixe, num servidor sem janela (pasta `run-gametest/`). Não precisa aceitar o EULA. No fim do log aparece `All 22 required tests passed :)` ou a lista dos que falharam. Os testes ficam em `src/gametest/` e não entram no `.jar` do mod.

## Colocar no seu modpack do CurseForge

1. Rode `.\gradlew.bat build`.
2. O mod vai estar em `build/libs/ovni-1.0.0.jar`.
3. No CurseForge, abra o perfil **Modpack 1.21.1 NeoForge**, clique nos três pontinhos → **Open Folder**, entre em `mods` e cole o `.jar`.

## Configuração

Depois de abrir o jogo uma vez, o arquivo `config/ovni-common.toml` é criado.
Também dá pra mudar dentro do jogo: **Mods → OVNI → Config**.

| Opção | Padrão | O que faz |
|---|---|---|
| `chancePorNoite` | 5% | Chance de aparecer numa noite. É um sorteio só, para o servidor inteiro, no começo da noite |
| `multiplicadorLuaNova` | 2 | Na lua nova, a chance é multiplicada por isto |
| `diaMinimo` | 3 | Primeiro dia do mundo em que ele pode aparecer sozinho |
| `diasDeEspera` | 5 | Depois de uma aparição, quantos dias ficam sem nenhuma (fica salvo no mundo) |
| `profundidadeMaximaSuperficie` | 10 | Quantos blocos abaixo da superfície o jogador ainda conta como "na superfície" |
| `segundosForaDaSuperficie` | 30 | Se o observado entra numa caverna, quanto tempo a nave espera antes de ir embora |
| `maximoSombrasTotal` | 3 | Máximo de sombras ao mesmo tempo somando o observado e quem está a até 64 blocos dele |
| `duracaoSegundos` | 90 | Quanto tempo ele fica observando |
| `distanciaObservacao` | 110 | Distância horizontal inicial da nave (nunca além da distância de visão do servidor menos um chunk). Se você entrar embaixo do disco (a menos de 100 blocos do centro), ela foge |
| `alturaObservacao` | 80 | Altura em relação ao jogador, com ajuste para passar acima do terreno |
| `descerDasNuvens` | sim | Ele aparece nas nuvens e desce devagar, com som grave |
| `chegarMaisPerto` | sim | Enquanto você não encara, ele vem chegando mais perto (só com `distanciaObservacao` acima de 120) |
| `segundosAteFugir` | 3 | Quanto tempo encarando até ele fugir |
| `luzDoFeixe` | sim | Coloca blocos temporários de luz no chão e na coluna do feixe |
| `duracaoFeixeSegundos` | 10 | Quanto cada feixe dura (3 a 30), com ~1 s de entrada e de saída; o intervalo até o próximo cresce junto |
| `apagarLuzes`, `escuridao`, `figurasDeSombra`, `sustoDaSombra` | sim | Liga e desliga cada efeito |
| `luzesVoltamSozinhas` | não | Se as tochas apagadas reacendem sozinhas depois de alguns segundos |
| `abducao` | sim | O feixe leva animais de fazenda (só os do Minecraft, da lista abaixo) |
| `abducaoMaximoPorAparicao` | 3 | Máximo de animais levados em cada aparição da nave |
| `abducaoAnimais` | cow, sheep, pig, chicken, horse | Quais animais podem ser levados. Só vale o Minecraft vanilla: nomes de outros mods são ignorados |
| `marcasNoChao` | sim | Deixa um círculo queimado onde o feixe bateu, quando a nave vai embora |
| `chanceDesenho` | 30% | Chance de a marca ter um desenho geométrico |
| `raioDaMarca` | 12 | Raio da marca em blocos (12 = círculo de ~25 blocos) |

Ele só aparece sozinho no Overworld e à noite, para um jogador sorteado entre os que estão na superfície. Dentro de casa ou debaixo de árvore conta; caverna e mina, não. Se o sorteio da noite cair, ele vem num momento aleatório daquela noite; se ninguém estiver na superfície, tenta de novo a cada minuto. Todos os jogadores veem a nave, mas ela observa só o escolhido. As sombras podem aparecer para quem estiver a até 64 blocos dele, e a neblina e o tremor da chegada chegam mais fracos para esses jogadores (`efeitosParaOGrupo` em `ovni-client.toml`, padrão 0,4). Os comandos funcionam sempre.

No arquivo `config/ovni-client.toml`, a opção `feixeCompativelComShaders` (`AUTOMATICO`, `LIGADO` ou `DESLIGADO`) ajusta o feixe para shaders do Iris. No automático, ela liga sozinha quando um shader pack está ativo.

## Sons

A nave usa sons próprios do mod (`ovni:ovni.*`). Os da presença dela (travou, zumbido, sinal distante e o mix) são arquivos `.ogg` do mod, em `src/main/resources/assets/ovni/sounds/`. Os outros apontam para sons vanilla com cara de tecnologia, em camadas.

Os sons da presença valem para o jogador observado (volume normal) e para quem está a até 64 blocos dele (40% do volume). Quem está mais longe não ouve. Todos vêm da direção da nave.

| Som do mod | Quando toca | De onde vem |
|---|---|---|
| `ovni.chegada` | começo da descida | conduíte ativando |
| `ovni.chegada_grave` | começo da descida | sinalizador ativando |
| `ovni.motor` | durante a descida e a carga, com o tom subindo | âncora de renascimento carregando |
| `ovni.pouso` | fim da descida (baque grave) | âncora de renascimento esgotando |
| `ovni.pouso_eco` | fim da descida | sinalizador trocando de poder |
| `ovni.travou` | uma vez, 0,6 s depois do baque, quando a nave trava no lugar e começa a observar (também no `/ovni perto`) | `nave_travou.ogg` |
| `ovni.zumbido` | em loop enquanto ela observa; entra em ~2 s e some em ~2 s quando ela foge ou some | `nave_zumbido.ogg` |
| `ovni.sinal_distante` | enquanto ela observa, a cada 20 a 40 s, mais baixo | `nave_sinal_distante.ogg` |
| `ovni.observando_mix` | só com `somMisturado`: um loop só, no lugar do zumbido e do sinal | `nave_observando_mix.ogg` |
| `ovni.carga` | na carga, antes do disparo, com o tom subindo | sinalizador ambiente |
| `ovni.feixe` | o feixe acende | sinalizador ativando |
| `ovni.disparo` | a nave dispara pro alto | sinalizador desativando |
| `ovni.disparo_eco` | a nave dispara pro alto | conduíte desativando |
| `ovni.brilho` | "ting" do brilhinho no céu | bloco de ametista (sino) |
| `ovni.brilho_eco` | junto com o "ting" | bloco de ametista (ressonância) |
| `ovni.abducao` | um animal começa a subir (grave) e some na nave (agudo) | sinalizador trocando de poder |

Os sons vanilla tocam quase todos bem graves (tom 0,5). A carga sobe o tom até 2,0, e o "ting" toca agudo (2,0). Os quatro `.ogg` tocam no tom original (1,0). Esses tons são aplicados por cima de qualquer arquivo que você colocar.

No `config/ovni-client.toml`, seção `sons`, a opção `somMisturado` (padrão: não) troca o zumbido + sinal distante pelo `nave_observando_mix.ogg`, já misturado. Cada jogador escolhe o seu. O volume geral desses sons é o de **Ambiente** nas opções de som do jogo.

### Créditos dos sons

Os arquivos de `assets/ovni/sounds/` vêm do Pixabay, com licença livre. Os créditos ficam aqui como cortesia:

- "Alien Alert Noise", por fnx_sound (Pixabay)
- "Ambient Spacecraft Hum", por freesound_community (Pixabay)

### Como trocar por um som seu

1. Grave ou converta o som para **.ogg (Vorbis)**. Para sons que vêm de uma direção do céu, use **mono**; o estéreo não tem posição no Minecraft.
2. Coloque o arquivo em `src/main/resources/assets/ovni/sounds/`, por exemplo `assets/ovni/sounds/brilho.ogg`.
3. Abra `src/main/resources/assets/ovni/sounds.json` e troque a entrada do som. Por exemplo, de:
   ```json
   "ovni.brilho": {
     "subtitle": "ovni.legenda.brilho",
     "sounds": [{"name": "minecraft:block.amethyst_block.chime", "type": "event"}]
   }
   ```
   para:
   ```json
   "ovni.brilho": {
     "subtitle": "ovni.legenda.brilho",
     "sounds": [{"name": "ovni:brilho"}]
   }
   ```
   O nome `ovni:brilho` aponta para `assets/ovni/sounds/brilho.ogg` (sem a extensão). Dá para listar vários arquivos que o jogo sorteia, por exemplo `[{"name": "ovni:brilho1"}, {"name": "ovni:brilho2"}]`. Se o som for longo, use `{"name": "ovni:motor", "stream": true}`.
4. Rode `.\gradlew.bat build` de novo. Para só testar, sem recompilar o mod, também dá para fazer um resource pack com a mesma estrutura (`assets/ovni/sounds.json` + `assets/ovni/sounds/*.ogg`) e ativá-lo no jogo. Depois aperte F3+T para recarregar. No sounds.json do resource pack, ponha `"replace": true` em cada som trocado, por exemplo `"ovni.brilho": {"replace": true, "sounds": [{"name": "ovni:brilho"}]}`. Sem isso, o jogo junta o seu arquivo ao som vanilla e sorteia entre os dois.

Para silenciar uma camada, deixe a lista vazia: `"sounds": []`.

## Onde fica cada coisa

```
src/main/java/com/tiago/ovni/
  OvniMod.java            classe principal (registra tudo)
  ModEntidades.java       registro das entidades OVNI e Sombra
  ModParticulas.java      registro da partícula ovni:grao_feixe (o grão de luz do feixe)
  bloco/                  tochas e lanternas apagadas (ModBlocos registra; sem item)
  OvniConfig.java         opções do arquivo de config
  entidade/
    OvniEntity.java       comportamento do OVNI (observar, fugir, efeitos)
    Abducao.java          animais levados pelo feixe (lista branca e proteções)
    FormaOvni.java        medidas do casco, do feixe e interseção do olhar
    SombraEntity.java     comportamento da sombra (encarar, chegar perto, sumir)
    Visao.java            "o jogador está olhando?", sons e partículas de longe
    SonsDaNave.java       regras dos sons da presença (volumes, fade, sinal) e o "travou" para o grupo
    DentroDoFeixe.java    regras de quando a câmera está dentro do feixe (cone, transição, espiral, tela, som)
    RegrasFeixe.java      tempo do feixe (duração, entrada e saída suaves, intervalo, luz)
  evento/
    EventosOvni.java      quando o OVNI aparece sozinho
    Sombras.java          onde as sombras aparecem
    Luzes.java            apagar tochas e lanternas e a luz do feixe
    MarcasNoChao.java     o círculo queimado (ou o desenho) que fica onde o feixe bateu
    ComandoOvni.java      comando /ovni
  cliente/
    OvniModel.java        malha triangular com chanfros, placas, três luzes e núcleo
    OvniRenderer.java     desenho do casco e das lentes emissivas, com balanço sutil
    FeixeRenderer.java    feixe: núcleo opaco + brilho translúcido por fora, faixas em espiral por dentro
    DentroDoFeixeCliente.java  dentro do feixe: transição, grãos de luz subindo e brilho na tela
    GraoFeixe.java        partícula ovni:grao_feixe (pontinho de luz pequeno e suave)
    EfeitosFuga.java      rastro do disparo e brilhinho de quatro pontas (camada da GUI)
    Shaders.java          detecta o Iris (opcional) para o modo de feixe compatível
    SombraRenderer.java   desenho da sombra (escura, translúcida, olhos brilhando)
    SonsNave.java         zumbido em loop e sinal distante, tocados por cada cliente
  ModSons.java            sons do mod (registro; os arquivos e sons vanilla ficam no sounds.json)
  rede/BrilhoPayload.java aviso do servidor: onde a nave sumiu
src/main/resources/assets/ovni/
  sounds.json             para onde aponta cada som do mod (troque aqui pelos seus .ogg)
  sounds/                 os .ogg do mod (Pixabay; créditos na seção Sons)
  textures/entity/        texturas (dá pra editar no Blockbench ou num editor de imagem)
  textures/misc/          textura do brilhinho
  lang/                   textos em português e inglês
```

As texturas são geradas por `ferramentas/GerarTexturasOvni.java`. Depois de editar o gerador, rode `& "$env:JAVA_HOME/bin/java.exe" ferramentas/GerarTexturasOvni.java` na raiz do projeto com o JDK 21 configurado.
