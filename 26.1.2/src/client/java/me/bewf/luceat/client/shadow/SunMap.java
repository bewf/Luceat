package me.bewf.luceat.client.shadow;

import java.util.Optional;
import java.util.OptionalInt;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import me.bewf.luceat.client.light.GlLookups;
import me.bewf.luceat.Luceat;
import me.bewf.luceat.client.compat.IrisCompat;
import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.light.SunLight;
import me.bewf.luceat.client.sky.CloudUniform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

/**
 * A depth map of the blocks as the sun sees them, so terrain shadows keep the shape of the
 * leaves and fences that cast them as far out as the map reaches. A new one is drawn a strip
 * per frame into a second texture, which takes over once it is complete.
 */
public final class SunMap {
	public static final String SAMPLER = "u_LuceatSunMap";
	private static final int UNIT = 24;
	private static final Identifier VERTEX = Identifier.withDefaultNamespace("core/screenquad");
	private static final Identifier FRAGMENT = Identifier.fromNamespaceAndPath("luceat", "core/sunmap");
	private static final float FAR = 80.0F;
	private static final int DATA_SIZE = 96;

	private static final GpuTexture[] textures = new GpuTexture[2];
	private static final GpuTextureView[] views = new GpuTextureView[2];
	private static final Aim[] aims = { new Aim(), new Aim() };
	private static RenderPipeline pipeline;
	private static GpuBuffer data;
	private static int program;
	private static int side;
	private static int front;
	private static int strip = -1;
	private static int age;
	private static boolean ready;
	private static boolean broken;

	private static final class Aim {
		private final float[] sun = new float[3];
		private int x;
		private int y;
		private int z;
		private int revision;
		private float half;
		private float midU;
		private float midV;
	}

	private SunMap() {
	}

	public static void reload() {
		pipeline = null;
		broken = false;
		ready = false;
		strip = -1;
	}

	public static void render(Minecraft minecraft) {
		LuceatConfig config = LuceatConfig.get();
		ClientLevel level = minecraft.level;
		if (broken || !config.enabled || !config.sunShadows || level == null || level.dimension() != Level.OVERWORLD || IrisCompat.packOn()) {
			ready = false;
			strip = -1;
			return;
		}
		float[] sun = SunLight.values(level, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false), config);
		if (sun[1] <= 0.02F) {
			return;
		}
		try {
			RenderPipeline built = pipeline();
			if (built == null) {
				broken = true;
				return;
			}
			GpuDevice device = RenderSystem.getDevice();
			boolean fine = config.shadowDistance >= 56;
			allocate(device, fine ? 2048 : 1024);
			int strips = fine ? 16 : 8;
			Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
			age++;
			if (strip < 0) {
				if (ready && !stale(aims[front], camera, sun)) {
					return;
				}
				aim(aims[1 - front], camera, sun, fine ? 56.0F : 40.0F, side);
				strip = 0;
			}
			CommandEncoder encoder = device.createCommandEncoder();
			upload(device, encoder, aims[1 - front]);
			// the first map is drawn whole, there is nothing to show while it fills
			int until = ready ? strip + 1 : strips;
			draw(encoder, built, strip * (side / strips), (until - strip) * (side / strips));
			strip = until;
			if (strip >= strips) {
				front = 1 - front;
				strip = -1;
				age = 0;
				ready = true;
			}
		} catch (RuntimeException | LinkageError error) {
			broken = true;
			ready = false;
			Luceat.LOGGER.warn("Luceat sun map could not run, so sun shadows use the coarse ones until the game restarts", error);
		}
	}

	private static boolean stale(Aim shown, Vec3 camera, float[] sun) {
		float turn = sun[0] * shown.sun[0] + sun[1] * shown.sun[1] + sun[2] * shown.sun[2];
		return Math.abs(camera.x - shown.x) > 6.0 || Math.abs(camera.y - shown.y) > 6.0 || Math.abs(camera.z - shown.z) > 6.0
				|| turn < 0.9999966F || ShadowVolume.revision() != shown.revision && age > 2 || age > 240;
	}

	private static void aim(Aim aim, Vec3 camera, float[] sun, float half, int texels) {
		aim.x = Math.floorDiv((int) Math.floor(camera.x), 4) * 4;
		aim.y = Math.floorDiv((int) Math.floor(camera.y), 4) * 4;
		aim.z = Math.floorDiv((int) Math.floor(camera.z), 4) * 4;
		aim.revision = ShadowVolume.revision();
		aim.half = half;
		System.arraycopy(sun, 0, aim.sun, 0, 3);
		// moving in whole texels keeps shadow edges from crawling when a new map takes over
		float[] axes = axes(aim);
		double texel = 2.0 * half / texels;
		aim.midU = (float) (Math.rint((camera.x * axes[0] + camera.y * axes[1] + camera.z * axes[2]) / texel) * texel
				- ((double) aim.x * axes[0] + (double) aim.y * axes[1] + (double) aim.z * axes[2]));
		aim.midV = (float) (Math.rint((camera.x * axes[3] + camera.y * axes[4] + camera.z * axes[5]) / texel) * texel
				- ((double) aim.x * axes[3] + (double) aim.y * axes[4] + (double) aim.z * axes[5]));
	}

	/** Right and up as seen from the sun, so the map faces it squarely. */
	private static float[] axes(Aim aim) {
		float flat = (float) Math.hypot(aim.sun[0], aim.sun[1]);
		float ux = flat > 0.001F ? -aim.sun[1] / flat : 1.0F;
		float uy = flat > 0.001F ? aim.sun[0] / flat : 0.0F;
		return new float[] { ux, uy, 0.0F, aim.sun[2] * uy, -aim.sun[2] * ux, aim.sun[1] * ux - aim.sun[0] * uy };
	}

	private static void upload(GpuDevice device, CommandEncoder encoder, Aim aim) {
		if (data == null) {
			data = device.createBuffer(() -> "Luceat sun map data", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, (long) DATA_SIZE);
		}
		float[] axes = axes(aim);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			Std140Builder builder = Std140Builder.onStack(stack, DATA_SIZE)
					.putVec4(axes[0], axes[1], axes[2], aim.half)
					.putVec4(axes[3], axes[4], axes[5], FAR)
					.putVec4(aim.sun[0], aim.sun[1], aim.sun[2], 0.0F)
					.putIVec4(aim.x, aim.y, aim.z, 0)
					.putIVec4(ShadowVolume.centreX(), ShadowVolume.centreY(), ShadowVolume.centreZ(), ShadowVolume.HALF)
					.putVec4(aim.midU, aim.midV, 0.0F, 0.0F);
			encoder.writeToBuffer(data.slice(), builder.get());
		}
	}

	private static void draw(CommandEncoder encoder, RenderPipeline built, int from, int height) {
		int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		GL20.glUseProgram(program);
		ShadowVolume.bind(program);
		PatternAtlas.bind(program);
		ShapeMasks.bind(program);
		GL20.glUseProgram(previous);
		try (RenderPass pass = encoder.createRenderPass(() -> "Luceat sun map", views[1 - front], OptionalInt.empty())) {
			pass.setPipeline(built);
			pass.setUniform("SunMapData", data);
			pass.enableScissor(0, from, side, height);
			pass.draw(0, 3);
		}
	}

	/** Where a point sits from the block the finished map measures from. */
	public static float[] offset(Vec3 point) {
		Aim aim = aims[front];
		return new float[] { (float) (point.x - aim.x), (float) (point.y - aim.y), (float) (point.z - aim.z) };
	}

	/** Hands the finished map to the terrain shader, which must be the program in use. */
	public static void bind(int target) {
		int location = GlLookups.location(target, SAMPLER);
		if (location < 0) {
			return;
		}
		GL20.glUniform1i(location, UNIT);
		int previousUnit = GlLookups.activeUnit();
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, ready && textures[front] instanceof GlTexture texture ? texture.glId() : 0);
		if (ready) {
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		}
		GL13.glActiveTexture(previousUnit);
		Aim aim = aims[front];
		float[] axes = axes(aim);
		GL20.glUniform4f(GlLookups.location(target, "u_LuceatSunMapU"), axes[0], axes[1], axes[2], aim.half);
		GL20.glUniform4f(GlLookups.location(target, "u_LuceatSunMapV"), axes[3], axes[4], axes[5], FAR);
		GL20.glUniform4f(GlLookups.location(target, "u_LuceatSunMapS"), aim.sun[0], aim.sun[1], aim.sun[2], ready ? 1.0F : 0.0F);
		GL30.glUniform3i(GlLookups.location(target, "u_LuceatSunMapCell"), aim.x, aim.y, aim.z);
		GL20.glUniform2f(GlLookups.location(target, "u_LuceatSunMapMid"), aim.midU, aim.midV);
	}

	private static void allocate(GpuDevice device, int wanted) {
		if (wanted == side && textures[0] != null) {
			return;
		}
		for (int i = 0; i < 2; i++) {
			if (textures[i] != null) {
				views[i].close();
				textures[i].close();
			}
			textures[i] = device.createTexture(() -> "Luceat sun map", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT, TextureFormat.RGBA8, wanted, wanted, 1, 1);
			views[i] = device.createTextureView(textures[i]);
		}
		side = wanted;
		ready = false;
		strip = -1;
	}

	private static RenderPipeline pipeline() {
		if (pipeline != null) {
			return pipeline;
		}
		RenderPipeline built = RenderPipeline.builder()
				.withLocation("pipeline/luceat_sunmap")
				.withVertexShader(VERTEX)
				.withFragmentShader(FRAGMENT)
				.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
				.withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALL))
				.withDepthStencilState(Optional.empty())
				.withCull(false)
				.withUniform("SunMapData", UniformType.UNIFORM_BUFFER)
				.withShaderDefine("DIM", ShadowVolume.DIMENSION)
				.withShaderDefine("RES", ShapeMasks.RES)
				.withShaderDefine("PER_ROW", ShapeMasks.PER_ROW)
				.withShaderDefine("TILE_W", ShapeMasks.TILE_WIDTH)
				.withShaderDefine("TILE_H", ShapeMasks.TILE_HEIGHT)
				.build();
		CompiledRenderPipeline compiled = RenderSystem.getDevice().precompilePipeline(built);
		if (!compiled.isValid()) {
			Luceat.LOGGER.warn("Luceat sun map: the shader did not compile");
			return null;
		}
		program = CloudUniform.programId(compiled);
		if (program <= 0) {
			return null;
		}
		GlLookups.forget();
		pipeline = built;
		return built;
	}
}
