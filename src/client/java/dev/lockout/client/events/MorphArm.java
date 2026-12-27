package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;

/** Whoever is a monster does not look at a human arm. */
public final class MorphArm {
	private MorphArm() {
	}

	/** @return true if the arm of the body was drawn instead */
	public static boolean hand(ModelPart arm, PoseStack pose, SubmitNodeCollector out, int light) {
		var player = Minecraft.getInstance().player;
		String kind = player == null || dev.lockout.client.CameraRig.onStage() ? null : Morphs.kind(player);
		if (kind == null) return false;
		float x = arm.getInitialPose().x() > 0 ? 1 : -1, time = EventView.now();
		pose.pushPose();
		arm.translateAndRotate(pose);
		out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> draw(new Pen(p, buffer, light).push().move(x, 0, 0), kind, time));
		pose.popPose();
		return true;
	}

	private static void draw(Pen pen, String kind, float time) {
		switch (kind) {
			case "enderman" -> {
				skin(pen, 1.3F, -2, 13, 0xFF161616, 0xFF0C0C0E, 0xFF1F1A24);
				for (int i = 0; i < 4; i++) if (Mth.sin(time * 0.2F + i * 1.9F) > 0.3F) pen.glow(true).cube(1.4F * (i % 2 * 2 - 1), 2 + i * 2.8F, 1.35F, 0.35F, 0.35F, 0.35F, 0xFFD05CFF).glow(false);
			}
			case "warden" -> {
				skin(pen, 2.7F, -2, 9, 0xFF0F3A44, 0xFF0A2A33, 0xFF14505A);
				skin(pen, 3, 7, 11.5F, 0xFF9FA08A, 0xFF7E8272, 0xFFB9B79C);
				float beat = 0.5F + 0.5F * Mth.sin(time * 0.16F);
				pen.glow(beat > 0.4F);
				for (int i = 0; i < 3; i++) pen.box(-2.8F, 0.5F + i * 2.2F, -2.85F, 2.8F, 1 + i * 2.2F, 2.85F, Pen.mix(0xFF0C5A66, 0xFF39E0E8, beat));
				pen.glow(false);
			}
			case "ghast" -> {
				for (int i = 0; i < 7; i++) {
					float r = 2.1F - i * 0.2F;
					pen.turn(0.07F * Mth.sin(time * 0.14F - i * 0.7F), 0, 0.09F * Mth.sin(time * 0.11F - i * 0.6F));
					pen.box(-r, 0, -r, r, 2.1F, r, i % 2 == 0 ? 0xFFF4F4F4 : 0xFFDFE0E3);
					pen.move(0, 2, 0);
				}
			}
			case "slime", "sulfur" -> {
				boolean slime = kind.equals("slime");
				int dark = slime ? 0xFF4E9A3C : 0xFFC9A51E, bright = slime ? 0xFF86D668 : 0xFFF6DC58;
				float w = 0.25F * Mth.sin(time * 0.3F);
				pen.box(-2.6F - w, -2, -2.6F - w, 2.6F + w, 7.5F, 2.6F + w, dark);
				pen.box(-3.1F + w, 6, -3.1F + w, 3.1F - w, 11 + w, 3.1F - w, bright);
				for (int i = 0; i < 5; i++) pen.cube((i * 37 % 5 - 2) * 1.1F, 0.5F + i * 2, (i * 23 % 5 - 2) * 1.35F, 1.1F, 1.1F, 1.1F, bright);
				pen.glow(true).cube(-1.7F, 7.4F, 3.05F - w, 1.3F, 0.9F, 0.2F, 0xFFFFFFFF).glow(false);
			}
			case "puffer" -> {
				skin(pen, 2, -2, 7, 0xFFE8B62E, 0xFFC98F1C, 0xFFF4CE58);
				for (int i = 0; i < 4; i++) pen.box(-3.4F + i * 1.8F, 7, -0.35F, -2 + i * 1.8F, 10.5F + (i == 1 || i == 2 ? 1.2F : 0) + 0.3F * Mth.sin(time * 0.4F + i), 0.35F, i % 2 == 0 ? 0xFFF1C64A : 0xFFD59F28);
				for (int i = 0; i < 6; i++) pen.box((i % 2 * 2 - 1) * 2 - 0.25F, i * 1.4F - 1, -2.7F + i % 3 * 2.4F, (i % 2 * 2 - 1) * 3 + 0.25F, i * 1.4F - 0.5F, -2.2F + i % 3 * 2.4F, 0xFFFFF0C0);
			}
			case "silverfish" -> {
				for (int i = 0; i < 6; i++) {
					float r = 2.5F - i * 0.25F;
					skin(pen, r, -2 + i * 2.2F, 0.4F + i * 2.2F, 0xFF8A8F97, 0xFF6C7078, 0xFFA5ABB4);
					pen.box(-r - 0.5F, -1.4F + i * 2.2F, -0.4F, r + 0.5F, -0.7F + i * 2.2F, 0.4F, 0xFF55585F);
				}
			}
			case "blaze" -> {
				pen.glow(true);
				for (int i = 0; i < 2; i++) {
					float up = 0.6F * Mth.sin(time * 0.2F + i * 2);
					pen.box(-1 + i * 2.8F - 0.9F, 1 + up - i * 2, -1, 0.1F + i * 2.8F, 11 + up - i * 2, 1, 0xFFF4B92E);
					pen.box(-1.1F + i * 2.8F - 0.9F, 3 + up - i * 2, -1.1F, 0.2F + i * 2.8F, 4 + up - i * 2, 1.1F, 0xFFFFE98A);
					pen.box(-1.1F + i * 2.8F - 0.9F, 8 + up - i * 2, -1.1F, 0.2F + i * 2.8F, 9 + up - i * 2, 1.1F, 0xFFC8751A);
				}
				pen.glow(false);
			}
			case "wither", "headless" -> {
				boolean wither = kind.equals("wither");
				int bone = wither ? 0xFF2B2B2B : 0xFFD9D9CF, dark = wither ? 0xFF1B1B1B : 0xFFB4B4A8, light = wither ? 0xFF3D3D3F : 0xFFEDEDE4;
				skin(pen, 1.05F, -2, 10, bone, dark, light);
				pen.box(-1.35F, 3.2F, -1.35F, 1.35F, 4.6F, 1.35F, light);
				for (int i = 0; i < 3; i++) pen.box(-1.2F + i * 0.9F, 9.8F, -0.8F, -0.6F + i * 0.9F, 11.8F - i % 2 * 0.4F, 0.6F, i % 2 == 0 ? bone : dark);
			}
			case "mage", "illusionist", "witch" -> {
				int cloth = kind.equals("mage") ? 0xFF2F3133 : kind.equals("witch") ? 0xFF4A2A63 : 0xFF2B4E9C, edge = kind.equals("mage") ? 0xFFD9A93A : kind.equals("witch") ? 0xFF6D9A3A : 0xFFE0C35A, hand = kind.equals("witch") ? 0xFFC49A84 : 0xFF8F9A9A;
				skin(pen, 2.35F, -2, 7, cloth, Pen.mix(cloth, 0xFF000000, 0.22F), Pen.mix(cloth, 0xFFFFFFFF, 0.08F));
				pen.box(-2.75F, 6, -2.75F, 2.75F, 7.4F, 2.75F, cloth);
				pen.box(-2.8F, 7.1F, -2.8F, 2.8F, 7.8F, 2.8F, edge);
				skin(pen, 1.85F, 7.5F, 10.5F, hand, Pen.mix(hand, 0xFF000000, 0.12F), Pen.mix(hand, 0xFFFFFFFF, 0.1F));
			}
			// Creepers and whatever comes later.
			default -> {
				skin(pen, 2, -2, 10, 0xFF55B04A, 0xFF3C8A34, 0xFF8FD884);
				for (int i = 0; i < 3; i++) pen.box(-1.8F + i * 1.3F, 9.6F, 1.6F, -0.8F + i * 1.3F, 10.4F, 2.4F, 0xFF20301E);
			}
		}
	}

	/** Square, in pixels of three shades that always lie the same way. */
	private static void skin(Pen pen, float r, float from, float to, int a, int b, int c) {
		int rows = Math.max(1, Math.round(to - from)), wide = Math.max(2, Math.round(r * 2));
		float h = (to - from) / rows, w = r * 2 / wide;
		for (int y = 0; y < rows; y++) for (int i = 0; i < wide; i++) for (int k = 0; k < wide; k++) {
			if (i > 0 && k > 0 && i < wide - 1 && k < wide - 1 && y > 0 && y < rows - 1) continue;
			int hash = (i * 73 ^ y * 151 ^ k * 199 ^ i * y * 31 ^ k * y * 17) & 7;
			pen.box(-r + i * w, from + y * h, -r + k * w, -r + (i + 1) * w, from + (y + 1) * h, -r + (k + 1) * w, hash < 4 ? a : hash < 6 ? b : c);
		}
	}
}
