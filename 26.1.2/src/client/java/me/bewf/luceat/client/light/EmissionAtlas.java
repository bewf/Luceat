package me.bewf.luceat.client.light;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.GpuTexture;

import me.bewf.luceat.Luceat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Four bytes per block-atlas texel, sampled by the terrain shader with the same texture
 * coordinates as the block atlas. Red is how much the texel gives off light (from
 * {@link EmissionMask}). Green and blue are the brightness slope along the texture's
 * horizontal and vertical axes, centred on 128, used to tilt the surface normal. Alpha is
 * 255 for ordinary textures. Portal textures instead store their texel position inside the
 * sprite in green and blue and 128 plus log2 of their size in alpha, so the shader can
 * look deeper into them without leaving the sprite.
 */
public final class EmissionAtlas {
	public static final String SAMPLER = "u_LuceatEmitTex";
	public static final int UNIT = 20;

	private static final int MAX_FRAMES = 64;
	private static final int[] UNPACK = {
		GL11.GL_UNPACK_ALIGNMENT, GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS,
		GL11.GL_UNPACK_SKIP_PIXELS
	};

	private static int texture;
	private static GpuTexture builtFor;
	private static volatile GpuTexture building;
	private static volatile Result ready;

	private record Entry(Identifier name, int x, int y, int width, int height) {
	}

	private record Result(GpuTexture source, int width, int height, byte[] pixels) {
	}

	private EmissionAtlas() {
	}

	public static void update() {
		if (!LightVolume.capable()) {
			return;
		}
		TextureAtlas atlas = blockAtlas();
		GpuTexture source = atlas == null ? null : atlas.getTexture();
		if (source == null) {
			return;
		}
		Result done = ready;
		if (done != null) {
			ready = null;
			building = null;
			if (done.source() == source) {
				upload(done);
			}
		}
		if (source != builtFor && source != building) {
			start(atlas, source);
		}
	}

	public static void bind(int program) {
		ensureTexture();
		int location = GL20.glGetUniformLocation(program, SAMPLER);
		if (location < 0) {
			return;
		}
		int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		GL20.glUniform1i(location, UNIT);
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL13.glActiveTexture(previousUnit);
	}

	private static void ensureTexture() {
		if (texture != 0) {
			return;
		}
		int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int previousAlignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
		texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, flat());
		GL13.glActiveTexture(previousUnit);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, previousAlignment);
	}

	private static ByteBuffer flat() {
		ByteBuffer data = BufferUtils.createByteBuffer(4);
		data.put((byte) 0).put((byte) 128).put((byte) 128).put((byte) 0).flip();
		return data;
	}

	private static TextureAtlas blockAtlas() {
		AbstractTexture found = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
		return found instanceof TextureAtlas atlas ? atlas : null;
	}

	private static void start(TextureAtlas atlas, GpuTexture source) {
		ResourceManager manager = Minecraft.getInstance().getResourceManager();
		List<Entry> entries = new ArrayList<>();
		for (Identifier file : manager.listResources("textures/block", id -> id.getPath().endsWith(".png")).keySet()) {
			String path = file.getPath();
			Identifier name = Identifier.fromNamespaceAndPath(file.getNamespace(), path.substring("textures/".length(), path.length() - ".png".length()));
			TextureAtlasSprite sprite = atlas.getSprite(name);
			if (sprite == null || !sprite.contents().name().equals(name)) {
				continue;
			}
			entries.add(new Entry(name, sprite.getX(), sprite.getY(), sprite.contents().width(), sprite.contents().height()));
		}
		int width = source.getWidth(0);
		int height = source.getHeight(0);
		building = source;
		Thread worker = new Thread(() -> {
			try {
				ready = new Result(source, width, height, render(entries, width, height));
			} catch (RuntimeException e) {
				Luceat.LOGGER.warn("Could not build the emission atlas", e);
				building = null;
				builtFor = source;
			}
		}, "Luceat emission atlas");
		worker.setDaemon(true);
		worker.start();
	}

	private static byte[] render(List<Entry> entries, int width, int height) {
		byte[] pixels = new byte[width * height * 4];
		for (int i = 0; i < pixels.length; i += 4) {
			pixels[i + 1] = (byte) 128;
			pixels[i + 2] = (byte) 128;
		}
		for (Entry entry : entries) {
			try (NativeImage image = TextureFiles.read(entry.name())) {
				if (image == null || image.getWidth() != entry.width() || image.getHeight() < entry.height()) {
					continue;
				}
				int frameWidth = entry.width();
				int frameHeight = entry.height();
				int frames = Math.min(MAX_FRAMES, Math.max(1, image.getHeight() / frameHeight));
				float[] sum = new float[frameWidth * frameHeight];
				int[] frame = new int[frameWidth * frameHeight];
				for (int f = 0; f < frames; f++) {
					for (int y = 0; y < frameHeight; y++) {
						for (int x = 0; x < frameWidth; x++) {
							frame[x + y * frameWidth] = image.getPixel(x, f * frameHeight + y);
						}
					}
					float[] weights = EmissionMask.of(frame, frameWidth, frameHeight).weights();
					for (int i = 0; i < sum.length; i++) {
						sum[i] += weights[i];
					}
				}
				boolean portal = entry.name().getPath().equals("block/nether_portal") && frameWidth == frameHeight && frameWidth <= 256 && Integer.bitCount(frameWidth) == 1;
				int sizeLog = Integer.numberOfTrailingZeros(frameWidth);
				float[] slopeX = new float[frameWidth * frameHeight];
				float[] slopeY = new float[frameWidth * frameHeight];
				if (frames == 1) {
					slopes(image, frameWidth, frameHeight, slopeX, slopeY);
				}
				for (int y = 0; y < frameHeight; y++) {
					int row = entry.y() + y;
					if (row < 0 || row >= height) {
						continue;
					}
					for (int x = 0; x < frameWidth; x++) {
						int column = entry.x() + x;
						if (column >= 0 && column < width) {
							int at = (column + row * width) * 4;
							int local = x + y * frameWidth;
							pixels[at] = (byte) Math.round(255.0F * sum[local] / frames);
							pixels[at + 1] = (byte) Math.round(128.0F + 127.0F * slopeX[local]);
							pixels[at + 2] = (byte) Math.round(128.0F + 127.0F * slopeY[local]);
							pixels[at + 3] = (byte) 255;
							if (portal) {
								pixels[at + 1] = (byte) x;
								pixels[at + 2] = (byte) y;
								pixels[at + 3] = (byte) (128 + sizeLog);
							}
						}
					}
				}
			}
		}
		return pixels;
	}

	// Sobel slope of the texture's brightness, kept inside the sprite so edges do not pick up neighbours
	private static void slopes(NativeImage image, int width, int height, float[] slopeX, float[] slopeY) {
		float[] heights = new float[width * height];
		boolean[] solid = new boolean[width * height];
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int argb = image.getPixel(x, y);
				int i = x + y * width;
				solid[i] = (argb >>> 24) >= 128;
				heights[i] = (0.299F * ((argb >> 16) & 255) + 0.587F * ((argb >> 8) & 255) + 0.114F * (argb & 255)) / 255.0F;
			}
		}
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int i = x + y * width;
				if (!solid[i]) {
					continue;
				}
				float gx = 0.0F;
				float gy = 0.0F;
				for (int k = -1; k <= 1; k++) {
					float weight = k == 0 ? 2.0F : 1.0F;
					gx += weight * (sample(heights, solid, width, height, x + 1, y + k, i) - sample(heights, solid, width, height, x - 1, y + k, i));
					gy += weight * (sample(heights, solid, width, height, x + k, y + 1, i) - sample(heights, solid, width, height, x + k, y - 1, i));
				}
				slopeX[i] = Math.max(-1.0F, Math.min(gx / 4.0F, 1.0F));
				slopeY[i] = Math.max(-1.0F, Math.min(gy / 4.0F, 1.0F));
			}
		}
	}

	private static float sample(float[] heights, boolean[] solid, int width, int height, int x, int y, int fallback) {
		int cx = Math.max(0, Math.min(x, width - 1));
		int cy = Math.max(0, Math.min(y, height - 1));
		int i = cx + cy * width;
		return solid[i] ? heights[i] : heights[fallback];
	}

	private static void upload(Result result) {
		ByteBuffer data = BufferUtils.createByteBuffer(result.pixels().length);
		data.put(result.pixels()).flip();
		int[] previousStore = new int[UNPACK.length];
		for (int i = 0; i < UNPACK.length; i++) {
			previousStore[i] = GL11.glGetInteger(UNPACK[i]);
			GL11.glPixelStorei(UNPACK[i], i == 0 ? 1 : 0);
		}
		ensureTexture();
		int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, result.width(), result.height(), 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, data);
		GL13.glActiveTexture(previousUnit);
		for (int i = 0; i < UNPACK.length; i++) {
			GL11.glPixelStorei(UNPACK[i], previousStore[i]);
		}
		builtFor = result.source();
	}
}
