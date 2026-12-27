package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A doctor with a chair appears in front of everybody. Whoever sits down picks one gene, sleeps for five seconds and is somebody else for the rest of the run. */
public final class GeneLab extends Run {
	public static final String ID = "gene_lab";
	/** What is going on at a chair. The client knows these numbers. */
	public static final int WAITS = 0, BENDS = 1, CHOOSES = 2, WORKS = 3, WAKES = 4;
	/** How long he bends down before he asks, when the eyes are shut, when the gene is in, and when they open again. */
	public static final int LEANS = 28, SHUT = 14, SPLICED = 90, OPENS = SHUT + 100;
	/** How long he looks at his work before he is gone. */
	private static final int ADMIRES = 56;
	/** Icons on one strand. */
	private static final int OFFERS = 8;
	/** When he leaves his place next to the chair, while nobody can see it. */
	private static final int WALKS = 88;
	private static final double SIDE = 0.98, BACK = -0.3, AHEAD = 3.3;

	private static final class Case {
		final UUID player;
		final GeneChair chair;
		final Trader doctor;
		List<Gene> offer;
		Gene gene;
		int phase, since, born;
		boolean gone;

		Case(UUID player, GeneChair chair, Trader doctor) {
			this.player = player;
			this.chair = chair;
			this.doctor = doctor;
		}
	}

	private final Map<UUID, Case> cases = new HashMap<>();

	// ------------------------------------------------------------------ coming

	@Override
	protected void join(ServerPlayer player) {
		Case known = cases.get(player.getUUID());
		if (known != null && (known.gone || known.chair.level() == player.level() && !known.chair.isRemoved())) return;
		if (known != null) vanish(known);
		cases.remove(player.getUUID());
		Vec3 at = place(player);
		if (at == null) return;
		ServerLevel level = player.level();
		Vec3 way = player.position().subtract(at);
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		GeneChair chair = spawn(GeneChair.TYPE, level, at, c -> c.snapTo(at.x, at.y, at.z, yaw, 0));
		if (chair == null) return;
		Vec3 spot = chair.point(SIDE, 0, BACK);
		Trader doctor = spawn(Trader.DOCTOR, level, spot, d -> {
			d.setPermanentlyInvulnerable(true);
			d.snapTo(spot.x, spot.y, spot.z, yaw, 0);
			d.face(yaw);
			ItemStack needle = new ItemStack(Items.STICK);
			needle.set(DataComponents.ITEM_MODEL, Lockout.id("gene_syringe"));
			d.setItemSlot(EquipmentSlot.MAINHAND, needle);
		});
		if (doctor == null) return;
		Case c = new Case(player.getUUID(), chair, doctor);
		c.born = time;
		chair.asked = p -> sit(c, p);
		doctor.asked = p -> talk(c, p);
		cases.put(player.getUUID(), c);
		particles(level, ParticleTypes.POOF, at.add(0, 0.7, 0), 30, 0.5, 0.05);
		particles(level, ParticleTypes.POOF, spot.add(0, 1, 0), 24, 0.35, 0.04);
		sound(level, at, named("lockout:gene.appear"), 1.1F, 1);
		phase(c, WAITS);
	}

	/** In front of the player, with room for the chair, for the man next to it, and to get up again. */
	private Vec3 place(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 best = null;
		double least = 100;
		for (int turn = 0; turn < 16; turn++) {
			int off = (turn + 1) / 2;
			double angle = Math.toRadians(player.getYRot() + (turn % 2 == 0 ? 1 : -1) * off * 22.5);
			Vec3 dir = new Vec3(-Math.sin(angle), 0, Math.cos(angle)), side = new Vec3(dir.z, 0, -dir.x);
			for (double far = 3.1; far <= 6; far += 0.8) {
				Vec3 to = player.position().add(dir.scale(far));
				BlockPos floor = ground(level, (int) Math.floor(to.x), (int) Math.floor(to.z), player.getBlockY(), 2, 3);
				if (floor == null || !level.getWorldBorder().isWithinBounds(floor)) continue;
				Vec3 at = new Vec3(to.x, floor.getY(), to.z);
				if (!free(level, at, 1.2, 2) || crowded(level, at)) continue;
				// He stands to the right of the patient, who looks back at the player.
				double cost = off * 3 + Math.abs(at.y - player.getY()) * 2 + (far - 3.1);
				if (!stands(level, at.add(side.scale(SIDE)).add(dir.scale(-BACK)))) cost += 30;
				if (!stands(level, at.add(dir.scale(-1.75)))) cost += 12;
				if (level.clip(new ClipContext(player.getEyePosition(), at.add(0, 1.2, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) cost += 20;
				if (cost < least) {
					least = cost;
					best = at;
				}
			}
		}
		return best;
	}

	private static boolean free(ServerLevel level, Vec3 at, double wide, double high) {
		AABB room = EntityDimensions.fixed((float) wide, (float) high).makeBoundingBox(at.add(0, 0.02, 0));
		return level.noCollision(room) && !level.containsAnyLiquid(room);
	}

	private static boolean stands(ServerLevel level, Vec3 at) {
		return free(level, at, 0.6, 1.8) && !level.noCollision(EntityDimensions.fixed(0.5F, 0.3F).makeBoundingBox(at.add(0, -0.35, 0)));
	}

	private boolean crowded(ServerLevel level, Vec3 at) {
		return cases.values().stream().anyMatch(c -> !c.gone && c.chair.level() == level && c.chair.position().distanceTo(at) < 3.4)
				|| players().stream().anyMatch(p -> p.level() == level && p.position().distanceTo(at) < 1.6);
	}

	// ------------------------------------------------------------------ on the chair

	private void phase(Case c, int phase) {
		c.phase = phase;
		c.since = time;
		c.chair.locked = phase == WORKS;
		ListTag list = new ListTag();
		int begin = match.runningTicks() - time;
		for (Case each : cases.values()) {
			if (each.gone) continue;
			CompoundTag tag = new CompoundTag();
			tag.putString("who", each.player.toString());
			tag.putInt("chair", each.chair.getId());
			tag.putInt("doctor", each.doctor.getId());
			tag.putInt("phase", each.phase);
			tag.putInt("since", begin + each.since);
			if (each.gene != null) tag.putString("gene", each.gene.id);
			list.add(tag);
		}
		data.put("cases", list);
		match.markDirty();
	}

	private void sit(Case c, ServerPlayer player) {
		if (c.gone || c.phase != WAITS || player.isShiftKeyDown()) return;
		if (!c.player.equals(player.getUUID())) {
			say(player, "not_yours");
			return;
		}
		if (c.offer == null) c.offer = offer(player);
		if (c.offer.isEmpty()) {
			say(player, "perfect");
			return;
		}
		if (!player.startRiding(c.chair)) return;
		sound(c.chair, named("lockout:gene.sit"), 1, 1);
		speak(c, "sit" + random.nextInt(2));
		phase(c, BENDS);
	}

	/** Something else for everybody, and never what somebody already has. */
	private List<Gene> offer(ServerPlayer player) {
		List<Gene> all = new ArrayList<>(List.of(Gene.values()));
		all.removeIf(g -> !mode.genes().fits(player, g));
		Collections.shuffle(all, new java.util.Random(random.nextLong()));
		return List.copyOf(all.subList(0, Math.min(OFFERS, all.size())));
	}

	private void talk(Case c, ServerPlayer player) {
		if (c.gone) return;
		boolean own = c.player.equals(player.getUUID());
		if (own && c.phase == CHOOSES) open(c, player);
		else if (c.phase == WAITS) {
			if (own) sit(c, player);
			else speak(c, "queue");
		}
	}

	private void open(Case c, ServerPlayer player) {
		CompoundTag tag = new CompoundTag();
		tag.putIntArray("offer", c.offer.stream().mapToInt(Gene::ordinal).toArray());
		show(player, "gene_menu", tag);
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		Case c = cases.get(player.getUUID());
		if (c == null || c.gone || c.phase != CHOOSES) return;
		switch (what) {
			case "gene" -> {
				Gene gene = Gene.of(value);
				if (gene == null || !c.offer.contains(gene) || !mode.genes().fits(player, gene) || player.getVehicle() != c.chair) return;
				c.gene = gene;
				// Whoever has made up their mind is treated to the end.
				length = Math.max(length, time + OPENS + ADMIRES + 20);
				sound(c.chair, named("lockout:gene.work"), 1, 1);
				speak(c, "work" + random.nextInt(3));
				phase(c, WORKS);
			}
			case "gene_no" -> {
				speak(c, "no");
				player.stopRiding();
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ the treatment

	@Override
	protected void tick() {
		if (every(20)) for (ServerPlayer p : players()) if (!cases.containsKey(p.getUUID()) || cases.get(p.getUUID()).chair.isRemoved() && !cases.get(p.getUUID()).gone) join(p);
		for (Case c : List.copyOf(cases.values())) if (!c.gone) treat(c);
		if (!cases.isEmpty() && cases.values().stream().allMatch(c -> c.gone) && players().stream().allMatch(p -> cases.containsKey(p.getUUID()))) endNow();
	}

	private void treat(Case c) {
		ServerPlayer player = match.server.getPlayerList().getPlayer(c.player);
		int t = time - c.since;
		boolean seated = player != null && player.isAlive() && player.getVehicle() == c.chair;
		if (c.phase == BENDS || c.phase == CHOOSES) {
			if (!seated) {
				phase(c, WAITS);
				t = 0;
			}
		} else if (c.phase == WORKS && !seated) {
			// Whatever has torn the patient from the chair, the treatment has to be repeated.
			if (player == null || !player.isAlive() || player.level() != c.chair.level() || !player.startRiding(c.chair, true, false)) {
				c.gene = null;
				phase(c, WAITS);
				t = 0;
			}
		}
		Trader doctor = c.doctor;
		doctor.busy = c.phase != WAITS;
		switch (c.phase) {
			case WAITS -> {
				doctor.act(Trader.NOTHING);
				stay(doctor, c.chair.point(SIDE, 0, BACK));
				if (time - c.born == 16) speak(c, "hello" + random.nextInt(3));
				else if ((time - c.born) % 200 == 190 && left() > 120) speak(c, "call" + random.nextInt(3));
				if (left() == 80) speak(c, "bye");
			}
			case BENDS -> {
				stay(doctor, c.chair.point(SIDE, 0, BACK));
				look(doctor, c.chair.point(0, 0, BACK));
				doctor.act(Trader.EXAMINES);
				if (t >= LEANS) {
					phase(c, CHOOSES);
					open(c, player);
				}
			}
			case CHOOSES -> doctor.act(Trader.EXAMINES);
			case WORKS -> works(c, player, t);
			case WAKES -> {
				look(doctor, player == null ? c.chair.position() : player.position());
				doctor.act(t < 10 || t > 34 ? Trader.NOTHING : Trader.CHEERS);
				if (t == 6) speak(c, "done" + random.nextInt(3));
				if (t >= ADMIRES) vanish(c);
			}
			default -> {
			}
		}
	}

	private void works(Case c, ServerPlayer player, int t) {
		ServerLevel level = (ServerLevel) c.chair.level();
		Trader doctor = c.doctor;
		Vec3 end = c.chair.point(0, 0, AHEAD);
		boolean walks = stands(level, end) && stands(level, c.chair.point(SIDE + 0.35, 0, 1.4));
		if (t < WALKS || !walks) {
			doctor.act(t < SHUT ? Trader.EXAMINES : t < WALKS ? Trader.OPERATES : Trader.NOTHING);
			if (t > SHUT && t < WALKS && t % 11 == 0) {
				Vec3 at = c.chair.point(0, 1.05, -0.1);
				var spark = new net.minecraft.core.particles.DustParticleOptions(c.gene.color, 0.9F);
				particles(level, spark, at, 7, 0.22, 0.02);
				if (t % 22 == 0) particles(level, ParticleTypes.ELECTRIC_SPARK, at, 5, 0.15, 0.25);
			}
		} else {
			// Around the feet to the front, so that he is the first thing one sees.
			doctor.act(Trader.NOTHING);
			float way = Math.min(1, (t - WALKS) / (float) (OPENS - 4 - WALKS));
			Vec3 from = c.chair.point(SIDE, 0, BACK), over = c.chair.point(SIDE + 0.7, 0, 1.9), at = from.lerp(over, way).lerp(over.lerp(end, way), way), before = doctor.position();
			doctor.setPos(at.x, at.y, at.z);
			if (way < 1) look(doctor, at.add(at.subtract(before)));
			else look(doctor, c.chair.position());
		}
		if (t == SPLICED) {
			mode.genes().give(player, c.gene);
			Vec3 at = c.chair.point(0, 0.9, 0);
			particles(level, new net.minecraft.core.particles.DustParticleOptions(c.gene.color, 1.4F), at, 40, 0.45, 0.05);
			particles(level, ParticleTypes.HAPPY_VILLAGER, at, 10, 0.5, 0.05);
			sound(c.chair, named("lockout:gene.done"), 1, 1);
		}
		if (t < OPENS + 8) return;
		phase(c, WAKES);
		player.stopRiding();
		Vec3 to = doctor.getEyePosition().subtract(player.getEyePosition());
		player.teleportTo(level, player.getX(), player.getY(), player.getZ(), java.util.Set.of(), (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 0, false);
	}

	private static void stay(Trader doctor, Vec3 spot) {
		if (doctor.position().distanceToSqr(spot) > 0.02) doctor.setPos(spot.x, spot.y, spot.z);
	}

	private static void look(Trader doctor, Vec3 at) {
		Vec3 way = at.subtract(doctor.position());
		if (way.horizontalDistanceSqr() > 1e-6) doctor.face((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
	}

	private void speak(Case c, String line) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", c.doctor.getId());
		tag.putString("key", def.id() + "." + line);
		showAll("bubble", tag);
	}

	/** His work is done. */
	private void vanish(Case c) {
		if (c.gone) return;
		c.gone = true;
		for (Entity e : List.of(c.doctor, c.chair)) {
			if (e.isRemoved()) continue;
			e.ejectPassengers();
			ServerLevel level = (ServerLevel) e.level();
			particles(level, ParticleTypes.POOF, e.position().add(0, e.getBbHeight() / 2, 0), 34, 0.35, 0.05);
			particles(level, ParticleTypes.CLOUD, e.position().add(0, e.getBbHeight() / 2, 0), 14, 0.3, 0.03);
			if (e == c.doctor) sound(e, named("lockout:gene.poof"), 1, 1);
			e.discard();
		}
		phase(c, WAITS);
	}

	/** Nobody is attacked in their sleep. */
	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		Case c = cases.get(player.getUUID());
		return c == null || c.gone || c.phase == WAITS || c.phase == WAKES || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? amount : 0;
	}

	@Override
	protected boolean allowUse(ServerPlayer player, ItemStack stack) {
		Case c = cases.get(player.getUUID());
		return c == null || c.gone || c.phase == WAITS || c.phase == WAKES;
	}

	/** What has been chosen is not lost because of a bad connection. */
	@Override
	protected void leave(ServerPlayer player) {
		Case c = cases.get(player.getUUID());
		if (c == null || c.gone) return;
		if (c.phase == WORKS && c.gene != null && !mode.genes().has(player, c.gene)) mode.genes().give(player, c.gene);
		player.stopRiding();
		boolean treated = c.phase >= WORKS;
		vanish(c);
		if (!treated) cases.remove(player.getUUID());
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("body");
		g.add(ID, "lockout:gene_syringe", "good", 3, 80, 1.3, "place", Scene::grounded, GeneLab::new);
		return g.list;
	}
}
