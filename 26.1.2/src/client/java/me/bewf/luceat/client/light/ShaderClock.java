package me.bewf.luceat.client.light;

public final class ShaderClock {
	private static final long START = System.nanoTime();
	private static final double WRAP = 1048576.0;

	private ShaderClock() {
	}

	public static float seconds() {
		return (float) ((System.nanoTime() - START) / 1.0E9 % WRAP);
	}
}
