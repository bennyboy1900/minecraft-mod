package dev.lockout.client.events;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Whoever Midas has touched: a statue of pure gold, in exactly the pose of that moment. */
public final class GoldView {
	/** The colour of a gold block from its deepest edge to its brightest one. */
	private static final int[] GOLD = {0xFF9C4E06, 0xFFE08A08, 0xFFFFB90F, 0xFFFFDB2E, 0xFFFFF79A};
	private static final int TURNS = 7;

	/** What the body did when it froze. */
	private static final class Statue {
		final float since;
		boolean posed;
		float walk, speed, age, body, head, pitch;

		Statue(float since) {
			this.since = since;
		}
	}

	private static final RenderStateDataKey<Float> LOOK = RenderStateDataKey.create(() -> "lockout:gold");
	private static final Map<Integer, Statue> STATUES = new HashMap<>();
	private static final Map<Identifier, Identifier> TEXTURES = new HashMap<>();

	private GoldView() {
	}

	static void clear() {
		STATUES.clear();
	}

	static void accept(CompoundTag tag, float now) {
		int id = tag.getIntOr("entity", -1);
		if (tag.getBooleanOr("on", true)) STATUES.put(id, new Statue(now));
		else STATUES.remove(id);
	}

	public static void extract(Entity entity, EntityRenderState state) {
		Statue s = STATUES.get(entity.getId());
		if (s == null || !(state instanceof LivingEntityRenderState living)) {
			state.setData(LOOK, null);
			return;
		}
		if (!s.posed) {
			s.posed = true;
			s.walk = living.walkAnimationPos;
			s.speed = living.walkAnimationSpeed;
			s.age = living.ageInTicks;
			s.body = living.bodyRot;
			s.head = living.yRot;
			s.pitch = living.xRot;
		}
		living.walkAnimationPos = s.walk;
		living.walkAnimationSpeed = s.speed;
		living.ageInTicks = s.age;
		living.bodyRot = s.body;
		living.yRot = s.head;
		living.xRot = s.pitch;
		// Metal catches every bit of light.
		state.lightCoords = net.minecraft.util.LightCoordsUtil.pack(Math.max(13, net.minecraft.util.LightCoordsUtil.block(state.lightCoords)), net.minecraft.util.LightCoordsUtil.sky(state.lightCoords));
		state.displayFireAnimation = false;
		state.setData(LOOK, EventView.now() - s.since);
	}

	private static float age(LivingEntityRenderState state) {
		Float age = state.getData(LOOK);
		return age == null ? -1 : age;
	}

	/** Metal all over: no fur, no armour, no glowing eyes. */
	public static boolean bare(LivingEntityRenderState state) {
		return age(state) >= TURNS;
	}

	/** The gold runs over the body before it is hard. */
	public static int tint(LivingEntityRenderState state, int tint) {
		float age = age(state);
		return age < 0 || age >= TURNS ? tint : Style.mix(0xFFFFFFFF, 0xFFFFC21E, age / TURNS);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public static RenderType type(LivingEntityRenderer renderer, LivingEntityRenderState state, RenderType type) {
		if (!bare(state) || state.isInvisible) return type;
		return RenderTypes.entityCutout(TEXTURES.computeIfAbsent(renderer.getTextureLocation(state), from -> {
			Identifier id = Lockout.id("gold/" + from.getNamespace() + "/" + from.getPath());
			Minecraft.getInstance().getTextureManager().registerProvider(id, new Gilded(from));
			return id;
		}));
	}

	/** The picture of the creature with every pixel turned to gold. Its own light and dark stay, so its face stays, too. */
	private static final class Gilded extends TextureProvider2d {
		private final Identifier from;

		Gilded(Identifier from) {
			this.from = from;
		}

		@Override
		public TextureContents prepareState(ResourceManager manager, Identifier id) throws IOException {
			TextureContents contents = TextureContents.load(manager, from);
			NativeImage image = contents.image();
			float least = 1, most = 0;
			for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
				int c = image.getPixel(x, y);
				if (c >>> 24 < 30) continue;
				least = Math.min(least, bright(c));
				most = Math.max(most, bright(c));
			}
			for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
				int c = image.getPixel(x, y);
				if (c >>> 24 < 30) continue;
				float t = most - least < 0.02F ? 0.55F : (bright(c) - least) / (most - least);
				// Grain of cast metal, and a shine that lies across it.
				t = 0.06F + 0.8F * t + 0.07F * ((x * 7 + y * 13) % 5 / 4F - 0.5F) + ((x + y) % 11 < 2 ? 0.13F : 0);
				float at = Math.clamp(t, 0, 0.999F) * (GOLD.length - 1);
				int gold = Style.mix(GOLD[(int) at], GOLD[(int) at + 1], at - (int) at);
				image.setPixel(x, y, c & 0xFF000000 | gold & 0xFFFFFF);
			}
			return contents;
		}

		private static float bright(int c) {
			return ((c >> 16 & 255) * 0.299F + (c >> 8 & 255) * 0.587F + (c & 255) * 0.114F) / 255;
		}
	}
}
