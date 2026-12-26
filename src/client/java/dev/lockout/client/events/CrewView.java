package dev.lockout.client.events;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.net.ScreenPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Shared bodies, shared keys, the screens of the others, statues and hearts on their way to a thief. */
public final class CrewView {
	private record Heart(int from, int to, float at) {
	}

	private static final class Screen {
		Identifier id;
		TextureResources texture;
		long seen;
	}

	private static final Identifier HEART = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/full.png");
	private static final int WIDE = 400, HIGH = 225;
	private static final RenderStateDataKey<Boolean> STONE = RenderStateDataKey.create(() -> "lockout:stone"), STUCK = RenderStateDataKey.create(() -> "lockout:stuck");
	private static final List<Heart> HEARTS = new ArrayList<>();
	/** Keys the others hold at the moment, and when they said so. */
	private static final Map<Integer, int[]> MIME = new HashMap<>();
	private static final Map<UUID, Screen> SCREENS = new HashMap<>();
	private static int told = -1, toldSince;
	private static long shot;
	private static volatile int working;
	private static Vec3 pin;

	private CrewView() {
	}

	static void clear() {
		HEARTS.clear();
		MIME.clear();
		told = -1;
		pin = null;
		SCREENS.values().forEach(CrewView::release);
		SCREENS.clear();
	}

	private static void release(Screen s) {
		Minecraft.getInstance().getTextureManager().release(s.id);
		s.texture.close();
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		switch (what) {
			case "heart" -> HEARTS.add(new Heart(tag.getIntOr("from", -1), tag.getIntOr("entity", -1), now));
			case "mime" -> {
				int id = tag.getIntOr("entity", -1), keys = tag.getIntOr("keys", 0), before = keysOf(id);
				MIME.put(id, new int[]{keys, 0});
				if ((keys & 4) != 0 && (before & 4) == 0) Hands.strike();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private static int keysOf(int id) {
		int[] k = MIME.get(id);
		return k == null ? 0 : k[0];
	}

	// ------------------------------------------------------------------ two in one

	/** -1 alone, 0 the legs, 1 the eyes, 2 only along for the ride */
	static int role() {
		EventView.Live l = EventView.active("two_in_one") ? EventView.get("two_in_one") : null;
		return l == null ? -1 : l.data().getIntOr("role", -1);
	}

	static Entity body() {
		EventView.Live l = EventView.get("two_in_one");
		return l == null ? null : Minecraft.getInstance().level.getEntity(l.data().getIntOr("body", -1));
	}

	/** Passengers of a shared body have none of their own. */
	public static boolean hides(int entity) {
		EventView.Live l = EventView.active("two_in_one") ? EventView.get("two_in_one") : null;
		if (l == null) return false;
		for (int id : l.data().getIntArray("riders").orElse(new int[0])) if (id == entity) return true;
		return false;
	}

	// ------------------------------------------------------------------ one for all

	static Input mime(Input own) {
		if (!EventView.active("one_for_all")) return own;
		boolean jump = own.jump(), shift = own.shift();
		for (int[] k : MIME.values()) {
			jump |= (k[0] & 1) != 0;
			shift |= (k[0] & 2) != 0;
		}
		return new Input(own.forward(), own.backward(), own.left(), own.right(), jump, shift, own.sprint());
	}

	static boolean hitting() {
		if (!EventView.active("one_for_all")) return false;
		for (int[] k : MIME.values()) if ((k[0] & 4) != 0) return true;
		return false;
	}

	/** Only what the own fingers do is told, never what came from somebody else. So nothing can go round in circles. */
	static void tell(boolean jump, boolean shift, boolean attack) {
		if (!EventView.active("one_for_all")) {
			told = -1;
			MIME.clear();
			return;
		}
		// Keys of somebody who has gone silent are let go.
		MIME.values().removeIf(k -> ++k[1] > 40);
		boolean free = Minecraft.getInstance().gui.screen() == null;
		int bits = !free ? 0 : (jump ? 1 : 0) | (shift ? 2 : 0) | (attack ? 4 : 0);
		if (bits == told && ++toldSince < 15) return;
		told = bits;
		toldSince = 0;
		ClientMatch.send("event", "mime", bits);
	}

	// ------------------------------------------------------------------ statues

	private static boolean stone(int id) {
		EventView.Live l = EventView.active("dont_look") ? EventView.get("dont_look") : null;
		if (l == null) return false;
		for (int one : l.data().getIntArray("stone").orElse(new int[0])) if (one == id) return true;
		return false;
	}

	/** True while the own body is stone. */
	static boolean stone() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && ClientMatch.present && ClientMatch.isEvents() && stone(player.getId());
	}

	// ------------------------------------------------------------------ look at me

	private static boolean stuck(int id) {
		EventView.Live l = EventView.active("look_at_me") ? EventView.get("look_at_me") : null;
		if (l == null) return false;
		for (int one : l.data().getIntArray("stuck").orElse(new int[0])) if (one == id) return true;
		return false;
	}

	/** True while nobody looks at the own body. Looking around and hitting still works. */
	static boolean stuck() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && ClientMatch.present && ClientMatch.isEvents() && stuck(player.getId());
	}

	/** Only to keep the head above water. */
	static Input rooted(Input in) {
		LocalPlayer player = Minecraft.getInstance().player;
		return new Input(false, false, false, false, in.jump() && (player.isInWater() || player.isInLava()), in.shift(), false);
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player)) {
			state.setData(STONE, null);
			state.setData(STUCK, null);
			return;
		}
		boolean stone = stone(entity.getId());
		state.setData(STONE, stone ? true : null);
		state.setData(STUCK, stuck(entity.getId()) ? true : null);
		if (stone && state instanceof AvatarRenderState s) {
			// Not a hair moves.
			s.ageInTicks = 0;
			s.walkAnimationSpeed = 0;
		}
		EventView.Live who = EventView.active("who_is_who") ? EventView.get("who_is_who") : null;
		if (who == null || !(state instanceof AvatarRenderState s)) return;
		String skin = who.data().getStringOr("skin", "");
		var connection = Minecraft.getInstance().getConnection();
		if (skin.isEmpty() || connection == null) return;
		var info = connection.getPlayerInfo(UUID.fromString(skin));
		if (info != null) s.skin = info.getSkin();
		if (s.nameTag != null) s.nameTag = Component.literal(who.data().getStringOr("name", "?"));
	}

	public static int tint(EntityRenderState state) {
		return Boolean.TRUE.equals(state.getData(STONE)) ? 0xFF7D8288 : Boolean.TRUE.equals(state.getData(STUCK)) ? 0xFF8FA8E8 : 0;
	}

	// ------------------------------------------------------------------ movement

	static void move(LocalPlayer player) {
		int role = role();
		if (role > 0) {
			// Sits in the body of the friend.
			Entity body = body();
			if (body != null) {
				player.setPos(body.getX(), body.getY(), body.getZ());
				player.setDeltaMovement(Vec3.ZERO);
				player.fallDistance = 0;
			}
		}
		if (stone()) {
			if (pin == null || pin.distanceTo(player.position()) > 3) pin = player.position();
			player.setPos(pin);
			player.setDeltaMovement(Vec3.ZERO);
		} else pin = null;
		// A run-up or a jump ends where the last look did. Falling goes on.
		if (stuck() && !player.isFallFlying() && !player.isPassenger()) {
			Vec3 v = player.getDeltaMovement();
			double keep = player.onGround() ? 0 : 0.5;
			player.setDeltaMovement(v.x * keep, v.y, v.z * keep);
		}
	}

	static void tick(ClientLevel level, float now) {
		HEARTS.removeIf(h -> now > h.at + 16);
		if (!EventView.active("splitscreen") && !SCREENS.isEmpty()) {
			SCREENS.values().forEach(CrewView::release);
			SCREENS.clear();
		}
	}

	/** The heart flies in a high bow from the one chest into the other. */
	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		LocalPlayer own = Minecraft.getInstance().player;
		for (Heart h : HEARTS) {
			Entity a = level.getEntity(h.from), b = level.getEntity(h.to);
			float t = (now - h.at) / 14;
			if (a == null || b == null || t < 0 || t > 1.1F) continue;
			boolean mine = b == own && Minecraft.getInstance().options.getCameraType().isFirstPerson();
			Vec3 from = a.getPosition(partial).add(0, a.getBbHeight() * 0.7, 0), to = b.getPosition(partial).add(0, b.getBbHeight() * (mine ? 0.72 : 0.7), 0);
			float k = Style.easeInOut(Math.min(1, t));
			Vec3 at = from.lerp(to, k).add(0, Math.sin(k * Math.PI) * 1.1, 0);
			float size = 0.55F * (1 + 0.25F * Mth.sin(now * 1.3F)) * (t > 0.9F ? Math.max(0, (1.1F - t) / 0.2F) : 1);
			World3D.flare(pose, out, camera, at, size * 1.3F, 0x90FF3048, 0x00FF3048);
			World3D.sprite(pose, out, camera, HEART, at, size, Mth.sin(now * 0.6F) * 0.3F, 0xFFFFFFFF, LightCoordsUtil.FULL_BRIGHT);
			if (((int) now & 1) == 0) level.addParticle(ParticleTypes.DAMAGE_INDICATOR, at.x, at.y, at.z, 0, 0, 0);
		}
	}

	// ------------------------------------------------------------------ split screen

	private static List<CompoundTag> cells() {
		List<CompoundTag> list = new ArrayList<>();
		if (EventView.active("splitscreen")) EventView.get("splitscreen").data().getListOrEmpty("screens").forEach(t -> list.add((CompoundTag) t));
		return list.size() > 9 ? list.subList(0, 9) : list;
	}

	private static int place(List<CompoundTag> cells) {
		String own = Minecraft.getInstance().player.getUUID().toString();
		for (int i = 0; i < cells.size(); i++) if (cells.get(i).getStringOr("id", "").equals(own)) return i;
		return -1;
	}

	/** The effect that moves the own picture into its field, or null. */
	static String picture() {
		if (CameraRig.onStage() || Minecraft.getInstance().player == null) return null;
		List<CompoundTag> cells = cells();
		int n = cells.size(), i = place(cells);
		return n < 2 || i < 0 ? null : "split_" + (n == 2 ? 2 : n <= 4 ? 4 : 9) + "_" + i;
	}

	public static boolean split() {
		return ClientMatch.present && ClientMatch.isEvents() && picture() != null;
	}

	/** After the world has been drawn and before anything lies on top of it: a small picture for the others. */
	public static void capture() {
		if (!ClientMatch.present || !ClientMatch.isEvents() || !EventView.active("splitscreen") || working > 2) return;
		long now = Util.getMillis();
		if (now - shot < 80 || !ClientPlayNetworking.canSend(ScreenPayload.TYPE)) return;
		shot = now;
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		var texture = target.getColorTexture();
		if (texture == null || target.width < WIDE || target.height < HIGH) return;
		int w = target.width, h = target.height, size = texture.getFormat().blockSize();
		var buffer = RenderSystem.getDevice().createBuffer(() -> "Lockout small picture", 9, (long) w * h * size);
		RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(texture, buffer, 0L, 0);
		working++;
		RenderSystem.queueFencedTask(() -> {
			int[] pixels = new int[WIDE * HIGH];
			try (var read = buffer.map(true, false)) {
				var data = read.data();
				// Four samples for every small pixel are enough and quick.
				double sx = (double) w / WIDE, sy = (double) h / HIGH;
				for (int y = 0; y < HIGH; y++) for (int x = 0; x < WIDE; x++) {
					int r = 0, g = 0, b = 0;
					for (int k = 0; k < 4; k++) {
						int px = (int) ((x + (k % 2 == 0 ? 0.25 : 0.75)) * sx), py = (int) ((y + (k < 2 ? 0.25 : 0.75)) * sy);
						int c = data.getInt((px + py * w) * size);
						r += c & 255;
						g += c >> 8 & 255;
						b += c >> 16 & 255;
					}
					pixels[x + (HIGH - 1 - y) * WIDE] = r / 4 << 16 | g / 4 << 8 | b / 4;
				}
			}
			buffer.close();
			Util.ioPool().execute(() -> {
				try {
					byte[] image = pack(pixels);
					Minecraft.getInstance().execute(() -> {
						if (image != null && Minecraft.getInstance().player != null && ClientPlayNetworking.canSend(ScreenPayload.TYPE)) ClientPlayNetworking.send(new ScreenPayload(Minecraft.getInstance().player.getUUID(), image));
					});
				} finally {
					working--;
				}
			});
		});
	}

	private static byte[] pack(int[] pixels) {
		BufferedImage image = new BufferedImage(WIDE, HIGH, BufferedImage.TYPE_INT_RGB);
		image.setRGB(0, 0, WIDE, HIGH, pixels, 0, WIDE);
		for (float quality : new float[]{0.6F, 0.4F, 0.2F}) {
			var writer = ImageIO.getImageWritersByFormatName("jpg").next();
			try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
				ImageWriteParam how = writer.getDefaultWriteParam();
				how.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
				how.setCompressionQuality(quality);
				writer.setOutput(out);
				writer.write(null, new IIOImage(image, null, null), how);
				out.flush();
				if (bytes.size() < 29000) return bytes.toByteArray();
			} catch (java.io.IOException e) {
				Lockout.LOGGER.warn("Could not pack the small picture", e);
				return null;
			} finally {
				writer.dispose();
			}
		}
		return null;
	}

	public static void receive(ScreenPayload payload) {
		Util.ioPool().execute(() -> {
			try {
				BufferedImage image = ImageIO.read(new ByteArrayInputStream(payload.image()));
				if (image == null || image.getWidth() != WIDE || image.getHeight() != HIGH) return;
				int[] pixels = image.getRGB(0, 0, WIDE, HIGH, null, 0, WIDE);
				Minecraft.getInstance().execute(() -> show(payload.from(), pixels));
			} catch (java.io.IOException | IllegalArgumentException e) {
				Lockout.LOGGER.warn("Could not read a small picture", e);
			}
		});
	}

	private static void show(UUID from, int[] pixels) {
		if (!EventView.active("splitscreen")) return;
		Screen s = SCREENS.computeIfAbsent(from, id -> {
			Screen made = new Screen();
			made.id = Lockout.id("screen/" + id);
			var device = RenderSystem.getDevice();
			var texture = device.createTexture(() -> "Screen of " + id, 5, com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, WIDE, HIGH, 1, 1);
			made.texture = new TextureResources(texture, device.createTextureView(texture), RenderSystem.getSamplerCache().getRepeat(com.mojang.renderpearl.api.textures.FilterMode.LINEAR));
			Minecraft.getInstance().getTextureManager().registerProvider(made.id, new ExternalTextureProvider(made.texture));
			return made;
		});
		try (NativeImage image = new NativeImage(WIDE, HIGH, false)) {
			for (int y = 0; y < HIGH; y++) for (int x = 0; x < WIDE; x++) image.setPixel(x, y, pixels[x + y * WIDE] | 0xFF000000);
			image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), s.texture.texture());
		}
		s.seen = Util.getMillis();
	}

	public static void screens(Draw d) {
		if (!split()) return;
		List<CompoundTag> cells = cells();
		int n = cells.size(), side = n <= 4 ? 2 : 3, rows = n == 2 ? 1 : side, own = place(cells);
		float w = (float) d.width() / side, h = (float) d.height() / rows;
		for (int i = 0; i < side * rows; i++) {
			float x = i % side * w, y = i / side * h;
			if (i == own) {
				// The own cross sits in the middle of the own field.
				float cx = x + w / 2, cy = y + h / 2;
				d.rect(cx - 4.5F, cy - 0.5F, 9, 1, 0xC0FFFFFF);
				d.rect(cx - 0.5F, cy - 4.5F, 1, 4, 0xC0FFFFFF);
				d.rect(cx - 0.5F, cy + 0.5F, 1, 4, 0xC0FFFFFF);
			} else {
				d.rect(x, y, w, h, 0xFF101216);
				Screen s = i < n ? SCREENS.get(UUID.fromString(cells.get(i).getStringOr("id", new UUID(0, 0).toString()))) : null;
				if (s != null && Util.getMillis() - s.seen < 5000) {
					boolean half = n == 2;
					d.g.pose().pushMatrix();
					d.g.pose().translate(x, y);
					d.g.pose().scale(w / 200, h / 225);
					d.g.blit(GuiPipeline.TEXTURED, s.id, 0, 0, half ? 100 : 0, 0, 200, 225, half ? 200 : 400, 225, WIDE, HIGH);
					d.g.pose().popMatrix();
				}
			}
			if (i < n) {
				Component name = Component.literal(cells.get(i).getStringOr("name", ""));
				float size = 0.9F, tw = d.font.width(name) * size, tx = x + w / 2 - tw / 2;
				d.rect(tx - 5, y + 4, tw + 10, 13, 0xB0101216);
				d.rect(tx - 5, y + 16, tw + 10, 1, i == own ? Style.GOLD : 0xFF8A9099);
				d.text(name, tx, y + 7, size, i == own ? Style.GOLD : 0xFFFFFFFF);
			}
		}
		for (int i = 1; i < side; i++) d.rect(i * w - 1, 0, 2, d.height(), 0xFF08090B);
		for (int i = 1; i < rows; i++) d.rect(0, i * h - 1, d.width(), 2, 0xFF08090B);
	}
}
