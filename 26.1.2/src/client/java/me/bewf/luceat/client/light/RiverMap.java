package me.bewf.luceat.client.light;

import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

/**
 * A coarse map of where river biomes are around the camera, one texel per biome cell,
 * so the water shader can make rivers flow in one direction. Rebuilt a few rows a frame.
 */
public final class RiverMap {
	public static final String SAMPLER = "u_LuceatRiver";
	public static final String ORIGIN = "u_LuceatRiverOrigin";
	public static final int UNIT = 21;
	public static final int SIZE = 64;
	public static final int STEP = 4;

	private static final int ROWS_PER_CALL = 8;
	private static final long REFRESH_NANOS = 8_000_000_000L;

	private static final byte[] working = new byte[SIZE * SIZE];
	private static final ByteBuffer upload = BufferUtils.createByteBuffer(SIZE * SIZE);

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
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
		texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8, SIZE, SIZE, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, BufferUtils.createByteBuffer(SIZE * SIZE));
		GL13.glActiveTexture(previousUnit);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, previousAlignment);
	}

	private static void send() {
		ensureTexture();
		upload.clear();
		upload.put(working).flip();
		int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int previousAlignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
		int previousRow = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
		GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, SIZE, SIZE, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, upload);
		GL13.glActiveTexture(previousUnit);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, previousAlignment);
		GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, previousRow);
	}
}
