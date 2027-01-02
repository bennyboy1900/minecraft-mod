package dev.kilabor.mc;

import dev.kilabor.life.Life;
import dev.kilabor.life.Place;
import dev.kilabor.life.Stuff;
import dev.kilabor.life.Thing;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** The real world as a bot meets it: real blocks, real chests and real monsters, and nothing it could not see itself. */
final class Wilds implements Place {
	private final ServerLevel level;
	private final BotEntity body;
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	private LevelChunk chunk;
	private int chunkX = Integer.MIN_VALUE, chunkZ;
	private final List<Beast> beasts = new ArrayList<>();

	Wilds(ServerLevel level, BotEntity body) {
		this.level = level;
		this.body = body;
	}

	/** A real monster. */
	private final class Beast implements Foe {
		final Mob mob;

		Beast(Mob mob) {
			this.mob = mob;
		}

		@Override
		public double x() {
			return mob.getX();
		}

		@Override
		public double y() {
			return mob.getY();
		}

		@Override
		public double z() {
			return mob.getZ();
		}

		@Override
		public float wide() {
			return mob.getBbWidth();
		}

		@Override
		public float high() {
			return mob.getBbHeight();
		}

		@Override
		public boolean dead() {
			return mob.isDeadOrDying() || mob.isRemoved();
		}

		@Override
		public boolean hit(Life by, float damage) {
			if (!mob.hurtServer(level, level.damageSources().mobAttack(body), damage)) return false;
			mob.knockback(by.sprint ? 0.9 : 0.4, by.x - mob.getX(), by.z - mob.getZ(), level.damageSources().generic(), 1);
			return true;
		}
	}

	/** Once a tick: who is around, and everybody hunts the bot as if it was a player. */
	void tick(int age) {
		chunk = null;
		beasts.removeIf(Beast::dead);
		if (age % 10 != 0) return;
		beasts.clear();
		for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(body.blockPosition()).inflate(20), m -> m instanceof Enemy && m.isAlive())) {
			beasts.add(new Beast(m));
			if (m.getTarget() == null && m.hasLineOfSight(body)) m.setTarget(body);
		}
	}

	private BlockState state(int x, int y, int z) {
		int cx = x >> 4, cz = z >> 4;
		if (cx != chunkX || cz != chunkZ || chunk == null) {
			chunk = level.getChunkSource().getChunkNow(cx, cz);
			chunkX = cx;
			chunkZ = cz;
		}
		return chunk == null ? null : chunk.getBlockState(at.set(x, y, z));
	}

	@Override
	public byte get(int x, int y, int z) {
		BlockState s = state(x, y, z);
		// What is not loaded is simply solid, so that nobody falls into it.
		return s == null ? WALL : Things.code(s);
	}

	@Override
	public byte seen(int x, int y, int z) {
		BlockState s = state(x, y, z);
		return s == null ? AIR : Things.code(s);
	}

	@Override
	public float top(int x, int y, int z) {
		BlockState s = state(x, y, z);
		return s == null ? 1 : McGrid.top(s);
	}

	@Override
	public float hardness(int x, int y, int z) {
		BlockState s = state(x, y, z);
		return s == null ? -1 : s.getDestroySpeed(level, at.set(x, y, z));
	}

	@Override
	public void set(int x, int y, int z, byte b) {
		level.setBlock(new BlockPos(x, y, z), Things.state(b), Block.UPDATE_ALL);
	}

	@Override
	public byte broken(Life who, int x, int y, int z, byte what) {
		BlockPos p = new BlockPos(x, y, z);
		BlockState s = level.getBlockState(p);
		boolean gives = Things.gives(s, what);
		level.destroyBlock(p, false, body);
		level.destroyBlockProgress(body.getId(), p, -1);
		return gives ? what : 0;
	}

	@Override
	public void placed(Life who, int x, int y, int z, Thing what) {
		BlockPos p = new BlockPos(x, y, z);
		BlockState s = what == Thing.COBBLE ? Blocks.COBBLESTONE.defaultBlockState() : Things.state(what.block);
		level.setBlock(p, s, Block.UPDATE_ALL);
		if (what == Thing.WATER) level.playSound(null, p, net.minecraft.sounds.SoundEvents.BUCKET_EMPTY, net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 0.9F);
	}

	@Override
	public void loot(Life who, int x, int y, int z) {
		BlockPos p = new BlockPos(x, y, z);
		if (!(level.getBlockEntity(p) instanceof Container c)) return;
		if (c instanceof RandomizableContainerBlockEntity r) r.unpackLootTable(null);
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack s = c.getItem(i);
			Thing t = Things.thing(s);
			if (t == null) continue;
			who.give(t, s.getCount());
			who.got[t.ordinal()] += s.getCount();
			c.setItem(i, ItemStack.EMPTY);
		}
		c.setChanged();
	}

	@Override
	public List<? extends Foe> foes(Life who) {
		return beasts;
	}

	/** The cracks in the block he is working on. */
	void cracks(Life b) {
		level.destroyBlockProgress(body.getId(), new BlockPos(b.ax, b.ay, b.az), b.crack > 0 ? Math.min(9, (int) (b.crack * 10)) : -1);
	}
}
