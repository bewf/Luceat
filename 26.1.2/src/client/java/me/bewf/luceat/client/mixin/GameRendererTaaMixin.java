package me.bewf.luceat.client.mixin;

import me.bewf.luceat.client.shader.GodRayPass;
import me.bewf.luceat.client.shader.TaaPass;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(GameRenderer.class)
public abstract class GameRendererTaaMixin {
	@Shadow
	@Final
	private GameRenderState gameRenderState;

	@Shadow
	@Final
	private Camera mainCamera;

	@ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"), index = 0, require = 0)
	private Matrix4f luceat$jitter(Matrix4f projection) {
		CameraRenderState camera = this.gameRenderState.levelRenderState.cameraRenderState;
		GodRayPass.capture(projection, camera.viewRotationMatrix, this.mainCamera.position());
		TaaPass.begin(projection, camera.viewRotationMatrix, this.mainCamera.position());
		return projection;
	}
}
