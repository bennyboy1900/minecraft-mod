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
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

/** Events that leave something behind. Rarely without a catch. */
final class LootEvents {
	private LootEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("loot");
		g.add("airdrop", "barrel", "good", 3, 50, 1, "sky place", s -> s.anyOutside(), Airdrop::new);
		g.add("black_market", "emerald", "good", 3, 60, 0.9, "place", s -> s.grounded(), BlackMarket::new);
		g.add("slot_machine", "gold_block", "mixed", 2, 40, 1, "sneak card", s -> true, SlotMachine::new);
		g.add("presents", "red_wool", "mixed", 3, 45, 1, "place", s -> s.grounded(), Presents::new);
		g.add("midas", "gold_ingot", "good", 3, 40, 1, "drops floor", s -> true, Midas::new);
		g.add("enchant_fairy", "enchanting_table", "good", 3, 16, 0.8, "card", s -> s.holding(), EnchantFairy::new);
		g.add("full_enchant", "enchanted_book", "good", 3, 9, 0.8, "card", s -> true, FullEnchant::new);
		g.add("master_smith", "anvil", "good", 2, 14, 0.8, "card", s -> s.players().stream().anyMatch(MasterSmith::worn), MasterSmith::new);
		g.add("devils_pact", "nether_star", "mixed", 3, 16, 0.8, "sneak card health", s -> s.players().stream().allMatch(p -> p.getHealth() > 8), DevilsPact::new);
		g.add("magnet", "iron_block", "good", 2, 45, 1, "items", s -> true, Magnet::new);
		g.add("food_drop", "cooked_beef", "good", 2, 18, 1, "sky", s -> true, ClassicEvents.FoodDrop::new);
		g.add("xp_rain", "lapis_lazuli", "good", 2, 20, 1, "sky", s -> true, ClassicEvents.XpRain::new);
		g.add("lucky_minute", "lily_of_the_valley", "good", 2, 60, 0.9, "drops", s -> true, ClassicEvents.LuckyMinute::new);
		return g.list;
	}

	/** A supply crate on a parachute. Everyone sees where it will land. */
	private static final class Airdrop extends Run {
		private static final int FLIGHT = 160;
		private ServerLevel level;
		private BlockPos spot;

		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			level = p.level();
			spot = spot(p, 14, 24);
			if (spot != null) spot = new BlockPos(spot.getX(), surface(level, spot.getX(), spot.getZ()), spot.getZ());
			else spot = p.blockPosition().relative(p.getDirection(), 4);
			data.put("spot", at(center(spot)));
			data.putInt("land", match.runningTicks() + FLIGHT);
			sound(p, SoundEvents.PHANTOM_FLAP, 2, 0.5F);
		}

		@Override
		protected void tick() {
			if (time < FLIGHT && every(6)) farParticles(level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, center(spot), 1, 0.1, 0.02);
			if (time == FLIGHT) {
				if (!level.getBlockState(spot).canBeReplaced()) spot = spot.above();
				level.setBlockAndUpdate(spot, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
				if (level.getBlockEntity(spot) instanceof BarrelBlockEntity barrel) {
					int size = 6 + Math.min(4, players().size());
					for (int i = 0; i < size; i++) barrel.setItem(random.nextInt(27), Gifts.roll(i == 0 ? 3 : i < 4 ? 2 : 1, random));
				}
				particles(level, ParticleTypes.CLOUD, center(spot), 40, 0.8, 0.1);
				sound(level, center(spot), named("block.wood.fall"), 3, 0.5F);
				sound(level, center(spot), SoundEvents.BELL_BLOCK, 3, 1);
			}
			// Word gets around.
			if (time == FLIGHT + 60) {
				for (int i = 0; i < 2 + players().size(); i++) {
					BlockPos near = spot(level, spot, 8, 13);
					if (near != null) spawn(EntityTypes.PILLAGER, level, center(near), m -> m.setTarget(players().isEmpty() ? null : choose(players())));
				}
				sound(level, center(spot), SoundEvents.RAID_HORN.value(), 8, 1);
			}
		}
	}

	private static final class BlackMarket extends Run {
		private static final List<String> DEALS = List.of("dirt 32>ender_pearl 1", "rotten_flesh 8>golden_apple 1", "cobblestone 48>iron_pickaxe 1", "stick 24>arrow 24", "diamond 1>ender_pearl 5",
				"oak_log 12>shield 1", "gold_ingot 6>blaze_rod 1", "iron_ingot 5>diamond 1", "bone 6>obsidian 5", "string 5>bow 1", "wheat_seeds 10>experience_bottle 10", "leather 3>saddle 1", "coal 16>iron_ingot 6", "raw_iron 6>gold_ingot 8", "apple 3>golden_carrot 6");

		@Override
		protected void start() {
			for (ServerPlayer p : players()) {
				if (players().indexOf(p) % 3 != 0) continue;
				BlockPos spot = spot(p, 2.5, 5);
				if (spot == null) spot = p.blockPosition();
				WanderingTrader trader = spawn(EntityTypes.WANDERING_TRADER, p.level(), center(spot), t -> {
					t.setPermanentlyInvulnerable(true);
					t.setCustomName(Component.translatable("event.lockout.black_market.name"));
					t.setCustomNameVisible(true);
					t.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
				});
				if (trader == null) continue;
				trader.getOffers().clear();
				List<String> deals = new ArrayList<>(DEALS);
				deals.removeIf(d -> Gifts.scarce(d.split(">")[1]) && random.nextBoolean());
				Collections.shuffle(deals, new Random(random.nextLong()));
				for (String deal : deals.subList(0, 6)) {
					ItemStack cost = Gifts.parse(deal.split(">")[0]);
					trader.getOffers().add(new MerchantOffer(new ItemCost(cost.getItem(), cost.getCount()), Gifts.parse(deal.split(">")[1]), 3, 2, 0));
				}
				trader.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, p.getEyePosition());
				particles(p.level(), ParticleTypes.LARGE_SMOKE, center(spot).add(0, 1, 0), 40, 0.4, 0.03);
				sound(trader, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 0.7F);
			}
		}

		@Override
		protected void stop() {
			each(p -> {
				if (p.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu) p.closeContainer();
			});
		}
	}

	/** Three free pulls for everyone, by sneaking. */
	private static final class SlotMachine extends Run {
		private static final int SPIN = 50;
		private static final List<String> SYMBOLS = List.of("diamond", "gold_ingot", "apple", "tnt", "ender_pearl");
		private final Map<UUID, int[]> spins = new HashMap<>();

		@Override
		protected void join(ServerPlayer player) {
			gauge(player, 3 - number(player), 3);
		}

		@Override
		protected void tick(ServerPlayer player) {
			int[] spin = spins.get(player.getUUID());
			if (spin == null) {
				if (!sneaked(player) || number(player) >= 3 || left() < SPIN + 5) return;
				count(player, 1);
				int first = symbol();
				int second = random.nextInt(100) < 55 ? first : symbol();
				int third = second == first && random.nextInt(100) < 55 ? first : symbol();
				spins.put(player.getUUID(), new int[]{time, first, second, third});
				CompoundTag tag = new CompoundTag();
				tag.putString("a", SYMBOLS.get(first));
				tag.putString("b", SYMBOLS.get(second));
				tag.putString("c", SYMBOLS.get(third));
				tag.putInt("ticks", SPIN);
				show(player, "spin", tag);
				gauge(player, 3 - number(player), 3);
				sound(player, SoundEvents.CROSSBOW_QUICK_CHARGE_1.value(), 1, 0.7F);
				return;
			}
			int since = time - spin[0];
			if (since < SPIN) {
				if (since % 4 == 0) sound(player, SoundEvents.NOTE_BLOCK_HAT.value(), 0.6F, 1 + since / 60F);
				if (since == 20 || since == 34 || since == 48) sound(player, SoundEvents.ANVIL_LAND, 0.25F, 1.8F);
				return;
			}
			spins.remove(player.getUUID());
			Vec3 at = player.getEyePosition().add(player.getLookAngle());
			if (spin[1] == spin[2] && spin[2] == spin[3]) {
				switch (spin[1]) {
					case 0 -> prize(player, "diamond 5");
					case 1 -> prize(player, "gold_ingot 16");
					case 2 -> prize(player, "golden_apple 2");
					case 4 -> prize(player, "ender_pearl 6");
					default -> {
						tnt(player.level(), player.position().add(player.getLookAngle().multiply(1, 0, 1).scale(0.8)).add(0, 0.2, 0), 40);
						say(player, "tnt");
					}
				}
			} else if (spin[1] == spin[2] || spin[2] == spin[3] || spin[1] == spin[3]) {
				Gifts.hand(player, Gifts.roll(1, random));
				sound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 1);
			} else sound(player, SoundEvents.VILLAGER_NO, 0.7F, 1);
		}

		private int symbol() {
			return SYMBOLS.indexOf(Gifts.pick(SYMBOLS, random));
		}

		private void prize(ServerPlayer player, String item) {
			Gifts.hand(player, Gifts.parse(item));
			reward(player, 1);
			particles(player.level(), ParticleTypes.TOTEM_OF_UNDYING, player.position().add(0, 1.4, 0), 80, 0.3, 0.5);
			sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1, 1);
		}
	}

	/** Wrapped boxes all around. Most are nice. */
	private static final class Presents extends Run {
		private final Map<BlockPos, Interaction> boxes = new LinkedHashMap<>();

		@Override
		protected void start() {
			each(p -> {
				for (int i = 0; i < 5; i++) {
					BlockPos spot = spot(p, 4, 14);
					if (spot == null || boxes.containsKey(spot)) continue;
					Interaction hand = spawn(EntityTypes.INTERACTION, p.level(), center(spot), (Interaction e) -> {
						e.setWidth(1.05F);
						e.setHeight(1.15F);
					});
					if (hand != null) boxes.put(spot, hand);
				}
			});
			send();
		}

		private void send() {
			ListTag list = new ListTag();
			boxes.keySet().forEach(b -> list.add(at(center(b))));
			data.put("boxes", list);
			match.markDirty();
		}

		@Override
		protected void interact(ServerPlayer player, Entity entity, ItemStack used) {
			boxes.keySet().stream().filter(b -> boxes.get(b) == entity).findFirst().ifPresent(b -> open(player, b));
		}

		@Override
		protected void tick() {
			// A blow opens it as well.
			for (BlockPos box : List.copyOf(boxes.keySet())) if (boxes.get(box).getLastAttacker() instanceof ServerPlayer p && match.isPlaying(p)) open(p, box);
		}

		private void open(ServerPlayer player, BlockPos box) {
			Interaction hand = boxes.remove(box);
			ServerLevel level = (ServerLevel) hand.level();
			hand.discard();
			Vec3 at = center(box).add(0, 0.5, 0);
			send();
			particles(level, ParticleTypes.FIREWORK, at, 24, 0.2, 0.15);
			sound(level, at, SoundEvents.BUNDLE_REMOVE_ONE, 1.5F, 0.7F);
			switch (random.nextInt(8)) {
				case 0 -> {
					// Jack in the box
					launch(player, player.position().subtract(at).normalize().multiply(1, 0, 1).scale(0.9).add(0, 0.9, 0));
					softLanding(player, 80);
					particles(level, ParticleTypes.EXPLOSION, at, 1, 0, 0);
					sound(level, at, SoundEvents.WITCH_CELEBRATE, 1.5F, 1.4F);
				}
				case 1 -> {
					for (int i = 0; i < 3; i++) spawn(EntityTypes.BEE, level, at, b -> b.setTarget(player));
				}
				case 2 -> {
					spawn(EntityTypes.CREEPER, level, at, c -> {
						c.setTarget(player);
					});
					sound(level, at, SoundEvents.CREEPER_PRIMED, 1, 1);
				}
				case 3 -> drop(level, at, Gifts.roll(3, random));
				default -> {
					drop(level, at, Gifts.roll(2, random));
					drop(level, at, Gifts.roll(1, random));
				}
			}
			if (boxes.isEmpty()) length = Math.min(length, time + 60);
		}
	}

	/** Everything touched turns to gold, food included. */
	static final class Midas extends Run {
		/** Each with how fast it falls. */
		private final Map<Mob, Double> statues = new HashMap<>();

		@Override
		protected void tick(ServerPlayer player) {
			for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(0.3, 0, 0.3))) gild(player, mob);
			if (!player.onGround() || !every(2)) return;
			BlockPos below = under(player);
			ServerLevel level = player.level();
			for (BlockPos pos : List.of(below, below.relative(Direction.from2DDataValue(random.nextInt(4))))) {
				if (level.getBlockState(pos).isCollisionShapeFullBlock(level, pos)) match.temp.paint(level, pos, (random.nextInt(5) == 0 ? Blocks.RAW_GOLD_BLOCK : Blocks.GOLD_BLOCK).defaultBlockState(), 120 + random.nextInt(60));
			}
			if (every(4)) particles(level, ParticleTypes.WAX_ON, player.position().add(0, 0.2, 0), 2, 0.4, 0.05);
			if (every(12)) sound(player, named("block.amethyst_block.step"), 0.6F, 1.4F);
		}

		@Override
		protected List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, List<ItemStack> drops) {
			if (state.hasBlockEntity() || drops.isEmpty()) return drops;
			particles(player.level(), ParticleTypes.WAX_ON, Vec3.atCenterOf(pos), 14, 0.4, 0.2);
			sound(player, SoundEvents.NOTE_BLOCK_BELL.value(), 0.7F, 1.6F);
			return new ArrayList<>(List.of(new ItemStack(Items.GOLD_NUGGET, 2 + random.nextInt(4))));
		}

		/** Whoever is hit or only brushed against stands there as a statue until it is over, or until somebody breaks it. */
		private void gild(ServerPlayer player, Entity target) {
			if (!(target instanceof Mob mob) || !mob.isAlive() || mob.isNoAi() || mob.isVehicle() || mob.isPassenger() || statues.containsKey(mob) || mob instanceof net.minecraft.world.entity.boss.wither.WitherBoss
					|| mob instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon || mob instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwnerReference() != null) return;
			statues.put(mob, 0.0);
			mob.addTag(MogBattle.HELD);
			mob.setTarget(null);
			mob.getNavigation().stop();
			mob.setNoAi(true);
			mob.setSilent(true);
			mob.clearFire();
			if (mob instanceof net.minecraft.world.entity.monster.Creeper creeper) creeper.setSwellDir(-1);
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", mob.getId());
			tag.putBoolean("on", true);
			showAll("gild", tag);
			sound(mob, SoundEvents.ARMOR_EQUIP_GOLD, 1.2F, 0.7F);
			sound(mob, named("block.metal.place"), 1, 0.8F);
			sound(mob, named("block.amethyst_block.chime"), 1.2F, 0.7F);
			particles(player.level(), ParticleTypes.WAX_ON, mob.getBoundingBox().getCenter(), 24, 0.25 + mob.getBbWidth() * 0.3, 0.2);
		}

		private void wake(Mob mob) {
			mob.setSilent(false);
			mob.setNoAi(false);
			mob.removeTag(MogBattle.HELD);
		}

		@Override
		protected void struck(ServerPlayer player, Entity target) {
			gild(player, target);
		}

		@Override
		protected void tick() {
			statues.keySet().removeIf(m -> m.isRemoved() || m.isDeadOrDying());
			for (Map.Entry<Mob, Double> e : statues.entrySet()) {
				Mob mob = e.getKey();
				ServerLevel level = (ServerLevel) mob.level();
				if (every(12) && random.nextInt(2) == 0) particles(level, ParticleTypes.WAX_ON, mob.getBoundingBox().getCenter(), 2, 0.2 + mob.getBbWidth() * 0.3, 0.02);
				// Gold does not burn, and it does not fly.
				mob.clearFire();
				double fall = e.getValue(), before = mob.getY();
				fall = Math.min(2.5, fall + 0.08);
				mob.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, -fall, 0));
				if (before - mob.getY() < fall - 1e-4) {
					if (fall > 0.4) {
						sound(mob, SoundEvents.ANVIL_LAND, Math.min(1, (float) fall), 1.2F);
						particles(level, dust(level.getBlockState(under(mob))), mob.position(), 30, 0.4, 0.1);
					}
					fall = 0;
				}
				e.setValue(fall);
			}
		}

		@Override
		protected void stop() {
			for (Mob mob : statues.keySet()) if (!mob.isRemoved()) {
				wake(mob);
				CompoundTag tag = new CompoundTag();
				tag.putInt("entity", mob.getId());
				tag.putBoolean("on", false);
				showAll("gild", tag);
				if (mob.level() instanceof ServerLevel level) particles(level, ParticleTypes.WAX_OFF, mob.getBoundingBox().getCenter(), 14, 0.4, 0.1);
			}
			statues.clear();
		}

		/** The stronger it was, the more gold it is worth: a chicken two nuggets, a zombie nearly two ingots, an iron golem a whole pile. */
		static int worth(double health, double attack) {
			return Math.max(2, (int) Math.round(Math.min(health, 300) * 0.6 + attack * 1.5));
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (victim instanceof ServerPlayer) return;
			boolean arms = victim.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE);
			int gold = worth(victim.getMaxHealth(), arms ? victim.getAttributeValue(Attributes.ATTACK_DAMAGE) : 0);
			Vec3 at = victim.position().add(0, victim.getBbHeight() * 0.5, 0);
			for (int ingots = gold / 9; ingots > 0; ingots -= 3) drop(player.level(), at, new ItemStack(Items.GOLD_INGOT, Math.min(3, ingots)));
			if (gold % 9 > 0) drop(player.level(), at, new ItemStack(Items.GOLD_NUGGET, gold % 9));
			particles(player.level(), ParticleTypes.WAX_ON, at, 40, 0.4, 0.5);
			particles(player.level(), dust(Blocks.GOLD_BLOCK.defaultBlockState()), at, 50, 0.3, 0.2);
			sound(victim, named("block.metal.break"), 1.3F, 0.8F);
			sound(player, SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, 1.2F);
		}

		/** The old story had a catch, too. */
		@Override
		protected boolean allowUse(ServerPlayer player, ItemStack stack) {
			if (!stack.has(net.minecraft.core.component.DataComponents.FOOD) || stack.is(Items.GOLDEN_CARROT) || stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) return true;
			stack.shrink(1);
			Gifts.hand(player, new ItemStack(Items.GOLD_NUGGET, 5));
			sound(player, SoundEvents.ARMOR_EQUIP_GOLD.value(), 1, 1);
			say(player, "food");
			return false;
		}
	}

	private static final class EnchantFairy extends Run {
		private final Map<UUID, Mob> fairies = new HashMap<>();

		@Override
		protected void join(ServerPlayer player) {
			if (fairies.containsKey(player.getUUID())) return;
			fairies.put(player.getUUID(), spawn(EntityTypes.ALLAY, player.level(), player.position().add(0, 2, 0), a -> {
				a.setNoAi(true);
				a.setPermanentlyInvulnerable(true);
				a.setGlowingTag(true);
			}));
			sound(player, SoundEvents.ALLAY_AMBIENT_WITH_ITEM, 1, 1.2F);
		}

		@Override
		protected void tick(ServerPlayer player) {
			Mob fairy = fairies.get(player.getUUID());
			if (fairy == null || fairy.level() != player.level()) return;
			double a = time * 0.16;
			double r = time < 200 ? 1.8 - time * 0.004 : 1 + (time - 200) * 0.05;
			fairy.snapTo(player.getX() + Math.sin(a) * r, player.getY() + 1.1 + Math.sin(time * 0.1) * 0.5 + Math.max(0, time - 200) * 0.06, player.getZ() + Math.cos(a) * r, (float) -Math.toDegrees(a) - 90, 0);
			particles(player.level(), ParticleTypes.ENCHANT, fairy.position().add(0, 0.3, 0), 4, 0.15, 0.3);
			if (every(3)) particles(player.level(), ParticleTypes.END_ROD, fairy.position(), 1, 0.05, 0.01);
			if (time != 200) return;
			ItemStack held = player.getMainHandItem();
			boolean book = held.is(Items.BOOK);
			if (held.isEmpty() || !held.isEnchantable() && !book) {
				say(player, "nothing");
				Gifts.give(player, 1, random);
				return;
			}
			ItemStack one = held.split(1);
			var pool = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.IN_ENCHANTING_TABLE);
			ItemStack done = EnchantmentHelper.enchantItem(random, one, 18 + random.nextInt(14), player.registryAccess(), pool);
			Gifts.hand(player, done);
			if (held.isEmpty() && player.getMainHandItem().isEmpty()) player.getInventory().setItem(player.getInventory().getSelectedSlot(), ItemStack.EMPTY);
			sound(player, SoundEvents.ENCHANTMENT_TABLE_USE, 1, 1.2F);
			particles(player.level(), ParticleTypes.TOTEM_OF_UNDYING, player.position().add(0, 1.2, 0), 50, 0.4, 0.3);
		}
	}

	private static final class MasterSmith extends Run {
		static boolean worn(ServerPlayer p) {
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).getDamageValue() > 10) return true;
			return false;
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (time % 24 != 12) return;
			boolean work = false;
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				ItemStack stack = player.getInventory().getItem(i);
				if (stack.getDamageValue() == 0) continue;
				stack.setDamageValue(Math.max(0, stack.getDamageValue() - stack.getMaxDamage() / 9 - 1));
				work = true;
			}
			sound(player, SoundEvents.ANVIL_USE, 0.6F, 0.9F + time / 600F);
			if (work) particles(player.level(), ParticleTypes.LAVA, player.position().add(player.getLookAngle().multiply(1, 0, 1)).add(0, 1, 0), 8, 0.2, 0.1);
			show(player, "strike", new CompoundTag());
		}

		@Override
		protected void stop() {
			each(p -> sound(p, SoundEvents.SMITHING_TABLE_USE, 1, 1));
		}
	}

	/** Hold sneak to sign. The price is due at once. */
	private static final class DevilsPact extends Run {
		@Override
		protected void join(ServerPlayer player) {
			sound(player, SoundEvents.WITHER_AMBIENT, 0.6F, 0.5F);
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (hasWon(player)) return;
			number(player, player.isShiftKeyDown() ? number(player) + 1 : 0);
			// The circle climbs up around whoever signs, faster and faster, and closes above the head.
			double done = Math.min(1, number(player) / 40.0), high = 0.1 + 2.3 * done, wide = 1.7 - 0.8 * done * done;
			if (every(done > 0 ? 2 : 4)) for (int i = 0; i < (done > 0 ? 12 : 6); i++) {
				double a = i * Math.PI * 2 / (done > 0 ? 12 : 6) + time * (0.04 + 0.1 * done);
				particles(player.level(), i % 2 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, player.position().add(Math.sin(a) * wide, high, Math.cos(a) * wide), 1, 0, 0);
				// Flames lick up behind it.
				if (done > 0 && i % 3 == time / 2 % 3) {
					double t = random.nextDouble(), w = 1.7 - 0.8 * done * done * t;
					particles(player.level(), i % 2 == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.SOUL_FIRE_FLAME, player.position().add(Math.sin(a) * w, 0.1 + (high - 0.1) * t, Math.cos(a) * w), 1, 0.03, 0.005);
				}
			}
			if (number(player) % 8 == 1) sound(player, SoundEvents.FIRECHARGE_USE, 0.35F, (float) (0.6 + done));
			gauge(player, number(player), 40);
			if (number(player) < 40) return;
			player.level().sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1, player.getZ(), 60, 0.4, 0.8, 0.4, 0.1);
			sound(player, SoundEvents.WITHER_SPAWN, 0.5F, 1.4F);
			hurtBy(player, player.damageSources().wither(), player.getHealth() - 2);
			player.getFoodData().setFoodLevel(Math.min(6, player.getFoodData().getFoodLevel()));
			player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20 * 40, 0));
			Gifts.hand(player, Gifts.roll(3, random));
			win(player, 3);
		}
	}

	/** Items and experience fly in from everywhere, and so does whatever wears iron. */
	private static final class Magnet extends Run {
		@Override
		protected void tick(ServerPlayer player) {
			ServerLevel level = player.level();
			Vec3 to = player.position().add(0, 0.8, 0);
			for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(18), e -> e instanceof ItemEntity || e instanceof ExperienceOrb)) {
				Vec3 way = to.subtract(e.position());
				if (way.length() < 1) continue;
				e.setDeltaMovement(way.normalize().scale(0.55).add(0, 0.03, 0));
				e.needsSync = true;
				if (every(3)) particles(level, ParticleTypes.ELECTRIC_SPARK, e.position().add(0, 0.2, 0), 1, 0.05, 0);
			}
			if (every(4)) for (Mob mob : mobs(level, player.position(), 12)) {
				if (mob.getArmorValue() > 2 && mob.distanceTo(player) > 2.5) push(mob, to.subtract(mob.position()).normalize().scale(0.25));
			}
			// Ores close to the surface of a wall come loose.
			if (every(50)) for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(player.blockPosition(), 5, 4, 5)) {
				BlockState state = level.getBlockState(pos);
				if (!state.is(BlockItemTags.IRON_ORES.block())) continue;
				boolean open = false;
				for (Direction d : Direction.values()) open |= level.getBlockState(pos.relative(d)).isAir();
				if (!open) continue;
				level.destroyBlock(pos.immutable(), false, player);
				drop(level, Vec3.atCenterOf(pos), new ItemStack(Items.RAW_IRON, 2));
				break;
			}
		}
	}
}
