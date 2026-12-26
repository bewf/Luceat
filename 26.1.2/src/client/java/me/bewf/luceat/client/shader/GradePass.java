package me.bewf.luceat.client.shader;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import me.bewf.luceat.Luceat;
import me.bewf.luceat.client.compat.IrisCompat;
import me.bewf.luceat.client.config.ColorGrade;
import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

import org.lwjgl.system.MemoryStack;

public final class GradePass {
	private static final Identifier VERTEX = Identifier.withDefaultNamespace("core/screenquad");
	private static final Identifier FRAGMENT = Identifier.fromNamespaceAndPath("luceat", "core/grade");
	private static final int DATA_SIZE = 32;

	private static final Map<String, RenderPipeline> PIPELINES = new HashMap<>();

	private static GpuBuffer data;
	private static GpuTexture scratch;
	private static GpuTextureView scratchView;
	private static int width;
	private static int height;
	private static boolean broken;
	private static float exposure;

	private GradePass() {
	}

	public static void run(Minecraft minecraft) {
		LuceatConfig config = LuceatConfig.get();
		ColorGrade grade = config.colorGrade;
		RenderTarget main = minecraft.getMainRenderTarget();
		if (broken || !config.enabled || grade == ColorGrade.OFF || IrisCompat.packOn() || minecraft.level == null || main == null || main.width <= 0 || main.height <= 0) {
			return;
		}
		try {
			RenderPipeline apply = pipeline(false);
			RenderPipeline copy = pipeline(true);
			if (apply == null || copy == null) {
				broken = true;
				return;
			}
			GpuDevice device = RenderSystem.getDevice();
			ensureScratch(device, main.width, main.height);
			CommandEncoder encoder = device.createCommandEncoder();
			upload(device, encoder, grade, minecraft);
			var cache = RenderSystem.getSamplerCache();
			var nearest = cache.getClampToEdge(FilterMode.NEAREST);
			try (RenderPass pass = encoder.createRenderPass(() -> "Luceat grade", scratchView, OptionalInt.empty())) {
				pass.setPipeline(apply);
				pass.setUniform("GradeData", data);
				pass.bindTexture("InSampler", main.getColorTextureView(), nearest);
				pass.draw(0, 3);
			}
			try (RenderPass pass = encoder.createRenderPass(() -> "Luceat grade copy", main.getColorTextureView(), OptionalInt.empty())) {
				pass.setPipeline(copy);
				pass.bindTexture("InSampler", scratchView, nearest);
				pass.draw(0, 3);
			}
		} catch (RuntimeException | LinkageError error) {
			broken = true;
			Luceat.LOGGER.warn("Luceat colour grade could not run, so it is switched off until the game restarts", error);
		}
	}

	public static void reload() {
		PIPELINES.clear();
		broken = false;
	}

	private static float moonlight(Minecraft minecraft, ColorGrade grade) {
		ClientLevel level = minecraft.level;
		float target = 0.0F;
		if (level != null && minecraft.player != null && level.dimension() == Level.OVERWORLD && !minecraft.player.isUnderWater()) {
			double day = level.getOverworldClockTime() / 24000.0 - 0.25;
			day -= Math.floor(day);
			double eased = 0.5 - Math.cos(day * Math.PI) / 2.0;
			double angle = (day + (eased - day) / 3.0) * 2.0 * Math.PI;
			float sunHeight = (float) Math.cos(angle);
			float night = 1.0F - Math.max(0.0F, Math.min(1.0F, (sunHeight + 0.15F) / 0.3F));
			Vec3 eye = minecraft.player.getEyePosition();
			int sky = level.getBrightness(LightLayer.SKY, BlockPos.containing(eye.x, eye.y, eye.z));
			float open = Math.max(0.0F, Math.min(1.0F, (sky - 4) / 8.0F));
			float clear = 1.0F - 0.6F * level.getRainLevel(1.0F);
			target = night * open * clear;
		}
		exposure += (target - exposure) * 0.04F;
		return exposure * grade.moonlight();
	}

	private static void upload(GpuDevice device, CommandEncoder encoder, ColorGrade grade, Minecraft minecraft) {
		if (data == null) {
			data = device.createBuffer(() -> "Luceat grade data", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, (long) DATA_SIZE);
		}
		float lift = moonlight(minecraft, grade);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			Std140Builder builder = Std140Builder.onStack(stack, DATA_SIZE)
					.putVec4(grade.contrast(), grade.vibrance(), grade.warmth(), grade.coolness())
					.putVec4(lift, grade.greenCut(), 0.0F, 0.0F);
			encoder.writeToBuffer(data.slice(), builder.get());
		}
	}

	private static void ensureScratch(GpuDevice device, int w, int h) {
		if (scratch != null && w == width && h == height) {
			return;
		}
		release();
		scratch = device.createTexture(() -> "Luceat grade scratch", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT, TextureFormat.RGBA8, w, h, 1, 1);
		scratchView = device.createTextureView(scratch);
		width = w;
		height = h;
	}

	private static void release() {
		if (scratchView != null) {
			scratchView.close();
			scratchView = null;
		}
		if (scratch != null) {
			scratch.close();
			scratch = null;
		}
	}

	private static RenderPipeline pipeline(boolean copy) {
		String key = copy ? "copy" : "apply";
		RenderPipeline cached = PIPELINES.get(key);
		if (cached != null) {
			return cached;
		}
		try {
			RenderPipeline.Builder builder = RenderPipeline.builder()
					.withLocation("pipeline/luceat_grade_" + key)
					.withVertexShader(VERTEX)
					.withFragmentShader(FRAGMENT)
					.withSampler("InSampler")
					.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
					.withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALL))
					.withDepthStencilState(Optional.empty())
					.withCull(false);
			if (copy) {
				builder.withShaderDefine("LUCEAT_COPY");
			} else {
				builder.withUniform("GradeData", UniformType.UNIFORM_BUFFER);
			}
			RenderPipeline built = builder.build();
			CompiledRenderPipeline compiled = RenderSystem.getDevice().precompilePipeline(built);
			if (!compiled.isValid()) {
				Luceat.LOGGER.warn("Luceat colour grade: the {} shader did not compile", key);
				return null;
			}
			PIPELINES.put(key, built);
			return built;
		} catch (RuntimeException | LinkageError error) {
			Luceat.LOGGER.warn("Luceat colour grade: could not build the {} pipeline", key, error);
			return null;
		}
	}
}
