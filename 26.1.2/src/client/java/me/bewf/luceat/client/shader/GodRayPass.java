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
import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.light.SunLight;
import me.bewf.luceat.client.shadow.SunCache;
import me.bewf.luceat.client.shadow.SunMap;
import me.bewf.luceat.client.sky.CloudUniform;
import me.bewf.luceat.client.sky.GroundFog;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

public final class GodRayPass {
	private static final Identifier VERTEX = Identifier.withDefaultNamespace("core/screenquad");
	private static final Identifier FRAGMENT = Identifier.fromNamespaceAndPath("luceat", "core/godrays");
	private static final int DATA_SIZE = 192;
	private static final int STEPS = 20;
	private static final int ROOFED_STEPS = 28;
	private static final float[][] AROUND_EYE = {
		{0.0F, 0.0F}, {-1.5F, 0.0F}, {1.5F, 0.0F}, {-3.0F, 0.0F}, {3.0F, 0.0F},
		{0.0F, 1.5F}, {0.0F, 3.0F}, {-1.5F, 1.5F}, {1.5F, 1.5F}
	};

	private static final Map<String, RenderPipeline> PIPELINES = new HashMap<>();
	private static final Matrix4f INVERSE = new Matrix4f();
	private static final Matrix4f FORWARD = new Matrix4f();
	private static final Vector4f ON_SCREEN = new Vector4f();

	private static Vec3 camera = Vec3.ZERO;
	private static GpuBuffer data;
	private static GpuTexture rays;
	private static GpuTextureView raysView;
	private static GpuTexture scratch;
	private static GpuTextureView scratchView;
	private static int width;
	private static int height;
	private static int program;
	private static boolean captured;
	private static boolean broken;
	private static float open;
	private static float boost = 1.0F;
	private static float gate;
	private static float burst;
	private static float room;

	private GodRayPass() {
	}

	public static void capture(Matrix4f projection, Matrix4f viewRotation, Vec3 position) {
		FORWARD.set(projection).mul(viewRotation);
		FORWARD.invert(INVERSE);
		camera = position;
		captured = true;
	}

	public static void run(Minecraft minecraft) {
		boolean current = captured;
		captured = false;
		LuceatConfig config = LuceatConfig.get();
		ClientLevel level = minecraft.level;
		RenderTarget main = minecraft.getMainRenderTarget();
		if (!current || broken || !config.enabled || !config.sunShadows || config.godRays <= 0.0F || IrisCompat.packOn()
				|| level == null || level.dimension() != Level.OVERWORLD || minecraft.player == null || main == null || main.width <= 1 || main.height <= 1 || !SunCache.ready()) {
			return;
		}
		float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float[] sun = SunLight.values(level, partial, config);
		// a window can light the air in view while the eye itself stands in the dark
		Vec3 look = minecraft.player.getLookAngle();
		Vec3 side = new Vec3(-look.z, 0.0, look.x).normalize();
		int sky = 0;
		for (int ahead = 0; ahead <= 12; ahead += 4) {
			for (int across = -4; across <= 4; across += 4) {
				sky = Math.max(sky, level.getBrightness(LightLayer.SKY, BlockPos.containing(camera.add(look.scale(ahead)).add(side.scale(across)))));
			}
		}
		open += (Math.min(1.0F, sky / 4.0F) - open) * 0.05F;
		boolean wet = minecraft.player.isUnderWater();
		float hidden = hiddenSun(sun);
		float haze = haze(sun[1]);
		float mist = smooth(0.35F, 0.9F, haze);
		gate += (Math.max(mist, 0.5F + 0.5F * smooth(0.02F, 0.18F, Math.max(hidden, 1.0F - SunCache.openness()))) - gate) * 0.04F;
		burst += (Math.max(0.6F * mist, smooth(0.0F, 0.35F, hidden)) - burst) * 0.06F;
		room += ((roofed(level) ? 1.0F : 0.0F) - room) * 0.04F;
		// the shafts last until the sun touches the horizon, later than its light on the ground
		float strength = config.godRays * smooth(0.0F, 0.08F, sun[1]) * SunLight.weather(level, partial) * open * (wet ? 1.0F : gate);
		boost += (4.6F - 3.7F * SunCache.openness() * SunCache.openness() - boost) * 0.02F;
		if (strength <= 0.004F) {
			return;
		}
		try {
			RenderPipeline trace = pipeline("trace");
			RenderPipeline composite = pipeline("composite");
			RenderPipeline copy = pipeline("copy");
			if (trace == null || composite == null || copy == null || program <= 0) {
				broken = true;
				return;
			}
			GpuDevice device = RenderSystem.getDevice();
			ensureTargets(device, main.width, main.height);
			CommandEncoder encoder = device.createCommandEncoder();
			float enclosed = Math.max(room, smooth(0.05F, 0.4F, 1.0F - SunCache.openness()));
			upload(device, encoder, sun, strength, haze, wet, config.rayDust ? enclosed : 0.0F, ceiling(sun[1], wet, enclosed, config.godRays) * (wet ? 1.0F : 1.0F + 0.35F * room));
			var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
			bindSunVolume();
			try (RenderPass pass = encoder.createRenderPass(() -> "Luceat god rays", raysView, OptionalInt.empty())) {
				pass.setPipeline(trace);
				pass.setUniform("GodRayData", data);
				pass.bindTexture("DepthSampler", main.getDepthTextureView(), nearest);
				pass.bindTexture("InSampler", main.getColorTextureView(), nearest);
				pass.draw(0, 3);
			}
			try (RenderPass pass = encoder.createRenderPass(() -> "Luceat god rays blend", scratchView, OptionalInt.empty())) {
				pass.setPipeline(composite);
				pass.setUniform("GodRayData", data);
				pass.bindTexture("DepthSampler", main.getDepthTextureView(), nearest);
				pass.bindTexture("InSampler", main.getColorTextureView(), nearest);
				pass.bindTexture("RaySampler", raysView, nearest);
				pass.draw(0, 3);
			}
			try (RenderPass pass = encoder.createRenderPass(() -> "Luceat god rays copy", main.getColorTextureView(), OptionalInt.empty())) {
				pass.setPipeline(copy);
				pass.bindTexture("InSampler", scratchView, nearest);
				pass.draw(0, 3);
			}
		} catch (RuntimeException | LinkageError error) {
			broken = true;
			Luceat.LOGGER.warn("Luceat god rays could not run, so they are switched off until the game restarts", error);
		}
	}

	public static void reload() {
		PIPELINES.clear();
		broken = false;
	}

	private static float hiddenSun(float[] sun) {
		double length = Math.max(Math.hypot(sun[0], sun[2]), 0.001);
		double sideX = -sun[2] / length;
		double sideZ = sun[0] / length;
		float total = 0.0F;
		int count = 0;
		for (float[] offset : AROUND_EYE) {
			float light = SunCache.lightAt(camera.x + sideX * offset[0], camera.y + offset[1], camera.z + sideZ * offset[0]);
			if (light >= 0.0F) {
				total += 1.0F - light;
				count++;
			}
		}
		return count == 0 ? 0.0F : total / count;
	}

	private static boolean roofed(ClientLevel level) {
		BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
		for (int up = 1; up <= 20; up++) {
			BlockState state = level.getBlockState(above.set(camera.x, camera.y + up, camera.z));
			if (state.canOcclude() && !state.is(BlockTags.LOGS)) {
				return true;
			}
		}
		return false;
	}

	private static float haze(float sunHeight) {
		float twilight = 1.0F + 1.1F * (1.0F - smooth(0.0F, 0.4F, sunHeight)) * smooth(-0.25F, 0.0F, sunHeight);
		float height = (float) Math.exp(-0.04 * Math.max(-10.0, Math.min(camera.y - 62.0, 200.0)));
		return Math.min(1.2F, GroundFog.current() * twilight * height);
	}

	/** The most the shafts may add to the picture, far lower in the open where they cover the whole view. */
	private static float ceiling(float sunHeight, boolean wet, float enclosed, float setting) {
		float open = 0.22F + 0.1F * (1.0F - smooth(0.1F, 0.55F, sunHeight));
		return (wet ? 0.45F : open + (0.45F - open) * enclosed) * (0.4F + setting);
	}

	private static float smooth(float from, float to, float value) {
		float t = Math.max(0.0F, Math.min(1.0F, (value - from) / (to - from)));
		return t * t * (3.0F - 2.0F * t);
	}

	/** Blaze3d has no 3D samplers, so the sun volume is bound behind its back on a unit it does not use. */
	private static void bindSunVolume() {
		int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		GL20.glUseProgram(program);
		SunCache.bind(program);
		SunMap.bind(program);
		GL20.glUseProgram(previous);
	}

	private static void upload(GpuDevice device, CommandEncoder encoder, float[] sun, float strength, float haze, boolean wet, float dust, float ceiling) {
		if (data == null) {
			data = device.createBuffer(() -> "Luceat god ray data", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, (long) DATA_SIZE);
		}
		float low = Math.max(0.0F, Math.min(1.0F, (0.55F - sun[1]) / 0.47F));
		float red = wet ? 0.35F : 1.0F;
		float green = wet ? 0.72F : 0.92F - 0.22F * low;
		float blue = wet ? 0.86F : 0.70F - 0.42F * low;
		float high = Math.max(0.0F, Math.min(1.0F, (sun[1] - 0.7F) / 0.25F));
		float power = strength * (wet ? 0.65F : (0.55F + 0.75F * low) * (1.0F - 0.5F * high) * (boost + (3.8F - boost) * room) * (1.0F + 0.8F * haze));
		float time = (float) (System.nanoTime() / 1.0E9 % 1024.0);
		// where the sun sits on screen, for the streaks that fan out from it
		FORWARD.transform(ON_SCREEN.set(sun[0], sun[1], sun[2], 0.0F));
		float beams = wet || ON_SCREEN.w <= 0.0F ? 0.0F : Math.min(1.0F, strength * 4.0F) * (0.16F + 0.14F * low);
		if (beams <= 0.0F) {
			ON_SCREEN.set(0.0F, 0.0F, 0.0F, 1.0F);
		}
		float[] corner = SunMap.offset(camera);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			Std140Builder builder = Std140Builder.onStack(stack, DATA_SIZE)
					.putMat4f(INVERSE)
					.putVec4(sun[0], sun[1], sun[2], 0.45F + 0.55F * burst)
					.putVec4((float) (camera.x - SunCache.originX()), (float) (camera.y - SunCache.originY()), (float) (camera.z - SunCache.originZ()), time)
					.putVec4(red, green, blue, power)
					.putVec4(device.isZZeroToOne() ? 1.0F : 0.0F, wet ? 1.0F : 0.0F, TaaPass.jitterPhase(), room > 0.5F ? ROOFED_STEPS : STEPS)
					.putVec4(wrap(camera.x), (float) camera.y, wrap(camera.z), dust)
					.putVec4(0.6F * room, (26.0F - 21.0F * room) / (1.0F + haze), 0.03F + 0.22F * room, 0.45F - 0.3F * room)
					.putVec4(ceiling, ON_SCREEN.x / ON_SCREEN.w * 0.5F + 0.5F, ON_SCREEN.y / ON_SCREEN.w * 0.5F + 0.5F, beams)
					.putVec4(corner[0], corner[1], corner[2], room);
			encoder.writeToBuffer(data.slice(), builder.get());
		}
	}

	private static float wrap(double value) {
		return (float) (value - Math.floor(value / 128.0) * 128.0);
	}

	private static void ensureTargets(GpuDevice device, int w, int h) {
		if (scratch != null && w == width && h == height) {
			return;
		}
		release();
		int usage = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;
		rays = device.createTexture(() -> "Luceat god rays", usage, TextureFormat.RGBA8, (w + 1) / 2, (h + 1) / 2, 1, 1);
		raysView = device.createTextureView(rays);
		scratch = device.createTexture(() -> "Luceat god ray scratch", usage, TextureFormat.RGBA8, w, h, 1, 1);
		scratchView = device.createTextureView(scratch);
		width = w;
		height = h;
	}

	private static void release() {
		if (scratchView != null) {
			raysView.close();
			rays.close();
			scratchView.close();
			scratch.close();
			scratchView = null;
			scratch = null;
		}
	}

	private static RenderPipeline pipeline(String key) {
		RenderPipeline cached = PIPELINES.get(key);
		if (cached != null) {
			return cached;
		}
		try {
			RenderPipeline.Builder builder = RenderPipeline.builder()
					.withLocation("pipeline/luceat_godrays_" + key)
					.withVertexShader(VERTEX)
					.withFragmentShader(FRAGMENT)
					.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
					.withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALL))
					.withDepthStencilState(Optional.empty())
					.withCull(false);
			switch (key) {
				case "trace" -> builder.withSampler("DepthSampler").withSampler("InSampler").withUniform("GodRayData", UniformType.UNIFORM_BUFFER);
				case "composite" -> builder.withSampler("DepthSampler").withSampler("InSampler").withSampler("RaySampler")
						.withUniform("GodRayData", UniformType.UNIFORM_BUFFER).withShaderDefine("LUCEAT_COMPOSITE");
				default -> builder.withSampler("InSampler").withShaderDefine("LUCEAT_COPY");
			}
			RenderPipeline built = builder.build();
			CompiledRenderPipeline compiled = RenderSystem.getDevice().precompilePipeline(built);
			if (!compiled.isValid()) {
				Luceat.LOGGER.warn("Luceat god rays: the {} shader did not compile", key);
				return null;
			}
			if (key.equals("trace")) {
				program = CloudUniform.programId(compiled);
				me.bewf.luceat.client.light.GlLookups.forget();
			}
			PIPELINES.put(key, built);
			return built;
		} catch (RuntimeException | LinkageError error) {
			Luceat.LOGGER.warn("Luceat god rays: could not build the {} pipeline", key, error);
			return null;
		}
	}
}
