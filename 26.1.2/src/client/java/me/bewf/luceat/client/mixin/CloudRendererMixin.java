package me.bewf.luceat.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;

import me.bewf.luceat.client.sky.LuceatClouds;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudRenderer.class)
public abstract class CloudRendererMixin {
	@Inject(method = "render", at = @At("HEAD"), require = 0)
	private void luceat$frame(int color, CloudStatus status, float height, int distance, Vec3 camera, long gameTime, float partial, CallbackInfo info) {
		LuceatClouds.frame(camera, gameTime, partial, height);
	}

	@ModifyVariable(method = "render", at = @At("STORE"), ordinal = 0, require = 0)
	private RenderPipeline luceat$pipeline(RenderPipeline pipeline) {
		return LuceatClouds.choose(pipeline);
	}

	@ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;setPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V"), index = 0, require = 0)
	private RenderPipeline luceat$setPipeline(RenderPipeline pipeline) {
		return LuceatClouds.choose(pipeline);
	}

	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;drawIndexed(IIII)V"), require = 0)
	private void luceat$draw(RenderPass pass, int baseVertex, int firstIndex, int count, int instances) {
		LuceatClouds.bindNoise(pass);
		pass.drawIndexed(baseVertex, firstIndex, count, instances);
	}
}
