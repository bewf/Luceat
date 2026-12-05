package me.bewf.luceat.client.light;

import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

/**
 * A coarse map of where river biomes are around the camera, one texel per biome cell.
 * Each river texel also stores the direction the river runs, taken from the shape of the
 * river itself, so the water shader can make it flow along its own bends. Rebuilt a few
 * rows a frame.
 */
public final class RiverMap {
	public static final String SAMPLER = "u_LuceatRiver";
	public static final String ORIGIN = "u_LuceatRiverOrigin";
	public static final int UNIT = 21;
	public static final int SIZE = 128;
	public static final int STEP = 4;

	private static final int ROWS_PER_CALL = 8;
	private static final long REFRESH_NANOS = 8_000_000_000L;

	private static final double HEADING_X = 0.966;
	private static final double HEADING_Z = 0.259;
	private static final int WINDOW = 2;

	private static final byte[] working = new byte[SIZE * SIZE];
	private static final byte[] packed = new byte[SIZE * SIZE * 4];
	private static final ByteBuffer upload = BufferUtils.createByteBuffer(SIZE * SIZE * 4);

	private static int texture;
	private static int workX;
	private static int workZ;
	private static int row = SIZE;
	private static int originX = Integer.MIN_VALUE;
	private static int originZ;
	private static long lastDone;
	private static ClientLevel source;

	private RiverMap() {
	}

	public static void update(ClientLevel level, Vec3 camera) {
		if (level == null) {
			return;
		}
		if (level != source) {
			source = level;
			originX = Integer.MIN_VALUE;
			row = SIZE;
		}
		if (row >= SIZE) {
			int targetX = Math.floorDiv((int) Math.floor(camera.x) - SIZE * STEP / 2, 16) * 16;
			int targetZ = Math.floorDiv((int) Math.floor(camera.z) - SIZE * STEP / 2, 16) * 16;
			boolean moved = Math.abs(targetX - originX) >= 32 || Math.abs(targetZ - originZ) >= 32 || originX == Integer.MIN_VALUE;
			if (!moved && System.nanoTime() - lastDone < REFRESH_NANOS) {
				return;
			}
			workX = targetX;
			workZ = targetZ;
			row = 0;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int sea = level.getSeaLevel();
		for (int n = 0; n < ROWS_PER_CALL && row < SIZE; n++, row++) {
			for (int column = 0; column < SIZE; column++) {
				pos.set(workX + column * STEP + STEP / 2, sea, workZ + row * STEP + STEP / 2);
				var biome = level.getBiome(pos);
				working[column + row * SIZE] = (byte) (biome.is(Biomes.RIVER) || biome.is(Biomes.FROZEN_RIVER) ? 255 : 0);
			}
		}
		if (row >= SIZE) {
			solve();
			send();
			originX = workX;
			originZ = workZ;
			lastDone = System.nanoTime();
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
		int origin = GL20.glGetUniformLocation(program, ORIGIN);
		if (origin >= 0) {
			GL20.glUniform2i(origin, originX == Integer.MIN_VALUE ? 0 : originX, originZ);
		}
	}

	public static boolean ready() {
		return originX != Integer.MIN_VALUE;
	}

	private static void ensureTexture() {
		if (texture != 0) {
			return;
		}
		int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int previousAlignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
		int previousRow = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
		int previousSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
		int previousSkipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
		int previousBuffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
		GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
		GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
		texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, SIZE, SIZE, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, BufferUtils.createByteBuffer(SIZE * SIZE * 4));
		GL13.glActiveTexture(previousUnit);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, previousAlignment);
		GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, previousRow);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, previousSkipRows);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, previousSkipPixels);
		GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, previousBuffer);
	}

	private static int at(int x, int z) {
		return working[Math.max(0, Math.min(SIZE - 1, x)) + Math.max(0, Math.min(SIZE - 1, z)) * SIZE] == 0 ? 0 : 1;
	}

	private static void solve() {
		for (int z = 0; z < SIZE; z++) {
			for (int x = 0; x < SIZE; x++) {
				int index = (x + z * SIZE) * 4;
				if (working[x + z * SIZE] == 0) {
					packed[index] = (byte) 128;
					packed[index + 1] = (byte) 128;
					packed[index + 2] = 0;
					packed[index + 3] = (byte) 255;
					continue;
				}
				double xx = 0.0;
				double xz = 0.0;
				double zz = 0.0;
				for (int dz = -WINDOW; dz <= WINDOW; dz++) {
					for (int dx = -WINDOW; dx <= WINDOW; dx++) {
						double gx = at(x + dx + 1, z + dz) - at(x + dx - 1, z + dz);
						double gz = at(x + dx, z + dz + 1) - at(x + dx, z + dz - 1);
						xx += gx * gx;
						xz += gx * gz;
						zz += gz * gz;
					}
				}
				double headingX = HEADING_X;
				double headingZ = HEADING_Z;
				if (xx + zz > 1.0e-6) {
					double across = 0.5 * Math.atan2(2.0 * xz, xx - zz);
					double along = across + Math.PI * 0.5;
					headingX = Math.cos(along);
					headingZ = Math.sin(along);
					if (headingX * HEADING_X + headingZ * HEADING_Z < 0.0) {
						headingX = -headingX;
						headingZ = -headingZ;
					}
				}
				packed[index] = (byte) Math.round(128.0 + 127.0 * headingX);
				packed[index + 1] = (byte) Math.round(128.0 + 127.0 * headingZ);
				packed[index + 2] = (byte) 255;
				packed[index + 3] = (byte) 255;
			}
		}
	}

	private static void send() {
		ensureTexture();
		upload.clear();
		upload.put(packed).flip();
		int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int previousAlignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
		int previousRow = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
		int previousSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
		int previousSkipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
		int previousBuffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
		GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
		GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, upload);
		GL13.glActiveTexture(previousUnit);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, previousAlignment);
		GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, previousRow);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, previousSkipRows);
		GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, previousSkipPixels);
		GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, previousBuffer);
	}
}
