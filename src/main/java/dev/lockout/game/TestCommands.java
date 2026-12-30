package dev.lockout.game;

import dev.lockout.Lockout;
import dev.lockout.core.GameState;
import dev.lockout.events.EventsMode;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** /settings, and /rambazamba: stop and end for the host, and shortcuts for trying things out that only operators see. */
final class TestCommands {
	private TestCommands() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
			var root = Commands.literal("rambazamba");
			root.then(Commands.literal("stop").executes(c -> host(c.getSource(), "lockout.command.stopped", m -> {
				if (m.state() == GameState.LOBBY) return false;
				m.go(GameState.RESET, -1);
				return true;
			})));
			root.then(Commands.literal("end").executes(c -> host(c.getSource(), "lockout.command.ended", Match::endNow)));
			root.then(test("start").executes(c -> run(c.getSource(), (m, p) -> {
				m.onAction(p, new dev.lockout.net.ActionPayload("start", "", 0));
				return m.state() != GameState.LOBBY;
			})));
			root.then(test("lobby").executes(c -> run(c.getSource(), (m, p) -> {
				if (m.state() != GameState.LOBBY) m.go(GameState.RESET, -1);
				return true;
			})));
			root.then(test("skip").executes(c -> run(c.getSource(), (m, p) -> {
				if (m.timer() <= 0) return false;
				m.setTimer(1);
				return true;
			})));
			root.then(test("time").then(Commands.argument("seconds", IntegerArgument.integer(1, 7200)).executes(c -> run(c.getSource(), (m, p) -> {
				m.setTimer(IntegerArgument.getInteger(c, "seconds") * 20);
				return true;
			}))));
			root.then(test("finish").executes(c -> run(c.getSource(), (m, p) -> {
				if (!m.state().isPlaying()) return false;
				m.finish(m.data(p).team);
				return true;
			})));
			root.then(test("auction")
					.then(word("reward", () -> Lockout.data().rewards.keySet()).then(word("handicap", () -> Lockout.data().handicaps.keySet())
							.executes(c -> lockout(c.getSource(), (m, p) -> m.testLot(StringArgument.getString(c, "reward"), StringArgument.getString(c, "handicap")))))));
			root.then(test("format").then(word("format", () -> List.of("mystery", "double", "choice", "sealed", "wildcard", "final"))
					.executes(c -> lockout(c.getSource(), (m, p) -> m.testFormat(StringArgument.getString(c, "format"))))));
			root.then(test("reward").then(word("reward", () -> Lockout.data().rewards.keySet()).executes(c -> lockout(c.getSource(), (m, p) -> {
				m.testReward(p, StringArgument.getString(c, "reward"));
				return true;
			}))));
			root.then(test("economy").then(word("event", () -> Lockout.data().economy.keySet()).executes(c -> run(c.getSource(), (m, p) ->
					m.mode() instanceof dev.lockout.market.MarketMode market && m.state().isPlaying() && market.startEvent(StringArgument.getString(c, "event"))))));
			root.then(test("coins").then(Commands.argument("amount", IntegerArgument.integer(0, 1000000)).executes(c -> run(c.getSource(), (m, p) -> {
				if (!(m.mode() instanceof dev.lockout.market.MarketMode)) return false;
				m.data(p).stats.put("coins", IntegerArgument.getInteger(c, "amount"));
				m.markDirty();
				return true;
			}))));
			root.then(test("swap").executes(c -> run(c.getSource(), (m, p) -> {
				if (!(m.mode() instanceof dev.lockout.swap.SwapMode swap) || !m.state().isPlaying()) return false;
				swap.now();
				return true;
			})));
			root.then(test("quest").then(word("quest", () -> Lockout.data().force.keySet()).executes(c -> run(c.getSource(), (m, p) ->
					m.mode() instanceof dev.lockout.force.ForceMode force && force.force(StringArgument.getString(c, "quest"))))));
			root.then(test("ability").then(word("ability", () -> Lockout.data().rewards.keySet()).executes(c -> run(c.getSource(), (m, p) -> {
				if (!(m.mode() instanceof dev.lockout.swap.SwapMode swap)) return false;
				swap.give(p, StringArgument.getString(c, "ability"));
				return true;
			}))));
			root.then(test("handicap").then(word("handicap", () -> Lockout.data().handicaps.keySet())
					.then(Commands.argument("value", DoubleArgument.doubleArg(0, 1000)).executes(c -> lockout(c.getSource(), (m, p) -> {
						m.testHandicap(p, StringArgument.getString(c, "handicap"), DoubleArgument.getDouble(c, "value"));
						return true;
					})))));
			root.then(test("claim").then(Commands.argument("field", IntegerArgument.integer(1, 50))
					.executes(c -> lockout(c.getSource(), (m, p) -> m.testClaim(p, IntegerArgument.getInteger(c, "field") - 1)))));
			root.then(test("task").then(Commands.argument("field", IntegerArgument.integer(1, 50)).then(word("task", () -> Lockout.data().objectives.keySet())
					.executes(c -> lockout(c.getSource(), (m, p) -> m.testTask(IntegerArgument.getInteger(c, "field") - 1, StringArgument.getString(c, "task")))))));
			root.then(test("event").then(word("event", EventsMode::ids).executes(c -> run(c.getSource(), (m, p) ->
					m.mode() instanceof EventsMode events && events.trigger(StringArgument.getString(c, "event"))))));
			root.then(test("sick").then(word("disease", EventsMode::diseases).then(Commands.argument("strength", IntegerArgument.integer(1, 3)).executes(c -> run(c.getSource(), (m, p) ->
					m.mode() instanceof EventsMode events && events.infect(p, StringArgument.getString(c, "disease"), IntegerArgument.getInteger(c, "strength")))))));
			root.then(test("gene").then(word("gene", EventsMode::geneNames).executes(c -> run(c.getSource(), (m, p) ->
					m.mode() instanceof EventsMode events && events.splice(p, StringArgument.getString(c, "gene"))))));
			root.then(test("pillars")
					.then(pillars("toy", () -> dev.lockout.pillars.Toy.ALL.stream().map(dev.lockout.pillars.Toy::id).toList(), (mode, p, id) -> p.getInventory().add(dev.lockout.pillars.Toy.of(id).stack())))
					.then(pillars("skill", () -> dev.lockout.pillars.Skills.ALL.stream().map(dev.lockout.pillars.Skills.Skill::id).toList(), (mode, p, id) -> mode.skills().set(p, id))));
			root.then(test("mole").then(word("what", () -> List.of("role", "quest", "step", "calm", "ready", "sabotage", "kill", "special", "bring", "report", "finale", "win"))
					.executes(c -> run(c.getSource(), (m, p) -> m.mode() instanceof dev.lockout.mole.MoleMode mole && m.state() == GameState.RUNNING && mole.test(p, StringArgument.getString(c, "what"), "")))
					.then(word("detail", List::of).executes(c -> run(c.getSource(), (m, p) -> m.mode() instanceof dev.lockout.mole.MoleMode mole && m.state() == GameState.RUNNING
							&& mole.test(p, StringArgument.getString(c, "what"), StringArgument.getString(c, "detail")))))));
			root.then(test("manhunt").executes(c -> run(c.getSource(), (m, p) -> {
				if (!(m.mode() instanceof dev.lockout.manhunt.ManhuntMode mode)) return false;
				mode.bots().forEach(line -> c.getSource().sendSystemMessage(Component.literal(line)));
				return true;
			})));
			root.then(test("quiz")
					.then(Commands.literal("check").executes(c -> dev.lockout.quiz.Check.run(dev.lockout.quiz.Bank.of(c.getSource().getServer())).size()))
					.then(Commands.literal("play").then(word("format", dev.lockout.quiz.Tour::formats)
							.executes(c -> quiz(c.getSource(), d -> d.force(StringArgument.getString(c, "format"), "")))
							.then(word("detail", dev.lockout.quiz.Tour::details)
									.executes(c -> quiz(c.getSource(), d -> d.force(StringArgument.getString(c, "format"), StringArgument.getString(c, "detail")))))))
					.then(Commands.literal("tour").then(word("format", dev.lockout.quiz.Tour::tours)
							.executes(c -> quiz(c.getSource(), d -> d.tour(dev.lockout.quiz.Tour.of(StringArgument.getString(c, "format"))))))));
			// Everybody may look, only the host can change something.
			dispatcher.register(Commands.literal("settings").executes(c -> {
				Match match = Match.of(c.getSource().getServer());
				ServerPlayer player = c.getSource().getPlayer();
				if (match == null || player == null) {
					c.getSource().sendFailure(Component.translatable("lockout.command.no_match"));
					return 0;
				}
				match.effect(player, "settings", new net.minecraft.nbt.CompoundTag());
				return 1;
			}));
			// Unknown to everybody who does not run the game, not even suggested to them.
			dispatcher.register(Commands.literal("randomqueue").requires(PermissionPredicates.custom(TestCommands::mayQueue, false)).executes(c -> {
				Match match = Match.of(c.getSource().getServer());
				if (!match.eventQueue.usable()) {
					c.getSource().sendFailure(Component.translatable("lockout.queue.wrong_mode"));
					return 0;
				}
				match.eventQueue.open(c.getSource().getPlayer());
				return 1;
			}));
			// The name from before the mod had more than one game, still known from habit.
			dispatcher.register(Commands.literal("lockout").redirect(dispatcher.register(root)));
		});
	}

	private static int quiz(CommandSourceStack source, java.util.function.Consumer<dev.lockout.quiz.Director> action) {
		return run(source, (m, p) -> {
			if (!(m.mode() instanceof dev.lockout.quiz.QuizMode quiz) || quiz.director() == null || m.state() != dev.lockout.core.GameState.RUNNING) return false;
			action.accept(quiz.director());
			return true;
		});
	}

	private interface PillarsAction {
		void run(dev.lockout.pillars.PillarsMode mode, ServerPlayer player, String id);
	}

	private static LiteralArgumentBuilder<CommandSourceStack> pillars(String what, Supplier<Collection<String>> ids, PillarsAction action) {
		return Commands.literal(what).then(word("id", ids).executes(c -> run(c.getSource(), (m, p) -> {
			String id = StringArgument.getString(c, "id");
			if (!(m.mode() instanceof dev.lockout.pillars.PillarsMode mode) || !m.state().isPlaying() || !ids.get().contains(id)) return false;
			action.run(mode, p, id);
			m.markDirty();
			return true;
		})));
	}

	private static boolean mayQueue(PermissionContext context) {
		if (!(context.get(PermissionContext.ENTITY) instanceof ServerPlayer player)) return false;
		Match match = Match.of(player);
		return match != null && match.isHost(player);
	}

	private static LiteralArgumentBuilder<CommandSourceStack> test(String name) {
		return Commands.literal(name).requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
	}

	/** For whoever may start a round, which needs no cheats. The console may do it as well. */
	private static int host(CommandSourceStack source, String done, Predicate<Match> action) {
		Match match = Match.of(source.getServer());
		if (match == null) {
			source.sendFailure(Component.translatable("lockout.command.no_match"));
		} else if (source.getPlayer() != null && !match.isHost(source.getPlayer())) {
			source.sendFailure(Component.translatable("lockout.error.host_only"));
		} else if (!action.test(match)) {
			source.sendFailure(Component.translatable("lockout.command.not_running"));
		} else {
			source.sendSuccess(() -> Component.translatable(done), false);
			return 1;
		}
		return 0;
	}

	private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> word(String name, Supplier<Collection<String>> options) {
		return Commands.argument(name, StringArgument.word()).suggests(
				((ServerOnlyCustomSuggestion) (server, c, builder) -> SuggestionContext.suggest(options.get(), builder)).toBrigadier());
	}

	private static int lockout(CommandSourceStack source, BiPredicate<LockoutMode, ServerPlayer> action) {
		return run(source, (m, p) -> m.mode() instanceof LockoutMode mode && action.test(mode, p));
	}

	private static int run(CommandSourceStack source, BiPredicate<Match, ServerPlayer> action) {
		Match match = Match.of(source.getServer());
		ServerPlayer player = source.getPlayer() != null ? source.getPlayer() : source.getServer().getPlayerList().getPlayers().stream().findFirst().orElse(null);
		if (match == null || player == null) {
			source.sendFailure(Component.translatable("lockout.command.no_match"));
			return 0;
		}
		try {
			if (action.test(match, player)) return 1;
		} catch (RuntimeException unknownId) {
			Lockout.LOGGER.warn("Test command failed", unknownId);
		}
		source.sendFailure(Component.translatable("lockout.command.not_now"));
		return 0;
	}
}
