package me.bewf.luceat.client.light;

import java.util.Arrays;

/**
 * Decides which pixels of a block texture give off light and what colour they are.
 * Works on one frame of ARGB pixels. Textures that are bright all over (glowstone, sea
 * lantern, froglights) emit everywhere; textures with a dark body and bright parts
 * (magma, lanterns, lit lamps, torches) emit only from the bright parts.
 */
public final class EmissionMask {
	private static final int MIN_ALPHA = 128;
	private static final float BODY_LUMA = 0.5F;
	private static final float MIN_CONTRAST = 0.12F;
	private static final float SATURATION_BOOST = 1.6F;

	private final float[] weight;
	private final float[] colour;

	private EmissionMask(float[] weight, float[] colour) {
		this.weight = weight;
		this.colour = colour;
	}

	public float weight(int x, int y, int width) {
		return weight[x + y * width];
	}

	public float[] weights() {
		return weight;
	}

	/** Light colour scaled so its strongest channel is 1, or null when nothing emits. */
	public float[] colour() {
		return colour;
	}

	public static EmissionMask of(int[] argb, int width, int height) {
		int count = width * height;
		float[] luma = new float[count];
		float[] saturation = new float[count];
		boolean[] solid = new boolean[count];
		float[] sorted = new float[count];
		int solidCount = 0;
		for (int i = 0; i < count; i++) {
			int pixel = argb[i];
			if ((pixel >>> 24) < MIN_ALPHA) {
				continue;
			}
			float red = ((pixel >> 16) & 0xFF) / 255.0F;
			float green = ((pixel >> 8) & 0xFF) / 255.0F;
			float blue = (pixel & 0xFF) / 255.0F;
			float max = Math.max(red, Math.max(green, blue));
			float min = Math.min(red, Math.min(green, blue));
			luma[i] = 0.299F * red + 0.587F * green + 0.114F * blue;
			saturation[i] = max <= 0.0F ? 0.0F : (max - min) / max;
			solid[i] = true;
			sorted[solidCount++] = luma[i];
		}
		float[] weight = new float[count];
		if (solidCount == 0) {
			return new EmissionMask(weight, null);
		}
		Arrays.sort(sorted, 0, solidCount);
		float low = sorted[(int) (solidCount * 0.05F)];
		float median = sorted[solidCount / 2];
		float high = sorted[Math.min(solidCount - 1, (int) (solidCount * 0.95F))];
		boolean body = median >= BODY_LUMA || high - median < MIN_CONTRAST;
		for (int i = 0; i < count; i++) {
			if (!solid[i]) {
				continue;
			}
			if (body) {
				weight[i] = 0.65F + 0.35F * smooth(low, high, luma[i]);
			} else {
				float contrast = high - median;
				float spread = smooth(median + 0.35F * contrast, median + 0.85F * contrast, luma[i]);
				weight[i] = spread * (0.75F + 0.25F * saturation[i]);
			}
		}
		return new EmissionMask(weight, colourOf(argb, weight, saturation, count));
	}

	private static float[] colourOf(int[] argb, float[] weight, float[] saturation, int count) {
		float red = 0.0F;
		float green = 0.0F;
		float blue = 0.0F;
		for (int i = 0; i < count; i++) {
			if (weight[i] <= 0.0F) {
				continue;
			}
			int pixel = argb[i];
			float r = ((pixel >> 16) & 0xFF) / 255.0F;
			float g = ((pixel >> 8) & 0xFF) / 255.0F;
			float b = (pixel & 0xFF) / 255.0F;
			float peak = Math.max(r, Math.max(g, b));
			float w = weight[i] * weight[i] * peak * (0.35F + saturation[i]);
			red += w * r;
			green += w * g;
			blue += w * b;
		}
		float peak = Math.max(red, Math.max(green, blue));
		if (peak <= 0.0F) {
			return null;
		}
		red /= peak;
		green /= peak;
		blue /= peak;
		float luma = 0.299F * red + 0.587F * green + 0.114F * blue;
		red = Math.max(0.02F, luma + (red - luma) * SATURATION_BOOST);
		green = Math.max(0.02F, luma + (green - luma) * SATURATION_BOOST);
		blue = Math.max(0.02F, luma + (blue - luma) * SATURATION_BOOST);
		float top = Math.max(red, Math.max(green, blue));
		red /= top;
		green /= top;
		blue /= top;
		// light that is close to pure yellow turns grey blocks olive green
		if (red >= green && green > blue && green - blue > 0.35F * (red - blue)) {
			blue = Math.max(blue, 0.2F * red);
			float orange = blue + 0.5F * (red - blue);
			if (green > orange) {
				green = orange + (green - orange) * 0.25F;
			}
		}
		return new float[]{red, green, blue};
	}

	private static float smooth(float from, float to, float value) {
		if (to <= from) {
			return value >= to ? 1.0F : 0.0F;
		}
		float t = Math.min(1.0F, Math.max(0.0F, (value - from) / (to - from)));
		return t * t * (3.0F - 2.0F * t);
	}
}
