package me.bewf.luceat.client.shadow;

import java.util.IdentityHashMap;
import java.util.Map;

import me.bewf.luceat.client.light.block.BlockRule;
import me.bewf.luceat.client.light.block.BlockRules;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

// how glossy a block looks under a light, 0 to 255
public final class Shine {
	public static final float SAND = 0.31F;
	public static final float SNOW = 0.27F;

	private static final Map<BlockState, Integer> KNOWN = new IdentityHashMap<>();

	private Shine() {
	}

	public static void clear() {
		KNOWN.clear();
	}

	public static int of(BlockState state) {
		if (state.isAir()) {
			return 0;
		}
		if (state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock && state.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) {
			return 255;
		}
		Integer known = KNOWN.get(state);
		if (known != null) {
			return known;
		}
		BlockRule rule = BlockRules.rule(state);
		int value;
		if (rule != null && rule.shine >= 0.0F) {
			value = Math.round(Math.min(rule.shine, 1.0F) * 255.0F);
		} else {
			value = Math.round(material(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()) * 255.0F);
		}
		// the terrain shader reads anything above 0.99 as water
		value = Math.min(value, 251);
		KNOWN.put(state, value);
		return value;
	}

	public static float material(String path) {
		if (path.equals("sand") || path.equals("red_sand") || path.endsWith("suspicious_sand")) {
			return SAND;
		}
		if (path.equals("snow") || path.equals("snow_block") || path.equals("powder_snow")) {
			return SNOW;
		}
		if (path.contains("ore") || path.contains("raw_") || path.contains("powder") || path.contains("stairs") && !path.contains("quartz")) {
			return 0.0F;
		}
		if (path.contains("iron_block") || path.contains("gold_block") || path.contains("netherite_block") || path.contains("diamond_block") || path.contains("emerald_block")) {
			return 0.97F;
		}
		if (path.contains("copper")) {
			return 0.9F;
		}
		if (path.contains("glass") || path.contains("ice")) {
			return 0.9F;
		}
		if (path.contains("obsidian")) {
			return 0.6F;
		}
		if (path.contains("quartz") || path.contains("polished") || path.contains("amethyst")) {
			return 0.55F;
		}
		if (path.contains("glazed_terracotta")) {
			return 0.45F;
		}
		if (path.contains("smooth_")) {
			return 0.35F;
		}
		if (path.contains("concrete")) {
			return 0.2F;
		}
		if (path.contains("lapis_block") || path.contains("redstone_block")) {
			return 0.4F;
		}
		if (path.equals("honey_block") || path.equals("slime_block") || path.equals("beacon") || path.equals("lodestone")) {
			return 0.7F;
		}
		if (path.contains("prismarine") || path.equals("sea_lantern") || path.equals("coal_block") || path.contains("purpur")) {
			return 0.35F;
		}
		if (path.contains("calcite") || path.equals("bone_block") || path.equals("dripstone_block")) {
			return 0.2F;
		}
		if (path.contains("deepslate") || path.contains("blackstone") || path.contains("stone_bricks") || path.equals("stone") || path.equals("andesite") || path.equals("diorite") || path.equals("granite")) {
			return 0.1F;
		}
		return 0.0F;
	}
}
