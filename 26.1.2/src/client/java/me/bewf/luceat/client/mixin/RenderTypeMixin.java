package me.bewf.luceat.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import me.bewf.luceat.client.shader.EndPortalPipelines;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(RenderType.class)
public abstract class RenderTypeMixin {
	@ModifyArg(
		method = "draw",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;setPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V"),
		index = 0,
		require = 0
	)
	private RenderPipeline luceat$pipeline(RenderPipeline pipeline) {
		return EndPortalPipelines.choose(pipeline);
	}
}
