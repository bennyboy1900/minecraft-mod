package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Two friends on one chain. How it pulls is calculated on their own screens, because only those know how fast they really
 * are. The server pairs them, takes the edge off the falls and keeps them together through portals and ender pearls.
 */
public final class Chained extends Run {
	/** Blocks from belt to belt. */
	public static final double LENGTH = 6;

	/**
	 * Where the chain bends over the edge while one stands and the other one hangs below, or null while it is straight.
	 *
	 * @param last where it was a moment ago, for someone who has swung under the ledge
	 */
	public static Vec3 edge(Entity stands, Entity hangs, Vec3 last) {
		if (!stands.onGround() || hangs.onGround() || hangs.getY() > stands.getY() - 0.8) return null;
		Vec3 from = stands.position(), way = hangs.position().subtract(from);
		double far = Math.min(way.horizontalDistance() + 0.4, LENGTH + 3);
		if (way.horizontalDistance() > 0.05) {
			Vec3 step = new Vec3(way.x, 0, way.z).normalize();
			for (double d = 0; d <= far; d += 0.1) {
				Vec3 at = from.add(step.scale(d));
				if (free(stands, at)) return at;
			}
		}
		return last != null && last.distanceTo(from) < LENGTH + 3 && Math.abs(last.y - from.y) < 1.5 && free(stands, last) ? last : null;
	}

	/** Room for a body that hangs down here. */
	private static boolean free(Entity stands, Vec3 at) {
		return stands.level().noCollision(new AABB(at.x - 0.32, at.y - 1, at.z - 0.32, at.x + 0.32, at.y - 0.01, at.z + 0.32));
	}

	/** How much chain it takes from one to the other. */
	public static double far(Vec3 a, Vec3 b, Vec3 edge) {
		return edge == null ? a.distanceTo(b) : a.distanceTo(edge) + edge.distanceTo(b);
	}

	private static final class Link {
		final UUID a, b;
		boolean tight;
		/** Ticks since the two are too far apart, and who has gone away. */
		int apart;
		UUID away;
		Vec3 lastA, lastB, edge;

		Link(UUID a, UUID b) {
			this.a = a;
			this.b = b;
		}
	}

	private final List<Link> links = new ArrayList<>();
	/** Whoever was pulled off by the chain. Such a fall hurts, but does not kill, however long it takes. */
	private final Set<UUID> pulled = new HashSet<>();

	@Override
	protected void start() {
		List<ServerPlayer> all = new ArrayList<>(players());
		if (all.size() < 2) {
			endNow();
			return;
		}
		Collections.shuffle(all, new Random(random.nextLong()));
		for (int i = 0; i + 1 < all.size(); i += 2) link(all.get(i), all.get(i + 1));
		// Nobody stays alone: the last one goes to the end of the last chain.
		if (all.size() % 2 == 1) link(all.get(all.size() - 2), all.getLast());
	}

	private void link(ServerPlayer a, ServerPlayer b) {
		links.add(new Link(a.getUUID(), b.getUUID()));
		if (a.level() != b.level() || a.distanceTo(b) > LENGTH) fetch(b, a);
		sound(a, SoundEvents.ARMOR_EQUIP_CHAIN, 1.2F, 0.7F);
		sound(b, SoundEvents.ARMOR_EQUIP_CHAIN, 1.2F, 0.7F);
		say(a, "with", b.getDisplayName());
		say(b, "with", a.getDisplayName());
		match.markDirty();
	}

	private ServerPlayer find(UUID id) {
		for (ServerPlayer p : players()) if (p.getUUID().equals(id)) return p;
		return null;
	}

	/** Back from the dead or late to the party. */
	@Override
	protected void join(ServerPlayer player) {
		UUID id = player.getUUID();
		match.markDirty();
		for (Link l : links) {
			if (!l.a.equals(id) && !l.b.equals(id)) continue;
			// Whoever comes back comes to the other one, not the other way around.
			l.away = l.a.equals(id) ? l.b : l.a;
			l.lastA = l.lastB = null;
			return;
		}
		for (ServerPlayer o : players()) {
			if (o == player || links.stream().filter(l -> l.a.equals(o.getUUID()) || l.b.equals(o.getUUID())).count() > 1) continue;
			link(o, player);
			return;
		}
	}

	@Override
	protected void tick() {
		pulled.removeIf(id -> {
			ServerPlayer p = find(id);
			if (p == null || p.onGround()) return true;
			softLanding(p, 100);
			return false;
		});
		for (Link l : links) {
			ServerPlayer a = find(l.a), b = find(l.b);
			if (a == null || b == null || a.isSpectator() || b.isSpectator()) {
				l.lastA = l.lastB = null;
				l.tight = false;
				continue;
			}
			boolean same = a.level() == b.level();
			double far = same ? a.distanceTo(b) : 1000;
			together(l, a, b, far);
			l.lastA = a.position();
			l.lastB = b.position();
			l.edge = !same ? null : a.onGround() ? edge(a, b, l.edge) : edge(b, a, l.edge);
			boolean tight = same && far(a.position(), b.position(), l.edge) > LENGTH - 0.25;
			if (tight) {
				boolean hangs = !a.onGround() || !b.onGround();
				for (ServerPlayer p : List.of(a, b)) {
					softLanding(p, 100);
					pulled.add(p.getUUID());
					// Whoever is held does not fall.
					if ((p == a ? b : a).onGround()) p.resetFallDistance();
				}
				if (!l.tight) {
					sound(a, named("block.chain.place"), 1.2F, 0.7F);
					sound(b, named("block.chain.place"), 1.2F, 0.7F);
					if (hangs) {
						sound(a, SoundEvents.ANVIL_LAND, 0.25F, 1.6F);
						ServerPlayer holds = a.onGround() ? a : b;
						if (holds.onGround()) {
							particles(holds.level(), dust(holds.level().getBlockState(under(holds))), holds.position().add(0, 0.1, 0), 20, 0.3, 0.1);
							say(holds, "hold");
							say(holds == a ? b : a, "climb");
						}
					}
				} else if (every(14)) sound(hangs && a.onGround() ? a : b, named("block.chain.step"), 0.8F, 0.6F + random.nextFloat() * 0.3F);
			}
			l.tight = tight;
			if (!tight && every(9) && (a.getKnownMovement().horizontalDistance() > 0.1 || b.getKnownMovement().horizontalDistance() > 0.1)) sound(a, named("block.chain.step"), 0.35F, 1 + random.nextFloat() * 0.3F);
		}
	}

	/** A pearl or a portal takes both along. */
	private void together(Link l, ServerPlayer a, ServerPlayer b, double far) {
		if (far < LENGTH + 8) {
			l.apart = 0;
			l.away = null;
			return;
		}
		if (l.away == null) {
			double movedA = l.lastA == null ? 0 : l.lastA.distanceTo(a.position()), movedB = l.lastB == null ? 0 : l.lastB.distanceTo(b.position());
			l.away = movedB > movedA ? l.b : l.a;
		}
		if (++l.apart < 6) return;
		ServerPlayer to = l.away.equals(l.a) ? a : b;
		// Not in the middle of a fall into the void.
		if (!to.onGround() && !to.isInWater() && l.apart < 60) return;
		fetch(to == a ? b : a, to);
		l.apart = 0;
		l.away = null;
	}

	private void fetch(ServerPlayer p, ServerPlayer to) {
		particles(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 16, 0.3, 0.05);
		BlockPos spot = spot(to.level(), to.blockPosition(), 1.5, 4);
		Vec3 at = spot == null || Math.abs(spot.getY() - to.getY()) > 2 ? to.position() : center(spot);
		p.stopRiding();
		p.teleportTo(to.level(), at.x, at.y, at.z, Set.of(), p.getYRot(), p.getXRot(), true);
		p.resetFallDistance();
		softLanding(p, 60);
		particles(to.level(), ParticleTypes.POOF, at.add(0, 1, 0), 16, 0.3, 0.05);
		sound(p, named("block.chain.break"), 1, 0.7F);
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		ListTag list = new ListTag();
		for (Link l : links) {
			ServerPlayer a = find(l.a), b = find(l.b);
			if (a != null && b != null) list.add(new IntArrayTag(new int[]{a.getId(), b.getId()}));
		}
		tag.put("links", list);
	}

	@Override
	protected void stop() {
		for (Link l : links) {
			ServerPlayer a = find(l.a), b = find(l.b);
			for (ServerPlayer p : new ServerPlayer[]{a, b}) if (p != null) {
				// Whoever hangs over an abyss right now has a long way down.
				softLanding(p, 200);
				if (!p.onGround()) featherLanding(p, 200);
				sound(p, named("block.chain.break"), 1.2F, 0.8F);
			}
			if (a == null || b == null || a.level() != b.level()) continue;
			for (double t = 0; t <= 1; t += 0.1) particles(a.level(), dust(Blocks.IRON_CHAIN.defaultBlockState()), a.position().lerp(b.position(), t).add(0, 0.6, 0), 4, 0.1, 0.05);
		}
	}
}
