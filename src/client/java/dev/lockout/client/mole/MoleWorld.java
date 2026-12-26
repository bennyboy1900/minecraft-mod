package dev.lockout.client.mole;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Panel;
import dev.lockout.mole.Town;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Signs in the town that only the right eyes see: where there is work, where the ground is loose, where a soul floats. */
final class MoleWorld {
	private MoleWorld() {
	}

	static void clear() {
	}

	static void tick() {
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		crates(pose, out, camera);
		bubbles(pose, out, camera);
		if (!MoleView.playing()) return;
		boolean alive = MoleView.alive(), mole = MoleView.mole();
		if (alive && !mole && !MoleHud.jammed()) work(pose, out, camera);
		broken(pose, out, camera);
		if (alive && mole) holes(pose, out, camera);
		souls(pose, out, camera);
		CompoundTag finale = MoleView.data().getCompoundOrEmpty("finale");
		if (!finale.isEmpty()) lift(pose, out, camera, finale);
	}

	private static void work(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		float now = MoleView.now();
		for (CompoundTag q : MoleView.quests()) {
			if (q.getBooleanOr("done", false)) continue;
			boolean waits = q.contains("ready");
			for (int[] at : Tablet.places(q)) {
				Vec3 p = Town.vec(at);
				double far = p.distanceTo(camera);
				if (far > 26) continue;
				float a = (float) Math.clamp((26 - far) / 6, 0, 1), bob = MoleView.calm() ? 0 : Mth.sin(now * 0.12F + at[0]) * 0.08F;
				// What is missing hovers right in the hole.
				boolean gap = q.getStringOr("kind", "").equals("pipes");
				Vec3 over = p.add(0, gap ? 0.5 : 1.75 + bob, 0);
				World3D.item(pose, out, camera, over, Panel.stack(q.getStringOr("item", "stone")), 0.55F * a, MoleView.calm() ? 0 : now * 3);
				World3D.flare(pose, out, camera, over, 0.55F, Style.alpha(Style.GOLD, 0.22F * a), 0);
				if (at[1] == 0 || at[1] == Town.DEEP) World3D.ring(pose, out, camera, p.add(0, 0.03, 0), 0.5, 0.95 + 0.1 * Mth.sin(now * 0.15F), Style.alpha(Style.GOLD, 0.4F * a), 0);
				if (waits && far < 12) World3D.label(pose, out, camera, over.add(0, 0.6, 0), Component.literal(Style.time((int) (q.getIntOr("ready", 0) - now))), 0.022F, Style.WARM);
			}
		}
	}

	private static void broken(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		float now = MoleView.now();
		CompoundTag sab = MoleView.sabotage();
		for (int[] at : Tablet.places(sab)) {
			Vec3 p = Town.vec(at);
			if (p.distanceToSqr(camera) > 60 * 60) continue;
			float beat = 0.5F + 0.5F * Mth.sin(now * 0.35F);
			World3D.flare(pose, out, camera, p.add(0, 0.5, 0), 0.9F + 0.4F * beat, Style.alpha(Style.BAD, 0.45F), 0);
			World3D.item(pose, out, camera, p.add(0, 1.8, 0), Panel.stack(Tablet.SABOTAGE.getOrDefault(sab.getStringOr("id", ""), "barrier")), 0.6F, now * 4);
		}
	}

	private static void holes(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		float now = MoleView.now();
		for (int[][] net : Town.HOLES) for (int[] h : net) {
			Vec3 p = Town.vec(h);
			double far = p.distanceTo(camera);
			if (far > 30) continue;
			float a = (float) Math.clamp((30 - far) / 8, 0, 1);
			World3D.ring(pose, out, camera, p.add(0, 0.04, 0), 0.45, 0.95 + 0.08 * Mth.sin(now * 0.14F), Style.alpha(MoleView.PINK, 0.55F * a), 0);
		}
	}

	/** Blue lights with a small tail, for the dead only. */
	private static void souls(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		float now = MoleView.now();
		for (var entry : MoleView.data().getListOrEmpty("souls")) entry.asIntArray().filter(s -> s.length == 3).ifPresent(s -> {
			Vec3 p = Town.vec(s).add(0, MoleView.calm() ? 0 : Mth.sin(now * 0.08F + s[0]) * 0.35, 0);
			float big = (float) Math.max(1, p.distanceTo(camera) / 28);
			World3D.flare(pose, out, camera, p, 1.3F * big, 0x9070E8FF, 0);
			World3D.flare(pose, out, camera, p, 0.45F * big, 0xF0E8FFFF, 0x0070E8FF);
			for (int i = 1; i < 5; i++) World3D.flare(pose, out, camera, p.add(Math.sin(now * 0.1 + i) * 0.3, -0.22 * i, Math.cos(now * 0.1 + i) * 0.3), (0.34F - 0.06F * i) * big, 0x7070E8FF, 0);
		});
	}

	private static void lift(PoseStack pose, SubmitNodeCollector out, Vec3 camera, CompoundTag finale) {
		float now = MoleView.now();
		Vec3 p = Town.vec(Town.CAGE);
		boolean there = now >= finale.getIntOr("lift", 0);
		int color = there ? Style.GOOD : Style.BAD;
		double w = 1.5;
		World3D.lights(pose, out, camera, to -> World3D.ray(to, camera, p, p.add(0, 46, 0), w, Style.alpha(color, there ? 0.5F : 0.2F), 0));
		World3D.ring(pose, out, camera, p.add(0, 0.05, 0), 1.5, 2.1 + 0.15 * Mth.sin(now * 0.3F), Style.alpha(color, 0.7F), 0);
		int caged = MoleView.people().stream().mapToInt(MoleView.Person::caged).max().orElse(0);
		if (caged > 0) World3D.ring(pose, out, camera, p.add(0, 0.08, 0), 0, 1.7 * Math.min(1, caged / 60.0), 0xB06BD65F, 0x406BD65F);
	}

	/** What somebody carries on the shoulder. */
	private static void crates(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		var me = Minecraft.getInstance().player;
		for (MoleView.Person p : MoleView.people()) {
			if (!p.crate() || p.hidden()) continue;
			Vec3 at = MoleView.where(p);
			if (at == null || Minecraft.getInstance().level.getEntity(p.entity()) == me && Minecraft.getInstance().options.getCameraType().isFirstPerson()) continue;
			float yaw = Minecraft.getInstance().level.getEntity(p.entity()).getViewYRot(1);
			Vec3 ahead = Vec3.directionFromRotation(0, yaw);
			World3D.block(pose, out, camera, at.add(0, 1.15, 0).add(ahead.scale(0.55)), "barrel", 0.62F, 0.62F, 0.62F, -yaw, 0);
		}
	}

	private static void bubbles(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		for (MoleView.Person p : MoleView.people()) {
			float a = MoleHud.talking(p.index());
			Vec3 at = a <= 0 ? null : MoleView.where(p);
			if (at == null || p.index() == MoleView.data().getIntOr("me", -1)) continue;
			int dots = (int) (MoleView.now() / 6) % 3 + 1;
			World3D.label(pose, out, camera, at.add(0, 2.75, 0), Component.literal("•".repeat(dots)), 0.05F * a, Style.WARM);
		}
	}

}
