package dev.lockout.client.show;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.render.Puppets;
import dev.lockout.client.ui.Draw;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Two armies lined up in front of each other, inside of a screen. Whoever is new runs in from the edge, whoever is not
 * wanted any more runs out again, and everybody holds what he will have in his hands in the fight.
 */
public final class Parade {
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND, EquipmentSlot.MAINHAND};

	/** @param face a skin, or mob: and what it is */
	public record Post(String face, List<ItemStack> worn, float size) {
	}

	private static final class Unit {
		String face;
		Entity doll;
		float x, size, to, big, walk, y, depth;
		long hop = -10000, swing;
		boolean leaves;
	}

	private record Body(EntityRenderState state, float x, float y, float z, float size) {
	}

	/** @param scale how many units of the interface one unit of the bodies is */
	private record State(List<Body> bodies, int x0, int y0, int x1, int y1, float scale, ScreenRectangle bounds, ScreenRectangle scissorArea) implements PictureInPictureRenderState {
	}

	private static final class Renderer extends PictureInPictureRenderer<State> {
		@Override
		public Class<State> getRenderStateClass() {
			return State.class;
		}

		@Override
		protected float getTranslateY(int height, int guiScale) {
			return height;
		}

		@Override
		protected void renderToTexture(State s, PoseStack pose, SubmitNodeCollector out) {
			Minecraft client = Minecraft.getInstance();
			client.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
			CameraRenderState camera = new CameraRenderState();
			for (Body b : s.bodies) {
				pose.pushPose();
				pose.translate(b.x, b.y, b.z);
				pose.scale(b.size, b.size, b.size);
				pose.rotateDegrees(Axis.ZP, 180);
				pose.rotateDegrees(Axis.XP, -7);
				b.state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
				client.getEntityRenderDispatcher().submit(b.state, camera, 0, 0, 0, pose, out);
				pose.popPose();
			}
		}

		@Override
		protected String getTextureLabel() {
			return "lockout parade";
		}
	}

	public static void init() {
		PictureInPictureRendererRegistry.register(context -> new Renderer());
	}

	private final List<List<Unit>> sides = List.of(new ArrayList<>(), new ArrayList<>());
	private Object world;

	/** Says who has to stand on one side, the first ones closest to the enemy. */
	public void line(int side, List<Post> posts, float width, float height) {
		var level = Minecraft.getInstance().level;
		if (level != world) {
			world = level;
			sides.forEach(List::clear);
		}
		if (level == null) return;
		List<Unit> units = sides.get(side);
		List<Unit> here = new ArrayList<>(units.stream().filter(u -> !u.leaves).toList()), stay = new ArrayList<>();
		for (Post p : posts) {
			Unit u = null;
			for (Unit h : here) if (h.face.equals(p.face)) {
				u = h;
				break;
			}
			if (u == null) {
				u = new Unit();
				u.face = p.face;
				u.doll = p.face.startsWith("mob:") ? Puppets.make(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(p.face.substring(4)))) : Puppets.make(EntityTypes.MANNEQUIN);
				if (u.doll == null) continue;
				if (u.doll instanceof Mannequin m) m.setComponent(DataComponents.PROFILE, dev.lockout.events.Faces.skin(p.face));
				u.x = width + 20 + stay.size() * 8;
				u.swing = Util.getMillis() + 800 + (long) (Math.random() * 5000);
				units.add(u);
			} else here.remove(u);
			if (u.doll instanceof LivingEntity l) for (int i = 0; i < WORN.length; i++) {
				ItemStack now = i < p.worn.size() ? p.worn.get(i) : ItemStack.EMPTY;
				if (ItemStack.matches(l.getItemBySlot(WORN[i]), now)) continue;
				l.setItemSlot(WORN[i], now);
				if (u.x < width) u.hop = Util.getMillis() + stay.size() * 35L;
			}
			// Giants are only as big as the picture.
			u.big = Math.min(p.size, Math.min(height * 0.8F / Math.max(0.3F, u.doll.getBbHeight()), width * 0.6F / Math.max(0.3F, u.doll.getBbWidth())));
			stay.add(u);
		}
		for (Unit u : here) u.leaves = true;
		float all = 0;
		for (Unit u : stay) all += room(u);
		float squeeze = Math.min(1, (width - 14) / Math.max(1, all)), at = 10;
		for (int i = 0; i < stay.size(); i++) {
			Unit u = stay.get(i);
			float w = room(u) * squeeze;
			u.to = at + w / 2;
			at += w;
			u.depth = i % 3 == 1 ? 1 : i % 3 == 2 ? 0.45F : 0;
		}
	}

	private static float room(Unit u) {
		return Math.max(12, u.doll.getBbWidth() * u.big * 0.95F + 2);
	}

	/**
	 * @param x     left edge in units of the table
	 * @param scale of the table
	 */
	public void draw(Draw d, float x, float y, float w, float h, float left, float top, float scale, float seconds, double distance) {
		float time = Util.getMillis() / 1000F;
		List<Body> bodies = new ArrayList<>();
		for (int side = 0; side < 2; side++) {
			List<Unit> units = sides.get(side);
			units.removeIf(u -> u.leaves && u.x > w / 2 + 40);
			int n = 0;
			for (Unit u : units) {
				n++;
				float target = u.leaves ? w / 2 + 60 : u.to + (float) distance, gap = target - u.x, step = Math.clamp(gap, -170 * seconds, 170 * seconds);
				if (Math.abs(gap) < 1.5F) step = gap * Math.min(1, seconds * 10);
				u.x += step;
				float pace = seconds <= 0 ? 0 : Math.abs(step) / seconds;
				u.size += ((u.big) - u.size) * Math.min(1, seconds * 9);
				if (u.size < 1) u.size = u.big;
				u.walk += Math.abs(step) * 0.16F * Math.min(2, 22 / Math.max(6, u.size));
				long now = Util.getMillis();
				float hop = (now - u.hop) / 260F, up = hop > 0 && hop < 1 ? Mth.sin(hop * Mth.PI) * 5 : 0;
				float swing = (now - u.swing) / 320F;
				if (swing > 1) u.swing = now + 1500 + (long) (Math.random() * 6000);
				boolean back = u.leaves || gap > 2;
				// 0 looks away from whoever watches, a bit of the face should always be seen.
				float facing = side == 0 ? back ? 90 : -58 : back ? -90 : 58;
				EntityRenderState state = state(u.doll);
				if (state instanceof LivingEntityRenderState l) {
					l.nameTag = null;
					l.bodyRot = facing;
					l.yRot = (side == 0 ? 1 : -1) * (6 + 9 * Mth.sin(time * 0.7F + n * 1.9F));
					l.xRot = 3 * Mth.sin(time * 0.9F + n);
					l.ageInTicks = time * 20 + n * 17;
					l.walkAnimationPos = u.walk;
					l.walkAnimationSpeed = Math.min(1, pace / 60);
					l.isInvisible = false;
					l.deathTime = 0;
				}
				if (state instanceof ArmedEntityRenderState a) a.swingAnimation = swing > 0 && swing < 1 ? swing : 0;
				float px = w / 2 + (side == 0 ? -u.x : u.x), py = -6 - u.depth * 9 - up;
				bodies.add(new Body(state, (px - w / 2) * scale, py * scale, (-u.depth * 60 - n * 0.4F) * scale, u.size * (1 - u.depth * 0.12F) * scale));
			}
		}
		if (bodies.isEmpty()) return;
		int x0 = Math.round(left + x * scale), y0 = Math.round(top + y * scale), x1 = Math.round(left + (x + w) * scale), y1 = Math.round(top + (y + h) * scale);
		ScreenRectangle bounds = new ScreenRectangle(x0, y0, x1 - x0, y1 - y0);
		d.g.guiRenderState.addPicturesInPictureState(new State(bodies, x0, y0, x1, y1, 1, bounds, null));
	}

	@SuppressWarnings("unchecked")
	private static <E extends Entity, S extends EntityRenderState> EntityRenderState state(E doll) {
		Puppets.place(doll, Vec3.ZERO, 0, 0);
		S state = ((EntityRenderer<E, S>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(doll)).createRenderState(doll, 1);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		return state;
	}
}
