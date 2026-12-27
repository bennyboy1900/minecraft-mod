package dev.lockout;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

/** Own sound events. What they are made of is written in tools/sounds.py. */
public final class Sounds {
	public static final SoundEvent HOVER = register("ui.hover");
	public static final SoundEvent CLICK = register("ui.click");
	public static final SoundEvent CHANGE = register("ui.change");
	public static final SoundEvent DENY = register("ui.deny");
	public static final SoundEvent JOIN = register("ui.join");
	public static final SoundEvent READY = register("ui.ready");
	public static final SoundEvent TICK = register("show.tick");
	public static final SoundEvent GO = register("show.go");
	public static final SoundEvent INTRO = register("show.intro");
	public static final SoundEvent REEL_TICK = register("show.reel_tick");
	public static final SoundEvent REEL_STOP = register("show.reel_stop");
	public static final SoundEvent REVEAL = register("show.reveal");
	public static final SoundEvent REVEAL_RARE = register("show.reveal_rare");
	public static final SoundEvent REVEAL_LEGENDARY = register("show.reveal_legendary");
	public static final SoundEvent BID = register("show.bid");
	public static final SoundEvent OUTBID = register("show.outbid");
	public static final SoundEvent FINAL_CALL = register("show.final_call");
	public static final SoundEvent SOLD = register("show.sold");
	public static final SoundEvent PASSED = register("show.passed");
	public static final SoundEvent CLAIM = register("play.claim");
	public static final SoundEvent CLAIM_OTHER = register("play.claim_other");
	public static final SoundEvent LEAD = register("play.lead");
	public static final SoundEvent MATCH_POINT = register("play.match_point");
	public static final SoundEvent VICTORY = register("play.victory");
	public static final SoundEvent ABILITY = register("play.ability");
	public static final SoundEvent ABILITY_READY = register("play.ability_ready");
	public static final SoundEvent EVENT_WARN = register("event.warn");
	public static final SoundEvent EVENT_START = register("event.start");
	public static final SoundEvent EVENT_SPECIAL = register("event.special");
	public static final SoundEvent EVENT_END = register("event.end");
	/** By category of the event. */
	private static final Map<String, SoundEvent> EVENT_STARTS = family("event.start_", "physics", "body", "mechanics", "challenge", "world", "loot", "camera", "mobs", "multiplayer", "rules");
	/** By animation of the reward. */
	private static final Map<String, SoundEvent> ENTRANCES = family("stage.", "orbit", "ender", "fire", "pulse", "build", "mine", "life", "time", "water", "spring", "lightning", "wind", "freeze", "timber", "totem");
	/** Pieces of the song for the game with the chairs. */
	public static final java.util.List<SoundEvent> JERUSALEM = java.util.stream.IntStream.rangeClosed(1, 5).mapToObj(i -> register("event.jerusalem_" + i)).toList();
	/** Somebody falls to pieces in the world of bricks. */
	public static final SoundEvent BRICK_DEATH = register("event.brick_death");
	static {
		// Mixed by tools/party_sounds.py. They are looked up by name where they are needed.
		for (String s : java.util.List.of("falling", "land", "sizzle", "cut", "paper", "rumble", "fart")) register("doener." + s);
		for (String s : java.util.List.of("light", "fuse", "whistle", "throw", "bounce", "lil_pop", "noise_complaint", "screamer", "no_warranty", "uninstaller", "tinnitus", "midnight",
				"arrive", "boot", "door_open", "door", "engine", "horn", "tires")) register("boeller." + s);
		for (String s : java.util.List.of("start", "horn", "pop", "bump", "scrape", "crash", "total", "explode", "motor")) register("car." + s);
	}

	public static final SoundEvent SWAP = register("swap.swap");
	public static final SoundEvent SWAP_WARN = register("swap.warn");
	public static final SoundEvent SWAP_TRAP = register("swap.trap");
	public static final SoundEvent GAMBLE_PLING = register("gamble.pling");
	public static final SoundEvent GAMBLE_TICK = register("gamble.tick");
	public static final SoundEvent GAMBLE_INSERT = register("gamble.insert");
	public static final SoundEvent GAMBLE_UNLOCK = register("gamble.unlock");
	public static final SoundEvent GAMBLE_WIN = register("gamble.win");
	public static final SoundEvent GAMBLE_JACKPOT = register("gamble.jackpot");
	public static final SoundEvent GAMBLE_MEH = register("gamble.meh");
	public static final SoundEvent GAMBLE_LOSE = register("gamble.lose");
	public static final SoundEvent GAMBLE_LAUNCH = register("gamble.launch");
	public static final SoundEvent GAMBLE_CLIMB = register("gamble.climb");
	public static final SoundEvent GAMBLE_BOOM = register("gamble.boom");
	public static final SoundEvent GAMBLE_CASH = register("gamble.cash");
	public static final SoundEvent GAMBLE_MIX = register("gamble.mix");
	public static final SoundEvent GENE_APPEAR = register("gene.appear");
	public static final SoundEvent GENE_SIT = register("gene.sit");
	public static final SoundEvent GENE_OPEN = register("gene.open");
	public static final SoundEvent GENE_HOVER = register("gene.hover");
	public static final SoundEvent GENE_PICK = register("gene.pick");
	public static final SoundEvent GENE_WORK = register("gene.work");
	public static final SoundEvent GENE_DONE = register("gene.done");
	public static final SoundEvent GENE_WAKE = register("gene.wake");
	public static final SoundEvent GENE_POOF = register("gene.poof");
	public static final SoundEvent MOG_ASKED = register("mog.asked");
	public static final SoundEvent MOG_START = register("mog.start");
	public static final SoundEvent MOG_SCAN = register("mog.scan");
	public static final SoundEvent MOG_ROLL = register("mog.roll");
	public static final SoundEvent MOG_SCORE = register("mog.score");
	public static final SoundEvent MOG_TENSION = register("mog.tension");
	public static final SoundEvent MOG_WIN = register("mog.win");
	public static final SoundEvent MOG_LOSE = register("mog.lose");
	public static final SoundEvent MOG_STAMP = register("mog.stamp");
	public static final SoundEvent MARKET_COIN = register("market.coin");
	public static final SoundEvent MARKET_JACKPOT = register("market.jackpot");
	public static final SoundEvent MARKET_BUY = register("market.buy");
	public static final SoundEvent MARKET_BELL = register("market.bell");
	public static final SoundEvent MARKET_THROW = register("market.throw");
	public static final SoundEvent MARKET_STICK = register("market.stick");
	public static final SoundEvent MARKET_BLAST = register("market.blast");
	public static final SoundEvent FORCE_QUEST = register("force.quest");
	public static final SoundEvent FORCE_POINT = register("force.point");
	public static final SoundEvent FORCE_LOST = register("force.lost");
	public static final SoundEvent FORCE_SKIPPED = register("force.skipped");
	public static final SoundEvent QZ_GATE_OPEN = register("quiz.gate_open");
	public static final SoundEvent QZ_GATE_CLOSE = register("quiz.gate_close");
	public static final SoundEvent QZ_TICK = register("quiz.tick");
	public static final SoundEvent QZ_JOKER = register("quiz.joker");
	public static final SoundEvent QZ_THEME = register("quiz.theme");
	public static final SoundEvent QZ_NAME = register("quiz.name");
	public static final SoundEvent QZ_POINTS = register("quiz.points");
	public static final SoundEvent QZ_FORMAT = register("quiz.format");
	public static final SoundEvent QZ_QUESTION = register("quiz.question");
	public static final SoundEvent QZ_LOCK = register("quiz.lock");
	public static final SoundEvent QZ_RIGHT = register("quiz.right");
	public static final SoundEvent QZ_WRONG = register("quiz.wrong");
	public static final SoundEvent QZ_LIFT = register("quiz.lift");
	public static final SoundEvent QZ_COUNT = register("quiz.count");
	public static final SoundEvent QZ_GONG = register("quiz.gong");
	public static final SoundEvent QZ_PLING = register("quiz.pling");
	public static final SoundEvent QZ_NOPE = register("quiz.nope");
	public static final SoundEvent QZ_WHOOSH = register("quiz.whoosh");
	public static final SoundEvent QZ_REVEAL = register("quiz.reveal");
	public static final SoundEvent QZ_BUZZ = register("quiz.buzz");
	public static final SoundEvent QZ_CURTAIN = register("quiz.curtain");
	public static final SoundEvent QZ_JACKPOT = register("quiz.jackpot");
	public static final SoundEvent QZ_FINALE = register("quiz.finale");
	public static final SoundEvent QZ_ROLL = register("quiz.roll");
	public static final SoundEvent QZ_FANFARE = register("quiz.fanfare");
	public static final SoundEvent QZ_STEP = register("quiz.step");
	public static final SoundEvent MOLE_TABLET = register("mole.tablet");
	public static final SoundEvent MOLE_PRESS = register("mole.press");
	public static final SoundEvent MOLE_STAMP = register("mole.stamp");
	public static final SoundEvent MOLE_STEP = register("mole.step");
	public static final SoundEvent MOLE_QUEST = register("mole.quest");
	public static final SoundEvent MOLE_START = register("mole.start");
	public static final SoundEvent MOLE_REVEAL_CREW = register("mole.reveal_crew");
	public static final SoundEvent MOLE_REVEAL_MOLE = register("mole.reveal_mole");
	public static final SoundEvent MOLE_KILL = register("mole.kill");
	public static final SoundEvent MOLE_BODY = register("mole.body");
	public static final SoundEvent MOLE_BELL = register("mole.bell");
	public static final SoundEvent MOLE_ALARM = register("mole.alarm");
	public static final SoundEvent MOLE_FIXED = register("mole.fixed");
	public static final SoundEvent MOLE_BALLOTS = register("mole.ballots");
	public static final SoundEvent MOLE_FALL = register("mole.fall");
	public static final SoundEvent MOLE_SOUL = register("mole.soul");
	public static final SoundEvent MOLE_FINALE = register("mole.finale");
	public static final SoundEvent MOLE_WIN = register("mole.win");
	public static final SoundEvent MOLE_LOSE = register("mole.lose");
	public static final SoundEvent MOLE_HEART = register("mole.heart");
	public static final SoundEvent MUSIC_LOBBY = register("music.lobby");
	public static final SoundEvent MUSIC_AUCTION = register("music.auction");
	public static final SoundEvent MUSIC_CEREMONY = register("music.ceremony");

	/** The robots of the nanobots event. */
	private static final Map<String, SoundEvent> NANO = family("nano.", "burst", "gather", "end", "order", "assemble", "strike", "chop", "slash", "grab", "clank", "alarm", "armor", "armor_off", "menu", "pick", "hover");

	private Sounds() {
	}

	private static SoundEvent register(String name) {
		Identifier id = Lockout.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	private static Map<String, SoundEvent> family(String prefix, String... names) {
		return Arrays.stream(names).collect(Collectors.toMap(name -> name, name -> register(prefix + name)));
	}

	public static SoundEvent eventStart(String category) {
		return EVENT_STARTS.getOrDefault(category, EVENT_START);
	}

	public static SoundEvent entrance(String animation) {
		return ENTRANCES.getOrDefault(animation, ENTRANCES.get("ender"));
	}

	public static SoundEvent nano(String name) {
		return NANO.get(name);
	}

	static void init() {
	}
}
