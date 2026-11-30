package me.bewf.luceat.client.light;

import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.multiplayer.ClientLevel;

/**
 * The wind everything shares: one direction that drifts slowly, stronger in rain and
 * storms, and a steady breeze in dimensions without a sky.
 */
public final class WindField {
	private static final float BASE_ANGLE = 0.5F;
	private static final float[] VALUES = new float[4];

	private WindField() {
	}

	/** strength, whether sky light gates it (1 or 0), direction x, direction z */
	public static float[] values(ClientLevel level, LuceatConfig config) {
		float strength = config.windSway;
		float gate = 1.0F;
		if (level != null && strength > 0.0F) {
			if (level.dimensionType().hasSkyLight()) {
				float weather = 1.0F + 0.9F * level.getRainLevel(1.0F) + 0.5F * level.getThunderLevel(1.0F);
				strength *= weather;
			} else {
				strength *= 0.45F;
				gate = 0.0F;
			}
		}
		double seconds = System.nanoTime() / 1.0E9;
		float angle = BASE_ANGLE + 0.12F * (float) Math.sin(seconds * 0.02);
		VALUES[0] = strength;
		VALUES[1] = gate;
		VALUES[2] = (float) Math.cos(angle);
		VALUES[3] = (float) Math.sin(angle);
		return VALUES;
	}
}
