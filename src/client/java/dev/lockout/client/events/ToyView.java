package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.Consumer;

/** The three toys in one place: yo-yo, pogo stick and hula hoop. */
public final class ToyView {
	/** Tin toy colours, the same for all three. */
	static final int RED = 0xFFE23B32, DEEP = 0xFFB3231F, CREAM = 0xFFF7EFDC, BLUE = 0xFF2F6FD0, STEEL = 0xFFC3C8D0, DARK = 0xFF2B2D33, GOLD = 0xFFFFC83D, COTTON = 0xFFF1EBDD;

	private ToyView() {
	}

	static void clear() {
		HoopView.clear();
		PogoView.clear();
		YoYoView.clear();
	}

	static boolean any() {
		return HoopView.any() || PogoView.any();
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		return HoopView.accept(what, tag, at) || PogoView.accept(what, tag, at, now) || YoYoView.accept(what, tag, at);
	}

	static void tick(ClientLevel level) {
		HoopView.tick(level);
		PogoView.tick(level);
		YoYoView.tick(level);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		HoopView.render(pose, out, camera, partial);
		PogoView.render(pose, out, camera, now, partial);
		YoYoView.render(pose, out, camera, partial);
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player p) || !(state instanceof AvatarRenderState body)) return;
		HoopView.extract(p, body);
		PogoView.extract(p, body);
		YoYoView.extract(p, body);
	}

	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		PogoView.pose(state, pose);
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof HumanoidModel<?> m)) return;
		HoopView.model(m, body);
		PogoView.model(m, body);
		YoYoView.model(m, body);
	}

	public static void skin(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out, int light) {
		if (state instanceof AvatarRenderState body && model instanceof HumanoidModel<?> m && !state.isInvisible) YoYoView.skin(m, body, pose, out, light);
	}

	public static void arm(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body) {
		PogoView.arms(pose, out, body);
		YoYoView.arm(pose, out, body);
	}

	public static boolean hides(boolean main) {
		return PogoView.hides(main) || YoYoView.hides(main);
	}

	static Input walk(Input in) {
		return PogoView.walk(in);
	}

	static void move(LocalPlayer p) {
		PogoView.move(p);
	}

	static void frame(float seconds) {
		HoopView.frame(seconds);
		PogoView.frame(seconds);
	}

	static float roll() {
		return HoopView.roll() + PogoView.roll();
	}

	static float zoom() {
		return PogoView.zoom();
	}

	static Vec3 offset(LocalPlayer p, float partial) {
		return HoopView.offset(p, partial).add(0, PogoView.up(p, partial), 0);
	}

	static void hints(List<EventKeys.Hint> list, String id) {
		switch (id) {
			case "hula_hoop" -> HoopView.hints(list);
			case "pogo" -> PogoView.hints(list);
			default -> YoYoView.hints(list);
		}
	}

	// ------------------------------------------------------------------ shared by the three

	static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	/** Seen from the own eyes at the moment. */
	static boolean inside(Entity e) {
		Minecraft client = Minecraft.getInstance();
		return e == client.player && client.options.getCameraType().isFirstPerson() && CameraRig.shot() == null;
	}

	static int light(Entity e, double up) {
		return LightCoordsUtil.getLightCoords(e.level(), BlockPos.containing(e.getX(), e.getY() + up, e.getZ()));
	}

	/** Draws at a place in the world, in pixels, with y upwards. */
	static void draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, int light, Consumer<Pen> pen) {
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> pen.accept(new Pen(p, buffer, light)));
		pose.popPose();
	}

	/** A direction of the world as the model of somebody sees it: x to its left, y down, z to the back. */
	static Vector3f inModel(Vec3 way, float bodyRot) {
		Vec3 ahead = Vec3.directionFromRotation(0, bodyRot), right = Vec3.directionFromRotation(0, bodyRot + 90);
		return new Vector3f((float) -way.dot(right), (float) -way.y, (float) -way.dot(ahead));
	}

	/** The hand with the tool is needed right now. */
	static boolean works(AvatarRenderState s, HumanoidArm arm) {
		return s.mainArm == arm && (s.swingAnimation > 0 || s.isUsingItem);
	}

	static void play(Entity at, SoundEvent sound, float loud, float pitch) {
		at.level().playLocalSound(at.getX(), at.getY() + 0.5, at.getZ(), sound, SoundSource.PLAYERS, loud, pitch, false);
	}

	static void play(Entity at, Holder<SoundEvent> sound, float loud, float pitch) {
		play(at, sound.value(), loud, pitch);
	}
}
