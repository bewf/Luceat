package me.bewf.luceat.client.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import me.bewf.luceat.Luceat;

import net.fabricmc.loader.api.FabricLoader;

public final class LuceatConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static LuceatConfig current = new LuceatConfig();

	public boolean enabled = true;
	public boolean presetChosen = false;
	public String preset = "";
	public boolean hardcoreUnlocked = false;

	public float brightness = 1.2F;
	public float maxBrightness = 0.7F;
	public float daylightFade = 0.85F;
	public float directionalShading = 0.7F;
	public float lightBounce = 0.25F;
	public float shine = 0.4F;
	public float portalDepth = 0.8F;
	public boolean sunGlint = true;
	public float windSway = 0.8F;
	public boolean plantPush = true;
	public float waterStyle = 0.8F;
	public float waterClarity = 0.7F;
	public boolean lightSpread = false;
	public boolean sunShadows = false;
	public float sunShadowStrength = 0.65F;
	public float godRays = 0.5F;
	public boolean rayDust = true;
	public boolean caustics = false;
	public float spillStrength = 0.6F;
	public boolean textureColours = true;
	public boolean candleColours = false;

	public boolean heldLights = true;
	public boolean otherPlayers = true;
	public boolean mobs = true;
	public boolean droppedItems = true;
	public boolean enchantGlow = true;
	public boolean itemFrames = true;
	public boolean naturalLights = true;
	public float flicker = 0.0F;
	public float heldHeight = 0.7F;
	public boolean waterPutsOutLights = true;
	public int maxLights = 96;
	public boolean mergeFarLights = true;
	public boolean adaptiveQuality = true;
	public float placedReach = 1.0F;
	public boolean autoLights = true;
	public int lightRange = 96;
	public boolean entityLights = true;
	public boolean particleLights = true;

	public boolean placedLights = true;
	public boolean bakedLights = false;
	public float placedStrength = 1.0F;
	public float emissiveGlow = 1.0F;
	public float lightFalloff = 2.0F;
	public float vanillaReplace = 1.0F;
	public int placedMinLevel = 3;
	public boolean directionalLights = true;

	public boolean shadows = true;
	public int shadowDistance = 48;
	public int shadowedLights = 3;
	public float shadowStrength = 1.0F;
	public boolean keepLightOutOfWalls = true;
	public float shadowSoftness = 0.0F;
	public boolean thinShadows = true;
	public boolean plantShadows = true;
	public ShadowQuality foliageShadows = ShadowQuality.FANCY;
	public ShadowQuality placedShadows = ShadowQuality.FAST;
	public boolean glassTint = true;
	public BloomLevel bloom = BloomLevel.OFF;
	public AntiAliasing antiAliasing = AntiAliasing.OFF;
	public ColorGrade colorGrade = ColorGrade.NATURAL;
	public boolean luceatClouds = true;
	public boolean cloudWake = true;
	public boolean cloudWeather = true;
	public me.bewf.luceat.client.sky.CloudMode cloudMode = me.bewf.luceat.client.sky.CloudMode.IN_GAME;
	public me.bewf.luceat.client.sky.CloudType cloudType = me.bewf.luceat.client.sky.CloudType.CUMULUS;
	public me.bewf.luceat.client.sky.CloudQuality cloudQuality = me.bewf.luceat.client.sky.CloudQuality.MEDIUM;
	public float groundFog = 0.35F;
	public me.bewf.luceat.client.privacy.Streamer.Mode streamerMode = me.bewf.luceat.client.privacy.Streamer.Mode.AUTOMATIC;
	public boolean cloudAutoLocation = true;
	public double cloudLat = 0.0;
	public String cloudPlaceName = "";
	public double cloudLon = 0.0;
	public float cutoutOpacity = 0.9F;

	public boolean entityShadows = true;
	public float entityShadowStrength = 0.5F;

	public boolean skipBuried = true;
	public boolean hideBehindBlocks = true;
	public boolean clusterLights = true;
	public int clusterSize = 8;
	public int joinBeyond = 28;
	public float scanBudget = 0.6F;
	public float lightEase = 1.0F;
	public int spreadSteps = 2;
	public boolean spreadRests = true;
	public int shadowUpdates = 3;
	public int slowBelowFps = 42;
	public int fastAboveFps = 62;
	public float lowestQuality = 0.35F;
	public boolean pauseOnFreeze = false;

	public boolean updateChecker = true;
	public ShaderPackMode shaderPacks = ShaderPackMode.COMPATIBLE;

	private static int revision;

	public static LuceatConfig get() {
		return current;
	}

	public static int revision() {
		return revision;
	}

	public static void load() {
		Path path = path();
		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path)) {
				LuceatConfig loaded = GSON.fromJson(reader, LuceatConfig.class);
				if (loaded != null) {
					current = loaded;
					current.clamp();
				}
			} catch (IOException | RuntimeException e) {
				Luceat.LOGGER.warn("Could not read luceat.json", e);
			}
		}
		save();
	}

	public static void save() {
		current.clamp();
		revision++;
		try (Writer writer = Files.newBufferedWriter(path())) {
			GSON.toJson(current, writer);
		} catch (IOException e) {
			Luceat.LOGGER.warn("Could not write luceat.json", e);
		}
	}

	public static String snapshot() {
		return GSON.toJson(current);
	}

	public LuceatConfig copy() {
		LuceatConfig made = GSON.fromJson(GSON.toJson(this), LuceatConfig.class);
		made.clamp();
		return made;
	}

	public String asJson() {
		return GSON.toJson(this);
	}

	public static void restore(String json) {
		LuceatConfig loaded = GSON.fromJson(json, LuceatConfig.class);
		if (loaded == null) {
			return;
		}
		loaded.clamp();
		current.copyFrom(loaded);
	}

	public void copyFrom(LuceatConfig other) {
		for (java.lang.reflect.Field field : LuceatConfig.class.getDeclaredFields()) {
			int modifiers = field.getModifiers();
			if (java.lang.reflect.Modifier.isStatic(modifiers) || java.lang.reflect.Modifier.isFinal(modifiers)) {
				continue;
			}
			try {
				field.set(this, field.get(other));
			} catch (IllegalAccessException e) {
				Luceat.LOGGER.warn("Could not copy {}", field.getName(), e);
			}
		}
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("luceat.json");
	}

	private void clamp() {
		brightness = Math.max(0.0F, Math.min(brightness, 4.0F));
		maxBrightness = Math.max(0.1F, Math.min(maxBrightness, 4.0F));
		daylightFade = Math.max(0.0F, Math.min(daylightFade, 1.0F));
		directionalShading = Math.max(0.0F, Math.min(directionalShading, 1.0F));
		shadowStrength = Math.max(0.0F, Math.min(shadowStrength, 1.0F));
		cutoutOpacity = Math.max(0.0F, Math.min(cutoutOpacity, 1.0F));
		maxLights = Math.max(1, Math.min(maxLights, 256));
		shadowedLights = Math.max(0, Math.min(shadowedLights, 12));
		lightBounce = Math.max(0.0F, Math.min(lightBounce, 1.0F));
		shine = Math.max(0.0F, Math.min(shine, 1.0F));
		portalDepth = Math.max(0.0F, Math.min(portalDepth, 1.0F));
		windSway = Math.max(0.0F, Math.min(windSway, 2.0F));
		waterStyle = Math.max(0.0F, Math.min(waterStyle, 1.0F));
		waterClarity = Math.max(0.0F, Math.min(waterClarity, 1.0F));
		spillStrength = Math.max(0.0F, Math.min(spillStrength, 1.0F));
		sunShadowStrength = Math.max(0.0F, Math.min(sunShadowStrength, 1.0F));
		godRays = Math.max(0.0F, Math.min(godRays, 1.0F));
		lightRange = Math.max(8, Math.min(lightRange, 192));
		placedStrength = Math.max(0.0F, Math.min(placedStrength, 2.0F));
		emissiveGlow = Math.max(0.0F, Math.min(emissiveGlow, 2.0F));
		lightFalloff = Math.max(0.8F, Math.min(lightFalloff, 3.0F));
		vanillaReplace = Math.max(0.0F, Math.min(vanillaReplace, 1.0F));
		placedMinLevel = Math.max(1, Math.min(placedMinLevel, 15));
		shadowDistance = Math.max(8, Math.min(shadowDistance, 128));
		shadowSoftness = Math.max(0.0F, Math.min(shadowSoftness, 1.0F));
		flicker = Math.max(0.0F, Math.min(flicker, 1.0F));
		heldHeight = Math.max(0.3F, Math.min(heldHeight, 1.0F));
		entityShadowStrength = Math.max(0.0F, Math.min(entityShadowStrength, 1.0F));
		clusterSize = Math.max(4, Math.min(clusterSize, 32));
		joinBeyond = Math.max(16, Math.min(joinBeyond, 64));
		scanBudget = Math.max(0.1F, Math.min(scanBudget, 3.0F));
		lightEase = Math.max(0.0F, Math.min(lightEase, 2.0F));
		spreadSteps = Math.max(1, Math.min(spreadSteps, 4));
		shadowUpdates = Math.max(1, Math.min(shadowUpdates, 8));
		slowBelowFps = Math.max(20, Math.min(slowBelowFps, 90));
		fastAboveFps = Math.max(slowBelowFps + 6, Math.min(fastAboveFps, 144));
		lowestQuality = Math.max(0.3F, Math.min(lowestQuality, 1.0F));
		if (preset == null) {
			preset = "";
		}
		if (shaderPacks == null) {
			shaderPacks = ShaderPackMode.COMPATIBLE;
		}
		if (foliageShadows == null) {
			foliageShadows = ShadowQuality.FANCY;
		}
		if (placedShadows == null) {
			placedShadows = ShadowQuality.FAST;
		}
		if (bloom == null) {
			bloom = BloomLevel.OFF;
		}
		if (colorGrade == null) {
			colorGrade = ColorGrade.NATURAL;
		}
		if (antiAliasing == null) {
			antiAliasing = AntiAliasing.OFF;
		}
		groundFog = Math.max(0.0F, Math.min(groundFog, 1.0F));
		if (streamerMode == null) {
			streamerMode = me.bewf.luceat.client.privacy.Streamer.Mode.AUTOMATIC;
		}
		if (cloudQuality == null) {
			cloudQuality = me.bewf.luceat.client.sky.CloudQuality.MEDIUM;
		}
	}
}
