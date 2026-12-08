package me.bewf.luceat.client.sky;

import me.bewf.luceat.client.compat.IrisCompat;
import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

public final class CloudSky {
	private static final int SAMPLES = 6;
	private static final double SIGMA = 0.045;
	private static final long FRESH = 500_000_000L;
	private static float rain = 1.0F;
	private static float sun = 1.0F;
	private static long sunStamp;
	private static long sunLast;
	private static boolean raw;

	private CloudSky() {
	}

	public static float rainFactor() {
		return raw ? 1.0F : rain;
	}

	public static float sunFactor() {
		return System.nanoTime() - sunStamp < FRESH ? sun : 1.0F;
	}

	public static float rawRain(ClientLevel level, float partial) {
		raw = true;
		try {
			return level.getRainLevel(partial);
		} finally {
			raw = false;
		}
	}

	public static float rawThunder(ClientLevel level, float partial) {
		raw = true;
		try {
			return level.getThunderLevel(partial);
		} finally {
			raw = false;
		}
	}

	static float[] curtain(ClientLevel level, LuceatConfig config) {
		float[] out = new float[2];
		if (level == null || !config.cloudWeather || IrisCompat.packOn()) {
			return out;
		}
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (player == null) {
			return out;
		}
		float amount = rawRain(level, 1.0F);
		if (amount <= 0.01F) {
			return out;
		}
		BlockPos at = player.blockPosition();
		out[0] = amount;
		out[1] = level.getBiome(at).value().getPrecipitationAt(at, level.getSeaLevel()) == Biome.Precipitation.SNOW ? 1.0F : 0.0F;
		return out;
	}

	static void frame(Vec3 camera, float cloudHeight) {
		LuceatConfig config = LuceatConfig.get();
		if (!config.enabled || !config.luceatClouds || !config.cloudWeather || IrisCompat.packOn()) {
			rain = 1.0F;
			return;
		}
		CloudType type = LuceatClouds.wanted();
		double base = cloudHeight + type.lift();
		double depth = type.depth() * 1.3;
		double t = Math.max(0.0, Math.min(1.0, (camera.y - base) / (depth * 0.7)));
		rain = (float) (1.0 - t * t * (3.0 - 2.0 * t));
	}

	static void sunShade(CloudType type, float sunX, float sunY, float sunZ, double fieldX, double fieldZ, double cameraY, float cloudHeight) {
		LuceatConfig config = LuceatConfig.get();
		long now = System.nanoTime();
		double seconds = Math.min((now - sunLast) / 1.0E9, 0.25);
		sunLast = now;
		float target = 1.0F;
		if (config.cloudWeather && sunY > 0.05F && CloudField.ready()) {
			double slab = type.depth() * 1.3;
			double base = cloudHeight + type.lift();
			double rise = Math.max(sunY, 0.12);
			double step = slab / SAMPLES;
			double thickness = 0.0;
			for (int i = 0; i < SAMPLES; i++) {
				double above = (i + 0.5) * step;
				double along = (base + above - cameraY) / sunY;
				if (along <= 0.0) {
					continue;
				}
				thickness += CloudField.lightPath(type, fieldX + sunX * along, fieldZ + sunZ * along, above);
			}
			double depthSum = thickness * 0.75 * (step / rise) * SIGMA;
			target = (float) (1.0 - 0.8 * (1.0 - Math.exp(-depthSum)));
		}
		sun += (target - sun) * (float) (1.0 - Math.exp(-seconds * 1.5));
		sunStamp = now;
	}
}
