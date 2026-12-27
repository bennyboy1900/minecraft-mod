package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.NanoScreen;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.Nanobots;
import dev.lockout.events.Nanobots.Doing;
import dev.lockout.events.Nanobots.Form;
import dev.lockout.events.Nanobots.Task;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything of the nanobots that is seen and heard: the swarms in the world, what they carry, and the panel at the top right. */
public final class NanoView {
	public static final String ID = "nanobots";

	/** Something on its way from a hand of bots to somewhere. */
	private record Gift(ItemStack stack, Vec3 from, int entity, int squad, float at, int ticks, float turn) {
	}

	private static final Map<Integer, NanoSwarm> SWARMS = new HashMap<>();
	private static final Map<Integer, Float> HITS = new HashMap<>();
	private static final List<Gift> GIFTS = new ArrayList<>();
	private static final Map<String, Hum> HUMS = new HashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();
	/** What the bots have found, by distance. */
	private static final Map<String, Integer> NEAR = new LinkedHashMap<>();
	private static final int CYAN = NanoModel.CYAN;
	/** Which group the menu talks to, -1 for all of them. */
	public static int chosen = -1;

	private NanoView() {
	}

	public static void init() {
		NanoArmor.init();
	}

	static void clear() {
		SWARMS.clear();
		HITS.clear();
		GIFTS.clear();
		NEAR.clear();
		HUMS.clear();
		chosen = -1;
	}

	static float cover(int player) {
		NanoSwarm s = SWARMS.get(player);
		return s == null || s.ended >= 0 || CameraRig.onStage() ? 0 : s.cover();
	}

	static float hit(int player) {
		return HITS.getOrDefault(player, -100F);
	}

	static NanoSwarm own() {
		LocalPlayer p = Minecraft.getInstance().player;
		NanoSwarm s = p == null ? null : SWARMS.get(p.getId());
		return s == null || s.ended >= 0 || s.squads.isEmpty() ? null : s;
	}

	/** Whether there is anything to give orders to. */
	public static boolean ready() {
		EventView.Live l = EventView.get(ID);
		return own() != null && l != null && l.started();
	}

	public static int groups() {
		NanoSwarm s = own();
		return s == null ? 1 : s.squads.size();
	}

	public static Task task(int group) {
		NanoSwarm s = own();
		return s == null || group < 0 || group >= s.squads.size() ? null : s.squads.get(group).task;
	}

	public static Map<String, Integer> near() {
		return NEAR;
	}

	// ------------------------------------------------------------------ from the server

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (!what.startsWith("nano")) return false;
		int owner = tag.getIntOr("owner", -1);
		switch (what) {
			case "nano" -> SWARMS.computeIfAbsent(owner, NanoSwarm::new).accept(tag);
			case "nano_near" -> {
				NEAR.clear();
				for (String s : tag.getStringOr("items", "").split(";")) {
					int i = s.indexOf('=');
					if (i > 0) NEAR.put(s.substring(0, i), Integer.parseInt(s.substring(i + 1)));
				}
			}
			case "nano_give" -> GIFTS.add(new Gift(NanoSwarm.stack(tag.getIntOr("item", 0), 1), at.add(0, 0.5, 0), owner, -1, now, 9, RANDOM.nextFloat() * 360));
			case "nano_grab" -> GIFTS.add(new Gift(NanoSwarm.stack(tag.getIntOr("item", 0), 1), at.add(0, 0.25, 0), owner, tag.getIntOr("squad", 0), now, 8, RANDOM.nextFloat() * 360));
			case "nano_hit" -> {
				HITS.put(owner, now);
				Entity e = Minecraft.getInstance().level.getEntity(owner);
				if (e == null) return true;
				Vec3 from = tag.contains("x") ? new Vec3(tag.getDoubleOr("x", 0) - e.getX(), 0, tag.getDoubleOr("z", 0) - e.getZ()) : Vec3.ZERO;
				Vec3 spot = e.position().add(0, e.getBbHeight() * 0.62, 0).add(from.lengthSqr() < 0.01 ? Vec3.ZERO : from.normalize().scale(0.45));
				sparks(spot, 10 + (int) Math.min(20, tag.getFloatOr("n", 1) * 3), from.lengthSqr() < 0.01 ? Vec3.ZERO : from.normalize().scale(0.12));
				if (e == Minecraft.getInstance().player) EventCamera.shake(0.18F);
			}
			case "nano_spark" -> {
				sparks(at, 14, Vec3.ZERO);
				NanoSwarm s = SWARMS.get(owner);
				if (s != null) {
					s.rammed = now;
					s.ram = at;
				}
			}
			case "nano_end" -> {
				NanoSwarm s = SWARMS.get(owner);
				if (s == null) return true;
				s.ended = now;
				s.whole = tag.getBooleanOr("whole", false);
				for (NanoSwarm.Squad q : s.squads) if (q.target == null) q.target = q.at;
				if (Minecraft.getInstance().gui.screen() instanceof NanoScreen screen && owner == Minecraft.getInstance().player.getId()) screen.onClose();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Bits of metal and light. */
	private static void sparks(Vec3 at, int count, Vec3 way) {
		ClientLevel level = Minecraft.getInstance().level;
		for (int i = 0; i < count; i++) {
			Vec3 v = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).scale(0.1).add(way);
			level.addParticle(i % 3 == 0 ? ParticleTypes.ELECTRIC_SPARK : new DustParticleOptions(i % 3 == 1 ? 0x35E6FF : 0x1C1F24, 0.7F), at.x, at.y, at.z, v.x * 4, v.y * 4, v.z * 4);
		}
	}

	// ------------------------------------------------------------------ every tick

	/** A sound that stays with a tool for as long as it is used. */
	private static final class Hum extends AbstractTickableSoundInstance {
		private final NanoSwarm swarm;
		private final int squad;

		Hum(NanoSwarm swarm, int squad) {
			super(HardwareView.sound("nano_drill"), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
			this.swarm = swarm;
			this.squad = squad;
			looping = true;
			volume = 0.01F;
			tick();
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			boolean on = SWARMS.get(swarm.owner) == swarm && swarm.ended < 0 && squad < swarm.squads.size() && swarm.squads.get(squad).form == Form.DRILL;
			if (on && swarm.squads.get(squad).target != null) {
				Vec3 at = swarm.squads.get(squad).target;
				x = at.x;
				y = at.y;
				z = at.z;
			}
			volume += ((on ? 0.5F : 0) - volume) * 0.3F;
			pitch += ((on ? 1.75F : 0.6F) - pitch) * 0.2F;
			if (!on && volume < 0.02F) stop();
		}
	}

	static void tick(ClientLevel level) {
		if (SWARMS.isEmpty() && GIFTS.isEmpty()) return;
		float now = EventView.now();
		SWARMS.values().removeIf(s -> s.gone(now));
		HUMS.values().removeIf(Hum::isStopped);
		GIFTS.removeIf(g -> now - g.at > g.ticks);
		Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
		for (NanoSwarm s : SWARMS.values()) {
			s.tick(level, now);
			if (s.ended >= 0) {
				finale(level, s, now);
				continue;
			}
			for (int i = 0; i < s.squads.size(); i++) {
				NanoSwarm.Squad q = s.squads.get(i);
				if (q.at == null || q.at.distanceToSqr(eye) > 48 * 48) continue;
				// Lots of little feet.
				if (q.pace > 0.12F && RANDOM.nextFloat() < 0.35F + q.pace * 0.6F) step(level, q.at, 0.1F + 0.16F * q.pace, 0.9F + RANDOM.nextFloat() * 0.6F);
				else if (RANDOM.nextInt(26) == 0) step(level, q.at, 0.09F, 0.8F + RANDOM.nextFloat() * 0.7F);
				if (q.form == Form.ARMOR && q.cover > 0 && q.cover < 1) step(level, q.at.add(0, q.cover * 1.8, 0), 0.25F, 1 + q.cover * 0.6F);
				if (q.form == Form.DRILL) {
					if (!HUMS.containsKey(s.owner + ":" + i)) {
						Hum hum = new Hum(s, i);
						HUMS.put(s.owner + ":" + i, hum);
						Minecraft.getInstance().getSoundManager().play(hum);
					}
					if (q.target != null && now - q.since > Nanobots.BUILD) for (int k = 0; k < 2; k++) {
						Vec3 out = q.at.subtract(q.target).normalize().scale(0.16).add(RANDOM.nextGaussian() * 0.12, RANDOM.nextGaussian() * 0.12, RANDOM.nextGaussian() * 0.12);
						level.addParticle(ParticleTypes.ELECTRIC_SPARK, q.target.x + RANDOM.nextGaussian() * 0.3, q.target.y + RANDOM.nextGaussian() * 0.3, q.target.z + RANDOM.nextGaussian() * 0.3, out.x * 5, out.y * 5, out.z * 5);
					}
				}
				// A breath of dust behind a fast stream.
				if (q.pace > 0.5F && q.grounded && RANDOM.nextInt(3) == 0) level.addParticle(new DustParticleOptions(0x35E6FF, 0.35F), q.at.x + RANDOM.nextGaussian() * 0.4, q.at.y + 0.15, q.at.z + RANDOM.nextGaussian() * 0.4, 0, 0.02, 0);
			}
		}
	}

	private static void step(ClientLevel level, Vec3 at, float loud, float pitch) {
		level.playLocalSound(at.x, at.y, at.z, HardwareView.sound("nano_step"), SoundSource.PLAYERS, loud, pitch, false);
	}

	private static void finale(ClientLevel level, NanoSwarm s, float now) {
		float t = now - s.ended;
		if (!s.whole || s.squads.getFirst().target == null) return;
		Vec3 at = s.squads.getFirst().target;
		if (t < 9) for (int i = 0; i < 6; i++) {
			Vec3 from = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).normalize().scale(1.3);
			level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x + from.x, at.y + from.y, at.z + from.z, -from.x * 0.9, -from.y * 0.9, -from.z * 0.9);
		}
		if (t >= 9 && t < 10) sparks(at, 60, Vec3.ZERO);
	}

	// ------------------------------------------------------------------ the world

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		for (NanoSwarm s : SWARMS.values()) {
			if (s.squads.isEmpty() || s.squads.getFirst().at == null) continue;
			out.submitCustomGeometry(pose, RenderTypes.entityCutout(NanoModel.SKIN), (p, buffer) -> s.draw(p, buffer, camera, now, partial));
			if (s.ended >= 0) {
				float t = now - s.ended;
				Vec3 at = s.squads.getFirst().target;
				if (s.whole && at != null) {
					float grow = Math.clamp(t / 9, 0, 1), burst = Math.clamp((t - 9) / 9, 0, 1);
					if (t < 9) World3D.flare(pose, out, camera, at, 0.2F + 0.75F * grow, Style.alpha(0xFFFFFFFF, grow * 0.9F), Style.alpha(CYAN, 0));
					else if (burst < 1) {
						World3D.flare(pose, out, camera, at, 1 + 2.4F * Style.easeOut(burst), Style.alpha(0xFFD8FBFF, 0.9F * (1 - burst)), Style.alpha(CYAN, 0));
						World3D.ring(pose, out, camera, at.add(0, -1.2, 0), burst * 4, burst * 4 + 0.7, Style.alpha(CYAN, 0), Style.alpha(CYAN, 0.7F * (1 - burst)));
					}
				}
				continue;
			}
			for (NanoSwarm.Squad q : s.squads) {
				cargo(pose, out, camera, q, now, partial);
				if (!q.tool() || q.form == Form.SHIELD || q.form == Form.WHEEL || q.target == null) continue;
				// A little light where the work is done.
				float on = Math.clamp((now - q.since) / Nanobots.BUILD, 0, 1);
				Vec3 at = q.targetBefore.lerp(q.target, partial);
				if (q.form == Form.SPHERE) World3D.flare(pose, out, camera, at, 1.5F * q.size, Style.alpha(CYAN, 0.16F * on), Style.alpha(CYAN, 0));
				else World3D.flare(pose, out, camera, at, q.form == Form.DRILL ? 0.9F : 0.5F, Style.alpha(CYAN, (q.form == Form.DRILL ? 0.3F : 0.14F) * on), Style.alpha(CYAN, 0));
			}
		}
		for (Gift g : GIFTS) gift(pose, out, camera, g, now, partial);
	}

	/** What a group has got lies on top of it and goes with it. */
	private static void cargo(PoseStack pose, SubmitNodeCollector out, Vec3 camera, NanoSwarm.Squad q, float now, float partial) {
		if (q.load.isEmpty() || q.form == Form.SPHERE) return;
		Vec3 at = q.before.lerp(q.at, partial);
		// In a wheel it hangs in the middle.
		if (q.form == Form.WHEEL) at = new Vec3(q.frame.x, q.frame.y - 0.42, q.frame.z);
		for (int i = 0; i < q.load.size(); i++) {
			double a = i * 2.1 + q.walked * 0.12, r = q.load.size() == 1 ? 0 : 0.24;
			float bob = 0.035F * Mth.sin(now * 0.45F + i * 2) + 0.05F * q.pace * Mth.sin(now * 0.9F + i);
			boolean block = q.load.get(i).getItem() instanceof net.minecraft.world.item.BlockItem;
			World3D.item(pose, out, camera, at.add(Math.sin(a) * r, (block ? 0.44 : 0.4) + i * 0.12 + bob, Math.cos(a) * r), q.load.get(i), block ? 0.62F : 0.5F, (float) Math.toDegrees(a) + i * 40);
		}
	}

	private static void gift(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Gift g, float now, float partial) {
		float t = Math.clamp((now - g.at) / g.ticks, 0, 1);
		Vec3 to = null;
		if (g.squad >= 0) {
			NanoSwarm s = SWARMS.get(g.entity);
			if (s != null && g.squad < s.squads.size()) to = s.squads.get(g.squad).at.add(0, 0.42, 0);
		} else {
			Entity e = Minecraft.getInstance().level.getEntity(g.entity);
			if (e != null) to = e.getPosition(partial).add(0, e.getBbHeight() * 0.55, 0);
		}
		if (to == null) return;
		Vec3 at = g.from.lerp(to, Style.easeInOut(t)).add(0, Mth.sin(t * Mth.PI) * 0.6, 0);
		World3D.item(pose, out, camera, at, g.stack, 0.5F * (g.squad >= 0 ? 1 : 1 - 0.6F * t), g.turn + now * 14);
	}

	// ------------------------------------------------------------------ keys and screen

	public static void keys(Minecraft client) {
		while (Keys.SWARM.consumeClick()) if (ready()) {
			UiSounds.play(Sounds.nano("menu"), 1, 0.7F);
			client.gui.setScreen(new NanoScreen());
		}
	}

	static void hints(List<EventKeys.Hint> list) {
		list.add(new EventKeys.Hint(Keys.SWARM, "nano"));
	}

	public static void icon(Draw d, String name, float x, float y, float size, int color) {
		d.at(x, y, size / 64F, () -> d.g.blit(GuiPipeline.TEXTURED, Lockout.id("textures/gui/nano/" + name + ".png"), -32, -32, 0F, 0F, 64, 64, 64, 64, color));
	}

	public static String icon(Task task) {
		return switch (task) {
			case MINE -> "mine";
			case WOOD -> "wood";
			case FOOD -> "food";
			case HUNT -> "hunt";
			case FIND -> "find";
			case DEFEND -> "defend";
			case RECALL -> "recall";
			case IDLE -> "idle";
		};
	}

	public static Component name(Task task) {
		return Component.translatable("event.lockout.nanobots.task." + icon(task));
	}

	private static final float WIDTH = 138;

	/** Top right, like on the drawing: the time, the size of the swarm, and one line for every group. */
	/** How many notices of the game hang in the corner, and where the panel is on its way below them. */
	public static int toasts;
	private static float low = 5;

	static void draw(Draw d, EventView.Live l) {
		NanoSwarm s = own();
		if (s == null) return;
		float under = Math.max(Minecraft.getInstance().player.getActiveEffects().isEmpty() ? 5 : 58, toasts * 32 + (toasts > 0 ? 4 : 0));
		low += (under - low) * 0.25F;
		int rows = s.squads.size(), left = Math.max(0, l.end() - (int) EventView.now());
		float w = WIDTH, h = 30 + rows * 15, x = Math.round(d.width() - w - 5), y = low;
		panel(d, x, y, w, h, s.danger > 0 ? 0xFFFF6B5E : 0xFFAEB4BD);
		icon(d, "swarm", x + 12, y + 10.5F, 13, 0xFFFFFFFF);
		d.text(Component.translatable("event.lockout.nanobots.hud"), x + 21, y + 7, 0.95F, 0xFFFFFFFF);
		d.right(Component.literal(Style.time(left)), x + w - 8, y + 7, 0.95F, left < 200 && left / 5 % 2 == 0 ? 0xFFFFFFFF : CYAN);
		d.rect(x + 7, y + 18, w - 14, 1, 0x40AEB4BD);
		for (int i = 0; i < rows; i++) {
			NanoSwarm.Squad q = s.squads.get(i);
			float ry = y + 21 + i * 15;
			boolean armor = q.form == Form.ARMOR;
			Task task = armor ? Task.DEFEND : q.task;
			float beat = q.doing == Doing.WORKING ? 0.75F + 0.25F * Mth.sin(EventView.now() * 0.35F) : 0.9F;
			if (q.task == Task.FIND && !armor && !q.wanted.isEmpty()) d.at(x + 12, ry + 5, 10 / 16F, () -> d.g.item(q.wanted, -8, -8));
			else icon(d, icon(task), x + 12, ry + 6, 11, Style.alpha(armor ? CYAN : 0xFFFFFFFF, beat));
			d.fitted(armor ? Component.translatable("event.lockout.nanobots.task.armor") : name(q.task), x + 21, ry, 0.78F, 62, 0xFFF1F4F7);
			d.fitted(Component.translatable("event.lockout.nanobots.doing." + q.doing.name().toLowerCase(java.util.Locale.ROOT)), x + 21, ry + 7.2F, 0.6F, 62, q.doing == Doing.NOTHING ? 0xFFFFB45E : 0xFF9AA3AE);
			for (int k = 0; k < Math.min(2, q.load.size()); k++) {
				ItemStack stack = q.load.get(k);
				float ix = x + w - 40 - k * 12;
				d.at(ix, ry + 5, 10 / 16F, () -> {
					d.g.item(stack, -8, -8);
					d.g.itemDecorations(d.font, stack, -8, -8);
				});
			}
			d.right(Component.literal(Math.round(100F / rows) + "%"), x + w - 8, ry + 2.5F, 0.8F, CYAN);
		}
		float by = y + h - 7;
		d.rect(x + 8, by, w - 40, 2, 0x60303640);
		d.rect(x + 8, by, (w - 40) * s.alive / Nanobots.BOTS, 2, s.alive < Nanobots.BOTS / 2 ? 0xFFFF6B5E : CYAN);
		d.right(Component.literal(String.valueOf(s.alive)), x + w - 8, by - 1.7F, 0.6F, 0xFFC9D0D8);
	}

	/** Dark, with a thin light edge and two corners cut off. */
	public static void panel(Draw d, float x, float y, float w, float h, int edge) {
		int c = 6, dark = 0xF2101317;
		for (int i = 0; i < c; i++) {
			d.rect(x + c - i, y + i, w - c + i, 1, dark);
			d.rect(x, y + h - 1 - i, w - c + i, 1, dark);
			d.rect(x + c - i - 1, y + i, 1, 1, edge);
			d.rect(x + w - 1 - i, y + h - c + i, 1, 1, edge);
		}
		d.rect(x, y + c, w, h - 2 * c, dark);
		d.rect(x + c, y, w - c, 1, edge);
		d.rect(x, y + h - 1, w - c, 1, edge);
		d.rect(x, y + c, 1, h - c, edge);
		d.rect(x + w - 1, y, 1, h - c, edge);
	}

	public static void order(Task task, int sub) {
		ClientMatch.send("event", "nano_task", (chosen < 0 ? 7 : chosen) | task.ordinal() << 3 | sub << 6);
	}

	public static void find(String item) {
		ClientMatch.send("event", "nano_find:" + item, chosen < 0 ? 7 : chosen);
	}
}
