package com.tiago.ovni.entidade;

import com.tiago.ovni.ModSons;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.rede.BrilhoPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import com.tiago.ovni.evento.EventosOvni;
import com.tiago.ovni.evento.Luzes;
import com.tiago.ovni.evento.MarcasNoChao;
import com.tiago.ovni.evento.Sombras;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A nave-mãe em forma de disco.
 *
 * Fica parado no céu, longe do jogador, só observando. Se o jogador encarar
 * por alguns segundos ou tentar chegar perto, ele dispara para o alto e some.
 * Enquanto observa, mexe com as sombras em volta do jogador.
 */
public class OvniEntity extends Mob {
    private static final int OBSERVANDO = 0;
    private static final int FUGINDO = 1;
    private static final int CARREGANDO = 2;

    /** Fases visíveis no cliente (DATA_FASE). */
    public static final int FASE_OBSERVANDO = 0;
    public static final int FASE_CARREGANDO = 1;
    public static final int FASE_DISPARANDO = 2;
    /** A carga antes do disparo, em ticks (~1,5 s). */
    public static final int DURACAO_CARGA = 30;
    /**
     * Raio do "grupo": quem estiver até aqui do jogador observado também recebe sombras (em revezamento)
     * e uma versão mais fraca da neblina.
     */
    public static final double RAIO_GRUPO = 64.0;
    /** Distância percorrida no disparo até sumir no céu, em blocos. */
    private static final double DISTANCIA_SUMIR = 400.0;
    private static final double VELOCIDADE_MAXIMA = 45.0;

    private static final EntityDataAccessor<Integer> DATA_FASE =
            SynchedEntityData.defineId(OvniEntity.class, EntityDataSerializers.INT);
    /** Rumo horizontal da fuga, em radianos (o cliente inclina o casco para lá). */
    private static final EntityDataAccessor<Float> DATA_RUMO_FUGA =
            SynchedEntityData.defineId(OvniEntity.class, EntityDataSerializers.FLOAT);

    /**
     * Sincronizados com o cliente: quem está sendo observado e se ainda está observando.
     * O cliente usa isso para a neblina (sem precisar de pacote de rede próprio).
     */
    private static final EntityDataAccessor<Optional<UUID>> DATA_ALVO =
            SynchedEntityData.defineId(OvniEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> DATA_OBSERVANDO =
            SynchedEntityData.defineId(OvniEntity.class, EntityDataSerializers.BOOLEAN);
    /** Altura do contato do feixe com o terreno, ou FEIXE_DESLIGADO. */
    private static final EntityDataAccessor<Integer> DATA_CHAO_FEIXE =
            SynchedEntityData.defineId(OvniEntity.class, EntityDataSerializers.INT);
    private static final int FEIXE_DESLIGADO = Integer.MIN_VALUE;
    /** O feixe entrou na saída suave (o último ~1 s): o cliente começa a apagar. */
    private static final EntityDataAccessor<Boolean> DATA_FEIXE_SAINDO =
            SynchedEntityData.defineId(OvniEntity.class, EntityDataSerializers.BOOLEAN);

    /** Se ainda está descendo das nuvens (o cliente faz a câmera tremer). */
    private static final EntityDataAccessor<Boolean> DATA_CHEGANDO =
            SynchedEntityData.defineId(OvniEntity.class, EntityDataSerializers.BOOLEAN);

    /** Quanto tempo leva para descer das nuvens, em ticks (~5 s). */
    private static final int DURACAO_CHEGADA = 100;
    /** Altura das nuvens no Overworld. */
    private static final double ALTURA_NUVENS = 192.0;
    /** Espaço livre entre o terreno mais alto sob o disco e as pontas das estruturas penduradas. */
    private static final double FOLGA_DO_CASCO = 10.0;
    private static final double MARGEM_TERRENO = 3.0;
    /** Quanto ele se aproxima por tick enquanto não é encarado (blocos). ~19 blocos em 40 s. */
    private static final double PASSO_APROXIMACAO = 0.008;
    /**
     * Ele nunca chega mais perto que isto (na horizontal), para o disco caber inteiro na tela:
     * a borda mais próxima fica ~20 blocos antes de passar por cima do jogador.
     */
    private static final double DISTANCIA_MINIMA = FormaOvni.RAIO_MAXIMO + 20.0;
    /**
     * Com o centro da nave a menos disto (na horizontal; a borda a menos de 30 blocos), ela está "perto" e o
     * mod não aplica Escuridão nem Cegueira. Com o padrão (110 blocos), vale o encontro inteiro.
     */
    public static final double DISTANCIA_SEM_ESCURIDAO = FormaOvni.RAIO_MAXIMO + 30.0;
    /** Se qualquer jogador chegar a menos disto do casco (3D), a nave foge (fora do /ovni perto). */
    public static final double DISTANCIA_FUGA_CASCO = 20.0;
    /** No /ovni perto, o campo de força empurra quem chegar a menos disto do casco (3D). */
    public static final double RAIO_CAMPO_DE_FORCA = 15.0;
    /** Mínimo que o jogador anda na direção da nave até ficar embaixo do disco (veja {@link #distanciaDeFuga}). */
    private static final double MARGEM_FUGA = 10.0;
    /** Espaçamento dos blocos de luz no chão, sob o feixe. */
    private static final int PASSO_LUZ_NO_CHAO = 3;
    /** Parte horizontal da fuga (em relação à vertical), quando o servidor não limita. */
    private static final double FUGA_HORIZONTAL = 0.25;
    /** Quanto tempo o /ovni perto fica parado em cima do jogador, sem fugir (~60 s). */
    public static final int DURACAO_PERTO = 1200;

    private int estado = OBSERVANDO;
    private double angulo;
    private int ticksVisto;

    private int ticksFuga;
    private int ticksCarga;
    private double velocidadeFuga;
    private double percorrido;
    private Vec3 direcaoFuga = Vec3.ZERO;
    /** Só no cliente: tickCount em que a fase atual começou. */
    private int inicioFaseCliente;

    /** Ticks até o "travou" (ovni.travou), contados do baque da chegada ou do /ovni perto; 0 = nada marcado. */
    private int ticksAteTravou;
    private int proximoFeixe = 300;
    /** Ticks até o feixe desligar (0 = desligado). */
    private int ticksFeixe;
    /** Duração total do feixe atual, em ticks (veja {@link RegrasFeixe#duracaoTicks}). */
    private int duracaoFeixe;
    /** Quanto o feixe já foi segurado além da duração, esperando um animal terminar de subir. */
    private int ticksFeixeExtra;
    /** O feixe segura no máximo isto além do normal (~20 s), mesmo com animal subindo. */
    private static final int FEIXE_EXTRA_MAXIMO = 400;
    private final Abducao abducao = new Abducao(this);
    /** Onde os feixes bateram no chão neste encontro (até 3): ali ficam as marcas quando ela vai embora. */
    private final List<BlockPos> ondeOFeixeBateu = new ArrayList<>();
    private int proximoEfeito = 200;
    private int proximaSombra = 100;
    /** De quem é a vez de receber a próxima sombra, no grupo. */
    private int vezDaSombra;
    /** Há quanto tempo o observado está fora da superfície (numa caverna, por exemplo). */
    private int ticksForaDaSuperficie;

    /** Descida das nuvens: ticks desde que apareceu e de que altura começou. */
    private int ticksChegada = DURACAO_CHEGADA;
    private double yInicio;
    /** Quantos blocos ele já chegou mais perto do que a distância do config. */
    private double aproximacao;
    private int chaoSobCasco;
    private double xUltimaLeitura;
    private double zUltimaLeitura;
    private int proximaLeitura;
    /** Modo do /ovni perto: quantos ticks ainda fica parado em cima do jogador (0 = encontro normal). */
    private int ticksPerto;
    private Vec3 posicaoPerto = Vec3.ZERO;
    /** Só no cliente: força do feixe no tick anterior e no atual (0 a 1, entrada e saída de ~1 s). */
    private float feixeAntes;
    private float feixeAgora;
    /** Só no cliente: o chão do último feixe, para desenhar a saída depois de o servidor desligar. */
    private int chaoVisivel = FEIXE_DESLIGADO;

    public OvniEntity(EntityType<? extends OvniEntity> tipo, Level level) {
        super(tipo, level);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.setInvulnerable(true);
        this.setSilent(true);
        this.xpReward = 0;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ALVO, Optional.empty());
        builder.define(DATA_OBSERVANDO, false);
        builder.define(DATA_CHAO_FEIXE, FEIXE_DESLIGADO);
        builder.define(DATA_FEIXE_SAINDO, false);
        builder.define(DATA_CHEGANDO, false);
        builder.define(DATA_FASE, FASE_OBSERVANDO);
        builder.define(DATA_RUMO_FUGA, 0.0F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> chave) {
        super.onSyncedDataUpdated(chave);
        if (DATA_FASE.equals(chave)) this.inicioFaseCliente = this.tickCount;
    }

    public int fase() {
        return this.entityData.get(DATA_FASE);
    }

    public float rumoFuga() {
        return this.entityData.get(DATA_RUMO_FUGA);
    }

    /** 0 enquanto observa, sobe até 1 durante a carga e fica em 1 no disparo. Para o cliente. */
    public float progressoCarga(float parcial) {
        return switch (fase()) {
            case FASE_CARREGANDO -> Mth.clamp((this.tickCount - this.inicioFaseCliente + parcial) / DURACAO_CARGA, 0.0F, 1.0F);
            case FASE_DISPARANDO -> 1.0F;
            default -> 0.0F;
        };
    }

    /** Se ainda está descendo das nuvens. Funciona no servidor e no cliente. */
    public boolean chegando() {
        return this.entityData.get(DATA_CHEGANDO);
    }

    /** Se o feixe está ligado agora. Funciona no servidor e no cliente. */
    public boolean soltandoFeixe() {
        return this.chaoDoFeixe() != FEIXE_DESLIGADO;
    }

    public int chaoDoFeixe() {
        return this.entityData.get(DATA_CHAO_FEIXE);
    }

    /**
     * Só no cliente: se o feixe ainda aparece (ligado, ou apagando na saída suave depois de o servidor desligar).
     */
    public boolean feixeVisivel() {
        return this.chaoVisivel != FEIXE_DESLIGADO;
    }

    /** Só no cliente: o chão do feixe que está sendo desenhado (o atual, ou o do último durante a saída). */
    public int chaoVisivelDoFeixe() {
        return this.chaoVisivel;
    }

    /** Só no cliente: força do feixe neste quadro, de 0 a 1 (entrada e saída suaves de ~1 s). */
    public float forcaDoFeixe(float parcial) {
        return DentroDoFeixe.suave(Mth.lerp(parcial, this.feixeAntes, this.feixeAgora));
    }

    /** Só no cliente: um tick da entrada e da saída do feixe. */
    private void tickFeixeCliente() {
        boolean ligado = soltandoFeixe();
        if (ligado) this.chaoVisivel = chaoDoFeixe();
        this.feixeAntes = this.feixeAgora;
        this.feixeAgora = RegrasFeixe.transicao(this.feixeAgora, ligado && !this.entityData.get(DATA_FEIXE_SAINDO));
        if (!ligado && this.feixeAntes <= 0.0F && this.feixeAgora <= 0.0F) this.chaoVisivel = FEIXE_DESLIGADO;
    }

    /** Quem ela observa (ou observava). Funciona no servidor e no cliente. */
    @Nullable
    public UUID alvoId() {
        return this.entityData.get(DATA_ALVO).orElse(null);
    }

    /** Se ainda está observando alguém (falso na carga e no disparo). Funciona no servidor e no cliente. */
    public boolean ativa() {
        return this.entityData.get(DATA_OBSERVANDO);
    }

    /**
     * Começa a observar este jogador, atrás dele (fora da visão). Se {@code descerDasNuvens} estiver ligado,
     * aparece lá nas nuvens e desce devagar até a posição, com um som grave e longo.
     */
    public void comecarObservar(ServerPlayer alvo) {
        this.entityData.set(DATA_ALVO, Optional.of(alvo.getUUID()));
        this.entityData.set(DATA_OBSERVANDO, true);
        this.estado = OBSERVANDO;
        Vec3 olhar = alvo.getLookAngle();
        double atras = Math.atan2(olhar.z, olhar.x) + Math.PI;
        this.angulo = atras + (this.random.nextDouble() - 0.5) * Math.PI;
        Vec3 horizontal = posicaoHorizontalDesejada(alvo);
        Vec3 pos = new Vec3(horizontal.x, alturaDeObservacao(alvo, horizontal.x, horizontal.z), horizontal.z);

        if (OvniConfig.DESCER_DAS_NUVENS.get() && alvo.level() instanceof ServerLevel level) {
            this.ticksChegada = 0;
            // Em mundos baixos, começar nas nuvens pode colocar a nave além do alcance do encontro.
            double tetoDaChegada = alvo.getY() + OvniConfig.ALTURA.get() + 60.0;
            this.yInicio = Math.max(pos.y, Math.min(Math.max(ALTURA_NUVENS + 8.0, pos.y + 50.0), tetoDaChegada));
            this.entityData.set(DATA_CHEGANDO, true);
            this.moveTo(pos.x, this.yInicio, pos.z, 0.0F, 0.0F);

            // Chegada: conduíte e sinalizador ligando no tom mais grave (0,5). O motor cresce durante a descida.
            Vec3 origem = new Vec3(pos.x, this.yInicio, pos.z);
            Visao.somNaDirecao(level, alvo, origem, ModSons.CHEGADA.get(), 1.0F, 0.5F);
            Visao.somNaDirecao(level, alvo, origem, ModSons.CHEGADA_GRAVE.get(), 1.0F, 0.5F);
        } else {
            this.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
            // Sem descida, ela já começa a observar: o "travou" vem logo.
            this.ticksAteTravou = SonsDaNave.ATRASO_TRAVOU;
        }
    }

    /**
     * Só para testes (/ovni perto): a nave já aparece parada bem em cima do jogador, a {@code alturaObservacao}
     * blocos acima dele (ou mais, se o terreno sob o disco for alto), e fica ali sem fugir por
     * {@code ticks}. Não se aproxima, não foge ao ser encarada nem com o jogador embaixo; o feixe, os efeitos
     * e as sombras continuam. No fim, vai embora com a fuga normal.
     */
    public void ficarPerto(ServerPlayer alvo, int ticks) {
        this.entityData.set(DATA_ALVO, Optional.of(alvo.getUUID()));
        this.entityData.set(DATA_OBSERVANDO, true);
        this.entityData.set(DATA_CHEGANDO, false);
        this.estado = OBSERVANDO;
        this.ticksChegada = DURACAO_CHEGADA;
        this.ticksPerto = Math.max(1, ticks);
        this.chaoSobCasco = lerTerrenoDoCasco(alvo.getX(), alvo.getZ());
        double y = Math.max(alvo.getY() + OvniConfig.ALTURA.get(), this.chaoSobCasco + FOLGA_DO_CASCO);
        this.posicaoPerto = new Vec3(alvo.getX(), y, alvo.getZ());
        this.moveTo(this.posicaoPerto.x, this.posicaoPerto.y, this.posicaoPerto.z, 0.0F, 0.0F);
        if (alvo.level() instanceof ServerLevel level) {
            Visao.somNaDirecao(level, alvo, this.posicaoPerto, ModSons.POUSO.get(), 1.0F, 0.5F);
            Visao.somNaDirecao(level, alvo, this.posicaoPerto, ModSons.POUSO_ECO.get(), 1.0F, 0.5F);
        }
        this.ticksAteTravou = SonsDaNave.ATRASO_TRAVOU;
    }

    /**
     * Se a nave está perto deste jogador: no /ovni perto, ou com o centro a menos de
     * {@link #DISTANCIA_SEM_ESCURIDAO} blocos na horizontal. Aí nada do mod escurece a tela dele com
     * Escuridão ou Cegueira.
     */
    public boolean naveEmCima(Player jogador) {
        if (paradaPerto()) return true;
        double dx = jogador.getX() - this.getX();
        double dz = jogador.getZ() - this.getZ();
        return dx * dx + dz * dz < DISTANCIA_SEM_ESCURIDAO * DISTANCIA_SEM_ESCURIDAO;
    }

    /** Se algum OVNI ativo está perto deste jogador ({@link #naveEmCima}). Usado pelo susto das sombras. */
    public static boolean naveEmCimaDe(ServerPlayer jogador) {
        OvniEntity ovni = EventosOvni.ovniAtivo(jogador.server);
        return ovni != null && ovni.level() == jogador.level() && ovni.naveEmCima(jogador);
    }

    /** Se está no modo do /ovni perto (parada em cima do jogador). Para os testes. */
    public boolean paradaPerto() {
        return this.ticksPerto > 0;
    }

    /** Se este OVNI está observando este jogador agora. Funciona no servidor e no cliente. */
    public boolean observando(Player jogador) {
        return this.entityData.get(DATA_OBSERVANDO) && jogador.getUUID().equals(alvoId());
    }

    public void irEmbora() {
        if (this.level() instanceof ServerLevel level && this.estado == OBSERVANDO) {
            UUID alvoId = alvoId();
            Player alvo = alvoId == null ? null : level.getPlayerByUUID(alvoId);
            comecarFuga(level, alvo);
        }
    }

    /**
     * Solta o feixe na hora (usado pelo /ovni feixe). Falso se o OVNI já está fugindo.
     */
    public boolean soltarFeixe() {
        if (!(this.level() instanceof ServerLevel level) || this.estado != OBSERVANDO) return false;
        UUID alvoId = alvoId();
        ligarFeixe(level, alvoId == null ? null : level.getPlayerByUUID(alvoId));
        return true;
    }

    private void ligarFeixe(ServerLevel level, @Nullable Player alvo) {
        this.duracaoFeixe = RegrasFeixe.duracaoTicks(paradaPerto());
        this.ticksFeixe = this.duracaoFeixe;
        this.ticksFeixeExtra = 0;
        this.entityData.set(DATA_FEIXE_SAINDO, false);
        this.abducao.novoFeixe();
        // Contado a partir do fim deste feixe; cresce com a duração (o feixe fica ligado no máximo ~1/3 do tempo).
        this.proximoFeixe = RegrasFeixe.intervalo(this.duracaoFeixe, this.random);
        if (alvo != null) {
            Visao.somNaDirecao(level, alvo, this.position(), ModSons.FEIXE.get(), 0.5F, 0.6F);
        }
        atualizarFeixe(level);
        lembrarOndeOFeixeBateu(level);
    }

    /** Guarda o centro do feixe no chão (sem repetir o mesmo lugar), para a marca da ida embora. */
    private void lembrarOndeOFeixeBateu(ServerLevel level) {
        int x = this.getBlockX();
        int z = this.getBlockZ();
        BlockPos centro = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        // Lugares novos só a partir de ~1,2 raio de marca do anterior, para as marcas não virarem uma mancha só.
        double separacao = Math.max(6.0, OvniConfig.RAIO_MARCA.get() * 1.2);
        for (BlockPos p : this.ondeOFeixeBateu) {
            if (p.distSqr(centro) < separacao * separacao) return;
        }
        this.ondeOFeixeBateu.add(centro);
        if (this.ondeOFeixeBateu.size() > 3) this.ondeOFeixeBateu.remove(0);
    }

    /** Onde os feixes deste encontro bateram. Para os testes. */
    public List<BlockPos> ondeOFeixeBateu() {
        return List.copyOf(this.ondeOFeixeBateu);
    }

    /** A abdução deste OVNI. Para os testes. */
    public Abducao abducao() {
        return this.abducao;
    }

    private void desligarFeixe(ServerLevel level) {
        this.ticksFeixe = 0;
        this.entityData.set(DATA_FEIXE_SAINDO, false);
        this.abducao.soltarTodos(level);
        this.entityData.set(DATA_CHAO_FEIXE, FEIXE_DESLIGADO);
        Luzes.apagarLuzDoFeixe(level.getServer(), this.getUUID());
    }

    private Vec3 posicaoHorizontalDesejada(Player alvo) {
        double dist = distanciaDesejada(alvo);
        double x = alvo.getX() + Math.cos(this.angulo) * dist;
        double z = alvo.getZ() + Math.sin(this.angulo) * dist;
        return new Vec3(x, 0.0, z);
    }

    /** Distância horizontal de observação agora: a do config, menos o quanto já se aproximou, dentro do limite do servidor. */
    private double distanciaDesejada(Player alvo) {
        double dist = OvniConfig.DISTANCIA.get() - this.aproximacao;
        // Nunca além do que o servidor rastreia e simula: lá a nave sumiria da tela ou ficaria parada.
        if (alvo.level() instanceof ServerLevel level) dist = Math.min(dist, limiteHorizontal(level));
        return dist;
    }

    /**
     * Pairando: a nave não recua quando o jogador vem na direção dela, então ele consegue entrar embaixo do
     * disco. Ela só se move para não ficar mais longe que a distância de observação, na direção em que já está.
     */
    private Vec3 destinoSemRecuar(Player alvo) {
        double ox = this.getX() - alvo.getX();
        double oz = this.getZ() - alvo.getZ();
        double d = Math.sqrt(ox * ox + oz * oz);
        double desejada = distanciaDesejada(alvo);
        if (d <= desejada || d < 1.0E-3) return new Vec3(this.getX(), 0.0, this.getZ());
        this.angulo = Math.atan2(oz, ox);
        return new Vec3(alvo.getX() + ox / d * desejada, 0.0, alvo.getZ() + oz / d * desejada);
    }

    /**
     * Distância horizontal até o centro abaixo da qual o observado está embaixo do disco e a nave foge: o raio
     * da nave (100 blocos, até as pontas das lâminas). Se ela observa de mais perto que o raio +
     * {@link #MARGEM_FUGA} (config baixo ou servidor com poucos chunks), o limite encolhe junto, senão ela
     * fugiria assim que chegasse. Não vale no /ovni perto.
     */
    public double distanciaDeFuga(Player alvo) {
        return Math.max(4.0, Math.min(FormaOvni.RAIO_MAXIMO, distanciaDesejada(alvo) - MARGEM_FUGA));
    }

    private double alturaDeObservacao(Player alvo, double x, double z) {
        if (this.tickCount >= this.proximaLeitura
                || Math.abs(x - this.xUltimaLeitura) > 2.0 || Math.abs(z - this.zUltimaLeitura) > 2.0) {
            this.chaoSobCasco = lerTerrenoDoCasco(x, z);
            this.xUltimaLeitura = x;
            this.zUltimaLeitura = z;
            this.proximaLeitura = this.tickCount + 10;
        }
        return Math.max(alvo.getY() + OvniConfig.ALTURA.get(), this.chaoSobCasco + FOLGA_DO_CASCO);
    }

    /**
     * Distância horizontal até onde a nave continua rastreada pelos clientes e ativa no servidor: a menor
     * entre a distância de visão e a de simulação do servidor, menos um chunk (144 blocos com 10 chunks).
     * Sem limite quando o servidor não define essas distâncias (o servidor dos testes automáticos).
     */
    private static double limiteHorizontal(ServerLevel level) {
        PlayerList jogadores = level.getServer().getPlayerList();
        int visao = jogadores.getViewDistance();
        int simulacao = jogadores.getSimulationDistance();
        int chunks = Math.min(visao > 0 ? visao : Integer.MAX_VALUE, simulacao > 0 ? simulacao : Integer.MAX_VALUE);
        return chunks == Integer.MAX_VALUE ? Double.MAX_VALUE : Math.max(1, chunks - 1) * 16.0;
    }

    /** Até que distância (3D) do observado o encontro continua; além disso ela "perdeu o alvo". */
    private static double alcanceDoEncontro() {
        return Math.hypot(OvniConfig.DISTANCIA.get(), OvniConfig.ALTURA.get() + 150.0) + 60.0;
    }

    /**
     * Percorre as colunas sob todo o disco, lâminas incluídas, com uma margem para o movimento
     * (~33 mil colunas). Lê o mapa de alturas chunk por chunk; chunks não carregados ficam de fora.
     */
    private int lerTerrenoDoCasco(double x, double z) {
        Level level = this.level();
        int chao = level.getMinBuildHeight();
        double raio = FormaOvni.RAIO_MAXIMO + MARGEM_TERRENO;
        int cx0 = SectionPos.blockToSectionCoord(Mth.floor(x - raio));
        int cx1 = SectionPos.blockToSectionCoord(Mth.floor(x + raio));
        int cz0 = SectionPos.blockToSectionCoord(Mth.floor(z - raio));
        int cz1 = SectionPos.blockToSectionCoord(Mth.floor(z + raio));
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                int bx0 = SectionPos.sectionToBlockCoord(cx);
                int bz0 = SectionPos.sectionToBlockCoord(cz);
                // Pula o chunk inteiro se nenhum ponto dele fica dentro do círculo.
                double px = Mth.clamp(x, bx0, bx0 + 16.0) - x;
                double pz = Mth.clamp(z, bz0, bz0 + 16.0) - z;
                if (px * px + pz * pz > raio * raio) continue;
                ChunkAccess chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (int blocoZ = Math.max(bz0, Mth.floor(z - raio)); blocoZ <= Math.min(bz0 + 15, Mth.floor(z + raio)); blocoZ++) {
                    // Distância da fileira de blocos até o centro, no ponto mais próximo dela.
                    double dz = Mth.clamp(z, blocoZ, blocoZ + 1.0) - z;
                    double resto = raio * raio - dz * dz;
                    if (resto < 0.0) continue;
                    double largura = Math.sqrt(resto);
                    int maxX = Math.min(bx0 + 15, Mth.floor(x + largura));
                    for (int blocoX = Math.max(bx0, Mth.floor(x - largura)); blocoX <= maxX; blocoX++) {
                        // Igual a Level.getHeight (topo + 1), sem procurar o chunk de novo a cada coluna.
                        chao = Math.max(chao, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, blocoX & 15, blocoZ & 15) + 1);
                    }
                }
            }
        }
        return chao;
    }

    private boolean encaradoPor(Player alvo) {
        Vec3 olho = alvo.getEyePosition();
        Vec3 ponto = FormaOvni.interceptarOlhar(olho, alvo.getLookAngle(), this.position());
        return ponto != null && this.level().clip(new ClipContext(olho, ponto,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, alvo)).getType() == HitResult.Type.MISS;
    }

    /**
     * Até quantos blocos ele pode se aproximar, sem chegar perto a ponto de fugir sozinho nem a ponto de a
     * borda passar por cima do jogador (aí o disco não cabe mais inteiro na tela).
     */
    private double aproximacaoMaxima() {
        double dist = OvniConfig.DISTANCIA.get();
        double minimo = Math.max(dist * 0.55, DISTANCIA_MINIMA);
        return Math.max(0.0, dist - minimo);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level)) {
            tickFeixeCliente();
            return;
        }

        UUID alvoId = alvoId();
        Player alvo = alvoId == null ? null : level.getPlayerByUUID(alvoId);

        // Ninguém entra na nave: tira quem estiver dentro, foge de quem chegar perto (ou empurra, no /ovni perto).
        if (protegerCasco(level, alvo)) return;

        if (this.estado == CARREGANDO) {
            tickCarga(level, alvo);
            return;
        }
        if (this.estado == FUGINDO) {
            tickFuga(level);
            return;
        }

        // Perdeu o alvo (saiu do jogo ou do mundo, morreu, virou espectador, ficou longe demais):
        // os outros jogadores podem estar vendo a nave, então ela vai embora com a fuga normal.
        if (!(alvo instanceof ServerPlayer jogador) || !jogador.isAlive() || jogador.isSpectator()
                || this.distanceToSqr(jogador) > alcanceDoEncontro() * alcanceDoEncontro()) {
            comecarFuga(level, alvo);
            return;
        }

        tickObservando(level, jogador);
    }

    private void tickObservando(ServerLevel level, ServerPlayer alvo) {
        // /ovni perto: parada em cima do jogador até o tempo acabar, depois a fuga normal.
        boolean perto = this.ticksPerto > 0;
        if (perto && --this.ticksPerto <= 0) {
            comecarFuga(level, alvo);
            return;
        }
        boolean descendo = this.ticksChegada < DURACAO_CHEGADA;

        // Entrou numa caverna ou mina: a nave fica parada esperando. Se ele não voltar, ela vai embora.
        boolean foraDaSuperficie = !EventosOvni.naSuperficie(alvo);
        if (foraDaSuperficie) {
            if (++this.ticksForaDaSuperficie >= OvniConfig.SEGUNDOS_FORA_DA_SUPERFICIE.get() * 20 && !perto) {
                comecarFuga(level, alvo);
                return;
            }
        } else {
            this.ticksForaDaSuperficie = 0;
        }

        // O jogador está encarando? (Durante a descida não conta: é a entrada dele. Parada perto, também não.)
        boolean encarado = !descendo && !perto && encaradoPor(alvo);
        if (encarado) {
            this.ticksVisto++;
        } else if (this.ticksVisto > 0) {
            this.ticksVisto--;
        }

        // Enquanto ninguém olha, ele vem chegando mais perto, devagar
        if (!descendo && !perto && !encarado && !foraDaSuperficie && OvniConfig.CHEGAR_PERTO.get()) {
            this.aproximacao = Math.min(aproximacaoMaxima(), this.aproximacao + PASSO_APROXIMACAO);
        }

        if (perto) {
            this.setPos(this.posicaoPerto.x, this.posicaoPerto.y, this.posicaoPerto.z);
            this.setDeltaMovement(Vec3.ZERO);
        } else if (moverObservando(level, alvo, descendo)) {
            return;
        }
        tickEfeitos(level, alvo, descendo, foraDaSuperficie);
    }

    /** Segue o observado de longe (ou desce das nuvens). Verdadeiro se começou a fuga. */
    private boolean moverObservando(ServerLevel level, ServerPlayer alvo, boolean descendo) {
        Vec3 destino = descendo ? posicaoHorizontalDesejada(alvo) : destinoSemRecuar(alvo);
        double x = descendo ? destino.x : Mth.lerp(0.03, this.getX(), destino.x);
        double z = descendo ? destino.z : Mth.lerp(0.03, this.getZ(), destino.z);
        double altura = alturaDeObservacao(alvo, x, z);
        if (descendo) {
            // Desce das nuvens: começa e termina devagar (curva suave)
            this.ticksChegada++;
            double t = this.ticksChegada / (double) DURACAO_CHEGADA;
            double suave = t * t * (3.0 - 2.0 * t);
            this.setPos(x, Math.max(altura, Mth.lerp(suave, this.yInicio, altura)), z);
            // Motor mecânico crescendo: a âncora carregando, mais alta e menos grave a cada segundo.
            if (this.ticksChegada % 20 == 1) {
                float passo = this.ticksChegada / (float) DURACAO_CHEGADA;
                Visao.somNaDirecao(level, alvo, this.position(), ModSons.MOTOR.get(), 0.45F + 0.5F * passo, 0.5F + 0.3F * passo);
            }
            if (this.ticksChegada >= DURACAO_CHEGADA) {
                this.entityData.set(DATA_CHEGANDO, false);
                // "Pousou" no lugar: um baque grave
                Visao.somNaDirecao(level, alvo, this.position(), ModSons.POUSO.get(), 1.0F, 0.5F);
                Visao.somNaDirecao(level, alvo, this.position(), ModSons.POUSO_ECO.get(), 1.0F, 0.5F);
                this.ticksAteTravou = SonsDaNave.ATRASO_TRAVOU;
            }
        } else {
            double y = Math.max(this.chaoSobCasco + FOLGA_DO_CASCO, Mth.lerp(0.03, this.getY(), altura));
            this.setPos(x, y, z);
        }
        this.setDeltaMovement(Vec3.ZERO);

        double dx = alvo.getX() - this.getX();
        double dz = alvo.getZ() - this.getZ();
        double distHorizontal = Math.sqrt(dx * dx + dz * dz);

        if (this.ticksVisto >= OvniConfig.SEGUNDOS_ATE_FUGIR.get() * 20
                // Entrou embaixo do disco (o /ovni perto nem passa por aqui)
                || distHorizontal < distanciaDeFuga(alvo)
                || this.tickCount > OvniConfig.DURACAO.get() * 20) {
            comecarFuga(level, alvo);
            return true;
        }
        return false;
    }

    /** Sons, feixe, efeitos e sombras enquanto observa. */
    private void tickEfeitos(ServerLevel level, ServerPlayer alvo, boolean descendo, boolean foraDaSuperficie) {
        // A nave "travou" no lugar: um som, logo depois do baque, para o observado e (mais baixo) o grupo.
        // O zumbido em loop e o sinal distante são tocados por cada cliente (cliente.SonsNave), não daqui.
        if (this.ticksAteTravou > 0 && --this.ticksAteTravou == 0) {
            SonsDaNave.tocarParaOGrupo(level, alvo, this.position(), ModSons.TRAVOU, SonsDaNave.VOLUME_TRAVOU, 1.0F);
        }

        // De vez em quando, solta um feixe de luz até o chão (sozinho, só depois de terminar a descida)
        if (this.ticksFeixe > 0) {
            boolean saindo = this.ticksFeixe <= RegrasFeixe.TRANSICAO_TICKS;
            // Na saída (o último ~1 s) ela não pega animal novo: ele seria solto logo em seguida.
            this.abducao.tick(level, !saindo);
            // Com um animal ainda subindo, o feixe espera ele chegar (até um limite), antes de começar a apagar.
            boolean segurar = this.ticksFeixe == RegrasFeixe.TRANSICAO_TICKS + 1 && this.abducao.levando()
                    && this.ticksFeixeExtra < FEIXE_EXTRA_MAXIMO;
            if (segurar) {
                this.ticksFeixeExtra++;
            } else {
                this.ticksFeixe--;
            }
            // Começou a saída suave: o cliente apaga em ~1 s, junto com os blocos de luz.
            if (this.ticksFeixe <= RegrasFeixe.TRANSICAO_TICKS && !this.entityData.get(DATA_FEIXE_SAINDO)) {
                this.entityData.set(DATA_FEIXE_SAINDO, true);
            }
            if (this.ticksFeixe == 0) {
                desligarFeixe(level);
            } else if ((segurar ? this.ticksFeixeExtra : this.ticksFeixe) % 4 == 0) {
                atualizarFeixe(level);
            }
        } else if (!descendo && !foraDaSuperficie && --this.proximoFeixe <= 0) {
            ligarFeixe(level, alvo);
        }

        // Com o observado numa caverna, a nave só paira e espera: sem efeitos nem sombras novas.
        if (foraDaSuperficie) return;

        // Efeitos nas sombras em volta do jogador
        if (--this.proximoEfeito <= 0) {
            this.proximoEfeito = 160 + this.random.nextInt(240);
            efeitoSombrio(level, alvo);
        }

        if (OvniConfig.SOMBRAS.get() && --this.proximaSombra <= 0) {
            this.proximaSombra = 120 + this.random.nextInt(200);
            if (this.random.nextFloat() < 0.5F) invocarSombraNoGrupo(alvo);
        }
    }

    /**
     * As sombras revezam entre o observado e quem estiver a até {@link #RAIO_GRUPO} blocos dele, com um
     * limite total para o grupo ({@code maximoSombrasTotal}) além do limite de cada jogador.
     * Público para os testes automáticos.
     */
    public void invocarSombraNoGrupo(ServerPlayer observado) {
        List<ServerPlayer> grupo = EventosOvni.grupo(observado);
        if (Sombras.contarGrupo(observado, grupo) >= OvniConfig.MAX_SOMBRAS_TOTAL.get()) return;
        ServerPlayer vez = grupo.get(Math.floorMod(this.vezDaSombra++, grupo.size()));
        Sombras.tentarInvocar(vez, false);
    }

    private void efeitoSombrio(ServerLevel level, ServerPlayer alvo) {
        efeitoSombrio(level, alvo, this.random.nextInt(3));
    }

    /**
     * 0 = Escuridão, 1 = apagar luzes, 2 = som de caverna. Com a nave perto ({@link #naveEmCima}), a Escuridão
     * vira o som: com ela, tudo além de ~14 blocos fica preto (com o Bliss, e sem shader pela neblina), e
     * embaixo da nave sobrava só um oval de chão no meio da tela. Público para os testes.
     */
    public void efeitoSombrio(ServerLevel level, ServerPlayer alvo, int escolha) {
        if (escolha == 0 && OvniConfig.ESCURIDAO.get() && !naveEmCima(alvo)) {
            alvo.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 0, false, false, false));
        } else if (escolha == 1 && OvniConfig.APAGAR_LUZES.get()) {
            Luzes.piscar(level, alvo.blockPosition(), 8, 14);
        } else {
            // Um som de caverna baixinho, perto do jogador
            double x = alvo.getX() + (this.random.nextDouble() - 0.5) * 12.0;
            double z = alvo.getZ() + (this.random.nextDouble() - 0.5) * 12.0;
            level.playSound(null, x, alvo.getY(), z, SoundEvents.AMBIENT_CAVE.value(),
                    SoundSource.AMBIENT, 0.7F, 0.6F + this.random.nextFloat() * 0.3F);
        }
    }

    private void atualizarFeixe(ServerLevel level) {
        int x = this.getBlockX();
        int z = this.getBlockZ();
        int chaoCentral = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        int base = chaoCentral;
        double raio = FormaOvni.RAIO_FEIXE_NO_CHAO;
        double topo = this.getY() + FormaOvni.Y_EMISSOR;
        List<BlockPos> pontos = new ArrayList<>();
        BlockPos.MutableBlockPos coluna = new BlockPos.MutableBlockPos();
        int alcance = Mth.ceil(raio);
        for (int dz = -alcance; dz <= alcance; dz += PASSO_LUZ_NO_CHAO) {
            for (int dx = -alcance; dx <= alcance; dx += PASSO_LUZ_NO_CHAO) {
                double rx = x + dx + 0.5 - this.getX();
                double rz = z + dz + 0.5 - this.getZ();
                if (rx * rx + rz * rz > raio * raio || !level.isLoaded(coluna.set(x + dx, this.getBlockY(), z + dz))) {
                    continue;
                }
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz);
                base = Math.min(base, y);
                if (y < topo) pontos.add(new BlockPos(x + dx, y, z + dz));
            }
        }
        // A malha alcança a parte mais baixa da mancha. O terreno oculta o restante do cone.
        this.entityData.set(DATA_CHAO_FEIXE, base);

        if (OvniConfig.LUZ_FEIXE.get()) {
            int limite = Math.min(Mth.floor(topo) - 3, level.getMaxBuildHeight() - 1);
            for (int y = chaoCentral + 8; y <= limite; y += 12) {
                pontos.add(new BlockPos(x, y, z));
            }
            // A luz acende e apaga junto com a entrada e a saída suaves do feixe.
            float forca = RegrasFeixe.forca(this.duracaoFeixe - this.ticksFeixe, this.ticksFeixe);
            Luzes.luzDoFeixe(level, this.getUUID(), pontos, RegrasFeixe.nivelDaLuz(forca), 20);
        } else {
            Luzes.apagarLuzDoFeixe(level.getServer(), this.getUUID());
        }
    }

    /**
     * Início da ida embora: ~1,5 s de carga (luzes e zumbido sobem, o casco inclina), depois o disparo.
     */
    // ------------------------------------------------------------------
    // Casco: ninguém entra na nave
    // ------------------------------------------------------------------

    /**
     * Distância 3D da caixa do jogador até o casco, que aqui é um cilindro achatado do tamanho da nave
     * (raio {@code RAIO_MAXIMO}, até as pontas das lâminas; da ponta das estruturas penduradas ao topo).
     * 0 se ele estiver dentro. Público para os testes.
     */
    public double distanciaAoCasco(Entity e) {
        double dx = e.getX() - this.getX();
        double dz = e.getZ() - this.getZ();
        double fora = Math.max(0.0, Math.sqrt(dx * dx + dz * dz) - FormaOvni.RAIO_MAXIMO);
        double baixo = this.getY();
        double cima = this.getY() + FormaOvni.ALTURA;
        double dy = Math.max(0.0, Math.max(baixo - (e.getY() + e.getBbHeight()), e.getY() - cima));
        return Math.sqrt(fora * fora + dy * dy);
    }

    /**
     * A cada tick, para cada jogador do mundo (menos espectadores): quem está dentro do casco é tirado na hora,
     * em qualquer fase. Observando normalmente, se alguém chegar a menos de {@link #DISTANCIA_FUGA_CASCO}
     * blocos do casco, ela foge. No /ovni perto (que não foge), o campo de força empurra quem chegar a
     * menos de {@link #RAIO_CAMPO_DE_FORCA}. Verdadeiro se começou a fuga.
     */
    private boolean protegerCasco(ServerLevel level, @Nullable Player alvo) {
        boolean observando = this.estado == OBSERVANDO;
        boolean perto = observando && this.ticksPerto > 0;
        boolean fugir = false;
        for (ServerPlayer jogador : level.players()) {
            if (jogador.isSpectator() || !jogador.isAlive()) continue;
            double d = distanciaAoCasco(jogador);
            if (d <= 0.0) {
                tirarDeDentro(level, jogador);
                d = distanciaAoCasco(jogador);
            }
            if (!observando) continue;
            if (perto) {
                if (d < RAIO_CAMPO_DE_FORCA) empurrar(level, jogador, d);
            } else if (d < DISTANCIA_FUGA_CASCO) {
                fugir = true;
            }
        }
        if (fugir) {
            comecarFuga(level, alvo);
            return true;
        }
        return false;
    }

    /** Ponto do casco (cilindro) mais perto do centro do jogador. */
    private Vec3 pontoDoCascoMaisPerto(Entity e) {
        double dx = e.getX() - this.getX();
        double dz = e.getZ() - this.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        double k = h > FormaOvni.RAIO_MAXIMO ? FormaOvni.RAIO_MAXIMO / h : 1.0;
        double y = Mth.clamp(e.getY() + e.getBbHeight() * 0.5, this.getY(), this.getY() + FormaOvni.ALTURA);
        return new Vec3(this.getX() + dx * k, y, this.getZ() + dz * k);
    }

    /**
     * Campo de força do /ovni perto: empurra para fora, devagar (0,08 a 0,25 bloco por tick, mais forte quanto
     * mais perto), sem dano. No ar, Queda Lenta. Faz um som grave e solta faíscas entre o jogador e o casco.
     */
    private void empurrar(ServerLevel level, ServerPlayer jogador, double d) {
        Vec3 centro = jogador.position().add(0.0, jogador.getBbHeight() * 0.5, 0.0);
        Vec3 para = centro.subtract(pontoDoCascoMaisPerto(jogador));
        if (para.lengthSqr() < 1.0E-6) return;
        Vec3 fora = para.normalize();
        double forca = 0.08 + 0.17 * (1.0 - d / RAIO_CAMPO_DE_FORCA);
        Vec3 v = jogador.getDeltaMovement();
        double aoLongo = v.dot(fora);
        if (aoLongo < forca) {
            jogador.setDeltaMovement(v.add(fora.scale(forca - aoLongo)));
            jogador.hurtMarked = true; // manda a velocidade para o cliente, como num empurrão
        }
        if (!jogador.onGround()) {
            jogador.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, false, false, false));
        }
        if (this.tickCount % 4 == 0) {
            Vec3 faisca = centro.subtract(fora.scale(1.5));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, faisca.x, faisca.y, faisca.z, 6, 0.8, 0.8, 0.8, 0.05);
            level.sendParticles(ParticleTypes.END_ROD, faisca.x, faisca.y, faisca.z, 2, 0.6, 0.6, 0.6, 0.01);
        }
        if (this.tickCount % 20 == 0) {
            level.playSound(null, jogador.getX(), jogador.getY(), jogador.getZ(), SoundEvents.BEACON_POWER_SELECT,
                    SoundSource.HOSTILE, 0.8F, 0.5F);
        }
    }

    /**
     * Quem está dentro do casco sai na hora pelo caminho mais curto: por baixo, por cima ou pela borda, com
     * uma folga. Queda Lenta se ficar no ar.
     */
    private void tirarDeDentro(ServerLevel level, ServerPlayer jogador) {
        double baixo = this.getY();
        double cima = this.getY() + FormaOvni.ALTURA;
        double dx = jogador.getX() - this.getX();
        double dz = jogador.getZ() - this.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        double porBaixo = jogador.getY() + jogador.getBbHeight() - baixo + 2.0;
        double porCima = cima - jogador.getY() + 2.0;
        double pelaBorda = FormaOvni.RAIO_MAXIMO - h + 2.0;
        double x = jogador.getX();
        double y = jogador.getY();
        double z = jogador.getZ();
        if (porBaixo <= porCima && porBaixo <= pelaBorda) {
            y = baixo - jogador.getBbHeight() - 2.0;
        } else if (porCima <= pelaBorda) {
            y = cima + 2.0;
        } else {
            double ux = h > 1.0E-3 ? dx / h : 1.0;
            double uz = h > 1.0E-3 ? dz / h : 0.0;
            x = this.getX() + ux * (FormaOvni.RAIO_MAXIMO + 2.0);
            z = this.getZ() + uz * (FormaOvni.RAIO_MAXIMO + 2.0);
        }
        jogador.teleportTo(x, y, z);
        jogador.setDeltaMovement(Vec3.ZERO);
        jogador.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false, false));
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y + 1.0, z, 20, 0.6, 0.8, 0.6, 0.1);
        level.playSound(null, x, y, z, SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.0F, 0.5F);
    }

    private void comecarFuga(ServerLevel level, @Nullable Player alvo) {
        this.estado = CARREGANDO;
        this.entityData.set(DATA_OBSERVANDO, false);
        this.entityData.set(DATA_CHEGANDO, false);
        desligarFeixe(level);
        // Provas de que ela passou: onde o feixe bateu fica um círculo queimado no chão.
        if (OvniConfig.MARCAS.get()) {
            for (BlockPos centro : this.ondeOFeixeBateu) {
                MarcasNoChao.criar(level, centro, OvniConfig.RAIO_MARCA.get(), MarcasNoChao.sortearDesenho(this.random));
            }
        }
        this.ondeOFeixeBateu.clear();
        this.ticksCarga = 0;
        Vec3 longe = new Vec3(this.random.nextDouble() - 0.5, 0.0, this.random.nextDouble() - 0.5);
        if (alvo != null) longe = new Vec3(this.getX() - alvo.getX(), 0.0, this.getZ() - alvo.getZ());
        longe = longe.lengthSqr() > 1.0E-4 ? longe.normalize() : new Vec3(1.0, 0.0, 0.0);
        // Diagonal bem inclinada para cima: a nave continua rastreada pelo cliente até sumir.
        this.direcaoFuga = longe.scale(parteHorizontalDaFuga(level, alvo)).add(0.0, 1.0, 0.0).normalize();
        this.entityData.set(DATA_RUMO_FUGA, (float) Math.atan2(longe.z, longe.x));
        this.entityData.set(DATA_FASE, FASE_CARREGANDO);
    }

    /**
     * Quanto a fuga anda na horizontal para cada bloco na vertical. No máximo {@link #FUGA_HORIZONTAL}, e menos
     * se a nave fosse sair do alcance de rastreio e de simulação do servidor ({@link #limiteHorizontal}) antes de
     * sumir: lá o cliente a perderia no meio do caminho e o servidor a deixaria parada. Com 10 chunks e a nave a
     * 140 blocos, ela sobe quase reto.
     */
    private double parteHorizontalDaFuga(ServerLevel level, @Nullable Player alvo) {
        double limite = limiteHorizontal(level);
        if (alvo == null || limite == Double.MAX_VALUE) return FUGA_HORIZONTAL;
        double sobra = limite - Math.hypot(this.getX() - alvo.getX(), this.getZ() - alvo.getZ());
        // Fração horizontal do caminho: k / sqrt(1 + k²) vezes DISTANCIA_SUMIR tem de caber na sobra.
        double s = Mth.clamp(sobra / DISTANCIA_SUMIR, 0.0, 0.99);
        return Math.min(FUGA_HORIZONTAL, s / Math.sqrt(1.0 - s * s));
    }

    private void tickCarga(ServerLevel level, @Nullable Player alvo) {
        float t = this.ticksCarga / (float) DURACAO_CARGA;
        if (alvo != null) {
            // Carga subindo de tom em camadas, com o motor da âncora por baixo.
            if (this.ticksCarga % 4 == 0) {
                Visao.somNaDirecao(level, alvo, this.position(), ModSons.CARGA.get(), 0.7F + 0.3F * t, 0.6F + 1.4F * t);
            }
            if (this.ticksCarga % 8 == 0) {
                Visao.somNaDirecao(level, alvo, this.position(), ModSons.MOTOR.get(), 0.6F + 0.4F * t, 0.5F + 1.1F * t);
            }
        }
        // Sobe devagar, proporcional ao tamanho (~3 blocos em 1,5 s).
        this.setPos(this.getX(), this.getY() + (0.02 + 0.06 * t) * FormaOvni.ESCALA, this.getZ());
        this.setDeltaMovement(Vec3.ZERO);

        if (++this.ticksCarga >= DURACAO_CARGA) {
            this.estado = FUGINDO;
            this.ticksFuga = 0;
            this.percorrido = 0.0;
            this.velocidadeFuga = 0.6;
            this.entityData.set(DATA_FASE, FASE_DISPARANDO);
            if (alvo != null) {
                Visao.somNaDirecao(level, alvo, this.position(), ModSons.DISPARO.get(), 1.0F, 1.6F);
                Visao.somNaDirecao(level, alvo, this.position(), ModSons.DISPARO_ECO.get(), 0.8F, 2.0F);
            }
        }
    }

    private void tickFuga(ServerLevel level) {
        this.ticksFuga++;
        this.velocidadeFuga = Math.min(this.velocidadeFuga * 1.32, VELOCIDADE_MAXIMA);
        this.percorrido += this.velocidadeFuga;
        Vec3 p = this.position().add(this.direcaoFuga.scale(this.velocidadeFuga));
        this.setPos(p.x, p.y, p.z);
        this.setDeltaMovement(Vec3.ZERO);

        if (this.percorrido >= DISTANCIA_SUMIR || this.ticksFuga > 60) {
            // Some no céu: os clientes por perto desenham o brilhinho e tocam o "ting" neste ponto.
            // Só para quem tem o canal do mod (um jogador sem ele, como os jogadores falsos dos testes,
            // derrubaria o servidor com "Payload may not be sent to the client").
            BrilhoPayload brilho = new BrilhoPayload(p);
            for (ServerPlayer jogador : level.players()) {
                if (jogador.distanceToSqr(p) <= 768.0 * 768.0 && jogador.connection.hasChannel(BrilhoPayload.TIPO)) {
                    PacketDistributor.sendToPlayer(jogador, brilho);
                }
            }
            this.discard();
        }
    }

    @Override
    public void remove(RemovalReason motivo) {
        // Sumiu de qualquer jeito (fugiu, /ovni sumir, chunk descarregou): tira a luz do feixe
        if (this.level() instanceof ServerLevel level) {
            Luzes.apagarLuzDoFeixe(level.getServer(), this.getUUID());
            this.abducao.soltarTodos(level);
        }
        super.remove(motivo);
    }

    // ---------- Desenho: ele é enorme, não pode sumir por culling ----------

    /**
     * Inclui a inclinação do casco na carga (as pontas sobem ou descem ~17 blocos) e a coluna
     * inteira, mesmo quando só o chão está na tela.
     */
    @Override
    public AABB getBoundingBoxForCulling() {
        AABB casco = this.getBoundingBox().inflate(1.0, FormaOvni.RAIO_MAXIMO * 0.18 + 2.0, 1.0);
        // No cliente, o feixe ainda aparece na saída suave, depois de o servidor desligar.
        int chao = this.level().isClientSide() ? this.chaoVisivel : chaoDoFeixe();
        return chao != FEIXE_DESLIGADO ? casco.setMinY(Math.min(casco.minY, chao)) : casco;
    }

    /** Sempre desenha, a qualquer distância (desde que o servidor esteja mandando ele para o cliente). */
    @Override
    public boolean shouldRenderAtSqrDistance(double distancia) {
        return true;
    }

    // ---------- Ajustes para ele não interagir com o mundo ----------

    /**
     * O casco voa sem física. Evita varrer dezenas de milhares de blocos com o hitbox gigante.
     */
    @Override
    protected boolean updateInWaterStateAndDoFluidPushing() {
        return false;
    }

    @Override
    protected void checkInsideBlocks() {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public void checkDespawn() {
        // O próprio OVNI decide quando vai embora
    }

    @Override
    public boolean removeWhenFarAway(double distancia) {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        // Não fica salvo no mundo: ao recarregar, ele já foi embora
        return false;
    }
}
