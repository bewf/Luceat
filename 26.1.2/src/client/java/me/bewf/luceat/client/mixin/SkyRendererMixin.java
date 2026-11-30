package me.bewf.luceat.client.mixin;

import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.renderer.SkyRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
	private static final float MOON_SIZE = 20.0F;

	// vanilla draws the sun at 30 and the moon at 20, the real ones look the same size
	@ModifyConstant(method = "renderSun", constant = @Constant(floatValue = 30.0F), require = 0)
	private float luceat$sunSize(float vanilla) {
		return LuceatConfig.get().enabled ? MOON_SIZE : vanilla;
	}
}
