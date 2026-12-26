package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.mixin.SoundManagerAccessor;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Tempo;
import dev.lockout.game.Marks;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * The speed of the world on this screen: the watch on every wrist, the look at it, the display and the pitch of all
 * sounds. Everything here runs on real time, otherwise it would crawl or race along with the world.
 */
public final class TempoView {
	private static final String ID = "tickspeed";
	/** Made when they are first needed: at the start of the game items have no properties yet. */
	private static ItemStack watch, strap;
	/** Holding a key goes on turning after a moment. */
	private static final long HOLD = 380, REPEAT = 75;
	/** One push of the crown. */
	private static final float PUSH = 260;
	/** The hand that pushes waits a moment for the next push before it goes down again. */
	private static final long STAY = 700;
	/** Where the watch sits on the own arm, in pixels from the shoulder. */
	private static final float WORN = 5.7F;

	/** An arm on its way up to the eyes, or down again. */
	private static final class Raise {
		float value;
		long at = Util.getMillis();

		float step(boolean up) {
			return step(up, 320, 220);
		}

		float step(boolean up, float rise, float fall) {
			long now = Util.getMillis();
			value = Mth.approach(value, up ? 1 : 0, Math.min(200, now - at) / (up ? rise : fall));
			at = now;
			return Style.easeInOut(value);
		}
	}

	private record Look(float raise, float push, boolean left) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:tempo");
	private static final Map<Integer, Raise> RAISED = new HashMap<>();
	private static final Map<Integer, Raise> REACHING = new HashMap<>();
	private static final Map<Integer, Long> PUSHED = new HashMap<>();
	private static int rate = Tempo.NORMAL;
	private static String who = "";
	private static int left;
	private static long leftAt;
	/** Turned here but not confirmed yet. At one tick per second the answer takes a while. */
	private static int ahead;
	private static long aheadAt;
	private static float shown = Tempo.NORMAL;
	private static float pitch = 1;
	private static float played = 1;
	private static double second;
	private static long turnedAt = -10000;
	private static int turned;
	private static long pressed;
	private static long repeated;
	private static long since;
	private static CompoundTag seen;

	private TempoView() {
	}

	public static void init() {
		Registry.register(BuiltInClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE, Lockout.id("tempo"), Hand.CODEC);
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Wrist(avatar));
		});
	}

	static void clear() {
		RAISED.clear();
		REACHING.clear();
		PUSHED.clear();
		rate = Tempo.NORMAL;
		who = "";
		ahead = 0;
		turnedAt = -10000;
		since = 0;
		seen = null;
	}

	// ------------------------------------------------------------------ what the server says

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("tempo")) return false;
		take(tag);
		if (tag.contains("entity")) {
			int id = tag.getIntOr("entity", -1), by = tag.getIntOr("turned", 0);
			LocalPlayer own = Minecraft.getInstance().player;
			// The own push has been shown with the click.
			if (own == null || own.getId() != id) PUSHED.put(id, Util.getMillis());
			else ahead = 0;
			if (by != 0) {
				turned = by;
				turnedAt = Util.getMillis();
			}
		}
		return true;
	}

	private static void take(CompoundTag tag) {
		rate = tag.getIntOr("rate", Tempo.NORMAL);
		who = tag.getStringOr("who", "");
		left = tag.getIntOr("left", 0);
		leftAt = Util.getMillis();
	}

	private static boolean running() {
		EventView.Live live = EventView.get(ID);
		return live != null && live.started();
	}

	/** Above the usual speed the game itself keeps its players slow. Here everybody runs along. */
	public static float tick(float usual, float world) {
		return running() ? world : usual;
	}

	/** Real seconds until it is over. */
	static int seconds() {
		return (int) Math.ceil(millis() / 1000);
	}

	static float part() {
		EventView.Live live = EventView.get(ID);
		return live == null ? 0 : (float) (millis() / (live.def().seconds() * 1000));
	}

	private static double millis() {
		return Math.max(0, left - (Util.getMillis() - leftAt));
	}

	private static int wanted() {
		return Math.clamp(rate + ahead, Tempo.LEAST, Tempo.MOST);
	}

	// ------------------------------------------------------------------ every picture

	static void frame(float seconds) {
		boolean on = running();
		if (on) {
			CompoundTag data = EventView.get(ID).data();
			// Whoever joins late only has the snapshot.
			if (data != seen && since == 0 && data.contains("rate")) take(data);
			seen = data;
			if (since == 0) since = Util.getMillis();
			if (ahead != 0 && Util.getMillis() - aheadAt > 2500) ahead = 0;
			buttons();
		} else if (since != 0) clear();
		float goal = on ? wanted() : Tempo.NORMAL;
		shown += (goal - shown) * (1 - (float) Math.exp(-seconds * 11));
		if (Math.abs(goal - shown) < 0.01F) shown = goal;
		second = (second + seconds * shown / Tempo.NORMAL / 60 * 6) % 1;
		float tone = shown <= Tempo.NORMAL ? 0.5F + (shown - Tempo.LEAST) / (Tempo.NORMAL - Tempo.LEAST) * 0.5F : 1 + 0.9F * (float) Math.pow((shown - Tempo.NORMAL) / (Tempo.MOST - Tempo.NORMAL), 0.7);
		pitch = on || shown != Tempo.NORMAL ? tone : 1;
		if (Math.abs(pitch - played) > 0.004F || pitch == 1 && played != 1) {
			played = pitch;
			((Pitched) ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).lockout$engine()).lockout$repitch();
		}
	}

	/** The sound engine, asked to look at the pitch of everything that plays. */
	public interface Pitched {
		void lockout$repitch();
	}

	public static float pitch(float usual) {
		return pitch == 1 ? usual : Math.clamp(usual * pitch, 0.3F, 3);
	}

	/** Fast looks wide, slow looks close. */
	static float zoom() {
		if (shown == Tempo.NORMAL || EventView.calm()) return 1;
		return shown < Tempo.NORMAL ? 1 - 0.09F * (Tempo.NORMAL - shown) / Tempo.NORMAL : 1 + 0.16F * (shown - Tempo.NORMAL) / (Tempo.MOST - Tempo.NORMAL);
	}

	// ------------------------------------------------------------------ turning

	static boolean held(Player player) {
		return player != null && player.getMainHandItem().is(Marks.TEMPO_WATCH) && running();
	}

	/** Read with every picture. With every tick would be once a second at the slowest speed. */
	private static void buttons() {
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() != null || !held(client.player) || client.player.isSpectator()) {
			pressed = 0;
			return;
		}
		KeyMapping faster = client.options.keyUse, slower = client.options.keyAttack;
		int clicks = 0;
		while (faster.consumeClick()) clicks++;
		while (slower.consumeClick()) clicks--;
		long now = Util.getMillis();
		boolean up = faster.isDown(), down = slower.isDown();
		if (up == down) pressed = 0;
		else if (pressed == 0) pressed = repeated = now;
		else if (now - pressed > HOLD && now - repeated > REPEAT) {
			repeated = now;
			clicks += up ? 1 : -1;
		}
		turn(clicks);
	}

	/** A click that a tick has found first. */
	static void click(boolean slower) {
		turn(slower ? -1 : 1);
	}

	private static void turn(int clicks) {
		if (clicks == 0) return;
		Minecraft client = Minecraft.getInstance();
		int steps = clicks * (client.options.keyShift.isDown() ? 5 : 1);
		ClientMatch.send("event", "tempo", steps);
		ahead = Math.clamp(ahead + steps, Tempo.LEAST - rate, Tempo.MOST - rate);
		aheadAt = Util.getMillis();
		PUSHED.put(client.player.getId(), aheadAt);
	}

	// ------------------------------------------------------------------ display

	private static int color(float rate) {
		if (rate <= Tempo.NORMAL) return Style.mix(0xFF4FB4FF, Style.WARM, (rate - Tempo.LEAST) / (Tempo.NORMAL - Tempo.LEAST));
		float t = (rate - Tempo.NORMAL) / (Tempo.MOST - Tempo.NORMAL);
		return t < 0.4F ? Style.mix(Style.WARM, 0xFFFFB13D, t / 0.4F) : Style.mix(0xFFFFB13D, 0xFFFF4B36, (t - 0.4F) / 0.6F);
	}

	static void draw(Draw d) {
		long now = Util.getMillis();
		boolean calm = EventView.calm();
		float in = calm ? 1 : Style.easeBack((now - since) / 520F);
		float w = 112, h = 44, x = d.width() / 2F, y = 5 - (1 - in) * 56;
		int color = color(shown);
		float pop = calm ? 0 : Math.max(0, 1 - (now - turnedAt) / 260F);
		d.rect(x - w / 2, y, w, h, Style.PANEL);
		d.rect(x - w / 2, y, w, 1.5F, color);
		Component by = Component.literal(who.isEmpty() ? "" : who + ":");
		if (!who.isEmpty()) d.fittedCentered(by, x, y + 5, 0.8F, w - 12, Style.MUTED);
		float line = y + (who.isEmpty() ? 19 : 24);
		Component unit = Component.translatable("event.lockout.tickspeed.unit");
		float number = places() * 12, all = number + 3 + d.font.width(unit) * 0.9F;
		digits(d, x - all / 2 + number / 2, line, 2 * (1 + 0.14F * pop * pop), color);
		d.text(unit, x - all / 2 + number + 3, line - 1, 0.9F, Style.MUTED);
		// Scale with the usual speed in the middle, like on the watch.
		float bx = x - w / 2 + 7, bw = w - 14, by2 = y + h - 6, at = bx + bw * Tempo.dial(shown), middle = bx + bw / 2;
		d.rect(bx, by2, bw, 2, 0xFF33363F);
		d.rect(Math.min(at, middle), by2, Math.abs(at - middle), 2, color);
		d.rect(middle - 0.5F, by2 - 1.5F, 1, 5, Style.MUTED);
		d.rect(at - 1.5F, by2 - 2, 3, 6, 0xFFFFFFFF);
		float t = (now - turnedAt) / 750F;
		if (t < 1 && turned != 0) d.shadowed(Component.literal(turned > 0 ? "+" + turned : Integer.toString(turned)), x + w / 2 + 5, y + 16 - (turned > 0 ? 9 : -9) * Style.easeOut(t), 1.1F, Style.alpha(turned > 0 ? 0xFFFF8A4D : 0xFF6CC4FF, Math.max(0.05F, 1 - t * t)));
		Minecraft client = Minecraft.getInstance();
		if (held(client.player) && (now - since < 14000 || EventsHud.details())) {
			d.centeredShadowed(Component.translatable("event.lockout.tickspeed.keys", client.options.keyUse.getTranslatedKeyMessage(), client.options.keyAttack.getTranslatedKeyMessage()), x, y + h + 5, 0.75F, Style.WARM);
			d.centeredShadowed(Component.translatable("event.lockout.tickspeed.more", client.options.keyShift.getTranslatedKeyMessage()), x, y + h + 14, 0.75F, Style.MUTED);
		}
	}

	private static int places() {
		return shown >= 99.5F ? 3 : shown >= 9.5F ? 2 : 1;
	}

	/** Rolls like the counter of a tape recorder. */
	private static void digits(Draw d, float x, float y, float size, int color) {
		int count = places();
		float roll = shown;
		d.at(x, y, size, () -> {
			for (int place = 0; place < count; place++) {
				int unit = (int) Math.pow(10, place);
				double value = roll / unit;
				// A higher digit only moves while the one below goes from nine to zero.
				double part = place == 0 ? value - Math.floor(value) : Math.max(0, (roll % unit - (unit - 1)));
				int digit = (int) Math.floor(value + 1e-4);
				float dx = (count - 1) * 3F - place * 6 - 3;
				d.g.enableScissor(Math.round(dx) - 1, -5, Math.round(dx) + 7, 5);
				for (int k = 0; k < 2; k++) {
					int n = digit + k;
					float dy = (float) ((k - part) * 10) - 4;
					if (dy < -13 || dy > 5 || n == 0 && place > 0) continue;
					d.g.pose().pushMatrix();
					d.g.pose().translate(dx, dy);
					d.g.text(d.font, Integer.toString(n % 10), 0, 0, color, false);
					d.g.pose().popMatrix();
				}
				d.g.disableScissor();
			}
		});
	}

	// ------------------------------------------------------------------ the watch

	/** Turns the hands of the watch, wherever it is drawn: in the slot, on the wrist or in front of the eyes. */
	public record Hand(String hand) implements RangeSelectItemModelProperty {
		static final MapCodec<Hand> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.STRING.fieldOf("hand").forGetter(Hand::hand)).apply(i, Hand::new));

		@Override
		public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed) {
			return hand.equals("second") ? (float) second : Tempo.dial(shown);
		}

		@Override
		public MapCodec<Hand> type() {
			return CODEC;
		}
	}

	private static void make() {
		if (watch != null) return;
		watch = new ItemStack(Marks.TEMPO_WATCH);
		strap = new ItemStack(Marks.TEMPO_WATCH);
		strap.set(DataComponents.ITEM_MODEL, Lockout.id("tempo_strap"));
	}

	/** How far the other hand is at the watch. */
	private static float reach(int id) {
		return REACHING.computeIfAbsent(id, k -> new Raise()).step(Util.getMillis() - PUSHED.getOrDefault(id, -10000L) < STAY, 130, 280);
	}

	private static float push(int id) {
		float t = (Util.getMillis() - PUSHED.getOrDefault(id, -10000L)) / PUSH;
		return t < 0 || t >= 1 ? 0 : Mth.sin(t * Mth.PI);
	}

	public static void extract(Entity entity, EntityRenderState state) {
		Look look = null;
		if (entity instanceof Player player && state instanceof AvatarRenderState body && !player.isSpectator() && running()) {
			boolean holds = player.getMainHandItem().is(Marks.TEMPO_WATCH), leftWrist = body.mainArm == HumanoidArm.RIGHT;
			look = new Look(RAISED.computeIfAbsent(entity.getId(), k -> new Raise()).step(holds), reach(entity.getId()) * (0.88F + 0.12F * push(entity.getId())), leftWrist);
			// It is worn and not carried.
			if (body.rightHandItemStack.is(Marks.TEMPO_WATCH)) {
				body.rightHandItemState.clear();
				body.rightArmPose = HumanoidModel.ArmPose.EMPTY;
			}
			if (body.leftHandItemStack.is(Marks.TEMPO_WATCH)) {
				body.leftHandItemState.clear();
				body.leftArmPose = HumanoidModel.ArmPose.EMPTY;
			}
			if (look.raise > 0.3F) (leftWrist ? body.leftHandItemState : body.rightHandItemState).clear();
		}
		state.setData(LOOK, look);
	}

	/**
	 * Turns an arm so that it points along one direction and shows its outer side to another.
	 *
	 * @param side 1 for the left arm, -1 for the right one
	 */
	static Matrix3f aim(Vector3f along, Vector3f facing, float side) {
		Vector3f y = new Vector3f(along).normalize(), x = new Vector3f(facing).sub(new Vector3f(y).mul(facing.dot(y))).normalize().mul(side);
		return new Matrix3f(x, y, new Vector3f(x).cross(y));
	}

	static void bend(ModelPart arm, Matrix3f to, float amount) {
		Vector3f goal = to.getEulerAnglesZYX(new Vector3f());
		Quaternionf now = new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).slerp(new Quaternionf().rotationZYX(goal.z, goal.y, goal.x), amount);
		Vector3f angles = now.getEulerAnglesZYX(new Vector3f());
		arm.setRotation(angles.x, angles.y, angles.z);
	}

	/** After the game has put arms and legs in place: the wrist goes up to the eyes, the other hand to the crown. */
	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel player)) return;
		Look look = body.getData(LOOK);
		if (look == null || look.raise <= 0) return;
		float side = look.left ? 1 : -1;
		ModelPart arm = look.left ? player.leftArm : player.rightArm, other = look.left ? player.rightArm : player.leftArm, head = player.head;
		bend(arm, aim(new Vector3f(-0.62F * side, 0.02F, -0.78F), new Vector3f(-0.1F * side, -0.8F, 0.62F), side), look.raise);
		head.xRot = Mth.lerp(look.raise, head.xRot, 0.42F);
		head.yRot = Mth.lerp(look.raise, head.yRot, 0.06F * side);
		if (look.push > 0) bend(other, aim(new Vector3f(0.5F * side, -0.06F, -0.85F), new Vector3f(-side, 0, -0.5F), -side), look.raise * look.push);
	}

	/** Strap and watch on an arm whose joint is the origin. */
	private static void wear(PoseStack pose, SubmitNodeCollector out, int light, boolean leftArm, boolean slim, float size, float down, float turn) {
		float side = leftArm ? 1 : -1, middle = side * (slim ? 0.5F : 1) / 16, wrist = down / 16;
		make();
		pose.pushPose();
		pose.translate(middle, wrist, 0);
		pose.pushPose();
		pose.scale(slim ? 0.82F : 1.02F, 1, 1.02F);
		if (!leftArm) pose.mulPose(new Matrix4f().rotateY(Mth.PI));
		submit(pose, out, light, strap);
		pose.popPose();
		pose.translate(side * ((slim ? 1.5F : 2) + 0.4F) / 16, 0, 0);
		// Twelve o'clock points across the arm, so that the dial is upright when the arm lies in front of the chest.
		pose.mulPose(new Matrix4f(new Matrix3f(new Vector3f(0, side, 0), new Vector3f(0, 0, 1), new Vector3f(side, 0, 0))));
		pose.mulPose(new Matrix4f().rotateZ(turn));
		pose.scale(size, size, size);
		// The middle of the dial and the back of the case come to the wrist.
		pose.translate(0, 1 / 16F, 1.1F / 16);
		submit(pose, out, light, watch);
		pose.popPose();
	}

	private static void submit(PoseStack pose, SubmitNodeCollector out, int light, ItemStack stack) {
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.NONE, client.level, null, 0);
		state.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
	}

	private static final class Wrist extends RenderLayer<AvatarRenderState, PlayerModel> {
		Wrist(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			Look look = state.getData(LOOK);
			if (look == null || state.isInvisible) return;
			pose.pushPose();
			getParentModel().root().translateAndRotate(pose);
			(look.left ? getParentModel().leftArm : getParentModel().rightArm).translateAndRotate(pose);
			wear(pose, out, light, look.left, state.skin.model() == PlayerModelType.SLIM, 0.5F, 7.3F, 0);
			pose.popPose();
		}
	}

	/** Draws one bare arm of the player, as the game does for an empty hand. */
	public interface Arm {
		void submit(PoseStack pose, HumanoidArm arm);
	}

	/** In front of the own eyes: the forearm across the picture with the watch on it, and the other hand that presses a button of the watch. */
	public static void hold(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, float lowered, Arm hands) {
		boolean leftWrist = body.mainArm == HumanoidArm.RIGHT;
		float side = leftWrist ? 1 : -1;
		LocalPlayer player = Minecraft.getInstance().player;
		int id = player == null ? -1 : player.getId();
		float up = Math.min(RAISED.computeIfAbsent(id, k -> new Raise()).step(held(player)), 1 - lowered), push = push(id);
		float reach = reach(id);
		float low = 1 - up, sway = EventView.calm() ? 0 : Mth.sin(Util.getMillis() / 900F) * 0.004F;
		boolean slim = body.skin.model() == PlayerModelType.SLIM;
		pose.pushPose();
		pose.translate(side * -0.03F, -0.14F + sway - low * 0.75F - push * 0.008F, -0.62F);
		pose.mulPose(new Matrix4f().rotateX(-low * 0.9F).rotateZ(side * low * -0.5F));
		pose.pushPose();
		// The forearm comes from the shoulder, which is below the picture and close to the eyes. So its end is never seen, however wide the window is.
		arm(pose, new Vector3f(side * 0.74F, 0.5F, -0.56F), new Vector3f(0, 0.1F, 1), side, slim, WORN, 2.4F);
		hands.submit(pose, leftWrist ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
		joint(pose, side);
		// Turned back on the wrist, so that the usual speed is at the top.
		wear(pose, out, light, leftWrist, slim, 0.38F, WORN, side * -0.42F);
		pose.popPose();
		if (reach > 0.01F) {
			float away = 1 - reach, off = 0.012F * (1 - push);
			pose.pushPose();
			// The other hand comes from below on its own side and presses the button next to the crown.
			pose.translate(side * (0.138F + off + 0.2F * away), 0.128F + off - 0.5F * away, 0.08F + 0.05F * away);
			pose.scale(0.52F, 0.52F, 0.52F);
			arm(pose, new Vector3f(side * -0.5F, 0.75F, -0.45F), new Vector3f(0, 0.3F, 1), -side, slim, 10, 0);
			hands.submit(pose, leftWrist ? HumanoidArm.RIGHT : HumanoidArm.LEFT);
			pose.popPose();
		}
		pose.popPose();
	}

	/** Where the game puts the joint of a bare arm. */
	private static void joint(PoseStack pose, float side) {
		pose.translate(side * 5 / 16, 2 / 16F, 0);
		pose.mulPose(new Matrix4f().rotateZ(side * -0.1F));
	}

	/** Moves the arm so that a point on it, counted in pixels from the joint, is at the origin. */
	static void arm(PoseStack pose, Vector3f along, Vector3f facing, float side, boolean slim, float down, float outside) {
		pose.mulPose(new Matrix4f(aim(along, facing, side)));
		pose.mulPose(new Matrix4f().translate(side * ((slim ? 0.5F : 1) + outside) / 16, down / 16, 0).invert());
		Matrix4f joint = new Matrix4f().translate(side * 5 / 16, 2 / 16F, 0).rotateZ(side * -0.1F);
		pose.mulPose(joint.invert());
	}
}
