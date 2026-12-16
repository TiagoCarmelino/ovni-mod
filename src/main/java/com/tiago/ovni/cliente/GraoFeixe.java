package com.tiago.ovni.cliente;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * Grão de luz do feixe ({@code ovni:grao_feixe}): um pontinho redondo e suave (textura {@code particle/grao_feixe}),
 * pequeno ({@link #TAMANHO_MINIMO} a {@link #TAMANHO_MAXIMO} bloco), branco-azulado, sempre aceso, que sobe com a
 * velocidade dada (sem atrito nem gravidade) e acende e apaga devagar. Não colide com nada.
 */
final class GraoFeixe extends TextureSheetParticle {
    static final float TAMANHO_MINIMO = 0.025F;
    static final float TAMANHO_MAXIMO = 0.05F;
    /** Opacidade máxima: sutil. */
    static final float ALFA_MAXIMO = 0.55F;

    private GraoFeixe(ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
        super(level, x, y, z);
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.friction = 1.0F;
        this.gravity = 0.0F;
        this.hasPhysics = false;
        this.quadSize = Mth.lerp(this.random.nextFloat(), TAMANHO_MINIMO, TAMANHO_MAXIMO);
        this.lifetime = 50 + this.random.nextInt(40);
        this.setColor(0.86F, 0.93F, 1.0F);
        this.alpha = 0.0F;
    }

    @Override
    public void tick() {
        super.tick();
        // Acende no primeiro quarto da vida, apaga no último terço.
        float vida = this.age / (float) this.lifetime;
        float entra = Mth.clamp(vida / 0.25F, 0.0F, 1.0F);
        float sai = Mth.clamp((1.0F - vida) / 0.33F, 0.0F, 1.0F);
        this.alpha = ALFA_MAXIMO * Math.min(entra, sai);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float parcial) {
        return LightTexture.FULL_BRIGHT;
    }

    static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType tipo, ClientLevel level, double x, double y, double z,
                                       double vx, double vy, double vz) {
            GraoFeixe grao = new GraoFeixe(level, x, y, z, vx, vy, vz);
            grao.pickSprite(this.sprites);
            return grao;
        }
    }
}
