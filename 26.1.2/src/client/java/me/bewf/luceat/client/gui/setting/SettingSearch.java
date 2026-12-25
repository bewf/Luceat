package me.bewf.luceat.client.gui.setting;

import java.util.Locale;
import java.util.Map;

final class SettingSearch {
	private static final Map<String, String> KEYWORDS = Map.ofEntries(
		Map.entry("Luceat", "mod enable disable on off master switch vanilla"),
		Map.entry("Light strength", "brightness intensity power dim bright gamma"),
		Map.entry("Brightness limit", "max maximum cap clamp white blowout overexposed"),
		Map.entry("Fade in daylight", "day sun noon sunlight"),
		Map.entry("Surface direction", "normal angle facing shading lambert diffuse"),
		Map.entry("Light bounce", "gi global illumination indirect ambient bounce shadow fill"),
		Map.entry("Light around corners", "spread flood propagation propagate leak gap compute"),
		Map.entry("Corner light strength", "spread flood propagation reach"),
		Map.entry("Shiny surfaces", "specular reflection reflect gloss shine metal polish pbr"),
		Map.entry("Wind sway", "wind leaves foliage grass plants vegetation sway wave animation movement flowers crops vines"),
		Map.entry("Plant push", "walk walking through grass flowers crops bend trample interaction touch collide player wind"),
		Map.entry("Sun glints", "specular sparkle glint highlight glare shine sand"),
		Map.entry("Portal depth", "nether end portal tunnel parallax swirl"),
		Map.entry("Ground fog", "mist haze fog atmosphere low"),
		Map.entry("Water style", "water waves ripples reflection river ocean sea shader flow caustics biome colour color tint blue clear"),
		Map.entry("Clear water", "underwater fog visibility clarity distance see ocean lake dive murky vision"),
		Map.entry("Colours from textures", "color colour tint hue resource pack texture"),
		Map.entry("Coloured candles", "color colour candle dye"),
		Map.entry("Glow on enchanted items", "enchant enchantment glint purple hand"),
		Map.entry("Bloom", "glow halo blur lens bright hdr"),
		Map.entry("Anti-aliasing", "taa temporal aa antialiasing anti alias aliasing smooth smoothing jaggies jagged edges shimmer flicker blur blurry sharpen sharpness ghosting msaa fxaa smaa fsaa dlss"),
		Map.entry("Colour grade", "color colour grading tone curve contrast saturation vibrance vibrant tonemap filter look night blue"),
		Map.entry("Sun shadows", "shadow sun daylight ground cast"),
		Map.entry("Entity shadows", "mob player body shadow cast"),
		Map.entry("Sun shadow strength", "darkness opacity intensity"),
		Map.entry("God rays", "godrays sunbeams beams light shafts volumetric fog underwater"),
		Map.entry("Beam dust", "motes particles specks sparkle god rays"),
		Map.entry("Water light patterns", "caustics caustic underwater floor ripples"),
		Map.entry("Shadows", "light shadow cast dynamic occlusion"),
		Map.entry("Shadow method", "ray raycast trace shadow map volume quality"),
		Map.entry("Shadow darkness", "opacity intensity strength"),
		Map.entry("Keep lights out of walls", "inside block stuck clip"),
		Map.entry("Soft edges", "blur penumbra smooth filter pcf softness"),
		Map.entry("Fences, panes, slabs and more", "fence pane glass slab stairs wall partial thin model"),
		Map.entry("Grass and flowers", "plant foliage vegetation shadow"),
		Map.entry("Leaves and holes", "leaf foliage tree trees transparent cutout alpha shadow"),
		Map.entry("Coloured glass", "stained glass tint color colour translucent"),
		Map.entry("Hole strength", "leaf leaves foliage density opacity trees"),
		Map.entry("Clouds", "cloud sky volumetric weather overcast cumulus stratus"),
		Map.entry("Cloud weather", "rain snow storm shade sun dim"),
		Map.entry("Fly-through", "elytra fall wake plane"),
		Map.entry("Cloud quality", "samples grain grainy noise steps"),
		Map.entry("Cloud mode", "weather real world live"),
		Map.entry("Cloud type", "cumulus stratus cirrus overcast storm nimbus altocumulus cirrocumulus nimbostratus cumulonimbus thunderstorm"),
		Map.entry("Weather location", "city place country region postal zip real life"),
		Map.entry("Location", "city place country"),
		Map.entry("Current weather", "forecast temperature cloud cover"),
		Map.entry("Placed lights", "torch lantern lamp glowstone block lights glow emissive"),
		Map.entry("Baked placed lights", "bake precompute background thread cache"),
		Map.entry("Light falloff", "attenuation distance radius decay"),
		Map.entry("Emissive glow", "emission lantern flame glow bright"),
		Map.entry("Placed light strength", "brightness intensity power"),
		Map.entry("Placed light reach", "range radius distance"),
		Map.entry("Directional light", "campfire cone shine direction"),
		Map.entry("Blocks from other mods", "modded mod compatibility compat"),
		Map.entry("Replace normal light", "vanilla minecraft lightmap block light"),
		Map.entry("Smallest light", "minimum min level threshold candle"),
		Map.entry("Your held lights", "hand held torch item offhand mainhand"),
		Map.entry("Other players", "multiplayer server hand held"),
		Map.entry("Mobs holding items", "mob zombie skeleton piglin"),
		Map.entry("Dropped items", "item entity ground drop"),
		Map.entry("Items in item frames", "frame glow wall"),
		Map.entry("Fire, glowing mobs and more", "blaze fireball magma creeper burning entity"),
		Map.entry("Light on mobs and items", "entity lit lighting mob player"),
		Map.entry("Light on particles", "particle smoke"),
		Map.entry("Held light height", "hand position offset"),
		Map.entry("Fire flicker", "torch flame flicker flickering"),
		Map.entry("Water puts out lights", "underwater extinguish torch"),
		Map.entry("Most lights at once", "limit max maximum count lag fps performance"),
		Map.entry("Join faraway lights", "merge cluster far distance"),
		Map.entry("Adaptive quality", "dynamic auto automatic fps frame rate lag drop scaling"),
		Map.entry("Light range", "distance radius render"),
		Map.entry("Lights with shadows", "shadowed count limit"),
		Map.entry("Shadow distance", "range far render"),
		Map.entry("Streamer mode", "hide privacy location ip"),
		Map.entry("When a shader pack is on", "iris optifine shaders shaderpack compat compatibility"),
		Map.entry("Update notices", "updates version new notification"),
		Map.entry("Skip buried lights", "inside underground cave hidden"),
		Map.entry("Hide lights behind blocks", "occlusion culling hidden"),
		Map.entry("Join crowded lights", "merge cluster group crowd"),
		Map.entry("Crowd size", "merge cluster group count"),
		Map.entry("Join lights past", "merge cluster distance"),
		Map.entry("Search time", "scan budget ms frame"),
		Map.entry("Light easing", "fade transition smooth pop"),
		Map.entry("Corner light steps", "spread flood iterations"),
		Map.entry("Rest corner light", "spread flood idle sleep"),
		Map.entry("Shadow map updates", "refresh rate update speed"),
		Map.entry("Lower quality below", "adaptive fps threshold"),
		Map.entry("Raise quality above", "adaptive fps threshold"),
		Map.entry("Lowest quality", "adaptive floor minimum"),
		Map.entry("Pause when it freezes", "hang stall stutter freeze crash safe"));

	private SettingSearch() {
	}

	static int score(Setting setting, String query) {
		String normal = normalise(query);
		if (normal.isEmpty()) {
			return 1;
		}
		String label = normalise(setting.label());
		String id = normalise(setting.id());
		String keys = normalise(KEYWORDS.getOrDefault(setting.id(), ""));
		String squashed = label.replace(" ", "") + " " + id.replace(" ", "");
		String section = normalise(setting.section());
		String help = normalise(setting.help());
		int total = 0;
		for (String token : normal.split(" ")) {
			int best = token(token, label, id, squashed, keys, section, help);
			if (best == 0) {
				return 0;
			}
			total += best;
		}
		return total;
	}

	private static int token(String token, String label, String id, String squashed, String keys, String section, String help) {
		boolean longEnough = token.length() >= 3;
		if (starts(label, token) || starts(id, token)) {
			return 100;
		}
		if (longEnough && (label.contains(token) || id.contains(token))) {
			return 80;
		}
		if (longEnough && squashed.contains(token)) {
			return 70;
		}
		if (starts(keys, token)) {
			return 60;
		}
		if (longEnough && keys.contains(token)) {
			return 45;
		}
		if (starts(section, token)) {
			return 30;
		}
		if (starts(help, token)) {
			return 20;
		}
		if (longEnough && help.contains(token)) {
			return 10;
		}
		if (token.length() >= 4 && near(token, label + " " + keys)) {
			return 15;
		}
		return 0;
	}

	private static boolean starts(String text, String token) {
		return text.startsWith(token) || text.contains(" " + token);
	}

	private static boolean near(String token, String words) {
		int allowed = token.length() <= 6 ? 1 : 2;
		for (String word : words.split(" ")) {
			if (word.length() >= 3 && word.charAt(0) == token.charAt(0) && Math.abs(word.length() - token.length()) <= allowed && distance(word, token) <= allowed) {
				return true;
			}
		}
		return false;
	}

	private static int distance(String a, String b) {
		int[] previous = new int[b.length() + 1];
		int[] current = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) {
			previous[j] = j;
		}
		for (int i = 1; i <= a.length(); i++) {
			current[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
			}
			int[] swap = previous;
			previous = current;
			current = swap;
		}
		return previous[b.length()];
	}

	private static String normalise(String text) {
		StringBuilder out = new StringBuilder(text.length());
		boolean gap = true;
		for (int i = 0; i < text.length(); i++) {
			char c = Character.toLowerCase(text.charAt(i));
			if (Character.isLetterOrDigit(c)) {
				out.append(c);
				gap = false;
			} else if (!gap) {
				out.append(' ');
				gap = true;
			}
		}
		int end = out.length();
		if (end > 0 && out.charAt(end - 1) == ' ') {
			out.setLength(end - 1);
		}
		return out.toString().toLowerCase(Locale.ROOT);
	}
}
