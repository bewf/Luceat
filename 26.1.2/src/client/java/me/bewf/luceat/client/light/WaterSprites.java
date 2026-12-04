package me.bewf.luceat.client.light;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluids;

public final class WaterSprites {
	private static final float[] RECTS = new float[12];
	private static final Identifier PORTAL = Identifier.fromNamespaceAndPath("minecraft", "block/nether_portal");
	private static FluidStateModelSet source;
	private static TextureAtlasSprite portalSprite;

	private WaterSprites() {
	}

	public static float[] rects() {
		AbstractTexture found = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
		if (found instanceof TextureAtlas atlas) {
			TextureAtlasSprite sprite = atlas.getSprite(PORTAL);
			if (sprite != portalSprite) {
				portalSprite = sprite;
				fill(8, sprite);
			}
		}
		FluidStateModelSet set = Minecraft.getInstance().getModelManager().getFluidStateModelSet();
		if (set == null) {
			return RECTS;
		}
		if (set != source) {
			source = set;
			FluidModel model = set.get(Fluids.WATER.defaultFluidState());
			fill(0, model.stillMaterial().sprite());
			fill(4, model.flowingMaterial().sprite());
		}
		return RECTS;
	}

	private static void fill(int at, TextureAtlasSprite sprite) {
		float margin = 1.0E-4F;
		RECTS[at] = sprite.getU0() - margin;
		RECTS[at + 1] = sprite.getV0() - margin;
		RECTS[at + 2] = sprite.getU1() + margin;
		RECTS[at + 3] = sprite.getV1() + margin;
	}
}
