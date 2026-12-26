package dev.lockout.events;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleCakeBlock;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Nobody can eat on their own. The food has to be put into somebody else's mouth. */
public final class Feeding extends Duo {
	/** The food flies its rounds until IN, is bitten off three times and swallowed at the end. The client keeps to the same times. */
	public static final int TICKS = 44, IN = 21, SWALLOW = 37;
	private static final int FOOD = 10, STEAKS = 5;
	private static final double REACH = 4;

	private static final class Meal extends Act {
		/** One piece, already taken out of the hand. */
		ItemStack food;

		Meal(ServerPlayer a, ServerPlayer b, ItemStack food) {
			super(a, b, TICKS);
			this.food = food;
		}
	}

	private final Set<UUID> served = new HashSet<>();

	@Override
	protected void join(ServerPlayer p) {
		if (!served.add(p.getUUID())) return;
		p.getFoodData().setFoodLevel(Math.min(p.getFoodData().getFoodLevel(), FOOD));
		p.getFoodData().setSaturation(0);
		hunger(p);
		Gifts.hand(p, new ItemStack(Items.COOKED_BEEF, STEAKS));
		show(p, "feed_growl", new CompoundTag());
	}

	private static void hunger(ServerPlayer p) {
		p.connection.send(new ClientboundSetHealthPacket(p.getHealth(), p.getFoodData().getFoodLevel(), p.getFoodData().getSaturationLevel()));
	}

	public static boolean food(ItemStack stack) {
		return stack.has(DataComponents.FOOD);
	}

	/** Alone in the world everybody may eat as always. */
	private boolean alone() {
		return players().size() < 2;
	}

	@Override
	protected boolean allowUse(ServerPlayer p, ItemStack stack, net.minecraft.world.level.block.state.BlockState block) {
		// Carrots and berries can still be planted.
		return super.allowUse(p, stack) && (!block.isAir() || !food(stack) || alone());
	}

	@Override
	protected boolean useBlock(ServerPlayer p, BlockPos pos) {
		var block = p.level().getBlockState(pos).getBlock();
		if (alone() || !(block instanceof CakeBlock) && !(block instanceof CandleCakeBlock)) return false;
		say(p, "self");
		hunger(p);
		return true;
	}

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.equals("feed") || busy(p) || !p.isAlive() || p.isSpectator() || alone()) return;
		InteractionHand hand = value == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		ItemStack held = p.getItemInHand(hand);
		if (!food(held)) return;
		ServerPlayer o = CrewEvents.seen(p, players(), REACH, 0.3);
		if (o == null) {
			say(p, "self");
			return;
		}
		if (busy(o)) return;
		if (!o.canEat(held.get(DataComponents.FOOD).canAlwaysEat())) {
			say(p, "full", o.getDisplayName());
			return;
		}
		Meal meal = new Meal(p, o, held.copyWithCount(1));
		if (!p.hasInfiniteMaterials()) held.shrink(1);
		begin(meal, 0.98 * Math.max(0.3, (p.getScale() + o.getScale()) / 2), 1, 8);
		CompoundTag tag = tag(meal, middle(meal, 0));
		tag.store("food", ItemStack.CODEC, p.registryAccess().createSerializationContext(NbtOps.INSTANCE), meal.food);
		showAll("feed", tag);
		say(p, "feeds", o.getDisplayName());
		o.sendOverlayMessage(Component.translatable("event.lockout.feed_friends.fed", p.getDisplayName()).withColor(0xFFC83D));
	}

	@Override
	protected void act(Act act) {
		if (act.age != SWALLOW) return;
		Meal meal = (Meal) act;
		// Effects, sounds and everything else a food does belong to the one who swallows it. The bowl does not.
		ItemStack rest = meal.food.finishUsingItem(act.b.level(), act.b);
		meal.food = ItemStack.EMPTY;
		if (!rest.isEmpty() && !act.a.hasInfiniteMaterials()) Gifts.hand(act.a, rest);
		hunger(act.b);
	}

	/** Not swallowed: back into the pocket it came from. */
	@Override
	protected void done(Act act, boolean whole) {
		Meal meal = (Meal) act;
		if (meal.food.isEmpty()) return;
		ItemStack food = meal.food;
		meal.food = ItemStack.EMPTY;
		if (act.a.hasInfiniteMaterials()) return;
		if (act.a.isAlive()) Gifts.hand(act.a, food);
		else act.a.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(act.a.level(), act.a.getX(), act.a.getY() + 0.5, act.a.getZ(), food));
	}
}
