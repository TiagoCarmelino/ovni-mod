package com.tiago.ovni.cliente;

import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.OvniMod;
import com.tiago.ovni.entidade.FormaOvni;
import com.tiago.ovni.entidade.OvniEntity;
import com.tiago.ovni.entidade.SombraEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Efeitos do cliente enquanto o OVNI observa o jogador local:
 * <ul>
 *   <li>neblina mais fechada e arroxeada (eventos de neblina);</li>
 *   <li>tremidinha da câmera quando uma sombra está perto e enquanto a nave desce.</li>
 * </ul>
 * Nenhuma camada de tela daqui escurece nada: a vinheta roxa, o escuro embaixo da nave e o pulso vermelho
 * das sombras saíram em 14/12/2026, e a vinheta do próprio Minecraft fica sempre desligada
 * ({@link #semVinhetaDoVanilla}). Nada aqui usa post-processing do vanilla, então funciona junto com shaders do Iris.
 * Tudo entra e sai suavemente: as intensidades vão de 0 a 1 aos poucos.
 */
public final class EfeitosCliente {
    /** Distância (blocos) em que uma sombra começa a fazer a câmera tremer. */
    private static final double RAIO_SOMBRA = 8.0;

    // Intensidades suavizadas (valor do tick anterior e do atual, para interpolar entre frames)
    private static float observado, observadoAntes;
    private static float sombra, sombraAntes;
    private static float feixe, feixeAntes;
    /** Enquanto a nave desce das nuvens (tremor da câmera). */
    private static float chegada, chegadaAntes;
    /** Distância até o OVNI que está observando (para a neblina não esconder ele). */
    private static float distanciaOvni = 64.0F;

    /** Últimos valores de neblina e cor que o mod aplicou, só para o log de depuração. */
    private static final float[] NEBLINA_ANTES = new float[2];
    private static final float[] NEBLINA_DEPOIS = new float[2];
    private static final float[] COR_ANTES = new float[3];
    private static final float[] COR_DEPOIS = new float[3];

    private EfeitosCliente() {}

    // ------------------------------------------------------------------
    // Estado (a cada tick do cliente)
    // ------------------------------------------------------------------

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        observadoAntes = observado;
        sombraAntes = sombra;
        feixeAntes = feixe;
        chegadaAntes = chegada;

        LocalPlayer jogador = mc.player;
        if (mc.level == null || jogador == null) {
            observado = observadoAntes = sombra = sombraAntes = feixe = feixeAntes = 0.0F;
            chegada = chegadaAntes = 0.0F;
            return;
        }
        if (mc.isPaused()) return;

        float alvoObservado = 0.0F;
        float alvoSombra = 0.0F;
        float alvoFeixe = 0.0F;
        float alvoChegada = 0.0F;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof OvniEntity ovni && ovni.isAlive()) {
                // Força total para o observado; mais fraca para quem está a até 64 blocos dele
                float peso = pesoDoGrupo(mc, jogador, ovni);
                if (peso <= 0.0F || peso < alvoObservado) continue;
                alvoObservado = peso;
                distanciaOvni = jogador.distanceTo(ovni);
                alvoFeixe = ovni.soltandoFeixe() ? peso : 0.0F;
                alvoChegada = ovni.chegando() ? peso : 0.0F;
            } else if (e instanceof SombraEntity s && s.isAlive()) {
                double d = jogador.distanceTo(s);
                if (d < RAIO_SOMBRA) {
                    alvoSombra = Math.max(alvoSombra, (float) (1.0 - d / RAIO_SOMBRA));
                }
            }
        }

        if (OvniConfig.LOG.get() && mc.level.getGameTime() % 100L == 0L) registrar(mc, jogador);

        // Entra devagar (~3 s) e sai um pouco mais rápido (~2 s)
        observado = aproximar(observado, alvoObservado, 1.0F / 60.0F, 1.0F / 40.0F);
        sombra = aproximar(sombra, alvoSombra, 0.05F, 0.03F);
        // A neblina recua rápido quando o feixe liga (~0,5 s) e volta devagar depois (~2 s)
        feixe = aproximar(feixe, alvoFeixe, 0.1F, 0.025F);
        // O tremor começa em ~1 s e some em ~1,5 s depois que ela para
        chegada = aproximar(chegada, alvoChegada, 0.05F, 0.035F);
    }

    /**
     * Quanto os efeitos desta nave valem para o jogador: 1 se ele é o observado,
     * {@code efeitosParaOGrupo} se o observado está a até 64 blocos dele, 0 caso contrário.
     */
    private static float pesoDoGrupo(Minecraft mc, LocalPlayer jogador, OvniEntity ovni) {
        if (!ovni.ativa()) return 0.0F;
        if (ovni.observando(jogador)) return 1.0F;
        java.util.UUID id = ovni.alvoId();
        if (id == null) return 0.0F;
        Player alvo = mc.level.getPlayerByUUID(id);
        if (alvo == null || alvo.distanceToSqr(jogador) > OvniEntity.RAIO_GRUPO * OvniEntity.RAIO_GRUPO) return 0.0F;
        return OvniConfig.FORCA_GRUPO.get().floatValue();
    }

    private static float chegada(float partialTick) {
        return Mth.lerp(partialTick, chegadaAntes, chegada);
    }

    private static float aproximar(float atual, float alvo, float subida, float descida) {
        if (atual < alvo) return Math.min(alvo, atual + subida);
        return Math.max(alvo, atual - descida);
    }

    private static float observado(float partialTick) {
        return Mth.lerp(partialTick, observadoAntes, observado);
    }

    private static float sombra(float partialTick) {
        return Mth.lerp(partialTick, sombraAntes, sombra);
    }

    /** Batida dupla do coração (tum-tum), com período de 1 segundo, de 0 a 1 (tranco da câmera). */
    private static float batida(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 0.0F;
        float t = ((mc.level.getGameTime() % 20L) + partialTick) / 20.0F;
        float primeira = Math.max(0.0F, 1.0F - t * 6.0F);
        float segunda = Math.max(0.0F, 1.0F - Math.abs(t - 0.22F) * 7.0F) * 0.6F;
        return Math.max(primeira, segunda);
    }

    // ------------------------------------------------------------------
    // Vinheta do vanilla: sempre desligada
    // ------------------------------------------------------------------

    /**
     * Antes da camada do vanilla com a vinheta ({@code CAMERA_OVERLAYS}), a força dela vai a
     * {@link CamadasTela#VINHETA_VANILLA} (0) em todo quadro, com ou sem OVNI. Com 0, o vanilla multiplica a tela
     * por 1 e nada escurece. O {@code updateVignetteBrightness} do vanilla puxa o valor de volta 1% por tick, mas
     * ele é zerado de novo antes de cada desenho, então a vinheta nunca aparece. Só o aviso vermelho da borda
     * do mundo, que usa outra conta, continua.
     */
    static void semVinhetaDoVanilla(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.CAMERA_OVERLAYS)) {
            Minecraft.getInstance().gui.vignetteBrightness = CamadasTela.VINHETA_VANILLA;
        }
    }

    // ------------------------------------------------------------------
    // Neblina
    // ------------------------------------------------------------------

    static void neblina(ViewportEvent.RenderFog event) {
        if (!OvniConfig.NEBLINA.get() || !OvniConfig.NEBLINA_DISTANCIA.get()) return;
        float i = observado((float) event.getPartialTick()) * forcaNeblina();
        if (i <= 0.001F) return;
        // Debaixo d'água, na lava e na neve fofa a neblina já é própria: não mexe
        if (event.getType() != FogType.NONE) return;

        float perto = event.getNearPlaneDistance();
        float longe = event.getFarPlaneDistance();
        float novoPerto;
        float novoLonge;

        if (event.getMode() == FogRenderer.FogMode.FOG_TERRAIN) {
            // Fecha a neblina, mas ela só termina além da borda mais distante da nave:
            // o disco inteiro continua visível, só um pouco apagado.
            float alvoLonge = Math.max(48.0F, distanciaOvni + FormaOvni.RAIO_MAXIMO + 40.0F);
            // Enquanto o feixe está ligado, o começo da neblina vai até perto do OVNI,
            // para a coluna de luz aparecer inteira mesmo lá longe
            float f = Mth.lerp((float) event.getPartialTick(), feixeAntes, feixe);
            float alvoPerto = Mth.lerp(f, distanciaOvni * 0.5F, distanciaOvni * 0.8F);
            novoLonge = Mth.lerp(i, longe, Math.min(longe, alvoLonge));
            novoPerto = Mth.lerp(i, perto, Math.min(perto, alvoPerto));
        } else {
            // Céu: puxa mais a cor da neblina para o céu, deixando ele escuro e arroxeado.
            float quanto = Math.min(1.0F, i * 0.6F);
            novoLonge = Mth.lerp(quanto, longe, longe * 0.35F);
            novoPerto = Math.min(perto, novoLonge * 0.5F);
        }

        if (event.getMode() == FogRenderer.FogMode.FOG_TERRAIN) {
            NEBLINA_ANTES[0] = perto;
            NEBLINA_ANTES[1] = longe;
            NEBLINA_DEPOIS[0] = novoPerto;
            NEBLINA_DEPOIS[1] = novoLonge;
        }
        event.setFarPlaneDistance(novoLonge);
        event.setNearPlaneDistance(novoPerto);
        event.setCanceled(true); // No NeoForge, a mudança só vale se o evento for cancelado
    }

    /**
     * Com um shader do Iris ativo, a neblina do mod fecha bem menos: o shader (o Bliss, por exemplo)
     * já tem a dele, e somar as duas apagava a nave à noite. Vale só para a distância, não para a cor.
     */
    private static float forcaNeblina() {
        return Shaders.shaderAtivo() ? 0.3F : 1.0F;
    }

    static void corDaNeblina(ViewportEvent.ComputeFogColor event) {
        if (!OvniConfig.NEBLINA.get() || !OvniConfig.NEBLINA_COR.get()) return;
        // Debaixo d'água, na lava e na neve fofa a cor da neblina é própria (a da água é verde em alguns biomas).
        if (event.getCamera().getFluidInCamera() != FogType.NONE) return;
        // A cor não é enfraquecida com shader (só a distância é). O Bliss nem lê a cor da neblina do jogo
        // (fogColor): o verde que aparece com ele provavelmente vem da exposição automática + efeito Purkinje do shader.
        float i = observado((float) event.getPartialTick()) * 0.8F;
        if (i <= 0.001F) return;
        COR_ANTES[0] = event.getRed();
        COR_ANTES[1] = event.getGreen();
        COR_ANTES[2] = event.getBlue();
        // Roxo bem escuro
        event.setRed(Mth.lerp(i, event.getRed(), 0.07F));
        event.setGreen(Mth.lerp(i, event.getGreen(), 0.02F));
        event.setBlue(Mth.lerp(i, event.getBlue(), 0.11F));
        COR_DEPOIS[0] = event.getRed();
        COR_DEPOIS[1] = event.getGreen();
        COR_DEPOIS[2] = event.getBlue();
    }

    // ------------------------------------------------------------------
    // Log de depuração (opção logDepuracao)
    // ------------------------------------------------------------------

    /**
     * Uma linha por OVNI e uma de estado geral, para cruzar com o que aparece na tela: efeitos do jogador
     * (Escuridão, Visão noturna...), luz no chão, blocos de luz do feixe por perto, neblina e opções.
     */
    private static void registrar(Minecraft mc, LocalPlayer jogador) {
        boolean algum = false;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof OvniEntity ovni)) continue;
            algum = true;
            OvniMod.LOGGER.info("[OVNI depuração] nave a {} blocos, fase {}, observando {}, feixe {}, chegando {}",
                    Math.round(jogador.distanceTo(ovni)), ovni.fase(), ovni.observando(jogador), ovni.soltandoFeixe(),
                    ovni.chegando());
            // Tamanho aparente: largura angular do disco e quanto ele ocupa da largura da tela com o FOV do jogador.
            double distancia = jogador.getEyePosition().distanceTo(ovni.position().add(0.0, FormaOvni.Y_EMISSOR, 0.0));
            double meioAngulo = Math.atan(FormaOvni.RAIO_MAXIMO / Math.max(1.0, distancia));
            int fov = mc.options.fov().get();
            double proporcao = (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
            double meiaLargura = Math.tan(Math.toRadians(fov * 0.5)) * proporcao;
            OvniMod.LOGGER.info("[OVNI depuração] disco de {} blocos: {}° de largura, ~{}% da largura da tela (FOV {}°, {}° na horizontal)",
                    Math.round(FormaOvni.DIAMETRO), Math.round(Math.toDegrees(2.0 * meioAngulo)),
                    Math.round(100.0 * Math.min(1.0, Math.tan(meioAngulo) / meiaLargura)), fov,
                    Math.round(Math.toDegrees(2.0 * Math.atan(meiaLargura))));
        }
        if (!algum) return;

        StringBuilder efeitos = new StringBuilder();
        for (MobEffectInstance efeito : jogador.getActiveEffects()) {
            if (!efeitos.isEmpty()) efeitos.append(", ");
            efeitos.append(BuiltInRegistries.MOB_EFFECT.getKey(efeito.getEffect().value())).append(' ')
                    .append(efeito.getDuration() / 20).append('s');
        }
        BlockPos pe = jogador.blockPosition();
        int luzes = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -12; dx <= 12; dx++) {
            for (int dy = -6; dy <= 12; dy++) {
                for (int dz = -12; dz <= 12; dz++) {
                    if (mc.level.getBlockState(p.setWithOffset(pe, dx, dy, dz)).is(Blocks.LIGHT)) luzes++;
                }
            }
        }
        OvniMod.LOGGER.info("[OVNI depuração] shader {}, observado {}, sombra {}, feixe {}, hora {}, gama {}",
                Shaders.shaderAtivo(), String.format("%.2f", observado), String.format("%.2f", sombra),
                String.format("%.2f", feixe), mc.level.getDayTime() % 24000L, mc.options.gamma().get());
        OvniMod.LOGGER.info("[OVNI depuração] efeitos: [{}]; luz no pé: bloco {} céu {}; blocos minecraft:light a 12 blocos: {}",
                efeitos, mc.level.getBrightness(LightLayer.BLOCK, pe), mc.level.getBrightness(LightLayer.SKY, pe), luzes);
        // Tudo o que ainda pode escurecer a tela. As camadas do mod não escurecem nada (só clareiam).
        OvniMod.LOGGER.info("[OVNI depuração] escurecer a tela: camadas do mod nenhuma (só clareiam); vinheta do vanilla "
                        + "força {} (sempre 0 antes do desenho); Escuridão {} (fator {}; com o Bliss deixa preto o que "
                        + "está a mais de ~14 blocos, sem shader a neblina fecha em ~15), Cegueira {}; neblina da nave: {}",
                String.format("%.2f", mc.gui.vignetteBrightness),
                jogador.hasEffect(MobEffects.DARKNESS) ? "ATIVA" : "não",
                String.format("%.2f", fatorEscuridao(jogador)),
                jogador.hasEffect(MobEffects.BLINDNESS) ? "ATIVA" : "não", TiposNave.estado());
        OvniMod.LOGGER.info("[OVNI depuração] neblina do terreno {}-{} -> {}-{}; cor {} -> {} (o Bliss ignora as duas)",
                Math.round(NEBLINA_ANTES[0]), Math.round(NEBLINA_ANTES[1]), Math.round(NEBLINA_DEPOIS[0]),
                Math.round(NEBLINA_DEPOIS[1]), rgb(COR_ANTES), rgb(COR_DEPOIS));
        OvniMod.LOGGER.info("[OVNI depuração] opções: neblina {}, neblinaDistancia {}, neblinaCor {}, "
                        + "luzesDaNave {}, luzesNaTela {}, sombraDaNaveComShader {}",
                OvniConfig.NEBLINA.get(), OvniConfig.NEBLINA_DISTANCIA.get(), OvniConfig.NEBLINA_COR.get(),
                OvniConfig.LUZES_DA_NAVE.get(), OvniConfig.LUZES_NA_TELA.get(), OvniConfig.SOMBRA_COM_SHADER.get());
    }

    private static String rgb(float[] c) {
        return String.format("(%.2f, %.2f, %.2f)", c[0], c[1], c[2]);
    }

    /** Força da Escuridão agora (0 a 1), a mesma que o jogo usa para escurecer a luz e fechar a neblina. */
    private static float fatorEscuridao(LocalPlayer jogador) {
        MobEffectInstance efeito = jogador.getEffect(MobEffects.DARKNESS);
        return efeito != null ? efeito.getBlendFactor(jogador, 1.0F) : 0.0F;
    }

    // ------------------------------------------------------------------
    // Câmera
    // ------------------------------------------------------------------

    static void tremorCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = (float) event.getPartialTick();
        float t = mc.level.getGameTime() + pt;

        // Sombra perto: tremidinha contínua bem fraca + um tranco leve em cada batida do coração (no máximo ~0,8 grau)
        float s = OvniConfig.TREMOR_CAMERA.get() ? sombra(pt) : 0.0F;
        if (s > 0.001F) {
            float tremor = (Mth.sin(t * 1.7F) * 0.6F + Mth.sin(t * 3.1F) * 0.4F) * 0.35F;
            float tranco = batida(pt) * 0.45F;
            event.setRoll(event.getRoll() + (tremor + tranco) * s);
            event.setPitch(event.getPitch() + Mth.sin(t * 2.3F) * 0.2F * s);
        }

        // Nave descendo: ronco grave e lento, como algo muito pesado passando por cima (no máximo ~0,6 grau)
        float c = OvniConfig.TREMOR_CHEGADA.get() ? chegada(pt) : 0.0F;
        if (c > 0.001F) {
            float ronco = Mth.sin(t * 0.9F) * 0.35F + Mth.sin(t * 2.7F) * 0.15F + Mth.sin(t * 5.3F) * 0.08F;
            event.setRoll(event.getRoll() + ronco * c);
            event.setPitch(event.getPitch() + (Mth.sin(t * 1.3F + 0.7F) * 0.25F + Mth.sin(t * 4.1F) * 0.06F) * c);
            event.setYaw(event.getYaw() + Mth.sin(t * 0.7F + 2.1F) * 0.12F * c);
        }
    }
}
