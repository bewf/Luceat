package me.bewf.luceat.client.config;

public enum AntiAliasing {
	OFF(0.0F, 0.0F),
	FAST(0.22F, 0.0F),
	SMOOTH(0.12F, 0.35F);

	private final float blend;
	private final float sharpness;

	AntiAliasing(float blend, float sharpness) {
		this.blend = blend;
		this.sharpness = sharpness;
	}

	public float blend() {
		return blend;
	}

	public float sharpness() {
		return sharpness;
	}

	public int quality() {
		return ordinal() - 1;
	}
}
