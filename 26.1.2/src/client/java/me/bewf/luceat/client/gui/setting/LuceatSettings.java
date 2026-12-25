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
			"Sets how bright a light is.",
			Cost.NONE, false, 0.0F, 3.0F, 0.05F, "x", () -> c.brightness, value -> c.brightness = value));
		all.add(new SliderSetting(LIGHTING, "Brightness limit",
			"Limits how bright multiple lights can get.",
			Cost.NONE, false, 0.3F, 2.0F, 0.05F, "x", () -> c.maxBrightness, value -> c.maxBrightness = value));
		all.add(new SliderSetting(LIGHTING, "Fade in daylight",
			"Darkens Luceat's lights during the day.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.daylightFade, value -> c.daylightFade = value));
		all.add(new SliderSetting(LIGHTING, "Surface direction",
			"Surfaces facing a light get brighter.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.directionalShading, value -> c.directionalShading = value));
		all.add(new SliderSetting(LIGHTING, "Light bounce",
			"Light bounces into shadows.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.lightBounce, value -> c.lightBounce = value));
		all.add(new ToggleSetting(LIGHTING, "Light around corners",
			"Spreads light around corners and through gaps. Needs OpenGL 4.3.",
			Cost.MEDIUM, false, () -> c.lightSpread, value -> c.lightSpread = value).blockedBy(LightSpread::blocker, LightSpread::shortBlocker, LightSpread::blockerDetail));
		all.add(new SliderSetting(LIGHTING, "Corner light strength",
			"Sets the strength of corner lights.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.spillStrength, value -> c.spillStrength = value).withTest());
		all.add(new SliderSetting(LIGHTING, "Shiny surfaces",
			"Polished blocks like metal and water catch more light, and textures reflect more.",
			Cost.LOW, true, 0.0F, 1.0F, 0.05F, "", () -> c.shine, value -> c.shine = value));
		all.add(new SliderSetting(LIGHTING, "Wind sway",
			"Crops, plants and hanging blocks sway in a shared wind that is stronger in rain and storms.",
			Cost.LOW, false, 0.0F, 2.0F, 0.05F, "", () -> c.windSway, value -> c.windSway = value));
		all.add(new ToggleSetting(LIGHTING, "Plant push",
			"Grass, ferns, flowers, crops and nearby leaves bend away from you when you walk through them.",
			Cost.NONE, false, () -> c.plantPush, value -> c.plantPush = value)
			.visibleWhen(() -> c.windSway > 0.0F));
		all.add(new ToggleSetting(LIGHTING, "Sun glints",
			"Shiny blocks and sand catch a highlight when the low sun is in front of you.",
			Cost.NONE, false, () -> c.sunGlint, value -> c.sunGlint = value).withTest());
		all.add(new SliderSetting(LIGHTING, "Portal depth",
			"Nether portals look like an open void with floating dust, and end portals like a deep tunnel.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.portalDepth, value -> c.portalDepth = value));
		all.add(new SliderSetting(SKY, "Ground fog",
			"Adds low fog over the ground.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.groundFog, value -> c.groundFog = value));
		all.add(new SliderSetting(LIGHTING, "Water style",
			"Custom water with moving waves, reflections and sun glints.",
			Cost.LOW, false, 0.0F, 1.0F, 0.05F, "", () -> c.waterStyle, value -> c.waterStyle = value));
		all.add(new SliderSetting(LIGHTING, "Clear water",
			"See further under water.",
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
			.withNotes("No bloom.", "Faint bloom.", "Medium bloom.", "A very subtle glare effect."));

		all.add(new ChoiceSetting<>(LIGHTING, "Anti-aliasing",
			"Smooths jagged edges and the shimmer on distant trees, grass and fences.",
			Cost.LOW, false, AntiAliasing.values(), new String[]{"Off", "Fast", "Smooth"}, () -> c.antiAliasing, value -> c.antiAliasing = value)
			.withNotes("Vanilla edges.", "Smooths edges.", "Smooths and sharpens edges."));

		all.add(new ChoiceSetting<>(LIGHTING, "Colour grade",
			"Adds contrast and richer colour to the whole picture, and a faint blue light in the dark on clear nights.",
			Cost.LOW, false, ColorGrade.values(), new String[]{"Off", "Natural", "Vivid"}, () -> c.colorGrade, value -> c.colorGrade = value)
			.withNotes("Vanilla colours.", "A little more contrast and colour, with cooler shadows and warmer highlights.", "Strong contrast and more vivid colours."));

		all.add(new ToggleSetting(SHADOWS, "Sun shadows",
			"Lets trees, roofs and cliffs cast sun shadows on the ground near you.",
			Cost.HIGH, false, () -> c.sunShadows, value -> c.sunShadows = value));
		all.add(new ToggleSetting(SHADOWS, "Entity shadows",
			"Lets players and mobs cast sun shadows shaped like their bodies. Needs Sun shadows.",
			Cost.LOW, false, () -> c.entityShadows, value -> c.entityShadows = value));
		all.add(new SliderSetting(SHADOWS, "Sun shadow strength",
			"Sets how dark sun shadows are.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.sunShadowStrength, value -> c.sunShadowStrength = value));
		all.add(new SliderSetting(SHADOWS, "God rays",
			"Sunbeams through gaps. Needs Sun Shadows.",
			Cost.MEDIUM, false, 0.0F, 1.0F, 0.05F, "", () -> c.godRays, value -> c.godRays = value));
		all.add(new ToggleSetting(SHADOWS, "Beam dust",
			"Specks in sunbeams.",
			Cost.NONE, false, () -> c.rayDust, value -> c.rayDust = value)
			.visibleWhen(() -> c.godRays > 0.0F));
		all.add(new ToggleSetting(SHADOWS, "Water light patterns",
			"Draws moving streaks of sunlight on the bottom of pools and the sea.",
			Cost.LOW, false, () -> c.caustics, value -> c.caustics = value));
		all.add(new ToggleSetting(SHADOWS, "Shadows",
			"Makes lights cast shadows, so light stops at blocks.",
			Cost.HIGH, false, () -> c.shadows, value -> c.shadows = value));
		all.add(new ChoiceSetting<>(SHADOWS, "Shadow method",
			"Sets how placed lights cast shadows.",
			Cost.MEDIUM, false, ShadowQuality.values(), new String[]{"Off", "Fast", "Fancy"}, () -> c.placedShadows, value -> c.placedShadows = value)
			.withNotes("Placed lights without shadows.", "Soft shadows, with edges about a block wide.", "Accurate per pixel shadows for strong lights near you, the rest same as Fast."));
		all.add(new SliderSetting(SHADOWS, "Shadow darkness",
			"Sets how dark shadows are.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.shadowStrength, value -> c.shadowStrength = value));
		all.add(new ToggleSetting(SHADOWS, "Keep lights out of walls",
			"Moves a light out of the wall it sits in, so the wall does not go dark.",
			Cost.LOW, false, () -> c.keepLightOutOfWalls, value -> c.keepLightOutOfWalls = value));
		all.add(new SliderSetting(SHADOWS, "Soft edges",
			"Blurs shadow edges.",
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
			.withNotes("See-through blocks shade like solid blocks.", "See-through blocks only dim the light.", "Light passes through the holes in see-through blocks."));
		all.add(new ToggleSetting(SHADOWS, "Coloured glass",
			"Tints light with the colour of the stained glass it passes through.",
			Cost.LOW, true, () -> c.glassTint, value -> c.glassTint = value));
		all.add(new SliderSetting(SHADOWS, "Hole strength",
			"How much light see-through blocks stop.",
			Cost.NONE, true, 0.3F, 1.0F, 0.05F, "", () -> c.cutoutOpacity, value -> c.cutoutOpacity = value));

		all.add(new ToggleSetting(SKY, "Clouds",
			"Draws clouds with real thickness at their own heights. They are lit by the sun, shade themselves and fade into the haze with distance. Each pixel is traced through the cloud layer, so this costs some GPU time. Off uses Minecraft's clouds. Fast clouds are not changed.",
			Cost.MEDIUM, false, () -> c.luceatClouds, value -> c.luceatClouds = value));
		all.add(new ToggleSetting(SKY, "Cloud weather",
			"No rain above the clouds, and clouds dim sunlight.",
			Cost.NONE, false, () -> c.cloudWeather, value -> c.cloudWeather = value).withTest()
			.visibleWhen(() -> c.luceatClouds));
		all.add(new ToggleSetting(SKY, "Fly-through",
			"Clouds move when you fly through them fast.",
			Cost.LOW, false, () -> c.cloudWake, value -> c.cloudWake = value)
			.visibleWhen(() -> c.luceatClouds));
		all.add(new ChoiceSetting<>(SKY, "Cloud quality",
			"Sets how many samples trace each pixel of cloud. Lower is faster and grainier.",
			Cost.MEDIUM, false, me.bewf.luceat.client.sky.CloudQuality.values(), new String[]{"Low", "Medium", "High"}, () -> c.cloudQuality, value -> c.cloudQuality = value)
			.withNotes("For weaker computers.", "Balanced speed and detail.", "The most detail.")
			.visibleWhen(() -> c.luceatClouds));
		all.add(new ChoiceSetting<>(SKY, "Cloud mode",
			"Sets what decides which kind of cloud is drawn.",
			Cost.NONE, false, CloudMode.values(), new String[]{"Real world", "In game", "Pick your own"}, () -> c.cloudMode, value -> c.cloudMode = value)
			.withNotes(CloudMode.REAL_WORLD.note() + " Data from Open-Meteo.", CloudMode.IN_GAME.note(), CloudMode.CUSTOM.note())
			.visibleWhen(() -> c.luceatClouds));
		all.add(new CardSetting<>(SKY, "Cloud type",
			"Sets which kind of cloud is drawn.",
			CloudType.values(), new String[]{"Few", "Cumulus", "Stratus", "Cirrus", "Overcast", "Storm", "Altocumulus", "Cirrocumulus", "Nimbostratus", "Cumulonimbus"},
			new String[]{CloudType.FEW.note(), CloudType.CUMULUS.note(), CloudType.STRATUS.note(), CloudType.CIRRUS.note(), CloudType.OVERCAST.note(), CloudType.STORM.note(), CloudType.ALTOCUMULUS.note(), CloudType.CIRROCUMULUS.note(), CloudType.NIMBOSTRATUS.note(), CloudType.CUMULONIMBUS.note()},
			() -> c.cloudType, value -> c.cloudType = value)
			.visibleWhen(() -> c.luceatClouds && c.cloudMode == CloudMode.CUSTOM));
		all.add(new LocationSetting(SKY, "Weather location",
			"Where the weather comes from.", c)
			.visibleWhen(() -> c.luceatClouds && c.cloudMode == CloudMode.REAL_WORLD));
		all.add(new NoteSetting(SKY, "Location",
			"Where the weather comes from.", () -> Streamer.active() ? Streamer.HIDDEN_TEXT : RealWeather.place().isEmpty() ? "Not loaded yet." : RealWeather.place())
			.withLink(() -> Streamer.active() ? "Disable" : "", Streamer::disable)
			.visibleWhen(() -> c.luceatClouds && c.cloudMode == CloudMode.REAL_WORLD));
		all.add(new NoteSetting(SKY, "Current weather",
			"The latest weather.", RealWeather::status)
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
			"Higher keeps light closer to its source.",
			Cost.NONE, false, 0.8F, 3.0F, 0.05F, "x", () -> c.lightFalloff, value -> c.lightFalloff = value));
		all.add(new SliderSetting(PLACED, "Emissive glow",
			"Brightens the glowing parts of blocks and items.",
			Cost.NONE, false, 0.0F, 2.0F, 0.05F, "x", () -> c.emissiveGlow, value -> c.emissiveGlow = value).withTest());
		all.add(new SliderSetting(PLACED, "Placed light strength",
			"Sets how bright placed lights are.",
			Cost.NONE, false, 0.0F, 2.0F, 0.05F, "x", () -> c.placedStrength, value -> c.placedStrength = value));
		all.add(new SliderSetting(PLACED, "Placed light reach",
			"Sets how far placed light reaches.",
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
			"Sets how much vanilla block light Luceat replaces.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.vanillaReplace, value -> c.vanillaReplace = value).withTest());
		all.add(new SliderSetting(PLACED, "Smallest light",
			"Skips very dim light blocks.",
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
			"Sets how high you hold a light.",
			Cost.NONE, false, 0.3F, 1.0F, 0.02F, "", () -> c.heldHeight, value -> c.heldHeight = value));
		all.add(new SliderSetting(SOURCES, "Fire flicker",
			"Sets how much warm lights flicker.",
			Cost.NONE, false, 0.0F, 1.0F, 0.05F, "", () -> c.flicker, value -> c.flicker = value).withTest());
		all.add(new ToggleSetting(SOURCES, "Water puts out lights",
			"Puts out torches, campfires and similar items under water.",
			Cost.NONE, false, () -> c.waterPutsOutLights, value -> c.waterPutsOutLights = value).withTest());

		all.add(new SliderSetting(PERFORMANCE, "Most lights at once",
			"Sets how many lights can be on at once.",
			Cost.LOW, false, 4.0F, 256.0F, 4.0F, "", () -> c.maxLights, value -> c.maxLights = Math.round(value)));
		all.add(new ToggleSetting(PERFORMANCE, "Join faraway lights",
			"Joins lights that are far from you and close together into one bigger light.",
			Cost.NONE, false, () -> c.mergeFarLights, value -> c.mergeFarLights = value).withTest());
		all.add(new ToggleSetting(PERFORMANCE, "Adaptive quality",
			"Eases shadows and bounce down when the frame rate drops, then brings them back.",
			Cost.NONE, false, () -> c.adaptiveQuality, value -> c.adaptiveQuality = value));
		all.add(new SliderSetting(PERFORMANCE, "Light range",
			"Sets how far away lights are used.",
			Cost.LOW, false, 16.0F, 192.0F, 8.0F, " blocks", () -> c.lightRange, value -> c.lightRange = Math.round(value)));
		all.add(new SliderSetting(PERFORMANCE, "Lights with shadows",
			"Sets how many lights get sharp shadows.",
			Cost.HIGH, false, 0.0F, 12.0F, 1.0F, "", () -> c.shadowedLights, value -> c.shadowedLights = Math.round(value)));
		all.add(new SliderSetting(PERFORMANCE, "Shadow distance",
			"Hides shadows past this distance.",
			Cost.MEDIUM, false, 8.0F, 128.0F, 8.0F, " blocks", () -> c.shadowDistance, value -> c.shadowDistance = Math.round(value)));

		all.add(new ChoiceSetting<>(GENERAL, "Streamer mode",
			"Hides the place your weather is taken from while you stream or record.",
			Cost.NONE, false, Streamer.Mode.values(), new String[]{"Automatic", "On", "Off"}, () -> c.streamerMode, value -> c.streamerMode = value)
			.withNotes("Hides your location while OBS, Streamlabs, XSplit or a similar program is running.", "Always hides your location.", "Never hides your location."));
		all.add(new ChoiceSetting<>(GENERAL, "When a shader pack is on",
			"Sets what Luceat does while a shader pack is on.",
			Cost.NONE, false, ShaderPackMode.values(), new String[]{"Disable", "Overwrite", "Compatible"}, () -> c.shaderPacks, value -> c.shaderPacks = value)
			.withNotes("Disable Luceat while a shader pack is on.", "Turns the shader pack off so Luceat's lighting shows instead.", "Keeps your shader pack on and runs only the Luceat features that work with it."));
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
			"Sets how many lights a chunk holds before they join.",
			Cost.LOW, false, 4.0F, 32.0F, 1.0F, "", () -> c.clusterSize, value -> c.clusterSize = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Join lights past",
			"Sets how far away lights start joining.",
			Cost.LOW, false, 16.0F, 64.0F, 4.0F, " blocks", () -> c.joinBeyond, value -> c.joinBeyond = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Search time",
			"Sets the time per frame spent finding new lights.",
			Cost.LOW, false, 0.1F, 3.0F, 0.1F, " ms", () -> c.scanBudget, value -> c.scanBudget = value));
		all.add(new SliderSetting(ADVANCED, "Light easing",
			"Sets how fast lights fade in and out.",
			Cost.NONE, false, 0.0F, 2.0F, 0.1F, "x", () -> c.lightEase, value -> c.lightEase = value));
		all.add(new SliderSetting(ADVANCED, "Corner light steps",
			"Sets how fast corner light spreads.",
			Cost.LOW, false, 1.0F, 4.0F, 1.0F, "", () -> c.spreadSteps, value -> c.spreadSteps = Math.round(value)));
		all.add(new ToggleSetting(ADVANCED, "Rest corner light",
			"Stops updating corner light while nothing moves.",
			Cost.NONE, false, () -> c.spreadRests, value -> c.spreadRests = value));
		all.add(new SliderSetting(ADVANCED, "Shadow map updates",
			"Sets how fast shadows update after building.",
			Cost.LOW, false, 1.0F, 8.0F, 1.0F, "", () -> c.shadowUpdates, value -> c.shadowUpdates = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Lower quality below",
			"Lowers quality under this FPS.",
			Cost.NONE, false, 20.0F, 90.0F, 1.0F, " fps", () -> c.slowBelowFps, value -> c.slowBelowFps = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Raise quality above",
			"Raises quality above this FPS.",
			Cost.NONE, false, 30.0F, 144.0F, 1.0F, " fps", () -> c.fastAboveFps, value -> c.fastAboveFps = Math.round(value)));
		all.add(new SliderSetting(ADVANCED, "Lowest quality",
			"Sets the lowest quality allowed.",
			Cost.NONE, false, 0.3F, 1.0F, 0.05F, "", () -> c.lowestQuality, value -> c.lowestQuality = value));
		all.add(new ToggleSetting(ADVANCED, "Pause when it freezes",
			"Pauses lights if the game stays under 4 fps for several seconds. Run /luceat resume to turn them back on.",
			Cost.NONE, false, () -> c.pauseOnFreeze, value -> c.pauseOnFreeze = value));
		word(all);
		return all;
	}

	private static void word(List<Setting> all) {
		String[][] table = {
			{"Luceat", "Luceat", "Enable or disable Luceat."},
			{"Light strength", "Light Strength", "How bright every light is."},
			{"Brightness limit", "Brightness Cap", "The brightest a spot can get when lights stack up."},
			{"Fade in daylight", "Daylight Fade", "How much Luceat's light fades out in daylight."},
			{"Surface direction", "Surface Shading", "How much more light a surface gets when it faces the light."},
			{"Light bounce", "Light Bounce", "How much light shadows keep, as if it bounced off nearby blocks."},
			{"Light around corners", "Corner Light", "Light spreads around corners and through gaps."},
			{"Corner light strength", "Corner Strength", "How strong the light around corners is."},
			{"Shiny surfaces", "Shiny Surfaces", "How much shiny blocks like polished stone catch the light."},
			{"Wind sway", "Wind Sway", "Plants, crops, vines, chains and hanging lanterns move with one shared wind."},
			{"Plant push", "Plant Push", "Grass, ferns, flowers, crops and leaves get pushed when you walk through them."},
			{"Sun glints", "Sun Glints", "Shiny blocks catch the sun at sunrise and sunset."},
			{"Portal depth", "Portal Depth", "Nether and End portals look like a deep tunnel that shifts as you move."},
			{"Water style", "Water Style", "Water gets moving ripples, sky reflections and sun glints instead of Minecraft's water texture."},
			{"Clear water", "Clear Water", "See further under water."},
			{"Colours from textures", "Texture Colours", "Lights pick their colour from the texture, so resource packs can change it."},
			{"Glow on enchanted items", "Enchant Glow", "Enchanted items in your hand glow a faint purple."},
			{"Clouds", "Clouds", "Adds fancy clouds."},
			{"Bloom", "Bloom", "A soft glow around bright things like lanterns."},
			{"Anti-aliasing", "Anti-Aliasing", "Smooths jagged edges and shimmer on trees, grass and fences."},
			{"Sun shadows", "Sun Shadows", "Blocks cast sun shadows."},
			{"Entity shadows", "Entity Shadows", "Entities cast sun shadows."},
			{"Sun shadow strength", "Sun Shadow Darkness", "How dark sun shadows are."},
			{"God rays", "God Rays", "Sunbeams through gaps."},
			{"Beam dust", "Beam Dust", "Specks in sunbeams."},
			{"Water light patterns", "Water Caustics", "Moving water caustics on the floor."},
			{"Shadows", "Light Shadows", "Lights cast shadows."},
			{"Shadow method", "Shadow Method", "How placed lights cast shadows."},
			{"Shadow darkness", "Shadow Darkness", "How dark shadows from lights get."},
			{"Keep lights out of walls", "Keep Out of Walls", "Stops lights from shining from inside a wall."},
			{"Soft edges", "Soft Shadows", "How blurry shadow edges are. Higher looks softer and costs more."},
			{"Fences, panes, slabs and more", "Thin Block Shadows", "Thin blocks like fences cast their real shape."},
			{"Grass and flowers", "Plant Shadows", "Plants cast soft shadows."},
			{"Leaves and holes", "Leaf Shadows", "How much leaves and other blocks with holes block light."},
			{"Coloured glass", "Stained Glass", "Stained glass colours light."},
			{"Hole strength", "Leaf Density", "How solid leaves count. Lower lets more light through."},
			{"Placed lights", "Placed Lights", "Glowing blocks cast coloured light and shadows."},
			{"Baked placed lights", "Baked Lights", "Calculates placed lights ahead of time."},
			{"Light falloff", "Light Falloff", "How quickly light fades with distance. Higher keeps light close to each source."},
			{"Emissive glow", "Emissive Glow", "How much glowing parts like lantern flames brighten and turn white."},
			{"Placed light strength", "Placed Strength", "How bright placed lights are."},
			{"Placed light reach", "Placed Reach", "How far placed light travels before it fades."},
			{"Directional light", "Directional Light", "Lights like campfires shine from their open sides."},
			{"Coloured candles", "Coloured Candles", "Candles burn in their dye colour."},
			{"Blocks from other mods", "Modded Blocks", "Adds coloured lights to glowing modded blocks."},
			{"Replace normal light", "Replace Vanilla Light", "How much of Minecraft's block light Luceat replaces near its own lights."},
			{"Smallest light", "Minimum Level", "Skips lights dimmer than this level, like candles."},
			{"Your held lights", "Held Items", "Held items light the world."},
			{"Other players", "Other Players", "Other players' held items light the world."},
			{"Mobs holding items", "Mob Items", "Mobs' held items light the world."},
			{"Dropped items", "Dropped Items", "Dropped items light the world."},
			{"Items in item frames", "Item Frames", "Item frames light the wall around them."},
			{"Fire, glowing mobs and more", "Fire and Mobs", "Fire, fireballs and glowing mobs give light."},
			{"Light on mobs and items", "Lit Entities", "Players, mobs and items are lit by nearby lights."},
			{"Light on particles", "Lit Particles", "Particles are lit by nearby lights."},
			{"Held light height", "Held Light Height", "How high your held light sits on your body."},
			{"Fire flicker", "Flicker", "How hard warm lights like torches flicker."},
			{"Water puts out lights", "Water Puts Out Lights", "Fire lights go out under water."},
			{"Most lights at once", "Light Limit", "The most lights active at once."},
			{"Join faraway lights", "Merge Far Lights", "Joins far lights that are close together."},
			{"Adaptive quality", "Adaptive Quality", "Lowers quality when FPS drops."},
			{"Light range", "Light Range", "How far Luceat looks for lights. Lights past it fade out."},
			{"Lights with shadows", "Shadowed Lights", "How many of the strongest lights get sharp shadows. Placed lights follow Shadow Method."},
			{"Shadow distance", "Shadow Distance", "Shadows fade out past this distance. Lower is faster."},
			{"When a shader pack is on", "Shader Pack Settings", "What Luceat does while a shader pack is on."},
			{"Update notices", "Update Notices", "Checks for a new version on launch and posts it in chat."},
			{"Skip buried lights", "Skip Buried Lights", "Ignores buried light blocks."},
			{"Hide lights behind blocks", "Hide Behind Walls", "Stops light showing through the ground."},
			{"Join crowded lights", "Merge Crowds", "Joins crowds of lights into a few strong ones."},
			{"Crowd size", "Crowd Size", "How many lights a 16 block chunk holds before they join."},
			{"Join lights past", "Merge Distance", "How far away lights start joining. Needs Merge Far Lights."},
			{"Search time", "Search Time", "Time per frame spent finding new light blocks. Lower is smoother, but new lights show up later."},
			{"Light easing", "Fade Speed", "How long lights take to fade in, fade out and change size."},
			{"Corner light steps", "Spread Speed", "How far corner light travels each frame. Higher fills rooms faster and costs more."},
			{"Rest corner light", "Pause Corner Light", "Pauses corner light while nothing moves."},
			{"Shadow map updates", "Shadow Refresh", "How many 16 block pieces of the shadow map rebuild each frame. Higher catches up faster after you build."},
			{"Lower quality below", "Drop Below", "Quality drops when your frame rate stays under this."},
			{"Raise quality above", "Recover Above", "Quality comes back when your frame rate stays over this."},
			{"Lowest quality", "Quality Floor", "The lowest quality adaptive quality can reach."},
			{"Pause when it freezes", "Freeze Guard", "Pauses Luceat if FPS stays under 4. Use /luceat resume to turn it back on."},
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
