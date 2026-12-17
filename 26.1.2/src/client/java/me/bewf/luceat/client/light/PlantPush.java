package me.bewf.luceat.client.light;

import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

public final class PlantPush {
	private static final float[] VALUES = new float[4];
	private static float moved;
	private static long last;

	private PlantPush() {
	}

	public static float[] values(Minecraft minecraft, int blockX, int blockY, int blockZ, float partialTick, LuceatConfig config) {
		long now = System.nanoTime();
		float seconds = last == 0L ? 0.0F : Math.min(0.25F, (now - last) / 1.0E9F);
		last = now;
		LocalPlayer player = minecraft.player;
		if (player == null || !config.plantPush || config.windSway <= 0.0F || player.isSpectator()) {
			moved = 0.0F;
			VALUES[3] = 0.0F;
			return VALUES;
		}
		Vec3 feet = player.getPosition(partialTick);
		Vec3 velocity = player.getDeltaMovement();
		float target = Math.min(1.0F, (float) Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z) / 0.08F);
		moved += (target - moved) * (1.0F - (float) Math.exp(-seconds / 0.2F));
		VALUES[0] = (float) (feet.x - blockX);
		VALUES[1] = (float) (feet.y - blockY);
		VALUES[2] = (float) (feet.z - blockZ);
		VALUES[3] = moved;
		return VALUES;
	}
}
