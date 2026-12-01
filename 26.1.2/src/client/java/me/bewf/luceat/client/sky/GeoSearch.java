package me.bewf.luceat.client.sky;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import me.bewf.luceat.Luceat;

/**
 * Place search for the weather location, using Open-Meteo's geocoding service. The text
 * before the first comma is the search; anything after it (a region or a country) only
 * narrows the results, so "Toronto, Ontario" and "Toronto, Canada" both work.
 */
public final class GeoSearch {
	public record Place(String name, String region, String country, double latitude, double longitude) {
		public String label() {
			StringBuilder text = new StringBuilder(name);
			if (!region.isEmpty() && !region.equals(name)) {
				text.append(", ").append(region);
			}
			if (!country.isEmpty()) {
				text.append(", ").append(country);
			}
			return text.toString();
		}
	}

	private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
	private static final int SHOWN = 8;

	private GeoSearch() {
	}

	public static void search(String query, Consumer<List<Place>> done, Consumer<String> failed) {
		Thread worker = new Thread(() -> {
			try {
				done.accept(find(query));
			} catch (Exception error) {
				Luceat.LOGGER.warn("Luceat place search: {}", error.toString());
				failed.accept("Could not reach the place search.");
			}
		}, "Luceat place search");
		worker.setDaemon(true);
		worker.start();
	}

	private static List<Place> find(String query) throws Exception {
		String[] parts = query.split(",");
		String first = parts[0].trim();
		List<String> narrowing = new ArrayList<>();
		for (int i = 1; i < parts.length; i++) {
			String part = parts[i].trim().toLowerCase(Locale.ROOT);
			if (!part.isEmpty()) {
				narrowing.add(part);
			}
		}
		if (first.length() < 2) {
			return List.of();
		}
		String url = "https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(first, StandardCharsets.UTF_8)
			+ "&count=" + (narrowing.isEmpty() ? SHOWN : 40) + "&language=en&format=json";
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).header("User-Agent", "Luceat").GET().build();
		HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() != 200) {
			throw new IllegalStateException("HTTP " + response.statusCode());
		}
		JsonObject body = JsonParser.parseString(response.body()).getAsJsonObject();
		List<Place> places = new ArrayList<>();
		if (!body.has("results")) {
			return places;
		}
		JsonArray results = body.getAsJsonArray("results");
		for (JsonElement element : results) {
			JsonObject item = element.getAsJsonObject();
			String region = text(item, "admin1");
			String country = text(item, "country");
			String haystack = (region + " " + country + " " + text(item, "country_code")).toLowerCase(Locale.ROOT);
			boolean fits = true;
			for (String word : narrowing) {
				fits &= haystack.contains(word);
			}
			if (fits && item.has("latitude") && item.has("longitude")) {
				places.add(new Place(text(item, "name"), region, country, item.get("latitude").getAsDouble(), item.get("longitude").getAsDouble()));
			}
			if (places.size() >= SHOWN) {
				break;
			}
		}
		return places;
	}

	private static String text(JsonObject item, String key) {
		return item.has(key) && !item.get(key).isJsonNull() ? item.get(key).getAsString() : "";
	}
}
