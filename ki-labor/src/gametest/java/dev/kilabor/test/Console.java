package dev.kilabor.test;

import dev.kilabor.client.LabWorld;
import dev.kilabor.mc.Live;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;

/** Drives a running client from script files: write commands to "in" and read what happened from "out". */
final class Console {
	private final ClientGameTestContext context;
	private final Path folder;

	Console(ClientGameTestContext context, Path folder) {
		this.context = context;
		this.folder = folder;
	}

	void run() {
		Path in = folder.resolve("in"), out = folder.resolve("out"), part = folder.resolve("out.tmp");
		try {
			Files.writeString(folder.resolve("ready"), "");
			while (true) {
				if (!Files.exists(in)) {
					context.waitTick();
					continue;
				}
				List<String> lines = Files.readAllLines(in);
				Files.delete(in);
				StringBuilder log = new StringBuilder();
				for (String line : lines) {
					if (line.isBlank() || line.startsWith("#")) continue;
					if (line.equals("exit")) return;
					try {
						String answer = execute(line.strip().split(" "));
						if (!answer.isEmpty()) log.append(line).append(" => ").append(answer).append('\n');
					} catch (RuntimeException | AssertionError e) {
						log.append(line).append(" => ").append(e).append('\n');
					}
				}
				Files.writeString(part, log);
				Files.move(part, out, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private String execute(String[] a) {
		TestInput input = context.getInput();
		String rest = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
		switch (a[0]) {
			case "world" -> {
				context.runOnClient(client -> LabWorld.open(client, dev.kilabor.macro.Quest.PVP, () -> {
				}));
				context.waitFor(client -> client.player != null && client.level != null && client.gui.screen() == null, 2400);
			}
			case "leave" -> {
				context.runOnClient(client -> client.disconnectFromWorld(net.minecraft.network.chat.Component.literal("Test")));
				context.waitFor(client -> client.level == null, 1200);
			}
			case "wait" -> context.waitTicks(Integer.parseInt(a[1]));
			case "cmd" -> context.runOnClient(client -> client.player.connection.sendCommand(rest));
			case "shot" -> context.takeScreenshot(a[1]);
			case "look" -> input.lookAt(Float.parseFloat(a[1]), Float.parseFloat(a[2]));
			case "key" -> input.pressKey(key(a[1]));
			case "hold" -> input.holdKey(key(a[1]));
			case "release" -> input.releaseKey(key(a[1]));
			case "code" -> input.pressKey(Integer.parseInt(a[1]));
			case "down" -> input.holdKey(Integer.parseInt(a[1]));
			case "up" -> input.releaseKey(Integer.parseInt(a[1]));
			case "text" -> input.typeChars(rest);
			case "scroll" -> input.scroll(Double.parseDouble(a[1]));
			case "size" -> input.resizeWindow(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
			case "scale" -> context.runOnClient(client -> {
				client.options.guiScale().set(Integer.parseInt(a[1]));
				client.resizeGui();
			});
			case "far" -> context.runOnClient(client -> client.options.renderDistance().set(Integer.parseInt(a[1])));
			case "cursor" -> input.setCursorPos(Double.parseDouble(a[1]), Double.parseDouble(a[2]));
			case "mouse" -> input.pressMouse(Integer.parseInt(a[1]));
			case "live" -> {
				return Live.title + " " + Live.views.size() + " Bots, " + Live.load + " ms";
			}
			case "screen" -> {
				return context.computeOnClient(client -> client.gui.screen() == null ? "none" : client.gui.screen().getClass().getSimpleName());
			}
			case "pos" -> {
				return context.computeOnClient(client -> client.player.level().dimension().identifier() + " " + client.player.blockPosition().toShortString() + " " + client.player.getHealth() + " " + client.player.getMainHandItem());
			}
			default -> {
				return "?";
			}
		}
		return "";
	}

	private KeyMapping key(String name) {
		return context.computeOnClient(client -> Arrays.stream(client.options.keyMappings).filter(k -> k.getName().endsWith("." + name)).findFirst().orElseThrow());
	}
}
