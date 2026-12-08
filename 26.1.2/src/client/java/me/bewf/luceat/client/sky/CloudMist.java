package me.bewf.luceat.client.sky;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

public final class CloudMist {
	private CloudMist() {
	}

	public static void tick(Minecraft client) {
		float amount = CloudUniform.exitMist();
		ClientLevel level = client.level;
		LocalPlayer player = client.player;
		if (amount < 0.05F || level == null || player == null || client.isPaused()) {
			return;
		}
		RandomSource random = level.getRandom();
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		Vec3 motion = player.getDeltaMovement();
		int count = 1 + (int) (amount * 5.0F);
		for (int i = 0; i < count; i++) {
			double ahead = 0.7 + random.nextDouble() * 1.5;
			double x = eye.x + look.x * ahead + (random.nextDouble() - 0.5) * 1.8;
			double y = eye.y + look.y * ahead + (random.nextDouble() - 0.5) * 1.4;
			double z = eye.z + look.z * ahead + (random.nextDouble() - 0.5) * 1.8;
			level.addParticle(ParticleTypes.CLOUD, x, y, z, motion.x * 0.8, motion.y * 0.8, motion.z * 0.8);
		}
	}
}
