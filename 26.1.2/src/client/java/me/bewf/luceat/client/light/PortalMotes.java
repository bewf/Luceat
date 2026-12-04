package me.bewf.luceat.client.light;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;

public final class PortalMotes {
	public static final int SLOTS = 48;
	private static final double LIFE = 6.0;
	private static final double[] X = new double[SLOTS];
	private static final double[] Y = new double[SLOTS];
	private static final double[] Z = new double[SLOTS];
	private static final float[] VELOCITY = new float[SLOTS * 3];
	private static final float[] SHADE = new float[SLOTS * 4];
	private static final long[] BORN = new long[SLOTS];
	private static final float[] OUT = new float[SLOTS * 8];
	private static int next;

	private PortalMotes() {
	}

	public static void add(double x, double y, double z, double vx, double vy, double vz, float size, float red, float green, float blue) {
		int slot = next;
		next = (next + 1) % SLOTS;
		X[slot] = x;
		Y[slot] = y;
		Z[slot] = z;
		VELOCITY[slot * 3] = (float) (vx * 0.5);
		VELOCITY[slot * 3 + 1] = (float) (vy * 0.5);
		VELOCITY[slot * 3 + 2] = (float) (vz * 0.5);
		SHADE[slot * 4] = red;
		SHADE[slot * 4 + 1] = green;
		SHADE[slot * 4 + 2] = blue;
		SHADE[slot * 4 + 3] = size;
		BORN[slot] = System.nanoTime();
	}

	public static float[] values(Vec3 camera, boolean enabled) {
		Arrays.fill(OUT, 0.0F);
		if (!enabled) {
			Arrays.fill(BORN, 0L);
			return OUT;
		}
		long now = System.nanoTime();
		for (int i = 0; i < SLOTS; i++) {
			if (BORN[i] == 0L) {
				continue;
			}
			double age = (now - BORN[i]) / 1.0E9;
			if (age > LIFE) {
				BORN[i] = 0L;
				continue;
			}
			float fade = (float) (1.0 - age / LIFE);
			OUT[i * 8] = (float) (X[i] + VELOCITY[i * 3] * age - camera.x);
			OUT[i * 8 + 1] = (float) (Y[i] + VELOCITY[i * 3 + 1] * age - camera.y);
			OUT[i * 8 + 2] = (float) (Z[i] + VELOCITY[i * 3 + 2] * age - camera.z);
			OUT[i * 8 + 3] = SHADE[i * 4 + 3];
			OUT[i * 8 + 4] = SHADE[i * 4] * fade;
			OUT[i * 8 + 5] = SHADE[i * 4 + 1] * fade;
			OUT[i * 8 + 6] = SHADE[i * 4 + 2] * fade;
		}
		return OUT;
	}
}
