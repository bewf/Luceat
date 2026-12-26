package me.bewf.luceat.client.config;

public enum ColorGrade {
	OFF(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F),
	NATURAL(0.42F, 0.20F, 0.04F, 0.05F, 0.030F, 0.20F),
	VIVID(0.55F, 0.40F, 0.06F, 0.07F, 0.040F, 0.12F);

	private final float contrast;
	private final float vibrance;
	private final float warmth;
	private final float coolness;
	private final float moonlight;
	private final float greenCut;

	ColorGrade(float contrast, float vibrance, float warmth, float coolness, float moonlight, float greenCut) {
		this.contrast = contrast;
		this.vibrance = vibrance;
		this.warmth = warmth;
		this.coolness = coolness;
		this.moonlight = moonlight;
		this.greenCut = greenCut;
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

	public float greenCut() {
		return greenCut;
	}
}
