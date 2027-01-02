package dev.kilabor.mc;

import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Lab;
import dev.kilabor.lab.Mode;
import dev.kilabor.macro.Deed;
import dev.kilabor.macro.Milestone;
import dev.kilabor.macro.Quest;
import dev.kilabor.sim.Kit;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;

public final class KiLabor implements ModInitializer {
	public static final String MOD_ID = "kilabor";
	public static final Logger LOGGER = LoggerFactory.getLogger("KI-Labor");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		String own = System.getProperty("kilabor.folder");
		java.nio.file.Path folder = own != null ? java.nio.file.Path.of(own) : FabricLoader.getInstance().getGameDir().resolve("ki-labor");
		Lab.open(folder, LOGGER::warn);
		dev.kilabor.life.Academy.open(folder, LOGGER::warn);
		Runtime.getRuntime().addShutdownHook(new Thread(dev.kilabor.life.Academy::close, "KI-Labor Speichern"));
		ServerLifecycleEvents.SERVER_STARTED.register(Live::open);
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> Live.closed());
		ServerTickEvents.END_SERVER_TICK.register(Live::tick);
		// Whoever leaves in the middle of a fight gets everything back before the game saves the player.
		net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> {
			if (Live.playing() != null && Live.playing().safeguards(handler.player)) Live.stop();
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			PlayerDuel d = Live.playing();
			return d == null || !(entity instanceof ServerPlayer p) || !d.died(p);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer p) || !Live.safe(p));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> dispatcher.register(Commands.literal("kilabor")
				.requires(Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("stop").executes(c -> {
					Live.stop();
					return 1;
				}))
				.then(Commands.literal("status").executes(c -> {
					for (Session s : Live.sessions()) if (s instanceof WildSession w) for (WildBot b : w.bots) say(c.getSource(), b.debug());
					for (Session s : Live.sessions()) if (s instanceof ArenaSession a) say(c.getSource(), a.result() + ", aus der Welt gelernt: " + a.group().liveSamples + ", offen " + a.group().inbox.size());
					for (Group g : Lab.get().groups) {
						StringBuilder known = new StringBuilder(g.config.name + " weiß " + g.lore.finds.size() + "/" + dev.kilabor.macro.Lore.secrets(g.config.quest) + " nach " + g.lore.attempts + " Versuchen:");
						for (var f : g.lore.finds) known.append(" ").append(dev.kilabor.macro.Lore.title(f.what())).append(" (").append(f.who()).append("),");
						say(c.getSource(), known.toString());
					}
					if (Live.playing() != null) say(c.getSource(), Live.playing().debug());
					say(c.getSource(), Live.title + " " + String.format(Locale.ROOT, "%.1f ms", Live.load));
					return 1;
				}))
				.then(Commands.literal("wild").then(Commands.argument("anzahl", IntegerArgument.integer(1, dev.kilabor.lab.Config.MOST)).executes(c -> {
					var who = Lab.get().groups.stream().filter(g -> g.config.quest.lives()).findFirst();
					if (who.isEmpty()) return 0;
					Live.wild(List.of(who.get()), Live.modeOf(Mode.SPEEDRUN), IntegerArgument.getInteger(c, "anzahl"), c.getSource().getPlayer());
					return 1;
				})))
				.then(Commands.literal("arena").then(Commands.argument("modus", StringArgument.word()).then(Commands.argument("anzahl", IntegerArgument.integer(1, dev.kilabor.lab.Config.MOST)).then(Commands.argument("tempo", IntegerArgument.integer(1, 64)).executes(c -> {
					if (Lab.get().groups.isEmpty()) return 0;
					Group g = Lab.get().groups.getFirst();
					String mode = StringArgument.getString(c, "modus").toUpperCase(Locale.ROOT);
					Live.arena(List.of(g), new ArenaSession.Setup(mode.equals("LAGER") ? null : Mode.valueOf(mode), null, IntegerArgument.getInteger(c, "anzahl"), -1, Kit.Preset.ALL, null, null, IntegerArgument.getInteger(c, "tempo")), c.getSource().getPlayer());
					return 1;
				})))))
				// A fight without any menu, against the best bot of the group that trains for it.
				.then(duels())
				// Puts the first bot right before a step, to test the late parts without waiting for hours.
				.then(Commands.literal("skip").then(Commands.argument("schritt", StringArgument.word()).executes(c -> {
					for (Session s : Live.sessions()) if (s instanceof WildSession w) w.bots.getFirst().skip(Milestone.valueOf(StringArgument.getString(c, "schritt")));
					return 1;
				})))
				.then(Commands.literal("order").then(Commands.argument("tat", StringArgument.word()).executes(c -> {
					for (Session s : Live.sessions()) if (s instanceof WildSession w) for (WildBot b : w.bots) if (b.rest == 0) b.order(Deed.valueOf(StringArgument.getString(c, "tat")));
					return 1;
				})))));
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> duels() {
		var all = Commands.literal("duell");
		for (Kit.Preset kit : Kit.Preset.values()) if (kit != Kit.Preset.MIXED) all.then(Commands.literal(kit.name().toLowerCase(Locale.ROOT)).executes(c -> {
			Group g = null;
			for (Group o : Lab.get().groups) if (g == null || o.config.quest == Quest.PVP && (g.config.quest != Quest.PVP || o.samples > g.samples)) g = o;
			ServerPlayer p = c.getSource().getPlayer();
			if (g == null || p == null) return 0;
			Live.duel(g, g.last(), g.index(g.best(dev.kilabor.lab.Skill.DUEL)), kit, null, p);
			return 1;
		}));
		return all;
	}

	private static void say(CommandSourceStack to, String text) {
		LOGGER.info(text);
		to.sendSuccess(() -> Component.literal(text), false);
	}
}
