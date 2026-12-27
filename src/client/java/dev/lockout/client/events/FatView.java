package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.mixin.ModelPartAccessor;
import dev.lockout.events.Fat;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws every creature fat. The boxes of its model are cut into many small faces, and those are bent into bellies, folds,
 * cheeks and double chins, with the skin it has anyway. On top comes a second skin with sweat, dimples and stretch marks.
 */
public final class FatView {
	private static final String ID = "fat_mobs";
	private static final Identifier SKIN = Lockout.id("textures/entity/fat_skin.png");

	/** @param detail faces per pixel of the model, less for what is far away */
	private record Look(FatBody.Mood mood, float detail) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:fat");
	private static final Map<Model<?>, Skin> SKINS = new WeakHashMap<>();

	/** Faces per pixel, from right in front of the eyes to far away. */
	private static final float[] DETAIL = {1, 0.7F, 0.42F, 0.24F, 0.12F};
	/** How many of them are close by. The more there are, the coarser each one gets. */
	private static int crowd;

	private FatView() {
	}

	private static boolean on() {
		return ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() && EventView.active(ID) && !dev.lockout.client.CameraRig.onStage();
	}

	static void tick() {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			Fat.client(false);
			return;
		}
		boolean changed = Fat.client(on());
		if (!changed && !on()) return;
		int near = 0;
		// Those who come into view later are born with the usual size.
		for (Entity e : client.level.entitiesForRendering()) {
			if (e instanceof LivingEntity && client.player != null && e.distanceToSqr(client.player) < 900) near++;
			if (e instanceof LivingEntity && (changed || Fat.is(e) && e.getBbWidth() < e.getDimensions(e.getPose()).width() - 0.01F)) e.refreshDimensions();
		}
		crowd = near;
	}

	private static float amount() {
		if (!on()) return 0;
		float now = EventView.now();
		EventView.Live live = EventView.get(ID);
		if (live == null) return 0;
		return Style.easeBack(Math.clamp((now - live.begin()) / 22, 0, 1)) * Style.easeInOut(Math.clamp((live.end() - now) / 12, 0, 1));
	}

	/** Notes down how fat this creature is and how its belly swings. */
	public static void extract(Entity entity, EntityRenderState state) {
		float fat = Fat.is(entity) && entity.level().isClientSide() ? amount() : 0;
		if (fat <= 0.01F) {
			if (state.getData(LOOK) != null) state.setData(LOOK, null);
			return;
		}
		float bounce = 0, sway = 0;
		if (state instanceof LivingEntityRenderState living && !EventView.calm()) {
			float speed = Math.min(1, living.walkAnimationSpeed);
			bounce = speed * Mth.sin(living.walkAnimationPos * 1.3324F);
			sway = speed * Mth.cos(living.walkAnimationPos * 0.6662F);
			if (living.hasRedOverlay) {
				bounce += 0.8F * Mth.sin(living.ageInTicks * 2.6F);
				sway += 0.6F * Mth.sin(living.ageInTicks * 2.1F);
			}
		}
		// Belly up and down while falling and landing.
		if (!entity.onGround()) bounce -= (float) Math.clamp(entity.getDeltaMovement().y, -0.8, 0.5);
		float breath = Mth.sin(state.ageInTicks * 0.11F + entity.getId());
		double near = state.distanceToCameraSq;
		int level = Math.min(DETAIL.length - 1, (near < 100 ? 0 : near < 400 ? 1 : near < 1600 ? 2 : 3) + (crowd > 14 ? 1 : 0) + (crowd > 40 ? 1 : 0));
		state.setData(LOOK, new Look(new FatBody.Mood(fat, bounce, sway, breath), DETAIL[level]));
	}

	private static Look look(Object state) {
		return state instanceof EntityRenderState creature ? creature.getData(LOOK) : null;
	}

	/** After the game has put arms and legs in place. */
	static boolean is(Object state) {
		return look(state) != null;
	}

	public static void model(Model<?> model, Object state) {
		Look look = look(state);
		if (look != null) FatBody.of(model.root()).spread(look.mood);
	}

	/** @return false if there is nothing fat about it and the game should draw it itself */
	public static boolean draw(Model<?> model, Object state, PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
		if (model instanceof Arm arm) {
			new Pen(FatBody.limb(arm.root()), arm.look, pose.last(), out, light, overlay, color, false).all();
			return true;
		}
		Look look = look(state);
		if (look == null) return false;
		new Pen(FatBody.of(model.root()), look, pose.last(), out, light, overlay, color, model instanceof Skin).all();
		return true;
	}

	// ------------------------------------------------------------------ the second skin

	/** The same model once more, only with the marks of being fat instead of its own texture. */
	private static final class Skin extends Model<Object> {
		private final Model<Object> inner;

		@SuppressWarnings("unchecked")
		private Skin(Model<?> inner) {
			super(inner.root(), RenderTypes::entityTranslucent);
			this.inner = (Model<Object>) inner;
		}

		@Override
		public void setupAnim(Object state) {
			inner.setupAnim(state);
		}
	}

	/** Right after the body itself has been handed in. */
	public static void skin(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out, int light) {
		Look look = look(state);
		if (look == null || look.detail < 0.6F || state.isInvisible) return;
		out.submitModel(SKINS.computeIfAbsent(model, Skin::new), state, pose, RenderTypes.entityTranslucent(SKIN), light, OverlayTexture.NO_OVERLAY, 0);
	}

	// ------------------------------------------------------------------ one's own arm

	private static final class Arm extends Model<Object> {
		private final Look look;

		private Arm(ModelPart arm, RenderType type, Look look) {
			super(arm, id -> type);
			this.look = look;
		}

		@Override
		public void setupAnim(Object state) {
		}
	}

	/** @return false if the arm is as thin as always */
	public static boolean hand(ModelPart arm, PoseStack pose, SubmitNodeCollector out, RenderType type, int light) {
		float fat = Fat.client() ? amount() : 0;
		if (fat <= 0.01F) return false;
		// In front of the eyes a bit less of it, otherwise there would be nothing else to see.
		out.submitModel(new Arm(arm, type, new Look(new FatBody.Mood(fat * 0.62F, 0, 0, 0), 1)), net.minecraft.util.Unit.INSTANCE, pose, type, light, OverlayTexture.NO_OVERLAY, 0);
		return true;
	}

	// ------------------------------------------------------------------ drawing

	/** One face of a box at its fattest: where its points are, and how they follow the belly up and down, from side to side and with every breath. */
	private record Mesh(float[] at, float[] bounce, float[] sway, float[] breath, float[] fold) {
	}

	private record Cut(ModelPart.Polygon polygon, int w, int h) {
		@Override
		public boolean equals(Object o) {
			return o instanceof Cut c && c.polygon == polygon && c.w == w && c.h == h;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(polygon) * 31 + w * 64 + h;
		}
	}

	private static final FatBody.Mood STILL = new FatBody.Mood(1, 0, 0, 0), BOUNCE = new FatBody.Mood(1, 1, 0, 0), SWAY = new FatBody.Mood(1, 0, 1, 0), BREATH = new FatBody.Mood(1, 0, 0, 1);

	/** Everything that moves moves in a straight line, so four pictures of the fat are enough for all others. */
	private static Mesh mesh(FatBody.Bone bone, Cut cut) {
		int size = (cut.w + 1) * (cut.h + 1);
		Mesh mesh = new Mesh(new float[size * 3], new float[size * 3], new float[size * 3], new float[size * 3], new float[size]);
		ModelPart.Vertex[] v = cut.polygon.vertices();
		Vector3f p = new Vector3f(), q = new Vector3f();
		for (int k = 0; k < size; k++) {
			float s = (float) (k % (cut.w + 1)) / cut.w, t = (float) (k / (cut.w + 1)) / cut.h;
			corner(v, s, t, p);
			mesh.fold[k] = FatBody.push(bone, STILL, p);
			put(mesh.at, k, p);
			FatBody.Mood[] moods = {BOUNCE, SWAY, BREATH};
			float[][] into = {mesh.bounce, mesh.sway, mesh.breath};
			for (int m = 0; m < 3; m++) {
				corner(v, s, t, q);
				FatBody.push(bone, moods[m], q);
				put(into[m], k, q.sub(p));
			}
		}
		return mesh;
	}

	private static void put(float[] into, int k, Vector3f p) {
		into[k * 3] = p.x;
		into[k * 3 + 1] = p.y;
		into[k * 3 + 2] = p.z;
	}

	private static void corner(ModelPart.Vertex[] v, float s, float t, Vector3f p) {
		p.set(mix(v[0].x(), v[1].x(), v[2].x(), v[3].x(), s, t), mix(v[0].y(), v[1].y(), v[2].y(), v[3].y(), s, t), mix(v[0].z(), v[1].z(), v[2].z(), v[3].z(), s, t));
	}

	private static float mix(float a, float b, float c, float d, float s, float t) {
		return (a * (1 - s) + b * s) * (1 - t) + (d * (1 - s) + c * s) * t;
	}

	private static final class Pen {
		private final FatBody body;
		private final Look look;
		private final PoseStack.Pose pose;
		private final VertexConsumer out;
		private final int light, overlay, color;
		private final boolean skin;
		private final Vector3f p = new Vector3f(), a = new Vector3f(), b = new Vector3f(), n = new Vector3f();
		private float[] xs = new float[0], ys = xs, zs = xs, dark = xs;

		Pen(FatBody body, Look look, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color, boolean skin) {
			this.body = body;
			this.look = look;
			this.pose = pose;
			this.out = out;
			this.light = light;
			this.overlay = overlay;
			this.color = color;
			this.skin = skin;
		}

		void all() {
			part(body.root, new Matrix4f(), null, null);
		}

		private void part(ModelPart part, Matrix4f before, FatBody.Bone above, Matrix4f aboveAt) {
			if (!part.visible) return;
			Matrix4f at = new Matrix4f(before).translate(part.x, part.y, part.z).rotateZYX(part.zRot, part.yRot, part.xRot).scale(part.xScale, part.yScale, part.zScale);
			FatBody.Bone bone = body.owner.get(part);
			Matrix4f boneAt = bone == null ? null : bone == above ? aboveAt : at;
			if (!part.skipDraw) {
				// From this part to the one that carries the fat, and from there onto the screen.
				Matrix4f in = bone == null || bone.part == part ? null : new Matrix4f(boneAt).invert().mul(at);
				for (ModelPart.Cube cube : ((ModelPartAccessor) (Object) part).lockout$cubes()) cube(cube, bone, in, boneAt == null ? at : boneAt, part);
			}
			for (ModelPart child : ((ModelPartAccessor) (Object) part).lockout$children().values()) part(child, at, bone, boneAt);
		}

		private int cuts(float length, boolean folds) {
			return Math.clamp(Math.round(length * look.detail * (folds ? 1.5F : 0.9F)), 1, folds ? 22 : 10);
		}

		private void cube(ModelPart.Cube cube, FatBody.Bone bone, Matrix4f in, Matrix4f at, ModelPart part) {
			if (skin && (bone == null || bone.part != part || bone.kind == FatBody.Kind.WING || !main(cube, bone))) return;
			for (ModelPart.Polygon polygon : cube.polygons) face(polygon, bone, in, at);
		}

		private static boolean main(ModelPart.Cube cube, FatBody.Bone bone) {
			return Math.abs((cube.minX + cube.maxX) / 2 - bone.mid.x) < 0.01F && Math.abs((cube.maxX - cube.minX) / 2 - bone.half.x) < 0.01F
					&& Math.abs((cube.maxZ - cube.minZ) / 2 - bone.half.z) < 0.01F;
		}

		/** Longer edges, and those along which there are folds, are cut more often. */
		private int cuts(ModelPart.Vertex from, ModelPart.Vertex to, FatBody.Bone bone, Matrix4f in) {
			if (bone == null) return 1;
			a.set(to.x() - from.x(), to.y() - from.y(), to.z() - from.z());
			float length = a.length();
			if (length < 0.5F) return 1;
			if (in != null) in.transformDirection(a);
			boolean folds = Math.abs(a.get(bone.along)) > 0.7F * length;
			float size = Math.max(bone.half.x, Math.max(bone.half.y, bone.half.z));
			// Small things are as round as they need to be, and huge ones do not need a face for every pixel.
			return cuts(size < 5 ? length * 1.3F : size > 12 ? length * 0.6F : length, folds);
		}

		private void face(ModelPart.Polygon polygon, FatBody.Bone bone, Matrix4f in, Matrix4f at) {
			ModelPart.Vertex[] v = polygon.vertices();
			int w = cuts(v[0], v[1], bone, in), h = cuts(v[0], v[3], bone, in), row = w + 1, size = row * (h + 1);
			if (xs.length < size) {
				xs = new float[size];
				ys = new float[size];
				zs = new float[size];
				dark = new float[size];
			}
			FatBody.Mood mood = look.mood;
			Mesh mesh = bone != null && in == null && mood.amount() == 1 ? (Mesh) body.meshes.computeIfAbsent(new Cut(polygon, w, h), cut -> mesh(bone, (Cut) cut)) : null;
			for (int j = 0; j <= h; j++) for (int i = 0; i <= w; i++) {
				corner(v, (float) i / w, (float) j / h, p);
				float fold = 0;
				if (in != null) in.transformPosition(p);
				if (bone != null) {
					float before = at.m01() * p.x + at.m11() * p.y + at.m21() * p.z + at.m31();
					if (mesh == null) fold = FatBody.push(bone, mood, p);
					else {
						int k = j * row + i, x = k * 3;
						float bounce = mood.bounce(), sway = mood.sway(), breath = mood.breath();
						p.set(mesh.at[x] + bounce * mesh.bounce[x] + sway * mesh.sway[x] + breath * mesh.breath[x],
								mesh.at[x + 1] + bounce * mesh.bounce[x + 1] + sway * mesh.sway[x + 1] + breath * mesh.breath[x + 1],
								mesh.at[x + 2] + bounce * mesh.bounce[x + 2] + sway * mesh.sway[x + 2] + breath * mesh.breath[x + 2]);
						fold = mesh.fold[k];
					}
					at.transformPosition(p);
					// Nobody hangs into the ground, it spreads out there.
					if (body.grounded && before <= 24.05F && p.y > 23.95F) p.y = Math.max(23.95F, before);
				} else at.transformPosition(p);
				p.div(16);
				pose.pose().transformPosition(p);
				int k = j * row + i;
				xs[k] = p.x;
				ys[k] = p.y;
				zs[k] = p.z;
				dark[k] = fold;
			}
			float turn = facing(v, polygon.normal());
			boolean front = bone != null && polygon.normal().get(bone.front) * bone.frontSign > 0.5F;
			for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
				vertex(v, i, j, w, h, turn, bone, front);
				vertex(v, i + 1, j, w, h, turn, bone, front);
				vertex(v, i + 1, j + 1, w, h, turn, bone, front);
				vertex(v, i, j + 1, w, h, turn, bone, front);
			}
		}

		/** Whether the order of the corners goes around the face or against it. The mirror in the pose turns it around once more. */
		private float facing(ModelPart.Vertex[] v, Vector3fc normal) {
			a.set(v[1].x() - v[0].x(), v[1].y() - v[0].y(), v[1].z() - v[0].z());
			b.set(v[3].x() - v[0].x(), v[3].y() - v[0].y(), v[3].z() - v[0].z());
			return (a.cross(b).dot(normal) < 0 ? -1 : 1) * (pose.pose().determinant3x3() < 0 ? -1 : 1);
		}

		private void vertex(ModelPart.Vertex[] v, int i, int j, int w, int h, float turn, FatBody.Bone bone, boolean front) {
			int row = w + 1, k = j * row + i, l = j * row + Math.max(0, i - 1), r = j * row + Math.min(w, i + 1), u = Math.max(0, j - 1) * row + i, d = Math.min(h, j + 1) * row + i;
			a.set(xs[r] - xs[l], ys[r] - ys[l], zs[r] - zs[l]);
			b.set(xs[d] - xs[u], ys[d] - ys[u], zs[d] - zs[u]);
			a.cross(b, n).mul(turn);
			if (n.lengthSquared() < 1e-14F) n.set(0, 1, 0);
			else n.normalize();
			float s = (float) i / w, t = (float) j / h, fold = dark[k];
			// Light hardly reaches into the folds, and the skin there is sore.
			int tint = fold < 0.02F || skin ? color : ARGB.multiply(color, ARGB.colorFromFloat(1, 1 - 0.36F * fold, 1 - 0.52F * fold, 1 - 0.50F * fold));
			float tu, tv;
			if (skin) {
				// Four pictures: belly, flank, face and limb.
				int tile = switch (bone.kind) {
					case UPRIGHT -> front ? 0 : 1;
					case LYING -> 1;
					case HEAD -> front ? 2 : 3;
					default -> 3;
				};
				tu = (tile % 2 + 0.02F + 0.96F * s) / 2;
				tv = (tile / 2 + 0.02F + 0.96F * t) / 2;
			} else {
				tu = mix(v[0].u(), v[1].u(), v[2].u(), v[3].u(), s, t);
				tv = mix(v[0].v(), v[1].v(), v[2].v(), v[3].v(), s, t);
			}
			out.addVertex(xs[k], ys[k], zs[k], tint, tu, tv, overlay, light, n.x, n.y, n.z);
		}
	}
}
