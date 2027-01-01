package dev.kilabor.mc;

import dev.kilabor.lab.Brain;
import dev.kilabor.lab.Group;
import dev.kilabor.learn.Net;
import dev.kilabor.learn.Rng;
import dev.kilabor.macro.Deed;
import dev.kilabor.macro.Item;
import dev.kilabor.macro.MacroSim;
import dev.kilabor.macro.Milestone;
import dev.kilabor.macro.Survivor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Many bots that really play Minecraft: real blocks, real monsters, real nights. */
public final class WildSession implements Session {
	private final Group group;
	private final ServerLevel level;
	final int mode;
	final List<WildBot> bots = new ArrayList<>();
	final Rng rng = new Rng(System.nanoTime());
	final Net.Pass pass, planPass;
	int time;
	private final BlockPos start;
	private int plans, scans;
	private long busy;
	private final Map<BlockPos, Integer> bad = new HashMap<>();
	private final List<Mob> monsters = new ArrayList<>();
	public int lives, best;
	public final int[] milestones = new int[Milestone.COUNT];
	public final int[] tried = new int[Deed.COUNT], worked = new int[Deed.COUNT];

	/** @param mode see {@link MacroSim} */
	public WildSession(Group group, int mode, int count, ServerLevel level, BlockPos near) {
		this.group = group;
		this.mode = mode;
		this.level = level;
		start = near;
		pass = group.live[Brain.MOVE.ordinal()].pass();
		planPass = group.live[Brain.PLAN.ordinal()].pass();
		for (int i = 0; i < Math.clamp(count, 1, dev.kilabor.lab.Config.MOST); i++) {
			WildBot b = new WildBot(this, i);
			bots.add(b);
			// One after the other, because each of them may need new land, and that takes the game a while.
			if (i < 5) rebirth(b);
			else b.rest = (i - 4) * 3;
		}
	}

	void rebirth(WildBot b) {
		int spread = 8 + (int) Math.min(bots.size(), 6 * Math.sqrt(bots.size()));
		for (int tries = 0; ; tries++) {
			int x = start.getX() + (int) (rng.gauss() * spread), z = start.getZ() + (int) (rng.gauss() * spread);
			level.getChunk(x >> 4, z >> 4);
			BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
			if (tries > 30 || level.getFluidState(p.below()).isEmpty() && !level.getBlockState(p.below()).is(BlockTags.LEAVES)) {
				b.born(level, p);
				return;
			}
		}
	}

	/** Thinking about ways is expensive, so only a few bots may do it in the same tick. */
	boolean mayPlan() {
		return plans-- > 0 && System.nanoTime() < busy;
	}

	boolean mayScan() {
		return scans-- > 0 && System.nanoTime() < busy;
	}

	boolean taken(BlockPos p, WildBot by) {
		return !bad.isEmpty() && bad.containsKey(p);
	}

	void avoid(BlockPos p) {
		bad.put(p.immutable(), time + 2400);
	}

	void count(Deed d, boolean ok) {
		tried[d.ordinal()]++;
		if (ok) worked[d.ordinal()]++;
	}

	void over(WildBot b, boolean success) {
		lives++;
		Survivor s = b.s;
		best = Math.max(best, s.far());
		for (int i = 0; i < milestones.length; i++) if (s.done[i]) milestones[i]++;
		group.lived(b.index, mode, s, success, s.reached() / (float) s.quest.path.size(), 0, 0, true);
	}

	boolean give(WildBot from) {
		WildBot to = null;
		for (WildBot b : bots) if (b != from && b.rest == 0 && b.body.level() == from.body.level() && b.body.distanceToSqr(from.body) < 24 * 24 && (to == null || b.s.reached() < to.s.reached())) to = b;
		if (to == null) return false;
		boolean any = false;
		for (Item i : new Item[]{Item.LOG, Item.COBBLE, Item.COAL, Item.RAW_IRON, Item.IRON, Item.MEAT, Item.RAW_MEAT, Item.PLANK}) {
			int n = (from.s.has(i) - to.s.has(i)) / 2;
			if (n <= 0 || from.s.has(i) - n < i.need / 2) continue;
			from.s.inv[i.ordinal()] -= n;
			to.s.gain(i, n);
			any = true;
		}
		return any;
	}

	/** The dragon only wakes up for real players, so somebody has to do it for the bots. */
	void end(ServerLevel end) {
		if (time % 100 != 0) return;
		end.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL, new net.minecraft.world.level.ChunkPos(0, 0), 7);
		var fight = end.getDragonFight();
		if (fight != null && end.getDragons().isEmpty() && end.hasChunk(0, 0)) fight.findOrCreateDragon();
	}

	@Override
	public void tick() {
		time++;
		// More bots may think at once, but only as long as the game stays smooth.
		plans = scans = Math.max(3, bots.size() / 10);
		busy = System.nanoTime() + 18_000_000;
		if (time % 200 == 0) bad.values().removeIf(t -> t < time);
		// Whoever comes first may plan first, so the order changes.
		int n = bots.size();
		for (int i = 0; i < n; i++) bots.get((i + time) % n).tick();
		if (time % 20 == 0) monsters();
	}

	/** Without a real player nearby the game does not let anything appear, but bots need their dangers too. */
	private void monsters() {
		monsters.removeIf(m -> {
			if (m.isRemoved() || !m.isAlive()) return true;
			for (WildBot b : bots) if (b.rest == 0 && b.body.level() == m.level() && b.body.distanceToSqr(m) < 64 * 64) return false;
			m.discard();
			return true;
		});
		for (WildBot b : bots) {
			if (b.rest > 0 || !rng.chance(0.12) || monsters.size() > 40 + bots.size() * 2) continue;
			ServerLevel in = (ServerLevel) b.body.level();
			if (in.dimension() == Level.END) continue;
			int around = 0;
			for (Mob m : monsters) if (m.level() == in && m.distanceToSqr(b.body) < 32 * 32) around++;
			if (around > 3) continue;
			double a = rng.range(0, 6.28F), r = rng.range(14, 30);
			BlockPos p = BlockPos.containing(b.body.getX() + Math.cos(a) * r, b.body.getY(), b.body.getZ() + Math.sin(a) * r);
			if (in.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) continue;
			boolean surface = in.dimension() == Level.OVERWORLD && b.body.getY() > 55;
			if (surface) p = in.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
			else {
				int k = 0;
				while (k++ < 12 && !(in.getBlockState(p).isAir() && in.getBlockState(p.above()).isAir() && in.getBlockState(p.below()).isSolid())) p = p.below(k % 2 == 0 ? k : -k);
				if (k > 12) continue;
			}
			EntityType<? extends Mob> type = kind(in, b, surface, p);
			if (type == null) continue;
			Mob m = type.create(in, EntitySpawnReason.EVENT);
			if (m == null) continue;
			m.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, rng.range(0, 360), 0);
			if (!in.noCollision(m) || !in.getFluidState(p).isEmpty()) continue;
			m.finalizeSpawn(in, in.getCurrentDifficultyAt(p), EntitySpawnReason.EVENT, null);
			hunt(m);
			m.addTag(Live.TAG);
			in.addFreshEntity(m);
			monsters.add(m);
		}
	}

	private EntityType<? extends Mob> kind(ServerLevel in, WildBot b, boolean surface, BlockPos p) {
		if (in.dimension() == Level.NETHER) {
			if (b.s.fortress && b.deed == Deed.BLAZES) return EntityTypes.BLAZE;
			return rng.chance(0.3) ? EntityTypes.ENDERMAN : rng.chance(0.4) ? EntityTypes.SKELETON : null;
		}
		if (surface && !b.s.night()) {
			// Animals grow back slowly.
			if (!rng.chance(0.15) || !in.getBlockState(p.below()).is(Blocks.GRASS_BLOCK)) return null;
			return rng.chance(0.4) ? EntityTypes.COW : rng.chance(0.5) ? EntityTypes.SHEEP : EntityTypes.CHICKEN;
		}
		if (in.getBrightness(LightLayer.BLOCK, p) > 0) return null;
		float r = rng.unit();
		return r < 0.38 ? EntityTypes.ZOMBIE : r < 0.6 ? EntityTypes.SKELETON : r < 0.75 ? EntityTypes.SPIDER : r < 0.87 ? EntityTypes.CREEPER : EntityTypes.ENDERMAN;
	}

	/** Makes a monster go for bots like for players. */
	static void hunt(Mob m) {
		if (m instanceof net.minecraft.world.entity.monster.Enemy && !(m instanceof net.minecraft.world.entity.monster.Enderman))
			m.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(m, BotEntity.class, true));
	}

	@Override
	public Group group() {
		return group;
	}

	@Override
	public String title() {
		return mode == MacroSim.SURVIVE ? "Survival" : mode == MacroSim.RESOURCE ? "Ressourcen" : mode == MacroSim.COOP ? "Team" : group.config.quest.lives() ? group.config.quest.title : "Speedrun";
	}

	@Override
	public ServerLevel level() {
		return level;
	}

	@Override
	public void close() {
		for (WildBot b : bots) b.close();
		for (Mob m : monsters) m.discard();
	}

	@Override
	public Bag bag(int at) {
		WildBot b = bots.get(at);
		List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
		for (dev.kilabor.macro.Item i : dev.kilabor.macro.Item.values()) Bag.put(items, net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(i.id)), b.s.inv[i.ordinal()]);
		return Bag.of(b.body, views().get(at), items, -1, -1);
	}

	@Override
	public List<View> views() {
		List<View> out = new ArrayList<>();
		for (WildBot b : bots) out.add(new View(b.index, group.bots[b.index % group.bots.length].name, b.rest > 0 ? -1 : b.body.getId(), b.s.health / 20, b.doing(), b.s.reached() / (float) b.s.quest.path.size(), b.rest > 0,
				b.rest > 0 ? 0 : b.s.reached() + Math.min(0.9F, b.s.time / 100000F), b.body == null ? Vec3.atCenterOf(start) : b.body.position(), group, way(b.s)));
		return out;
	}

	private static String way(Survivor s) {
		StringBuilder b = new StringBuilder();
		for (Milestone m : s.quest.path) b.append(s.done[m.ordinal()] ? '+' : s.skipped[m.ordinal()] ? '-' : ' ');
		return b.toString();
	}

	@Override
	public Vec3 overview() {
		double x = 0, y = 0, z = 0;
		int n = 0;
		for (WildBot b : bots) if (b.rest == 0 && b.body.level() == level) {
			x += b.body.getX();
			y += b.body.getY();
			z += b.body.getZ();
			n++;
		}
		return n == 0 ? Vec3.atCenterOf(start).add(0, 30, 0) : new Vec3(x / n, y / n + 26, z / n - 22);
	}
}
