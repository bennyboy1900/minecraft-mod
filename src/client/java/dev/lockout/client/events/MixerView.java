package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.Panel;
import dev.lockout.events.Mixer;
import dev.lockout.events.Mixer.Rule;
import dev.lockout.game.Marks;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** The mixing desk on this screen: its moving parts, the wheel that chooses a slider, the two buttons that push it, and the display. */
public final class MixerView {
	private static final String ID = "mixer";
	/** Holding a button goes on pushing after a moment. */
	private static final long HOLD = 380, REPEAT = 75;
	private static final float PUSH = 260;
	/** In the own hand, in blocks. */
	private static final float SIZE = 0.45F;
	/** On narrow windows the display makes room for the list of events on the left. */
	private static final float LIST = 130;
	/** Places on the desk in pixels of the model, the same as in tools/make_mixer.py. */
	private static final float FIRST = 2.32F, STEP = 2.84F, TRACK = 0.5F, LOW = 4.95F, HIGH = 10.55F, ICON = 12, NUMBER = 4.1F, PANEL = 8.9F;

	private record Pushed(long at, int slider) {
	}

	private record Look(float push, int slider) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:mixer");
	private static final Map<Integer, Pushed> PUSHED = new HashMap<>();
	private static final List<Rule> RULES = new ArrayList<>();
	private static final int[] NOTCHES = new int[Mixer.SLIDERS];
	/** Where the knobs are drawn, 0 to 1. */
	private static final float[] SHOWN = new float[Mixer.SLIDERS];
	private static final long[] TURNED = new long[Mixer.SLIDERS];
	private static final int[] BY = new int[Mixer.SLIDERS];
	private static int chosen;
	private static float frame;
	private static double wheel;
	private static String who = "";
	private static int last = -1;
	private static float heads = 1;
	private static long pressed, repeated, since;
	private static CompoundTag seen;
	/** Made when they are first needed: at the start of the game items have no properties yet. */
	private static ItemStack knob, ring;

	private MixerView() {
	}

	public static void init() {
		Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, Lockout.id("mixer"), Unbaked.CODEC);
	}

	static void clear() {
		PUSHED.clear();
		RULES.clear();
		chosen = 0;
		frame = 0;
		wheel = 0;
		who = "";
		last = -1;
		heads = 1;
		since = 0;
		seen = null;
	}

	// ------------------------------------------------------------------ what the server says

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("mixer")) return false;
		take(tag);
		int moved = tag.getIntOr("moved", -1), by = tag.getIntOr("turned", 0), id = tag.getIntOr("entity", -1);
		if (moved < 0 || moved >= Mixer.SLIDERS) return true;
		LocalPlayer own = Minecraft.getInstance().player;
		// The own push has been shown with the click.
		if (own == null || own.getId() != id) PUSHED.put(id, new Pushed(Util.getMillis(), moved));
		if (by != 0) {
			long now = Util.getMillis();
			BY[moved] = now - TURNED[moved] < 500 && Integer.signum(by) == Integer.signum(BY[moved]) ? BY[moved] + by : by;
			TURNED[moved] = now;
		}
		return true;
	}

	private static void take(CompoundTag tag) {
		int[] notches = tag.getIntArray("notches").orElse(new int[0]);
		if (notches.length != Mixer.SLIDERS) return;
		List<Rule> rules = new ArrayList<>();
		for (String id : tag.getStringOr("rules", "").split(",")) for (Rule r : Rule.values()) if (r.id.equals(id)) rules.add(r);
		if (rules.size() != Mixer.SLIDERS) return;
		boolean fresh = !rules.equals(RULES);
		if (fresh) {
			RULES.clear();
			RULES.addAll(rules);
		}
		for (int i = 0; i < Mixer.SLIDERS; i++) {
			NOTCHES[i] = notches[i];
			if (fresh) {
				SHOWN[i] = place(i);
				TURNED[i] = -10000;
			}
		}
		who = tag.getStringOr("who", "");
		last = tag.getIntOr("slider", -1);
	}

	private static float place(int i) {
		return NOTCHES[i] / (float) RULES.get(i).last();
	}

	private static boolean running() {
		EventView.Live live = EventView.get(ID);
		return live != null && live.started() && !RULES.isEmpty();
	}

	/** How big the heads of creatures are on this screen, 1 for a normal world. */
	static float heads() {
		return heads;
	}

	// ------------------------------------------------------------------ every picture

	static void frame(float seconds) {
		EventView.Live live = EventView.get(ID);
		if (live == null || !live.started()) {
			if (since != 0 || !RULES.isEmpty() && live == null) clear();
			return;
		}
		// Whoever joins late only has the snapshot.
		if (live.data() != seen) {
			seen = live.data();
			take(seen);
		}
		if (RULES.isEmpty()) return;
		if (since == 0) since = Util.getMillis();
		float ease = 1 - (float) Math.exp(-seconds * 16);
		for (int i = 0; i < Mixer.SLIDERS; i++) SHOWN[i] = ease(SHOWN[i], place(i), ease);
		frame = ease(frame, chosen, 1 - (float) Math.exp(-seconds * 22));
		int head = RULES.indexOf(Rule.HEADS);
		heads = head < 0 ? 1 : ease(heads, (float) Rule.HEADS.value(NOTCHES[head]), ease);
		buttons();
	}

	private static float ease(float from, float to, float part) {
		return Math.abs(to - from) < 0.002F ? to : from + (to - from) * part;
	}

	// ------------------------------------------------------------------ pushing

	static boolean held(Player player) {
		return player != null && player.getMainHandItem().is(Marks.MIXER) && running();
	}

	/** @return true if the wheel has chosen a slider instead of an item. While sneaking it works as always. */
	public static boolean scroll(double way) {
		Minecraft client = Minecraft.getInstance();
		if (way == 0 || client.gui.screen() != null || !held(client.player) || client.player.isSpectator() || client.options.keyShift.isDown()) return false;
		if (Math.signum(way) != Math.signum(wheel)) wheel = 0;
		wheel += way;
		int steps = (int) wheel;
		if (steps == 0) return true;
		wheel -= steps;
		int next = Math.floorMod(chosen - steps, Mixer.SLIDERS);
		// Around the end it jumps instead of racing over the whole desk.
		if (Math.abs(next - chosen) > 1) frame = next;
		chosen = next;
		client.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.12F, 1.7F);
		return true;
	}

	private static void buttons() {
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() != null || !held(client.player) || client.player.isSpectator()) {
			pressed = 0;
			return;
		}
		KeyMapping more = client.options.keyUse, less = client.options.keyAttack;
		int clicks = 0;
		while (more.consumeClick()) clicks++;
		while (less.consumeClick()) clicks--;
		long now = Util.getMillis();
		boolean up = more.isDown(), down = less.isDown();
		if (up == down) pressed = 0;
		else if (pressed == 0) pressed = repeated = now;
		else if (now - pressed > HOLD && now - repeated > REPEAT) {
			repeated = now;
			clicks += up ? 1 : -1;
		}
		move(clicks);
	}

	/** A click that a tick has found first. */
	static void click(boolean less) {
		move(less ? -1 : 1);
	}

	private static void move(int clicks) {
		if (clicks == 0) return;
		Minecraft client = Minecraft.getInstance();
		ClientMatch.send("event", "mixer" + chosen, clicks * (client.options.keyShift.isDown() ? 5 : 1));
		PUSHED.put(client.player.getId(), new Pushed(Util.getMillis(), chosen));
	}

	// ------------------------------------------------------------------ display

	private static Component name(Rule rule) {
		return Component.translatable("event.lockout.mixer." + rule.id);
	}

	/** Blue below the usual value, orange above. */
	private static int color(int i) {
		int away = NOTCHES[i] - RULES.get(i).normal;
		return away == 0 ? Style.WARM : away < 0 ? 0xFF6CC4FF : 0xFFFFA24D;
	}

	/** For everybody, also with something else in the hand: all five values at a glance. */
	static void draw(Draw d) {
		if (!running()) return;
		// After coming back in the middle of it, the card with the description takes this place first.
		if (EventsHud.introduces("mixer") && !EventsHud.details()) {
			since = Util.getMillis();
			return;
		}
		long now = Util.getMillis();
		boolean calm = EventView.calm(), holds = held(Minecraft.getInstance().player);
		float in = calm ? 1 : Style.easeBack((now - since) / 520F);
		float cell = 40, w = cell * Mixer.SLIDERS + 4, h = 42, x = Math.max(d.width() / 2F - w / 2, LIST), center = x + w / 2, y = 5 - (1 - in) * 60;
		d.rect(x, y, w, h, Style.PANEL);
		d.rect(x, y, w, 1.5F, Style.GOLD);
		for (int i = 0; i < Mixer.SLIDERS; i++) {
			Rule rule = RULES.get(i);
			float cx = x + 2 + cell * i, middle = cx + cell / 2, age = (now - TURNED[i]) / 750F;
			if (holds && i == chosen) d.frame(cx + 0.5F, y + 3, cell - 1, h - 5, Style.GOLD);
			if (age < 1) d.rect(cx + 1, y + 4, cell - 2, h - 7, Style.alpha(BY[i] > 0 ? 0xFFFF8A4D : 0xFF6CC4FF, 0.3F * (1 - age)));
			d.item(rule.icon, cx + 10, y + 13, 11);
			d.fittedCentered(Component.literal(rule.text(NOTCHES[i])), cx + 27, y + 9, 0.95F, 21, color(i));
			d.fittedCentered(name(rule), middle, y + 24, 0.75F, cell - 6, Style.MUTED);
			float bx = cx + 5, bw = cell - 10, by = y + h - 7, normal = bx + bw * rule.normal / rule.last(), at = bx + bw * SHOWN[i];
			d.rect(bx, by, bw, 1.5F, 0xFF33363F);
			d.rect(Math.min(at, normal), by, Math.abs(at - normal), 1.5F, color(i));
			d.rect(at - 1, by - 1.5F, 2, 4.5F, 0xFFFFFFFF);
		}
		float below = y + h + 4;
		if (last >= 0 && last < Mixer.SLIDERS && !who.isEmpty() && now - TURNED[last] < 4000) {
			d.centeredShadowed(Component.literal(who + ": ").append(name(RULES.get(last))).append(" " + RULES.get(last).text(NOTCHES[last])), center, below, 0.85F, color(last));
			below += 10;
		}
		if (holds && (now - since < 14000 || EventsHud.details())) {
			var options = Minecraft.getInstance().options;
			Component wheel = Component.translatable("event.lockout.mixer.wheel", options.keyShift.getTranslatedKeyMessage());
			Component keys = Component.translatable("event.lockout.mixer.keys", options.keyUse.getTranslatedKeyMessage(), options.keyAttack.getTranslatedKeyMessage());
			Component more = Component.translatable("event.lockout.mixer.more", options.keyShift.getTranslatedKeyMessage());
			d.centeredShadowed(keys, center, below, d.fit(keys, 0.75F, w), Style.WARM);
			d.centeredShadowed(wheel, center, below + 9, d.fit(wheel, 0.75F, w), Style.WARM);
			d.centeredShadowed(more, center, below + 18, d.fit(more, 0.75F, w), Style.MUTED);
		}
	}

	// ------------------------------------------------------------------ the desk

	/** Everything on the desk that is not the same all the time. Also tells the slots when they have to paint it again. */
	private record Face(List<Rule> rules, List<Integer> notches, List<Integer> places, int frame) {
	}

	private static final class Desk implements SpecialModelRenderer<Face> {
		@Override
		public Face extractArgument(ItemStack stack) {
			if (RULES.isEmpty()) return null;
			List<Integer> notches = new ArrayList<>(), places = new ArrayList<>();
			for (int i = 0; i < Mixer.SLIDERS; i++) {
				notches.add(NOTCHES[i]);
				places.add(Math.round(SHOWN[i] * 500));
			}
			return new Face(List.copyOf(RULES), notches, places, Math.round(frame * 100));
		}

		@Override
		public void getExtents(Consumer<Vector3fc> out) {
			for (int i = 0; i < 8; i++) out.accept(new Vector3f(i & 1, (i & 2) == 0 ? 2.2F / 16 : 13.8F / 16, (i & 4) == 0 ? 6 / 16F : 9.9F / 16));
		}

		@Override
		public void submit(Face face, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
			if (face == null) return;
			make();
			for (int i = 0; i < Mixer.SLIDERS; i++) {
				Rule rule = face.rules.get(i);
				float x = FIRST + STEP * i;
				item(pose, out, light, knob, ItemDisplayContext.NONE, x + TRACK, Mth.lerp(face.places.get(i) / 500F, LOW + 0.5F, HIGH - 0.5F), PANEL + 0.02F, 1, 1);
				item(pose, out, light, Panel.stack(rule.icon), ItemDisplayContext.GUI, x, ICON, PANEL + 0.16F, 1.95F / 16, 0.12F);
				text(pose, out, rule.text(face.notches.get(i)), x, NUMBER, 0.115F, 2.3F, false);
				text(pose, out, name(rule).getString().toUpperCase(Locale.ROOT), x - 0.86F, (LOW + HIGH) / 2, 0.095F, HIGH - LOW + 0.3F, true);
			}
			item(pose, out, light, ring, ItemDisplayContext.NONE, FIRST + STEP * face.frame / 100F, 8, PANEL + 0.08F, 1, 1);
		}

		/** Middle of the thing on the desk, in pixels of the model. */
		private static void item(PoseStack pose, SubmitNodeCollector out, int light, ItemStack stack, ItemDisplayContext context, float x, float y, float z, float size, float deep) {
			Minecraft client = Minecraft.getInstance();
			ItemStackRenderState state = new ItemStackRenderState();
			client.getItemModelResolver().updateForTopItem(state, stack, context, client.level, null, 0);
			pose.pushPose();
			pose.translate(x / 16, y / 16, z / 16);
			pose.scale(size, size, size * deep);
			state.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}

		/** @param size height of one pixel of a letter, smaller if there is not enough room */
		private static void text(PoseStack pose, SubmitNodeCollector out, String text, float x, float y, float size, float room, boolean upwards) {
			Font font = Minecraft.getInstance().font;
			int wide = font.width(text) - 1;
			size = Math.min(size, room / Math.max(1, wide)) / 16;
			pose.pushPose();
			pose.translate(x / 16, y / 16, (PANEL + 0.05F) / 16);
			if (upwards) pose.rotate(Axis.ZP.rotationDegrees(90));
			pose.scale(size, -size, size);
			out.order(1).submitText(pose, -wide / 2F, -3.5F, Component.literal(text).getVisualOrderText(), false, Font.DisplayMode.POLYGON_OFFSET, LightCoordsUtil.FULL_BRIGHT, 0xFFF4F4F4, 0, 0);
			pose.popPose();
		}
	}

	private record Unbaked() implements SpecialModelRenderer.Unbaked<Face> {
		static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

		@Override
		public SpecialModelRenderer<Face> bake(SpecialModelRenderer.BakingContext context) {
			return new Desk();
		}

		@Override
		public MapCodec<Unbaked> type() {
			return CODEC;
		}
	}

	private static void make() {
		if (knob != null) return;
		knob = new ItemStack(Marks.MIXER);
		knob.set(DataComponents.ITEM_MODEL, Lockout.id("mixer_knob"));
		ring = new ItemStack(Marks.MIXER);
		ring.set(DataComponents.ITEM_MODEL, Lockout.id("mixer_frame"));
	}

	// ------------------------------------------------------------------ hands

	private static float push(int id) {
		Pushed pushed = PUSHED.get(id);
		float t = pushed == null ? 1 : (Util.getMillis() - pushed.at) / PUSH;
		return t < 0 || t >= 1 ? 0 : Mth.sin(t * Mth.PI);
	}

	private static int slider(int id) {
		Pushed pushed = PUSHED.get(id);
		return pushed == null ? 0 : pushed.slider;
	}

	public static void extract(Entity entity, EntityRenderState state) {
		boolean holds = entity instanceof Player player && state instanceof AvatarRenderState && !player.isSpectator() && held(player);
		state.setData(LOOK, holds ? new Look(push(entity.getId()), slider(entity.getId())) : null);
	}

	/** One arm carries the desk in front of the chest, the eyes look down at it, and the other hand reaches for the sliders. */
	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel player)) return;
		Look look = body.getData(LOOK);
		if (look == null) return;
		boolean right = body.mainArm == HumanoidArm.RIGHT;
		float side = right ? 1 : -1;
		ModelPart arm = right ? player.rightArm : player.leftArm, other = right ? player.leftArm : player.rightArm, head = player.head;
		arm.setRotation(-1.02F, -0.42F * side, 0);
		head.xRot = 0.5F;
		head.yRot = 0.1F * side;
		if (look.push > 0) TempoView.bend(other, TempoView.aim(new Vector3f((-0.42F - 0.1F * (look.slider - 2)) * side, 0.12F, -0.85F), new Vector3f(side, 0, -0.4F), right ? 1 : -1), look.push);
	}

	/** In front of the own eyes: the desk lies in one hand and is tilted so that all of it can be read. */
	public static void hold(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, ItemStack stack, float lowered, TempoView.Arm hands) {
		boolean right = body.mainArm == HumanoidArm.RIGHT, slim = body.skin.model() == PlayerModelType.SLIM;
		float side = right ? 1 : -1;
		LocalPlayer player = Minecraft.getInstance().player;
		int id = player == null ? -1 : player.getId();
		float push = push(id), sway = EventView.calm() ? 0 : Mth.sin(Util.getMillis() / 900F) * 0.004F;
		pose.pushPose();
		pose.translate(side * 0.425F, -0.14F + sway - lowered * 0.7F - push * 0.008F, -0.62F);
		pose.rotate(Axis.YP.rotationDegrees(-14 * side));
		pose.rotate(Axis.XP.rotationDegrees(-24 - 30 * lowered - 2 * push));
		pose.rotate(Axis.ZP.rotationDegrees(4 * side));
		pose.pushPose();
		pose.scale(SIZE, SIZE, SIZE);
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.NONE, client.level, player, 0);
		state.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
		pose.pushPose();
		// The palm lies under the desk, the arm comes from below.
		pose.translate(side * 0.12F, -0.16F, -0.14F);
		pose.scale(0.7F, 0.7F, 0.7F);
		TempoView.arm(pose, new Vector3f(side * -0.6F, 0.7F, 0.2F), new Vector3f(0, 0.2F, 1), side * -1, slim, 9.5F, 0);
		hands.submit(pose, right ? HumanoidArm.RIGHT : HumanoidArm.LEFT);
		pose.popPose();
		if (push > 0.01F) {
			int slider = slider(id);
			pose.pushPose();
			// The tip of the other hand on the knob.
			float x = (FIRST + STEP * slider + TRACK - 8) / 16 * SIZE, y = (Mth.lerp(SHOWN[slider], LOW, HIGH) - 8) / 16 * SIZE, away = 1 - push;
			pose.translate(x - side * 0.3F * away, y - 0.05F - 0.3F * away, 0.08F + 0.1F * away);
			pose.scale(0.3F, 0.3F, 0.3F);
			TempoView.arm(pose, new Vector3f(side * 0.3F, 0.8F, -0.6F), new Vector3f(0, 0.6F, 0.8F), side, slim, 10, 0);
			hands.submit(pose, right ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
			pose.popPose();
		}
		pose.popPose();
	}
}
