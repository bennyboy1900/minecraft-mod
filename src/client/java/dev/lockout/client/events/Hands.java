package dev.lockout.client.events;

import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.game.Marks;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;

import java.util.Locale;

/** Who holds the controls: the player, somebody else, or for a moment nobody. */
public final class Hands {
	private static final int ATTACK = 128;
	private static final int USE = 256;

	private static Input own = Input.EMPTY;
	private static boolean ownAttack;
	private static boolean ownUse;
	/** Where the player looks while steering somebody else. */
	private static float yaw;
	private static float pitch;
	private static int driving = -1;
	/** What the others want from this body. */
	private static int keys;
	private static int silent = 100;
	private static float wantedYaw;
	private static float wantedPitch;
	private static boolean attackEdge;
	private static boolean useEdge;
	/** Mouse movement for somebody else, and from somebody else. */
	private static double sentX;
	private static double sentY;
	private static double gotX;
	private static double gotY;
	private static int sentKeys;
	private static int legsSince;
	/** Slot this player has just picked for somebody else, and for whom. */
	private static int chosen = -1;
	private static int chosenFor;
	private static int chosenSince;
	private static boolean unsent;

	private Hands() {
	}

	static void clear() {
		driving = -1;
		keys = 0;
		silent = 100;
		sentX = sentY = gotX = gotY = 0;
		attackEdge = useEdge = false;
		sentKeys = 0;
		chosen = -1;
		unsent = false;
	}

	/** Somebody else walks. */
	private static boolean legs() {
		return EventView.active("legs_swap") && EventView.get("legs_swap").data().contains("drive");
	}

	private static boolean hotbar() {
		return EventView.active("hotbar_control") && EventView.get("hotbar_control").data().contains("drive");
	}

	/** The slot in the hotbar of the other one. The own choice shows at once, without waiting for the way there and back. */
	static int theirs() {
		CompoundTag data = EventView.get("hotbar_control").data();
		if (data.getIntOr("drive", -1) != chosenFor) chosen = -1;
		return chosen >= 0 ? chosen : data.getIntOr("slot", 0);
	}

	/** The slot the mouse wheel counts from. */
	public static int selected(int own) {
		return ClientMatch.present && ClientMatch.isEvents() && hotbar() ? theirs() : own;
	}

	/** @return true if this choice is for the hotbar of somebody else, so that the own one stays as it is */
	public static boolean select(int slot) {
		if (!ClientMatch.present || !ClientMatch.isEvents() || !hotbar()) return false;
		chosen = slot;
		chosenFor = EventView.get("hotbar_control").data().getIntOr("drive", -1);
		chosenSince = 0;
		unsent = true;
		return true;
	}

	/** Once per tick is enough, however fast the wheel turns. */
	private static void tellSlot() {
		theirs();
		if (chosen < 0) return;
		if (unsent) ClientMatch.send("event", "slot", chosen);
		unsent = false;
		// By now the server knows better.
		if (++chosenSince > 30) chosen = -1;
	}

	static void accept(String what, CompoundTag tag) {
		if (what.equals("legs")) {
			keys = tag.getIntOr("keys", 0);
			silent = 0;
			return;
		}
		if (what.equals("slot")) {
			LocalPlayer player = Minecraft.getInstance().player;
			if (player != null) player.getInventory().setSelectedSlot(tag.getIntOr("slot", 0));
			return;
		}
		float x = tag.getFloatOr("yaw", 0);
		float y = tag.getFloatOr("pitch", 0);
		if (what.equals("turn")) {
			gotX += x;
			gotY += y;
			return;
		}
		int next = tag.getIntOr("keys", 0);
		attackEdge |= (next & ATTACK) != 0 && (keys & ATTACK) == 0;
		useEdge |= (next & USE) != 0 && (keys & USE) == 0;
		keys = next;
		wantedYaw = x;
		wantedPitch = y;
		silent = 0;
	}

	static boolean swapped() {
		return EventView.active("body_swap") && EventView.get("body_swap").data().contains("drive");
	}

	/** Attack and use belong to somebody or something else at the moment. */
	private static boolean busy() {
		return SkyView.flying() || DroneView.busy() || CrewView.stone() || CrewView.role() > 0 || PiggyView.rides() || TossView.helpless() || TossView.lifts() || swapped() || EventView.active("fruit_ninja") || EventView.active("time_rewind") || Trip.lying() || HeroHud.choosing() || HeroHud.aiming() || DuoView.locked();
	}

	/** Somebody else has hit, and with one for all everybody hits. */
	static void strike() {
		attackEdge = true;
	}

	/** Before the body moves. */
	public static void before(LocalPlayer player) {
		Minecraft client = Minecraft.getInstance();
		int role = CrewView.role();
		if (role >= 0) {
			Entity body = CrewView.body();
			int id = body == null ? -1 : body.getId();
			if (driving != id && body != null) {
				driving = id;
				yaw = wantedYaw = body.getYRot();
				pitch = wantedPitch = body.getXRot();
			}
			if (++silent > 20) keys = 0;
			return;
		}
		if (!swapped()) {
			if (driving >= 0) clear();
			if (legs() && ++silent > 25) keys = 0;
			return;
		}
		int target = EventView.get("body_swap").data().getIntOr("drive", -1);
		Entity e = client.level.getEntity(target);
		if (driving != target && e != null) {
			driving = target;
			yaw = e.getYRot();
			pitch = e.getXRot();
		}
		silent++;
		if (silent > 20) keys = 0;
		if (silent < 20) {
			player.setYRot(player.getYRot() + Mth.wrapDegrees(wantedYaw - player.getYRot()));
			player.setXRot(Math.clamp(wantedPitch, -90, 90));
		}
	}

	/** After the body moved: tells the server what these hands do. */
	public static void after() {
		LocalPlayer player = Minecraft.getInstance().player;
		DreamView.shoot(ownAttack, ownUse);
		CrewView.tell(own.jump(), own.shift(), ownAttack);
		if (CrewView.role() == 1) {
			boolean free = Minecraft.getInstance().gui.screen() == null;
			ClientMatch.send("event", String.format(Locale.ROOT, "hands %.2f %.2f", Mth.wrapDegrees(yaw), pitch), free ? (ownAttack ? ATTACK : 0) | (ownUse ? USE : 0) : 0);
		}
		if (hotbar() && player != null) tellSlot();
		else chosen = -1;
		if (legs()) {
			boolean free = Minecraft.getInstance().gui.screen() == null;
			int bits = !free ? 0 : (own.forward() ? 1 : 0) | (own.backward() ? 2 : 0) | (own.left() ? 4 : 0) | (own.right() ? 8 : 0);
			if (bits != sentKeys || ++legsSince >= 8) {
				ClientMatch.send("event", "legs", bits);
				sentKeys = bits;
				legsSince = 0;
			}
		}
		if (swapped()) {
			boolean free = Minecraft.getInstance().gui.screen() == null;
			int bits = !free ? 0 : (own.forward() ? 1 : 0) | (own.backward() ? 2 : 0) | (own.left() ? 4 : 0) | (own.right() ? 8 : 0) | (own.jump() ? 16 : 0) | (own.shift() ? 32 : 0) | (own.sprint() ? 64 : 0)
					| (ownAttack ? ATTACK : 0) | (ownUse ? USE : 0);
			ClientMatch.send("event", String.format(Locale.ROOT, "hands %.2f %.2f", Mth.wrapDegrees(yaw), pitch), bits);
		} else if (EventView.active("mouse_swap")) {
			if (sentX != 0 || sentY != 0) ClientMatch.send("event", String.format(Locale.ROOT, "hands %.3f %.3f", sentX, sentY), 0);
			sentX = sentY = 0;
		}
	}

	/** Somebody else's mouse, spread over the pictures between two messages. */
	static void frame(float seconds) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && silent < 20 && CrewView.role() == 0) {
			// The head follows the friend smoothly, not in twenty jumps per second.
			float k = 1 - (float) Math.exp(-seconds * 24);
			player.setYRot(player.getYRot() + Mth.wrapDegrees(wantedYaw - player.getYRot()) * k);
			player.setXRot(player.getXRot() + (wantedPitch - player.getXRot()) * k);
		}
		if (gotX == 0 && gotY == 0 || player == null) return;
		if (!EventView.active("mouse_swap")) {
			gotX = gotY = 0;
			return;
		}
		double part = 1 - Math.exp(-seconds * 22);
		player.turn(gotX * part, gotY * part);
		gotX *= 1 - part;
		gotY *= 1 - part;
	}

	/** @return true if this movement of the mouse is not for the own head */
	public static boolean mouse(double x, double y) {
		if (!ClientMatch.present || !ClientMatch.isEvents()) return false;
		if (EventView.active("time_rewind") || Trip.lying() || CrewView.stone() || CrewView.role() == 0 || DuoView.locked()) return true;
		if (HeroHud.mouse(x, y)) return true;
		if (EventView.active("fruit_ninja")) {
			FruitNinjaGame.move(x, y);
			return true;
		}
		if (swapped() || CrewView.role() > 0) {
			yaw += (float) x * 0.15F;
			pitch = Math.clamp(pitch + (float) y * 0.15F, -90, 90);
			return true;
		}
		if (EventView.active("mouse_swap")) {
			sentX += x;
			sentY += y;
			return true;
		}
		return false;
	}

	/** Walking keys of the body on this screen. */
	static Input walk(Input in) {
		own = in;
		if (CrewView.stone() || CrewView.role() > 0 || PiggyView.rides() || TossView.helpless() || TossView.rooted()) return Input.EMPTY;
		if (CrewView.stuck()) return CrewView.rooted(in);
		in = CrewView.mime(in);
		if (EventView.active("time_rewind") || EventView.active("fruit_ninja")) return Input.EMPTY;
		if (legs()) return new Input((keys & 1) != 0, (keys & 2) != 0, (keys & 4) != 0, (keys & 8) != 0, in.jump(), in.shift(), in.sprint());
		if (!swapped()) return in;
		return new Input((keys & 1) != 0, (keys & 2) != 0, (keys & 4) != 0, (keys & 8) != 0, (keys & 16) != 0, (keys & 32) != 0, (keys & 64) != 0);
	}

	/** The eyes of the body this player steers. */
	static CameraRig.Shot eyes(float partial) {
		Entity e = driving < 0 || !swapped() && CrewView.role() < 1 ? null : Minecraft.getInstance().level.getEntity(driving);
		return e == null ? null : new CameraRig.Shot(e.getEyePosition(partial), yaw, pitch, Minecraft.getInstance().options.fov().get());
	}

	static int driving() {
		return swapped() || CrewView.role() > 0 ? driving : -1;
	}

	private static boolean gun() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && player.getMainHandItem().is(Marks.PORTAL_GUN) || DreamView.gun(player);
	}

	/** Asked for every key the game looks at. */
	public static boolean click(KeyMapping key, boolean clicked) {
		if (CouncilView.blocks(key, clicked)) return false;
		var options = Minecraft.getInstance().options;
		// Picking a block would change the own slot as well.
		if (clicked && key == options.keyPickItem && ClientMatch.present && ClientMatch.isEvents() && hotbar()) return false;
		if (key != options.keyAttack && key != options.keyUse || !ClientMatch.present || !ClientMatch.isEvents()) return clicked;
		boolean attack = key == options.keyAttack;
		if (swapped()) {
			boolean edge = attack ? attackEdge : useEdge;
			if (attack) attackEdge = false;
			else useEdge = false;
			// Every click of the own hand is taken out of the queue as well.
			while (clicked && key.consumeClick()) ;
			return edge;
		}
		if (CrewView.role() == 0 || EventView.active("one_for_all") && attack && attackEdge) {
			boolean edge = attack ? attackEdge : useEdge;
			if (attack) attackEdge = false;
			else useEdge = false;
			while (CrewView.role() == 0 && clicked && key.consumeClick()) ;
			return edge;
		}
		if (clicked && attack && PiggyView.rides()) PiggyView.point();
		if (clicked && TossView.click(attack)) return false;
		if (DroneView.click(attack, clicked)) return false;
		if (busy() || RailgunView.filming()) return false;
		if (TempoView.held(Minecraft.getInstance().player)) {
			if (clicked) TempoView.click(attack);
			return false;
		}
		if (attack && Minecraft.getInstance().player != null && Minecraft.getInstance().player.getMainHandItem().is(dev.lockout.events.Hardware.JACKHAMMER)) return false;
		if (MixerView.held(Minecraft.getInstance().player)) {
			if (clicked) MixerView.click(attack);
			return false;
		}
		if (clicked && attack) HeroMotion.tapped(true);
		if (GunView.shotgun(Minecraft.getInstance().player)) {
			if (clicked) GunView.trigger(Minecraft.getInstance().player);
			return false;
		}
		if (SniperView.holds(Minecraft.getInstance().player)) {
			if (clicked && attack) SniperView.trigger(Minecraft.getInstance().player);
			return false;
		}
		// With an empty pistol in the hand doors still open.
		if (LondonView.GLOCK.holds(Minecraft.getInstance().player)) {
			if (clicked && attack) LondonView.trigger(Minecraft.getInstance().player);
			return clicked && !attack;
		}
		if (CyberGun.held(Minecraft.getInstance().player) != null) {
			if (clicked && attack && RailgunView.GUN.holds(Minecraft.getInstance().player)) RailgunView.trigger(Minecraft.getInstance().player);
			return false;
		}
		if (clicked && attack && StrikeView.click()) return false;
		if (clicked && gun() && EventView.active("portal_gun")) {
			ClientMatch.send("event", "portal", attack ? 0 : 1);
			return false;
		}
		if (clicked && DreamView.gun(Minecraft.getInstance().player)) return false;
		return clicked;
	}

	public static boolean held(KeyMapping key, boolean down) {
		if (CouncilView.blocks(key, down)) down = false;
		var options = Minecraft.getInstance().options;
		if (key != options.keyAttack && key != options.keyUse || !ClientMatch.present || !ClientMatch.isEvents()) return down;
		boolean attack = key == options.keyAttack;
		if (attack) ownAttack = down;
		else ownUse = down;
		if (attack && CrewView.hitting()) down = true;
		// A jackhammer has only one thing it can do, so both buttons do it.
		LocalPlayer worker = Minecraft.getInstance().player;
		if (worker != null && worker.getMainHandItem().is(dev.lockout.events.Hardware.JACKHAMMER) && !busy()) return !attack && (down || options.keyAttack.isDown());
		if (swapped() || CrewView.role() == 0) return (keys & (attack ? ATTACK : USE)) != 0;
		if (attack && StrikeView.holds()) return false;
		if (!busy() && !attack && LondonView.GLOCK.holds(Minecraft.getInstance().player)) return down;
		if (busy() || gun() || GunView.shotgun(Minecraft.getInstance().player) || SniperView.holds(Minecraft.getInstance().player) || CyberGun.held(Minecraft.getInstance().player) != null || RailgunView.filming() || TempoView.held(Minecraft.getInstance().player) || MixerView.held(Minecraft.getInstance().player)) return false;
		// One click is enough for anything from the dealer, nobody has to hold the key until it is empty.
		LocalPlayer player = Minecraft.getInstance().player;
		if (!attack && player != null && player.isUsingItem() && player.getUseItem().getItem() instanceof dev.lockout.events.Stuff.Treat) return true;
		return down;
	}
}
