package me.bewf.luceat.client.light;

import me.bewf.luceat.client.compat.IrisCompat;
import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

public final class EndPortalSparks {
	private static final int CHUNK_REACH = 2;
	private static final double RANGE = 28.0;
	private static final int PER_TICK = 3;
	private static final float CHANCE = 0.04F;

	private EndPortalSparks() {
	}

	public static void tick(Minecraft minecraft) {
		ClientLevel level = minecraft.level;
		if (level == null || minecraft.player == null || minecraft.isPaused() || level.getGameTime() % 2L != 0L) {
			return;
		}
		LuceatConfig config = LuceatConfig.get();
		if (!config.enabled || config.portalDepth <= 0.0F || IrisCompat.packOn()) {
			return;
		}
		Vec3 eye = minecraft.player.position();
		int chunkX = minecraft.player.chunkPosition().x();
		int chunkZ = minecraft.player.chunkPosition().z();
		RandomSource random = level.getRandom();
		int spawned = 0;
		for (int dx = -CHUNK_REACH; dx <= CHUNK_REACH && spawned < PER_TICK; dx++) {
			for (int dz = -CHUNK_REACH; dz <= CHUNK_REACH && spawned < PER_TICK; dz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity entity : chunk.getBlockEntities().values()) {
					BlockPos pos = entity.getBlockPos();
					if (!entity.getBlockState().is(Blocks.END_PORTAL) || pos.distToCenterSqr(eye) > RANGE * RANGE || random.nextFloat() > CHANCE) {
						continue;
					}
					level.addParticle(ParticleTypes.PORTAL, pos.getX() + random.nextDouble(), pos.getY() + 0.5, pos.getZ() + random.nextDouble(), 0.0, 0.0, 0.0);
					spawned++;
				}
			}
		}
	}
}
