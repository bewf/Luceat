package me.bewf.luceat.client.config;

public enum ColorGrade {
	OFF(0.0F, 0.0F, 0.0F, 0.0F, 0.0F),
	NATURAL(0.22F, 0.30F, 0.04F, 0.05F, 0.030F),
	VIVID(0.34F, 0.55F, 0.06F, 0.07F, 0.040F);

	private final float contrast;
	private final float vibrance;
	private final float warmth;
	private final float coolness;
	private final float moonlight;

	ColorGrade(float contrast, float vibrance, float warmth, float coolness, float moonlight) {
		this.contrast = contrast;
		this.vibrance = vibrance;
		this.warmth = warmth;
		this.coolness = coolness;
		this.moonlight = moonlight;
	}

	public float contrast() {
		return contrast;
	}

	public float vibrance() {
		return vibrance;
	}

	public float warmth() {
		return warmth;
	}

	public float coolness() {
		return coolness;
	}

	public float moonlight() {
		return moonlight;
	}
}
