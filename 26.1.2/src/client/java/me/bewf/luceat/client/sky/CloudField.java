package me.bewf.luceat.client.sky;

import java.io.IOException;
import java.io.InputStream;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

final class CloudField {
	private static final Identifier NOISE = Identifier.fromNamespaceAndPath("luceat", "textures/environment/cloud_noise.png");
	private static final int RED = 0;
	private static final int GREEN = 1;
	private static final int BLUE = 2;
	private static final int ALPHA = 3;
	private static float[] pixels;
	private static int size;
	private static boolean tried;
	private static double drift;

	private CloudField() {
	}

	static void reload() {
		pixels = null;
		tried = false;
	}

	static void drift(double morph) {
		drift = morph;
	}

	static boolean ready() {
		if (!tried) {
			tried = true;
			try (InputStream stream = Minecraft.getInstance().getResourceManager().open(NOISE); NativeImage image = NativeImage.read(stream)) {
				int width = image.getWidth();
				if (width == image.getHeight()) {
					float[] data = new float[width * width * 4];
					for (int y = 0; y < width; y++) {
						for (int x = 0; x < width; x++) {
							int argb = image.getPixel(x, y);
							int at = (y * width + x) * 4;
							data[at] = ((argb >> 16) & 255) / 255.0F;
							data[at + 1] = ((argb >> 8) & 255) / 255.0F;
							data[at + 2] = (argb & 255) / 255.0F;
							data[at + 3] = (argb >>> 24) / 255.0F;
						}
					}
					size = width;
					pixels = data;
				}
			} catch (IOException | RuntimeException ignored) {
			}
		}
		return pixels != null;
	}

	private static int wrap(int index) {
		return ((index % size) + size) % size;
	}

	private static float texel(int x, int y, int channel) {
		return pixels[(wrap(y) * size + wrap(x)) * 4 + channel];
	}

	private static float sample(double x, double z, double scale, int channel) {
		double u = x * scale / 720.0;
		double v = z * scale / 720.0;
		double px = (u - Math.floor(u)) * size - 0.5;
		double py = (v - Math.floor(v)) * size - 0.5;
		int x0 = (int) Math.floor(px);
		int y0 = (int) Math.floor(py);
		float fx = (float) (px - x0);
		float fy = (float) (py - y0);
		float top = texel(x0, y0, channel) * (1.0F - fx) + texel(x0 + 1, y0, channel) * fx;
		float bottom = texel(x0, y0 + 1, channel) * (1.0F - fx) + texel(x0 + 1, y0 + 1, channel) * fx;
		return top * (1.0F - fy) + bottom * fy;
	}

	private static float smooth(float from, float to, float value) {
		float t = Math.max(0.0F, Math.min(1.0F, (value - from) / (to - from)));
		return t * t * (3.0F - 2.0F * t);
	}

	private static float coverage(int form, double x, double z) {
		double dx = 0.6 * drift;
		double dz = -0.4 * drift;
		switch (form) {
			case 1:
				return 0.6F * sample(x, z, 2.0, RED) + 0.4F * sample(x + 17.0 + dx, z + 5.0 + dz, 5.0, RED);
			case 2: {
				float broad = 0.6F * sample(x, z, 1.0, RED) + 0.4F * sample(x + 17.0 + dx, z + 41.0 + dz, 2.0, RED);
				double qx = x + 14.0 * (sample(x + 3.0, z + 9.0, 2.0, RED) - 0.5);
				double qz = z + 14.0 * (sample(x + 9.0, z + 3.0, 2.0, RED) - 0.5);
				float puffs = 0.55F * sample(qx * 3.0, qz * 8.0, 1.0, RED) + 0.45F * sample(qx * 7.0 + 5.0, qz * 11.0 + 5.0, 1.0, RED);
				return broad * (0.25F + 0.95F * puffs);
			}
			case 3:
				return 0.72F * sample(x, z, 1.0, RED) + 0.28F * sample(x + 9.0 + dx, z + 23.0 + dz, 2.0, RED);
			case 4:
				return 0.5F * sample(x, z * 3.0, 1.0, RED) + 0.28F * sample(x * 2.0 + 4.0, z * 6.0 + 4.0, 1.0, RED) + 0.22F * sample(x * 3.0 + 9.0, z * 20.0 + 9.0, 1.0, ALPHA);
			default: {
				double qx = x + 16.0 * (sample(x, z, 1.0, RED) - 0.5);
				double qz = z + 16.0 * (sample(x, z, 1.0, GREEN) - 0.5);
				return 0.45F * sample(x, z, 1.0, RED) + 0.4F * sample(qx + 17.0 + dx, qz + 17.0 + dz, 2.0, RED) + 0.15F * sample(qx + 3.0 - dz, qz + 3.0 - dx, 4.0, RED);
			}
		}
	}

	static float lightPath(CloudType type, double x, double z, double heightAbove) {
		float flat = type.flat();
		float base = type.cut() > 0.0F ? type.cut() : 0.40F;
		float cutoff = base + (-0.25F - base) * flat;
		float edge = 0.3F + 0.25F * flat;
		float amount = smooth(cutoff, cutoff + edge, coverage(type.form(), x, z));
		if (amount <= 0.0F) {
			return 0.0F;
		}
		float slowX = sample(x, z, 1.0, GREEN);
		float slowY = sample(x, z, 1.0, BLUE);
		float growBase = 0.35F + 0.65F * smooth(0.2F, 0.8F, slowX);
		float grow = growBase + (1.0F - growBase) * flat;
		float bottom = type.depth() * (0.1F + (slowY - 0.5F) * 0.3F * (1.0F - 0.7F * flat));
		float top = bottom + type.depth() * grow * (0.25F + 0.75F * (float) Math.pow(amount, 0.75));
		float h = ((float) heightAbove - bottom) / Math.max(top - bottom, 1.0F);
		if (h < 0.0F || h > 1.0F) {
			return 0.0F;
		}
		return amount * smooth(0.0F, 0.14F, h) * (1.0F - smooth(0.5F, 1.0F, h));
	}
}
