package dev.lockout.client.events;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.client.ui.gamble.MogScreen;
import dev.lockout.events.MogBattle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Mog Battle outside of its screen: who is challenged, and by whom. */
public final class MogView {
	private static final String ID = "mog_battle";
	private static final int THINK = 12 * 20;
	private static Entity target;
	private static long sent, asked;

	private MogView() {
	}

	static void clear() {
		target = null;
		sent = asked = 0;
	}

	private static boolean open() {
		EventView.Live l = EventView.get(ID);
		return l != null && EventView.active(ID) && !l.data().getBooleanOr("late", false) && !l.data().contains("battle");
	}

	public static void tick(Minecraft client) {
		target = null;
		LocalPlayer p = client.player;
		if (p == null) return;
		if (MogScreen.battle() != null && p.isAlive() && !(client.gui.screen() instanceof MogScreen) && !(client.gui.screen() instanceof DeathScreen)) client.gui.setScreen(new MogScreen());
		if (client.gui.screen() == null && !p.isSpectator() && open()) target = aimed(p);
	}

	private static Entity aimed(LocalPlayer p) {
		Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(MogBattle.REACH));
		HitResult wall = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, eye, end, p.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1), MogView::fits, eye.distanceToSqr(end));
		return hit == null ? null : hit.getEntity() instanceof EnderDragonPart part ? part.parentMob : hit.getEntity();
	}

	private static boolean fits(Entity e) {
		return e instanceof EnderDragonPart || e.isPickable() && e.isAlive() && (e instanceof Mob || e instanceof Player && !e.isSpectator());
	}

	/** @return true if the right click was a challenge and means nothing else */
	public static boolean use() {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || !client.player.isShiftKeyDown() || !open()) return false;
		Entity aim = aimed(client.player);
		if (aim == null) return false;
		if (Util.getMillis() - sent > 500) {
			sent = Util.getMillis();
			ClientMatch.send("event", "mog", aim.getId());
		}
		return true;
	}

	static boolean accept(String what) {
		if (!what.equals("mog_asked")) return false;
		asked = Util.getMillis();
		UiSounds.play(Sounds.MOG_ASKED, 1, 1);
		return true;
	}

	static void hud(Draw d) {
		if (Minecraft.getInstance().gui.screen() != null) return;
		EventView.Live l = EventView.get(ID);
		if (l == null) return;
		if (target != null) aim(d);
		if (l.data().contains("asked")) challenge(d, l.data().getCompoundOrEmpty("asked"));
	}

	/** The crosshair turns into a scanner. */
	private static void aim(Draw d) {
		float x = d.width() / 2F, y = d.height() / 2F, r = 11 + (EventView.calm() ? 0 : Mth.sin(Util.getMillis() / 160F));
		int green = 0xFF14E62E;
		for (int i = 0; i < 4; i++) {
			float sx = i % 2 == 0 ? -1 : 1, sy = i < 2 ? -1 : 1, cx = x + sx * r, cy = y + sy * r;
			d.rect(sx < 0 ? cx : cx - 4, cy, 5, 1, green);
			d.rect(cx, sy < 0 ? cy : cy - 4, 1, 5, green);
		}
		var o = Minecraft.getInstance().options;
		Component text = Component.translatable("event.lockout.mog_battle.aim", EventKeys.both(o.keyShift, EventKeys.name(o.keyUse)));
		d.centeredShadowed(text, x, y + 17, 0.75F, Style.WARM);
	}

	private static void challenge(Draw d, CompoundTag tag) {
		float left = tag.getIntOr("until", 0) - EventView.now();
		if (left <= 0) return;
		float in = EventView.calm() ? 1 : Style.easeBack((Util.getMillis() - asked) / 300F), w = 190, h = 44;
		d.at(d.width() / 2F, d.height() * 0.28F, Math.max(0.05F, in), () -> {
			d.round(-w / 2 - 2, -h / 2 - 2, w + 4, h + 4, 3, 0xFF22364A);
			d.round(-w / 2, -h / 2, w, h, 3, 0xFF0C1720);
			d.rect(-w / 2 + 4, -h / 2 + 4, 32, 32, 0xFF14E62E);
			d.face(tag.getStringOr("id", ""), -w / 2 + 5, -h / 2 + 5, 30);
			d.fitted(Component.translatable("event.lockout.mog_battle.wants", tag.getStringOr("name", "")), -w / 2 + 43, -h / 2 + 7, 1, w - 50, 0xFFEAF2F6);
			float cap = EventKeys.cap(d, EventKeys.name(Keys.SKILL), -w / 2 + 43, -h / 2 + 21, 12, 0.85F, true);
			d.fitted(Component.translatable("event.lockout.mog_battle.accept"), -w / 2 + 48 + cap, -h / 2 + 24, 0.85F, w - 60 - cap, 0xFF14E62E);
			d.rect(-w / 2 + 4, h / 2 - 5, w - 8, 2, 0xFF0B141B);
			d.rect(-w / 2 + 4, h / 2 - 5, (w - 8) * Math.clamp(left / THINK, 0, 1), 2, 0xFF14E62E);
		});
	}
}
