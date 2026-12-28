package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Armour and hearts on their way from the one body to the other. */
public final class SwapView {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	/** Middle of each piece above the feet, in the pixels of the model. */
	private static final float[] MIDDLE = {28, 18, 8.5F, 3};
	/** One piece leaves after the other, and each needs this long. */
	private static final float GAP = 1.6F, FLIGHT = 8, HEARTS = 10;
	/** Hearts of others are shown up to this distance. */
	private static final double NEAR = 18;
	private static final Identifier FULL = heart("full"), HALF = heart("half"), EMPTY = heart("container");

	/** @param a what flies from the first to the second, b the other way. Null stays where it is */
	private record Armor(int from, int to, List<ItemStack> a, List<ItemStack> b, float at) {
		float end() {
			return at + 3 * GAP + FLIGHT;
		}
	}

	private record Hearts(int from, int to, float a, float b, float at) {
	}

	private static final List<Armor> ARMOR = new ArrayList<>();
	private static final List<Hearts> SWAPS = new ArrayList<>();
	private static ArmorModelSet<HumanoidModel<HumanoidRenderState>> models;
	private static EquipmentLayerRenderer painter;
	private static Armor shown;

	private SwapView() {
	}

	private static Identifier heart(String name) {
		return Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/" + name + ".png");
	}

	static void clear() {
		ARMOR.clear();
		SWAPS.clear();
		models = null;
		painter = null;
		shown = null;
		RolesView.clear();
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		switch (what) {
			case "swap_armor" -> {
				Armor swap = new Armor(tag.getIntOr("from", -1), tag.getIntOr("to", -1), read(tag, "a"), read(tag, "b"), now);
				ARMOR.add(swap);
				LocalPlayer own = Minecraft.getInstance().player;
				if (own != null && (swap.from == own.getId() || swap.to == own.getId())) shown = swap;
			}
			case "swap_hearts" -> SWAPS.add(new Hearts(tag.getIntOr("from", -1), tag.getIntOr("to", -1), tag.getIntOr("a", 0), tag.getIntOr("b", 0), now));
			case "roles" -> RolesView.accept(tag, now);
			default -> {
				return false;
			}
		}
		return true;
	}

	private static List<ItemStack> read(CompoundTag tag, String key) {
		var ops = Minecraft.getInstance().level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		ListTag list = tag.getListOrEmpty(key);
		List<ItemStack> stacks = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			CompoundTag piece = list.getCompoundOrEmpty(i);
			stacks.add(piece.getBooleanOr("stays", false) ? null : piece.read("item", ItemStack.CODEC, ops).orElse(ItemStack.EMPTY));
		}
		return stacks;
	}

	static void tick(ClientLevel level, float now) {
		for (Armor s : ARMOR) for (int i = 0; i < 4; i++) {
			// A piece sits.
			float since = now - s.at - i * GAP - FLIGHT;
			if (since < 0 || since >= 1) continue;
			settle(level, level.getEntity(s.to), s.a.get(i), i);
			settle(level, level.getEntity(s.from), s.b.get(i), i);
		}
		ARMOR.removeIf(s -> now > s.end() + 2);
		SWAPS.removeIf(s -> now > s.at + HEARTS + 8);
		if (shown != null && now > shown.at + 70) shown = null;
		RolesView.tick(level, now);
	}

	private static void settle(ClientLevel level, Entity e, ItemStack stack, int i) {
		if (e == null || stack == null || stack.isEmpty()) return;
		var worn = stack.get(DataComponents.EQUIPPABLE);
		if (worn != null) worn.equipSound().ifPresent(s -> level.playLocalSound(e, s, SoundSource.PLAYERS, 0.7F, 1 + i * 0.08F));
		double y = e.getY() + MIDDLE[i] / 16 * 0.94, r = e.getBbWidth() * 0.6;
		if (!own(e)) for (int n = 0; n < 5; n++) {
			double a = n * Math.PI * 2 / 5 + i;
			level.addParticle(ParticleTypes.CRIT, e.getX() + Math.cos(a) * r, y, e.getZ() + Math.sin(a) * r, Math.cos(a) * 0.25, 0.05, Math.sin(a) * 0.25);
		}
	}

	private static boolean own(Entity e) {
		return e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
	}

	public static void pose(net.minecraft.client.renderer.entity.state.LivingEntityRenderState state, PoseStack pose) {
		RolesView.pose(state, pose);
	}

	public static void model(net.minecraft.client.model.Model<?> model, Object state) {
		RolesView.model(model, state);
	}

	public static float flash(net.minecraft.client.renderer.entity.state.LivingEntityRenderState state) {
		return RolesView.flash(state);
	}

	// ------------------------------------------------------------------ armour

	/** As long as a piece is in the air, nobody wears it. */
	public static void extract(Entity entity, EntityRenderState state) {
		RolesView.extract(entity, state);
		if (ARMOR.isEmpty() || !(state instanceof HumanoidRenderState s)) return;
		float now = EventView.now();
		for (Armor swap : ARMOR) {
			boolean first = swap.from == entity.getId();
			if (!first && swap.to != entity.getId()) continue;
			for (int i = 0; i < 4; i++) {
				ItemStack before = (first ? swap.a : swap.b).get(i);
				float t = now - swap.at - i * GAP;
				if (before == null || t >= FLIGHT) continue;
				ItemStack worn = t < 0 ? before : ItemStack.EMPTY;
				switch (i) {
					case 0 -> s.headEquipment = worn;
					case 1 -> s.chestEquipment = worn;
					case 2 -> s.legsEquipment = worn;
					default -> s.feetEquipment = worn;
				}
			}
		}
	}

	private static Vec3 body(Entity e, int slot, float partial) {
		Vec3 at = e.getPosition(partial);
		// The own body is right below the eyes: what comes goes into the chest and does not cover the view.
		if (own(e)) return at.add(0, 0.35 + MIDDLE[slot] / 16 * 0.3, 0);
		return at.add(0, MIDDLE[slot] / 16 * 0.94 * e.getBbHeight() / 1.9, 0);
	}

	private static void fly(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Entity a, Entity b, ItemStack stack, int slot, float t, int side, float partial) {
		var worn = stack.get(DataComponents.EQUIPPABLE);
		if (worn == null || worn.assetId().isEmpty() || worn.slot() != SLOTS[slot]) {
			float k = Style.easeInOut(t);
			World3D.item(pose, out, camera, path(a, b, slot, k, side, partial), stack, 0.6F, k * 6);
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (models == null) {
			models = ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, client.getEntityModels(), HumanoidModel::new);
			painter = new EquipmentLayerRenderer(client.getEntityRenderDispatcher().equipmentAssets, client.getPalettedTextureManager());
		}
		float k = Style.easeInOut(t);
		Vec3 at = path(a, b, slot, k, side, partial);
		float from = a instanceof LivingEntity l ? l.yBodyRot : a.getYRot(), to = b instanceof LivingEntity l ? l.yBodyRot : b.getYRot();
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		// Arrives the way it will sit: one full turn on the way, and tumbling only in the middle.
		pose.rotate(Axis.YP.rotationDegrees(180 - Mth.rotLerp(k, from, to) + (EventView.calm() ? 0 : side * 360 * k)));
		float tumble = EventView.calm() ? 0 : Mth.sin(k * Mth.PI) * (slot == 0 ? 0.5F : 1);
		pose.rotate(Axis.XP.rotationDegrees(tumble * (22 + slot * 9)));
		pose.rotate(Axis.ZP.rotationDegrees(tumble * side * 18));
		// Close to the own eyes a chestplate would be the whole picture.
		float size = 0.9375F * (own(a) || own(b) ? near(at, camera) : 1);
		pose.scale(-size, -size, size);
		pose.translate(0, -(24 - MIDDLE[slot]) / 16, 0);
		HumanoidRenderState state = new HumanoidRenderState();
		painter.renderLayers(slot == 2 ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID, worn.assetId().get(), models.get(SLOTS[slot]), state, stack, pose, out, World3D.around(at), 0);
		pose.popPose();
	}

	private static float near(Vec3 at, Vec3 camera) {
		return (float) Math.clamp((at.distanceTo(camera) - 0.35) / 2.2, 0.18, 1);
	}

	/** Both streams go around each other like cars on a road. */
	private static Vec3 path(Entity a, Entity b, int slot, float k, int side, float partial) {
		Vec3 from = body(a, slot, partial), to = body(b, slot, partial), way = to.subtract(from).multiply(1, 0, 1);
		Vec3 aside = way.lengthSqr() < 0.01 ? Vec3.ZERO : way.normalize().yRot(Mth.HALF_PI).scale(-Math.min(0.75, 0.35 + way.length() * 0.12));
		double bow = Math.sin(k * Math.PI);
		// A helmet is lifted off and put on from above, never through the face.
		if (slot == 0 && !own(a) && !own(b)) return from.lerp(to, Style.easeInOut(Math.clamp((k - 0.22F) / 0.56F, 0, 1))).add(aside.scale(bow * 0.6)).add(0, Math.pow(bow, 0.55) * 0.62, 0);
		return from.lerp(to, k).add(aside.scale(bow)).add(0, bow * (own(a) || own(b) ? 0.12 : 0.3 + Math.min(0.5, way.length() * 0.06)), 0);
	}

	// ------------------------------------------------------------------ hearts

	private static boolean counts(LivingEntity e) {
		return e.isAlive() && !e.isInvisible() && !e.isSpectator() && e.getMaxHealth() <= 100 && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand);
	}

	/** The same hearts as at the bottom of the screen, above everybody. */
	private static void health(PoseStack pose, SubmitNodeCollector out, Vec3 camera, LivingEntity e, float now, float partial) {
		float health = e.getHealth();
		for (Hearts s : SWAPS) {
			// While they are on their way the old ones run out and the new ones come in.
			float t = Math.clamp((now - s.at) / HEARTS, 0, 1);
			if (s.from == e.getId()) health = Math.min(e.getMaxHealth(), Mth.lerp(t, s.a, s.b));
			else if (s.to == e.getId()) health = Math.min(e.getMaxHealth(), Mth.lerp(t, s.b, s.a));
		}
		int most = Mth.ceil(e.getMaxHealth() / 2), points = Mth.ceil(health), row = Math.min(10, most);
		double size = 0.2;
		Vec3 middle = e.getPosition(partial).add(0, e.getBbHeight() + (e.hasCustomName() || e instanceof Player ? 0.62 : 0.3), 0);
		Vec3 look = middle.subtract(camera), side = look.multiply(1, 0, 1).normalize().yRot(-Mth.HALF_PI), near = look.normalize().scale(-0.012);
		if (most > 20) {
			World3D.sprite(pose, out, camera, FULL, middle.add(side.scale(-0.22)), 0.26F, 0, 0xFFFFFFFF, LightCoordsUtil.FULL_BRIGHT);
			World3D.label(pose, out, camera, middle.add(side.scale(0.12)), Component.literal(String.valueOf(Mth.ceil(health / 2))), 0.9F, 0xFFFFFFFF);
			return;
		}
		for (int i = 0; i < most; i++) {
			// Nearly dead hearts tremble, just like the own ones.
			double shake = health <= 4 && !EventView.calm() ? Math.sin(now * 2.4 + i * 2.1) * 0.012 : 0;
			Vec3 at = middle.add(side.scale((i % 10 - (row - 1) / 2.0) * size * 0.89)).add(0, i / 10 * size * 1.05 + shake, 0);
			World3D.sprite(pose, out, camera, EMPTY, at, (float) size, 0, 0xFFFFFFFF, LightCoordsUtil.FULL_BRIGHT);
			if (points > i * 2) World3D.sprite(pose, out, camera, points == i * 2 + 1 ? HALF : FULL, at.add(near), (float) size, 0, 0xFFFFFFFF, LightCoordsUtil.FULL_BRIGHT);
		}
	}

	private static void stream(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Entity a, Entity b, float points, float since, int side, float partial) {
		int count = Math.min(10, Mth.ceil(points / 2));
		for (int i = 0; i < count; i++) {
			float t = (since - i * 0.55F) / 8;
			if (t <= 0 || t >= 1) continue;
			float k = Style.easeInOut(t);
			Vec3 at = path(a, b, 1, k, side, partial).add(0, Math.sin(i * 2.4) * 0.12 * Math.sin(k * Math.PI), 0);
			// Right in front of the own eyes they would be as big as a door.
			float size = 0.3F * Math.min(1, Math.min(t, 1 - t) * 7) * near(at, camera);
			boolean half = i == count - 1 && Mth.ceil(points) % 2 == 1;
			World3D.sprite(pose, out, camera, half ? HALF : FULL, at, size, Mth.sin(since * 0.5F + i) * 0.25F, 0xFFFFFFFF, LightCoordsUtil.FULL_BRIGHT);
		}
	}

	// ------------------------------------------------------------------ drawing

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		for (Armor s : ARMOR) {
			Entity a = level.getEntity(s.from), b = level.getEntity(s.to);
			if (a == null || b == null) continue;
			for (int i = 0; i < 4; i++) {
				float t = (now - s.at - i * GAP) / FLIGHT;
				if (t < 0 || t >= 1) continue;
				if (s.a.get(i) != null && !s.a.get(i).isEmpty()) fly(pose, out, camera, a, b, s.a.get(i), i, t, 1, partial);
				if (s.b.get(i) != null && !s.b.get(i).isEmpty()) fly(pose, out, camera, b, a, s.b.get(i), i, t, -1, partial);
			}
		}
		for (Hearts s : SWAPS) {
			Entity a = level.getEntity(s.from), b = level.getEntity(s.to);
			if (a == null || b == null) continue;
			stream(pose, out, camera, a, b, s.a, now - s.at, 1, partial);
			stream(pose, out, camera, b, a, s.b, now - s.at, -1, partial);
		}
		LocalPlayer own = Minecraft.getInstance().player;
		if (own != null && EventView.active("health_swap")) {
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, own.getBoundingBox().inflate(NEAR), SwapView::counts)) {
				if (e != own && own.hasLineOfSight(e)) health(pose, out, camera, e, now, partial);
			}
		}
		RolesView.render(pose, out, camera, now, partial);
	}

	private static double armor(List<ItemStack> list) {
		double sum = 0;
		for (int i = 0; i < 4; i++) if (list.get(i) != null) sum += list.get(i).getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(Attributes.ARMOR, 0, SLOTS[i]);
		return sum;
	}

	/** What you have got, and whether it was a good deal. */
	static boolean draw(Draw d, EventView.Live l) {
		if (!l.id().equals("armor_swap")) return false;
		LocalPlayer own = Minecraft.getInstance().player;
		if (shown == null || own == null) return true;
		boolean first = shown.from == own.getId();
		List<ItemStack> lost = first ? shown.a : shown.b, got = first ? shown.b : shown.a;
		float age = EventView.now() - shown.at, out = Style.easeInOut((age - 58) / 10), alpha = 1 - out;
		float x = d.width() / 2F - 44, y = d.height() - 76 + out * 6;
		if (alpha < 0.03F) return true;
		int better = (int) Math.round(armor(got) - armor(lost));
		d.plate(x - 4, y - 4, 96 + 22, 24, better > 0 ? 0xFF5CE08A : better < 0 ? 0xFFFF5A4A : Style.GOLD, alpha);
		for (int i = 0; i < 4; i++) {
			float t = (age - i * GAP) / FLIGHT, sx = x + i * 22 + 8, sy = y + 8;
			if (got.get(i) == null) continue;
			// The old one is gone before the new one drops into its place.
			if (t < 0.5F && !lost.get(i).isEmpty()) d.item(lost.get(i), sx, sy - Math.max(0, t) * 14, 16 * (1 - Math.clamp(t * 2, 0, 1)));
			float in = Style.easeBack((t - 0.5F) * 2);
			if (t > 0.5F && alpha > 0.4F) {
				if (!got.get(i).isEmpty()) d.item(got.get(i), sx, sy, 16 * in);
				else d.centered(Component.literal("–"), sx, sy - 4, 1, Style.alpha(Style.MUTED, alpha));
			}
		}
		if (age > 3 * GAP + FLIGHT) d.centeredShadowed(Component.literal(better > 0 ? "+" + better : better < 0 ? "−" + -better : "±0"), x + 98, y + 4, 1, Style.alpha(better > 0 ? 0xFF5CE08A : better < 0 ? 0xFFFF6A5A : Style.GOLD, alpha));
		return true;
	}
}
