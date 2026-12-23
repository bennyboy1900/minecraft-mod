package dev.lockout.client.quiz;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.quiz.QuizText;
import dev.lockout.quiz.Studio;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What the client knows about the running show, and the one clock everything on stage follows. */
public final class QuizView {
	/** Somebody behind a desk. Id is null for computer candidates. */
	public record Seat(int index, UUID id, String name, int color, int points, int gain, boolean online, boolean asked, boolean done, String label) {
		public Component title() {
			return Component.literal(name);
		}
	}

	private static CompoundTag raw, data = new CompoundTag(), card = new CompoundTag(), before = new CompoundTag();
	private static List<Seat> seats = List.of();
	private static int clock;
	private static int cardSince, lastCard = -1;

	private QuizView() {
	}

	/** The name of the candidate, when nobody else is on this team. */
	public static String only(int team) {
		String name = null;
		for (CompoundTag c : Tags.compounds(data(), "candidates")) {
			if (c.getIntOr("team", -1) != team) continue;
			if (name != null) return null;
			name = c.getStringOr("name", "");
		}
		return name;
	}

	/** A show is running and the player is in the building. */
	public static boolean here() {
		Minecraft client = Minecraft.getInstance();
		return ClientMatch.present && client.player != null && client.level != null && client.level.dimension() == Lockout.STAGE && Studio.inside(client.player.position());
	}

	public static boolean active() {
		return here() && !data().isEmpty();
	}

	/** The lamps of the studio decide how bright the picture is. The hall has its own light. */
	public static boolean dims() {
		return active() && !QuizCamera.inHall();
	}

	/** How far the building work is, or -1 when nobody waits for it. */
	public static float built() {
		return ClientMatch.is("quiz") ? ClientMatch.raw.getFloatOr("built", -1) : -1;
	}

	public static CompoundTag data() {
		if (raw != ClientMatch.raw) {
			raw = ClientMatch.raw;
			data = raw.getCompoundOrEmpty("quiz");
			if (!data.isEmpty()) read();
		}
		return data;
	}

	private static void read() {
		int now = data.getIntOr("now", 0);
		// A tick more or less is only the network, a jump there would be visible in every movement.
		if (Math.abs(now - clock) > 1) clock = now;
		CompoundTag next = data.getCompoundOrEmpty("card");
		if (next.getIntOr("at", 0) != lastCard) {
			before = card;
			lastCard = next.getIntOr("at", 0);
			cardSince = clock;
		}
		card = next;
		List<Seat> list = new ArrayList<>();
		for (CompoundTag t : Tags.compounds(data, "candidates")) {
			UUID id = t.getIntArray("id").filter(a -> a.length == 4).map(UUIDUtil::uuidFromIntArray).orElse(null);
			list.add(new Seat(list.size(), id, t.getStringOr("name", "?"), t.getIntOr("color", -1), t.getIntOr("points", 0), t.getIntOr("gain", 0), t.getBooleanOr("online", true),
					t.getBooleanOr("in", false), t.getBooleanOr("done", false), t.getStringOr("label", "")));
		}
		seats = list;
	}

	public static void tick() {
		QuizSound.tick();
		if (!active()) return;
		if (!ClientMatch.interrupted) clock++;
		StudioRenderer.tick();
		QuizInput.tick();
		Crowd.tick();
	}

	public static void clear() {
		raw = null;
		data = new CompoundTag();
		card = before = new CompoundTag();
		seats = List.of();
		lastCard = -1;
		QuizHud.clear();
		QuizInput.clear();
		StudioRenderer.clear();
		Crowd.clear();
	}

	// ---- time

	public static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	/** Ticks of the show, smooth between two of them. */
	public static float now() {
		return clock + partial();
	}

	/** Ticks since the moment written down under this name, or -1 when there is none. */
	public static float since(CompoundTag tag, String key) {
		return tag.contains(key) ? Math.max(0, now() - tag.getIntOr(key, 0)) : -1;
	}

	/** Ticks since the big screen changed. */
	static float cardAge() {
		return now() - cardSince;
	}

	// ---- parts of the snapshot

	public static CompoundTag card() {
		data();
		return card;
	}

	static CompoundTag cardBefore() {
		return before;
	}

	public static String type() {
		return card().getStringOr("type", "");
	}

	public static CompoundTag ask() {
		return data().getCompoundOrEmpty("ask");
	}

	public static List<Seat> seats() {
		data();
		return seats;
	}

	public static Seat seat(int index) {
		return index >= 0 && index < seats().size() ? seats().get(index) : null;
	}

	public static int me() {
		return data().getIntOr("me", -1);
	}

	/** Ranking, best first. Whoever sits further left wins a tie. */
	static List<Seat> ranking() {
		return seats().stream().sorted(java.util.Comparator.comparingInt((Seat s) -> -s.points)).toList();
	}

	/** Whether this player is in an arena right now and needs hands, hearts and a normal view. */
	public static boolean playing() {
		return data().contains("play");
	}

	static Component text(String text) {
		return QuizText.of(text);
	}

	static Vec3 desk(int seat) {
		return Studio.desk(seat, Math.max(1, seats().size()));
	}

	static Vec3 place(int seat) {
		return Studio.place(seat, Math.max(1, seats().size()));
	}

	/** The face of a candidate. */
	static Identifier skin(Seat seat) {
		if (seat.id != null && Minecraft.getInstance().getConnection() != null) {
			var info = Minecraft.getInstance().getConnection().getPlayerInfo(seat.id);
			return info != null ? info.getSkin().body().texturePath() : DefaultPlayerSkin.get(seat.id).body().texturePath();
		}
		return Figures.guest(seat.name.hashCode());
	}

	// ---- drawing

	public static void render(PoseStack pose, SubmitNodeCollector out, CameraRenderState camera, float seconds) {
		if (!active()) return;
		StudioRenderer.render(pose, out, camera, seconds);
	}

	/** One-off happenings. */
	public static void accept(CompoundTag tag) {
		switch (tag.getStringOr("what", "")) {
			case "say" -> QuizHud.say(tag);
			case "crowd" -> Crowd.react(tag.getStringOr("mood", "clap"), tag.getFloatOr("power", 1));
			case "pop" -> QuizHud.pop(tag);
			case "confetti" -> StudioRenderer.confetti(tag.getFloatOr("power", 1));
			case "buzz" -> StudioRenderer.press(tag.getIntOr("seat", -1), true);
			case "answered" -> StudioRenderer.press(tag.getIntOr("seat", -1), false);
			case "joker" -> StudioRenderer.joker(tag.getIntOr("seat", -1), tag.getIntOr("which", 0));
			case "mark" -> StudioRenderer.mark(tag);
			case "poll" -> QuizHud.poll(Tags.ints(tag, "shares"));
			default -> {
			}
		}
	}
}
