package me.bewf.luceat.client.light;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

public final class PortalField {
	public static final int SLOTS = 4;
	private static final int KEEP = 16;
	private static final int REACH = 4;
	private static final int REACH_Y = 3;
	private static final int LIMIT = 700;
	private static final long INTERVAL = 500_000_000L;
	private static final Predicate<BlockState> PORTAL = state -> state.is(Blocks.NETHER_PORTAL);
	private static final float[] OUT = new float[SLOTS * 8];

	private record Portal(double x, double y, double z, boolean alongZ, float halfWide, float halfTall) {
	}

	private static List<Portal> portals = List.of();
	private static ClientLevel scanned;
	private static long lastScan;

	private PortalField() {
	}

	public static float[] values(ClientLevel level, Vec3 camera, boolean enabled) {
		Arrays.fill(OUT, 0.0F);
		if (level == null || !enabled) {
			portals = List.of();
			scanned = null;
			return OUT;
		}
		long now = System.nanoTime();
		if (level != scanned || now - lastScan > INTERVAL) {
			scanned = level;
			lastScan = now;
			portals = scan(level, camera);
		}
		if (portals.isEmpty()) {
			return OUT;
		}
		List<Portal> sorted = new ArrayList<>(portals);
		sorted.sort(Comparator.comparingDouble(portal -> sq(portal.x - camera.x) + sq(portal.y - camera.y) + sq(portal.z - camera.z)));
		for (int i = 0; i < Math.min(SLOTS, sorted.size()); i++) {
			Portal portal = sorted.get(i);
			OUT[i * 8] = (float) (portal.x - camera.x);
			OUT[i * 8 + 1] = (float) (portal.y - camera.y);
			OUT[i * 8 + 2] = (float) (portal.z - camera.z);
			OUT[i * 8 + 3] = portal.alongZ ? 1.0F : 0.0F;
			OUT[i * 8 + 4] = portal.halfWide;
			OUT[i * 8 + 5] = portal.halfTall;
		}
		return OUT;
	}

	private static double sq(double value) {
		return value * value;
	}

	private static List<Portal> scan(ClientLevel level, Vec3 camera) {
		int sx = Mth.floor(camera.x) >> 4;
		int sy = Mth.floor(camera.y) >> 4;
		int sz = Mth.floor(camera.z) >> 4;
		int lowest = Math.max(level.getMinSectionY(), sy - REACH_Y);
		int highest = Math.min(level.getMaxSectionY(), sy + REACH_Y);
		Set<Long> seeds = new HashSet<>();
		for (int dx = -REACH; dx <= REACH; dx++) {
			for (int dz = -REACH; dz <= REACH; dz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(sx + dx, sz + dz);
				if (chunk == null) {
					continue;
				}
				for (int y = lowest; y <= highest; y++) {
					int index = chunk.getSectionIndexFromSectionY(y);
					if (index < 0 || index >= chunk.getSections().length) {
						continue;
					}
					LevelChunkSection section = chunk.getSection(index);
					if (section.hasOnlyAir() || !section.maybeHas(PORTAL)) {
						continue;
					}
					for (int ly = 0; ly < 16; ly++) {
						for (int lz = 0; lz < 16; lz++) {
							for (int lx = 0; lx < 16; lx++) {
								if (PORTAL.test(section.getBlockState(lx, ly, lz))) {
									seeds.add(BlockPos.asLong((sx + dx) * 16 + lx, y * 16 + ly, (sz + dz) * 16 + lz));
								}
							}
						}
					}
				}
			}
		}
		List<Portal> found = new ArrayList<>();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		while (!seeds.isEmpty() && found.size() < KEEP) {
			long start = seeds.iterator().next();
			seeds.remove(start);
			BlockState first = level.getBlockState(cursor.set(start));
			if (!first.is(Blocks.NETHER_PORTAL)) {
				continue;
			}
			Direction.Axis axis = first.getValue(NetherPortalBlock.AXIS);
			boolean alongZ = axis == Direction.Axis.Z;
			int fixed = alongZ ? BlockPos.getX(start) : BlockPos.getZ(start);
			int minA = Integer.MAX_VALUE;
			int maxA = Integer.MIN_VALUE;
			int minY = Integer.MAX_VALUE;
			int maxY = Integer.MIN_VALUE;
			Set<Long> visited = new HashSet<>();
			ArrayDeque<Long> stack = new ArrayDeque<>();
			visited.add(start);
			stack.push(start);
			while (!stack.isEmpty() && visited.size() <= LIMIT) {
				long at = stack.pop();
				seeds.remove(at);
				int a = alongZ ? BlockPos.getZ(at) : BlockPos.getX(at);
				int y = BlockPos.getY(at);
				minA = Math.min(minA, a);
				maxA = Math.max(maxA, a);
				minY = Math.min(minY, y);
				maxY = Math.max(maxY, y);
				for (int step = 0; step < 4; step++) {
					int na = a + (step == 0 ? 1 : step == 1 ? -1 : 0);
					int ny = y + (step == 2 ? 1 : step == 3 ? -1 : 0);
					long next = alongZ ? BlockPos.asLong(fixed, ny, na) : BlockPos.asLong(na, ny, fixed);
					if (visited.contains(next)) {
						continue;
					}
					BlockState state = level.getBlockState(cursor.set(next));
					if (state.is(Blocks.NETHER_PORTAL) && state.getValue(NetherPortalBlock.AXIS) == axis) {
						visited.add(next);
						stack.push(next);
					}
				}
			}
			double centreA = (minA + maxA + 1) / 2.0;
			found.add(new Portal(alongZ ? fixed + 0.5 : centreA, (minY + maxY + 1) / 2.0, alongZ ? centreA : fixed + 0.5, alongZ, (maxA - minA + 1) / 2.0F, (maxY - minY + 1) / 2.0F));
		}
		return found;
	}
}
