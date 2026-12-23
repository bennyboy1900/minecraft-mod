package dev.lockout;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Own sound events. Their files are synthesised for this mod, see tools/make_sounds.py. */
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
	public static final SoundEvent SWAP = register("swap.swap");
	public static final SoundEvent SWAP_WARN = register("swap.warn");
	public static final SoundEvent SWAP_TRAP = register("swap.trap");
	public static final SoundEvent MARKET_COIN = register("market.coin");
	public static final SoundEvent MARKET_JACKPOT = register("market.jackpot");
	public static final SoundEvent MARKET_BUY = register("market.buy");
	public static final SoundEvent MARKET_BELL = register("market.bell");
	public static final SoundEvent MUSIC_LOBBY = register("music.lobby");
	public static final SoundEvent MUSIC_AUCTION = register("music.auction");
	public static final SoundEvent MUSIC_CEREMONY = register("music.ceremony");

	private Sounds() {
	}

	private static SoundEvent register(String name) {
		Identifier id = Lockout.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	static void init() {
	}
}
