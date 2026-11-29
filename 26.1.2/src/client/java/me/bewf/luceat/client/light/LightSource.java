package me.bewf.luceat.client.light;

public record LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed, boolean fire, long id, boolean noShadow, int vanilla, int shape) {
	public LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed, boolean fire, long id, boolean noShadow, int vanilla) {
		this(x, y, z, red, green, blue, radius, placed, fire, id, noShadow, vanilla, 0);
	}

	public LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed, boolean fire, long id, boolean noShadow) {
		this(x, y, z, red, green, blue, radius, placed, fire, id, noShadow, 0, 0);
	}

	public LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed, boolean fire, long id) {
		this(x, y, z, red, green, blue, radius, placed, fire, id, false, 0, 0);
	}

	public LightSource(double x, double y, double z, float red, float green, float blue, float radius) {
		this(x, y, z, red, green, blue, radius, false, false, 0L, false, 0, 0);
	}

	public LightSource(double x, double y, double z, float red, float green, float blue, float radius, boolean placed) {
		this(x, y, z, red, green, blue, radius, placed, false, 0L, false, 0, 0);
	}

	/** Items and blocks whose light is an open flame, whatever its colour (soul fire, copper fire). */
	public static boolean flameId(String path) {
		if (path.contains("sea_lantern") || path.contains("redstone_lamp")) {
			return false;
		}
		return path.contains("torch") || path.contains("lantern") || path.contains("campfire") || path.contains("candle") || path.equals("fire") || path.equals("soul_fire");
	}

	public static boolean warm(float red, float blue, float radius) {
		return radius >= 5.0F && red > blue + 0.35F;
	}
}
