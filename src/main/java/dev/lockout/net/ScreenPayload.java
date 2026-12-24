package dev.lockout.net;

import dev.lockout.Lockout;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** A small picture of somebody's screen, for the event that shows everybody's at once. */
public record ScreenPayload(UUID from, byte[] image) implements CustomPacketPayload {
	public static final Type<ScreenPayload> TYPE = new Type<>(Lockout.id("screen"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ScreenPayload> CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, ScreenPayload::from, ByteBufCodecs.byteArray(32000), ScreenPayload::image, ScreenPayload::new);

	@Override
	public Type<ScreenPayload> type() {
		return TYPE;
	}

	public static void send(ServerPlayer to, UUID from, byte[] image) {
		if (ServerPlayNetworking.canSend(to, TYPE)) ServerPlayNetworking.send(to, new ScreenPayload(from, image));
	}
}
