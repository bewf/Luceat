package me.bewf.luceat.client.light;

import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;

public final class SunLight {
	/** Sideways lean of the sun's path, so shadows do not line up with the block grid at midday. */
	public static final float LEAN = 0.22F;

	private SunLight() {
	}

	public static float[] values(ClientLevel level, float partialTick, LuceatConfig config) {
		float[] out = new float[8];
		if (level == null || level.dimension() != Level.OVERWORLD) {
			return out;
		}
		double day = level.getOverworldClockTime() / 24000.0 - 0.25;
		day -= Math.floor(day);
		double eased = 0.5 - Math.cos(day * Math.PI) / 2.0;
		double angle = (day + (eased - day) / 3.0) * 2.0 * Math.PI;
		float length = (float) Math.sqrt(1.0F + LEAN * LEAN);
		float x = (float) -Math.sin(angle) / length;
		float y = (float) Math.cos(angle) / length;
		float height = Math.max(0.0F, Math.min(1.0F, (y * length - 0.04F) / 0.2F));
		float power = height * height * (3.0F - 2.0F * height) * weather(level, partialTick);
		out[0] = x;
		out[1] = y;
		out[2] = LEAN / length;
		out[3] = power;
		out[4] = config.sunShadows ? config.sunShadowStrength : 0.0F;
		out[5] = Math.max(16.0F, Math.min(config.shadowDistance, me.bewf.luceat.client.shadow.SunCache.REACH_LIMIT));
		out[6] = config.caustics ? 1.0F : 0.0F;
		return out;
	}

	/** How much of the sun gets through rain and cloud. */
	public static float weather(ClientLevel level, float partialTick) {
		return Math.min(1.0F - 0.85F * level.getRainLevel(partialTick), me.bewf.luceat.client.sky.CloudSky.sunFactor());
	}
}
