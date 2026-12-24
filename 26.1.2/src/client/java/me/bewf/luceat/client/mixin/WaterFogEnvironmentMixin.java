package me.bewf.luceat.client.mixin;

import me.bewf.luceat.client.compat.IrisCompat;
import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.WaterFogEnvironment;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WaterFogEnvironment.class)
public abstract class WaterFogEnvironmentMixin {
	private static final float EXTRA_REACH = 1.2F;

	@Inject(method = "setupFog", at = @At("TAIL"), require = 0)
	private void luceat$clearWater(FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker tracker, CallbackInfo info) {
		LuceatConfig config = LuceatConfig.get();
		float clarity = config.waterClarity;
		if (!config.enabled || clarity <= 0.0F || IrisCompat.packOn()) {
			return;
		}
		float vision = camera.entity() instanceof LocalPlayer player ? Math.max(0.25F, player.getWaterVision()) : 1.0F;
		float opened = vision + (1.0F - vision) * clarity;
		float end = fog.environmentalEnd / vision * opened * (1.0F + EXTRA_REACH * clarity);
		fog.environmentalEnd = end;
		fog.skyEnd = end;
		fog.cloudEnd = end;
	}
}
