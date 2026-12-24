package me.bewf.luceat.client.gui.setting;

import java.util.ArrayList;
import java.util.List;

import me.bewf.luceat.client.config.AntiAliasing;
import me.bewf.luceat.client.config.ColorGrade;
import me.bewf.luceat.client.config.BloomLevel;
import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.config.ShaderPackMode;
import me.bewf.luceat.client.config.ShadowQuality;
import me.bewf.luceat.client.light.LightSpecs;
import me.bewf.luceat.client.light.LightSpread;
import me.bewf.luceat.client.light.PlacedLights;
import me.bewf.luceat.client.shadow.ShadowVolume;
import me.bewf.luceat.client.sky.CloudMode;
import me.bewf.luceat.client.privacy.Streamer;
import me.bewf.luceat.client.sky.CloudType;
import me.bewf.luceat.client.sky.RealWeather;

public final class LuceatSettings {
	public static final String LIGHTING = "Lighting";
	public static final String SHADOWS = "Shadows";
	public static final String SKY = "Sky";
	public static final String PLACED = "Placed lights";
	public static final String SOURCES = "Light sources";
	public static final String PERFORMANCE = "Performance";
	public static final String GENERAL = "General";
	public static final String ADVANCED = "Advanced";

	private LuceatSettings() {
	}

	public static List<String> sections() {
		return List.of(GENERAL, LIGHTING, SHADOWS, SKY, PLACED, SOURCES, PERFORMANCE, ADVANCED);
	}

	public static List<Setting> create() {
		return create(LuceatConfig.get());
	}

	public static List<Setting> create(LuceatConfig c) {
		List<Setting> all = new ArrayList<>();

		all.add(new ToggleSetting(GENERAL, "Luceat",
			"Turns Luceat on or off. Off gives normal Minecraft lighting.",
			Cost.MEDIUM, false, () -> c.enabled, value -> c.enabled = value));

		all.add(new SliderSetting(LIGHTING, "Light strength",
			"Sets how bright lights are.",
			Cost.NONE, false, 0.0F, 3.0F, 0.05F, "x", () -> c.brightness, value -> c.brightness = value));
		all.add(new SliderSetting(LIGHTING, "Brightness limit",
			"Stops stacked lights from adding up to pure white.",
			Cost.NONE, false, 0.3F, 2.0F, 0.05F, "x", () -> c.maxBrightness, value -> c.maxBrightness = value));
		all.add(new SliderSetting(LIGHTING, "Fade in daylight",
			"Fades Luceat's light out in daylight.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.daylightFade, value -> c.daylightFade = value));
		all.add(new SliderSetting(LIGHTING, "Surface direction",
			"Sets how much more light a surface gets when it faces the light.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.directionalShading, value -> c.directionalShading = value));
		all.add(new SliderSetting(LIGHTING, "Light bounce",
			"Sets how much light shadows keep, as if it bounced off nearby blocks.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.lightBounce, value -> c.lightBounce = value));
		all.add(new ToggleSetting(LIGHTING, "Light around corners",
			"Spreads light around corners and through gaps. Needs OpenGL 4.3.",
			Cost.MEDIUM, false, () -> c.lightSpread, value -> c.lightSpread = value).blockedBy(LightSpread::blocker, LightSpread::shortBlocker, LightSpread::blockerDetail));
		all.add(new SliderSetting(LIGHTING, "Corner light strength",
			"Sets how strong light around corners is.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.spillStrength, value -> c.spillStrength = value).withTest());
		all.add(new SliderSetting(LIGHTING, "Shiny surfaces",
			"Sets how much polished blocks, metal and water catch the light, and how much block textures show relief under light.",
			Cost.LOW, true, 0.0F, 1.0F, 0.05F, "", () -> c.shine, value -> c.shine = value));
		all.add(new SliderSetting(LIGHTING, "Wind sway",
			"Plants, crops, leaves, vines, chains and hanging lanterns move with one shared wind. Stronger in rain and storms.",
			Cost.LOW, false, 0.0F, 2.0F, 0.05F, "", () -> c.windSway, value -> c.windSway = value));
		all.add(new ToggleSetting(LIGHTING, "Plant push",
			"Grass, ferns, flowers, crops and nearby leaves bend away from you when you walk through them.",
			Cost.NONE, false, () -> c.plantPush, value -> c.plantPush = value)
			.visibleWhen(() -> c.windSway > 0.0F));
		all.add(new ToggleSetting(LIGHTING, "Sun glints",
			"Shiny blocks and sand catch a highlight when the low sun is in front of you.",
			Cost.NONE, false, () -> c.sunGlint, value -> c.sunGlint = value).withTest());
		all.add(new SliderSetting(LIGHTING, "Portal depth",
			"Nether portals open onto a void with floating dust that shifts as you move, and portal particles drift into it. End portals look like a deep tunnel. Higher values push the layers further back. 0 keeps Minecraft's portals.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.portalDepth, value -> c.portalDepth = value));
		all.add(new SliderSetting(SKY, "Ground fog",
			"Adds a haze that hangs low over the ground, thickest near sea level and fading with height. It is stronger at sunrise, sunset and in rain, and is not drawn underground or underwater. 0 turns it off.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.groundFog, value -> c.groundFog = value));
		all.add(new SliderSetting(LIGHTING, "Water style",
			"Draws water as a moving surface with waves, sky reflections and sun glints in place of Minecraft's water texture. Sets how strong they are.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.waterStyle, value -> c.waterStyle = value));
		all.add(new SliderSetting(LIGHTING, "Clear water",
			"Pushes the fog under water further away, so you can see across a lake or along the sea floor. Higher values see further.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.waterClarity, value -> c.waterClarity = value));
		all.add(new ToggleSetting(LIGHTING, "Colours from textures",
			"Takes the glow colour from the item's texture, so a resource pack changes the colours too.",
			Cost.NONE, false, () -> c.textureColours, value -> {
				c.textureColours = value;
				LightSpecs.clearCache();
				PlacedLights.clear();
			}));
		all.add(new ToggleSetting(PLACED, "Coloured candles",
			"Candles burn in their dye colour instead of the usual warm flame.",
			Cost.NONE, false, () -> c.candleColours, value -> {
				c.candleColours = value;
				PlacedLights.clear();
			}));
		all.add(new ToggleSetting(LIGHTING, "Glow on enchanted items",
			"Gives enchanted items a faint purple glow in your hand.",
			Cost.LOW, false, () -> c.enchantGlow, value -> c.enchantGlow = value));

		all.add(new ChoiceSetting<>(LIGHTING, "Bloom",
			"Adds a soft glow around bright things such as the sun, lanterns and glowstone.",
			Cost.LOW, false, BloomLevel.values(), new String[]{"Off", "Low", "Medium", "High"}, () -> c.bloom, value -> c.bloom = value)
			.withNotes("No glow.", "A faint glow around the brightest things.", "A clear glow around bright things.", "A wide, strong glow."));

		all.add(new ChoiceSetting<>(LIGHTING, "Anti-aliasing",
			"Smooths jagged edges and the shimmer on distant trees, grass and fences.",
			Cost.LOW, false, AntiAliasing.values(), new String[]{"Off", "Fast", "Smooth"}, () -> c.antiAliasing, value -> c.antiAliasing = value)
			.withNotes("Edges stay as they are.", "Smooths edges over a few frames. Fast movement can look a little soft.", "Cleaner edges and a touch of sharpening. Costs a bit more."));

		all.add(new ChoiceSetting<>(LIGHTING, "Colour grade",
			"Adds contrast and richer colour to the whole picture, and a faint blue light in the dark on clear nights.",
			Cost.LOW, false, ColorGrade.values(), new String[]{"Off", "Natural", "Vivid"}, () -> c.colorGrade, value -> c.colorGrade = value)
			.withNotes("The picture is left as the game draws it.", "A little more contrast and colour. Shadows lean cool and highlights warm.", "Stronger contrast and richer colour."));

		all.add(new ToggleSetting(SHADOWS, "Sun shadows",
			"Lets trees, roofs and cliffs cast sun shadows on the ground near you.",
			Cost.HIGH, false, () -> c.sunShadows, value -> c.sunShadows = value));
		all.add(new ToggleSetting(SHADOWS, "Entity shadows",
			"Lets players and mobs cast sun shadows shaped like their bodies. Needs Sun shadows.",
			Cost.LOW, false, () -> c.entityShadows, value -> c.entityShadows = value));
		all.add(new SliderSetting(SHADOWS, "Sun shadow strength",
			"Sets how dark sun shadows are.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.sunShadowStrength, value -> c.sunShadowStrength = value));
		all.add(new ToggleSetting(SHADOWS, "Water light patterns",
			"Draws moving streaks of sunlight on the bottom of pools and the sea.",
			Cost.LOW, false, () -> c.caustics, value -> c.caustics = value));
		all.add(new ToggleSetting(SHADOWS, "Shadows",
			"Makes lights cast shadows, so light stops at blocks.",
			Cost.HIGH, false, () -> c.shadows, value -> c.shadows = value));
		all.add(new ChoiceSetting<>(SHADOWS, "Shadow method",
			"Sets how placed lights cast shadows.",
			Cost.MEDIUM, false, ShadowQuality.values(), new String[]{"Off", "Fast", "Fancy"}, () -> c.placedShadows, value -> c.placedShadows = value)
			.withNotes("Placed lights shine without shadows.", "Placed lights cast soft shadows from a stored copy of the blocks around them. Edges are about a block wide.", "The strongest lights near you cast sharp per-pixel shadows. The rest use the stored copy. Costs the most."));
		all.add(new SliderSetting(SHADOWS, "Shadow darkness",
			"Sets how dark shadows get.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.shadowStrength, value -> c.shadowStrength = value));
		all.add(new ToggleSetting(SHADOWS, "Keep lights out of walls",
			"Moves a light out of the wall it sits in, so the wall does not go dark.",
			Cost.LOW, false, () -> c.keepLightOutOfWalls, value -> c.keepLightOutOfWalls = value));
		all.add(new SliderSetting(SHADOWS, "Soft edges",
			"Blurs shadow edges. Higher is softer and slower.",
			Cost.MEDIUM, false, 0.0F, 1.0F, 0.05F, "", () -> c.shadowSoftness, value -> c.shadowSoftness = value));
		all.add(new ToggleSetting(SHADOWS, "Fences, panes, slabs and more",
			"Lets fences, bars, doors, stairs and slabs cast their real shape.",
			Cost.MEDIUM, true, () -> c.thinShadows, value -> c.thinShadows = value));
		all.add(new ToggleSetting(SHADOWS, "Grass and flowers",
			"Lets plants cast a soft shadow.",
			Cost.LOW, true, () -> c.plantShadows, value -> c.plantShadows = value));
		all.add(new ChoiceSetting<>(SHADOWS, "Leaves and holes",
			"Sets how leaves, grates and other blocks with holes block light.",
			Cost.MEDIUM, true, ShadowQuality.values(), new String[]{"Off", "Fast", "Fancy"}, () -> c.foliageShadows, value -> c.foliageShadows = value)
			.withNotes("Leaves and grates block light like solid blocks.", "Leaves and grates dim light by how see-through they are.", "Leaves and grates let light through their real holes."));
		all.add(new ToggleSetting(SHADOWS, "Coloured glass",
			"Tints light with the colour of the stained glass it passes through.",
			Cost.LOW, true, () -> c.glassTint, value -> c.glassTint = value));
		all.add(new SliderSetting(SHADOWS, "Hole strength",
			"Sets how solid leaves and grates count. Lower lets more light through.",
			Cost.NONE, true, 0.3F, 1.0F, 0.05F, "", () -> c.cutoutOpacity, value -> c.cutoutOpacity = value));

		all.add(new ToggleSetting(SKY, "Clouds",
			"Draws clouds with real thickness at their own heights. They are lit by the sun, shade themselves and fade into the haze with distance. Each pixel is traced through the cloud layer, so this costs some GPU time. Off uses Minecraft's clouds. Fast clouds are not changed.",
			Cost.MEDIUM, false, () -> c.luceatClouds, value -> c.luceatClouds = value));
		all.add(new ToggleSetting(SKY, "Cloud weather",
			"Rain stops when you climb above the cloud layer, and a cloud passing over the sun dims the daylight.",
			Cost.NONE, false, () -> c.cloudWeather, value -> c.cloudWeather = value).withTest()
			.visibleWhen(() -> c.luceatClouds));
		all.add(new ToggleSetting(SKY, "Fly-through",
			"Clouds part and swirl behind you when you fly or fall through them fast. It only runs while you move fast and are close to a cloud layer, so it costs nothing the rest of the time.",
			Cost.LOW, false, () -> c.cloudWake, value -> c.cloudWake = value)
			.visibleWhen(() -> c.luceatClouds));
		all.add(new ChoiceSetting<>(SKY, "Cloud quality",
			"Sets how many samples trace each pixel of cloud. Lower is faster and grainier.",
			Cost.MEDIUM, false, me.bewf.luceat.client.sky.CloudQuality.values(), new String[]{"Low", "Medium", "High"}, () -> c.cloudQuality, value -> c.cloudQuality = value)
			.withNotes("Fewest samples and no fine detail, so it looks grainy. Best for integrated graphics.", "A balance of speed and detail.", "The most samples for the cleanest, most detailed clouds.")
			.visibleWhen(() -> c.luceatClouds));
		all.add(new ChoiceSetting<>(SKY, "Cloud mode",
			"Sets what decides which kind of cloud is drawn.",
			Cost.NONE, false, CloudMode.values(), new String[]{"Real world", "In game", "Pick your own"}, () -> c.cloudMode, value -> c.cloudMode = value)
			.withNotes(CloudMode.REAL_WORLD.note() + " Fetched from Open-Meteo every ten minutes.", CloudMode.IN_GAME.note() + " Clear weather gives cumulus, rain gives nimbostratus, thunder gives storm.", CloudMode.CUSTOM.note())
			.visibleWhen(() -> c.luceatClouds));
		all.add(new CardSetting<>(SKY, "Cloud type",
			"Sets which kind of cloud is drawn.",
			CloudType.values(), new String[]{"Few", "Cumulus", "Stratus", "Cirrus", "Overcast", "Storm", "Altocumulus", "Cirrocumulus", "Nimbostratus", "Cumulonimbus"},
			new String[]{CloudType.FEW.note(), CloudType.CUMULUS.note(), CloudType.STRATUS.note(), CloudType.CIRRUS.note(), CloudType.OVERCAST.note(), CloudType.STORM.note(), CloudType.ALTOCUMULUS.note(), CloudType.CIRROCUMULUS.note(), CloudType.NIMBOSTRATUS.note(), CloudType.CUMULONIMBUS.note()},
			() -> c.cloudType, value -> c.cloudType = value)
			.visibleWhen(() -> c.luceatClouds && c.cloudMode == CloudMode.CUSTOM));
		all.add(new LocationSetting(SKY, "Weather location",
			"Sets where the real weather is taken from. Real life location uses your approximate location from your IP address, once per session. Search a place lets you look up a city, region, country or postal code; only the place you pick is used.", c)
			.visibleWhen(() -> c.luceatClouds && c.cloudMode == CloudMode.REAL_WORLD));
		all.add(new NoteSetting(SKY, "Location",
			"The place the weather is taken from.", () -> Streamer.active() ? Streamer.HIDDEN_TEXT : RealWeather.place().isEmpty() ? "Not loaded yet." : RealWeather.place())
			.withLink(() -> Streamer.active() ? "Disable" : "", Streamer::disable)
			.visibleWhen(() -> c.luceatClouds && c.cloudMode == CloudMode.REAL_WORLD));
		all.add(new NoteSetting(SKY, "Current weather",
			"The weather Luceat last fetched.", RealWeather::status)
			.visibleWhen(() -> c.luceatClouds && c.cloudMode == CloudMode.REAL_WORLD));

		all.add(new ToggleSetting(PLACED, "Placed lights",
			"Lights up the area around blocks that glow, in their own colour, with shadows.",
			Cost.HIGH, false, () -> c.placedLights, value -> {
				c.placedLights = value;
				ShadowVolume.reset();
			}));
		all.add(new ToggleSetting(PLACED, "Baked placed lights",
			"Works out far placed lights ahead of time on a background thread instead of live. Entities do not cast shadows from baked lights and shadow edges are about a block wide. Use Test to see whether it is faster on your machine.",
			Cost.NONE, false, () -> c.bakedLights, value -> c.bakedLights = value).withTest());
		all.add(new SliderSetting(PLACED, "Light falloff",
			"Sets how quickly light fades with distance. Higher keeps light close to each source and leaves darker gaps between lights. Lower spreads it out evenly.",
			Cost.NONE, false, 0.8F, 3.0F, 0.05F, "x", () -> c.lightFalloff, value -> c.lightFalloff = value));
		all.add(new SliderSetting(PLACED, "Emissive glow",
			"Sets how much the glowing parts of lanterns, torches, glowstone and similar blocks and items brighten and turn white.",
			Cost.NONE, false, 0.0F, 2.0F, 0.05F, "x", () -> c.emissiveGlow, value -> c.emissiveGlow = value).withTest());
		all.add(new SliderSetting(PLACED, "Placed light strength",
			"Sets how bright placed lights are.",
			Cost.NONE, false, 0.0F, 2.0F, 0.05F, "x", () -> c.placedStrength, value -> c.placedStrength = value));
		all.add(new SliderSetting(PLACED, "Placed light reach",
			"Sets how far placed light travels before it fades.",
			Cost.LOW, false, 0.8F, 1.6F, 0.05F, "x", () -> c.placedReach, value -> {
				c.placedReach = value;
				ShadowVolume.reset();
			}));
		all.add(new ToggleSetting(PLACED, "Directional light",
			"Lights with a body, like a campfire, shine from where light can escape instead of evenly from one point.",
			Cost.NONE, false, () -> c.directionalLights, value -> c.directionalLights = value).withTest());
		all.add(new ToggleSetting(PLACED, "Blocks from other mods",
			"Gives glowing blocks from other mods a Luceat light, coloured from their texture.",
			Cost.LOW, false, () -> c.autoLights, value -> {
				c.autoLights = value;
				ShadowVolume.reset();
			}));
		all.add(new SliderSetting(PLACED, "Replace normal light",
			"Sets how much of Minecraft's block light Luceat replaces near its own lights.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.vanillaReplace, value -> c.vanillaReplace = value).withTest());
		all.add(new SliderSetting(PLACED, "Smallest light",
			"Skips light blocks dimmer than this, like candles and small buds.",
			Cost.LOW, false, 1.0F, 15.0F, 1.0F, "", () -> c.placedMinLevel, value -> {
				c.placedMinLevel = Math.round(value);
				ShadowVolume.reset();
			}));

		all.add(new ToggleSetting(SOURCES, "Your held lights",
			"Lights the world around you with the items in your hands.",
			Cost.LOW, false, () -> c.heldLights, value -> c.heldLights = value));
		all.add(new ToggleSetting(SOURCES, "Other players",
			"Lights the world around other players with the items they hold.",
			Cost.LOW, false, () -> c.otherPlayers, value -> c.otherPlayers = value));
		all.add(new ToggleSetting(SOURCES, "Mobs holding items",
			"Lets mobs that hold a light give it off.",
			Cost.LOW, false, () -> c.mobs, value -> c.mobs = value));
		all.add(new ToggleSetting(SOURCES, "Dropped items",
			"Lets items on the ground give off light.",
			Cost.LOW, false, () -> c.droppedItems, value -> c.droppedItems = value));
		all.add(new ToggleSetting(SOURCES, "Items in item frames",
			"Lets items in item frames give off light. Glow item frames give off a soft light of their own and make what they hold glow.",
			Cost.LOW, false, () -> c.itemFrames, value -> c.itemFrames = value));
		all.add(new ToggleSetting(SOURCES, "Fire, glowing mobs and more",
			"Lets blazes, burning mobs, allays, glow squid, magma cubes, fireballs, end crystals and similar mobs and objects give off light.",
			Cost.LOW, false, () -> c.naturalLights, value -> c.naturalLights = value));
		all.add(new ToggleSetting(SOURCES, "Light on mobs and items",
			"Lights up players, mobs and dropped items near a light.",
			Cost.NONE, false, () -> c.entityLights, value -> c.entityLights = value).withTest());
		all.add(new ToggleSetting(SOURCES, "Light on particles",
			"Lights up smoke, sparks and other particles near a light.",
			Cost.NONE, false, () -> c.particleLights, value -> c.particleLights = value).withTest());
		all.add(new SliderSetting(SOURCES, "Held light height",
			"Sets how high you hold a light. The light and the item in your hand move together, so a torch or lamp rises and drops with the slider. Applies to torches, lamps and any item that gives light.",
			Cost.NONE, false, 0.3F, 1.0F, 0.02F, "", () -> c.heldHeight, value -> c.heldHeight = value));
		all.add(new SliderSetting(SOURCES, "Fire flicker",
			"Sets how hard warm lights like torches flicker.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.flicker, value -> c.flicker = value).withTest());
		all.add(new ToggleSetting(SOURCES, "Water puts out lights",
			"Puts out torches, campfires and similar items under water.",
			Cost.NONE, false, () -> c.waterPutsOutLights, value -> c.waterPutsOutLights = value).withTest());

		all.add(new SliderSetting(PERFORMANCE, "Most lights at once",
			"Sets how many lights can be active at once. Each pixel only checks nearby lights.",
			Cost.LOW, false, 4.0F, 256.0F, 4.0F, "", () -> c.maxLights, value -> c.maxLights = Math.round(value)));
		all.add(new ToggleSetting(PERFORMANCE, "Join faraway lights",
			"Joins lights that are far from you and close together into one bigger light.",
			Cost.NONE, false, () -> c.mergeFarLights, value -> c.mergeFarLights = value).withTest());
		all.add(new ToggleSetting(PERFORMANCE, "Adaptive quality",
			"Eases shadows and bounce down when the frame rate drops, then brings them back.",
			Cost.NONE, false, () -> c.adaptiveQuality, value -> c.adaptiveQuality = value));
		all.add(new SliderSetting(PERFORMANCE, "Light range",
			"Sets how far Luceat looks for lights. Lights past it fade out.",
			Cost.LOW, false, 16.0F, 192.0F, 8.0F, " blocks", () -> c.lightRange, value -> c.lightRange = Math.round(value)));
		all.add(new SliderSetting(PERFORMANCE, "Lights with shadows",
			"Sets how many of the strongest lights get sharp shadows worked out per pixel. Placed lights follow the Shadow method setting.",
			Cost.HIGH, false, 0.0F, 12.0F, 1.0F, "", () -> c.shadowedLights, value -> c.shadowedLights = Math.round(value)));
		all.add(new SliderSetting(PERFORMANCE, "Shadow distance",
			"Fades shadows out past this distance. Lower is faster.",
			Cost.MEDIUM, false, 8.0F, 128.0F, 8.0F, " blocks", () -> c.shadowDistance, value -> c.shadowDistance = Math.round(value)));

		all.add(new ChoiceSetting<>(GENERAL, "Streamer mode",
			"Hides the place your weather is taken from while you stream or record.",
			Cost.NONE, false, Streamer.Mode.values(), new String[]{"Automatic", "On", "Off"}, () -> c.streamerMode, value -> c.streamerMode = value)
			.withNotes("Turns on while OBS, Streamlabs, XSplit or a similar program is running. Discord's own streamer mode is not read.", "Always hides the place.", "Never hides the place."));
		all.add(new ChoiceSetting<>(GENERAL, "When a shader pack is on",
			"Sets what Luceat does while a shader pack is on.",
			Cost.NONE, false, ShaderPackMode.values(), new String[]{"Disable", "Overwrite", "Compatible"}, () -> c.shaderPacks, value -> c.shaderPacks = value)
			.withNotes("Disable Luceat while a shader pack is on.", "Turn the shader pack off so Luceat's lighting shows.", "Keep the shader pack. Luceat lights held items, mobs, dropped items and particles with Minecraft's own light."));
		all.add(new ToggleSetting(GENERAL, "Update notices",
			"Checks Modrinth at startup and tells you in chat about new versions.",
			Cost.NONE, false, () -> c.updateChecker, value -> c.updateChecker = value));

		all.add(new ToggleSetting(ADVANCED, "Skip buried lights",
			"Ignores light blocks with no open side, like the inside of a lava lake. Saves a lot in the Nether.",
			Cost.NONE, false, () -> c.skipBuried, value -> {
				c.skipBuried = value;
				ShadowVolume.reset();
			}).withTest());
		all.add(new ToggleSetting(ADVANCED, "Hide lights behind blocks",
			"Shows a placed light only where the game's own light reaches. Stops lava glowing through the ground.",
			Cost.NONE, false, () -> c.hideBehindBlocks, value -> c.hideBehindBlocks = value).withTest());
		all.add(new ToggleSetting(ADVANCED, "Join crowded lights",
			"Turns lava lakes and walls of torches into a few strong lights instead of hundreds.",
			Cost.NONE, false, () -> c.clusterLights, value -> c.clusterLights = value).withTest());
		all.add(new SliderSetting(ADVANCED, "Crowd size",
			"Sets how many lights a 16 block chunk holds before they join.",
			Cost.LOW, false, 4.0F, 32.0F, 1.0F, "", () -> c.clusterSize, value -> c.clusterSize = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Join lights past",
			"Sets the distance where far lights start joining. Needs Join faraway lights.",
			Cost.LOW, false, 16.0F, 64.0F, 4.0F, " blocks", () -> c.joinBeyond, value -> c.joinBeyond = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Search time",
			"Sets the time per frame spent finding new light blocks. Lower is smoother but new lights show up later.",
			Cost.LOW, false, 0.1F, 3.0F, 0.1F, " ms", () -> c.scanBudget, value -> c.scanBudget = value));
		all.add(new SliderSetting(ADVANCED, "Light easing",
			"Sets how long lights fade in, fade out and change size.",
			Cost.NONE, false, 0.0F, 2.0F, 0.1F, "x", () -> c.lightEase, value -> c.lightEase = value));
		all.add(new SliderSetting(ADVANCED, "Corner light steps",
			"Sets how far corner light travels each frame. Lower is cheaper, higher fills rooms faster.",
			Cost.LOW, false, 1.0F, 4.0F, 1.0F, "", () -> c.spreadSteps, value -> c.spreadSteps = Math.round(value)));
		all.add(new ToggleSetting(ADVANCED, "Rest corner light",
			"Stops updating corner light while nothing moves.",
			Cost.NONE, false, () -> c.spreadRests, value -> c.spreadRests = value));
		all.add(new SliderSetting(ADVANCED, "Shadow map updates",
			"Sets how many 16 block pieces of the shadow map rebuild per frame. Higher catches up faster after you build.",
			Cost.LOW, false, 1.0F, 8.0F, 1.0F, "", () -> c.shadowUpdates, value -> c.shadowUpdates = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Lower quality below",
			"Lowers quality when the frame rate stays under this.",
			Cost.NONE, false, 20.0F, 90.0F, 1.0F, " fps", () -> c.slowBelowFps, value -> c.slowBelowFps = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Raise quality above",
			"Raises quality again when the frame rate stays over this.",
			Cost.NONE, false, 30.0F, 144.0F, 1.0F, " fps", () -> c.fastAboveFps, value -> c.fastAboveFps = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Lowest quality",
			"Sets the lowest quality adaptive quality can reach.",
			Cost.NONE, false, 0.3F, 1.0F, 0.05F, "", () -> c.lowestQuality, value -> c.lowestQuality = value));
		all.add(new ToggleSetting(ADVANCED, "Pause when it freezes",
			"Pauses lights if the game stays under 4 fps for several seconds. Run /luceat resume to turn them back on.",
			Cost.NONE, false, () -> c.pauseOnFreeze, value -> c.pauseOnFreeze = value));
		word(all);
		return all;
	}

	private static void word(List<Setting> all) {
		String[][] table = {
			{"Luceat", "Luceat", "Dynamic lights, shadows and placed lights. Off gives normal Minecraft lighting."},
			{"Light strength", "Light Strength", "How bright every light is."},
			{"Brightness limit", "Brightness Cap", "The brightest a spot can get when lights stack up."},
			{"Fade in daylight", "Daylight Fade", "How much Luceat's light fades out in daylight."},
			{"Surface direction", "Surface Shading", "How much more light a surface gets when it faces the light."},
			{"Light bounce", "Light Bounce", "How much light shadows keep, as if it bounced off nearby blocks."},
			{"Light around corners", "Corner Light", "Light spreads around corners and through gaps."},
			{"Corner light strength", "Corner Strength", "How strong the light around corners is."},
			{"Shiny surfaces", "Shiny Surfaces", "How much shiny blocks like polished stone catch the light."},
			{"Wind sway", "Wind Sway", "Plants, crops, vines, chains and hanging lanterns move with one shared wind."},
			{"Plant push", "Plant Push", "Grass, ferns, flowers, crops and nearby leaves bend away from you when you walk through them."},
			{"Sun glints", "Sun Glints", "Shiny blocks and sand catch a highlight when the low sun is in front of you."},
			{"Portal depth", "Portal Depth", "Nether and End portals look like a deep tunnel that shifts as you move."},
			{"Water style", "Water Style", "Water gets moving ripples, sky reflections and sun glints instead of Minecraft's water texture."},
			{"Clear water", "Clear Water", "The fog under water sits much further back, so you can see across a lake or along the sea floor."},
			{"Colours from textures", "Texture Colours", "Lights take their colour from the texture, so resource packs change it."},
			{"Glow on enchanted items", "Enchant Glow", "Enchanted items in your hand give off a faint purple glow."},
			{"Clouds", "Clouds", "Draws fancy clouds with thick centres and soft edges. Fast clouds are not changed."},
			{"Bloom", "Bloom", "A soft glow around bright things like lanterns."},
			{"Anti-aliasing", "Anti-Aliasing", "Smooths jagged edges and shimmer on trees, grass and fences."},
			{"Sun shadows", "Sun Shadows", "Blocks cast sun shadows on the ground near you."},
			{"Entity shadows", "Entity Shadows", "Players and mobs cast sun shadows shaped like their bodies. Needs Sun shadows."},
			{"Sun shadow strength", "Sun Shadow Darkness", "How dark sun shadows are."},
			{"Water light patterns", "Water Patterns", "Moving streaks of sunlight show on the floor under water."},
			{"Shadows", "Light Shadows", "Blocks stop light, so lights cast shadows."},
			{"Shadow method", "Shadow Method", "How placed lights cast shadows."},
			{"Shadow darkness", "Shadow Darkness", "How dark shadows from lights get."},
			{"Keep lights out of walls", "Keep Out of Walls", "A light stuck inside a wall moves out, so the wall doesn't go dark."},
			{"Soft edges", "Soft Shadows", "How blurry shadow edges are. Higher looks softer and costs more."},
			{"Fences, panes, slabs and more", "Thin Block Shadows", "Thin blocks like fences cast their real shape."},
			{"Grass and flowers", "Plant Shadows", "Plants like grass cast soft shadows."},
			{"Leaves and holes", "Leaf Shadows", "How much leaves and other blocks with holes block light."},
			{"Coloured glass", "Stained Glass", "Light takes the colour of the stained glass it passes through."},
			{"Hole strength", "Leaf Density", "How solid leaves count. Lower lets more light through."},
			{"Placed lights", "Placed Lights", "Glowing blocks light up their surroundings in their own colour, with shadows."},
			{"Baked placed lights", "Baked Lights", "Works out placed lights ahead of time on a background thread. Faster with many lights, with shadow edges about a block wide."},
			{"Light falloff", "Light Falloff", "How quickly light fades with distance. Higher keeps light close to each source."},
			{"Emissive glow", "Emissive Glow", "How much glowing parts like lantern flames brighten and turn white."},
			{"Placed light strength", "Placed Strength", "How bright placed lights are."},
			{"Placed light reach", "Placed Reach", "How far placed light travels before it fades."},
			{"Directional light", "Directional Light", "Lights with a body, like a campfire, shine from where light can escape instead of evenly from one point."},
			{"Coloured candles", "Coloured Candles", "Candles burn in their dye colour instead of the usual warm flame."},
			{"Blocks from other mods", "Modded Blocks", "Glowing blocks from other mods get a Luceat light, coloured from their texture."},
			{"Replace normal light", "Replace Vanilla Light", "How much of Minecraft's block light Luceat replaces near its own lights."},
			{"Smallest light", "Minimum Level", "Skips lights dimmer than this level, like candles."},
			{"Your held lights", "Held Items", "Items in your hands light up the world around you."},
			{"Other players", "Other Players", "Items other players hold light up their surroundings."},
			{"Mobs holding items", "Mob Items", "Mobs holding a light item give it off."},
			{"Dropped items", "Dropped Items", "Items on the ground give off light."},
			{"Items in item frames", "Item Frames", "Items in item frames light up the wall around them. Glow item frames give off a soft light of their own."},
			{"Fire, glowing mobs and more", "Fire and Mobs", "Fire, fireballs and glowing mobs like blazes give off light."},
			{"Light on mobs and items", "Lit Entities", "Players, mobs and dropped items get lit by nearby lights."},
			{"Light on particles", "Lit Particles", "Particles like smoke get lit by nearby lights."},
			{"Held light height", "Held Light Height", "How high your held light sits on your body."},
			{"Fire flicker", "Flicker", "How hard warm lights like torches flicker."},
			{"Water puts out lights", "Water Puts Out Lights", "Fire-lit blocks like torches go out under water."},
			{"Most lights at once", "Light Limit", "The most lights active at once."},
			{"Join faraway lights", "Merge Far Lights", "Far away lights that sit close together join into one bigger light."},
			{"Adaptive quality", "Adaptive Quality", "Shadows and bounce ease down when your frame rate drops, then come back."},
			{"Light range", "Light Range", "How far Luceat looks for lights. Lights past it fade out."},
			{"Lights with shadows", "Shadowed Lights", "How many of the strongest lights get sharp shadows. Placed lights follow Shadow Method."},
			{"Shadow distance", "Shadow Distance", "Shadows fade out past this distance. Lower is faster."},
			{"When a shader pack is on", "Shader Pack Settings", "What Luceat does while a shader pack is on."},
			{"Update notices", "Update Notices", "Checks Modrinth when the game starts and posts in chat if there is a new version."},
			{"Skip buried lights", "Skip Buried Lights", "Ignores light blocks with no open side, like the inside of a lava lake."},
			{"Hide lights behind blocks", "Hide Behind Walls", "Placed lights show only where Minecraft's own light reaches. Stops lava glowing through the ground."},
			{"Join crowded lights", "Merge Crowds", "Crowds of lights, like a lava lake, become a few strong lights."},
			{"Crowd size", "Crowd Size", "How many lights a 16 block chunk holds before they join."},
			{"Join lights past", "Merge Distance", "How far away lights start joining. Needs Merge Far Lights."},
			{"Search time", "Search Time", "Time per frame spent finding new light blocks. Lower is smoother, but new lights show up later."},
			{"Light easing", "Fade Speed", "How long lights take to fade in, fade out and change size."},
			{"Corner light steps", "Spread Speed", "How far corner light travels each frame. Higher fills rooms faster and costs more."},
			{"Rest corner light", "Pause Corner Light", "Corner light stops updating while nothing moves."},
			{"Shadow map updates", "Shadow Refresh", "How many 16 block pieces of the shadow map rebuild each frame. Higher catches up faster after you build."},
			{"Lower quality below", "Drop Below", "Quality drops when your frame rate stays under this."},
			{"Raise quality above", "Recover Above", "Quality comes back when your frame rate stays over this."},
			{"Lowest quality", "Quality Floor", "The lowest quality adaptive quality can reach."},
			{"Pause when it freezes", "Freeze Guard", "Pauses Luceat if the game stays under 4 fps for several seconds. Run /luceat resume to turn it back on."},
		};
		for (String[] row : table) {
			for (Setting setting : all) {
				if (setting.id().equals(row[0])) {
					setting.text(row[1], row[2], null);
				}
			}
		}
	}
}
