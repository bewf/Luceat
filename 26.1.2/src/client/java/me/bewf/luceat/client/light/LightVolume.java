package me.bewf.luceat.client.light;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import me.bewf.luceat.Luceat;
import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.shader.TerrainShaderPatch;
import me.bewf.luceat.client.shadow.PatternAtlas;
import me.bewf.luceat.client.shadow.ShadowVolume;
import me.bewf.luceat.client.shadow.ShapeMasks;
import me.bewf.luceat.client.shadow.Transmit;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

public final class LightVolume {
	public static final int SIDE_X = 112;
	public static final int SIDE_Y = 80;
	public static final int SIDE_Z = 112;
	public static final String LIGHT_SAMPLER = "u_LuceatBakedLight";
	public static final String DIRECTION_SAMPLER = "u_LuceatBakedDir";
	public static final int LIGHT_UNIT = 16;
	public static final String EMIT_SAMPLER = "u_LuceatBakedEmit";
	public static final int DIRECTION_UNIT = 17;
	public static final int EMIT_UNIT = 18;

	private static final int VOXELS = SIDE_X * SIDE_Y * SIDE_Z;
	private static final int SLICE_SHORTS = SIDE_X * SIDE_Y * 4;
	private static final int SLICE_BYTES = SIDE_X * SIDE_Y;
	private static final int SLICES_PER_FRAME = 28;
	private static final int BIAS_Y = 40;
	private static final int DRIFT_XZ = 16;
	private static final int DRIFT_Y = 10;
	private static final int MARGIN = 3;
	private static final int CHECK_INTERVAL = 8;
	private static final long MIN_GAP_NANOS = 100_000_000L;
	private static final int HALF_RES = ShapeMasks.RES / 2;
	private static final int MARCH_STEPS = ShapeMasks.RES * 3;
	private static final double[][] TAPS = {{0.28, 0.28, 0.28}, {0.28, -0.28, -0.28}, {-0.28, 0.28, -0.28}, {-0.28, -0.28, 0.28}};
	private static final int[] UNPACK = {
		GL11.GL_UNPACK_ALIGNMENT, GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS,
		GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT, GL12.GL_UNPACK_SKIP_IMAGES
	};

	private record Bake(long id, double x, double y, double z, float red, float green, float blue, float radius, float contrast, boolean fire, boolean noShadow, int shape) {
	}

	private record Job(int generation, int blockSignature, int originX, int originY, int originZ, List<Bake> lights, Map<Long, Integer> hashes, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
	}

	private record Result(Job job, short[] light, short[] direction, byte[] emit) {
	}

	private static final LinkedBlockingQueue<Job> JOBS = new LinkedBlockingQueue<>();
	private static final ConcurrentLinkedQueue<Result> RESULTS = new ConcurrentLinkedQueue<>();
	private static final ShortBuffer UPLOAD = BufferUtils.createByteBuffer(SLICE_SHORTS * 2 * SLICES_PER_FRAME * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
	private static final int[] lightTextures = new int[2];
	private static final ByteBuffer UPLOAD_EMIT = BufferUtils.createByteBuffer(SLICE_BYTES * SLICES_PER_FRAME * 4);
	private static final int[] directionTextures = new int[2];
	private static final int[] emitTextures = new int[2];

	private static Thread worker;
	private static volatile boolean failed;
	private static volatile int generation;
	private static Boolean capable;
	private static ClientLevel level;
	private static boolean inFlight;
	private static int checkedRevision = -1;
	private static boolean active;
	private static int front = -1;
	private static int originX;
	private static int originY;
	private static int originZ;
	private static int builtBlockSignature;
	private static Map<Long, Integer> builtHashes = Map.of();
	private static Result pending;
	private static int uploaded;
	private static int frame;
	private static final double LIVE_RANGE = 16.0;
	private static final double LIVE_MARGIN = 4.0;
	private static Set<Long> nearLive = Set.of();
	private static long lastQueued;
	private static int bakedCount;

	private LightVolume() {
	}

	public static boolean capable() {
		if (capable == null) {
			try {
				capable = GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS) > EmissionAtlas.UNIT;
			} catch (Throwable error) {
				return false;
			}
		}
		return capable;
	}

	public static boolean covers() {
		return active && !failed;
	}

	public static boolean ready() {
		return active && front >= 0 && !failed;
	}

	public static int originX() {
		return originX;
	}

	public static int originY() {
		return originY;
	}

	public static int originZ() {
		return originZ;
	}

	public static int baked() {
		return ready() ? bakedCount : 0;
	}

	public static boolean busy() {
		return inFlight || pending != null;
	}

	public static long bytes() {
		return lightTextures[0] == 0 ? 0L : (long) VOXELS * 34L;
	}

	public static void reset() {
		generation++;
		JOBS.clear();
		RESULTS.clear();
		pending = null;
		inFlight = false;
		front = -1;
		uploaded = 0;
		builtHashes = Map.of();
		nearLive = Set.of();
		bakedCount = 0;
	}

	public static void update(ClientLevel clientLevel, List<LightSource> lights, Vec3 camera) {
		LuceatConfig config = LuceatConfig.get();
		active = false;
		if (failed || clientLevel == null || !config.bakedLights || !config.placedLights || !capable() || TerrainShaderPatch.built() == null || !TerrainShaderPatch.bakeCompiled()) {
			if (front >= 0) {
				reset();
			}
			return;
		}
		if (clientLevel != level) {
			level = clientLevel;
			reset();
		}
		active = true;
		ensureTextures();
		ensureWorker();
		frame++;
		List<Bake> candidates = collect(lights, camera);
		Map<Long, Integer> hashes = new HashMap<>(candidates.size() * 2);
		for (Bake bake : candidates) {
			hashes.put(bake.id(), hashOf(bake));
		}
		Result done = RESULTS.poll();
		if (done != null) {
			inFlight = false;
			if (done.job().generation() == generation && pending == null) {
				pending = done;
				uploaded = 0;
			}
		}
		if (pending != null) {
			continueUpload();
		}
		if (!inFlight && pending == null) {
			maybeQueue(camera, candidates, hashes);
		}
		int count = 0;
		for (Map.Entry<Long, Integer> entry : hashes.entrySet()) {
			if (entry.getValue().equals(builtHashes.get(entry.getKey()))) {
				count++;
			}
		}
		bakedCount = count;
	}

	public static List<LightSource> remaining(List<LightSource> lights) {
		if (!ready() || builtHashes.isEmpty()) {
			return lights;
		}
		List<LightSource> out = new ArrayList<>(lights.size());
		for (LightSource light : lights) {
			if (light.placed() && builtHashes.containsKey(light.id())) {
				continue;
			}
			out.add(light);
		}
		return out;
	}

	public static void bind(int program) {
		if (!capable()) {
			return;
		}
		int lightLocation = GL20.glGetUniformLocation(program, LIGHT_SAMPLER);
		int directionLocation = GL20.glGetUniformLocation(program, DIRECTION_SAMPLER);
		int emitLocation = GL20.glGetUniformLocation(program, EMIT_SAMPLER);
		if (lightLocation < 0 && directionLocation < 0 && emitLocation < 0) {
			return;
		}
		int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		if (lightLocation >= 0) {
			GL20.glUniform1i(lightLocation, LIGHT_UNIT);
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + LIGHT_UNIT);
			GL11.glBindTexture(GL12.GL_TEXTURE_3D, lightTextures[0] == 0 ? 0 : lightTextures[front >= 0 ? front : 0]);
		}
		if (directionLocation >= 0) {
			GL20.glUniform1i(directionLocation, DIRECTION_UNIT);
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + DIRECTION_UNIT);
			GL11.glBindTexture(GL12.GL_TEXTURE_3D, directionTextures[0] == 0 ? 0 : directionTextures[front >= 0 ? front : 0]);
		}
		if (emitLocation >= 0) {
			GL20.glUniform1i(emitLocation, EMIT_UNIT);
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + EMIT_UNIT);
			GL11.glBindTexture(GL12.GL_TEXTURE_3D, emitTextures[0] == 0 ? 0 : emitTextures[front >= 0 ? front : 0]);
		}
		GL13.glActiveTexture(previousUnit);
	}

	private static List<Bake> collect(List<LightSource> lights, Vec3 camera) {
		List<Bake> out = new ArrayList<>();
		LuceatConfig config = LuceatConfig.get();
		Set<Long> stillNear = new HashSet<>();
		boolean skipShadows = !config.shadows || config.placedShadows == me.bewf.luceat.client.config.ShadowQuality.OFF;
		for (LightSource light : lights) {
			if (!light.placed()) {
				continue;
			}
			float base = LightSmoother.settled(light.id());
			if (base < 1.0F) {
				continue;
			}
			double dx = light.x() - camera.x;
			double dy = light.y() - camera.y;
			double dz = light.z() - camera.z;
			double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (distance < (nearLive.contains(light.id()) ? LIVE_RANGE + LIVE_MARGIN : LIVE_RANGE)) {
				stillNear.add(light.id());
				continue;
			}
			out.add(new Bake(light.id(), light.x(), light.y(), light.z(), light.red(), light.green(), light.blue(), base, config.lightFalloff, light.fire(), light.noShadow() || skipShadows, light.shape()));
		}
		nearLive = stillNear;
		return out;
	}

	private static int hashOf(Bake bake) {
		long h = bake.id() * 0x9E3779B97F4A7C15L;
		h ^= Math.round(bake.x() * 8.0) * 0x632BE59BD9B4E019L;
		h ^= Math.round(bake.y() * 8.0) * 0x85157AF5L;
		h ^= Math.round(bake.z() * 8.0) * 0xC2B2AE3D27D4EB4FL;
		h ^= Math.round(bake.red() * 64.0F) * 0x165667B19E3779F9L;
		h ^= Math.round(bake.green() * 64.0F) * 0x27D4EB2F165667C5L;
		h ^= Math.round(bake.blue() * 64.0F) * 0x9E3779B185EBCA87L;
		h ^= Math.round(bake.radius() * 4.0F) * 0xFF51AFD7ED558CCDL;
		h ^= Math.round(bake.contrast() * 32.0F) * 0x2545F4914F6CDD1DL;
		h ^= bake.noShadow() ? 0x1234567L : 0L;
		h ^= bake.fire() ? 0x7654321L : 0L;
		h ^= bake.shape() * 0x1B873593L;
		return (int) (h ^ (h >>> 32));
	}

	private static boolean fits(Bake bake, int ox, int oy, int oz) {
		float r = bake.radius();
		return bake.x() - r >= ox + MARGIN && bake.x() + r <= ox + SIDE_X - MARGIN
			&& bake.y() - r >= oy + MARGIN && bake.y() + r <= oy + SIDE_Y - MARGIN
			&& bake.z() - r >= oz + MARGIN && bake.z() + r <= oz + SIDE_Z - MARGIN;
	}

	private static List<Bake> fitting(List<Bake> candidates, int ox, int oy, int oz) {
		List<Bake> out = new ArrayList<>();
		for (Bake bake : candidates) {
			if (fits(bake, ox, oy, oz)) {
				out.add(bake);
			}
		}
		return out;
	}

	private static Map<Long, Integer> hashesOf(List<Bake> bakes, Map<Long, Integer> all) {
		Map<Long, Integer> out = new HashMap<>(bakes.size() * 2);
		for (Bake bake : bakes) {
			out.put(bake.id(), all.get(bake.id()));
		}
		return out;
	}

	private static void maybeQueue(Vec3 camera, List<Bake> candidates, Map<Long, Integer> hashes) {
		long now = System.nanoTime();
		if (now - lastQueued < MIN_GAP_NANOS) {
			return;
		}
		int camX = (int) Math.floor(camera.x);
		int camY = (int) Math.floor(camera.y);
		int camZ = (int) Math.floor(camera.z);
		int wantX = Math.floorDiv(camX - SIDE_X / 2, 8) * 8;
		int wantY = Math.floorDiv(camY - BIAS_Y, 8) * 8;
		int wantZ = Math.floorDiv(camZ - SIDE_Z / 2, 8) * 8;
		boolean moved = front < 0
			|| Math.abs(camX - (originX + SIDE_X / 2)) > DRIFT_XZ
			|| Math.abs(camZ - (originZ + SIDE_Z / 2)) > DRIFT_XZ
			|| Math.abs(camY - (originY + BIAS_Y)) > DRIFT_Y;
		int ox = moved ? wantX : originX;
		int oy = moved ? wantY : originY;
		int oz = moved ? wantZ : originZ;
		List<Bake> inside = fitting(candidates, ox, oy, oz);
		Map<Long, Integer> insideHashes = hashesOf(inside, hashes);
		boolean need = front < 0 ? !inside.isEmpty() : !insideHashes.equals(builtHashes);
		int signature = builtBlockSignature;
		int revision = ShadowVolume.revision();
		if (!need && front >= 0 && (frame % CHECK_INTERVAL == 0 || revision != checkedRevision) && !builtHashes.isEmpty()) {
			checkedRevision = revision;
			signature = ShadowVolume.looseSignature(ox, oy, oz, ox + SIDE_X - 1, oy + SIDE_Y - 1, oz + SIDE_Z - 1);
			need = signature != builtBlockSignature;
		} else if (need) {
			signature = ShadowVolume.looseSignature(ox, oy, oz, ox + SIDE_X - 1, oy + SIDE_Y - 1, oz + SIDE_Z - 1);
		}
		if (!need) {
			return;
		}
		int cellX = ShadowVolume.centreX();
		int cellY = ShadowVolume.centreY();
		int cellZ = ShadowVolume.centreZ();
		int half = ShadowVolume.HALF;
		int size = ShadowVolume.CELL_SIZE;
		Job job = new Job(
			generation, signature, ox, oy, oz, inside, insideHashes,
			(cellX - half) * size, (cellY - half) * size, (cellZ - half) * size,
			(cellX + half + 1) * size - 1, (cellY + half + 1) * size - 1, (cellZ + half + 1) * size - 1
		);
		inFlight = true;
		lastQueued = now;
		JOBS.add(job);
	}

	private static void continueUpload() {
		Job job = pending.job();
		int target = front == 0 ? 1 : 0;
		int slices = Math.min(Stats.frameMillis() > 40.0F ? SLICES_PER_FRAME * 2 : SLICES_PER_FRAME, SIDE_Z - uploaded);
		int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int[] previous = new int[UNPACK.length];
		for (int i = 0; i < UNPACK.length; i++) {
			previous[i] = GL11.glGetInteger(UNPACK[i]);
			GL11.glPixelStorei(UNPACK[i], i == 0 ? 1 : 0);
		}
		upload(LIGHT_UNIT, lightTextures[target], pending.light(), slices);
		upload(DIRECTION_UNIT, directionTextures[target], pending.direction(), slices);
		uploadEmit(emitTextures[target], pending.emit(), slices);
		GL13.glActiveTexture(previousUnit);
		for (int i = 0; i < UNPACK.length; i++) {
			GL11.glPixelStorei(UNPACK[i], previous[i]);
		}
		uploaded += slices;
		if (uploaded >= SIDE_Z) {
			front = target;
			originX = job.originX();
			originY = job.originY();
			originZ = job.originZ();
			builtBlockSignature = job.blockSignature();
			builtHashes = job.hashes();
			pending = null;
			uploaded = 0;
		}
	}

	private static void upload(int unit, int texture, short[] data, int slices) {
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
		GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
		UPLOAD.clear();
		UPLOAD.put(data, uploaded * SLICE_SHORTS, slices * SLICE_SHORTS);
		UPLOAD.flip();
		GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, 0, 0, uploaded, SIDE_X, SIDE_Y, slices, GL11.GL_RGBA, GL30.GL_HALF_FLOAT, UPLOAD);
	}

	private static void uploadEmit(int texture, byte[] data, int slices) {
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + EMIT_UNIT);
		GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
		UPLOAD_EMIT.clear();
		UPLOAD_EMIT.put(data, uploaded * SLICE_BYTES * 2, slices * SLICE_BYTES * 2);
		UPLOAD_EMIT.flip();
		GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, 0, 0, uploaded, SIDE_X, SIDE_Y, slices, GL30.GL_RG, GL11.GL_UNSIGNED_BYTE, UPLOAD_EMIT);
	}

	private static void ensureTextures() {
		if (lightTextures[0] != 0) {
			return;
		}
		int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		for (int i = 0; i < 2; i++) {
			lightTextures[i] = createTexture(LIGHT_UNIT, GL30.GL_RGBA16F, GL11.GL_RGBA, GL30.GL_HALF_FLOAT);
			directionTextures[i] = createTexture(DIRECTION_UNIT, GL30.GL_RGBA16F, GL11.GL_RGBA, GL30.GL_HALF_FLOAT);
			emitTextures[i] = createTexture(EMIT_UNIT, GL30.GL_RG8, GL30.GL_RG, GL11.GL_UNSIGNED_BYTE);
		}
		GL13.glActiveTexture(previousUnit);
	}

	private static int createTexture(int unit, int internalFormat, int format, int type) {
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
		int texture = GL11.glGenTextures();
		GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
		GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL12.GL_CLAMP_TO_EDGE);
		GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, internalFormat, SIDE_X, SIDE_Y, SIDE_Z, 0, format, type, (ByteBuffer) null);
		return texture;
	}

	private static void ensureWorker() {
		if (worker != null) {
			return;
		}
		worker = new Thread(LightVolume::work, "Luceat light volume");
		worker.setDaemon(true);
		worker.setPriority(Thread.NORM_PRIORITY - 1);
		worker.start();
	}

	private static void work() {
		Baker baker = new Baker();
		while (true) {
			Job job;
			try {
				job = JOBS.take();
			} catch (InterruptedException interrupted) {
				return;
			}
			try {
				RESULTS.add(baker.build(job));
			} catch (RuntimeException error) {
				failed = true;
				Luceat.LOGGER.warn("Luceat light volume stopped", error);
				return;
			}
		}
	}

	private static final class Baker {
		private final float[] red = new float[VOXELS];
		private final float[] green = new float[VOXELS];
		private final float[] blue = new float[VOXELS];
		private final float[] redSquares = new float[VOXELS];
		private final float[] greenSquares = new float[VOXELS];
		private final float[] blueSquares = new float[VOXELS];
		private final float[] cover = new float[VOXELS];
		private final float[] weight = new float[VOXELS];
		private final float[] fire = new float[VOXELS];
		private final float[] flameShare = new float[VOXELS];
		private final float[] pullX = new float[VOXELS];
		private final float[] pullY = new float[VOXELS];
		private final float[] pullZ = new float[VOXELS];
		private final boolean[] solid = new boolean[VOXELS];
		private final byte[] emit = new byte[VOXELS * 2];
		private double passRed;
		private double passGreen;
		private double passBlue;

		Result build(Job job) {
			java.util.Arrays.fill(red, 0.0F);
			java.util.Arrays.fill(green, 0.0F);
			java.util.Arrays.fill(blue, 0.0F);
			java.util.Arrays.fill(redSquares, 0.0F);
			java.util.Arrays.fill(greenSquares, 0.0F);
			java.util.Arrays.fill(blueSquares, 0.0F);
			java.util.Arrays.fill(cover, 0.0F);
			java.util.Arrays.fill(weight, 0.0F);
			java.util.Arrays.fill(fire, 0.0F);
			java.util.Arrays.fill(flameShare, 0.0F);
			java.util.Arrays.fill(pullX, 0.0F);
			java.util.Arrays.fill(pullY, 0.0F);
			java.util.Arrays.fill(pullZ, 0.0F);
			java.util.Arrays.fill(emit, (byte) 0);
			int index = 0;
			for (int k = 0; k < SIDE_Z; k++) {
				for (int j = 0; j < SIDE_Y; j++) {
					for (int i = 0; i < SIDE_X; i++, index++) {
						boolean opaque = (ShadowVolume.mirrorId(job.originX() + i, job.originY() + j, job.originZ() + k) & 0xFFFF) == PatternAtlas.OPAQUE;
						solid[index] = opaque;
						emit[index * 2 + 1] = opaque ? (byte) 0 : (byte) 255;
					}
				}
			}
			for (Bake bake : job.lights()) {
				add(bake, job);
			}
			short[] light = new short[VOXELS * 4];
			short[] direction = new short[VOXELS * 4];
			int at = 0;
			for (int v = 0; v < VOXELS; v++, at += 4) {
				light[at] = Float.floatToFloat16(overlap(red[v], redSquares[v]));
				light[at + 1] = Float.floatToFloat16(overlap(green[v], greenSquares[v]));
				light[at + 2] = Float.floatToFloat16(overlap(blue[v], blueSquares[v]));
				light[at + 3] = Float.floatToFloat16(cover[v]);
				float total = weight[v];
				if (total > 1.0E-6F) {
					float inverse = 1.0F / total;
					direction[at] = Float.floatToFloat16(pullX[v] * inverse);
					direction[at + 1] = Float.floatToFloat16(pullY[v] * inverse);
					direction[at + 2] = Float.floatToFloat16(pullZ[v] * inverse);
					direction[at + 3] = Float.floatToFloat16(Math.min(1.0F, fire[v] * inverse));
				}
			}
			return new Result(job, light, direction, emit.clone());
		}

		private static float overlap(float sum, float squares) {
			return sum * 0.3F + (float) Math.sqrt(squares) * 0.7F;
		}

		private void add(Bake bake, Job job) {
			double radius = bake.radius();
			int x0 = Math.max(job.originX(), (int) Math.floor(bake.x() - radius));
			int y0 = Math.max(job.originY(), (int) Math.floor(bake.y() - radius));
			int z0 = Math.max(job.originZ(), (int) Math.floor(bake.z() - radius));
			int x1 = Math.min(job.originX() + SIDE_X - 1, (int) Math.ceil(bake.x() + radius));
			int y1 = Math.min(job.originY() + SIDE_Y - 1, (int) Math.ceil(bake.y() + radius));
			int z1 = Math.min(job.originZ() + SIDE_Z - 1, (int) Math.ceil(bake.z() + radius));
			int lightX = (int) Math.floor(bake.x());
			int lightY = (int) Math.floor(bake.y());
			int lightZ = (int) Math.floor(bake.z());
			double reachSquared = radius * radius;
			for (int z = z0; z <= z1; z++) {
				for (int y = y0; y <= y1; y++) {
					int row = ((z - job.originZ()) * SIDE_Y + (y - job.originY())) * SIDE_X - job.originX();
					for (int x = x0; x <= x1; x++) {
						int index = row + x;
						if (solid[index]) {
							continue;
						}
						double dx = bake.x() - (x + 0.5);
						double dy = bake.y() - (y + 0.5);
						double dz = bake.z() - (z + 0.5);
						double distanceSquared = dx * dx + dy * dy + dz * dz;
						if (distanceSquared >= reachSquared) {
							continue;
						}
						double distance = Math.sqrt(distanceSquared);
						float level = (float) Math.min(1.0, (radius - distance) / 15.0);
						float basis = level / (4.0F - 3.0F * level);
						float lifted = (float) Math.pow(Math.max(level, 0.0F), 0.8);
						float curved = lifted / (4.0F - 3.0F * lifted);
						float top = (float) Math.min(1.0, radius / 15.0);
						float liftedTop = (float) Math.pow(top, 0.8);
						float peak = Math.max(liftedTop / (4.0F - 3.0F * liftedTop), 1.0E-6F);
						if (bake.contrast() != 1.0F) {
							curved = peak * (float) Math.pow(curved / peak, bake.contrast());
						}
						if (curved <= 0.0F) {
							continue;
						}
						cover[index] += basis;
						double seenRed = 1.0;
						double seenGreen = 1.0;
						double seenBlue = 1.0;
						if (!bake.noShadow() && distance > 0.9) {
							soften(bake, x, y, z, lightX, lightY, lightZ, job);
							seenRed = passRed;
							seenGreen = passGreen;
							seenBlue = passBlue;
						}
						float aim = bake.shape() == 0 ? 1.0F : (float) surfaceAim(bake, x, y, z, job);
						float addRed = (float) (bake.red() * curved * seenRed) * aim;
						float addGreen = (float) (bake.green() * curved * seenGreen) * aim;
						float addBlue = (float) (bake.blue() * curved * seenBlue) * aim;
						red[index] += addRed;
						green[index] += addGreen;
						blue[index] += addBlue;
						redSquares[index] += addRed * addRed;
						greenSquares[index] += addGreen * addGreen;
						blueSquares[index] += addBlue * addBlue;
						float share = 0.299F * addRed + 0.587F * addGreen + 0.114F * addBlue;
						if (share > 0.0F && distance > 0.01) {
							weight[index] += share;
							pullX[index] += (float) (dx / distance) * share;
							pullY[index] += (float) (dy / distance) * share;
							pullZ[index] += (float) (dz / distance) * share;
							if (bake.fire()) {
								fire[index] += share;
								if (share > flameShare[index]) {
									flameShare[index] = share;
									emit[index * 2] = (byte) Flame.seedByte(bake.id());
								}
							}
						}
					}
				}
			}
		}

		private double surfaceAim(Bake bake, int x, int y, int z, Job job) {
			double rx = x + 0.5 - bake.x();
			double ry = y + 0.5 - bake.y();
			double rz = z + 0.5 - bake.z();
			double sum = 0.0;
			int faces = 0;
			for (int side = 0; side < 6; side++) {
				int nx = x + (side == 0 ? -1 : side == 1 ? 1 : 0);
				int ny = y + (side == 2 ? -1 : side == 3 ? 1 : 0);
				int nz = z + (side == 4 ? -1 : side == 5 ? 1 : 0);
				if (nx < job.originX() || nx >= job.originX() + SIDE_X || ny < job.originY() || ny >= job.originY() + SIDE_Y || nz < job.originZ() || nz >= job.originZ() + SIDE_Z) {
					continue;
				}
				if (solid[((nz - job.originZ()) * SIDE_Y + (ny - job.originY())) * SIDE_X + (nx - job.originX())]) {
					sum += EmissionShape.transmit(bake.shape(), rx + (nx - x) * 0.5, ry + (ny - y) * 0.5, rz + (nz - z) * 0.5);
					faces++;
				}
			}
			return faces == 0 ? EmissionShape.transmit(bake.shape(), rx, ry, rz) : sum / faces;
		}

		private void soften(Bake bake, int x, int y, int z, int lightX, int lightY, int lightZ, Job job) {
			double sumRed = 0.0;
			double sumGreen = 0.0;
			double sumBlue = 0.0;
			double firstRed = 0.0;
			double firstGreen = 0.0;
			double firstBlue = 0.0;
			int taken = 0;
			for (int s = 0; s < TAPS.length; s++) {
				double[] tap = TAPS[s];
				double ox = x + 0.5 + jitter(x, y, z, s * 3);
				double oy = y + 0.5 + jitter(x, y, z, s * 3 + 1);
				double oz = z + 0.5 + jitter(x, y, z, s * 3 + 2);
				double tx = Math.min(lightX + 0.95, Math.max(lightX + 0.05, bake.x() + tap[0]));
				double ty = Math.min(lightY + 0.95, Math.max(lightY + 0.05, bake.y() + tap[1]));
				double tz = Math.min(lightZ + 0.95, Math.max(lightZ + 0.05, bake.z() + tap[2]));
				double length = Math.sqrt((tx - ox) * (tx - ox) + (ty - oy) * (ty - oy) + (tz - oz) * (tz - oz));
				if (length < 0.5) {
					passRed = 1.0;
					passGreen = 1.0;
					passBlue = 1.0;
				} else {
					trace(ox, oy, oz, tx, ty, tz, length, lightX, lightY, lightZ, job);
				}
				sumRed += passRed;
				sumGreen += passGreen;
				sumBlue += passBlue;
				taken++;
				if (s == 0) {
					firstRed = passRed;
					firstGreen = passGreen;
					firstBlue = passBlue;
				} else if (s == 1) {
					double top = Math.max(passRed, Math.max(passGreen, passBlue));
					boolean agree = Math.abs(passRed - firstRed) < 0.02 && Math.abs(passGreen - firstGreen) < 0.02 && Math.abs(passBlue - firstBlue) < 0.02;
					if (agree && (top > 0.98 || top < 0.02)) {
						break;
					}
				}
			}
			passRed = sumRed / taken;
			passGreen = sumGreen / taken;
			passBlue = sumBlue / taken;
		}

		private static double jitter(int x, int y, int z, int salt) {
			int h = x * 73856093 ^ y * 19349663 ^ z * 83492791 ^ salt * 0x9E3779B1;
			h ^= h >>> 13;
			h *= 0x5BD1E995;
			h ^= h >>> 15;
			return ((h & 0xFFFF) / 65535.0 - 0.5) * 0.7;
		}

		private void trace(double ox, double oy, double oz, double lx, double ly, double lz, double length, int lightX, int lightY, int lightZ, Job job) {
			passRed = 1.0;
			passGreen = 1.0;
			passBlue = 1.0;
			double dx = (lx - ox) / length;
			double dy = (ly - oy) / length;
			double dz = (lz - oz) / length;
			int x = (int) Math.floor(ox);
			int y = (int) Math.floor(oy);
			int z = (int) Math.floor(oz);
			int stepX = dx > 0.0 ? 1 : -1;
			int stepY = dy > 0.0 ? 1 : -1;
			int stepZ = dz > 0.0 ? 1 : -1;
			double deltaX = Math.abs(dx) < 1.0E-9 ? Double.MAX_VALUE : 1.0 / Math.abs(dx);
			double deltaY = Math.abs(dy) < 1.0E-9 ? Double.MAX_VALUE : 1.0 / Math.abs(dy);
			double deltaZ = Math.abs(dz) < 1.0E-9 ? Double.MAX_VALUE : 1.0 / Math.abs(dz);
			double nextX = deltaX == Double.MAX_VALUE ? Double.MAX_VALUE : (dx > 0.0 ? x + 1 - ox : ox - x) * deltaX;
			double nextY = deltaY == Double.MAX_VALUE ? Double.MAX_VALUE : (dy > 0.0 ? y + 1 - oy : oy - y) * deltaY;
			double nextZ = deltaZ == Double.MAX_VALUE ? Double.MAX_VALUE : (dz > 0.0 ? z + 1 - oz : oz - z) * deltaZ;
			int mx = Math.floorMod(x, ShadowVolume.DIMENSION);
			int my = Math.floorMod(y, ShadowVolume.DIMENSION);
			int mz = Math.floorMod(z, ShadowVolume.DIMENSION);
			double entry = 0.0;
			for (int guard = 0; guard < 64; guard++) {
				if (nextX <= nextY && nextX <= nextZ) {
					if (nextX >= length) {
						return;
					}
					entry = nextX;
					x += stepX;
					mx = wrap(mx + stepX);
					nextX += deltaX;
				} else if (nextY <= nextZ) {
					if (nextY >= length) {
						return;
					}
					entry = nextY;
					y += stepY;
					my = wrap(my + stepY);
					nextY += deltaY;
				} else {
					if (nextZ >= length) {
						return;
					}
					entry = nextZ;
					z += stepZ;
					mz = wrap(mz + stepZ);
					nextZ += deltaZ;
				}
				if (x == lightX && y == lightY && z == lightZ) {
					return;
				}
				if (x < job.minX() || x > job.maxX() || y < job.minY() || y > job.maxY() || z < job.minZ() || z > job.maxZ()) {
					return;
				}
				int id = ShadowVolume.mirrorAt(mx, my, mz) & 0xFFFF;
				if (id == 0) {
					continue;
				}
				if (id == PatternAtlas.OPAQUE) {
					passRed = 0.0;
					passGreen = 0.0;
					passBlue = 0.0;
					return;
				}
				if ((id & ShapeMasks.FLAG) != 0) {
					int gap = Math.max(Math.abs(x - lightX), Math.max(Math.abs(y - lightY), Math.abs(z - lightZ)));
					if (gap > 1) {
						double exit = Math.min(length, Math.min(nextX, Math.min(nextY, nextZ)));
						if ((id & ShapeMasks.SOFT) != 0) {
							double chord = Math.max(exit - entry, 0.0) * HALF_RES;
							passRed *= Math.pow(Math.max(Transmit.red(id), 0.03F), chord);
							passGreen *= Math.pow(Math.max(Transmit.green(id), 0.03F), chord);
							passBlue *= Math.pow(Math.max(Transmit.blue(id), 0.03F), chord);
						} else {
							marchShape(id, ox, oy, oz, dx, dy, dz, x, y, z, entry, exit);
						}
					}
				} else {
					passRed *= Transmit.red(id) * Transmit.red(id);
					passGreen *= Transmit.green(id) * Transmit.green(id);
					passBlue *= Transmit.blue(id) * Transmit.blue(id);
				}
				if (Math.max(passRed, Math.max(passGreen, passBlue)) < 0.02) {
					passRed = 0.0;
					passGreen = 0.0;
					passBlue = 0.0;
					return;
				}
			}
		}

		private void marchShape(int id, double ox, double oy, double oz, double dx, double dy, double dz, int cellX, int cellY, int cellZ, double t0, double t1) {
			byte[] tile = ShapeMasks.tile(id);
			if (tile == null) {
				return;
			}
			int res = ShapeMasks.RES;
			double sx = Math.abs(dx) < 1.0E-5 ? 1.0E-5 : Math.abs(dx);
			double sy = Math.abs(dy) < 1.0E-5 ? 1.0E-5 : Math.abs(dy);
			double sz = Math.abs(dz) < 1.0E-5 ? 1.0E-5 : Math.abs(dz);
			double top = res - 0.001;
			double lx = Math.min(top, Math.max(0.0, (ox + dx * t0 - cellX) * res + dx * 0.01));
			double ly = Math.min(top, Math.max(0.0, (oy + dy * t0 - cellY) * res + dy * 0.01));
			double lz = Math.min(top, Math.max(0.0, (oz + dz * t0 - cellZ) * res + dz * 0.01));
			int vx = (int) Math.floor(lx);
			int vy = (int) Math.floor(ly);
			int vz = (int) Math.floor(lz);
			int stepX = dx >= 0.0 ? 1 : -1;
			int stepY = dy >= 0.0 ? 1 : -1;
			int stepZ = dz >= 0.0 ? 1 : -1;
			double deltaX = 1.0 / (sx * res);
			double deltaY = 1.0 / (sy * res);
			double deltaZ = 1.0 / (sz * res);
			double nextX = t0 + (vx + (stepX > 0 ? 1 : 0) - lx) * stepX / (sx * res);
			double nextY = t0 + (vy + (stepY > 0 ? 1 : 0) - ly) * stepY / (sy * res);
			double nextZ = t0 + (vz + (stepZ > 0 ? 1 : 0) - lz) * stepZ / (sz * res);
			double t = t0;
			for (int k = 0; k < MARCH_STEPS; k++) {
				double next = Math.min(nextX, Math.min(nextY, nextZ));
				double end = Math.min(next, t1);
				if (end > 0.02) {
					int at = (vy * ShapeMasks.TILE_WIDTH + vz * res + vx) * 4;
					float tr = (tile[at] & 255) / 255.0F;
					float tg = (tile[at + 1] & 255) / 255.0F;
					float tb = (tile[at + 2] & 255) / 255.0F;
					if (tr < 0.999F || tg < 0.999F || tb < 0.999F) {
						if (Math.max(tr, Math.max(tg, tb)) < 0.03F) {
							passRed = 0.0;
							passGreen = 0.0;
							passBlue = 0.0;
							return;
						}
						double run = Math.max(end - Math.max(t, 0.02), 0.0) * res;
						passRed *= Math.pow(Math.max(tr, 0.03F), run);
						passGreen *= Math.pow(Math.max(tg, 0.03F), run);
						passBlue *= Math.pow(Math.max(tb, 0.03F), run);
					}
				}
				if (next >= t1) {
					return;
				}
				t = next;
				if (nextX <= nextY && nextX <= nextZ) {
					vx += stepX;
					nextX += deltaX;
				} else if (nextY <= nextZ) {
					vy += stepY;
					nextY += deltaY;
				} else {
					vz += stepZ;
					nextZ += deltaZ;
				}
				if (vx < 0 || vy < 0 || vz < 0 || vx >= res || vy >= res || vz >= res) {
					return;
				}
			}
		}

		private static int wrap(int value) {
			if (value >= ShadowVolume.DIMENSION) {
				return value - ShadowVolume.DIMENSION;
			}
			return value < 0 ? value + ShadowVolume.DIMENSION : value;
		}
	}
}
