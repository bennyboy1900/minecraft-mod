package dev.lockout.net;

import dev.lockout.Lockout;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: replaces the client's view of one topic, or triggers a one-off effect. */
public record SyncPayload(String topic, CompoundTag data) implements CustomPacketPayload {
	public static final Type<SyncPayload> TYPE = new Type<>(Lockout.id("sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, SyncPayload::topic, ByteBufCodecs.TRUSTED_COMPOUND_TAG, SyncPayload::data, SyncPayload::new);

	@Override
	public Type<SyncPayload> type() {
		return TYPE;
	}
}
