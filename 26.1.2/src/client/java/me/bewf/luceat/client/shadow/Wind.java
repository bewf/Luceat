package me.bewf.luceat.client.shadow;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Which blocks the wind moves, packed into one byte per block for the terrain shader.
 * The high four bits are the kind, the low four bits are how many blocks of the same
 * kind sit between this block and its anchor (the ground for plants, the ceiling for
 * hanging things), so a whole column bends as one piece.
 */
public final class Wind {
	public static final int GRASS = 1;
	public static final int FLOWER = 2;
	public static final int CROP = 3;
	public static final int TALL = 4;
	public static final int REED = 5;
	public static final int VINE = 6;
	public static final int HEAVY = 7;
	public static final int LEAVES = 8;

	private static final int HANGS = 1;
	private static final int RISES = 2;

	private static final Set<String> GRASSES = Set.of("short_grass", "grass", "fern", "dead_bush", "bush", "short_dry_grass", "firefly_bush", "tall_dry_grass");
	private static final Set<String> FLOWERS = Set.of("dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip",
		"oxeye_daisy", "cornflower", "lily_of_the_valley", "wither_rose", "torchflower", "open_eyeblossom", "closed_eyeblossom", "golden_dandelion");
	private static final Set<String> CROPS = Set.of("wheat", "carrots", "potatoes", "beetroots", "nether_wart", "torchflower_crop", "pitcher_crop", "melon_stem",
		"pumpkin_stem", "attached_melon_stem", "attached_pumpkin_stem", "sweet_berry_bush");
	private static final Set<String> TALLS = Set.of("tall_grass", "large_fern", "sunflower", "lilac", "rose_bush", "peony", "pitcher_plant");
	private static final Set<String> VINES = Set.of("weeping_vines", "weeping_vines_plant", "cave_vines", "cave_vines_plant", "hanging_roots", "pale_hanging_moss",
		"pale_hanging_moss_plant", "spore_blossom", "vine");

	private static final Map<BlockState, Integer> KNOWN = new IdentityHashMap<>();

	private Wind() {
	}

	public static void clear() {
		KNOWN.clear();
	}

	public static int code(BlockState state, ClientLevel level, BlockPos pos) {
		int packed = describe(state);
		int kind = packed & 255;
		if (kind == 0) {
			return 0;
		}
		if (kind == VINE && onWall(state, level, pos)) {
			return 0;
		}
		int base = (packed >> 8) & 1;
		int mode = packed >> 9;
		if (mode == 0) {
			return kind << 4 | base;
		}
		BlockPos.MutableBlockPos cursor = pos.mutable();
		int count = 0;
		int step = mode == HANGS ? 1 : -1;
		while (count < 15) {
			cursor.move(0, step, 0);
			BlockState next = level.getBlockState(cursor);
			if ((describe(next) & 255) != kind || kind == VINE && onWall(next, level, cursor)) {
				break;
			}
			count++;
		}
		if (kind == HEAVY && level.getBlockState(cursor).isAir()) {
			return 0;
		}
		return kind << 4 | count;
	}

	/** A vine lying on a wall would swing into it, so it holds still and whatever hangs below starts there. */
	private static boolean onWall(BlockState state, ClientLevel level, BlockPos pos) {
		if (!state.is(Blocks.VINE)) {
			return false;
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos wall = pos.relative(side);
			if (state.getValue(VineBlock.getPropertyForFace(side)) && level.getBlockState(wall).isFaceSturdy(level, wall, side.getOpposite())) {
				return true;
			}
		}
		return false;
	}

	private static int describe(BlockState state) {
		if (state.isAir()) {
			return 0;
		}
		Integer known = KNOWN.get(state);
		if (known != null) {
			return known;
		}
		int value = classify(state);
		KNOWN.put(state, value);
		return value;
	}

	private static int classify(BlockState state) {
		String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		boolean upper = "upper".equals(property(state, "half"));
		if (TALLS.contains(path)) {
			return TALL | (upper ? 1 << 8 : 0);
		}
		if (path.equals("twisting_vines") || path.equals("twisting_vines_plant")) {
			return TALL | RISES << 9;
		}
		if (GRASSES.contains(path) || path.endsWith("_sapling") && !path.startsWith("potted")) {
			return GRASS;
		}
		if (FLOWERS.contains(path)) {
			return FLOWER;
		}
		if (CROPS.contains(path)) {
			return CROP;
		}
		if (path.equals("sugar_cane") || path.equals("bamboo")) {
			return REED | RISES << 9;
		}
		if (VINES.contains(path)) {
			return VINE | HANGS << 9;
		}
		if (path.endsWith("_leaves")) {
			return LEAVES;
		}
		if (path.endsWith("chain") && "y".equals(property(state, "axis"))) {
			return HEAVY | HANGS << 9;
		}
		if (path.endsWith("lantern") && !path.contains("sea_") && !path.contains("jack_") && "true".equals(property(state, "hanging"))) {
			return HEAVY | HANGS << 9;
		}
		return 0;
	}

	private static String property(BlockState state, String name) {
		for (Property<?> property : state.getProperties()) {
			if (property.getName().equals(name)) {
				return valueName(property, state);
			}
		}
		return null;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static String valueName(Property property, BlockState state) {
		return property.getName((Comparable) state.getValue(property));
	}
}
