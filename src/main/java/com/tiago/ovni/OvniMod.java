package com.tiago.ovni;

import com.mojang.logging.LogUtils;
import com.tiago.ovni.bloco.ModBlocos;
import com.tiago.ovni.entidade.Abducao;
import com.tiago.ovni.evento.ComandoOvni;
import com.tiago.ovni.evento.EventosOvni;
import com.tiago.ovni.evento.Luzes;
import com.tiago.ovni.rede.BrilhoPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Classe principal do mod "OVNI - O Observador".
 *
 * Um OVNI aparece do nada à noite, fica parado de longe observando o jogador
 * e, enquanto está lá, mexe com as sombras: apaga tochas, causa escuridão e
 * faz aparecer figuras de sombra que somem quando você olha pra elas.
 */
@Mod(OvniMod.MODID)
public class OvniMod {
    public static final String MODID = "ovni";
    public static final Logger LOGGER = LogUtils.getLogger();

    public OvniMod(IEventBus modBus, ModContainer container) {
        // Registros (blocos e entidades) e atributos
        ModBlocos.BLOCOS.register(modBus);
        ModEntidades.ENTIDADES.register(modBus);
        ModSons.SONS.register(modBus);
        ModParticulas.PARTICULAS.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, ModEntidades::registrarAtributos);

        // Rede: o servidor avisa o cliente onde a nave sumiu. O cliente desenha o brilhinho.
        // A lambda só carrega a classe do cliente quando o pacote chega (nunca num servidor dedicado).
        modBus.addListener(RegisterPayloadHandlersEvent.class, e -> e.registrar("1")
                .playToClient(BrilhoPayload.TIPO, BrilhoPayload.CODEC,
                        (payload, contexto) -> com.tiago.ovni.cliente.EfeitosFuga.receberBrilho(payload)));

        // Arquivo de configuração: config/ovni-common.toml
        container.registerConfig(ModConfig.Type.COMMON, OvniConfig.SPEC);

        // Eventos do jogo
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, EventosOvni::aCadaTick);
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, ComandoOvni::registrar);
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, Abducao::aoEntrarNoMundo);
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> Luzes.restaurarTudo(e.getServer()));
    }

    public static ResourceLocation id(String caminho) {
        return ResourceLocation.fromNamespaceAndPath(MODID, caminho);
    }
}
