package dev.lockout.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A flat surface in the world that is drawn like a GUI: pixels, x to the right, y down, origin in the top left corner.
 * Widgets are declared while drawing; the crosshair acts as the mouse.
 */
public final class Panel {
	private static final Map<String, ItemStack> ITEMS = new HashMap<>();

	public final float width;
	public final float height;
	private Vec3 center;
	private final float yaw;
	private final float scale;
	/** Distance between two layers in blocks. Must grow with the viewing distance, or layers start to flicker. */
	private final float gap;
	private final Map<String, Float> hover = new HashMap<>();
	private String hovered = "";
	private String drawing = "";
	private Click click;
	private Click pendingClick;
	private List<Component> tooltip;
	private List<Component> pendingTooltip;
	private float mouseX = -1;
	private float mouseY = -1;
	private PoseStack pose;
	private SubmitNodeCollector out;
	private float frame;

	public interface Click {
		/** @param direction 1 for the use key, -1 for the attack key */
		void run(int direction);
	}

	/**
	 * @param yaw   direction the surface faces: 0 south, 90 west, 180 north, 270 east
	 * @param scale pixels per block
	 */
	public Panel(Vec3 center, float yaw, float width, float height, float scale) {
		this(center, yaw, width, height, scale, 0.004F);
	}

	public Panel(Vec3 center, float yaw, float width, float height, float scale, float gap) {
		this.gap = gap;
		this.center = center;
		this.yaw = yaw;
		this.width = width;
		this.height = height;
		this.scale = scale;
	}

	/** Must be called before drawing. Works out which pixel the player is looking at. */
	public void begin(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camera, float frameSeconds, double reach) {
		pose = poseStack;
		out = collector;
		frame = frameSeconds;
		pendingClick = null;
		pendingTooltip = null;
		drawing = "";
		aim(reach);
		pose.pushPose();
		pose.translate(center.x - camera.x, center.y - camera.y, center.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees(-yaw));
		pose.scale(1 / scale, -1 / scale, 1 / scale);
		pose.translate(-width / 2, -height / 2, 0);
	}

	/** The same surface, but floating and always turned towards the camera. Not clickable. */
	public void beginFacing(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camera, Vec3 at, float size) {
		pose = poseStack;
		out = collector;
		drawing = "";
		mouseX = -1;
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
		pose.scale(size / scale, -size / scale, size / scale);
		pose.translate(-width / 2, -height / 2, 0);
	}

	/**
	 * The surface as something held in front of the eyes: the pose already lies in its middle, one unit is one block.
	 *
	 * @param view how the eye itself is turned
	 * @param rayX where the mouse points, as a ray from the eye with length one into the picture
	 */
	public void beginHeld(PoseStack poseStack, SubmitNodeCollector collector, float frameSeconds, org.joml.Matrix4f view, boolean mouse, float rayX, float rayY) {
		pose = poseStack;
		out = collector;
		frame = frameSeconds;
		pendingClick = null;
		pendingTooltip = null;
		drawing = "";
		mouseX = mouseY = -1;
		pose.pushPose();
		pose.scale(1 / scale, -1 / scale, 1 / scale);
		pose.translate(-width / 2, -height / 2, 0);
		if (!mouse) return;
		org.joml.Matrix4f back = new org.joml.Matrix4f(pose.last().pose()).invert();
		org.joml.Vector3f eye = back.transformPosition(new org.joml.Vector3f()), way = back.transformDirection(view.transformDirection(new org.joml.Vector3f(rayX, rayY, -1)));
		if (Math.abs(way.z) < 1e-6F) return;
		float t = -eye.z / way.z, x = eye.x + way.x * t, y = eye.y + way.y * t;
		if (t < 0 || x < 0 || y < 0 || x > width || y > height) return;
		mouseX = x;
		mouseY = y;
	}

	private void aim(double reach) {
		mouseX = -1;
		mouseY = -1;
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.screen() != null || reach <= 0) return;
		Vec3 eye = client.player.getEyePosition();
		Vec3 look = client.player.getViewVector(1);
		double rad = Math.toRadians(yaw);
		Vec3 normal = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
		Vec3 right = new Vec3(Math.cos(rad), 0, Math.sin(rad));
		double facing = look.dot(normal);
		if (facing >= -1e-3) return;
		double t = center.subtract(eye).dot(normal) / facing;
		if (t < 0 || t > reach) return;
		Vec3 hit = eye.add(look.scale(t)).subtract(center);
		float x = (float) (hit.dot(right) * scale + width / 2);
		float y = (float) (-hit.y * scale + height / 2);
		if (x < 0 || y < 0 || x > width || y > height) return;
		mouseX = x;
		mouseY = y;
	}

	public void end() {
		pose.popPose();
		boolean changed = !drawing.equals(hovered);
		hovered = drawing;
		click = pendingClick;
		tooltip = pendingTooltip;
		if (changed && !hovered.isEmpty()) UiSounds.hover();
	}

	/** True while the crosshair rests on something clickable. */
	public boolean wantsClick() {
		return click != null;
	}

	public float mouseX() {
		return mouseX;
	}

	public float mouseY() {
		return mouseY;
	}

	public boolean aimed() {
		return mouseX >= 0;
	}

	public void click(int direction) {
		if (click != null) click.run(direction);
	}

	public List<Component> tooltip() {
		return tooltip;
	}

	/** Declares a widget and returns its hover animation from 0 to 1. */
	public float widget(String id, float x, float y, float w, float h, Click action, Component... tip) {
		boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
		if (over) {
			drawing = id;
			pendingClick = action;
			pendingTooltip = tip.length == 0 ? null : List.of(tip);
		}
		float value = hover.getOrDefault(id, 0F);
		value = Math.clamp(value + (over ? 1 : -1) * frame * 8, 0, 1);
		hover.put(id, value);
		return Style.easeOut(value);
	}

	// ---- drawing

	public void rect(float x, float y, float w, float h, int color, int layer) {
		pose.pushPose();
		pose.translate(0, 0, layer * gap * scale);
		out.order(layer).submitTextBackground(pose, x, y, x + w, y + h, color, Font.DisplayMode.NORMAL, LightCoordsUtil.FULL_BRIGHT);
		pose.popPose();
	}

	public void frame(float x, float y, float w, float h, float t, int color, int layer) {
		rect(x, y, w, t, color, layer);
		rect(x, y + h - t, w, t, color, layer);
		rect(x, y + t, t, h - 2 * t, color, layer);
		rect(x + w - t, y + t, t, h - 2 * t, color, layer);
	}

	/** Card with an outline that starts to glow while hovered. */
	public void card(float x, float y, float w, float h, float hover, int accent) {
		rect(x, y, w, h, Style.mix(Style.CARD, Style.CARD_HOVER, hover), 1);
		frame(x, y, w, h, 0.8F, Style.mix(Style.LINE, accent, hover), 2);
	}

	public void text(Component text, float x, float y, float size, int color, int layer) {
		pose.pushPose();
		pose.translate(x, y, layer * gap * scale);
		pose.scale(size, size, 1);
		out.order(layer).submitText(pose, 0, 0, text.getVisualOrderText(), false, Font.DisplayMode.POLYGON_OFFSET,
				LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
		pose.popPose();
	}

	/** A line that has already been laid out. */
	public void line(net.minecraft.util.FormattedCharSequence text, float x, float y, float size, int color, int layer) {
		pose.pushPose();
		pose.translate(x, y, layer * gap * scale);
		pose.scale(size, size, 1);
		out.order(layer).submitText(pose, 0, 0, text, false, Font.DisplayMode.POLYGON_OFFSET, LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
		pose.popPose();
	}

	/** Takes the whole surface to another place. */
	public void move(Vec3 to) {
		center = to;
	}

	public void centered(Component text, float x, float y, float size, int color, int layer) {
		text(text, x - font().width(text) * size / 2, y, size, color, layer);
	}

	public void right(Component text, float x, float y, float size, int color, int layer) {
		text(text, x - font().width(text) * size, y, size, color, layer);
	}

	/** Shrinks long text, for example German labels, instead of letting it run over. */
	public void fitted(Component text, float x, float y, float size, float maxWidth, int color, int layer) {
		text(text, x, y + (size - fit(text, size, maxWidth)) * 4, fit(text, size, maxWidth), color, layer);
	}

	public void fittedCentered(Component text, float x, float y, float size, float maxWidth, int color, int layer) {
		float s = fit(text, size, maxWidth);
		centered(text, x, y + (size - s) * 4, s, color, layer);
	}

	public float fit(Component text, float size, float maxWidth) {
		return Math.min(size, maxWidth / Math.max(1, font().width(text)));
	}

	public void wrapped(FormattedText text, float x, float y, float size, float maxWidth, int color, int layer) {
		pose.pushPose();
		pose.translate(x, y, layer * gap * scale);
		pose.scale(size, size, 1);
		int line = 0;
		for (var part : font().split(text, (int) (maxWidth / size))) {
			out.order(layer).submitText(pose, 0, line * 10, part, false, Font.DisplayMode.POLYGON_OFFSET, LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
			line++;
		}
		pose.popPose();
	}

	/** Like {@link #wrapped}, but smaller letters if the text would become too high. */
	public void wrappedFit(FormattedText text, float x, float y, float size, float maxWidth, float maxHeight, int color, int layer) {
		while (size > 0.7F && font().split(text, (int) (maxWidth / size)).size() * 10 * size > maxHeight) size -= 0.05F;
		wrapped(text, x, y, size, maxWidth, color, layer);
	}

	/** Draws an item like in an inventory slot, centred on the given pixel. */
	public void item(ItemStack stack, float x, float y, float size, int layer) {
		if (stack.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, client.level, null, 0);
		pose.pushPose();
		pose.translate(x, y, (layer + 1) * gap * scale + size * 0.03F);
		pose.scale(size, -size, size * 0.05F);
		state.submit(pose, out, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	/** A part of any texture. u and v run from 0 to 1. */
	public void picture(Identifier texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int color, int layer) {
		pose.pushPose();
		pose.translate(0, 0, layer * gap * scale);
		out.order(layer).submitCustomGeometry(pose, net.minecraft.client.renderer.rendertype.RenderTypes.text(texture), (p, buffer) -> {
			buffer.addVertex(p, x, y, 0).setColor(color).setUv(u0, v0).setLight(LightCoordsUtil.FULL_BRIGHT);
			buffer.addVertex(p, x, y + h, 0).setColor(color).setUv(u0, v1).setLight(LightCoordsUtil.FULL_BRIGHT);
			buffer.addVertex(p, x + w, y + h, 0).setColor(color).setUv(u1, v1).setLight(LightCoordsUtil.FULL_BRIGHT);
			buffer.addVertex(p, x + w, y, 0).setColor(color).setUv(u1, v0).setLight(LightCoordsUtil.FULL_BRIGHT);
		});
		pose.popPose();
	}

	public void item(String id, float x, float y, float size, int layer) {
		item(stack(id), x, y, size, layer);
	}

	public static ItemStack stack(String id) {
		return ITEMS.computeIfAbsent(id, i -> {
			Identifier key = Identifier.parse(i);
			if (BuiltInRegistries.ITEM.containsKey(key)) return new ItemStack(BuiltInRegistries.ITEM.getValue(key));
			// Only a look, for something that is an ordinary item underneath.
			ItemStack stack = new ItemStack(net.minecraft.world.item.Items.BOW);
			stack.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, key);
			return stack;
		});
	}

	public static Font font() {
		return Minecraft.getInstance().font;
	}

	public SubmitNodeCollector out() {
		return out;
	}

	/** Blocks between two layers. */
	public float gap() {
		return gap;
	}

	/** Pixels per block. */
	public float scale() {
		return scale;
	}

	public PoseStack pose() {
		return pose;
	}
}
