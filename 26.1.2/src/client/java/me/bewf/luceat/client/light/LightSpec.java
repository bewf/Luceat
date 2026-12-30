package me.bewf.luceat.client.light;

public record LightSpec(int level, float red, float green, float blue, boolean noShadow, float flicker) {
	public LightSpec(int level, float red, float green, float blue, boolean noShadow) {
		this(level, red, green, blue, noShadow, LightSource.warm(red, blue, level) ? 1.0F : 0.0F);
	}

	public LightSpec(int level, float red, float green, float blue) {
		this(level, red, green, blue, false);
	}
}
