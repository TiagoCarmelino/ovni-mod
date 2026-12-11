package com.tiago.ovni.cliente;

import com.tiago.ovni.OvniConfig;
import com.tiago.ovni.OvniMod;
import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Consulta a API do Iris por reflexão. O mod funciona normalmente sem o Iris instalado. */
final class Shaders {
    private static final MethodHandle EM_USO;
    private static final MethodHandle PASSE_DE_SOMBRA;

    static {
        MethodHandle emUso = null;
        MethodHandle sombra = null;
        if (ModList.get().isLoaded("iris")) {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object instancia = api.getMethod("getInstance").invoke(null);
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                MethodType tipo = MethodType.methodType(boolean.class);
                emUso = lookup.findVirtual(api, "isShaderPackInUse", tipo).bindTo(instancia);
                sombra = lookup.findVirtual(api, "isRenderingShadowPass", tipo).bindTo(instancia);
            } catch (ReflectiveOperationException | LinkageError e) {
                OvniMod.LOGGER.warn("Não consegui consultar a API do Iris; o feixe usa o modo sem shaders.", e);
                emUso = null;
                sombra = null;
            }
        }
        EM_USO = emUso;
        PASSE_DE_SOMBRA = sombra;
    }

    private Shaders() {}

    /** Se um shader pack do Iris está ativo agora. */
    static boolean shaderAtivo() {
        return chamar(EM_USO);
    }

    /** Se o Iris está desenhando o mapa de sombras (o feixe não deve projetar sombra). */
    static boolean passeDeSombra() {
        return chamar(PASSE_DE_SOMBRA);
    }

    static boolean feixeCompativel() {
        return switch (OvniConfig.FEIXE_COMPATIVEL.get()) {
            case LIGADO -> true;
            case DESLIGADO -> false;
            case AUTOMATICO -> shaderAtivo();
        };
    }

    private static boolean chamar(MethodHandle metodo) {
        if (metodo == null) return false;
        try {
            return (boolean) metodo.invokeExact();
        } catch (Throwable e) {
            return false;
        }
    }
}
