package me.bewf.luceat.client.gui;

import java.util.List;

import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.sky.GeoSearch;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import org.lwjgl.glfw.GLFW;

/** Search box for the real-weather location: a place name, region, country or postal code. */
public final class LocationPicker extends Screen {
	private static final int WIDTH = 380;
	private static final int ROW = 22;
	private static final long IDLE_MILLIS = 400L;

	private final Screen parent;
	private final TextInput input = new TextInput(48);
	private volatile List<GeoSearch.Place> results = List.of();
	private volatile String message = "Type at least two letters, or a postal code.";
	private volatile int latest;
	private String lastText = "";
	private long changedAt;
	private boolean waiting;

	public LocationPicker(Screen parent) {
		super(Component.literal("Weather location"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		input.focus(true);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		LuceatConfig config = LuceatConfig.get();
		if (!config.cloudAutoLocation && config.cloudPlaceName.isEmpty()) {
			config.cloudAutoLocation = true;
			LuceatConfig.save();
		}
		this.minecraft.setScreen(parent);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
		extractBlurredBackground(graphics);
		graphics.fill(0, 0, this.width, this.height, 0x99080511);
	}

	private int left() {
		return (this.width - WIDTH) / 2;
	}

	private int top() {
		return Math.max(20, this.height / 6);
	}

	private int fieldBottom() {
		return top() + 62;
	}

	private int rowTop(int index) {
		return fieldBottom() + 8 + index * ROW;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
		if (!input.text().equals(lastText)) {
			lastText = input.text();
			changedAt = System.currentTimeMillis();
			waiting = true;
		}
		if (waiting && System.currentTimeMillis() - changedAt > IDLE_MILLIS) {
			waiting = false;
			startSearch(lastText.trim());
		}
		List<GeoSearch.Place> shown = results;
		int x0 = left();
		int y0 = top();
		int x1 = x0 + WIDTH;
		int rows = shown.size() + 1;
		int y1 = rowTop(rows) + 26;
		LuceatLook.roundOutlined(graphics, x0, y0, x1, y1, LuceatLook.WINDOW, LuceatLook.BORDER);
		LuceatFonts.draw(graphics, this.font, LuceatFonts.heading("Weather location"), x0 + 14, y0 + 12, LuceatLook.TEXT, false);
		LuceatFonts.draw(graphics, this.font, LuceatFonts.body("Search a city, region, country or postal code. Add a region after a comma to narrow it."), x0 + 14, y0 + 28, LuceatLook.MUTED, false);
		input.draw(graphics, this.font, x0 + 14, y0 + 40, x1 - 14, y0 + 62, "Toronto, Ontario  or  M5V 2T6");
		LuceatConfig config = LuceatConfig.get();
		drawRow(graphics, 0, "Real life location", "Uses your approximate location from your IP address", config.cloudAutoLocation, mouseX, mouseY);
		for (int i = 0; i < shown.size(); i++) {
			GeoSearch.Place place = shown.get(i);
			boolean current = !config.cloudAutoLocation && place.label().equals(config.cloudPlaceName);
			drawRow(graphics, i + 1, place.label(), "", current, mouseX, mouseY);
		}
		String note = shown.isEmpty() ? message : waiting ? "Searching..." : "";
		if (!note.isEmpty()) {
			LuceatFonts.draw(graphics, this.font, LuceatFonts.body(note), x0 + 14, rowTop(rows) + 6, LuceatLook.MUTED, false);
		}
		super.extractRenderState(graphics, mouseX, mouseY, partial);
	}

	private void drawRow(GuiGraphicsExtractor graphics, int index, String label, String detail, boolean current, int mouseX, int mouseY) {
		int x0 = left() + 10;
		int x1 = left() + WIDTH - 10;
		int y0 = rowTop(index);
		boolean hover = LuceatLook.inside(mouseX, mouseY, x0, y0, x1, y0 + ROW - 2);
		if (hover || current) {
			LuceatLook.round(graphics, x0, y0, x1, y0 + ROW - 2, hover ? LuceatLook.CARD_HOVER : LuceatLook.ACCENT_SOFT);
		}
		LuceatFonts.draw(graphics, this.font, LuceatFonts.body(label), x0 + 8, y0 + 6, current ? LuceatLook.ACCENT : LuceatLook.TEXT, false);
		if (!detail.isEmpty() && hover) {
			int width = LuceatFonts.width(this.font, LuceatFonts.body(detail));
			LuceatFonts.draw(graphics, this.font, LuceatFonts.body(detail), x1 - 8 - width, y0 + 6, LuceatLook.MUTED, false);
		}
	}

	private void startSearch(String query) {
		int id = ++latest;
		if (query.length() < 2) {
			results = List.of();
			message = "Type at least two letters, or a postal code.";
			return;
		}
		message = "Searching...";
		GeoSearch.search(query, found -> {
			if (id == latest) {
				results = found;
				message = found.isEmpty() ? "No places found." : "";
			}
		}, error -> {
			if (id == latest) {
				results = List.of();
				message = error;
			}
		});
	}

	private void useReal() {
		LuceatConfig config = LuceatConfig.get();
		config.cloudAutoLocation = true;
		LuceatConfig.save();
		this.minecraft.setScreen(parent);
	}

	private void use(GeoSearch.Place place) {
		LuceatConfig config = LuceatConfig.get();
		config.cloudAutoLocation = false;
		config.cloudLat = place.latitude();
		config.cloudLon = place.longitude();
		config.cloudPlaceName = place.label();
		LuceatConfig.save();
		this.minecraft.setScreen(parent);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != 0) {
			return super.mouseClicked(event, doubleClick);
		}
		double mx = event.x();
		double my = event.y();
		List<GeoSearch.Place> shown = results;
		int x0 = left();
		int x1 = x0 + WIDTH;
		if (!LuceatLook.inside(mx, my, x0, top(), x1, rowTop(shown.size() + 1) + 26)) {
			onClose();
			return true;
		}
		if (LuceatLook.inside(mx, my, x0 + 14, top() + 40, x1 - 14, top() + 62)) {
			input.mouseClicked(mx, my);
			input.focus(true);
			return true;
		}
		for (int i = 0; i <= shown.size(); i++) {
			if (LuceatLook.inside(mx, my, x0 + 10, rowTop(i), x1 - 10, rowTop(i) + ROW - 2)) {
				if (i == 0) {
					useReal();
				} else {
					use(shown.get(i - 1));
				}
				return true;
			}
		}
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		return input.charTyped(event) || super.charTyped(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape()) {
			onClose();
			return true;
		}
		int key = event.key();
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
			List<GeoSearch.Place> shown = results;
			if (!shown.isEmpty()) {
				use(shown.get(0));
			}
			return true;
		}
		return input.keyPressed(event) || super.keyPressed(event);
	}
}
