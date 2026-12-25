package me.bewf.luceat.client.sky;

import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

public final class GroundFog {
	private static float exposure;
	private static float current;

	private GroundFog() {
	}

	public static float strength(LuceatConfig config) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		float target = 0.0F;
		if (level != null && minecraft.player != null && config.groundFog > 0.0F && level.dimensionType().hasSkyLight() && !minecraft.player.isUnderWater()) {
			Vec3 eye = minecraft.player.getEyePosition();
			int sky = level.getBrightness(LightLayer.SKY, BlockPos.containing(eye.x, eye.y, eye.z));
			target = Math.max(0.0F, Math.min(1.0F, (sky - 6) / 6.0F));
		}
		exposure += (target - exposure) * 0.03F;
		current = level == null ? 0.0F : config.groundFog * exposure * (1.0F + 0.8F * level.getRainLevel(1.0F));
		return current;
	}

	public static float current() {
		return current;
	}
}
