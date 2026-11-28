package me.bewf.luceat.client.sky;

public enum CloudQuality {
	LOW(6, 1, 0),
	MEDIUM(10, 2, 1),
	HIGH(18, 3, 1);

	private final int steps;
	private final int taps;
	private final int detail;

	CloudQuality(int steps, int taps, int detail) {
		this.steps = steps;
		this.taps = taps;
		this.detail = detail;
	}

	public int steps() {
		return steps;
	}

	public int taps() {
		return taps;
	}

	public int detail() {
		return detail;
	}
}
