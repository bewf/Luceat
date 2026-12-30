package me.bewf.luceat.client.gui.preview;

import me.bewf.luceat.client.light.Flame;

public record Light(double x, double y, double z, float radius, float red, float green, float blue, Source source, float flicker, boolean wet, boolean textured) {
	public enum Source {
		ALWAYS, HELD, ENCHANT, DROPPED, FRAME, NATURAL, PLACED, PLAYER, MOB
	}

	public static Light of(Source source, double x, double y, double z, float radius, float red, float green, float blue) {
		return new Light(x, y, z, radius, red, green, blue, source, 0.0F, false, false);
	}

	public boolean placed() {
		return source == Source.PLACED;
	}

	public Light asFire() {
		return asFire(1.0F);
	}

	public Light asFire(float strength) {
		return new Light(x, y, z, radius, red, green, blue, source, strength, wet, textured);
	}

	public Light flashed(float swing) {
		float gain = 1.0F + Flame.SWING * swing;
		float hot = 0.12F * Math.max(swing, 0.0F);
		return withColour(red * gain, green * (gain + hot), blue * gain);
	}

	public Light asWet() {
		return new Light(x, y, z, radius, red, green, blue, source, flicker, true, textured);
	}

	public Light asTextured() {
		return new Light(x, y, z, radius, red, green, blue, source, flicker, wet, true);
	}

	public Light at(double nx, double ny, double nz) {
		return new Light(nx, ny, nz, radius, red, green, blue, source, flicker, wet, textured);
	}

	public Light withRadius(float value) {
		return new Light(x, y, z, value, red, green, blue, source, flicker, wet, textured);
	}

	public Light withColour(float r, float g, float b) {
		return new Light(x, y, z, radius, r, g, b, source, flicker, wet, textured);
	}
}
