package me.bewf.luceat.client.sky;

public enum CloudMode {
	REAL_WORLD("Real world", "Clouds match your real weather."),
	IN_GAME("In game", "Clouds match the game weather."),
	CUSTOM("Pick your own", "Always your chosen cloud type.");

	private final String label;
	private final String note;

	CloudMode(String label, String note) {
		this.label = label;
		this.note = note;
	}

	public String label() {
		return label;
	}

	public String note() {
		return note;
	}
}
