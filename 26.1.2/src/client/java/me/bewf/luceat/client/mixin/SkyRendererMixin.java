package me.bewf.luceat.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import me.bewf.luceat.client.compat.IrisCompat;
import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.light.SunLight;

import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
	private static final float MOON_SIZE = 20.0F;
	private static final float TILT = (float) Math.atan(SunLight.LEAN);

	// vanilla draws the sun at 30 and the moon at 20, the real ones look the same size
	@ModifyConstant(method = "renderSun", constant = @Constant(floatValue = 30.0F), require = 0)
	private float luceat$sunSize(float vanilla) {
		return LuceatConfig.get().enabled ? MOON_SIZE : vanilla;
	}

	@Inject(method = "renderSun", at = @At("HEAD"), require = 0)
	private void luceat$tiltSun(float rainBrightness, PoseStack poseStack, CallbackInfo ci) {
		luceat$tilt(poseStack, -TILT);
	}

	@Inject(method = "renderMoon", at = @At("HEAD"), require = 0)
	private void luceat$tiltMoon(MoonPhase phase, float rainBrightness, PoseStack poseStack, CallbackInfo ci) {
		luceat$tilt(poseStack, TILT);
	}

	private static void luceat$tilt(PoseStack poseStack, float angle) {
		if (LuceatConfig.get().enabled && !IrisCompat.packOn()) {
			poseStack.mulPose(Axis.ZP.rotation(angle));
		}
	}
}
