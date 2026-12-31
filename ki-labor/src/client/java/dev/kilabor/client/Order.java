package dev.kilabor.client;

import dev.kilabor.macro.Quest;
import dev.kilabor.mc.Live;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Consumer;

/** Hands orders of the screens over to the world. */
final class Order {
	private Order() {
	}

	/** Whether this player hosts the open world. */
	static boolean host() {
		return Live.server() != null && Minecraft.getInstance().player != null;
	}

	/** Does something in the open world. */
	static void here(Consumer<ServerPlayer> what) {
		Minecraft client = Minecraft.getInstance();
		var server = Live.server();
		if (server == null || client.player == null) return;
		var id = client.player.getUUID();
		server.execute(() -> {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p != null) what.accept(p);
		});
	}

	/** Does something that needs the arenas. It opens the world of the laboratory first if somebody is somewhere else. @return what is in the way, or null */
	static String lab(Consumer<ServerPlayer> what) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || !Live.ready()) return LabWorld.open(client, Quest.PVP, () -> here(what));
		client.gui.setScreen(null);
		here(what);
		return null;
	}

	/** Does something that works in every world of one's own. */
	static String any(Consumer<ServerPlayer> what) {
		if (Minecraft.getInstance().level != null && Live.server() != null) {
			Minecraft.getInstance().gui.setScreen(null);
			here(what);
			return null;
		}
		return lab(what);
	}
}
