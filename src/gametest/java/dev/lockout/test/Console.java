package dev.lockout.test;

import dev.lockout.client.ClientMatch;
import dev.lockout.core.GameState;
import dev.lockout.net.ActionPayload;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.KeyMapping;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/** Drives a running client from script files, which makes it possible to look at the mod without restarting the game. */
final class Console {
	private final ClientGameTestContext context;
	private final TestSingleplayerContext world;
	private final Path folder;

	Console(ClientGameTestContext context, TestSingleplayerContext world, Path folder) {
		this.context = context;
		this.world = world;
		this.folder = folder;
	}

	void run() {
		Path in = folder.resolve("in");
		Path out = folder.resolve("out");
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
				Files.writeString(out.resolveSibling("out.tmp"), log);
				Files.move(out.resolveSibling("out.tmp"), out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private String execute(String[] a) {
		TestInput input = context.getInput();
		String rest = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
		switch (a[0]) {
			case "wait" -> context.waitTicks(Integer.parseInt(a[1]));
			case "cmd" -> {
				if (world != null) world.getServer().runCommand(rest);
				else context.runOnClient(client -> client.player.connection.sendCommand(rest));
			}
			// Typed by the player, unlike cmd, which comes from the server's console in a world of one's own.
			case "type" -> context.runOnClient(client -> client.player.connection.sendCommand(rest));
			// climb <first step> <last step>: really runs and jumps up the parkour of the lobby.
			case "climb" -> {
				return new Climber(context).climb(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
			}
			// language de_de: the texts of this client, and what it tells the server.
			case "language" -> context.runOnClient(client -> {
				client.getLanguageManager().setSelected(a[1]);
				client.options.languageCode = a[1];
				client.options.broadcastOptions();
				client.reloadResourcePacks();
			});
			case "respawn" -> context.runOnClient(client -> client.player.respawn());
			case "pov" -> context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.values()[Integer.parseInt(a[1])]));
			case "shot" -> context.takeScreenshot(a[1]);
			case "look" -> input.lookAt(Float.parseFloat(a[1]), Float.parseFloat(a[2]));
			case "key" -> input.pressKey(key(a[1]));
			case "hold" -> input.holdKey(key(a[1]));
			case "release" -> input.releaseKey(key(a[1]));
			case "code" -> input.pressKey(Integer.parseInt(a[1]));
			case "bind" -> {
				KeyMapping mapping = key(a[1]);
				context.runOnClient(client -> {
					mapping.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(Integer.parseInt(a[2])));
					KeyMapping.resetMapping();
				});
			}
			// The test framework starts with the music turned off.
			case "volume" -> context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.valueOf(a[1])).set(Double.parseDouble(a[2])));
			case "narrator" -> {
				return context.computeOnClient(client -> client.getNarrator().isActive() + " " + client.options.narrator().get());
			}
			case "text" -> input.typeChars(rest);
			// Whether the system hands over letters at all. The test framework writes them past it.
			case "typing" -> {
				return Boolean.toString(context.computeOnClient(client -> org.lwjgl.sdl.SDLKeyboard.SDL_TextInputActive(client.getWindow().handle())));
			}
			case "scroll" -> input.scroll(Double.parseDouble(a[1]));
			case "size" -> input.resizeWindow(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
			case "arm" -> context.runOnClient(client -> {
				client.options.mainHand().set(net.minecraft.world.entity.HumanoidArm.valueOf(a[1]));
				client.options.broadcastOptions();
			});
			case "scale" -> context.runOnClient(client -> {
				client.options.guiScale().set(Integer.parseInt(a[1]));
				client.resizeGui();
			});
			case "cursor" -> input.setCursorPos(Double.parseDouble(a[1]), Double.parseDouble(a[2]));
			case "mouse" -> input.pressMouse(Integer.parseInt(a[1]));
			case "grab" -> input.holdMouse(Integer.parseInt(a[1]));
			case "drop" -> input.releaseMouse(Integer.parseInt(a[1]));
			case "act" -> context.runOnClient(client -> ClientPlayNetworking.send(new ActionPayload(a[1], a.length > 2 && !a[2].equals("-") ? a[2].replace('*', ' ') : "",
					a.length > 3 ? Integer.parseInt(a[3]) : 0)));
			case "set" -> context.runOnClient(client -> {
				var options = dev.lockout.core.Settings.def(a[1]).options();
				int steps = Math.floorMod(options.indexOf(a[2]) - options.indexOf(ClientMatch.settings.get(a[1])), options.size());
				for (int i = 0; i < steps; i++) ClientPlayNetworking.send(new ActionPayload("setting", a[1], 1));
			});
			// mouse_by <x> <y> <ticks>: moves the mouse that far, spread over so many ticks.
			case "mouse_by" -> {
				int ticks = Integer.parseInt(a[3]);
				for (int i = 0; i < ticks; i++) {
					input.moveCursor(Double.parseDouble(a[1]) / ticks, Double.parseDouble(a[2]) / ticks);
					context.waitTick();
				}
			}
			// hop <times> <ticks off>: jumps again and again, so many ticks before the landing.
			case "hop" -> {
				StringBuilder log = new StringBuilder();
				input.holdKeyFor(key("jump"), 1);
				context.waitTicks(4);
				for (int i = 0; i < Integer.parseInt(a[1]); i++) {
					context.waitFor(client -> dev.lockout.client.events.HopView.due() >= 0 && dev.lockout.client.events.HopView.due() <= Integer.parseInt(a[2]) || client.player.onGround(), 200);
					input.holdKeyFor(key("jump"), 1);
					context.waitTicks(4);
					String line = context.computeOnClient(client -> dev.lockout.client.events.HopView.chain() + ":" + client.player.blockPosition().toShortString().replace(" ", "") + " ");
					log.append(line);
				}
				return log.toString();
			}
			// count <name> <stat> <amount>: as if somebody had done that much in this round.
			case "count" -> world.getServer().runOnServer(server -> dev.lockout.game.Match.of(server).players().stream().filter(p -> p.name.equals(a[1])).forEach(p -> p.count(a[2], Integer.parseInt(a[3]))));
			// bots <count>: more players in a world of one's own.
			case "bots" -> world.getServer().runOnServer(server -> Sweep.company(server, Integer.parseInt(a[1])));
			// as <name> <target> <value>: what the game of another player would send, with * for spaces. They take what the event gave them in their hand first.
			case "as" -> world.getServer().runOnServer(server -> {
				var p = server.getPlayerList().getPlayerByName(a[1]);
				for (int i = 0; i < 9; i++) if (dev.lockout.game.Marks.lent(p.getInventory().getItem(i))) p.getInventory().setSelectedSlot(i);
				dev.lockout.game.Match.of(server).onAction(p, new ActionPayload("event", a[2].replace('*', ' '), a.length > 3 ? Integer.parseInt(a[3]) : 0));
			});
			case "until" -> {
				return "after " + context.waitFor(client -> ClientMatch.state == GameState.valueOf(a[1]), a.length > 2 ? Integer.parseInt(a[2]) : 2000);
			}
			case "film" -> {
				int tick = Integer.parseInt(a[2]);
				context.waitFor(client -> {
					String[] now = dev.lockout.client.tutorial.TutorialClient.progress().split(" ");
					return now[0].equals(a[1]) && Integer.parseInt(now[1]) >= tick;
				}, 2400);
				context.takeScreenshot(a[1] + "_" + a[2]);
			}
			case "sorted" -> context.runOnClient(client -> client.options.improvedTransparency().set(a[1].equals("on")));
			case "bare" -> dev.lockout.client.tutorial.TutorialClient.bare = a[1].equals("on");
			// record <folder> <frames per second> <first shot>: every picture of the trailer, however long one takes. Only in a world of its own.
			case "record" -> {
				// 0 pictures per second writes down the sound only.
				int rate = Integer.parseInt(a[2]);
				Path to = Path.of(a[1]);
				context.waitFor(client -> dev.lockout.client.tutorial.TutorialClient.progress().equals(a[3] + " 0"), 6000);
				int tick = 0, count = 0;
				SoundLog sound = new SoundLog(to);
				Filmer film = new Filmer(to);
				context.runOnClient(client -> client.getSoundManager().addListener(sound));
				while (context.computeOnClient(client -> ClientMatch.state) == GameState.TUTORIAL) {
					for (; rate > 0 && count * 20.0 / rate < tick + 1 - 1e-6; count++) {
						float after = (float) (count * 20.0 / rate - tick);
						context.runOnClient(client -> film.shoot(client, after));
					}
					int now = tick++;
					context.runOnClient(client -> sound.tick(now));
					context.waitTick();
				}
				context.runOnClient(client -> client.getSoundManager().removeListener(sound));
				sound.save();
				context.waitTicks(3);
				film.close();
				return count + " pictures of " + tick + " ticks";
			}
			// clip <folder> <frames per second> <ticks> <tick:command*with*stars> ...: films the running game, however long a picture takes. "turn yaw pitch ticks" looks somewhere smoothly.
			case "clip" -> {
				int rate = Integer.parseInt(a[2]), ticks = Integer.parseInt(a[3]), count = 0;
				Path to = Path.of(a[1]);
				SoundLog sound = new SoundLog(to);
				Filmer film = new Filmer(to, rate);
				Clock clock = new Clock();
				// New chunks fade in by the clock, and a clock that is held turns them black.
				context.runOnClient(client -> {
					client.options.chunkSectionFadeInTime().set(0.0);
					client.options.prioritizeChunkUpdates().set(net.minecraft.client.PrioritizeChunkUpdates.NEARBY);
				});
				String[] aim = {""};
				float[] hurry = {0.3F, 0};
				context.runOnClient(client -> client.getSoundManager().addListener(sound));
				float[] turn = {0, 0, 0, 0, 0, -1};
				// "arc x y z far up from to ticks" circles around a place and looks at it, "ride x y z x y z ticks x y z" goes from one place to another and looks at a third.
				double[][] path = {null};
				int[] since = {0};
				for (int tick = 0; tick < ticks; tick++) {
					for (int i = 4; i < a.length; i++) {
						String[] step = a[i].split(":", 2);
						if (Integer.parseInt(step[0]) != tick) continue;
						String[] command = step[1].split("\\*");
						if (command[0].equals("aim")) {
							// aim*zombie*0.3: keeps looking at the nearest one, the number says how fast. aim*off ends it.
							aim[0] = command[1].equals("off") ? "" : command[1];
							hurry[0] = command.length > 2 ? Float.parseFloat(command[2]) : 0.3F;
							hurry[1] = command.length > 3 ? Float.parseFloat(command[3]) : 0;
						} else if (command[0].matches("arc|ride|swirl")) {
							heart = null;
							path[0] = Arrays.stream(command).skip(1).mapToDouble(Double::parseDouble).toArray();
							since[0] = tick;
						} else if (command[0].equals("stay")) path[0] = null;
						else if (!command[0].equals("turn")) execute(command);
						else {
							aim[0] = "";
							float yaw = Float.parseFloat(command[1]), pitch = Float.parseFloat(command[2]), start = tick, long_ = Float.parseFloat(command[3]);
							context.runOnClient(client -> {
								turn[0] = client.player.getYRot();
								turn[1] = client.player.getXRot();
								turn[2] = net.minecraft.util.Mth.wrapDegrees(yaw - turn[0]);
								turn[3] = pitch - turn[1];
								turn[4] = start;
								turn[5] = long_;
							});
						}
					}
					for (; count * 20.0 / rate < tick + 1 - 1e-6; count++) {
						float after = (float) (count * 20.0 / rate - tick), now = tick + after;
						clock.hold(now);
						double[] way = path[0];
						double at = now - since[0];
						context.runOnClient(client -> {
							if (way != null) {
								if (way.length == 5) beat(client, after, 0.2 / rate * 3);
								net.minecraft.world.phys.Vec3 eye = along(way, at), goal = way.length == 5 ? heart : way.length == 8 ? new net.minecraft.world.phys.Vec3(way[0], way[1], way[2]) : new net.minecraft.world.phys.Vec3(way[7], way[8], way[9]), d;
								if (way.length == 5) {
									// Nothing between the camera and the fight.
									var hit = client.level.clip(new net.minecraft.world.level.ClipContext(heart.add(0, 1, 0), eye.add(0, 1.6, 0), net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, client.player));
									double room = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 1 : Math.max(0.25, hit.getLocation().distanceTo(heart.add(0, 1, 0)) / eye.add(0, 1.6, 0).distanceTo(heart.add(0, 1, 0)) - 0.06);
									close = room < close ? Math.max(room, close - 0.04) : Math.min(room, close + 0.01);
									eye = heart.add(eye.subtract(heart).scale(close));
								}
								d = goal.add(0, way.length == 5 ? 1 : 0, 0).subtract(eye.add(0, client.player.getEyeHeight(), 0));
								client.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
								client.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
								client.player.yRotO = client.player.getYRot();
								client.player.xRotO = client.player.getXRot();
								client.player.xo = client.player.xOld = eye.x;
								client.player.yo = client.player.yOld = eye.y;
								client.player.zo = client.player.zOld = eye.z;
								client.player.setPos(eye);
								client.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
							}
							if (!aim[0].isEmpty()) follow(client, aim[0], 1 - (float) Math.pow(1 - hurry[0], 20.0 / rate), hurry[1], after);
							if (turn[5] > 0) {
								float k = Math.clamp((now - turn[4]) / turn[5], 0, 1);
								k = k * k * (3 - 2 * k);
								client.player.setYRot(turn[0] + turn[2] * k);
								client.player.setXRot(turn[1] + turn[3] * k);
								if (k >= 1) turn[5] = -1;
							}
							film.shoot(client, after);
						});
					}
					int now = tick;
					context.runOnClient(client -> sound.tick(now));
					clock.hold(tick + 1);
					clock.run();
					context.waitTick();
				}
				clock.close();
				context.runOnClient(client -> client.getSoundManager().removeListener(sound));
				sound.save();
				context.waitTicks(3);
				film.close();
				return count + " pictures";
			}
			// site <x> <z>: the nearest flat meadow, for scenes.
			case "site" -> {
				String[] found = new String[1];
				world.getServer().runOnServer(server -> found[0] = site(server.overworld(), Integer.parseInt(a[1]), Integer.parseInt(a[2])));
				return found[0];
			}
			case "cut" -> world.getServer().runOnServer(server -> dev.lockout.manhunt.Chase.cut());
			// scene <folder> <frames per second> <course> <kind> <x> <y> <z> <when@ticks@distance> ...: films a bot on one of the courses of Chase from the outside.
			case "scene" -> {
				return scene(a);
			}
			// speedrun <folder> <frames per second> <most ticks>: films the highlights of a running race of bots, whoever is in front, until it is over.
			case "speedrun" -> {
				return speedrun(a);
			}
			// leg <fort|tall|strong|end>: the runner goes on where that part of the race begins.
			// Puts the camera beside the middle of the battle: how far away, how high, how high it looks.
			case "stand" -> world.getServer().runOnServer(server -> dev.lockout.manhunt.Brawl.stand(server, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3])));
			case "leg" -> world.getServer().runOnServer(server -> dev.lockout.manhunt.Sprint.leg(server, a[1]));
			// hands on|off: the tools of the spectator at the bottom of the screen.
			case "hands" -> dev.lockout.client.show.ShowView.bare = a[1].equals("off");
			// hud on|off: everything on the screen.
			case "hud" -> context.runOnClient(client -> {
				if (client.gui.hud.isHidden() == a[1].equals("on")) client.gui.hud.toggle();
			});
			// rest on|off: nothing is drawn in between, so that waiting takes no time.
			case "rest" -> Rest.on = a[1].equals("on");
			// everyone <what>: every player, the others of bots as well, sends this to the running event, such as mic_ready.
			case "everyone" -> world.getServer().runOnServer(server -> {
				var match = dev.lockout.game.Match.of(server);
				match.playing().forEach(p -> match.onAction(p, new ActionPayload("event", a[1].replace('*', ' '), 0)));
			});
			// alone: no event of its own accord for the next five minutes.
			case "alone" -> world.getServer().runOnServer(server -> {
				try {
					var match = dev.lockout.game.Match.of(server);
					var next = match.mode().getClass().getDeclaredField("next");
					next.setAccessible(true);
					next.setInt(match.mode(), match.runningTicks() + 6000);
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			});
			// green: clicks for a thrown friend if the needle is in the green right now.
			case "green" -> context.runOnClient(client -> {
				try {
					var view = Class.forName("dev.lockout.client.events.TossView");
					var next = view.getDeclaredField("next");
					var runs = view.getDeclaredField("runs");
					next.setAccessible(true);
					runs.setAccessible(true);
					int step = next.getInt(null);
					if (step < 1 || step > dev.lockout.core.Toss.MOST) return;
					if (!dev.lockout.core.Toss.hit(step, dev.lockout.core.Toss.needle(step, dev.lockout.client.events.EventView.now() - runs.getFloat(null)))) return;
					var click = view.getDeclaredMethod("click", boolean.class);
					click.setAccessible(true);
					click.invoke(null, true);
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			});
			// full: the ulti of every hero is ready.
			case "full" -> world.getServer().runOnServer(server -> {
				try {
					var mode = dev.lockout.game.Match.of(server).mode();
					for (Object live : (List<?>) field(mode, "active")) {
						Object run = field(live, "run");
						if (run != null && run.getClass().getSimpleName().equals("Heroes"))
							for (Object kit : ((java.util.Map<?, ?>) field(run, "kits")).values()) {
								var energy = kit.getClass().getSuperclass().getDeclaredField("energy");
								energy.setAccessible(true);
								energy.setInt(kit, 1000);
							}
					}
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			});
			// Writes every sound that starts with these letters into the log.
			case "listen" -> context.runOnClient(client -> client.getSoundManager().addListener((sound, events, range, loaded) -> {
				if (sound.getIdentifier().toString().startsWith(a[1])) System.out.println("HEARD " + sound.getIdentifier() + " as " + sound.getSound().getLocation() + " at " + sound.getVolume());
			}));
			// What every item is worth at the gambling events, one line each.
			case "values" -> context.runOnClient(client -> {
				StringBuilder text = new StringBuilder();
				dev.lockout.events.Values.client.all.forEach((id, value) -> text.append(id).append('\t').append(value).append('\t').append(dev.lockout.events.Values.client.prize(id)).append('\n'));
				try {
					Files.writeString(Path.of(a[1]), text);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			});
			case "rejoin" -> {
				String join = System.getProperty("lockout.join");
				context.runOnClient(client -> client.disconnect(new TitleScreen(), false));
				context.waitTicks(20);
				context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(join), new ServerData("test", join, ServerData.Type.OTHER), false, null));
				context.waitFor(client -> ClientMatch.present && client.player != null && client.gui.screen() == null, 1200);
			}
			case "boxes" -> context.runOnClient(client -> client.debugEntries.toggleStatus(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES));
			// corner <entry>: one line of F3 that stays, such as player_position. "corner sodium" switches on the coordinates of Sodium Extra.
			case "corner" -> context.runOnClient(client -> {
				if (!a[1].equals("sodium")) {
					client.debugEntries.toggleStatus(net.minecraft.resources.ResourceKey.create(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES.registryKey(), net.minecraft.resources.Identifier.withDefaultNamespace(a[1])));
					return;
				}
				try {
					Object all = Class.forName("me.flashyreese.mods.sodiumextra.client.SodiumExtraClientMod").getMethod("options").invoke(null), extra = all.getClass().getField("extraSettings").get(all);
					extra.getClass().getField("showCoords").setBoolean(extra, true);
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			});
			// The nearest block or creature whose name contains the word, and a place to stand in front of it.
			case "find" -> {
				return context.computeOnClient(client -> find(client, a[1], a.length > 2 ? Integer.parseInt(a[2]) : 12));
			}
			// rule <id>: as if everybody had voted for it.
			case "rule" -> world.getServer().runOnServer(server -> ((dev.lockout.events.EventsMode) dev.lockout.game.Match.of(server).mode()).rule(a[1]));
			// How big everybody is for this client, and how big they should be.
			case "sizes" -> {
				return context.computeOnClient(client -> client.level.players().stream().map(p -> p.getPlainTextName() + " " + p.getBbHeight() + "/"
						+ p.getDimensions(p.getPose()).height() + " scale " + p.getScale() + " " + p.getPose()).toList().toString());
			}
			// As if the news that somebody is big again had got lost: everybody else keeps the body of a tiny player.
			case "stale" -> context.runOnClient(client -> client.level.players().forEach(p -> {
				if (p == client.player) return;
				var size = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
				size.setBaseValue(0.12);
				p.refreshDimensions();
				size.setBaseValue(1);
				p.getAttributes().getAttributesToUpdate().clear();
			}));
			case "state" -> {
				return context.computeOnClient(client -> ClientMatch.state + " timer " + ClientMatch.timer + " running " + ClientMatch.running
						+ " pos " + client.player.position() + " in " + client.level.dimension().identifier() + " fps " + client.getFps() + " trailer " + dev.lockout.client.tutorial.TutorialClient.progress());
			}
			// bar: who has whom on the locator bar, with the team of both.
			case "bar" -> {
				return world.getServer().computeOnServer(server -> {
					var match = dev.lockout.game.Match.of(server);
					List<String> lines = new java.util.ArrayList<>();
					for (var level : server.getAllLevels()) {
						try {
							var field = level.getWaypointManager().getClass().getDeclaredField("connections");
							field.setAccessible(true);
							for (var cell : ((com.google.common.collect.Table<?, ?, ?>) field.get(level.getWaypointManager())).cellSet()) {
								var viewer = (net.minecraft.server.level.ServerPlayer) cell.getRowKey();
								lines.add(viewer.getPlainTextName() + match.data(viewer).team + ">" + (cell.getColumnKey() instanceof net.minecraft.server.level.ServerPlayer p ? p.getPlainTextName() + match.data(p).team : "?"));
							}
						} catch (ReflectiveOperationException e) {
							throw new IllegalStateException(e);
						}
					}
					return server.getPlayerList().getPlayers().stream().map(p -> p.getPlainTextName() + match.data(p).team + (p.isSpectator() ? "s" : "")).toList() + " sees " + lines;
				});
			}
			case "board" -> {
				return context.computeOnClient(client -> ClientMatch.board.stream()
						.map(c -> c.task().id() + ":" + (c.owner() < 0 ? c.progress() + "/" + c.task().goal() : "CLAIMED")).toList().toString());
			}
			case "raw" -> {
				return context.computeOnClient(client -> a.length > 1 ? String.valueOf(ClientMatch.raw.get(a[1])) : ClientMatch.raw.toString());
			}
			case "setting" -> {
				return context.computeOnClient(client -> ClientMatch.settings.get(a[1]) + " planned " + ClientMatch.planned.get(a[1]));
			}
			case "view" -> context.runOnClient(client -> {
				client.options.renderDistance().set(Integer.parseInt(a[1]));
				// Otherwise the server goes on sending the few chunks of the test framework.
				client.options.broadcastOptions();
			});
			case "lang" -> context.runOnClient(client -> {
				client.getLanguageManager().setSelected(a[1]);
				client.reloadResourcePacks();
			});
			default -> throw new IllegalArgumentException("Unknown command");
		}
		return "";
	}

	private KeyMapping key(String name) {
		return context.computeOnClient(client -> Arrays.stream(client.options.keyMappings)
				.filter(k -> k.getName().equals(name) || k.getName().equals("key." + name) || k.getName().equals("key.hotbar." + name)).findFirst().orElseThrow());
	}

	private static Object field(Object of, String name) throws ReflectiveOperationException {
		var field = of.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field.get(of);
	}

	/** Turns the head a part of the way towards the nearest one of a kind that is still alive. */
	private static void follow(net.minecraft.client.Minecraft client, String word, float part, float up, float partial) {
		net.minecraft.world.entity.Entity best = null;
		for (var e : client.level.entitiesForRendering()) {
			if (e == client.player || e instanceof net.minecraft.world.entity.LivingEntity living && !living.isAlive()) continue;
			if (!net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().contains(word)) continue;
			if (best == null || e.distanceTo(client.player) < best.distanceTo(client.player)) best = e;
		}
		if (best == null) return;
		var way = best.getPosition(partial).add(0, best.getBbHeight() * 0.6 + up, 0).subtract(client.player.getEyePosition(partial));
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
		client.player.setYRot(client.player.getYRot() + net.minecraft.util.Mth.wrapDegrees(yaw - client.player.getYRot()) * part);
		client.player.setXRot(client.player.getXRot() + (pitch - client.player.getXRot()) * part);
	}

	private static String find(net.minecraft.client.Minecraft client, String word, int range) {
		var level = client.level;
		var me = client.player.blockPosition();
		List<net.minecraft.world.phys.Vec3> all = new java.util.ArrayList<>();
		for (var e : level.entitiesForRendering()) if (e != client.player && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().contains(word) && e.distanceTo(client.player) < range) all.add(e.getBoundingBox().getCenter());
		if (word.startsWith("@")) {
			int[] at = Arrays.stream(word.substring(1).split(",")).mapToInt(Integer::parseInt).toArray();
			all = new java.util.ArrayList<>(List.of(net.minecraft.world.phys.Vec3.atCenterOf(new net.minecraft.core.BlockPos(at[0], at[1], at[2]))));
			var shape = level.getBlockState(new net.minecraft.core.BlockPos(at[0], at[1], at[2])).getShape(level, new net.minecraft.core.BlockPos(at[0], at[1], at[2]));
			if (!shape.isEmpty()) all.set(0, shape.bounds().getCenter().add(at[0], at[1], at[2]));
		}
		if (all.isEmpty()) for (var pos : net.minecraft.core.BlockPos.betweenClosed(me.offset(-range, -6, -range), me.offset(range, 6, range))) {
			if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath().contains(word)) all.add(net.minecraft.world.phys.Vec3.atCenterOf(pos));
		}
		all.sort(java.util.Comparator.comparingDouble(v -> v.distanceToSqr(client.player.position())));
		for (var target : all) for (var pos : net.minecraft.core.BlockPos.betweenClosed(net.minecraft.core.BlockPos.containing(target).offset(-2, -2, -2), net.minecraft.core.BlockPos.containing(target).offset(2, 1, 2))) {
			if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty() || level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) continue;
			var eye = net.minecraft.world.phys.Vec3.atBottomCenterOf(pos).add(0, 1.62, 0);
			if (eye.distanceTo(target) > 3.4 || Math.hypot(eye.x - target.x, eye.z - target.z) < 0.8) continue;
			var hit = level.clip(new net.minecraft.world.level.ClipContext(eye, target, net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, client.player));
			if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && !hit.getBlockPos().equals(net.minecraft.core.BlockPos.containing(target))) continue;
			return (pos.getX() + 0.5) + " " + pos.getY() + " " + (pos.getZ() + 0.5) + " " + target.x + " " + target.y + " " + target.z;
		}
		return "none of " + all.size();
	}

	private static String site(net.minecraft.server.level.ServerLevel level, int x, int z) {
		var make = level.getChunkSource().getGenerator();
		var random = level.getChunkSource().randomState();
		var biomes = make.getBiomeSource().createUncachedResolver(random);
		String best = "none";
		int least = 999;
		for (int n = 0; n < 6000 && least > 4; n++) {
			int px = x + n % 80 * 100, pz = z + n / 80 * 100;
			var biome = biomes.getNoiseBiome(px >> 2, 18, pz >> 2);
			if (!biome.is(net.minecraft.world.level.biome.Biomes.PLAINS) && !biome.is(net.minecraft.world.level.biome.Biomes.SUNFLOWER_PLAINS) && !biome.is(net.minecraft.world.level.biome.Biomes.MEADOW)) continue;
			int low = 999, high = -999;
			for (int i = -1; i <= 3 && high - low < least; i++) for (int j = -1; j <= 1; j++) {
				int y = make.getFirstFreeHeight(px + i * 20, pz + j * 20, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, level, random);
				if (y < 64) y = 900;
				low = Math.min(low, y);
				high = Math.max(high, y);
			}
			if (high - low >= least) continue;
			least = high - low;
			best = px + " " + low + " " + pz + " (" + least + ")";
		}
		return best;
	}

	private String[] now() {
		String[][] to = new String[1][];
		world.getServer().runOnServer(server -> to[0] = dev.lockout.manhunt.Chase.now());
		return to[0];
	}

	private String scene(String[] a) {
		int rate = Integer.parseInt(a[2]);
		var spot = new net.minecraft.core.BlockPos(Integer.parseInt(a[5]), Integer.parseInt(a[6]), Integer.parseInt(a[7]));
		Rest.on = true;
		world.getServer().runOnServer(server -> {
			var me = server.getPlayerList().getPlayers().getFirst();
			me.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
			me.teleportTo(server.overworld(), spot.getX(), spot.getY() + 6, spot.getZ(), java.util.Set.of(), 0, 30, true);
		});
		Rest.on = false;
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		Rest.on = true;
		world.getServer().runOnServer(server -> {
			var me = server.getPlayerList().getPlayers().getFirst();
			var runner = server.getPlayerList().getPlayers().stream().filter(p -> p != me).findFirst().orElseThrow();
			dev.lockout.manhunt.Chase.film(server, a[3], a[4], runner, spot);
		});
		StringBuilder log = new StringBuilder();
		for (int i = 8; i < a.length; i++) {
			String[] part = a[i].split("@");
			String[] now = now();
			int waited = 0;
			// Nobody is watching, so he may hurry.
			hurry(200);
			for (; waited < 2600 && !fits(part[0], now); waited += 4) {
				if (waited % 16 == 0) near(now);
				context.waitTicks(4);
				now = now();
			}
			hurry(20);
			if (waited >= 2600) {
				log.append(part[0]).append(" never came, he does ").append(now[4]).append(' ').append(now[5]).append(" far ").append(now[3]).append("; ");
				continue;
			}
			// Everything stands still until the camera sees the place.
			still(true);
			near(now);
			Rest.on = false;
			context.waitTicks(4);
			world.getConnection().waitForChunksRender();
			still(false);
			Path to = Path.of(a[1] + "_" + (i - 8));
			log.append(shots(to, rate, Integer.parseInt(part[1]), part.length > 2 ? Double.parseDouble(part[2]) : 6, part.length > 3 ? Double.parseDouble(part[3]) : 2.2)).append(" from ").append(now[0]).append("; ");
			Rest.on = true;
		}
		world.getServer().runOnServer(server -> dev.lockout.manhunt.Chase.cut());
		Rest.on = false;
		return log.toString();
	}

	/** Where the most of them are fighting, followed calmly. */
	private net.minecraft.world.phys.Vec3 heart;
	private double close = 1;

	private void beat(net.minecraft.client.Minecraft client, float after, double pull) {
		var all = new java.util.ArrayList<net.minecraft.world.entity.LivingEntity>();
		for (var e : client.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.LivingEntity l && l != client.player && l.isAlive() && !(l instanceof net.minecraft.world.entity.decoration.ArmorStand)) all.add(l);
		net.minecraft.world.phys.Vec3 best = null;
		double most = -1;
		for (int i = 0; i < all.size(); i += Math.max(1, all.size() / 60)) {
			double n = 0;
			var mid = net.minecraft.world.phys.Vec3.ZERO;
			int count = 0;
			for (var o : all) {
				double d = o.distanceTo(all.get(i));
				if (d > 9) continue;
				// Whoever only stands around is no fight.
				n += 0.3 + (o.hurtTime > 0 ? 5 : 0);
				mid = mid.add(o.getPosition(after));
				count++;
			}
			if (heart != null) n /= 1 + mid.scale(1.0 / count).distanceTo(heart) / 14;
			if (n > most) {
				most = n;
				best = mid.scale(1.0 / count);
			}
		}
		if (best == null) best = heart != null ? heart : client.player.position();
		if (heart == null) close = 1;
		heart = heart == null ? best : heart.add(best.subtract(heart).scale(pull));
	}

	private net.minecraft.world.phys.Vec3 along(double[] w, double at) {
		if (w.length == 5) {
			double a = Math.toRadians(w[2] + (w[3] - w[2]) * Math.clamp(at / w[4], 0, 1));
			return heart.add(Math.sin(a) * w[0], w[1], Math.cos(a) * w[0]);
		}
		boolean arc = w.length == 8;
		double k = Math.clamp(at / (arc ? w[7] : w[6]), 0, 1);
		if (!arc) return new net.minecraft.world.phys.Vec3(w[0] + (w[3] - w[0]) * k, w[1] + (w[4] - w[1]) * k, w[2] + (w[5] - w[2]) * k);
		double a = Math.toRadians(w[5] + (w[6] - w[5]) * k);
		return new net.minecraft.world.phys.Vec3(w[0] + Math.sin(a) * w[3], w[1] + w[4], w[2] + Math.cos(a) * w[3]);
	}

	/** What is worth a picture, how often and for how long. The first one that fits counts. */
	private static final String[][] HIGHLIGHTS = {
			{"cheer", ".*", "cheer", "2", "180"}, {"mlg", "mlg|clutch.*|steer|splash", ".*", "6", "60"}, {"bed", "bed", ".*", "14", "120"}, {"crystal", "stand", "dragon", "5", "60"}, {"tower", "pillar", "dragon", "3", "110"}, {"dragon", "fight|stand|travel|shoot.*", "dragon", "5", "120"},
			{"god", "god.*|bridge", ".*", "4", "100"}, {"leap", "leap", ".*", "2", "50"}, {"portal", ".*", "frame", "3", "200"}, {"through", "push", "portal", "6", "70"}, {"blaze", "fight|guard|hunt", "blaze", "5", "140"}, {"blaze2", ".*", "blaze", "2", "100"},
			{"boat", "boat", ".*", "4", "120"}, {"tall", "fight|stand|hunt", "tall", "5", "130"}, {"cage", ".*", "cage|wait", "2", "80"}, {"hide", "hide", ".*", "2", "100"}, {"frames", ".*", "frames", "2", "160"}, {"eyes", ".*", "eye|eyes", "4", "110"},
			{"fight", "fight|guard", ".*", "4", "90"}, {"sail", "row|sail", ".*", "2", "90"}, {"bed2", ".*", "beds|grab|sheep|village", "3", "100"}, {"wood", ".*", "wood", "2", "90"}, {"craft", "craft", ".*", "3", "50"}, {"iron", "mine", "iron|raw_iron|search", "3", "80"}, {"oven", ".*", "oven", "1", "60"}, {"lava", ".*", "lava|water|bucket", "3", "90"}, {"fortress", ".*", "fortress", "4", "100"}, {"warped", ".*", "warped|tall", "2", "90"}, {"deep", ".*", "room|rooms|down", "4", "100"}};

	private String speedrun(String[] a) {
		int rate = Integer.parseInt(a[2]), most = Integer.parseInt(a[3]), clips = 0, last = 0;
		int[] who = {-1};
		var used = new java.util.HashMap<String, Integer>();
		StringBuilder log = new StringBuilder();
		look = () -> {
			String[][] to = new String[1][];
			world.getServer().runOnServer(server -> {
				if (dev.lockout.game.Match.of(server).mode() instanceof dev.lockout.manhunt.Race r) to[0] = r.lead(who[0]);
			});
			return to[0];
		};
		face = true;
		dev.lockout.client.show.ShowView.bare = true;
		String[] now = look.get();
		String parts = "";
		Rest.on = true;
		hurry(200);
		int waited = 0;
		while (now != null && Integer.parseInt(now[0]) < most) {
			who[0] = Integer.parseInt(now[10]);
			if (waited++ % 4 == 0 && !now[4].equals("away")) near(now);
			String key = null;
			int ticks = 0, tick = Integer.parseInt(now[0]);
			boolean fresh = !now[12].equals(parts);
			if (!now[4].equals("away")) for (String[] h : HIGHLIGHTS) {
				if (!now[4].matches(h[1]) || !now[5].matches(h[2]) || used.getOrDefault(h[0], 0) >= Integer.parseInt(h[3]) || used.getOrDefault(h[0] + "@", -9999) > tick - (h[0].matches("bed|mlg|through|cheer") ? 0 : 300)) continue;
				key = h[0];
				ticks = Integer.parseInt(h[4]);
				break;
			}
			if (key == null && fresh) {
				key = "split";
				ticks = 70;
			}
			if (key != null) {
				parts = now[12];
				used.merge(key, 1, Integer::sum);
				hurry(20);
				world.getServer().runOnServer(server -> ((dev.lockout.manhunt.Race) dev.lockout.game.Match.of(server).mode()).still(true));
				near(now);
				Rest.on = false;
				context.waitTicks(4);
				try {
					world.getConnection().waitForChunksRender(100);
				} catch (Throwable e) {
					// Not all of them, then.
				}
				world.getServer().runOnServer(server -> ((dev.lockout.manhunt.Race) dev.lockout.game.Match.of(server).mode()).still(false));
				String line = String.format("%03d %s %s %s %s %s %s%n", clips, key, now[0], now[4].replace(' ', '_'), now[5], now[10], now[12]);
				shots(Path.of(a[1] + String.format("/%03d", clips++)), rate, ticks, key.equals("dragon") || key.equals("bed") ? 9 : 5.5, key.equals("bed") ? 4 : 2.2);
				try {
					java.nio.file.Files.writeString(Path.of(a[1] + "/list.txt"), line, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
				Rest.on = true;
				hurry(200);
				String[] then = look.get();
				if (then != null) used.put(key + "@", Integer.parseInt(then[0]));
			}
			context.waitTicks(3);
			now = look.get();
			if (now != null && now[12].contains("done")) {
				hurry(20);
				Rest.on = false;
				context.waitTicks(4);
				shots(Path.of(a[1] + String.format("/%03d", clips++)), rate, 140, 9, 4);
				break;
			}
		}
		hurry(20);
		Rest.on = false;
		face = false;
		look = this::now;
		return clips + " clips, " + (now == null ? "over" : String.join(" ", now));
	}

	private java.util.function.Supplier<String[]> look = this::now;
	/** With everything the game shows on the screen, too. */
	private boolean face;

	private void still(boolean on) {
		world.getServer().runOnServer(server -> {
			server.tickRateManager().setFrozen(on);
			dev.lockout.manhunt.Chase.still = on;
		});
	}

	private void hurry(float rate) {
		// The clock of the computer itself, because the client never does more than 20 ticks in what it takes for a second.
		long from = System.nanoTime(), then = net.minecraft.util.Util.getNanos();
		net.minecraft.util.Util.setTimeSource(() -> then + (long) ((System.nanoTime() - from) * (rate / 20.0)));
	}

	/** t100: from that tick on. d20: at most that far apart. p9: that close to the portal. s:wood: wants that. h3: after so many hits. x1: after so many deaths. Anything else is what he does. */
	private static boolean fits(String when, String[] now) {
		for (String w : when.split("&")) {
			boolean ok = w.matches("t\\d+") ? Integer.parseInt(now[0]) >= Integer.parseInt(w.substring(1)) : w.matches("d\\d+") ? Double.parseDouble(now[3]) <= Integer.parseInt(w.substring(1))
					: w.matches("p\\d+") ? Double.parseDouble(now[12]) <= Integer.parseInt(w.substring(1)) : w.matches("h\\d+") ? Integer.parseInt(now[10]) >= Integer.parseInt(w.substring(1)) : w.matches("x\\d+") ? Integer.parseInt(now[11]) >= Integer.parseInt(w.substring(1)) && !now[4].equals("away")
					: w.startsWith("s:") ? now[5].equals(w.substring(2)) : java.util.List.of(w.split("\\|")).contains(now[4]);
			if (!ok) return false;
		}
		return true;
	}

	/** The camera has to be around, or its client knows nothing of him. */
	private void near(String[] now) {
		world.getServer().runOnServer(server -> {
			var me = server.getPlayerList().getPlayers().getFirst();
			for (var level : server.getAllLevels()) if (level.dimension().identifier().toString().equals(now[9])) me.teleportTo(level, Double.parseDouble(now[6]) + 3, Double.parseDouble(now[7]) + 3, Double.parseDouble(now[8]) + 3, java.util.Set.of(), 135, 30, true);
		});
	}

	private String shots(Path to, int rate, int ticks, double far, double up) {
		SoundLog sound = new SoundLog(to);
		Filmer film = new Filmer(to, rate);
		Clock clock = new Clock();
		context.runOnClient(client -> {
			client.options.chunkSectionFadeInTime().set(0.0);
			client.options.prioritizeChunkUpdates().set(net.minecraft.client.PrioritizeChunkUpdates.NEARBY);
			client.getSoundManager().addListener(sound);
			if (client.gui.hud.isHidden() == face) client.gui.hud.toggle();
			client.gui.setScreen(null);
			client.gui.toastManager().clear();
		});
		Eye eye = new Eye(far, up);
		int count = 0;
		// The first pictures are for the camera to arrive and the world to load.
		for (int tick = -8; tick < ticks; tick++) {
			String[] seen = look.get();
			if (seen == null) break;
			String[] now = seen;
			if (tick < 0) context.runOnClient(client -> {
				client.gui.toastManager().clear();
				eye.look(client, Integer.parseInt(now[1]), Integer.parseInt(now[2]), 1, 1);
			});
			for (; count * 20.0 / rate < tick + 1 - 1e-6; count++) {
				float after = (float) (count * 20.0 / rate - tick);
				clock.hold(tick + after);
				context.runOnClient(client -> {
					eye.look(client, Integer.parseInt(now[1]), Integer.parseInt(now[2]), after, 20F / rate);
					film.shoot(client, after);
				});
			}
			int t = tick;
			if (t >= 0) {
				context.runOnClient(client -> sound.tick(t));
				clock.hold(tick + 1);
			}
			clock.run();
			context.waitTick();
		}
		clock.close();
		context.runOnClient(client -> client.getSoundManager().removeListener(sound));
		sound.save();
		context.waitTicks(2);
		film.close();
		return count + " pictures";
	}

	/** Somebody with a camera who walks along beside the two of them. */
	private static final class Eye {
		private final double far, up;
		private net.minecraft.world.phys.Vec3 at, on, last;
		private double angle, wish;
		private int hidden;
		private boolean snapped;

		Eye(double far, double up) {
			this.far = far;
			this.up = up;
		}

		private static net.minecraft.world.phys.Vec3 free(net.minecraft.client.Minecraft client, net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to) {
			var hit = client.level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, client.player));
			if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) return to;
			var way = hit.getLocation().subtract(from);
			return from.add(way.scale(Math.max(0, 1 - 0.35 / Math.max(0.36, way.length()))));
		}

		private static boolean air(net.minecraft.client.Minecraft client, net.minecraft.world.phys.Vec3 at) {
			for (int i = 0; i < 8; i++) {
				var pos = net.minecraft.core.BlockPos.containing(at.add(i % 2 * 0.4 - 0.2, i / 2 % 2 * 0.4 - 0.2, i / 4 * 0.4 - 0.2));
				if (!client.level.getBlockState(pos).getCollisionShape(client.level, pos).isEmpty()) return false;
			}
			return true;
		}

		private net.minecraft.world.phys.Vec3 place(net.minecraft.world.phys.Vec3 on, double angle) {
			return on.add(Math.cos(angle) * far, up, Math.sin(angle) * far);
		}

		void look(net.minecraft.client.Minecraft client, int bot, int runner, float partial, float step) {
			var b = client.level.getEntity(bot);
			var r = client.level.getEntity(runner);
			if (b != null) last = b.getPosition(partial).add(0, 1.3, 0);
			if (last == null) return;
			// Dead. What is left lies on the ground.
			if (b == null && r != null) last = new net.minecraft.world.phys.Vec3(last.x, Math.min(last.y, r.getY() + 1), last.z);
			// She sits on the fountain. From the stands, so that both of them fit in.
			if (client.level.dimension() == net.minecraft.world.level.Level.END && last.horizontalDistance() < 22) {
				var side = last.multiply(1, 0, 1).normalize();
				if (at == null || hidden != -9) {
					double turn = 1.1;
					at = new net.minecraft.world.phys.Vec3(side.x * Math.cos(turn) - side.z * Math.sin(turn), 0, side.x * Math.sin(turn) + side.z * Math.cos(turn)).scale(13).add(0, last.y + 5, 0);
					on = last.multiply(0.4, 1, 0.4);
					hidden = -9;
				}
				on = on.lerp(last.multiply(0.4, 1, 0.4).add(0, 0.7, 0), 1 - Math.pow(0.9, step));
				stand(client);
				return;
			}
			var want = last;
			boolean both = r != null && r.getPosition(partial).distanceTo(last) < 16;
			if (both) want = last.lerp(r.getPosition(partial).add(0, 1.3, 0), 0.35);
			boolean first = at == null;
			if (first || on.distanceTo(want) > 30 || ++hidden * step > 14) {
				// The best place to stand: free sight on him and on the other one, seen from the side.
				double best = -1e9, line = r == null ? 0 : Math.atan2(r.getZ() - last.z, r.getX() - last.x);
				for (int i = 0; i < 16; i++) {
					double test = i * Math.PI / 8;
					var c = place(want, test);
					double score = free(client, last, c).distanceTo(last) * 2 - Math.abs(Math.cos(test - line)) * 3.5;
					if (both) score += free(client, r.getEyePosition(), c).distanceTo(c) < 0.5 ? 4 : 0;
					if (!first) score -= Math.abs(Math.IEEEremainder(test - angle, Math.PI * 2)) * 0.8;
					if (score <= best) continue;
					best = score;
					wish = test;
				}
				if (first || on.distanceTo(want) > 30) {
					angle = wish;
					on = want;
					at = null;
				}
				hidden = 0;
			}
			if (at == null) angle = wish;
			angle += Math.IEEEremainder(wish - angle, Math.PI * 2) * (1 - Math.pow(0.93, step)) + 0.0025 * step;
			wish += 0.0025 * step;
			on = on.lerp(want, 1 - Math.pow(0.8, step));
			var there = place(on, angle);
			var to = free(client, last, there);
			boolean open = to.distanceTo(there) < 0.5;
			// Right in his face: quickly somewhere else.
			if (!open && !air(client, there) && to.distanceTo(last) < 3) {
				hidden += 1000;
				if (at != null && !snapped) {
					snapped = true;
					at = null;
					look(client, bot, runner, partial, step);
					return;
				}
			}
			snapped = false;
			// A wall between them for a moment is fine, a camera in his face is not.
			if (!open && air(client, there) && (hidden * step < 12 || to.distanceTo(last) < 3)) to = there;
			at = at == null ? to : at.lerp(to, 1 - Math.pow(0.84, step));
			if (!air(client, at)) at = free(client, last, at);
			// He sits in a box. Then the box from outside.
			if (at.distanceTo(last) < 2.2 && air(client, there)) at = there;
			if (open) hidden = 0;
			stand(client);
		}

		private void stand(net.minecraft.client.Minecraft client) {
			var way = on.subtract(at);
			float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
			var me = client.player;
			me.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
			me.setPos(at.x, at.y - me.getEyeHeight(), at.z);
			me.setOldPosAndRot();
			me.setYRot(yaw);
			me.setXRot(pitch);
			me.setYHeadRot(yaw);
			me.setOldPosAndRot();
		}
	}
}
