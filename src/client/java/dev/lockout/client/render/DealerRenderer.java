package dev.lockout.client.render;

import dev.lockout.Lockout;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.WanderingTraderRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

/** Same bones as every trader, but a coat that has seen things. */
public final class DealerRenderer extends WanderingTraderRenderer {
	private static final Identifier SKIN = Lockout.id("textures/entity/dealer.png");

	public DealerRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public Identifier getTextureLocation(VillagerRenderState state) {
		return SKIN;
	}
}
