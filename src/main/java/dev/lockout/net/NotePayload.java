package dev.lockout.net;

import dev.lockout.Lockout;
import dev.lockout.core.Notebook;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What a player thinks of an event. Always the whole text, an empty one takes it back. */
public record NotePayload(String event, String text) implements CustomPacketPayload {
	public static final Type<NotePayload> TYPE = new Type<>(Lockout.id("note"));
	public static final StreamCodec<RegistryFriendlyByteBuf, NotePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(64), NotePayload::event, ByteBufCodecs.stringUtf8(Notebook.LONGEST), NotePayload::text, NotePayload::new);

	@Override
	public Type<NotePayload> type() {
		return TYPE;
	}
}
