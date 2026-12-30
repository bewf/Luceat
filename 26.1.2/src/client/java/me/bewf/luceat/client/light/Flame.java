package me.bewf.luceat.client.light;

/**
 * Flame flicker: a mostly steady level with quick flashes above it. The same function is
 * implemented in TerrainShaderPatch (luceatFlame) for baked lights, so both must stay identical.
 */
public final class Flame {
	/** Brightness change at a full flash with the flicker slider at 1. */
	public static final float SWING = 0.45F;

	private Flame() {
	}

	public static float noise(float seconds, int seed) {
		return noise(seconds, seed, false);
	}

	/** The same flame repeating every three seconds, for the looping menu preview. */
	public static float looped(float seconds, int seed) {
		return noise(seconds, seed, true);
	}

	public static int seedByte(long key) {
		int top = (int) ((key * 0x9E3779B97F4A7C15L) >>> 56);
		return top == 0 ? 1 : top;
	}

	private static float noise(float seconds, int seed, boolean loop) {
		float n = 0.35F * layer(seconds * (7.0F / 3.0F), seed, loop ? 7 : 0)
			+ 0.35F * layer(seconds * (20.0F / 3.0F), seed * 31 + 7, loop ? 20 : 0)
			+ 0.3F * layer(seconds * 12.0F, seed * 131 + 13, loop ? 36 : 0);
		// flames jump up far more than they sag
		float shaped = n > 0.0F ? n * (0.6F + 1.8F * n) : n * 0.3F;
		return Math.max(-0.4F, Math.min(shaped - 0.11F, 1.0F));
	}

	private static float layer(float x, int seed, int wrap) {
		int slot = (int) Math.floor(x);
		float f = x - slot;
		float from = slotValue(wrap > 0 ? Math.floorMod(slot, wrap) : slot, seed);
		float to = slotValue(wrap > 0 ? Math.floorMod(slot + 1, wrap) : slot + 1, seed);
		return from + (to - from) * f * f * (3.0F - 2.0F * f);
	}

	private static float slotValue(int slot, int seed) {
		int x = slot * 0x9E3779B1 ^ seed * 0x85EBCA6B;
		x ^= x >>> 16;
		x *= 0x7FEB352D;
		x ^= x >>> 15;
		x *= 0x846CA68B;
		x ^= x >>> 16;
		return (x & 0xFFFFFFFFL) / 4294967295.0F * 2.0F - 1.0F;
	}
}
