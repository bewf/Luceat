package me.bewf.luceat.client.gui.setting;

import java.util.function.Supplier;

public final class NoteSetting extends Setting {
	private final Supplier<String> text;
	private Supplier<String> link = () -> "";
	private Runnable onLink = () -> {
	};

	public NoteSetting(String section, String label, String help, Supplier<String> text) {
		super(section, label, help, Cost.NONE, false);
		this.text = text;
	}

	public NoteSetting withLink(Supplier<String> label, Runnable action) {
		this.link = label;
		this.onLink = action;
		return this;
	}

	@Override
	public int rowHeight() {
		return 30;
	}

	@Override
	public String valueText() {
		return text.get();
	}

	public String linkText() {
		return link.get();
	}

	public void runLink() {
		onLink.run();
	}
}
