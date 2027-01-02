package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.core.EventPicker;
import dev.lockout.core.GameState;
import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;
import dev.lockout.game.PlayerData;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Survival with something new every minute. All players are one group. */
public final class EventsMode extends Mode {
	private static final int FIRST = 20 * 15;
	private static final int MOST_AT_ONCE = 3;
	/** A queued event may start if it was possible within these ticks, so that a jump at the wrong moment does not hold it up. */
	private static final int PATIENCE = 40;
	static final ResourceKey<DamageType> MISTAKE = ResourceKey.create(Registries.DAMAGE_TYPE, Lockout.id("mistake"));
	static final ResourceKey<DamageType> DISASTER = ResourceKey.create(Registries.DAMAGE_TYPE, Lockout.id("disaster"));

	private static final class Active {
		final EventDef def;
		final Run run;
		int begin;
		boolean started;
		boolean over;
		/** Stands still while an event has everybody for itself, and goes on afterwards. */
		boolean waits;

		Active(EventDef def, Run run, int begin) {
			this.def = def;
			this.run = run;
			this.begin = begin;
		}
	}

	private final List<Active> active = new ArrayList<>();
	private final Map<UUID, Integer> soft = new HashMap<>();
	/** The same, but such a fall does not hurt at all. */
	private final Map<UUID, Integer> feather = new HashMap<>();
	private final Set<UUID> untouchable = new HashSet<>();
	/** Hearts players have lost for the rest of the run. */
	private final Map<UUID, Integer> lostHearts = new HashMap<>();
	private final TimeEvents.History history = new TimeEvents.History();
	private final Forever forever;
	private final Drugs drugs;
	private final Hardware.Work hardware;
	private final Feast feast;
	private final Bangs bangs;
	private final Strikes strikes = new Strikes();
	/** What everybody has voted for. Works like an event that never ends, but is none. */
	private Rulebook book;
	private final Rooms rooms;
	private final Friends friends;
	private final Regrowth regrowth;
	private final Fortune fortune;
	private final Genes genes;
	private final Vault vault;
	private final ShieldSurf.Riders surf;
	private final AutoMlg mlg;
	private final Chronicle chronicle;
	private final Dubs dubs;
	/** The event whose code is running right now. */
	private Active acting;
	/** The last event that is over, for those who are still falling because of it. */
	private String before = "";
	private int beforeEnd;
	/** Events that need all players for themselves. Nothing else runs meanwhile. */
	private static final Set<String> ALONE = Set.of("mog_battle", "say_gone", "mob_call", "spells", "musical_chairs", "backrooms", "split_or_steal", "split_or_steal_extreme", "rollercoaster", "tickspeed", "mixer", "rule_vote", "bans",
			"hero_spider", "hero_iron", "hero_hulk", "hero_flash", "hero_batman", "hero_superman", "hero_ant", "hero_venom", "hero_lottery", "exoskeleton");
	/** What only concerns the pockets and the hands can wait for the end of such an event. Everything else would be gone or wrong by then. */
	private static final Set<String> PATIENT = Set.of("card", "hotbar", "inventory", "drops", "crafting", "items", "swing", "mining", "health", "food", "sneak", "bow");
	/** Last ticks of an event that nobody misses. */
	private static final int NEARLY = 160;
	private Snail snail;
	private Hunter hunter;
	/** Dead is dead: in this run nobody sends another one by himself. */
	private boolean hunted;
	private EventPicker picker;
	private int next = FIRST;
	/** From one event to the next, 0 while that is just the setting. */
	private int gap;
	private int happened;
	private int lives = -1;
	private int sinceSpecial;
	private boolean won;
	private boolean ended;
	/** Nobody is on their feet. */
	private boolean down;
	/** Set if all events are gone through one by one instead of coming by chance. */
	private Review review;
	/** When each queued event last suited the situation. */
	private final Map<String, Integer> suited = new HashMap<>();

	public EventsMode(Match match) {
		super(match);
		forever = new Forever(this, match);
		drugs = new Drugs(match);
		hardware = new Hardware.Work(match);
		feast = new Feast(this, match);
		bangs = new Bangs(this, match);
		rooms = new Rooms(match);
		friends = new Friends(match);
		regrowth = new Regrowth(match);
		fortune = new Fortune(match);
		genes = new Genes(match);
		vault = new Vault(match);
		surf = new ShieldSurf.Riders(match);
		mlg = new AutoMlg(match);
		chronicle = new Chronicle(match);
		dubs = new Dubs(match);
	}

	public static Collection<String> ids() {
		return Catalog.ALL.keySet();
	}

	// ------------------------------------------------------------------ flow

	@Override
	public boolean versus() {
		return false;
	}

	@Override
	public boolean locatorBar() {
		return true;
	}

	/** Beating the game means staying near the strongholds around the world centre. */
	@Override
	public int distance(int round) {
		return 400 + round * 350;
	}

	@Override
	public void begin() {
		picker = new EventPicker(match.roundSeed());
		lives = match.settings.get("event_lives").equals("endless") ? -1 : match.settings.getInt("event_lives");
		if (match.reviewing()) review = new Review(this, match);
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	@Override
	public void onSetting(String id, String before) {
		int now = match.runningTicks();
		switch (id) {
			// A gambling event has asked for its own time, and that stays.
			case "event_interval" -> {
				if (match.state().isPlaying() && gap == 0) next = reschedule(next, now, Integer.parseInt(before) * 20, match.settings.getInt(id) * 20, 60);
			}
			// The lives already lost count, but nobody loses the run by changing a setting.
			case "event_lives" -> lives = match.settings.get(id).equals("endless") ? -1 : Math.max(1, match.settings.getInt(id) - match.players().stream().mapToInt(d -> d.stat("deaths")).sum());
			default -> {
			}
		}
	}

	@Override
	public void tick(GameState state) {
		if (!state.isPlaying()) return;
		dubs.tick();
		if (halted()) return;
		int now = match.runningTicks();
		soft.values().removeIf(until -> until < now);
		feather.values().removeIf(until -> until < now);
		forever.tick();
		mlg.tick();
		drugs.tick();
		genes.tick();
		hardware.tick();
		feast.tick();
		bangs.tick();
		strikes.tick();
		friends.tick();
		regrowth.tick();
		surf.tick();
		Crawl.tick(match.server);
		Shape.check(match.server.getPlayerList().getPlayers());
		boolean alone = alone();
		if (now % 20 == 0) rooms.sweep(alone);
		if (now % 40 == 0 && active.stream().noneMatch(a -> a.started && a.def.id().equals("all_edible"))) match.playing().forEach(Forever::clean);
		// Somebody who left in the middle brings the tool of an event back that is long over.
		if (now % 40 == 0 && active.stream().noneMatch(a -> LENDERS.contains(a.def.id()))) match.playing().forEach(EventsMode::returnTools);
		if (now % 40 == 0 && !running("one_enchant")) match.playing().forEach(Surge::calm);
		if (now % 20 == 13 && !running("one_hotbar")) vault.tick();
		if (now % 40 == 0 && HomingBow.over()) match.playing().forEach(HomingBow::calm);
		if (now % 40 == 0 && GatlingBow.over()) match.playing().forEach(GatlingBow::calm);
		if (now % 40 == 0 && SwapBow.over()) match.playing().forEach(SwapBow::calm);
		if (now % 40 == 0 && ArrowRide.over()) match.playing().forEach(ArrowRide::calm);
		// Nobody is up: whatever was going on is over, and the next event waits until somebody is back on their feet.
		if (match.playing().stream().noneMatch(ServerPlayer::isAlive)) {
			if (active.stream().anyMatch(a -> !a.waits)) match.markDirty();
			clearFor(null);
			active.forEach(a -> a.begin++);
			if (snail != null) snail.tick();
			hunt();
			next = Math.max(next + 1, now + 40);
			if (!down) match.markDirty();
			down = true;
			return;
		}
		if (down) match.markDirty();
		down = false;
		law(() -> book.advance());
		if (active.stream().noneMatch(a -> a.started && a.def.id().equals("time_rewind"))) history.record(match.playing());
		if (alone) next++;
		for (Active a : List.copyOf(active)) {
			// The one before has just killed the last one. None of them can do anything without players.
			if (match.playing().stream().noneMatch(ServerPlayer::isAlive)) break;
			if (a.waits && !alone) {
				a.waits = false;
				match.markDirty();
				if (a.started) guard(a, () -> a.run.each(a.run::join));
			}
			if (a.waits) a.begin++;
			else guard(a, () -> advance(a, now));
		}
		if (snail != null && match.state().isPlaying()) snail.tick();
		if (match.state().isPlaying()) hunt();
		if (active.removeIf(a -> a.over)) match.markDirty();
		if (review != null) {
			next = now + 20 * 60;
			review.tick();
			return;
		}
		if (next - now <= PATIENCE && now % 2 == 0) for (String id : match.eventQueue.ids()) if (possible(Catalog.ALL.get(id))) suited.put(id, now);
		if (now >= next && !alone()) {
			gap = 0;
			next = now + match.settings.getInt("event_interval") * 20;
			fire();
			match.markDirty();
		}
	}

	/** A mistake in the hunter ends the hunter and not the round. */
	private void hunt() {
		if (hunter == null) return;
		try {
			if (hunter.tick()) return;
			hunted = true;
		} catch (RuntimeException e) {
			Lockout.LOGGER.error("The hunter failed and is gone", e);
			hunter.remove();
		}
		hunter = null;
		match.markDirty();
	}

	/** Everybody sits at the menu of an event. Until they are through, nothing at all happens. */
	private boolean halted() {
		for (Active a : List.copyOf(active)) {
			if (!a.started || a.over || a.waits || !a.run.halts()) continue;
			match.halt(true);
			guard(a, a.run::ponder);
			if (active.removeIf(o -> o.over)) match.markDirty();
			if (!a.over && a.run.halts()) return true;
		}
		match.halt(false);
		return false;
	}

	/** Events that put something of theirs into a hand. */
	private static final Set<String> LENDERS = Set.of("jackhammer", "e_scooter", "mlg", "waterdrop", "super_rod", "backrooms", "portal_gun", "shrink_ray", "bubblegum", "tickspeed", "mixer", "one_enchant", "shotgun", "sniper", "growing_tools", "railgun", "prism");

	private boolean running(String id) {
		return active.stream().anyMatch(a -> a.started && !a.over && a.def.id().equals(id));
	}

	private static void returnTools(ServerPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (Marks.borrowed(inv.getItem(i))) inv.setItem(i, Mixer.inside(inv.getItem(i)));
		if (Marks.borrowed(player.containerMenu.getCarried())) player.containerMenu.setCarried(ItemStack.EMPTY);
	}

	private void advance(Active a, int now) {
		if (!a.started) {
			if (now < a.begin) {
				a.run.warn(a.begin - now);
				return;
			}
			a.started = true;
			if (!a.def.quiet()) match.sound(a.def.special() ? Sounds.EVENT_SPECIAL : Sounds.eventStart(a.def.category()), 1, 1);
			a.run.start();
			// It has found no place and given up. Most of them are not ready for a single tick then.
			if (a.def.seconds() > 0 && a.run.length <= 0) {
				close(a);
				if (review != null) review.failed(a.def.id());
				return;
			}
			a.run.each(a.run::join);
			match.markDirty();
		}
		if (a.run.time > a.run.length || a.run.length == 0 && a.run.time > 0) {
			close(a);
			return;
		}
		a.run.tick();
		if (!match.state().isPlaying()) return;
		a.run.each(a.run::tick);
		a.run.time++;
	}

	/** Somebody has all players for himself, and the countdown to the next event stands still. */
	private boolean alone() {
		return active.stream().anyMatch(a -> !a.over && ALONE.contains(a.def.id()));
	}

	private static boolean patient(Active a) {
		return a.started && !ALONE.contains(a.def.id()) && PATIENT.containsAll(a.def.channels());
	}

	/** Makes room: what can wait waits, the rest ends. */
	private void clearFor(EventDef def) {
		for (Active a : List.copyOf(active)) {
			if (patient(a) && (def == null || !a.def.id().equals(def.id()))) a.waits = true;
			else {
				close(a);
				active.remove(a);
			}
		}
	}

	Strikes strikes() {
		return strikes;
	}

	Hardware.Work hardware() {
		return hardware;
	}

	boolean runs(String id) {
		return active.stream().anyMatch(a -> a.started && !a.over && a.def.id().equals(id));
	}

	/** Whether nothing that is still worth something would have to end for it. */
	private boolean fits(EventDef def) {
		return !ALONE.contains(def.id()) || active.stream().allMatch(a -> patient(a) || a.started && a.run.left() < NEARLY);
	}

	/**
	 * Events end together with the countdown to the next one, or a whole number of rounds later. Only what is clearly
	 * shorter or needs its own time keeps it.
	 */
	private int length(EventDef def, int begin) {
		if (review != null) return def.seconds() * 20;
		int usual = def.seconds() * 20, step = Math.max(1, match.settings.getInt("event_interval") * 20);
		if (usual == 0 || EXACT.contains(def.id()) || ALONE.contains(def.id()) || gambling(def)) return usual;
		int rounds = Math.max(0, Math.round((begin + usual - next) / (float) step)), fitting = next + rounds * step - begin - LAST;
		return fitting >= usual * 0.6 && fitting <= usual * 1.6 ? fitting : usual;
	}

	/** These say themselves how long they take. */
	private static final Set<String> EXACT = Set.of("betting", "bans", "drone", "diseases", "gene_lab", "nanobots", "railgun", "prism", "london");

	/** Nothing else happens for this long, so that there is time to play in peace. */
	private static final int GAMBLING = 120 * 20;

	private static boolean gambling(EventDef def) {
		return def.channels().contains("gamble");
	}

	/** An event is over this many ticks before the next one comes, so that its place is free again. */
	private static final int LAST = 2;

	private void close(Active a) {
		if (a.over) return;
		a.over = true;
		if (a.started) {
			match.sound(Sounds.EVENT_END, 0.6F, 1);
			before = a.def.id();
			beforeEnd = match.runningTicks();
		}
		a.run.finish();
	}

	/** A faulty event must never take the round with it. */
	private void guard(Active a, Runnable action) {
		Active outer = acting;
		acting = a;
		try {
			action.run();
		} catch (RuntimeException e) {
			Lockout.LOGGER.error("Event {} failed and is ended", a.def.id(), e);
			a.over = true;
			a.run.finish();
		} finally {
			acting = outer;
		}
	}

	/** An event that has just let go of a player may still be what makes them hit the ground. */
	private static final int AFTERMATH = 60;

	/**
	 * Whose fault a death is: the event that is dealing the damage, else the one the attacker belongs to, else the most
	 * dangerous one that is going on.
	 */
	private String culprit(DamageSource source) {
		if (acting != null) return acting.def.id();
		if (source.typeHolder().is(Lockout.id("snail"))) return "snail";
		if (hunter != null && (hunter.owns(source.getEntity()) || hunter.owns(source.getDirectEntity()))) return "hunter";
		for (Active a : active) if (a.run.owns(source.getDirectEntity()) || a.run.owns(source.getEntity())) return a.def.id();
		if (source.is(DamageTypeTags.IS_FALL) && !before.isEmpty() && match.runningTicks() - beforeEnd <= AFTERMATH) return before;
		return active.stream().filter(a -> a.started && !a.over && !a.waits)
				.max(java.util.Comparator.comparingInt((Active a) -> a.def.deadly() ? 3 : List.of("good", "mixed", "bad").indexOf(a.def.mood())).thenComparingInt(a -> a.begin))
				.map(a -> a.def.id()).orElse("");
	}

	private void fire() {
		Scene scene = new Scene(match.playing().stream().filter(LivingEntity::isAlive).toList(), match.settings);
		if (scene.players().isEmpty() || active.size() >= MOST_AT_ONCE || active.stream().anyMatch(a -> ALONE.contains(a.def.id()))) return;
		Set<String> busy = new HashSet<>();
		active.forEach(a -> busy.addAll(a.def.channels()));
		sinceSpecial++;
		for (String id : match.eventQueue.ids()) {
			EventDef def = Catalog.ALL.get(id);
			if (match.runningTicks() - suited.getOrDefault(id, -PATIENCE - 1) > PATIENCE) continue;
			// It wants everybody for itself and waits until the others are through. Nothing new starts until then.
			if (!fits(def)) return;
			if (def.channels().stream().anyMatch(busy::contains)) {
				// A random event must not take the place this one is waiting for.
				busy.addAll(def.channels());
				continue;
			}
			match.eventQueue.remove(id);
			suited.remove(id);
			picker.remember(def.entry());
			if (def.special()) sinceSpecial = 0;
			launch(def);
			return;
		}
		String specials = match.settings.get("event_specials");
		boolean special = !specials.equals("off") && sinceSpecial > (specials.equals("often") ? 4 : 9)
				&& match.server.overworld().getRandom().nextInt(specials.equals("often") ? 2 : 5) == 0;
		EventPicker.Entry pick = special ? picker.pick(eligible(scene, true), busy) : null;
		if (pick != null) sinceSpecial = 0;
		else pick = picker.pick(eligible(scene, false), busy);
		if (pick != null) launch(Catalog.ALL.get(pick.id()));
	}

	/** Whether the situation allows the event, apart from others that are still running. */
	boolean possible(EventDef def) {
		Scene scene = new Scene(match.playing().stream().filter(LivingEntity::isAlive).toList(), match.settings);
		return !scene.players().isEmpty() && !(snail != null && def.id().equals("snail")) && !(hunter != null && def.id().equals("hunter")) && def.when().test(scene);
	}

	private List<EventPicker.Entry> eligible(Scene scene, boolean special) {
		List<EventPicker.Entry> list = new ArrayList<>();
		for (EventDef def : Catalog.ALL.values()) {
			if (def.special() != special || snail != null && def.id().equals("snail") || (hunter != null || hunted) && def.id().equals("hunter")) continue;
			if (def.category().equals("camera") ? !match.settings.on("event_camera") : !special && !match.settings.on("ev_" + def.category())) continue;
			if (fits(def) && def.when().test(scene)) list.add(def.entry());
		}
		return list;
	}

	private void launch(EventDef def) {
		double power = switch (match.settings.get("event_intensity")) {
			case "calm" -> 0.6;
			case "wild" -> 1.5;
			default -> 1;
		};
		if (ALONE.contains(def.id())) clearFor(def);
		Run run = def.factory().get();
		run.init(this, match, def, power);
		int begin = match.runningTicks() + (def.quiet() ? 0 : def.warning() * 20);
		run.length = length(def, begin);
		active.add(new Active(def, run, begin));
		if (gambling(def) && next < begin + GAMBLING) {
			next = begin + GAMBLING;
			gap = next - match.runningTicks();
		}
		happened++;
		if (def.warning() > 0 && !def.quiet()) match.sound(def.special() ? Sounds.EVENT_SPECIAL : Sounds.EVENT_WARN, 0.9F, 1);
		match.markDirty();
	}

	/** Test command: starts an event right away and ends the others that are in its way. */
	public boolean trigger(String id) {
		if (id.equals("none")) {
			active.forEach(this::close);
			active.clear();
			repeal();
			snail = null;
			dismiss();
			match.markDirty();
			return true;
		}
		EventDef def = Catalog.ALL.get(id);
		if (def == null || !match.state().isPlaying()) return false;
		active.stream().filter(a -> a.def.id().equals(id) || a.def.channels().stream().anyMatch(def.channels()::contains)).toList().forEach(a -> {
			close(a);
			active.remove(a);
		});
		launch(def);
		return true;
	}

	Review review() {
		return review;
	}

	/** Whether this event is announced or running. */
	boolean pending(String id) {
		return active.stream().anyMatch(a -> !a.over && a.def.id().equals(id));
	}

	/** Takes back everything events have done to the players and to each other, also what is meant to stay for the rest of a run. */
	void wipe() {
		endAll();
		hunted = false;
		lostHearts.clear();
		fortune.clear();
		forever.clear();
		mlg.clear();
		for (ServerPlayer player : match.online()) {
			genes.forget(player);
			hearts(player);
			forever.giveBack(player);
			returnTools(player);
			Forever.clean(player);
			Surge.calm(player);
			HomingBow.calm(player);
			GatlingBow.calm(player);
			SwapBow.calm(player);
			ArrowRide.calm(player);
		}
		vault.tick();
		WorldEvents.normalClock(match.server);
		match.server.tickRateManager().setFrozen(false);
		match.server.tickRateManager().setTickRate(20);
	}

	public static List<String> diseases() {
		return java.util.Arrays.stream(Disease.values()).map(d -> d.id).toList();
	}

	/** For tests: exactly this disease. Starts the event if nobody is ill yet. */
	public boolean infect(ServerPlayer p, String disease, int strength) {
		if (active.stream().noneMatch(a -> a.run instanceof Sick) && !trigger("diseases")) return false;
		for (Active a : active) for (Disease d : Disease.values()) if (a.run instanceof Sick sick && a.started && d.id.equals(disease)) return sick.infect(p, d, strength);
		return false;
	}

	public static List<String> geneNames() {
		return java.util.stream.Stream.concat(java.util.Arrays.stream(Gene.values()).map(g -> g.id), java.util.stream.Stream.of("none")).toList();
	}

	/** For tests: this gene at once, without a doctor, or none at all. */
	public boolean splice(ServerPlayer p, String gene) {
		if (gene.equals("none")) return genes.forget(p);
		for (Gene g : Gene.values()) if (g.id.equals(gene) && genes.fits(p, g)) {
			genes.give(p, g);
			return true;
		}
		return false;
	}

	Rooms rooms() {
		return rooms;
	}

	/** Deaths until the run is over, -1 for as many as anybody likes. */
	int lives() {
		return lives;
	}

	Fortune fortune() {
		return fortune;
	}

	Genes genes() {
		return genes;
	}

	Vault vault() {
		return vault;
	}

	Friends friends() {
		return friends;
	}

	Drugs drugs() {
		return drugs;
	}

	Feast feast() {
		return feast;
	}

	Bangs bangs() {
		return bangs;
	}

	Dubs dubs() {
		return dubs;
	}

	@Override
	public void closing() {
		regrowth.clear();
	}

	Regrowth regrowth() {
		return regrowth;
	}

	private void endAll() {
		repeal();
		drugs.clear();
		feast.clear();
		bangs.clear();
		strikes.clear();
		friends.clear();
		surf.clear();
		Phase.clear(false);
		active.forEach(this::close);
		active.clear();
		soft.clear();
		feather.clear();
		snail = null;
		dismiss();
		regrowth.clear();
		history.clear();
		match.halt(false);
	}

	@Override
	public void enter(GameState state) {
		if (state == GameState.FINISHED) {
			ended = true;
			match.eventQueue.clear();
		}
		if (state == GameState.FINISHED || state == GameState.RESET) endAll();
	}

	@Override
	public void end() {
		// What was lined up after the end is meant for the next round.
		if (!ended) match.eventQueue.clear();
		endAll();
	}

	// ------------------------------------------------------------------ players

	@Override
	public void apply(ServerPlayer player, PlayerData data) {
		if (!match.isPlaying(player)) return;
		hearts(player);
		fortune.apply(player);
		genes.apply(player);
		for (Active a : List.copyOf(active)) if (a.started && !a.over && !a.waits) guard(a, () -> a.run.join(player));
		law(() -> book.join(player));
	}

	@Override
	public void remove(ServerPlayer player) {
		active.forEach(a -> a.run.forget(player));
		if (book != null) book.forget(player);
		Match.modifier(player, Attributes.MAX_HEALTH, "lost_hearts", 0, AttributeModifier.Operation.ADD_VALUE);
		Match.modifier(player, Attributes.MAX_HEALTH, "stolen_hearts", 0, AttributeModifier.Operation.ADD_VALUE);
		fortune.remove(player);
		genes.remove(player);
		forever.giveBack(player);
	}

	private void hearts(ServerPlayer player) {
		Match.modifier(player, Attributes.MAX_HEALTH, "lost_hearts", -2 * lostHearts.getOrDefault(player.getUUID(), 0), AttributeModifier.Operation.ADD_VALUE);
		if (player.isAlive() && player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
	}

	/** Until the next death. Three hearts always stay, otherwise nobody could go on. */
	void loseHeart(ServerPlayer player) {
		if (player.getMaxHealth() <= 6) return;
		lostHearts.merge(player.getUUID(), 1, Integer::sum);
		hearts(player);
		match.markDirty();
	}

	void release(Snail snail) {
		this.snail = snail;
		match.markDirty();
	}

	void release(Hunter hunter) {
		dismiss();
		this.hunter = hunter;
		match.markDirty();
	}

	private void dismiss() {
		if (hunter != null) hunter.remove();
		hunter = null;
	}

	/** For the tests. */
	Hunter hunter() {
		return hunter;
	}

	TimeEvents.History history() {
		return history;
	}

	/** Death without a way out, for the one event that is about exactly that. */
	void execute(ServerPlayer player, DamageSource source) {
		untouchable.add(player.getUUID());
		try {
			player.setInvulnerableTime(0);
			player.hurtServer(player.level(), source, Float.MAX_VALUE);
		} finally {
			untouchable.remove(player.getUUID());
		}
	}

	void hardLanding(ServerPlayer player) {
		soft.remove(player.getUUID());
		feather.remove(player.getUUID());
	}

	/** An event ends while somebody is up in the air because of it. */
	void featherLanding(ServerPlayer player, int ticks) {
		feather.merge(player.getUUID(), match.runningTicks() + ticks, Math::max);
	}

	void softLanding(ServerPlayer player, int ticks) {
		soft.merge(player.getUUID(), match.runningTicks() + ticks, Math::max);
	}

	/** Damage by an event. Leaves at least one heart if the host chose calm. */
	void gentle(ServerPlayer player, DamageSource source, double amount) {
		float most = !match.settings.get("event_intensity").equals("calm") ? Float.MAX_VALUE : player.getHealth() + player.getAbsorptionAmount() - 2;
		if (most <= 0) return;
		untouchable.add(player.getUUID());
		try {
			player.setInvulnerableTime(0);
			player.hurtServer(player.level(), source, (float) Math.min(amount, most));
		} finally {
			untouchable.remove(player.getUUID());
		}
	}

	/** The answer to a mistake. Goes past armour and may be the last one, unless the host chose calm. */
	void punish(ServerPlayer player, double amount, ResourceKey<DamageType> type) {
		float most = !match.settings.get("event_intensity").equals("calm") ? Float.MAX_VALUE : player.getHealth() + player.getAbsorptionAmount() - 1;
		if (most <= 0) return;
		untouchable.add(player.getUUID());
		try {
			player.setInvulnerableTime(0);
			player.hurtServer(player.level(), new DamageSource(match.server.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type)), (float) Math.min(amount, most));
		} finally {
			untouchable.remove(player.getUUID());
		}
	}

	/** Is anybody a witch right now? */
	boolean witches() {
		return active.stream().anyMatch(a -> a.run.def.id().equals("be_witch") || a.run.def.id().equals("be_anything"));
	}

	Forever forever() {
		return forever;
	}

	/** A small picture of somebody's screen for the others. */
	public void picture(ServerPlayer player, byte[] image) {
		if (match.isPlaying(player)) running((r, a) -> {
			if (r instanceof CrewEvents.Split split) split.picture(player, image);
		});
	}

	/** Somebody has dubbed the sound they were given. */
	public void recording(ServerPlayer player, byte[] clip) {
		if (match.isPlaying(player)) running((r, a) -> {
			if (r instanceof VoiceOver event) event.record(player, clip);
		});
	}

	void succeeded(ServerPlayer player) {
		match.data(player).count("passed", 1);
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "");
		tag.putString("what", "success");
		match.effect(player, "event", tag);
	}

	/** Before anything is dropped. Whoever survives after all gets a new potion right away. */
	@Override
	public boolean allowDeath(ServerPlayer player, DamageSource source) {
		chronicle.dying(player, culprit(source));
		mlg.end(player);
		forever.giveBack(player);
		running((r, a) -> r.dying(player, source));
		return true;
	}

	@Override
	public void onLeave(ServerPlayer player) {
		mlg.end(player);
		running((r, a) -> r.leave(player));
	}

	@Override
	public void onDeath(ServerPlayer player, DamageSource source) {
		match.data(player).count("deaths", 1);
		chronicle.died(player);
		drugs.forget(player);
		feast.forget(player);
		bangs.forget(player);
		forever.died(player);
		lostHearts.remove(player.getUUID());
		hearts(player);
		active.forEach(a -> a.run.forget(player));
		if (book != null) book.forget(player);
		boolean out = lives > 0 && --lives == 0;
		if (out || match.settings.on("event_death_ends")) match.finish(null);
		match.markDirty();
	}

	/** The end of a run: the dragon falls. */
	@Override
	public void dragonDefeated() {
		if (won || !match.state().isPlaying()) return;
		won = true;
		match.markDirty();
		if (match.settings.get("event_goal").equals("dragon")) match.finish(team());
	}

	/** The host has seen enough. Without a dragon to beat this is the regular end. */
	@Override
	public void endRun() {
		if (review != null) {
			match.leaveReview();
			return;
		}
		boolean endless = match.settings.get("event_goal").equals("endless");
		match.finish(won || endless ? team() : null);
	}

	private Integer team() {
		List<ServerPlayer> all = match.participants();
		return all.isEmpty() ? null : match.data(all.getFirst()).team;
	}

	Rulebook rules() {
		if (book == null) book = new Rulebook(this, match);
		return book;
	}

	/** For tests: as if everybody had voted for it. */
	public boolean rule(String id) {
		return match.state().isPlaying() && rules().add(id);
	}

	private void repeal() {
		Rulebook old = book;
		book = null;
		if (old != null) old.finish();
	}

	/** A mistake in one rule ends the rules and not the round. */
	private void law(Runnable action) {
		if (book == null) return;
		try {
			action.run();
		} catch (RuntimeException e) {
			Lockout.LOGGER.error("The rules failed and are gone", e);
			repeal();
			match.markDirty();
		}
	}

	private void running(BiConsumer<Run, Active> action) {
		law(() -> action.accept(book, null));
		for (Active a : List.copyOf(active)) if (a.started && !a.over && !a.waits) guard(a, () -> action.accept(a.run, a));
	}

	@Override
	public float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		// Nobody dies while writing down what they think.
		if (review != null && review.reads(player)) return 0;
		if (untouchable.contains(player.getUUID())) return amount;
		if (match.halted()) return 0;
		if (Friends.is(source.getEntity())) return 0;
		if (drugs.lying(player) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return 0;
		float[] value = {amount};
		if (source.is(DamageTypeTags.IS_FALL)) for (Active a : active) if (a.started && !a.over && a.run.falls(player)) return a.run.damageTaken(player, source, amount);
		running((r, a) -> value[0] = r.damageTaken(player, source, value[0]));
		if (source.is(DamageTypeTags.IS_FALL) && mlg.catches(player)) return 0;
		if (source.is(DamageTypeTags.IS_FALL)) value[0] = surf.fall(player, value[0]);
		if (source.is(DamageTypeTags.IS_FALL) && feather.containsKey(player.getUUID())) return 0;
		if (source.is(DamageTypeTags.IS_FALL) && soft.containsKey(player.getUUID())) {
			value[0] = Math.min(value[0] * 0.35F, Math.max(0, player.getHealth() + player.getAbsorptionAmount() - 4));
		}
		return value[0];
	}

	@Override
	public float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		float[] value = {amount};
		running((r, a) -> value[0] = r.damageDealt(player, victim, source, value[0]));
		if (source.getDirectEntity() == player && victim != player) {
			friends.attack(player, victim);
			genes.hit(player, victim);
		}
		return value[0];
	}

	@Override
	public float harm(LivingEntity victim, DamageSource source, float amount) {
		if (untouchable.contains(victim.getUUID())) return amount;
		float[] value = {amount};
		running((r, a) -> value[0] = r.harm(victim, source, value[0]));
		return value[0];
	}

	@Override
	public void onHarmed(LivingEntity victim, DamageSource source, float taken) {
		running((r, a) -> r.harmed(victim, source, taken));
	}

	@Override
	public void onStrike(ServerPlayer player, Entity target) {
		if (player.isAlive()) running((r, a) -> r.struck(player, target));
	}

	@Override
	public double knockback(LivingEntity victim, DamageSource source, double power) {
		double[] value = {power};
		running((r, a) -> value[0] = r.knockback(victim, source, value[0]));
		return value[0];
	}

	@Override
	public void onInventory(ServerPlayer player) {
		if (!active.isEmpty()) running((r, a) -> r.inventory(player));
	}

	@Override
	public ItemStack crafted(ServerPlayer player, net.minecraft.world.item.crafting.CraftingRecipe recipe, ItemStack result) {
		ItemStack[] value = {result};
		running((r, a) -> value[0] = r.crafted(player, recipe, value[0]));
		return value[0];
	}

	@Override
	public void onHurt(ServerPlayer player, DamageSource source, float damage) {
		chronicle.hurt(player, source, damage);
		running((r, a) -> r.hurt(player, source, damage));
	}

	@Override
	public void onKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
		match.data(player).count("kills", 1);
		running((r, a) -> r.kill(player, victim));
	}

	@Override
	public void onFallen(LivingEntity victim) {
		running((r, a) -> r.fallen(victim));
	}

	@Override
	public void onPunch(ServerPlayer player) {
		if (player.isAlive()) running((r, a) -> r.punch(player));
	}

	@Override
	public boolean allowDrop(ServerPlayer player) {
		// From the announcement on, otherwise everybody would be done with it before it begins.
		for (Active a : active) {
			if (a.over || a.waits || !a.run.holdsItems()) continue;
			a.run.say(player, "held");
			return false;
		}
		return true;
	}

	@Override
	public boolean reserved(ServerPlayer player, int slot) {
		boolean[] value = {forever.reserved(player, slot)};
		running((r, a) -> value[0] |= r.reserves(player, slot));
		return value[0];
	}

	@Override
	public void onEat(ServerPlayer player, ItemStack food) {
		match.data(player).count("eaten", 1);
		running((r, a) -> r.eat(player, food));
	}

	@Override
	public void onStat(ServerPlayer player, Stat<?> stat, int amount) {
		if (stat.getValue() instanceof net.minecraft.resources.Identifier id) {
			if (id.getPath().endsWith("_one_cm")) match.data(player).count("distance", amount);
			else if (id.equals(net.minecraft.stats.Stats.JUMP)) match.data(player).count("jumps", amount);
		}
		if (!active.isEmpty() || book != null) running((r, a) -> r.stat(player, stat, amount));
	}

	@Override
	public void onBlockBroken(ServerPlayer player, BlockPos pos, BlockState state) {
		match.data(player).count("mined", 1);
		forever.broken(player, pos, state);
		running((r, a) -> r.broken(player, pos, state));
	}

	@Override
	public void onInteract(ServerPlayer player, Entity entity, ItemStack used, boolean fed) {
		running((r, a) -> r.interact(player, entity, used));
	}

	@Override
	public List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		List<List<ItemStack>> value = new ArrayList<>(List.of(drops));
		running((r, a) -> value.set(0, r.drops(player, state, pos, value.getFirst())));
		return Forever.drops(player, state, pos, tool, value.getFirst());
	}

	@Override
	public boolean useBlock(ServerPlayer player, BlockPos pos) {
		boolean[] done = {false};
		if (drugs.lying(player)) return true;
		running((r, a) -> done[0] |= r.useBlock(player, pos));
		return done[0];
	}

	@Override
	public double visibility(ServerPlayer player, Entity looker) {
		if (drugs.lying(player)) return 0;
		double[] value = {1};
		running((r, a) -> value[0] *= r.visibility(player));
		return value[0];
	}

	@Override
	public float naturalHealing(ServerPlayer player, float amount) {
		float[] value = {amount};
		running((r, a) -> value[0] = r.healing(player, value[0]));
		return value[0];
	}

	@Override
	public boolean allowUse(ServerPlayer player, ItemStack stack, BlockState block) {
		boolean[] value = {!drugs.lying(player) && !(stack.has(Marks.SURF) && surf.rides(player))};
		running((r, a) -> value[0] &= r.allowUse(player, stack, block));
		if (value[0] && block.isAir() && stack.has(dev.lockout.game.Marks.BOOMERANG) && forever.hurl(player, stack)) return false;
		return value[0];
	}

	@Override
	public boolean allowBreak(ServerPlayer player, BlockPos pos, BlockState state) {
		boolean[] value = {true};
		running((r, a) -> value[0] &= r.allowBreak(player));
		return value[0];
	}

	@Override
	public boolean allowPlace(ServerPlayer player, BlockPos pos) {
		boolean[] value = {true};
		running((r, a) -> value[0] &= r.allowPlace(player));
		return value[0];
	}

	@Override
	public void placed(ServerPlayer player, BlockPos pos, ItemStack stack, net.minecraft.core.Direction face) {
		running((r, a) -> r.placed(player, pos, stack, face));
	}

	@Override
	public int experience(ServerPlayer player, int amount) {
		int[] value = {amount};
		running((r, a) -> value[0] = r.experience(player, value[0]));
		return genes.experience(player, value[0]);
	}

	@Override
	public float exhaustion(ServerPlayer player, float amount) {
		float[] value = {amount};
		running((r, a) -> value[0] = r.exhaustion(player, value[0]));
		return genes.exhaustion(player, value[0]);
	}

	@Override
	public int durability(ServerPlayer player, ItemStack stack, int amount) {
		int[] value = {amount};
		running((r, a) -> value[0] = r.durability(player, value[0]));
		return value[0];
	}

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		if (!action.action().equals("event") || !match.isPlaying(player)) return false;
		if (Glock.action(match, player, action.target())) return false;
		if (hardware.action(player, action.target(), action.value()) || surf.action(player, action.target(), action.value())) return false;
		running((r, a) -> r.action(player, action.target(), action.value()));
		return false;
	}

	// ------------------------------------------------------------------ sync and storage

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		CompoundTag events = new CompoundTag();
		events.putInt("next", next);
		// The countdown stands still.
		if (review != null) review.write(events);
		if (alone() || down || match.halted() || review != null) events.putInt("paused", next - match.runningTicks());
		events.putInt("interval", Math.max(gap, match.settings.getInt("event_interval") * 20));
		events.putInt("lives", lives);
		events.putInt("happened", happened);
		events.putBoolean("won", won);
		if (snail != null) events.put("snail", snail.view());
		if (hunter != null) events.put("hunter", hunter.view());
		drugs.write(events, viewer);
		genes.write(events);
		feast.write(events, viewer);
		bangs.write(events, viewer);
		ListTag list = new ListTag();
		for (Active a : active) {
			if (a.over || a.waits) continue;
			CompoundTag t = new CompoundTag();
			t.putString("id", a.def.id());
			t.putInt("begin", a.begin);
			t.putInt("end", a.begin + a.run.length + (a.def.seconds() > 0 ? LAST : 0));
			CompoundTag extra = a.run.data.copy();
			a.run.write(viewer, extra);
			t.put("data", extra);
			list.add(t);
		}
		events.put("active", list);
		if (book != null) events.put("rules", book.view());
		tag.put("events", events);
		if (match.state() == GameState.FINISHED || match.state() == GameState.CEREMONY) {
			tag.put("result", chronicle.result());
		}
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("next", next);
		tag.putInt("happened", happened);
		tag.putInt("lives", lives);
		tag.putInt("sinceSpecial", sinceSpecial);
		tag.putBoolean("won", won);
		tag.putBoolean("review", review != null);
		CompoundTag seen = new CompoundTag();
		picker.history().forEach(seen::putInt);
		tag.put("seen", seen);
		if (snail != null) tag.put("snail", snail.save());
		if (hunter != null) tag.put("hunter", hunter.save());
		tag.putBoolean("hunted", hunted);
		CompoundTag hearts = new CompoundTag();
		lostHearts.forEach((id, n) -> hearts.putInt(id.toString(), n));
		tag.put("hearts", hearts);
		tag.put("rooms", rooms.save());
		tag.put("fortune", fortune.save());
		tag.put("genes", genes.save());
		tag.put("thefts", forever.save());
		tag.put("deaths", chronicle.save());
		tag.put("dubs", dubs.save());
		tag.put("kept", forever.saveKept());
		List<ItemStack> held = new ArrayList<>();
		for (Active a : active) if (a.started && !a.over && a.run instanceof SharedBar bar) held.addAll(bar.held());
		tag.put("vault", vault.save(held));
		if (book != null) tag.putString("rules", book.save());
		return tag;
	}

	/** Running events are not continued after a restart. Their blocks and entities are already cleaned up. */
	@Override
	public void load(CompoundTag tag) {
		WorldEvents.normalClock(match.server);
		match.server.tickRateManager().setFrozen(false);
		match.server.tickRateManager().setTickRate(20);
		tag.getCompound("snail").ifPresent(t -> snail = Snail.load(this, match, t));
		tag.getCompound("hunter").ifPresent(t -> hunter = Hunter.load(this, match, t));
		hunted = tag.getBooleanOr("hunted", false);
		CompoundTag hearts = tag.getCompoundOrEmpty("hearts");
		hearts.keySet().forEach(k -> lostHearts.put(UUID.fromString(k), hearts.getIntOr(k, 0)));
		rooms.load(tag.getCompoundOrEmpty("rooms"));
		fortune.load(tag.getCompoundOrEmpty("fortune"));
		genes.load(tag.getCompoundOrEmpty("genes"));
		forever.load(tag.getListOrEmpty("thefts"));
		chronicle.load(tag.getListOrEmpty("deaths"));
		dubs.load(tag.getListOrEmpty("dubs"));
		forever.loadKept(tag.getCompoundOrEmpty("kept"));
		vault.load(tag.getCompoundOrEmpty("vault"));
		tag.getString("rules").ifPresent(saved -> rules().load(saved));
		picker = new EventPicker(match.roundSeed() + tag.getIntOr("happened", 0));
		next = tag.getIntOr("next", FIRST);
		happened = tag.getIntOr("happened", 0);
		lives = tag.getIntOr("lives", -1);
		sinceSpecial = tag.getIntOr("sinceSpecial", 0);
		won = tag.getBooleanOr("won", false);
		if (tag.getBooleanOr("review", false)) review = new Review(this, match);
		CompoundTag seen = tag.getCompoundOrEmpty("seen");
		Map<String, Integer> history = new HashMap<>();
		seen.keySet().forEach(k -> history.put(k, seen.getIntOr(k, 0)));
		picker.restore(history);
	}
}
