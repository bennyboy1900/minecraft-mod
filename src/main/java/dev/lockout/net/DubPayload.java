package dev.lockout.net;

import dev.lockout.Lockout;
import dev.lockout.core.Clip;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * A recorded voice. To the server only the recording counts, it knows itself who had to dub what. To the clients an empty
 * sound means: forget all of them.
 */
public record DubPayload(String sound, String name, byte[] clip) implements CustomPacketPayload {
	public static final Type<DubPayload> TYPE = new Type<>(Lockout.id("dub"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DubPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), DubPayload::sound, ByteBufCodecs.stringUtf8(64), DubPayload::name,
			ByteBufCodecs.byteArray(Clip.MOST_BYTES), DubPayload::clip, DubPayload::new);

	@Override
	public Type<DubPayload> type() {
		return TYPE;
	}

	public static void send(ServerPlayer to, DubPayload payload) {
		if (ServerPlayNetworking.canSend(to, TYPE)) ServerPlayNetworking.send(to, payload);
	}
}
