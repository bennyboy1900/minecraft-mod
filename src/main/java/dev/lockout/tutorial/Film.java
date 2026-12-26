package dev.lockout.tutorial;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.authlib.GameProfile;
import dev.lockout.Lockout;
import dev.lockout.world.Painter;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** Everything a scene needs: actors, props, light and noise. All positions are relative to the middle of the set. */
final class Film {
	private static final String[] FACES = {"steve", "alex", "kai", "zuri", "noor", "ari", "efe", "sunny", "makena"};

	/** A player figure that does what the scene tells it. */
	final class Actor {
		final Mannequin body;
		double x;
		double y;
		double z;
		float yaw;
		float pitch;
		private double fromX;
		private double fromZ;
		private double lift;

		private Actor(Mannequin body, double x, double y, double z, float yaw) {
			this.body = body;
			this.x = x;
			this.y = y;
			this.z = z;
			this.yaw = yaw;
		}

		Actor hold(String item) {
			body.setItemSlot(EquipmentSlot.MAINHAND, stack(item));
			return this;
		}

		Actor offhand(String item) {
			body.setItemSlot(EquipmentSlot.OFFHAND, stack(item));
			return this;
		}

		/** Leather in the colour of a team. */
		Actor team(int rgb) {
			ItemStack shirt = stack("leather_chestplate");
			shirt.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
			body.setItemSlot(EquipmentSlot.CHEST, shirt);
			return this;
		}

		Actor armor(String material) {
			body.setItemSlot(EquipmentSlot.HEAD, stack(material + "_helmet"));
			body.setItemSlot(EquipmentSlot.CHEST, stack(material + "_chestplate"));
			body.setItemSlot(EquipmentSlot.LEGS, stack(material + "_leggings"));
			body.setItemSlot(EquipmentSlot.FEET, stack(material + "_boots"));
			return this;
		}

		void swing() {
			body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
		}

		/** Keeps hitting between two moments. */
		void work(int from, int to) {
			if (t >= from && t <= to && (t - from) % 6 == 0) swing();
		}

		/** On the ground in a straight line. Has to be called in every tick of the scene. */
		void run(int from, int to, double toX, double toZ) {
			if (t == from) {
				fromX = x;
				fromZ = z;
			}
			if (t < from || t > to) return;
			double s = (t - from) / (double) Math.max(1, to - from);
			x = fromX + (toX - fromX) * s;
			z = fromZ + (toZ - fromZ) * s;
			yaw = (float) Math.toDegrees(Math.atan2(-(toX - fromX), toZ - fromZ));
			body.setSprinting(t < to && Math.hypot(toX - fromX, toZ - fromZ) / (to - from) > 0.21);
		}

		/** A jump that starts at a moment and lasts for some ticks. Has to be called in every tick it lasts. */
		void jump(int from, int length, double height) {
			if (t < from || t > from + length) return;
			double s = (t - from) / (double) length;
			lift = height * 4 * s * (1 - s);
		}

		/** Again and again, for joy. */
		void cheer(int from) {
			if (t < from) return;
			int phase = (t - from) % 13;
			double s = phase / 12.0;
			lift = 4.6 * s * (1 - s) * body.getScale();
			if (phase == 2) swing();
		}

		void look(double atX, double atY, double atZ) {
			double dx = atX - x;
			double dz = atZ - z;
			yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			pitch = (float) -Math.toDegrees(Math.atan2(atY - y - 1.62, Math.hypot(dx, dz)));
		}

		void sneak(boolean on) {
			body.setPose(on ? Pose.CROUCHING : Pose.STANDING);
			body.setShiftKeyDown(on);
		}

		void size(double scale) {
			body.getAttribute(Attributes.SCALE).setBaseValue(scale);
		}

		void hurt() {
			level.broadcastDamageEvent(body, level.damageSources().generic());
			sound(x, y, z, "entity.player.hurt", 1, 1);
		}

		void leave() {
			body.discard();
		}

		private void apply() {
			if (body.isRemoved() || body.isPassenger()) return;
			Vec3 at = middle.add(x, y + lift, z);
			body.snapTo(at.x, at.y, at.z, yaw, pitch);
			body.setYHeadRot(yaw);
			body.setYBodyRot(yaw);
			lift = 0;
		}
	}

	/** Block 0 0 0 is centred on 0, so that people and blocks use the same numbers. */
	private final Vec3 middle;
	final FilmSet set;
	final ServerLevel level;
	final Painter blocks;
	private final List<GameProfile> stars;
	private final BiConsumer<String, CompoundTag> effects;
	private final List<Actor> actors = new ArrayList<>();
	int t;

	/**
	 * @param stars whose skins the first actors wear
	 * @param effects sends an effect of the mod to everybody
	 */
	Film(FilmSet set, List<GameProfile> stars, BiConsumer<String, CompoundTag> effects) {
		this.set = set;
		this.level = set.level();
		this.middle = Vec3.atBottomCenterOf(set.origin());
		this.stars = stars;
		this.effects = effects;
		this.blocks = new Painter(level, set.origin());
	}

	void begin() {
		actors.clear();
		t = 0;
	}

	void end() {
		actors.forEach(Actor::apply);
	}

	// ------------------------------------------------------------------ people and animals

	Actor actor(int who, double x, double z, float yaw) {
		return actor(who, x, ground(x, z), z, yaw);
	}

	Actor actor(int who, double x, double y, double z, float yaw) {
		CompoundTag tag = nbt("{id:\"minecraft:mannequin\",immovable:1b,hide_description:1b,NoGravity:1b,Invulnerable:1b,Silent:1b}");
		if (who >= stars.size()) {
			CompoundTag face = new CompoundTag();
			face.putString("texture", "minecraft:entity/player/wide/" + FACES[(who - stars.size()) % FACES.length]);
			tag.put("profile", face);
		}
		Mannequin body = (Mannequin) entity(tag, x, y, z, yaw);
		if (who < stars.size()) body.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(stars.get(who)));
		Actor actor = new Actor(body, x, y, z, yaw);
		actors.add(actor);
		return actor;
	}

	/** An animal or monster that only moves when the scene moves it. */
	<T extends Mob> T mob(EntityType<? extends T> type, double x, double y, double z, float yaw) {
		T mob = type.create(level, EntitySpawnReason.EVENT);
		mob.setNoAi(true);
		mob.setSilent(true);
		mob.setPersistenceRequired();
		mob.setPermanentlyInvulnerable(true);
		place(mob, x, y, z, yaw);
		level.addFreshEntity(mob);
		return mob;
	}

	void place(Entity entity, double x, double y, double z, float yaw) {
		Vec3 at = middle.add(x, y, z);
		entity.snapTo(at.x, at.y, at.z, yaw, entity.getXRot());
		if (entity instanceof LivingEntity) {
			entity.setYHeadRot(yaw);
			entity.setYBodyRot(yaw);
		}
	}

	/** Red flash and a small push, without real damage. */
	void hit(LivingEntity victim, double dx, double dz) {
		level.broadcastDamageEvent(victim, level.damageSources().generic());
		Vec3 p = victim.position().subtract(middle);
		place(victim, p.x + dx, p.y, p.z + dz, victim.getYRot());
		particles(net.minecraft.core.particles.ParticleTypes.CRIT, p.x, p.y + 1.2, p.z, 14, 0.3, 0.4);
		sound(p.x, p.y, p.z, "entity.player.attack.strong", 1, 1);
	}

	void vanish(Entity entity) {
		Vec3 p = entity.position().subtract(middle);
		particles(net.minecraft.core.particles.ParticleTypes.POOF, p.x, p.y + 0.8, p.z, 24, 0.35, 0.05);
		entity.discard();
	}

	// ------------------------------------------------------------------ props

	private static CompoundTag nbt(String text) {
		try {
			return TagParser.parseCompoundFully(text);
		} catch (CommandSyntaxException e) {
			throw new IllegalArgumentException(text, e);
		}
	}

	Entity entity(CompoundTag tag, double x, double y, double z, float yaw) {
		Vec3 at = middle.add(x, y, z);
		Entity entity = EntityType.loadEntityRecursive(tag, level, new net.minecraft.world.entity.EntitySpawnRequest(EntitySpawnReason.COMMAND, false), e -> {
			e.snapTo(at.x, at.y, at.z, yaw, 0);
			e.setYHeadRot(yaw);
			e.setYBodyRot(yaw);
			return e;
		});
		level.addFreshEntityWithPassengers(entity);
		return entity;
	}

	Entity entity(String nbt, double x, double y, double z) {
		return entity(nbt(nbt), x, y, z, 0);
	}

	static ItemStack stack(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id)).getDefaultInstance();
	}

	/** A floating item, always bright. */
	Entity item(String id, double x, double y, double z, double size) {
		return entity("{id:\"minecraft:item_display\",item:{id:\"" + id + "\",count:1},item_display:\"fixed\",teleport_duration:2,brightness:{sky:15,block:15},"
				+ "transformation:{translation:[0f,0f,0f],left_rotation:[0f,1f,0f,0f],right_rotation:[0f,0f,0f,1f],scale:[" + size + "f," + size + "f," + size + "f]}}", x, y, z);
	}

	/** A block model of any size, its middle is at the given point. */
	Entity block(String id, double x, double y, double z, double size) {
		double h = -size / 2;
		return entity("{id:\"minecraft:block_display\",block_state:{id:\"minecraft:" + id + "\"},teleport_duration:2,brightness:{sky:15,block:15},"
				+ "transformation:{translation:[" + h + "f," + h + "f," + h + "f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[" + size + "f," + size + "f," + size + "f]}}", x, y, z);
	}

	Entity text(Component text, double x, double y, double z, double size, int color) {
		CompoundTag tag = nbt("{id:\"minecraft:text_display\",billboard:\"center\",background:0,shadow:1b,teleport_duration:2,brightness:{sky:15,block:15},"
				+ "transformation:{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[" + size + "f," + size + "f," + size + "f]}}");
		tag.put("text", ComponentSerialization.CODEC.encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), text.copy().withColor(color)).getOrThrow());
		return entity(tag, x, y, z, 0);
	}

	Entity text(String text, double x, double y, double z, double size, int color) {
		return text(Component.literal(text), x, y, z, size, color);
	}

	void move(Entity entity, double dx, double dy, double dz) {
		entity.snapTo(entity.getX() + dx, entity.getY() + dy, entity.getZ() + dz, entity.getYRot(), entity.getXRot());
	}

	/** A real item that falls and lies around. */
	void drop(String id, double x, double y, double z, double speed) {
		Vec3 at = middle.add(x, y, z);
		var random = level.getRandom();
		ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, stack(id), (random.nextDouble() - 0.5) * speed, 0.1 + random.nextDouble() * speed, (random.nextDouble() - 0.5) * speed);
		item.setNeverPickUp();
		level.addFreshEntity(item);
	}

	double ground(double x, double z) {
		return set.ground((int) Math.floor(x + 0.5), (int) Math.floor(z + 0.5));
	}

	BlockPos pos(int x, int y, int z) {
		return set.origin().offset(x, y, z);
	}

	/** Breaks a block the way players do, with cracks that grow between two moments. */
	void mine(int from, int to, int x, int y, int z, String drops) {
		if (t < from || t > to) return;
		BlockPos pos = pos(x, y, z);
		int id = pos.hashCode();
		if (t == to) {
			level.destroyBlockProgress(id, pos, -1);
			level.destroyBlock(pos, false);
			if (drops != null) drop(drops, x, y + 0.3, z + 0.7, 0.14);
		} else {
			level.destroyBlockProgress(id, pos, (t - from) * 10 / (to - from));
			if ((t - from) % 5 == 0) {
				var sounds = level.getBlockState(pos).getSounds(level);
				sounds.hitSound().ifPresent(hit -> level.playSound(null, pos, hit.value(), SoundSource.BLOCKS, 0.6F, sounds.pitch() * 0.6F));
			}
		}
	}

	// ------------------------------------------------------------------ light and noise

	void time(int ticks) {
		Tutorial.time(level, ticks);
	}

	void particles(ParticleOptions kind, double x, double y, double z, int count, double spread, double speed) {
		Vec3 at = middle.add(x, y, z);
		level.sendParticles(kind, true, true, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}

	/** A sound of the game by its name, or one of ours with "lockout:" in front. */
	void sound(double x, double y, double z, String name, double volume, double pitch) {
		SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(name));
		if (sound == null) {
			Lockout.LOGGER.warn("No sound called {}", name);
			return;
		}
		Vec3 at = middle.add(x, y, z);
		// Straight to everybody: the viewers stand somewhere else than the camera, often out of earshot.
		var packet = new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.Holder.direct(sound), SoundSource.PLAYERS, at.x, at.y, at.z, (float) volume, (float) pitch, level.getRandom().nextLong());
		level.players().forEach(p -> p.connection.send(packet));
	}

	void boom(double x, double y, double z, double power) {
		Vec3 at = middle.add(x, y, z);
		level.explode(null, at.x, at.y, at.z, (float) power, Level.ExplosionInteraction.BLOCK);
	}

	/** The charge from the market, thrown at the south side of a block. It is drawn by the same code as in a round. */
	void throwCharge(Vec3 from, int x, int y, int z, int flight, int fuse) {
		double gravity = 0.045;
		Vec3 start = middle.add(from);
		CompoundTag tag = charge(x, y, z);
		Vec3 speed = middle.add(x, y + 0.5, z + 0.5).subtract(start).scale(1.0 / flight).add(0, gravity * (flight - 1) / 2, 0);
		put(tag, "from", start);
		put(tag, "speed", speed);
		tag.putDouble("gravity", gravity);
		tag.putDouble("drag", 1);
		tag.putInt("lands", flight);
		tag.putInt("fuse", fuse);
		effects.accept("charge_throw", tag);
		sound(from.x, from.y, from.z, "item.trident.throw", 1, 1.3);
	}

	/** The same rope the hook of Lucky Pillars has. */
	void rope(Entity from, Entity to, int color, int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "rope");
		tag.putInt("from", from.getId());
		tag.putInt("to", to.getId());
		tag.putInt("color", color);
		tag.putInt("ticks", ticks);
		effects.accept("pillars", tag);
	}

	/** Something the client plays on its own, like in a round. */
	void effect(String kind, CompoundTag tag) {
		effects.accept(kind, tag);
	}

	void blastCharge(int x, int y, int z) {
		effects.accept("charge_blast", charge(x, y, z));
	}

	private CompoundTag charge(int x, int y, int z) {
		CompoundTag tag = new CompoundTag();
		// Below zero, so that it is never the number of a charge from a round.
		tag.putInt("id", -1);
		tag.putString("dimension", level.dimension().identifier().toString());
		tag.putLong("start", pos(x, y, z).asLong());
		tag.putInt("face", Direction.SOUTH.get3DDataValue());
		put(tag, "at", middle.add(x, y + 0.5, z + 0.5));
		return tag;
	}

	private static void put(CompoundTag tag, String name, Vec3 value) {
		tag.putDouble(name + "x", value.x);
		tag.putDouble(name + "y", value.y);
		tag.putDouble(name + "z", value.z);
	}

	/** Cuts grass and flowers that would stand in the picture. */
	void mow(int x0, int z0, int x1, int z1) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				BlockState plant = level.getBlockState(pos(x, 0, z));
				if (plant.is(Blocks.SHORT_GRASS) || plant.is(Blocks.FERN) || plant.is(BlockTags.SMALL_FLOWERS)) blocks.set(x, 0, z, "air");
			}
		}
	}

	void lightning(double x, double z) {
		var bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
		bolt.setVisualOnly(true);
		place(bolt, x, ground(x, z), z, 0);
		level.addFreshEntity(bolt);
	}

	void firework(double x, double y, double z, int color, int fade, String shape) {
		entity("{id:\"minecraft:firework_rocket\",Life:0,LifeTime:14,FireworksItem:{id:\"minecraft:firework_rocket\",count:1,components:{\"minecraft:fireworks\":{flight_duration:1,explosions:[{shape:\""
				+ shape + "\",colors:[I;" + color + "],fade_colors:[I;" + fade + "],has_trail:1b,has_twinkle:1b}]}}}}", x, y, z);
	}
}
