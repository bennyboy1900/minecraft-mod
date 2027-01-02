package dev.lockout.net;

import dev.lockout.Lockout;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: a wish, never a fact. The server checks state, permission and value of every action. */
public record ActionPayload(String action, String target, int value) implements CustomPacketPayload {
	public static final Type<ActionPayload> TYPE = new Type<>(Lockout.id("action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), ActionPayload::action, ByteBufCodecs.stringUtf8(256), ActionPayload::target,
			ByteBufCodecs.VAR_INT, ActionPayload::value, ActionPayload::new);

	@Override
	public Type<ActionPayload> type() {
		return TYPE;
	}
}
