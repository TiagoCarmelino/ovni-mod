package com.tiago.ovni.cliente;

import com.tiago.ovni.ModEntidades;
import com.tiago.ovni.ModParticulas;
import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.OvniMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/** Parte do mod que só roda no cliente (desenho das entidades, efeitos de tela e tela de config). */
@Mod(value = OvniMod.MODID, dist = Dist.CLIENT)
public class OvniClient {
    public OvniClient(IEventBus modBus, ModContainer container) {
        // Config dos efeitos visuais: config/ovni-client.toml
        container.registerConfig(ModConfig.Type.CLIENT, OvniConfig.CLIENT_SPEC);

        // Botão "Config" na lista de mods
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> {
            e.registerEntityRenderer(ModEntidades.OVNI.get(), OvniRenderer::new);
            e.registerEntityRenderer(ModEntidades.SOMBRA.get(), SombraRenderer::new);
        });

        // Efeitos do cliente (neblina e tremor da câmera)
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, EfeitosCliente::tick);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.RenderFog.class, EfeitosCliente::neblina);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, EfeitosCliente::corDaNeblina);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, EfeitosCliente::tremorCamera);
        // Zumbido em loop e sinal distante enquanto a nave observa (o "travou" vem do servidor)
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, SonsNave::tick);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, DentroDoFeixeCliente::tick);
        // Grão de luz do feixe (pontinho suave que sobe)
        modBus.addListener(RegisterParticleProvidersEvent.class,
                e -> e.registerSpriteSet(ModParticulas.GRAO_FEIXE.get(), GraoFeixe.Provider::new));
        // A vinheta do vanilla (a "tela preta com um oval") nem é desenhada: veja mixin/GuiMixin.

        // Rastro do disparo e brilhinho onde a nave some (camada da GUI, imune aos shaders)
        modBus.addListener(RegisterGuiLayersEvent.class, EfeitosFuga::registrarCamada);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, EfeitosFuga::tick);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, EfeitosFuga::capturarCamera);
    }
}
