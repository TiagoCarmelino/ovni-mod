package com.tiago.ovni.entidade;

import com.tiago.ovni.ModSons;
import com.tiago.ovni.OvniConfig;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Abdução de animais pelo feixe: enquanto o feixe está ligado, animais de fazenda do Minecraft
 * (lista branca do config) dentro da área do feixe flutuam devagar, girando, sobem pela luz e
 * somem ao chegar na nave.
 *
 * Nunca leva: animais com nome, domesticados ou com dono, presos na corda, montados (ou montando
 * alguém), com sela, nem nada que não seja do namespace "minecraft". Durante a subida o animal fica
 * sem gravidade e sem IA; se o feixe desligar ou a nave sumir, ele é solto com Queda Lenta.
 */
public final class Abducao {
    /** Guardado nos dados do animal durante a subida: como ele estava antes (IA e gravidade). */
    public static final String MARCA = "ovni_abducao";
    private static final double VELOCIDADE_INICIAL = 0.02;
    private static final double ACELERACAO = 0.006;
    private static final double VELOCIDADE_MAXIMA = 0.5;
    /** Ticks entre começar a levar um animal e o próximo (sobem escalonados). */
    private static final int INTERVALO = 15;

    private final OvniEntity nave;
    private final List<Subida> subindo = new ArrayList<>();
    /** Quantos animais esta aparição já levou ou está levando (o limite do config vale para a aparição inteira). */
    private int levados;
    private int proximo;

    private static final class Subida {
        final UUID id;
        int ticks;

        Subida(UUID id) {
            this.id = id;
        }
    }

    Abducao(OvniEntity nave) {
        this.nave = nave;
    }

    /** Um feixe novo começou: a primeira procura vem 10 ticks depois. A conta de levados continua (é por aparição). */
    void novoFeixe() {
        this.proximo = 10;
    }

    /** Se ainda há algum animal subindo (a nave segura o feixe até ele chegar). */
    boolean levando() {
        return !this.subindo.isEmpty();
    }

    /** Quantos animais esta aparição já levou ou está levando. Para os testes. */
    public int levados() {
        return this.levados;
    }

    /** Um tick com o feixe ligado. Com {@code procurarNovos} falso (na saída do feixe), só continua os que já sobem. */
    void tick(ServerLevel level, boolean procurarNovos) {
        if (!OvniConfig.ABDUCAO.get()) {
            soltarTodos(level);
            return;
        }
        if (--this.proximo <= 0) {
            this.proximo = INTERVALO;
            if (procurarNovos && this.levados < OvniConfig.ABDUCAO_MAXIMO.get()) procurar(level);
        }

        double ventre = this.nave.getY() + FormaOvni.Y_VENTRE;
        Iterator<Subida> it = this.subindo.iterator();
        while (it.hasNext()) {
            Subida s = it.next();
            Entity e = level.getEntity(s.id);
            if (!(e instanceof Mob animal) || !animal.isAlive() || !animal.getPersistentData().contains(MARCA)) {
                it.remove();
                continue;
            }
            // Ficou protegido no meio do caminho (alguém pôs nome, laçou, montou): solta na hora.
            if (protegido(animal)) {
                soltarNoLivre(animal);
                it.remove();
                this.levados--; // não foi levado: a vaga volta
                continue;
            }
            s.ticks++;
            double velocidade = Math.min(VELOCIDADE_MAXIMA, VELOCIDADE_INICIAL + ACELERACAO * s.ticks);
            // Puxado devagar para o centro da coluna, para entrar pela abertura.
            double puxar = Math.min(0.08, 0.01 + 0.0008 * s.ticks);
            double x = Mth.lerp(puxar, animal.getX(), this.nave.getX());
            double z = Mth.lerp(puxar, animal.getZ(), this.nave.getZ());
            double y = animal.getY() + velocidade;
            animal.setDeltaMovement(Vec3.ZERO);
            animal.fallDistance = 0.0F;
            animal.setNoGravity(true);
            animal.setNoAi(true);
            float giro = animal.getYRot() + 2.5F + Mth.sin(s.ticks * 0.15F) * 1.5F;
            animal.moveTo(x, y, z, giro, Mth.sin(s.ticks * 0.08F) * 8.0F);
            animal.setYHeadRot(giro);
            animal.setYBodyRot(giro);
            if (s.ticks % 6 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, animal.getX(), animal.getY() + animal.getBbHeight() * 0.5, animal.getZ(),
                        1, animal.getBbWidth() * 0.4, animal.getBbHeight() * 0.3, animal.getBbWidth() * 0.4, 0.01);
            }
            if (animal.getY() + animal.getBbHeight() * 0.5 >= ventre) {
                chegou(level, animal);
                it.remove();
            }
        }
    }

    private void procurar(ServerLevel level) {
        int chao = this.nave.chaoDoFeixe();
        if (!this.nave.soltandoFeixe()) return;
        double raio = FormaOvni.RAIO_FEIXE_NO_CHAO;
        AABB area = new AABB(this.nave.getX() - raio, chao - 2.0, this.nave.getZ() - raio,
                this.nave.getX() + raio, this.nave.getY(), this.nave.getZ() + raio);
        List<? extends String> lista = OvniConfig.ABDUCAO_ANIMAIS.get();
        Mob escolhido = null;
        double melhor = Double.MAX_VALUE;
        for (Mob animal : level.getEntitiesOfClass(Mob.class, area, m -> podeLevar(m, lista))) {
            double dx = animal.getX() - this.nave.getX();
            double dz = animal.getZ() - this.nave.getZ();
            double d = dx * dx + dz * dz;
            if (d > raio * raio) continue;
            // Só quem está sob a luz: nada de telhado ou copa de árvore por cima.
            if (animal.getBlockY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING, animal.getBlockX(), animal.getBlockZ()) - 1) continue;
            if (d < melhor) {
                melhor = d;
                escolhido = animal;
            }
        }
        if (escolhido == null) return;

        CompoundTag antes = new CompoundTag();
        antes.putBoolean("semIA", escolhido.isNoAi());
        antes.putBoolean("semGravidade", escolhido.isNoGravity());
        escolhido.getPersistentData().put(MARCA, antes);
        escolhido.setNoGravity(true);
        escolhido.setNoAi(true);
        escolhido.getNavigation().stop();
        this.subindo.add(new Subida(escolhido.getUUID()));
        this.levados++;
        level.playSound(null, escolhido.getX(), escolhido.getY(), escolhido.getZ(), ModSons.ABDUCAO.get(),
                SoundSource.NEUTRAL, 0.6F, 0.7F);
    }

    private void chegou(ServerLevel level, Mob animal) {
        double y = animal.getY() + animal.getBbHeight() * 0.5;
        level.sendParticles(ParticleTypes.END_ROD, animal.getX(), y, animal.getZ(), 24, 0.5, 0.5, 0.5, 0.06);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, animal.getX(), y, animal.getZ(), 16, 0.6, 0.4, 0.6, 0.2);
        level.sendParticles(ParticleTypes.FLASH, animal.getX(), y, animal.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        // Volume 7: dá para ouvir lá de baixo (~112 blocos; a barriga fica a ~90 blocos do chão).
        level.playSound(null, animal.getX(), y, animal.getZ(), ModSons.ABDUCAO.get(), SoundSource.NEUTRAL, 7.0F, 1.8F);
        animal.discard();
    }

    /** Solta todos os que estão subindo (feixe desligou, nave foi embora ou sumiu). */
    void soltarTodos(ServerLevel level) {
        for (Subida s : this.subindo) {
            if (level.getEntity(s.id) instanceof Mob animal) soltarNoLivre(animal);
        }
        // Soltos no meio da subida não foram levados: a vaga volta para o próximo feixe.
        this.levados = Math.max(0, this.levados - this.subindo.size());
        this.subindo.clear();
    }

    /**
     * Solta no meio da subida. O puxão para o centro da coluna atravessa galhos e paredes; se o animal
     * ficou dentro de um bloco, ele sobe até o primeiro lugar livre (senão morreria sufocado).
     */
    public static void soltarNoLivre(Mob animal) {
        for (int i = 0; i < 64 && !animal.level().noCollision(animal); i++) {
            animal.setPos(animal.getX(), Math.floor(animal.getY()) + 1.0, animal.getZ());
        }
        soltar(animal);
    }

    /** Devolve a IA e a gravidade e dá Queda Lenta para ele não se machucar na queda. */
    public static void soltar(Mob animal) {
        CompoundTag antes = animal.getPersistentData().getCompound(MARCA);
        animal.setNoAi(antes.getBoolean("semIA"));
        animal.setNoGravity(antes.getBoolean("semGravidade"));
        animal.getPersistentData().remove(MARCA);
        animal.fallDistance = 0.0F;
        // 20 s: solto lá de cima (~100 blocos abaixo da barriga), ele ainda desce devagar até o chão.
        animal.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0, false, false));
    }

    /**
     * Um animal que foi salvo no meio da subida (servidor fechou, chunk descarregou) volta ao normal
     * ao carregar: a nave que o levava não existe mais.
     */
    public static void aoEntrarNoMundo(EntityJoinLevelEvent evento) {
        if (evento.getLevel().isClientSide() || !evento.loadedFromDisk()) return;
        if (evento.getEntity() instanceof Mob animal && animal.getPersistentData().contains(MARCA)) {
            soltar(animal);
        }
    }

    // ---------- Regras: quem pode ser levado ----------

    /** Se este animal pode ser levado, com a lista branca do config. */
    public static boolean podeLevar(Entity entidade) {
        return podeLevar(entidade, OvniConfig.ABDUCAO_ANIMAIS.get());
    }

    /** Se este animal pode ser levado, com esta lista branca. Público para os testes. */
    public static boolean podeLevar(Entity entidade, List<? extends String> lista) {
        if (!(entidade instanceof Animal animal) || !animal.isAlive()) return false;
        if (animal.getPersistentData().contains(MARCA)) return false;
        if (protegido(animal)) return false;
        return naListaBranca(BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()), lista);
    }

    /** Animais que nunca podem ser levados, mesmo da lista branca. */
    public static boolean protegido(Mob animal) {
        if (animal.hasCustomName()) return true;
        if (animal.isLeashed()) return true;
        if (animal.isVehicle() || animal.isPassenger()) return true;
        if (animal instanceof OwnableEntity dono && dono.getOwnerUUID() != null) return true;
        if (animal instanceof AbstractHorse cavalo && cavalo.isTamed()) return true;
        if (animal instanceof Saddleable sela && sela.isSaddled()) return true;
        return false;
    }

    /**
     * Só tipos do Minecraft vanilla (namespace "minecraft") que estão na lista. A lista aceita "cow" ou
     * "minecraft:cow"; um item de outro mod ("outromod:vaca") é ignorado, então mobs de outros mods
     * nunca são levados, mesmo se alguém colocar o nome deles na lista.
     */
    public static boolean naListaBranca(ResourceLocation tipo, List<? extends String> lista) {
        if (tipo == null || !ResourceLocation.DEFAULT_NAMESPACE.equals(tipo.getNamespace())) return false;
        for (String item : lista) {
            String nome = item.trim().toLowerCase(Locale.ROOT);
            if (nome.startsWith(ResourceLocation.DEFAULT_NAMESPACE + ":")) {
                nome = nome.substring(ResourceLocation.DEFAULT_NAMESPACE.length() + 1);
            } else if (nome.contains(":")) {
                continue;
            }
            if (nome.equals(tipo.getPath())) return true;
        }
        return false;
    }
}
