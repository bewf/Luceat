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
import me.bewf.luceat.client.config.AntiAliasing;
import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

public final class TaaPass {
	private static final Identifier VERTEX = Identifier.withDefaultNamespace("core/screenquad");
	private static final Identifier FRAGMENT = Identifier.fromNamespaceAndPath("luceat", "core/taa");
	private static final int DATA_SIZE = 192;
	private static final int SAMPLES = 8;
	private static final double TELEPORT = 24.0D;

	private static final Map<String, RenderPipeline> PIPELINES = new HashMap<>();
	private static final GpuTexture[] TEXTURES = new GpuTexture[2];
	private static final GpuTextureView[] VIEWS = new GpuTextureView[2];
	private static final Matrix4f CURRENT = new Matrix4f();
	private static final Matrix4f PREVIOUS = new Matrix4f();

	private static GpuBuffer data;
	private static int width;
	private static int height;
	private static int latest;
	private static int frame;
	private static boolean broken;
	private static boolean frameActive;
	private static boolean ranLastFrame;
	private static boolean historyValid;
	private static boolean hasPrevious;
	private static Vec3 camera = Vec3.ZERO;
	private static Vec3 previousCamera = Vec3.ZERO;
	private static float jitterX;
	private static float jitterY;
	private static float previousJitterX;
	private static float previousJitterY;
	private static AntiAliasing level = AntiAliasing.OFF;
	private static AntiAliasing builtFor = AntiAliasing.OFF;

	private TaaPass() {
	}

	public static boolean active() {
		return frameActive || ranLastFrame;
	}

	public static float jitterPhase() {
		return frameActive ? (frame * 0.618034F) % 1.0F : 0.0F;
	}

	public static void begin(Matrix4f projection, Matrix4f viewRotation, Vec3 cameraPosition) {
		LuceatConfig config = LuceatConfig.get();
		Minecraft minecraft = Minecraft.getInstance();
		RenderTarget main = minecraft.getMainRenderTarget();
		level = config.antiAliasing;
		frameActive = false;
		if (broken || !config.enabled || level == AntiAliasing.OFF || IrisCompat.packOn() || minecraft.level == null || main == null || main.width <= 0 || main.height <= 0) {
			historyValid = false;
			hasPrevious = false;
			ranLastFrame = false;
			return;
		}
		if (!ranLastFrame || main.width != width || main.height != height) {
			historyValid = false;
		}
		PREVIOUS.set(CURRENT);
		previousCamera = camera;
		previousJitterX = jitterX;
		previousJitterY = jitterY;
		CURRENT.set(projection).mul(viewRotation);
		camera = cameraPosition;
		if (hasPrevious && camera.distanceToSqr(previousCamera) > TELEPORT * TELEPORT) {
			historyValid = false;
		}
		hasPrevious = true;
		frame = (frame + 1) % SAMPLES;
		jitterX = (halton(frame + 1, 2) - 0.5F) * 2.0F / main.width;
		jitterY = (halton(frame + 1, 3) - 0.5F) * 2.0F / main.height;
		projection.m20(projection.m20() - jitterX);
		projection.m21(projection.m21() - jitterY);
		ranLastFrame = false;
		frameActive = true;
	}

	public static void run(Minecraft minecraft) {
		if (!frameActive) {
			return;
		}
		frameActive = false;
		RenderTarget main = minecraft.getMainRenderTarget();
		try {
			GpuDevice device = RenderSystem.getDevice();
			RenderPipeline resolve = pipeline(level, false);
			RenderPipeline present = pipeline(level, true);
			if (resolve == null || present == null) {
				broken = true;
				return;
			}
			ensureTargets(device, main.width, main.height);
			CommandEncoder encoder = device.createCommandEncoder();
			upload(device, encoder, main);
			int read = latest;
			int write = read ^ 1;
			GpuSamplerSet samplers = GpuSamplerSet.get();
			try (RenderPass pass = encoder.createRenderPass(() -> "Luceat TAA resolve", VIEWS[write], OptionalInt.empty())) {
				pass.setPipeline(resolve);
				pass.setUniform("TaaData", data);
				pass.bindTexture("CurrentSampler", main.getColorTextureView(), samplers.linear());
				pass.bindTexture("DepthSampler", main.getDepthTextureView(), samplers.nearest());
				pass.bindTexture("HistorySampler", VIEWS[read], samplers.linear());
				pass.draw(0, 3);
			}
			try (RenderPass pass = encoder.createRenderPass(() -> "Luceat TAA present", main.getColorTextureView(), OptionalInt.empty())) {
				pass.setPipeline(present);
				pass.setUniform("TaaData", data);
				pass.bindTexture("CurrentSampler", VIEWS[write], samplers.nearest());
				pass.bindTexture("DepthSampler", main.getDepthTextureView(), samplers.nearest());
				pass.bindTexture("HistorySampler", VIEWS[write], samplers.nearest());
				pass.draw(0, 3);
			}
			latest = write;
			historyValid = true;
			ranLastFrame = true;
		} catch (RuntimeException | LinkageError error) {
			broken = true;
			ranLastFrame = false;
			Luceat.LOGGER.warn("Luceat anti-aliasing could not run, so it is switched off until the game restarts", error);
		}
	}

	public static void reload() {
		PIPELINES.clear();
		broken = false;
		historyValid = false;
	}

	private static void upload(GpuDevice device, CommandEncoder encoder, RenderTarget main) {
		if (data == null) {
			data = device.createBuffer(() -> "Luceat TAA data", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, (long) DATA_SIZE);
		}
		Matrix4f inverse = new Matrix4f(CURRENT).invert();
		float blend = level.blend();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			Std140Builder builder = Std140Builder.onStack(stack, DATA_SIZE)
					.putMat4f(inverse)
					.putMat4f(PREVIOUS)
					.putVec4((float) (camera.x - previousCamera.x), (float) (camera.y - previousCamera.y), (float) (camera.z - previousCamera.z), blend)
					.putVec4(jitterX, jitterY, previousJitterX, previousJitterY)
					.putVec4(level.sharpness(), 0.0F, historyValid ? 1.0F : 0.0F, device.isZZeroToOne() ? 1.0F : 0.0F)
					.putVec4(1.0F / main.width, 1.0F / main.height, main.width, main.height);
			encoder.writeToBuffer(data.slice(), builder.get());
		}
	}

	private static void ensureTargets(GpuDevice device, int w, int h) {
		if (TEXTURES[0] != null && w == width && h == height) {
			return;
		}
		release();
		for (int i = 0; i < 2; i++) {
			final int index = i;
			TEXTURES[i] = device.createTexture(() -> "Luceat TAA history " + index, GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT, TextureFormat.RGBA8, w, h, 1, 1);
			VIEWS[i] = device.createTextureView(TEXTURES[i]);
		}
		width = w;
		height = h;
		latest = 0;
		historyValid = false;
	}

	private static void release() {
		for (int i = 0; i < 2; i++) {
			if (VIEWS[i] != null) {
				VIEWS[i].close();
				VIEWS[i] = null;
			}
			if (TEXTURES[i] != null) {
				TEXTURES[i].close();
				TEXTURES[i] = null;
			}
		}
	}

	private static RenderPipeline pipeline(AntiAliasing quality, boolean present) {
		if (builtFor != quality) {
			PIPELINES.clear();
			builtFor = quality;
		}
		String key = quality.name() + (present ? "_present" : "_resolve");
		RenderPipeline cached = PIPELINES.get(key);
		if (cached != null) {
			return cached;
		}
		try {
			RenderPipeline.Builder builder = RenderPipeline.builder()
					.withLocation("pipeline/luceat_taa_" + key.toLowerCase(java.util.Locale.ROOT))
					.withVertexShader(VERTEX)
					.withFragmentShader(FRAGMENT)
					.withSampler("CurrentSampler")
					.withSampler("DepthSampler")
					.withSampler("HistorySampler")
					.withUniform("TaaData", UniformType.UNIFORM_BUFFER)
					.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
					.withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALL))
					.withDepthStencilState(Optional.empty())
					.withCull(false)
					.withShaderDefine("LUCEAT_QUALITY", Math.max(0, quality.quality()));
			if (present) {
				builder.withShaderDefine("LUCEAT_PRESENT");
			}
			RenderPipeline built = builder.build();
			CompiledRenderPipeline compiled = RenderSystem.getDevice().precompilePipeline(built);
			if (!compiled.isValid()) {
				Luceat.LOGGER.warn("Luceat anti-aliasing: the {} shader did not compile", key);
				return null;
			}
			PIPELINES.put(key, built);
			return built;
		} catch (RuntimeException | LinkageError error) {
			Luceat.LOGGER.warn("Luceat anti-aliasing: could not build the {} pipeline", key, error);
			return null;
		}
	}

	private static float halton(int index, int base) {
		float result = 0.0F;
		float fraction = 1.0F;
		int i = index;
		while (i > 0) {
			fraction /= base;
			result += fraction * (i % base);
			i /= base;
		}
		return result;
	}

	private record GpuSamplerSet(com.mojang.blaze3d.textures.GpuSampler linear, com.mojang.blaze3d.textures.GpuSampler nearest) {
		static GpuSamplerSet get() {
			var cache = RenderSystem.getSamplerCache();
			return new GpuSamplerSet(cache.getClampToEdge(FilterMode.LINEAR), cache.getClampToEdge(FilterMode.NEAREST));
		}
	}
}
