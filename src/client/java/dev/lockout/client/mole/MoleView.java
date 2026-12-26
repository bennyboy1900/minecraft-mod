package dev.lockout.client.mole;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.core.GameState;
import dev.lockout.mole.Town;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What this client knows about the night shift, and the one clock its pictures follow. */
public final class MoleView {
	/** Somebody on the shift. Whether they are a mole is only in here when this player may know it. */
	public record Person(int index, UUID id, String name, int color, int entity, boolean bot, boolean alive, boolean told, boolean mole, String job, int as, boolean hidden, boolean crate, int caged) {
		public MutableComponent title() {
			return Component.literal(name).withColor(color);
		}

		/** A colour that can be read on dark ground. */
		public int light() {
			return Style.mix(0xFF000000 | color, 0xFFFFFFFF, 0.2F);
		}
	}

	public static final int PINK = 0xFFFF5C9E, CREW = 0xFF63D3FF;
	private static final Map<Integer, PlayerSkin> SKINS = new HashMap<>();
	/** Entities that a scene shows with a double, and until when. */
	private static final Map<Integer, Float> STAGED = new HashMap<>();
	private static CompoundTag raw, data = new CompoundTag();
	private static List<Person> people = List.of();
	private static int clock;
	private static float dark;

	private MoleView() {
	}

	/** The player is in the town, in its mine or above it. */
	public static boolean here() {
		Minecraft client = Minecraft.getInstance();
		return ClientMatch.present && client.player != null && client.level != null && client.level.dimension() == Lockout.STAGE && Town.inside(client.player.position());
	}

	/** The shift itself, from the ring around the bell to the last picture. */
	public static boolean active() {
		return here() && ClientMatch.is("mole") && ClientMatch.state != GameState.CEREMONY && !data().isEmpty() && !phase().equals("sky");
	}

	/** All of this belongs to the trailer. */
	static boolean filmed() {
		return dev.lockout.client.tutorial.TutorialClient.active();
	}

	/** On the airship before the shift. */
	public static boolean gathering() {
		return here() && ClientMatch.is("mole") && phase().equals("sky") && ClientMatch.state == GameState.COUNTDOWN;
	}

	/** How far the building work is, or -1 when nobody waits for it. */
	public static float built() {
		return ClientMatch.is("mole") ? ClientMatch.raw.getFloatOr("built", -1) : -1;
	}

	public static CompoundTag data() {
		if (raw != ClientMatch.raw) {
			raw = ClientMatch.raw;
			data = raw.getCompoundOrEmpty("mole");
			if (!data.isEmpty()) read();
		}
		return data;
	}

	private static void read() {
		int now = data.getIntOr("now", 0);
		if (Math.abs(now - clock) > 1) clock = now;
		List<Person> list = new ArrayList<>();
		for (CompoundTag t : Tags.compounds(data, "people")) {
			UUID id = t.getIntArray("id").filter(a -> a.length == 4).map(UUIDUtil::uuidFromIntArray).orElse(null);
			list.add(new Person(list.size(), id, t.getStringOr("name", "?"), t.getIntOr("color", -1), t.getIntOr("entity", -1), t.getBooleanOr("bot", false), t.getBooleanOr("alive", true),
					t.contains("mole"), t.getBooleanOr("mole", false), t.getStringOr("job", ""), t.getIntOr("as", -1), t.getBooleanOr("hidden", false), t.getBooleanOr("crate", false), t.getIntOr("caged", 0)));
		}
		people = list;
	}

	public static void tick() {
		if (!ClientMatch.is("mole")) {
			TownMap.forget();
			return;
		}
		data();
		if (!here()) return;
		TownMap.prepare();
		if (data.isEmpty()) return;
		if (!ClientMatch.interrupted) clock++;
		for (Person p : people) learn(p);
		STAGED.values().removeIf(until -> until < clock);
		boolean blind = active() && playing() && sabotage().getStringOr("id", "").equals("lights") && !mole() && (alive() || filmed());
		dark = Math.clamp(dark + (blind ? 0.05F : -0.08F), 0, 1);
		MoleScenes.tick();
		Tablet.tick();
		MoleHud.tick();
		MoleWorld.tick();
	}

	private static void learn(Person p) {
		Minecraft client = Minecraft.getInstance();
		if (p.id != null) {
			var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(p.id);
			if (info != null) SKINS.put(p.index, info.getSkin());
			else SKINS.putIfAbsent(p.index, DefaultPlayerSkin.get(p.id));
		} else if (client.level.getEntity(p.entity) instanceof ClientMannequin m) SKINS.put(p.index, m.getSkin());
	}

	public static void clear() {
		raw = null;
		data = new CompoundTag();
		people = List.of();
		STAGED.clear();
		SKINS.clear();
		dark = 0;
		MoleScenes.clear();
		Tablet.clear();
		MoleHud.clear();
		MoleCamera.clear();
		MoleWorld.clear();
	}

	public static void accept(CompoundTag tag) {
		String what = tag.getStringOr("what", "");
		data();
		MoleScenes.accept(what, tag);
		MoleHud.accept(what, tag);
	}

	public static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		if (!here() || !ClientMatch.is("mole")) return;
		SkyLobby.render(pose, out, camera, seconds);
		if (!active()) return;
		MoleWorld.render(pose, out, camera, seconds);
		MoleScenes.render(pose, out, camera, seconds);
		if (filmed()) Tablet.film(pose, out, camera, seconds);
	}

	// ---- time

	public static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	public static float now() {
		return clock + partial();
	}

	public static float since(CompoundTag tag, String key) {
		return tag.contains(key) ? Math.max(0, now() - tag.getIntOr(key, 0)) : -1;
	}

	/** Ticks this part of the shift has lasted. */
	public static float age() {
		return since(data(), "since");
	}

	static boolean calm() {
		return ClientOptions.get().reducedMotion || ClientOptions.get().camera.equals("static");
	}

	// ---- parts of the snapshot

	public static String phase() {
		return data().getStringOr("phase", "");
	}

	public static boolean playing() {
		return phase().equals("play");
	}

	public static List<Person> people() {
		data();
		return people;
	}

	public static Person person(int index) {
		data();
		return index < 0 || index >= people.size() ? null : people.get(index);
	}

	public static Person me() {
		return person(data().getIntOr("me", -1));
	}

	public static boolean mole() {
		Person me = me();
		return me != null && me.mole;
	}

	public static boolean alive() {
		Person me = me();
		return me != null && me.alive;
	}

	public static CompoundTag sabotage() {
		return data().getCompoundOrEmpty("sab");
	}

	/** While the sabotage lasts that makes everybody look the same. */
	static boolean masked() {
		return playing() && sabotage().getStringOr("id", "").equals("masks");
	}

	public static CompoundTag meeting() {
		return phase().equals("meeting") ? data().getCompoundOrEmpty("meeting") : new CompoundTag();
	}

	static List<CompoundTag> quests() {
		return Tags.compounds(data(), "quests");
	}

	static PlayerSkin skin(int index) {
		return masked() ? ClientMannequin.DEFAULT_SKIN : SKINS.getOrDefault(index, ClientMannequin.DEFAULT_SKIN);
	}

	/** Whoever stands for this entity. */
	static Person of(Entity entity) {
		for (Person p : people) if (p.entity == entity.getId() || p.id != null && p.id.equals(entity.getUUID())) return p;
		return null;
	}

	/** Where somebody is on this screen, between two ticks. */
	static Vec3 where(Person p) {
		Entity e = p == null ? null : Minecraft.getInstance().level.getEntity(p.entity);
		return e == null ? null : e.getPosition(partial());
	}

	// ---- how the others look

	static void stage(int index, int ticks) {
		STAGED.put(index, now() + ticks);
	}

	public static boolean hides(Entity entity) {
		if (people.isEmpty() || !active()) return false;
		Person p = of(entity);
		// Villagers and animals do not walk through a scene.
		if (p == null) return entity instanceof Mob && cinema() && entity.position().distanceTo(Minecraft.getInstance().gameRenderer.mainCamera().position()) < 5;
		if (STAGED.containsKey(p.index) || MoleScenes.stands(p.index)) return true;
		// The own shadow and the way of another mole stay visible, so that nobody wonders.
		return p.hidden && !(entity instanceof Player && entity == Minecraft.getInstance().player);
	}

	public static PlayerSkin skin(Player player, PlayerSkin real) {
		if (people.isEmpty() || !ClientMatch.is("mole")) return real;
		Person p = of(player);
		return p == null || p.as < 0 && (!masked() || !p.alive) ? real : skin(p.as);
	}

	/** Names in the colour of the clothes. A mole knows its own kind, and from far away or in the dark nobody can read. */
	public static void extract(Entity entity, EntityRenderState state) {
		if (people.isEmpty() || !(state instanceof AvatarRenderState look) || !active()) return;
		Person p = of(entity);
		if (p == null) return;
		state.scoreText = null;
		if (filmed()) {
			state.nameTag = null;
			return;
		}
		if (masked() && p.alive) {
			look.nameTag = null;
			look.skin = ClientMannequin.DEFAULT_SKIN;
			look.showHat = look.showJacket = look.showLeftPants = look.showRightPants = look.showLeftSleeve = look.showRightSleeve = true;
			look.showCape = false;
			return;
		}
		if (state.nameTag == null && !(entity instanceof ClientMannequin)) return;
		Person shown = p.as >= 0 ? person(p.as) : p;
		boolean mate = p.mole && p.told && (mole() || !playing());
		state.nameTag = state.distanceToCameraSq > (dark > 0.5F ? 36 : 340) || phase().equals("over") ? null : Component.literal(shown.name).withColor(mate ? PINK : shown.light());
	}

	/** How little can be seen, 0 to 1. */
	public static float dark() {
		return here() ? dark : 0;
	}

	/** Our keys, taken before the game sees them. */
	public static void keys(Minecraft client) {
		if (active()) MoleHud.keys(client);
	}

	/** Creatures with own light around them, nothing of the show on the screen. */
	public static boolean cinema() {
		return active() && MoleCamera.films();
	}
}
