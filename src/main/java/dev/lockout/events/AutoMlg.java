package dev.lockout.events;

import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Water buckets that save their owner from every deep fall, long after the event that made them. The water only stands there for a moment
 * and goes back into the bucket, so it neither runs anywhere nor washes anything away.
 */
final class AutoMlg {
	/** Blocks somebody has to fall before the bucket bothers. */
	static final int DEEP = 10;
	/** So many ticks before the ground the water is there, that is enough for a slow connection. */
	private static final int AHEAD = 5;
	/** Ticks in the water until it goes back, and the most it ever stays. */
	private static final int SPLASH = 7, MOST = 60;

	private static final class Save {
		ServerLevel level;
		BlockPos pos;
		ItemStack bucket;
		int slot, age, wet;
	}

	private final Match match;
	private final Map<UUID, Save> saves = new HashMap<>();

	AutoMlg(Match match) {
		this.match = match;
	}

	void tick() {
		for (ServerPlayer p : match.playing()) {
			Save save = saves.get(p.getUUID());
			if (save != null) follow(p, save);
			else if (falls(p)) {
				int slot = bucket(p);
				if (slot < 0) continue;
				Vec3 ground = landing(p);
				if (ground != null && p.fallDistance + p.getY() - ground.y >= DEEP) pour(p, slot, ground);
			}
		}
		saves.entrySet().removeIf(e -> {
			if (match.server.getPlayerList().getPlayer(e.getKey()) != null) return false;
			dry(e.getValue());
			return true;
		});
	}

	private static boolean falls(ServerPlayer p) {
		return p.isAlive() && !p.isSpectator() && !p.onGround() && p.fallDistance > 3 && !p.isInWater() && !p.isPassenger() && !p.isFallFlying() && !p.getAbilities().flying
				&& !p.hasEffect(MobEffects.SLOW_FALLING) && !p.hasEffect(MobEffects.LEVITATION);
	}

	/** The slot of the first full bucket that can do it, or -1. */
	private static int bucket(ServerPlayer p) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.WATER_BUCKET) && inv.getItem(i).has(Marks.AUTO_MLG)) return i;
		return -1;
	}

	/** Where the feet touch the ground within the next ticks. Null if they do not, or if there is something liquid anyway. */
	private static Vec3 landing(ServerPlayer p) {
		Vec3 at = p.position(), way = p.getKnownMovement();
		double half = p.getBbWidth() / 2 - 0.01;
		for (int i = 0; i < AHEAD; i++) {
			Vec3 next = at.add(way);
			BlockHitResult best = null;
			for (int c = 0; c < 5; c++) {
				Vec3 off = c == 0 ? Vec3.ZERO : new Vec3(c % 2 == 0 ? half : -half, 0, c > 2 ? half : -half);
				BlockHitResult hit = p.level().clip(new ClipContext(at.add(off), next.add(off), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
				if (hit.getType() != HitResult.Type.MISS && (best == null || hit.getLocation().y > best.getLocation().y + 0.01)) best = hit;
			}
			if (best != null) return p.level().getFluidState(BlockPos.containing(best.getLocation().add(0, -0.01, 0))).isEmpty() ? best.getLocation() : null;
			at = next;
			way = new Vec3(way.x * 0.91, (way.y - 0.08) * 0.98, way.z * 0.91);
		}
		return null;
	}

	/** @return where water can stand for whoever lands here, or null */
	private BlockPos spot(ServerLevel level, Vec3 ground) {
		BlockPos pos = BlockPos.containing(ground.add(0, 0.02, 0));
		for (int i = 0; i < 2; i++, pos = pos.above()) {
			if (level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos)) return null;
			if (wet(level, pos) != null && !match.temp.contains(level, pos)) return pos;
		}
		return null;
	}

	/** What stands there with water in it, or null if none fits. */
	private static BlockState wet(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!state.getFluidState().isEmpty() || state.hasBlockEntity()) return null;
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) return state.setValue(BlockStateProperties.WATERLOGGED, true);
		return state.getCollisionShape(level, pos).isEmpty() ? Blocks.WATER.defaultBlockState() : null;
	}

	private boolean pour(ServerPlayer p, int slot, Vec3 ground) {
		ServerLevel level = p.level();
		BlockPos pos = spot(level, ground);
		if (pos == null || !match.temp.put(level, pos, wet(level, pos), MOST + 20)) return false;
		Inventory inv = p.getInventory();
		Save save = new Save();
		save.level = level;
		save.pos = pos;
		save.slot = slot;
		save.bucket = inv.getItem(slot).copy();
		saves.put(p.getUUID(), save);
		inv.setItem(slot, save.bucket.transmuteCopy(Items.BUCKET));
		p.inventoryMenu.broadcastChanges();
		p.swing(p.getOffhandItem() == inv.getItem(slot) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
		sound(level, pos, SoundEvents.BUCKET_EMPTY, 1);
		drops(level, pos, 20);
		return true;
	}

	private void follow(ServerPlayer p, Save save) {
		boolean here = p.isAlive() && p.level() == save.level;
		if (here && save.wet == 0 && !p.onGround() && !p.isInWater() && falls(p)) {
			// Somebody steers on the way down, so the water comes along.
			Vec3 ground = landing(p);
			BlockPos pos = ground == null ? null : BlockPos.containing(ground.add(0, 0.02, 0));
			if (pos != null && !pos.equals(save.pos) && !pos.above().equals(save.pos)) {
				BlockPos other = spot(save.level, ground);
				if (other != null && match.temp.put(save.level, other, wet(save.level, other), MOST + 20)) {
					dry(save);
					save.pos = other;
				}
			}
		}
		if (here && (p.onGround() || p.isInWater())) {
			if (save.wet++ == 0) {
				sound(save.level, save.pos, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.8F);
				drops(save.level, save.pos, 50);
			}
		}
		if (here && ++save.age < MOST && save.wet < SPLASH) return;
		end(p);
	}

	/** Takes the water back into the bucket. */
	void end(ServerPlayer p) {
		Save save = saves.remove(p.getUUID());
		if (save == null) return;
		dry(save);
		sound(save.level, save.pos, SoundEvents.BUCKET_FILL, 1);
		Inventory inv = p.getInventory();
		int slot = empty(inv.getItem(save.slot)) ? save.slot : -1;
		for (int i = 0; i < inv.getContainerSize() && slot < 0; i++) if (empty(inv.getItem(i))) slot = i;
		if (slot >= 0) inv.setItem(slot, save.bucket);
		// Right now it hangs on the mouse.
		else if (empty(p.containerMenu.getCarried())) p.containerMenu.setCarried(save.bucket);
		p.containerMenu.broadcastChanges();
	}

	private static boolean empty(ItemStack stack) {
		return stack.is(Items.BUCKET) && stack.has(Marks.AUTO_MLG);
	}

	private void dry(Save save) {
		if (match.temp.contains(save.level, save.pos)) match.temp.back(save.level, save.pos);
	}

	/** The ground is there. @return true if the bucket has caught this fall */
	boolean catches(ServerPlayer p) {
		if (saves.containsKey(p.getUUID())) return true;
		// Faster than anybody could look ahead: then it happens right now.
		if (p.fallDistance < DEEP || p.isPassenger()) return false;
		int slot = bucket(p);
		return slot >= 0 && pour(p, slot, p.position());
	}

	void clear() {
		saves.values().forEach(this::dry);
		for (ServerPlayer p : match.online()) end(p);
		saves.clear();
	}

	private static void sound(ServerLevel level, BlockPos pos, SoundEvent sound, float volume) {
		level.playSound(null, pos, sound, SoundSource.PLAYERS, volume, 1);
	}

	private static void drops(ServerLevel level, BlockPos pos, int count) {
		level.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, count, 0.5, 0.1, 0.5, 0.2);
	}
}
