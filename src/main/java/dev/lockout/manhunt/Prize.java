package dev.lockout.manhunt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Something to fight over in the mode Warlord. About once a minute there is a treasure somewhere between the camps, a
 * flag that pays a lot, or a while in which every kill pays double, so that nobody can just wait at home.
 */
final class Prize {
	private static final List<String> KINDS = List.of("drop", "rich", "blood");
	/** How long everybody knows of the treasure before it can be opened, and how long the rest goes on. */
	private static final int WARN = 20 * 12, LAST = 20 * 40;
	static final int RING = 5;

	private final Warlord war;
	private int next = 20 * 40, turn = -1, since;
	/** What is going on, or empty. */
	String kind = "";
	/** Which flag pays. */
	int flag;
	/** Where the treasure lies, on the ground. */
	Vec3 at;
	/** From -1 for blue to 1 for red. */
	float pull;
	private BlockPos chest;

	Prize(Warlord war) {
		this.war = war;
	}

	boolean is(String what) {
		return kind.equals(what);
	}

	private int age() {
		return war.time() - since;
	}

	/** Ticks until the treasure can be opened, or until the rest is over. */
	int left() {
		return Math.max(0, is("drop") ? WARN - age() : LAST - age());
	}

	void tick() {
		if (war.time() < 0 || !war.open()) return;
		if (kind.isEmpty()) {
			if (war.time() >= next) begin();
			return;
		}
		if (is("drop")) drop();
		else if (age() >= LAST) over();
	}

	private void begin() {
		// A treasure every other time, because that is what everybody runs for.
		turn++;
		kind = turn % 2 == 0 ? "drop" : KINDS.get(1 + war.random.nextInt(2));
		since = war.time();
		pull = 0;
		if (is("drop")) {
			at = place();
			if (at == null) kind = "blood";
			else war.clear(BlockPos.containing(at), 6);
		}
		if (is("rich")) flag = war.random.nextInt(war.flags.size());
		war.shout("prize", kind);
		if (is("drop")) war.news("chest", "lockout.warlord.news.drop");
		else if (is("rich")) war.news("gold_block", "lockout.warlord.news.rich", letter());
		else war.news("iron_sword", "lockout.warlord.news.blood");
	}

	private Component letter() {
		return Component.literal(String.valueOf((char) ('A' + flag)));
	}

	private void over() {
		kind = "";
		next = war.time() + 20 * (18 + war.random.nextInt(12));
	}

	/** Just as far for both of them, on dry land and not beside a flag. */
	private Vec3 place() {
		int far = Math.clamp(war.field().reach * 5 / 9, 20, 38);
		for (int i = 0; i < 40; i++) {
			int x = war.random.nextInt(9) - 4, z = war.random.nextInt(far * 2 + 1) - far;
			Vec3 g = war.field().ground(x, z);
			if (g.y < 30 || !war.field().level.getFluidState(BlockPos.containing(g).below()).isEmpty()) continue;
			if (war.flags.stream().anyMatch(f -> f.mid().subtract(g).horizontalDistance() < 11)) continue;
			// In a hole it would lie there forever.
			if (war.flags.stream().allMatch(f -> Math.abs(f.at.getY() - g.y) > 12)) continue;
			return new Vec3(Math.floor(g.x) + 0.5, g.y, Math.floor(g.z) + 0.5);
		}
		return null;
	}

	private void drop() {
		var w = war.field().level;
		int age = age();
		if (age < WARN) {
			if (age % 5 == 0) w.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at.x, at.y + 0.2, at.z, 1, 0.1, 0, 0.1, 0.02);
			return;
		}
		if (chest == null) {
			chest = BlockPos.containing(at);
			w.setBlock(chest, Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			w.setBlock(chest.above(), Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			w.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 1, at.z, 3, 0.5, 0.3, 0.5, 0);
			w.playSound(null, chest, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.6F, 1.5F);
		}
		if (age % 10 != 0) return;
		int red = 0, blue = 0;
		for (Troop t : war.around(at, RING + 2)) {
			if (Math.abs(t.pos.y - at.y) > 5 || t.pos.subtract(at).horizontalDistance() > RING) continue;
			if (t.team == 0) red++;
			else blue++;
		}
		int more = Math.clamp(red - blue, -3, 3);
		if (more != 0) pull = Math.clamp(pull + more * 0.06F, -1, 1);
		if (Math.abs(pull) >= 0.999F) open(pull > 0 ? 0 : 1);
		// Nobody wants it.
		else if (age > WARN + 20 * 45) shut();
	}

	private void open(int team) {
		war.camps[team].coins += 80;
		war.camps[team].earned += 80;
		war.camps[team].prizes++;
		for (Troop t : war.around(at, RING + 1)) if (t.team == team) {
			t.pack.add(new ItemStack(Items.GOLDEN_APPLE, 2));
			t.sort();
		}
		var w = war.field().level;
		w.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y + 1.5, at.z, 80, 0.6, 0.8, 0.6, 0.4);
		w.playSound(null, chest, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 2, 0.8F);
		war.news("chest", "lockout.warlord.news.opened", war.side(team).getDisplayName());
		shut();
	}

	private void shut() {
		if (chest != null) for (BlockPos p : List.of(chest.above(), chest)) war.field().level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
		chest = null;
		over();
	}

	boolean belongs(BlockPos p) {
		return chest != null && (p.equals(chest) || p.equals(chest.above()));
	}

	CompoundTag report() {
		CompoundTag tag = new CompoundTag();
		tag.putString("kind", kind);
		tag.putInt("left", left());
		tag.putInt("flag", flag);
		tag.putInt("pull", Math.round(pull * 100));
		if (is("drop")) tag.putIntArray("at", new int[]{(int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z)});
		return tag;
	}
}
