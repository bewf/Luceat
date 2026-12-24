package me.bewf.luceat.client.light;

import java.nio.ByteBuffer;
import java.util.Arrays;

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
	private static final int SMOOTH = 10;
	private static final double SIGMA = 4.0;
	private static final double MIN_TRACE = 0.003;
	private static final int SETTLE_PASSES = 2;
	private static final double STRAIGHT_FROM = 0.1;
	private static final double STRAIGHT_TO = 0.35;

	private static final byte[] working = new byte[SIZE * SIZE];
	private static final byte[] packed = new byte[SIZE * SIZE * 4];
	private static final ByteBuffer upload = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
	private static final double[] KERNEL = gaussian();
	private static final float[] tensorXX = new float[SIZE * SIZE];
	private static final float[] tensorXZ = new float[SIZE * SIZE];
	private static final float[] tensorZZ = new float[SIZE * SIZE];
	private static final float[] blurred = new float[SIZE * SIZE];
	private static final double[] headingX = new double[SIZE * SIZE];
	private static final double[] headingZ = new double[SIZE * SIZE];
	private static final double[] settledX = new double[SIZE * SIZE];
	private static final double[] settledZ = new double[SIZE * SIZE];
	private static final double[] pull = new double[SIZE * SIZE];
	private static final double[] settledPull = new double[SIZE * SIZE];
	private static final boolean[] placed = new boolean[SIZE * SIZE];
	private static final int[] queue = new int[SIZE * SIZE];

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
		return working[clampIndex(x) + clampIndex(z) * SIZE] == 0 ? 0 : 1;
	}

	private static int clampIndex(int value) {
		return Math.max(0, Math.min(SIZE - 1, value));
	}

	private static double[] gaussian() {
		double[] weights = new double[SMOOTH * 2 + 1];
		double total = 0.0;
		for (int k = -SMOOTH; k <= SMOOTH; k++) {
			weights[k + SMOOTH] = Math.exp(-k * k / (2.0 * SIGMA * SIGMA));
			total += weights[k + SMOOTH];
		}
		for (int k = 0; k < weights.length; k++) {
			weights[k] /= total;
		}
		return weights;
	}

	private static void blur(float[] field) {
		for (int z = 0; z < SIZE; z++) {
			for (int x = 0; x < SIZE; x++) {
				double sum = 0.0;
				for (int k = -SMOOTH; k <= SMOOTH; k++) {
					sum += KERNEL[k + SMOOTH] * field[clampIndex(x + k) + z * SIZE];
				}
				blurred[x + z * SIZE] = (float) sum;
			}
		}
		for (int z = 0; z < SIZE; z++) {
			for (int x = 0; x < SIZE; x++) {
				double sum = 0.0;
				for (int k = -SMOOTH; k <= SMOOTH; k++) {
					sum += KERNEL[k + SMOOTH] * blurred[x + clampIndex(z + k) * SIZE];
				}
				field[x + z * SIZE] = (float) sum;
			}
		}
	}

	private static void orient(int index, int parent) {
		double xx = tensorXX[index];
		double xz = tensorXZ[index];
		double zz = tensorZZ[index];
		double x = headingX[parent];
		double z = headingZ[parent];
		double strength = pull[parent];
		if (xx + zz > MIN_TRACE) {
			double along = 0.5 * Math.atan2(2.0 * xz, xx - zz) + Math.PI * 0.5;
			double alongX = Math.cos(along);
			double alongZ = Math.sin(along);
			boolean forward = alongX * x + alongZ * z >= 0.0;
			x = forward ? alongX : -alongX;
			z = forward ? alongZ : -alongZ;
			double straight = Math.hypot(xx - zz, 2.0 * xz) / (xx + zz);
			double eased = Math.max(0.0, Math.min(1.0, (straight - STRAIGHT_FROM) / (STRAIGHT_TO - STRAIGHT_FROM)));
			strength = eased * eased * (3.0 - 2.0 * eased);
		}
		headingX[index] = x;
		headingZ[index] = z;
		pull[index] = strength;
	}

	private static void solve() {
		for (int z = 0; z < SIZE; z++) {
			for (int x = 0; x < SIZE; x++) {
				double gx = at(x + 1, z) - at(x - 1, z);
				double gz = at(x, z + 1) - at(x, z - 1);
				int index = x + z * SIZE;
				tensorXX[index] = (float) (gx * gx);
				tensorXZ[index] = (float) (gx * gz);
				tensorZZ[index] = (float) (gz * gz);
			}
		}
		blur(tensorXX);
		blur(tensorXZ);
		blur(tensorZZ);
		Arrays.fill(placed, false);
		for (int start = 0; start < SIZE * SIZE; start++) {
			if (working[start] == 0 || placed[start]) {
				continue;
			}
			headingX[start] = HEADING_X;
			headingZ[start] = HEADING_Z;
			pull[start] = 1.0;
			orient(start, start);
			placed[start] = true;
			int head = 0;
			int tail = 0;
			queue[tail++] = start;
			while (head < tail) {
				int index = queue[head++];
				int x = index % SIZE;
				int z = index / SIZE;
				for (int side = 0; side < 4; side++) {
					int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0);
					int nz = z + (side == 2 ? 1 : side == 3 ? -1 : 0);
					if (nx < 0 || nz < 0 || nx >= SIZE || nz >= SIZE) {
						continue;
					}
					int next = nx + nz * SIZE;
					if (working[next] == 0 || placed[next]) {
						continue;
					}
					orient(next, index);
					placed[next] = true;
					queue[tail++] = next;
				}
			}
		}
		for (int pass = 0; pass < SETTLE_PASSES; pass++) {
			for (int z = 0; z < SIZE; z++) {
				for (int x = 0; x < SIZE; x++) {
					int index = x + z * SIZE;
					if (working[index] == 0) {
						continue;
					}
					double sx = 0.0;
					double sz = 0.0;
					double sp = 0.0;
					int count = 0;
					for (int dz = -1; dz <= 1; dz++) {
						for (int dx = -1; dx <= 1; dx++) {
							int at = clampIndex(x + dx) + clampIndex(z + dz) * SIZE;
							if (working[at] != 0) {
								sx += headingX[at];
								sz += headingZ[at];
								sp += pull[at];
								count++;
							}
						}
					}
					double length = Math.hypot(sx, sz);
					settledX[index] = length > 1.0e-6 ? sx / length : headingX[index];
					settledZ[index] = length > 1.0e-6 ? sz / length : headingZ[index];
					settledPull[index] = sp / count;
				}
			}
			System.arraycopy(settledX, 0, headingX, 0, SIZE * SIZE);
			System.arraycopy(settledZ, 0, headingZ, 0, SIZE * SIZE);
			System.arraycopy(settledPull, 0, pull, 0, SIZE * SIZE);
		}
		for (int index = 0; index < SIZE * SIZE; index++) {
			int at = index * 4;
			if (working[index] == 0) {
				packed[at] = (byte) 128;
				packed[at + 1] = (byte) 128;
				packed[at + 2] = 0;
			} else {
				packed[at] = (byte) Math.round(128.0 + 127.0 * headingX[index] * pull[index]);
				packed[at + 1] = (byte) Math.round(128.0 + 127.0 * headingZ[index] * pull[index]);
				packed[at + 2] = (byte) 255;
			}
			packed[at + 3] = (byte) 255;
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
