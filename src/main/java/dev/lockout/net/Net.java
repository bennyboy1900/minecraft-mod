package dev.lockout.net;

import dev.lockout.game.Match;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

public final class Net {
	private Net() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(SyncPayload.TYPE, SyncPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ActionPayload.TYPE, ActionPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ScreenPayload.TYPE, ScreenPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ScreenPayload.TYPE, ScreenPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(DubPayload.TYPE, DubPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(DubPayload.TYPE, DubPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(NotePayload.TYPE, NotePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(NotePayload.TYPE, (payload, context) -> {
			Match match = Match.of(context.server());
			if (match != null) match.reviews.note(context.player(), payload.event(), payload.text());
		});
		ServerPlayNetworking.registerGlobalReceiver(DubPayload.TYPE, (payload, context) -> {
			Match match = Match.of(context.server());
			if (match != null && match.mode() instanceof dev.lockout.events.EventsMode events) events.recording(context.player(), payload.clip());
		});
		ServerPlayNetworking.registerGlobalReceiver(ScreenPayload.TYPE, (payload, context) -> {
			Match match = Match.of(context.server());
			if (match != null && match.mode() instanceof dev.lockout.events.EventsMode events) events.picture(context.player(), payload.image());
		});
		ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE, (payload, context) -> {
			Match match = Match.of(context.server());
			if (match != null) match.onAction(context.player(), payload);
		});
	}

	public static void send(ServerPlayer player, String topic, CompoundTag data) {
		if (ServerPlayNetworking.canSend(player, SyncPayload.TYPE)) ServerPlayNetworking.send(player, new SyncPayload(topic, data));
	}
}
