package me.bewf.luceat.client.gui.setting;

import java.util.List;

import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.gui.TextInput;
import me.bewf.luceat.client.sky.GeoSearch;

public final class LocationSetting extends Setting {
	public static final int BASE = 46;
	public static final int FIELD = 24;
	public static final int ITEM = 22;
	public static final int SHOWN = 6;
	private static final long IDLE_MILLIS = 400L;
	private static final String HINT = "Type at least two letters, or a postal code.";

	private final LuceatConfig config;
	private final TextInput input = new TextInput(48);
	private volatile List<GeoSearch.Place> results = List.of();
	private volatile String message = HINT;
	private volatile int latest;
	private volatile int version;
	private String lastText = "";
	private long changedAt;
	private boolean waiting;
	private boolean open;

	public LocationSetting(String section, String label, String help, LuceatConfig config) {
		super(section, label, help, Cost.NONE, false);
		this.config = config;
	}

	@Override
	public String describe() {
		if (!blocked().isEmpty()) {
			return super.describe();
		}
		return config.cloudAutoLocation ? "Uses your IP address to find where you are." : "Type a city or postal code.";
	}

	public TextInput input() {
		return input;
	}

	public boolean expanded() {
		return open || !config.cloudAutoLocation;
	}

	public boolean searching() {
		return expanded();
	}

	public boolean automatic() {
		return config.cloudAutoLocation && !open;
	}

	public List<GeoSearch.Place> results() {
		List<GeoSearch.Place> found = results;
		return found.size() > SHOWN ? found.subList(0, SHOWN) : found;
	}

	public String message() {
		return waiting ? "Searching..." : message;
	}

	public int version() {
		return version + (waiting ? 1 : 0) + (open ? 2 : 0);
	}

	public String placeName() {
		return config.cloudPlaceName;
	}

	public boolean hasPlace() {
		return !config.cloudAutoLocation && !config.cloudPlaceName.isEmpty();
	}

	@Override
	public int rowHeight() {
		if (!expanded()) {
			return BASE;
		}
		int rows = Math.max(1, results().size());
		return BASE + 6 + FIELD + 6 + rows * ITEM + 6;
	}

	public void tick() {
		if (!expanded()) {
			return;
		}
		if (!input.text().equals(lastText)) {
			lastText = input.text();
			changedAt = System.currentTimeMillis();
			waiting = true;
			version++;
		}
		if (waiting && System.currentTimeMillis() - changedAt > IDLE_MILLIS) {
			waiting = false;
			startSearch(lastText.trim());
		}
	}

	private void startSearch(String query) {
		int id = ++latest;
		if (query.length() < 2) {
			results = List.of();
			message = HINT;
			version++;
			return;
		}
		message = "Searching...";
		version++;
		GeoSearch.search(query, found -> {
			if (id == latest) {
				results = found;
				message = found.isEmpty() ? "No places found." : "";
				version++;
			}
		}, error -> {
			if (id == latest) {
				results = List.of();
				message = error;
				version++;
			}
		});
	}

	public void selectReal() {
		open = false;
		input.focus(false);
		config.cloudAutoLocation = true;
		LuceatConfig.save();
		version++;
	}

	public void selectSearch() {
		open = true;
		input.focus(true);
		version++;
	}

	public void pick(GeoSearch.Place place) {
		config.cloudAutoLocation = false;
		config.cloudLat = place.latitude();
		config.cloudLon = place.longitude();
		config.cloudPlaceName = place.label();
		LuceatConfig.save();
		input.focus(false);
		version++;
	}

	public void pickFirst() {
		List<GeoSearch.Place> found = results();
		if (!found.isEmpty()) {
			pick(found.get(0));
		}
	}

	@Override
	public String valueText() {
		return automatic() ? "Real life location" : "Search a place";
	}
}
