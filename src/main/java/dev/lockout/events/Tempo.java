package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

/** One watch for everybody, one speed for the whole world. Clients run along with it, see TempoView. */
public final class Tempo extends Run {
	public static final int LEAST = 1, NORMAL = 20, MOST = 100;
	/** Longest gap between two ticks that still counts. Anything beyond is a paused game. */
	private static final long GAP = 2000;
	/** How long a computer that could not keep up is spared before somebody may try again. */
	private static final long REST = 8000;

	private int rate = NORMAL;
	private String who = "";
	/** Real time, because ticks have no fixed length here. */
	private double left;
	private long last;
	private long told;
	/** Highest speed this computer has turned out to manage. */
	private int ceiling = MOST;
	private long ceilingUntil;
	private int behind;

	/** Where the hand of the watch points, 0 to 1. Normal speed is at the top. */
	public static float dial(float rate) {
		return Math.clamp(rate <= NORMAL ? 0.5F * (rate - LEAST) / (NORMAL - LEAST) : 0.5F + 0.5F * (rate - NORMAL) / (MOST - NORMAL), 0, 1);
	}

	@Override
	protected void start() {
		left = def.seconds() * 1000.0;
		last = Util.getMillis();
		match.server.tickRateManager().setTickRate(NORMAL);
		tell(null, 0);
	}

	@Override
	protected void join(ServerPlayer p) {
		if (DreamEvents.hand(this, p, Marks.TEMPO_WATCH)) sound(p, SoundEvents.BEACON_ACTIVATE, 0.7F, 1.7F);
	}

	@Override
	protected void tick() {
		long now = Util.getMillis();
		left -= Math.min(now - last, GAP);
		last = now;
		spare(now);
		measure();
		if (now - told >= 1000) {
			// Whoever had full pockets gets the watch as soon as there is room.
			each(p -> {
				if (!has(p) && p.getInventory().getFreeSlot() >= 0) join(p);
			});
			tell(null, 0);
		}
	}

	private static boolean has(ServerPlayer p) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Marks.TEMPO_WATCH)) return true;
		return false;
	}

	/** The event ends after so many real seconds, whatever number of ticks that is. */
	private void measure() {
		length = left <= 0 ? time : time + (int) Math.ceil(left * rate / 1000);
	}

	/** Goes down to what the computer manages, without a word. */
	private void spare(long now) {
		double cost = match.server.getAverageTickTimeNanos() / 1e6;
		behind = rate > NORMAL && cost * rate > 970 ? behind + 1 : 0;
		if (behind < rate / 2) return;
		behind = 0;
		ceiling = Math.clamp((long) (920 / cost), NORMAL, MOST);
		ceilingUntil = now + REST;
		if (rate > ceiling) set(ceiling);
	}

	private void set(int next) {
		rate = next;
		match.server.tickRateManager().setTickRate(rate);
		measure();
		tell(null, 0);
	}

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.equals("tempo") || value == 0 || !p.isAlive() || !p.getMainHandItem().is(Marks.TEMPO_WATCH)) return;
		int most = Util.getMillis() < ceilingUntil ? ceiling : MOST;
		int next = Math.clamp(rate + Math.clamp(value, -MOST, MOST), LEAST, Math.max(most, rate));
		int turned = next - rate;
		if (turned != 0) {
			who = p.getPlainTextName();
			set(next);
		}
		tell(p, turned);
		sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.7F, 0.6F + 1.3F * dial(rate));
		if (turned == 0) sound(p, SoundEvents.DISPENSER_FAIL, 0.5F, 1.4F);
	}

	/** Right away and not with the next tick, which may be a second away. */
	private void tell(ServerPlayer by, int turned) {
		told = Util.getMillis();
		data.putInt("rate", rate);
		data.putInt("left", (int) Math.max(0, left));
		data.putString("who", who);
		match.markDirty();
		CompoundTag tag = data.copy();
		if (by != null) {
			tag.putInt("entity", by.getId());
			tag.putInt("turned", turned);
		}
		showAll("tempo", tag);
	}

	@Override
	protected void stop() {
		match.server.tickRateManager().setTickRate(NORMAL);
		for (ServerPlayer p : match.online()) {
			DreamEvents.takeBack(p, Marks.TEMPO_WATCH);
			softLanding(p, 100);
			sound(p, SoundEvents.BEACON_DEACTIVATE, 0.8F, 1.3F);
		}
	}
}
