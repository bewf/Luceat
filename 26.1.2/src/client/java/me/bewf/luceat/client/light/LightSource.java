package me.bewf.luceat.client.light;

public record LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed, float flicker, long id, boolean noShadow, int vanilla, int shape) {
	public LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed, float flicker, long id, boolean noShadow, int vanilla) {
		this(x, y, z, red, green, blue, radius, placed, flicker, id, noShadow, vanilla, 0);
	}

	public LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed, float flicker, long id, boolean noShadow) {
		this(x, y, z, red, green, blue, radius, placed, flicker, id, noShadow, 0, 0);
	}

	public LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed, float flicker, long id) {
		this(x, y, z, red, green, blue, radius, placed, flicker, id, false, 0, 0);
	}

	public LightSource(double x, double y, double z, float red, float green, float blue, float radius) {
		this(x, y, z, red, green, blue, radius, false, 0.0F, 0L, false, 0, 0);
	}

	public LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed) {
		this(x, y, z, red, green, blue, radius, placed, 0.0F, 0L, false, 0, 0);
	}

	/** Items and blocks whose light is an open flame, whatever its colour (soul fire, copper fire). */
	public static boolean flameId(String path) {
		if (path.contains("sea_lantern") || path.contains("redstone_lamp")) {
			return false;
		}
		return path.contains("torch") || path.contains("lantern") || path.contains("campfire") || path.contains("candle") || path.equals("fire") || path.equals("soul_fire");
	}

	/** How hard a source flickers: open flames fully, enclosed ones less, 0 for a steady glow. */
	public static float flickerOf(String path, boolean warm) {
		if (path.contains("redstone") || path.contains("glow") || path.contains("shroomlight") || path.contains("froglight") || path.equals("sea_lantern")) {
			return 0.0F;
		}
		boolean furnace = path.endsWith("furnace") || path.equals("smoker");
		if (!furnace && !warm && !flameId(path)) {
			return 0.0F;
		}
		if (path.contains("lantern") || path.contains("lava") || path.contains("magma")) {
			return 0.35F;
		}
		if (path.contains("candle")) {
			return 0.6F;
		}
		return furnace ? 0.5F : 1.0F;
	}

	public static boolean warm(float red, float blue, float radius) {
		return radius >= 5.0F && red > blue + 0.35F;
	}
}
