package dev.lockout.manhunt;

import dev.lockout.core.GameState;
import dev.lockout.core.Seeds;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;
import dev.lockout.game.PlayerData;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Bots play, people watch. They fly around as they like, look into every pocket and have a hotbar full of ways to meddle.
 * What the bots do is up to the modes on top of this.
 */
public abstract class ShowMode extends Mode {
	/** Ticks the winners stay on the screen before everybody goes back to the lobby. */
	private static final int CURTAIN = 20 * 25;
	static final int[] SPEEDS = {0, 5, 10, 20, 40, 60, 100};

	final Random random;
	private final Map<UUID, Integer> looks = new HashMap<>();
	private final Set<UUID> lists = new HashSet<>();
	private final Map<UUID, Integer> stars = new HashMap<>();
	private final ArrayDeque<CompoundTag> feed = new ArrayDeque<>();
	private int fed;
	/** Everything that was ever in the feed, for the tests. */
	final List<String> said = new ArrayList<>();
	int pace = 3;
	/** Ticks that went by while everything stood still. */
	int stopped;
	/** Ticks since it is over, or -1. */
	int curtain = -1;
	private CompoundTag last = new CompoundTag();
	final Fate fate = new Fate(this);

	ShowMode(Match match) {
		super(match);
		random = Seeds.random(match.roundSeed() ^ 0x5B0);
	}

	Match match() {
		return match;
	}

	/** Everybody who plays, dead or alive. The place in this list is their number. */
	abstract List<? extends Star> stars();

	/** What this show has to tell on top of the usual. */
	abstract void tell(CompoundTag tag);

	/** The bots, one tick. */
	abstract void play();

	/** Something falls out of the sky and is worth a detour. */
	void bait(BlockPos chest) {
	}

	Star star(int id) {
		List<? extends Star> all = stars();
		return id < 0 || id >= all.size() ? null : all.get(id);
	}

	Star owner(Entity e) {
		if (e == null) return null;
		for (Star s : stars()) if (s.body() == e) return s;
		return null;
	}

	boolean paused() {
		return pace == 0;
	}

	// ------------------------------------------------------------------ flow

	@Override
	public boolean versus() {
		return false;
	}

	@Override
	public GameType gameType(PlayerData data) {
		return GameType.SPECTATOR;
	}

	@Override
	public int countdown() {
		return 20 * 3;
	}

	@Override
	public final void tick(GameState state) {
		if (!state.isPlaying() || match.halted()) return;
		if (curtain >= 0) {
			if (++curtain == CURTAIN) {
				match.leaveReview();
				return;
			}
		}
		fate.tick();
		if (paused()) stopped++;
		else play();
		int now = match.server.getTickCount();
		if (now % 10 == 0) for (ServerPlayer p : match.online()) report(p);
		if (now % 20 == 5) for (ServerPlayer p : match.online()) if (lists.contains(p.getUUID())) roster(p);
		if (now % 5 == 0) for (ServerPlayer p : match.online()) if (looks.containsKey(p.getUUID())) pockets(p, looks.get(p.getUUID()));
		if (now % 20 == 0) for (ServerPlayer p : match.online()) if (p.getCamera() != p && (!p.getCamera().isAlive() || p.getCamera().isRemoved())) p.setCamera(p);
		for (ServerPlayer p : match.online()) chase(p);
	}

	/** Who goes with somebody goes through portals with them, too. */
	private void chase(ServerPlayer p) {
		Integer id = stars.get(p.getUUID());
		if (id == null) return;
		Star s = star(id);
		if (s == null || s.out() || s.body() == null) return;
		if (s.body().level() != p.level() || p.getCamera() == p && this instanceof Race && s.body().distanceTo(p) > 60) {
			boolean inside = p.getCamera() != p;
			go(p, s, false);
			if (inside) p.setCamera(s.body());
		}
	}

	@Override
	public void timeUp(GameState state) {
		if (state.isPlaying()) curtain(-1, null);
	}

	@Override
	public void endRun() {
		match.leaveReview();
	}

	/** It is over. @param best whoever did most for it */
	void curtain(int team, Star best) {
		if (curtain >= 0) return;
		curtain = 0;
		pace(3);
		CompoundTag tag = new CompoundTag();
		tag.putInt("team", team);
		if (best != null) {
			CompoundTag t = new CompoundTag();
			brief(t, best);
			tag.put("best", t);
		}
		tell(tag);
		ListTag top = new ListTag();
		stars().stream().sorted(java.util.Comparator.comparing((Star s) -> s != best).thenComparingInt(s -> -s.kills())).limit(5).forEach(s -> {
			CompoundTag t = new CompoundTag();
			brief(t, s);
			top.add(t);
		});
		tag.put("top", top);
		last = tag;
		match.effect("show_end", tag);
		match.sound(dev.lockout.Sounds.VICTORY, 1, 1);
	}

	@Override
	public void apply(ServerPlayer player, PlayerData data) {
		if (curtain >= 0) match.effect(player, "show_end", last);
	}

	@Override
	public void remove(ServerPlayer player) {
		if (player.getCamera() != player) player.setCamera(player);
	}

	@Override
	public void end() {
		pace(3);
		fate.clear();
	}

	@Override
	public void closing() {
		end();
	}

	/** How fast everything goes. For everybody who watches, nobody can watch at another speed. */
	void pace(int index) {
		pace = Math.clamp(index, 0, SPEEDS.length - 1);
		var rate = match.server.tickRateManager();
		rate.setFrozen(pace == 0);
		rate.setTickRate(pace == 0 ? 20 : SPEEDS[pace]);
	}

	// ------------------------------------------------------------------ what has happened

	void news(String icon, String key, Object... args) {
		news(icon, Component.translatable(key, args));
	}

	void news(String icon, Component text) {
		CompoundTag t = new CompoundTag();
		t.putInt("n", ++fed);
		t.putString("icon", icon);
		ComponentSerialization.CODEC.encodeStart(match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE), text).result().ifPresent(x -> t.put("text", x));
		feed.addLast(t);
		if (said.size() < 400) said.add(match.runningTicks() + " " + text.getString());
		while (feed.size() > 6) feed.removeFirst();
	}

	Component colored(Star s) {
		return Component.literal(Names.of(s.id())).withColor(s.team() == 0 ? 0xFF6A5C : 0x6AB4FF);
	}

	private void brief(CompoundTag t, Star s) {
		t.putInt("id", s.id());
		t.putInt("team", s.team());
		t.putString("face", s.face());
		put(t, "name", s.name());
		t.putInt("kills", s.kills());
		t.putFloat("hp", s.health());
		t.putString("role", s.role());
		t.putInt("skill", s.skill());
	}

	private void put(CompoundTag t, String key, Component text) {
		ComponentSerialization.CODEC.encodeStart(match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE), text).result().ifPresent(x -> t.put(key, x));
	}

	private void report(ServerPlayer p) {
		CompoundTag tag = new CompoundTag();
		for (int team = 0; team < 2; team++) {
			int all = 0, alive = 0, kills = 0;
			double hp = 0, gear = 0;
			for (Star s : stars()) {
				if (s.team() != team) continue;
				all++;
				kills += s.kills();
				if (s.out()) continue;
				alive++;
				hp += s.health();
				gear += s.gear();
			}
			CompoundTag t = new CompoundTag();
			t.putInt("all", all);
			t.putInt("alive", alive);
			t.putInt("kills", kills);
			// Everybody who is gone counts as nothing left.
			t.putFloat("hp", all == 0 ? 0 : (float) (hp / all));
			t.putFloat("gear", alive == 0 ? 0 : (float) (gear / alive));
			tag.put(team == 0 ? "red" : "blue", t);
		}
		ListTag news = new ListTag();
		feed.forEach(news::add);
		tag.put("feed", news);
		tag.putInt("pace", pace);
		tag.putInt("star", stars.getOrDefault(p.getUUID(), -1));
		tag.putBoolean("inside", p.getCamera() != p);
		Star with = star(stars.getOrDefault(p.getUUID(), -1));
		if (with != null) {
			CompoundTag t = new CompoundTag();
			brief(t, with);
			t.putString("state", with.state());
			if (with.body() != null) t.putInt("body", with.body().getId());
			tag.put("followed", t);
		}
		tell(tag);
		match.effect(p, "show", tag);
	}

	/** Everybody in numbers, as short as possible: there may be a thousand of them. */
	private void roster(ServerPlayer p) {
		List<? extends Star> all = stars();
		int[] data = new int[all.size() * 4];
		CompoundTag tag = new CompoundTag();
		ListTag names = new ListTag(), states = new ListTag(), faces = new ListTag(), roles = new ListTag();
		List<String> known = new ArrayList<>(), skins = new ArrayList<>(), jobs = new ArrayList<>();
		for (int i = 0; i < all.size(); i++) {
			Star s = all.get(i);
			int state = known.indexOf(s.state()), face = skins.indexOf(s.face()), role = jobs.indexOf(s.role());
			if (state < 0) {
				state = known.size();
				known.add(s.state());
				states.add(net.minecraft.nbt.StringTag.valueOf(s.state()));
			}
			if (face < 0) {
				face = skins.size();
				skins.add(s.face());
				faces.add(net.minecraft.nbt.StringTag.valueOf(s.face()));
			}
			if (role < 0) {
				role = jobs.size();
				jobs.add(s.role());
				roles.add(net.minecraft.nbt.StringTag.valueOf(s.role()));
			}
			names.add(net.minecraft.nbt.StringTag.valueOf(shortName(s)));
			data[i * 4] = s.team() | (s.out() ? 2 : 0) | s.skill() << 2 | face << 4 | role << 12;
			data[i * 4 + 1] = Math.round(s.health() * 100);
			data[i * 4 + 2] = s.kills() | s.deaths() << 12;
			data[i * 4 + 3] = state | Math.round(s.gear() * 100) << 8;
		}
		tag.putIntArray("data", data);
		tag.put("names", names);
		tag.put("states", states);
		tag.put("faces", faces);
		tag.put("roles", roles);
		match.effect(p, "show_list", tag);
	}

	String shortName(Star s) {
		return Names.of(s.id());
	}

	/** Everything about one of them. */
	private void pockets(ServerPlayer p, int id) {
		Star s = star(id);
		if (s == null) return;
		CompoundTag tag = new CompoundTag();
		brief(tag, s);
		tag.putString("plan", s.plan());
		tag.putString("state", s.state());
		tag.putInt("deaths", s.deaths());
		tag.putBoolean("out", s.out());
		tag.putFloat("gear", s.gear());
		LivingEntity body = s.body();
		if (body != null) {
			tag.putFloat("life", body.getHealth());
			tag.putFloat("most", body.getMaxHealth());
			tag.putFloat("gold", body.getAbsorptionAmount());
			tag.putInt("armor", body.getArmorValue());
			tag.putInt("body", body.getId());
			tag.putInt("far", (int) body.position().distanceTo(p.position()));
		}
		tag.putString("world", s.world().dimension().identifier().getPath());
		if (s.at() != null) tag.putIntArray("at", new int[]{(int) Math.floor(s.at().x), (int) Math.floor(s.at().y), (int) Math.floor(s.at().z)});
		if (s.mark() != null) put(tag, "mark", s.mark());
		more(tag, s);
		var ops = match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		ListTag items = new ListTag(), worn = new ListTag();
		for (ItemStack i : s.pockets()) if (!i.isEmpty()) ItemStack.CODEC.encodeStart(ops, i).result().ifPresent(items::add);
		tag.put("items", items);
		for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND, EquipmentSlot.MAINHAND)) {
			ItemStack i = s.worn(slot);
			CompoundTag t = new CompoundTag();
			if (!i.isEmpty()) ItemStack.CODEC.encodeStart(ops, i).result().ifPresent(x -> t.put("i", x));
			worn.add(t);
		}
		tag.put("worn", worn);
		match.effect(p, "show_star", tag);
	}

	/** Something only this show knows about him. */
	void more(CompoundTag tag, Star s) {
	}

	// ------------------------------------------------------------------ what the people do

	void go(ServerPlayer p, Star s, boolean inside) {
		LivingEntity to = s.body();
		if (p.getCamera() != p) p.setCamera(p);
		if (to == null) return;
		stars.put(p.getUUID(), s.id());
		if (inside && p.level() == to.level()) {
			p.setCamera(to);
			return;
		}
		Vec3 back = near(s, to);
		p.teleportTo((ServerLevel) to.level(), back.x, back.y, back.z, Set.of(), yaw(s, to), this instanceof War w && w.field().flat ? 8 : 26, true);
	}

	/** From where one sees him best. */
	Vec3 near(Star s, LivingEntity to) {
		return to.getEyePosition().subtract(Vec3.directionFromRotation(0, to.getYRot()).scale(5.5)).add(0, 3, 0);
	}

	float yaw(Star s, LivingEntity to) {
		return to.getYRot();
	}

	/** Whether somebody may meddle: whoever runs the game, and with that setting everybody. */
	private boolean may(ServerPlayer p) {
		return match.isHost(p) || match.settings.on("sh_meddle");
	}

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		if (!match.state().isPlaying() || !player.isSpectator()) return false;
		UUID id = player.getUUID();
		switch (action.action()) {
			case "show_look" -> {
				if (action.value() < 0) looks.remove(id);
				else {
					looks.put(id, action.value());
					pockets(player, action.value());
				}
			}
			case "show_list" -> {
				if (action.value() == 0) lists.remove(id);
				else {
					lists.add(id);
					roster(player);
				}
			}
			case "show_go" -> {
				Star s = star(action.value());
				if (s != null) go(player, s, action.target().equals("in"));
				report(player);
			}
			case "show_free" -> {
				stars.remove(id);
				if (player.getCamera() != player) player.setCamera(player);
				report(player);
			}
			case "show_time" -> {
				if (!may(player)) return refuse(player);
				if (curtain < 0) pace(action.value());
				for (ServerPlayer p : match.online()) report(p);
			}
			case "show_tool" -> {
				if (!may(player)) return refuse(player);
				fate.use(player, action.target(), action.value());
			}
			default -> {
				return false;
			}
		}
		return false;
	}

	private boolean refuse(ServerPlayer p) {
		match.deny(p, "lockout.error.host_only");
		return false;
	}

	@Override
	public void onLeave(ServerPlayer player) {
		looks.remove(player.getUUID());
		lists.remove(player.getUUID());
		stars.remove(player.getUUID());
		fate.let(player);
	}

	@Override
	public float harm(LivingEntity victim, DamageSource source, float amount) {
		return fate.truce() && owner(source.getEntity()) != null ? 0 : amount;
	}
}
