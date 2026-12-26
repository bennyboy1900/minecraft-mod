package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.core.Course;
import dev.lockout.world.Stage;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** What floats above the pads of the parkour: names, stages and the best times. */
final class CourseSigns {
	private static final int[] COLORS = {0xFF7FE03A, 0xFFFFD23F, 0xFFFF8A2B, 0xFFF2453D, 0xFFA24BFF, 0xFFFFCF4A};
	private static final double SEEN = 60;

	private CourseSigns() {
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time) {
		for (int i = 0; i < Course.PADS.size(); i++) {
			Course.Step pad = Course.PADS.get(i);
			Vec3 at = Vec3.atLowerCornerOf(Stage.LOBBY).add(pad.cx(), pad.top(), pad.cz());
			int color = COLORS[i];
			World3D.ring(pose, out, camera, at.add(0, 0.03, 0), 1.7, 2.4, Style.alpha(color, 0.45F + 0.2F * Mth.sin(time * 2 + i)), Style.alpha(color, 0));
			if (at.distanceTo(camera) > SEEN) continue;
			boolean finish = i == Course.STAGES;
			Component title = i == 0 ? Component.translatable("lockout.parkour.title") : finish ? Component.translatable("lockout.parkour.finish") : Component.translatable("lockout.parkour.pad", i);
			World3D.label(pose, out, camera, at.add(0, 3.9, 0), title, i == 0 ? 0.06F : 0.045F, color);
			if (!finish) World3D.label(pose, out, camera, at.add(0, 3.2, 0), Component.translatable("lockout.parkour.stage." + (i + 1)), 0.028F, Style.WARM);
			if (i == 0) best(pose, out, camera, at);
		}
	}

	private static void best(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at) {
		var list = ClientMatch.raw.getListOrEmpty("parkour");
		for (int i = 0; i < list.size(); i++) {
			CompoundTag entry = (CompoundTag) list.get(i);
			World3D.label(pose, out, camera, at.add(0, 5.6 - i * 0.35, 0), Component.translatable("lockout.parkour.best", i + 1, entry.getStringOr("name", "?"), entry.getStringOr("time", "")), 0.026F, i == 0 ? Style.GOLD : Style.MUTED);
		}
	}
}
