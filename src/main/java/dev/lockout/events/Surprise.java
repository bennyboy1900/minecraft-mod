package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/** Behind every block waits a surprise. Most are small. A few make the run, a few end it. */
final class Surprise extends Run {
	private static final List<String> TREASURE = List.of("diamond_block 1", "netherite_ingot 2", "enchanted_golden_apple 2", "totem_of_undying 2", "elytra 1", "mace 1", "ender_eye 8", "beacon 1", "netherite_upgrade_smithing_template 1");
	private static final List<String> GEAR = List.of("diamond_sword 1", "diamond_pickaxe 1", "diamond_axe 1", "diamond_helmet 1", "diamond_chestplate 1", "diamond_leggings 1", "diamond_boots 1", "trident 1", "crossbow 1");
	private static final List<String> PILE = List.of("oak_log 24", "cobblestone 48", "bread 10", "torch 32", "arrow 32", "white_wool 12", "coal 20", "string 12", "glass 16", "pumpkin_pie 8");
	/** Not to be had in survival for good reasons. */
	private static final Set<String> FORBIDDEN = Set.of("bedrock", "barrier", "light", "debug_stick", "knowledge_book", "command_block_minecart", "structure_void", "end_portal_frame", "air");
	private static List<Item> everything;

	@Override
	protected void broken(ServerPlayer player, BlockPos pos, BlockState state) {
		ServerLevel level = player.level();
		Vec3 at = Vec3.atCenterOf(pos);
		int luck = random.nextInt(100);
		if (luck < 26) particles(level, ParticleTypes.SMOKE, at, 3, 0.2, 0.01);
		else if (luck < 52) mixed(player, level, at);
		else if (luck < 69) good(level, at);
		else if (luck < 73) great(player, level, at);
		else if (luck < 93) bad(player, level, at);
		else terrible(player, level, at);
	}

	private void mixed(ServerPlayer player, ServerLevel level, Vec3 at) {
		switch (random.nextInt(8)) {
			case 0 -> fountain(level, at, 8);
			case 1, 2 -> drop(level, at, Gifts.parse(choose(PILE)));
			case 3 -> {
				ItemStack any = new ItemStack(Gifts.pick(everything(match.server), random));
				drop(level, at, any);
				particles(level, ParticleTypes.PORTAL, at, 40, 0.3, 0.5);
				sound(level, at, SoundEvents.ILLUSIONER_CAST_SPELL, 0.7F, 1.4F);
				say(player, "any", any.getHoverName());
			}
			case 4 -> release(EntityTypes.CHICKEN, level, at, c -> c.setDeltaMovement(0, 0.5, 0));
			case 5 -> {
				for (int i = 0; i < 5; i++) spawn(EntityTypes.BAT, level, at, b -> {
				});
			}
			case 6 -> {
				launch(player, player.position().subtract(at).normalize().scale(0.8).add(0, 0.9, 0));
				particles(level, ParticleTypes.EXPLOSION, at, 2, 0.2, 0);
				sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 0.7F, 1.4F);
				softLanding(player, 100);
			}
			default -> {
				player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 300, 3));
				player.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 2));
				softLanding(player, 320);
				sound(level, at, SoundEvents.GOAT_HORN_SOUND_VARIANTS.getFirst(), 0.4F, 1.5F);
			}
		}
	}

	private void good(ServerLevel level, Vec3 at) {
		switch (random.nextInt(4)) {
			case 0 -> drop(level, at, Gifts.roll(2, random));
			case 1 -> {
				for (int i = 0; i < 3; i++) toss(level, at, Gifts.roll(1, random));
			}
			case 2 -> {
				ExperienceOrb.award(level, at, 60);
				drop(level, at, new ItemStack(Items.LAPIS_LAZULI, 6));
			}
			default -> {
				for (ServerPlayer p : players()) if (p.level() == level && p.position().distanceTo(at) < 12) {
					p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
					p.addEffect(new MobEffectInstance(MobEffects.HASTE, 500, 2));
				}
			}
		}
		particles(level, ParticleTypes.HAPPY_VILLAGER, at, 14, 0.4, 0);
		sound(level, at, SoundEvents.PLAYER_LEVELUP, 0.5F, 1.5F);
	}

	/** Once or twice per event, if at all. */
	private void great(ServerPlayer player, ServerLevel level, Vec3 at) {
		switch (random.nextInt(4)) {
			case 0 -> drop(level, at, Gifts.parse(Gifts.pick(TREASURE, random)));
			case 1 -> {
				ItemStack gear = Gifts.parse(choose(GEAR));
				var registry = match.server.registryAccess();
				var enchantments = registry.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE).stream();
				drop(level, at, net.minecraft.world.item.enchantment.EnchantmentHelper.enchantItem(random, gear, 30, enchantments));
			}
			case 2 -> {
				for (int i = 0; i < 12; i++) toss(level, at, new ItemStack(choose(List.of(Items.DIAMOND, Items.EMERALD, Items.GOLD_INGOT, Items.IRON_INGOT)), 1 + random.nextInt(2)));
			}
			default -> {
				fountain(level, at, 24);
				for (int i = 0; i < 3; i++) toss(level, at, Gifts.roll(3, random));
			}
		}
		farParticles(level, ParticleTypes.TOTEM_OF_UNDYING, at, 90, 0.5, 0.6);
		farParticles(level, ParticleTypes.END_ROD, at.add(0, 3, 0), 60, 0.1, 0.05);
		sound(level, at, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
		say(player, "jackpot");
	}

	private void bad(ServerPlayer player, ServerLevel level, Vec3 at) {
		switch (random.nextInt(6)) {
			case 0 -> {
				for (int i = 0; i < 5; i++) spawn(EntityTypes.SILVERFISH, level, at, m -> m.setTarget(player));
			}
			case 1 -> {
				player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 60, 3));
				sound(level, at, SoundEvents.SHULKER_SHOOT, 1, 1);
			}
			case 2 -> {
				player.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 1));
				player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 200, 0));
				particles(level, ParticleTypes.ITEM_SLIME, at, 30, 0.4, 0.1);
				sound(level, at, SoundEvents.PUFFER_FISH_STING, 1, 0.8F);
			}
			case 3 -> {
				for (int i = 0; i < 2; i++) spawn(EntityTypes.CAVE_SPIDER, level, at, m -> m.setTarget(player));
				BlockPos feet = player.blockPosition();
				for (BlockPos p : BlockPos.betweenClosed(feet.offset(-1, 0, -1), feet.offset(1, 1, 1))) if (level.getBlockState(p).isAir() && random.nextInt(3) > 0) place(level, p.immutable(), Blocks.COBWEB.defaultBlockState(), 160);
			}
			case 4 -> {
				Entity bolt = release(EntityTypes.LIGHTNING_BOLT, level, player.position(), b -> ((LightningBolt) b).setVisualOnly(true));
				if (bolt != null) hurtBy(player, level.damageSources().lightningBolt(), 7);
				player.igniteForSeconds(4);
			}
			default -> spawn(EntityTypes.CREEPER, level, at, m -> {
				m.setTarget(player);
				m.ignite();
			});
		}
	}

	private void terrible(ServerPlayer player, ServerLevel level, Vec3 at) {
		say(player, "doom");
		sound(level, at, SoundEvents.WITHER_SPAWN, 0.5F, 1.6F);
		farParticles(level, ParticleTypes.LARGE_SMOKE, at, 50, 0.5, 0.08);
		switch (random.nextInt(5)) {
			case 0 -> {
				for (int i = 0; i < 4; i++) release(EntityTypes.TNT, level, at, t -> {
					t.setFuse(45 + random.nextInt(15));
					t.setDeltaMovement(random.nextGaussian() * 0.15, 0.35, random.nextGaussian() * 0.15);
				});
				sound(level, at, SoundEvents.TNT_PRIMED, 1.5F, 1);
			}
			case 1 -> spawn(EntityTypes.WARDEN, level, at, w -> w.increaseAngerAt(player, 150, false));
			case 2 -> pit(player, level);
			case 3 -> anvils(player, level);
			default -> {
				for (int i = 0; i < 3; i++) spawn(EntityTypes.VINDICATOR, level, at, m -> {
					m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
					m.setTarget(player);
				});
			}
		}
	}

	/** The floor is gone, and at the bottom it glows. Everything comes back after a while. */
	private void pit(ServerPlayer player, ServerLevel level) {
		BlockPos feet = player.blockPosition();
		int deep = 0;
		while (deep < 14 && feet.getY() - deep - 2 > level.getMinY()) deep++;
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int down = 1; down <= deep; down++) {
			BlockPos p = feet.offset(dx, -down, dz);
			BlockState s = level.getBlockState(p);
			if (s.is(BlockTags.WITHER_IMMUNE) || s.hasBlockEntity()) continue;
			place(level, p, (down == deep ? Blocks.LAVA : Blocks.AIR).defaultBlockState(), 240);
		}
		hardLanding(player);
		sound(player, SoundEvents.LAVA_POP, 1, 0.6F);
	}

	private void anvils(ServerPlayer player, ServerLevel level) {
		sound(player, SoundEvents.ANVIL_LAND, 0.8F, 0.6F);
		for (int i = 0; i < 9; i++) {
			BlockPos p = player.blockPosition().offset(i % 3 - 1, 9 + Mth.abs(i - 4), i / 3 - 1);
			if (!level.getBlockState(p).isAir()) continue;
			FallingBlockEntity anvil = FallingBlockEntity.fall(level, p, Blocks.ANVIL.defaultBlockState());
			anvil.setHurtsEntities(3, 30);
			anvil.disableDrop();
			adopt(anvil);
		}
	}

	private void fountain(ServerLevel level, Vec3 at, int bottles) {
		for (int i = 0; i < bottles; i++) release(EntityTypes.EXPERIENCE_BOTTLE, level, at.add(0, 0.4, 0), b -> b.setDeltaMovement(random.nextGaussian() * 0.2, 0.5, random.nextGaussian() * 0.2));
	}

	private void toss(ServerLevel level, Vec3 at, ItemStack stack) {
		var item = new net.minecraft.world.entity.item.ItemEntity(level, at.x, at.y + 0.3, at.z, stack, random.nextGaussian() * 0.12, 0.4, random.nextGaussian() * 0.12);
		item.setDefaultPickUpDelay();
		level.addFreshEntity(item);
	}

	/** Every item there is, except those of commands and creative mode. */
	static List<Item> everything(net.minecraft.server.MinecraftServer server) {
		if (everything == null) everything = BuiltInRegistries.ITEM.stream().filter(i -> {
			var id = BuiltInRegistries.ITEM.getKey(i);
			return id.getNamespace().equals("minecraft") && !(i instanceof GameMasterBlockItem) && !(i instanceof SpawnEggItem) && !FORBIDDEN.contains(id.getPath()) && !id.getPath().startsWith("infested_") && i.isEnabled(server.getWorldData().enabledFeatures());
		}).toList();
		return everything;
	}
}
