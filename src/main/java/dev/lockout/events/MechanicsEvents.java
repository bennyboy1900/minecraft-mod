package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.stats.*;
import net.minecraft.tags.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.*;

import java.util.*;
/** Events that bend the rules of tools, blocks and hands. */
final class MechanicsEvents {
	private MechanicsEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("mechanics");
		g.add("hotbar_shuffle", "chest", "bad", 3, 32, 0.9, "hotbar", s -> true, HotbarShuffle::new);
		g.add("silk_hands", "feather", "good", 2, 50, 1, "drops", s -> true, SilkHands::new);
		g.add("jackpot_drops", "diamond", "good", 2, 40, 1, "drops", s -> true, JackpotDrops::new);
		g.add("wrong_drops", "ender_chest", "mixed", 2, 45, 1, "drops", s -> true, WrongDrops::new);
		g.add("butter_fingers", "golden_pickaxe", "good", 2, 35, 1, "mining", s -> true, InstantMining::new);
		g.add("chain_reaction", "chain_command_block", "good", 2, 45, 1, "drops mining", s -> true, ChainMining::new);
		g.add("falling_world", "sand", "mixed", 4, 40, 0.8, "blocks", s -> !s.end(), FallingWorld::new);
		g.add("rainbow_bridge", "pink_dye", "good", 2, 45, 1, "blocks", s -> true, RainbowBridge::new);
		g.add("hot_hand", "magma_cream", "bad", 4, 40, 1, "hotbar", s -> s.holding(), HotHand::new);
		g.add("trapped_blocks", "tripwire_hook", "mixed", 3, 45, 1, "drops", s -> true, TrappedBlocks::new);
		g.add("force_fists", "breeze_rod", "good", 2, 40, 1, "swing", s -> true, ForceFists::new);
		g.add("blink", "ender_pearl", "good", 2, 45, 1, "sneak", s -> true, Blink::new);
		g.add("portal_gun", "end_portal_frame", "good", 3, 60, 1.2, "hotbar place", s -> !s.end(), PortalGun::new);
		g.add("multi_jump", "rabbit_hide", "good", 2, 45, 1, "gravity", s -> true, AirJump::new);
		g.add("random_enchants", "enchanted_book", "good", 3, 3, 0.9, "card", ToolEvents::equipped, ToolEvents.Enchant::new);
		g.add("inventory_upgrade", "smithing_table", "good", 3, 3, 0.6, "card", s -> ToolEvents.anybody(s, i -> ToolEvents.better(i) != null), ToolEvents.Upgrade::new);
		g.add("random_durability", "grindstone", "mixed", 3, 3, 0.7, "card", s -> ToolEvents.anybody(s, ToolEvents::tool), ToolEvents.Durability::new);
		g.add("time_stop", "sculk_shrieker", "good", 3, 25, 1, "time", s -> true, TimeEvents.Stop::new);
		g.add("time_rewind", "clock", "mixed", 3, 15, 0.9, "time push input card", s -> s.settings().get("mode").equals("events"), TimeEvents.Rewind::new);
		return g.list;
	}

	private static final class HotbarShuffle extends Run {
		@Override
		protected void tick(ServerPlayer player) {
			int phase = time % 80;
			if (phase >= 50 && phase < 80 && phase % 10 == 0) sound(player, SoundEvents.NOTE_BLOCK_HAT.value(), 1, 1);
			if (phase != 79) return;
			Inventory inv = player.getInventory();
			List<ItemStack> bar = new ArrayList<>();
			for (int i = 0; i < 9; i++) bar.add(inv.getItem(i));
			for (int i = 8; i > 0; i--) Collections.swap(bar, i, random.nextInt(i + 1));
			for (int i = 0; i < 9; i++) inv.setItem(i, bar.get(i));
			sound(player, SoundEvents.BUNDLE_DROP_CONTENTS, 1, 1.2F);
			show(player, "shuffle", new CompoundTag());
		}
	}

	/** Every block comes along as itself. */
	private static final class SilkHands extends Run {
		@Override
		protected List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, List<ItemStack> drops) {
			Item item = state.getBlock().asItem();
			if (item == Items.AIR || state.getDestroySpeed(player.level(), pos) < 0 || state.hasBlockEntity()) return drops;
			particles(player.level(), ParticleTypes.CHERRY_LEAVES, Vec3.atCenterOf(pos), 8, 0.4, 0.02);
			return List.of(new ItemStack(item));
		}

		@Override
		protected void join(ServerPlayer player) {
			multiply(player, Attributes.BLOCK_BREAK_SPEED, 2);
		}
	}

	/** The multiplier grows with every block mined in a hurry. */
	private static final class JackpotDrops extends Run {
		private final Map<UUID, Integer> last = new HashMap<>();

		@Override
		protected List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, List<ItemStack> drops) {
			int streak = time - last.getOrDefault(player.getUUID(), -100) < 50 ? Math.min(12, count(player, 1)) : 1;
			number(player, streak);
			last.put(player.getUUID(), time);
			int factor = 2 + streak / 4;
			gauge(player, streak, 12);
			say(player, "factor", factor);
			sound(player, SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, 0.6F + streak * 0.1F);
			particles(player.level(), ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(pos), factor * 3, 0.4, 0);
			// Containers and their contents are never multiplied.
			if (state.hasBlockEntity()) return drops;
			List<ItemStack> more = new ArrayList<>(drops);
			for (int i = 1; i < factor; i++) drops.forEach(d -> more.add(d.copy()));
			return more;
		}
	}

	private static final class WrongDrops extends Run {
		private static final List<String> POOL = List.of("iron_ingot 2", "gold_ingot 1", "emerald 1", "bread 2", "cookie 5", "arrow 6", "slime_ball 2", "string 3", "gunpowder 2",
				"ender_pearl 1", "bone 3", "leather 2", "pumpkin_pie 1", "lapis_lazuli 4", "redstone 5", "coal 4", "copper_ingot 4", "tropical_fish 1", "pufferfish 1", "name_tag 1",
				"sponge 1", "obsidian 1", "oak_planks 8", "cake 1", "tnt 1", "honey_bottle 1", "glow_berries 4", "firework_rocket 3", "poisonous_potato 1", "dead_bush 1", "diamond 1", "blaze_powder 1");

		@Override
		protected List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, List<ItemStack> drops) {
			if (state.hasBlockEntity() || drops.isEmpty()) return drops;
			particles(player.level(), ParticleTypes.WITCH, Vec3.atCenterOf(pos), 10, 0.3, 0.05);
			sound(player, SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.4F, 1.6F);
			return new ArrayList<>(List.of(Gifts.parse(choose(POOL))));
		}
	}

	private static final class InstantMining extends Run {
		@Override
		protected void join(ServerPlayer player) {
			multiply(player, Attributes.BLOCK_BREAK_SPEED, 60);
			player.addEffect(new MobEffectInstance(MobEffects.HASTE, length, 3, false, false));
		}

		@Override
		protected void broken(ServerPlayer player, BlockPos pos, BlockState state) {
			particles(player.level(), ParticleTypes.WAX_ON, Vec3.atCenterOf(pos), 8, 0.4, 0.1);
		}

		@Override
		protected void stop() {
			each(p -> p.removeEffect(MobEffects.HASTE));
		}
	}

	/** Breaking one block takes all connected blocks of its kind along, one ring after the other. */
	private static final class ChainMining extends Run {
		private record Link(ServerPlayer player, BlockPos pos, Block block, int at, int depth) {
		}

		private final List<Link> queue = new ArrayList<>();
		private final Set<BlockPos> seen = new HashSet<>();
		private int broken;

		@Override
		protected void broken(ServerPlayer player, BlockPos pos, BlockState state) {
			if (working || state.hasBlockEntity()) return;
			broken = 0;
			seen.clear();
			spread(player, pos, state.getBlock(), 0);
		}

		private boolean working;

		private void spread(ServerPlayer player, BlockPos pos, Block block, int depth) {
			if (depth > 9) return;
			for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
				if (!player.level().getBlockState(next).is(block) || !seen.add(next.immutable())) continue;
				queue.add(new Link(player, next.immutable(), block, time + 2, depth + 1));
			}
		}

		@Override
		protected void tick() {
			List<Link> due = queue.stream().filter(l -> l.at <= time).toList();
			queue.removeAll(due);
			working = true;
			for (Link link : due) {
				ServerLevel level = link.player.level();
				if (broken > 48 || !level.getBlockState(link.pos).is(link.block)) continue;
				broken++;
				level.destroyBlock(link.pos, true, link.player);
				particles(level, ParticleTypes.ELECTRIC_SPARK, Vec3.atCenterOf(link.pos), 4, 0.3, 0.1);
				spread(link.player, link.pos, link.block, link.depth);
			}
			working = false;
		}
	}

	/** Nothing holds by itself any more: whatever stands above or beside a broken block comes down. */
	private static final class FallingWorld extends Run {
		private record Loose(ServerLevel level, BlockPos pos, int at) {
		}

		private final List<Loose> loose = new ArrayList<>();

		@Override
		protected void broken(ServerPlayer player, BlockPos pos, BlockState state) {
			for (int y = 1; y <= 5; y++) {
				for (int side = 0; side < 5; side++) {
					BlockPos at = side == 4 ? pos.above(y) : pos.above(y - 1).relative(Direction.from2DDataValue(side));
					if (side == 4 || random.nextInt(3) == 0) loose.add(new Loose(player.level(), at, time + y * 2 + random.nextInt(3)));
				}
			}
		}

		@Override
		protected void tick() {
			for (Loose l : List.copyOf(loose)) {
				if (l.at > time) continue;
				loose.remove(l);
				BlockState state = l.level.getBlockState(l.pos);
				if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty() || state.getDestroySpeed(l.level, l.pos) < 0 || !free(l.level, l.pos.below()) || match.temp.contains(l.level, l.pos)) continue;
				FallingBlockEntity block = FallingBlockEntity.fall(l.level, l.pos, state);
				block.setHurtsEntities(0.6F, 4);
				sound(l.level, center(l.pos), named("block.gravel.fall"), 0.8F, 0.7F);
			}
		}
	}

	/** Colours appear under the feet wherever there is nothing. Sneaking lets you through. */
	private static final class RainbowBridge extends Run {
		private static final List<String> COLORS = List.of("red", "orange", "yellow", "lime", "light_blue", "blue", "purple", "magenta");

		@Override
		protected void tick(ServerPlayer player) {
			if (player.isShiftKeyDown() || player.isInWater() || player.getKnownMovement().y > 0.1 || player.isPassenger()) return;
			ServerLevel level = player.level();
			Vec3 move = player.getKnownMovement();
			for (int ahead = 0; ahead <= 3; ahead++) {
				Vec3 at = player.position().add(move.x * ahead * 2, 0, move.z * ahead * 2);
				BlockPos below = BlockPos.containing(at.x, player.getY() - 0.6, at.z);
				for (BlockPos pos : List.of(below, below.relative(player.getDirection().getClockWise()), below.relative(player.getDirection().getCounterClockWise()))) {
					BlockState now = level.getBlockState(pos);
					if (!now.isAir() && level.getFluidState(pos).isEmpty()) continue;
					int hue = Math.floorMod(pos.getX() + pos.getZ(), COLORS.size());
					place(level, pos, state(COLORS.get(hue) + "_stained_glass"), 70);
					if (ahead == 0) particles(level, ParticleTypes.END_ROD, Vec3.atCenterOf(pos), 1, 0.3, 0.01);
				}
			}
			player.fallDistance = 0;
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 120));
		}
	}

	/** Whatever is held heats up. Changing the slot cools it down. */
	private static final class HotHand extends Run {
		private final Map<UUID, Integer> slots = new HashMap<>();

		@Override
		protected void tick(ServerPlayer player) {
			int slot = player.getInventory().getSelectedSlot();
			Integer before = slots.put(player.getUUID(), slot);
			if (before != null && before != slot || player.getMainHandItem().isEmpty()) number(player, before != null && before != slot ? 0 : Math.max(0, number(player) - 3));
			else count(player, 1);
			int heat = Math.min(100, number(player) * 100 / 90);
			if (every(4)) gauge(player, heat, 100);
			if (heat > 60 && every(5)) {
				particles(player.level(), ParticleTypes.SMOKE, player.getEyePosition().add(player.getLookAngle().scale(0.6)).add(0, -0.4, 0), 3, 0.1, 0.01);
				sound(player, SoundEvents.FIRE_EXTINGUISH, 0.15F, 2);
			}
			if (heat < 100) return;
			number(player, 0);
			ItemStack stack = player.getMainHandItem();
			particles(player.level(), ParticleTypes.LAVA, player.position().add(0, 1, 0), 12, 0.3, 0.1);
			sound(player, SoundEvents.LAVA_EXTINGUISH, 1, 1);
			hurtBy(player, player.damageSources().onFire(), 3 * power);
			player.getInventory().setItem(slot, ItemStack.EMPTY);
			player.drop(stack, true, net.minecraft.util.Prediction.SERVER_ONLY);
		}
	}

	/** Behind every block waits a surprise. */
	private static final class TrappedBlocks extends Run {
		@Override
		protected void broken(ServerPlayer player, BlockPos pos, BlockState state) {
			ServerLevel level = player.level();
			Vec3 at = Vec3.atCenterOf(pos);
			switch (random.nextInt(14)) {
				case 0 -> {
					drop(level, at, Gifts.roll(2, random));
					particles(level, ParticleTypes.HAPPY_VILLAGER, at, 12, 0.4, 0);
				}
				case 1, 2 -> {
					drop(level, at, Gifts.roll(1, random));
					ExperienceOrb.award(level, at, 6);
				}
				case 3 -> {
					for (int i = 0; i < 3; i++) spawn(EntityTypes.SILVERFISH, level, at, m -> m.setTarget(player));
				}
				case 4 -> {
					launch(player, player.position().subtract(at).normalize().scale(0.8).add(0, 0.7, 0));
					particles(level, ParticleTypes.EXPLOSION, at, 2, 0.2, 0);
					sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 0.7F, 1.4F);
					softLanding(player, 80);
				}
				case 5 -> spawn(EntityTypes.BAT, level, at, b -> {
				});
				case 6 -> player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 30, 2));
				case 7 -> {
					for (int i = 0; i < 8; i++) release(EntityTypes.EXPERIENCE_BOTTLE, level, at.add(0, 0.4, 0), b -> b.setDeltaMovement(random.nextGaussian() * 0.2, 0.5, random.nextGaussian() * 0.2));
				}
				case 8 -> release(EntityTypes.CHICKEN, level, at, c -> c.setDeltaMovement(0, 0.5, 0));
				default -> particles(level, ParticleTypes.SMOKE, at, 3, 0.2, 0.01);
			}
		}
	}

	/** Every punch sends out a wave of air. */
	private static final class ForceFists extends Run {
		@Override
		protected void tick(ServerPlayer player) {
			if (!swung(player)) return;
			ServerLevel level = player.level();
			Vec3 look = player.getLookAngle();
			Vec3 eye = player.getEyePosition();
			for (int i = 1; i <= 7; i++) {
				if (!free(level, BlockPos.containing(eye.add(look.scale(i))))) break;
				particles(level, i % 2 == 1 ? ParticleTypes.SMALL_GUST : ParticleTypes.CLOUD, eye.add(look.scale(i)), 1 + i, 0.06 * i, 0.02);
			}
			sound(player, SoundEvents.BREEZE_SHOOT, 0.8F, 1.2F);
			for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(9))) {
				Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
				if (to.length() > 9 || to.normalize().dot(look) < 0.72) continue;
				push(e, look.scale(2.1 - to.length() * 0.12).add(0, 0.45, 0));
				if (e instanceof net.minecraft.world.entity.monster.Enemy && e instanceof LivingEntity living) living.hurtServer(level, level.damageSources().playerAttack(player), 3);
			}
		}
	}

	/** Sneak to appear where you look. */
	private static final class Blink extends Run {
		@Override
		protected void tick(ServerPlayer player) {
			if (number(player) > 0) {
				count(player, -1);
				if (every(2)) gauge(player, 14 - number(player), 14);
			}
			if (!sneaked(player) || number(player) > 0) return;
			ServerLevel level = player.level();
			Vec3 eye = player.getEyePosition();
			Vec3 look = player.getLookAngle();
			Vec3 target = null;
			for (double d = 14; d > 1.5; d -= 0.5) {
				Vec3 at = eye.add(look.scale(d)).add(0, -player.getEyeHeight(), 0);
				boolean clear = true;
				for (double k = 1; k <= d && clear; k += 0.5) clear = free(level, BlockPos.containing(eye.add(look.scale(k))));
				if (!clear) continue;
				for (double up = 0; up <= 1.2 && target == null; up += 0.4) {
					if (level.noCollision(player, player.getDimensions(Pose.STANDING).makeBoundingBox(at.add(0, up, 0)))) target = at.add(0, up, 0);
				}
				if (target != null) break;
			}
			if (target == null) return;
			number(player, 14);
			for (double d = 0; d < 1; d += 0.05) particles(level, ParticleTypes.REVERSE_PORTAL, player.position().lerp(target, d).add(0, 1, 0), 3, 0.15, 0.02);
			sound(player, SoundEvents.PLAYER_TELEPORT, 0.8F, 1.3F);
			player.teleportTo(target.x, target.y, target.z);
			player.fallDistance = 0;
			softLanding(player, 80);
			sound(player, SoundEvents.PLAYER_TELEPORT, 0.8F, 1.6F);
			show(player, "blink", new CompoundTag());
		}
	}

	/** The jumping itself happens on the client, here nobody gets hurt by it. */
	private static final class AirJump extends Run {
		@Override
		protected void action(ServerPlayer player, String what, int value) {
			if (!what.equals("air")) return;
			player.fallDistance = 0;
			particles(player.level(), ParticleTypes.CLOUD, player.position(), 10, 0.25, 0.02);
			sound(player, SoundEvents.BREEZE_JUMP, 0.5F, 1.4F);
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_FALL) ? 0 : amount;
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) softLanding(p, 200);
		}
	}
}
