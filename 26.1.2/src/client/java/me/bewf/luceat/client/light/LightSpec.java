package me.bewf.luceat.client.light;

public record LightSpec(int level, float red, float green, float blue, boolean noShadow, boolean flame) {
	public LightSpec(int level, float red, float green, float blue, boolean noShadow) {
		this(level, red, green, blue, noShadow, false);
	}

	public LightSpec(int level, float red, float green, float blue) {
		this(level, red, green, blue, false, false);
	}

	public boolean fire() {
		return flame || LightSource.warm(red, blue, level);
	}
}
