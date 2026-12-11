package com.tiago.ovni.rede;

import com.tiago.ovni.OvniMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Servidor → cliente: o ponto do céu onde a nave sumiu, para o brilhinho e o "ting". */
public record BrilhoPayload(double x, double y, double z) implements CustomPacketPayload {
    public static final Type<BrilhoPayload> TIPO = new Type<>(OvniMod.id("brilho"));
    public static final StreamCodec<ByteBuf, BrilhoPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, BrilhoPayload::x,
            ByteBufCodecs.DOUBLE, BrilhoPayload::y,
            ByteBufCodecs.DOUBLE, BrilhoPayload::z,
            BrilhoPayload::new);

    public BrilhoPayload(Vec3 pos) {
        this(pos.x, pos.y, pos.z);
    }

    public Vec3 posicao() {
        return new Vec3(x, y, z);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TIPO;
    }
}
