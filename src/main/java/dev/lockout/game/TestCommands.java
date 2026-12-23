package dev.lockout.game;

import dev.lockout.Lockout;
import dev.lockout.core.GameState;
import dev.lockout.events.EventsMode;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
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
import java.util.function.Supplier;

/** /lockout: shortcuts for trying things out. Only for operators, and only in worlds with the LOCKOUT lobby. */
final class TestCommands {
	private TestCommands() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
			var root = Commands.literal("lockout").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
			root.then(Commands.literal("start").executes(c -> run(c.getSource(), (m, p) -> {
				m.onAction(p, new dev.lockout.net.ActionPayload("start", "", 0));
				return m.state() != GameState.LOBBY;
			})));
			root.then(Commands.literal("lobby").executes(c -> run(c.getSource(), (m, p) -> {
				if (m.state() != GameState.LOBBY) m.go(GameState.RESET, -1);
				return true;
			})));
			root.then(Commands.literal("skip").executes(c -> run(c.getSource(), (m, p) -> {
				if (m.timer() <= 0) return false;
				m.setTimer(1);
				return true;
			})));
			root.then(Commands.literal("time").then(Commands.argument("seconds", IntegerArgument.integer(1, 7200)).executes(c -> run(c.getSource(), (m, p) -> {
				m.setTimer(IntegerArgument.getInteger(c, "seconds") * 20);
				return true;
			}))));
			root.then(Commands.literal("finish").executes(c -> run(c.getSource(), (m, p) -> {
				if (!m.state().isPlaying()) return false;
				m.finish(m.data(p).team);
				return true;
			})));
			root.then(Commands.literal("auction")
					.then(word("reward", () -> Lockout.data().rewards.keySet()).then(word("handicap", () -> Lockout.data().handicaps.keySet())
							.executes(c -> lockout(c.getSource(), (m, p) -> m.testLot(StringArgument.getString(c, "reward"), StringArgument.getString(c, "handicap")))))));
			root.then(Commands.literal("format").then(word("format", () -> List.of("mystery", "double", "choice", "sealed", "wildcard", "final"))
					.executes(c -> lockout(c.getSource(), (m, p) -> m.testFormat(StringArgument.getString(c, "format"))))));
			root.then(Commands.literal("reward").then(word("reward", () -> Lockout.data().rewards.keySet()).executes(c -> lockout(c.getSource(), (m, p) -> {
				m.testReward(p, StringArgument.getString(c, "reward"));
				return true;
			}))));
			root.then(Commands.literal("economy").then(word("event", () -> Lockout.data().economy.keySet()).executes(c -> run(c.getSource(), (m, p) ->
					m.mode() instanceof dev.lockout.market.MarketMode market && m.state().isPlaying() && market.startEvent(StringArgument.getString(c, "event"))))));
			root.then(Commands.literal("coins").then(Commands.argument("amount", IntegerArgument.integer(0, 1000000)).executes(c -> run(c.getSource(), (m, p) -> {
				if (!(m.mode() instanceof dev.lockout.market.MarketMode)) return false;
				m.data(p).stats.put("coins", IntegerArgument.getInteger(c, "amount"));
				m.markDirty();
				return true;
			}))));
			root.then(Commands.literal("swap").executes(c -> run(c.getSource(), (m, p) -> {
				if (!(m.mode() instanceof dev.lockout.swap.SwapMode swap) || !m.state().isPlaying()) return false;
				swap.now();
				return true;
			})));
			root.then(Commands.literal("quest").then(word("quest", () -> Lockout.data().force.keySet()).executes(c -> run(c.getSource(), (m, p) ->
					m.mode() instanceof dev.lockout.force.ForceMode force && force.force(StringArgument.getString(c, "quest"))))));
			root.then(Commands.literal("ability").then(word("ability", () -> Lockout.data().rewards.keySet()).executes(c -> run(c.getSource(), (m, p) -> {
				if (!(m.mode() instanceof dev.lockout.swap.SwapMode swap)) return false;
				swap.give(p, StringArgument.getString(c, "ability"));
				return true;
			}))));
			root.then(Commands.literal("handicap").then(word("handicap", () -> Lockout.data().handicaps.keySet())
					.then(Commands.argument("value", DoubleArgument.doubleArg(0, 1000)).executes(c -> lockout(c.getSource(), (m, p) -> {
						m.testHandicap(p, StringArgument.getString(c, "handicap"), DoubleArgument.getDouble(c, "value"));
						return true;
					})))));
			root.then(Commands.literal("claim").then(Commands.argument("field", IntegerArgument.integer(1, 50))
					.executes(c -> lockout(c.getSource(), (m, p) -> m.testClaim(p, IntegerArgument.getInteger(c, "field") - 1)))));
			root.then(Commands.literal("task").then(Commands.argument("field", IntegerArgument.integer(1, 50)).then(word("task", () -> Lockout.data().objectives.keySet())
					.executes(c -> lockout(c.getSource(), (m, p) -> m.testTask(IntegerArgument.getInteger(c, "field") - 1, StringArgument.getString(c, "task")))))));
			root.then(Commands.literal("event").then(word("event", EventsMode::ids).executes(c -> run(c.getSource(), (m, p) ->
					m.mode() instanceof EventsMode events && events.trigger(StringArgument.getString(c, "event"))))));
			dispatcher.register(root);
		});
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
