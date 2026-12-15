package com.tiago.ovni.mixin;

import com.tiago.ovni.cliente.CamadasTela;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A vinheta escura do Minecraft nunca é desenhada, com ou sem OVNI, desde o primeiro quadro.
 *
 * <p>No 1.21.1, {@code Gui.renderCameraOverlays} chama {@code renderVignette} (só com gráficos Fancy) e, depois,
 * desenha a luneta, a abóbora (e as sobreposições de capacete de outros mods), a neve fofa e o portal. Este
 * mixin cancela só o {@code renderVignette}, então nenhum desses outros é afetado. Dentro dele, o vanilla
 * também desenha o aviso vermelho da borda do mundo; quando há aviso, o desenho roda normalmente
 * ({@link CamadasTela#desenharVinhetaVanilla}).
 */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
    private void ovni$semVinheta(GuiGraphics graphics, @Nullable Entity entidade, CallbackInfo ci) {
        float aviso = this.minecraft.level == null ? 0.0F
                : CamadasTela.avisoDaBorda(this.minecraft.level.getWorldBorder(), entidade);
        if (CamadasTela.desenharVinhetaVanilla(aviso)) {
            CamadasTela.avisosDaBordaDesenhados++;
        } else {
            CamadasTela.vinhetasCanceladas++;
            ci.cancel();
        }
    }
}
