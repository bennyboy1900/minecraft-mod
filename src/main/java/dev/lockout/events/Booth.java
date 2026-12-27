package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Somebody comes along with something to sell. Finds the place for it in front of the players, and gives the land back afterwards. */
abstract class Booth extends Run {
	/** The height of the middle of the menus. */
	static final double MENU = 2.92;
	/** How many blocks behind the counter still belong to it. */
	private final int back;
	protected final Map<UUID, Stand> stands = new HashMap<>();

	Booth(int back) {
		this.back = back;
	}

	final class Stand {
		final Entity seller;
		final ServerLevel level;
		final Vec3 spot;
		final int since = time;
		final List<BlockPos> blocks = new ArrayList<>();
		AABB room;

		Stand(Entity seller, ServerLevel level, Vec3 spot) {
			this.seller = seller;
			this.level = level;
			this.spot = spot;
		}
	}

	/** Where a stand could be: the middle of the counter and the way the customers come from. */
	record Site(BlockPos counter, Direction front, int back) {
		/** @param x to the side, @param y up, @param z towards the customers */
		BlockPos at(int x, int y, int z) {
			return counter.relative(front.getClockWise(), x).relative(front, z).above(y);
		}

		AABB room() {
			return AABB.encapsulatingFullBlocks(at(-2, 0, -back), at(2, 4, 1));
		}

		Vec3 point(double x, double y, double z) {
			Vec3 side = Vec3.atLowerCornerOf(front.getClockWise().getUnitVec3i()), ahead = Vec3.atLowerCornerOf(front.getUnitVec3i());
			return Vec3.atBottomCenterOf(counter).add(side.scale(x)).add(ahead.scale(z)).add(0, y, 0);
		}
	}

	/** Where the player looks, if there is any way to do it: trees and hills give way and come back later. Only then further to the side. */
	Site site(ServerPlayer player) {
		ServerLevel level = player.level();
		Site best = null;
		double least = 110;
		for (int turn = 0; turn < 16; turn++) {
			double angle = Math.toRadians(player.getYRot() + (turn % 2 == 0 ? 1 : -1) * (turn + 1) / 2 * 22.5);
			Vec3 dir = new Vec3(-Math.sin(angle), 0, Math.cos(angle));
			for (int far = 5; far <= 8; far++) {
				Vec3 to = player.position().add(dir.scale(far));
				BlockPos counter = floor(level, BlockPos.containing(to.x, player.getBlockY(), to.z));
				if (counter == null) continue;
				Site site = new Site(counter, Direction.getApproximateNearest(dir.scale(-1)), back);
				double cost = cost(level, site) + 4 * Math.pow((turn + 1) / 2, 2) + 4 * Math.abs(counter.getY() - player.getBlockY()) + (far - 5) + (seen(player, site) ? 0 : 25);
				if (cost < least) {
					least = cost;
					best = site;
				}
			}
		}
		return best;
	}

	/** The ground closest to the height of the customer, but not the top of a tree. */
	private static BlockPos floor(ServerLevel level, BlockPos near) {
		for (int step = 0; step <= 10; step++) {
			BlockPos pos = near.above(step % 2 == 0 ? step / 2 : -(step + 1) / 2);
			if (standable(level, pos) && !level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.LEAVES)) return pos;
		}
		return null;
	}

	/** Nothing stands between the customer and the counter. */
	private static boolean seen(ServerPlayer player, Site site) {
		return player.level().clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(), site.point(0, 1.6, 1.6), net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, player))
				.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
	}

	private double cost(ServerLevel level, Site site) {
		AABB room = site.room();
		if (stands.values().stream().anyMatch(s -> s.room != null && s.room.intersects(room)) || players().stream().anyMatch(p -> p.level() == level && p.getBoundingBox().intersects(room))) return 1000;
		double cost = 0;
		for (int x = -2; x <= 2; x++) {
			for (int z = -back; z <= 1; z++) {
				if (!level.getWorldBorder().isWithinBounds(site.at(x, 0, z))) return 1000;
				for (int y = 0; y <= 4; y++) {
					BlockPos pos = site.at(x, y, z);
					if (level.getBlockState(pos).hasBlockEntity() || match.temp.contains(level, pos)) return 1000;
					if (!free(level, pos)) cost++;
				}
				if (level.getBlockState(site.at(x, -1, z)).getCollisionShape(level, site.at(x, -1, z)).isEmpty()) cost++;
			}
		}
		return cost;
	}

	void put(Stand stand, BlockPos pos, BlockState state) {
		if (match.temp.put(stand.level, pos, state, left() + 100)) stand.blocks.add(pos);
	}

	/** Leaves and the like that would hang in front of the sign above the roof. */
	void clearSign(Stand stand, Site site) {
		for (int x = -2; x <= 2; x++) for (int z = 0; z <= 2; z++) for (int y = z == 2 ? 3 : 5; y <= 5; y++) {
			BlockPos pos = site.at(x, y, z);
			BlockState there = stand.level.getBlockState(pos);
			if (!there.isAir() && !there.hasBlockEntity()) put(stand, pos, state("air"));
		}
	}

	/** Something from {@link Decor} at this place of the stand, turned towards the customers. */
	static Decor.Piece piece(Site site, String model, double x, double y, double z, double size, boolean bright, int... colours) {
		return new Decor.Piece(model, site.point(x, y, z), site.front().toYRot(), size, bright, colours);
	}

	/** The cloth over the heads of the customers. It hangs on the front edge of the roof. */
	static Decor.Piece awning(Site site, int one, int two) {
		return piece(site, "stand_awning", 0, 3.89, 1.385, 1.77, false, one, two);
	}

	/** The title and the list of a menu that hangs on the back wall, written on its board. */
	void menu(ServerLevel level, Site site, double x, Component title, List<Component> lines, double size, boolean left) {
		float yaw = site.front().toYRot();
		adopt(Decor.text(level, title, site.point(x, MENU + 0.655, -1.42), yaw, 0, 0.64, 200, false));
		// The list has the middle of the room below the title.
		double high = lines.size() * size * 0.25;
		adopt(Decor.text(level, Decor.lines(lines), site.point(x, MENU - 0.16 - high / 2, -1.42), yaw, 0, size, (int) (1.2 / 0.025 / size), left));
	}

	/** A board on the ground in front of the counter, a little turned towards the middle. */
	void easel(ServerLevel level, Site site, double x, double z, double size, List<Component> text, double letters) {
		float yaw = site.front().toYRot() + (x < 0 ? -14 : 14);
		adopt(Decor.spawn(level, new Decor.Piece("stand_easel", site.point(x, size / 2, z), yaw, size, false)));
		Vec3 ahead = Vec3.directionFromRotation(0, yaw);
		// The lower on the board, the further it stands out.
		double low = size * 0.58 - text.size() * letters * 0.125, out = size * (0.06 + (1.06 - low / size) * Math.sin(Math.toRadians(11)));
		adopt(Decor.text(level, Decor.lines(text), site.point(x, low, z).add(ahead.scale(out)), yaw, 11, letters, (int) (0.6 * size / 0.025 / letters), false));
	}

	void speak(Entity seller, String line) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", seller.getId());
		tag.putString("key", def.id() + "." + line);
		showAll("bubble", tag);
	}

	/** A stand of somebody else that is close enough to share. */
	Stand near(ServerPlayer player, double reach) {
		for (Stand s : stands.values()) if (s.level == player.level() && !s.seller.isRemoved() && s.spot.distanceTo(player.position()) < reach) return s;
		return null;
	}

	void close(Stand stand) {
		if (stand.seller instanceof net.minecraft.world.entity.npc.villager.AbstractVillager trader && trader.getTradingPlayer() instanceof ServerPlayer p) p.closeContainer();
		for (BlockPos pos : stand.blocks) match.temp.back(stand.level, pos);
		if (stand.room == null) return;
		// Where the stand has been there may be a hill again.
		for (ServerPlayer p : players()) {
			if (p.level() != stand.level || !p.getBoundingBox().intersects(stand.room) || stand.level.noCollision(p)) continue;
			BlockPos up = ground(stand.level, p.getBlockX(), p.getBlockZ(), p.getBlockY(), 8, 1);
			if (up != null) p.teleportTo(p.getX(), up.getY(), p.getZ());
		}
	}

	@Override
	protected void stop() {
		new HashSet<>(stands.values()).forEach(this::close);
	}
}
