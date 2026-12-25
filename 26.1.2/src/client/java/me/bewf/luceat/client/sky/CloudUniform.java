package me.bewf.luceat.client.sky;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.light.SunLight;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

public final class CloudUniform {
	public static final int BINDING = 12;
	public static final String BLOCK_NAME = "LuceatCloud";

	private static final int SIZE = 64;
	private static final double SCROLL_PER_TICK = 0.09;
	private static final double EVOLVE_PER_SECOND = 3.0;
	private static final double EVOLVE_WRAP = 7200.0;
	private static final ByteBuffer SCRATCH = BufferUtils.createByteBuffer(SIZE);
	private static int handle;
	private static double cameraX;
	private static double cameraY;
	private static double cameraZ;
	private static float cloudHeight;
	private static double velocityX;
	private static double velocityY;
	private static double velocityZ;
	private static long lastNanos;
	private static long gameTime;
	private static float partial;
	private static float mist;
	private static boolean inside;
	private static long mistStamp;

	private CloudUniform() {
	}

	public static void frame(Vec3 camera, long time, float partialTick, float height) {
		cameraX = camera.x;
		cameraY = camera.y;
		cameraZ = camera.z;
		cloudHeight = height;
		gameTime = time;
		partial = partialTick;
	}

	private static double fieldX() {
		double scroll = (gameTime % 24000L + partial) * SCROLL_PER_TICK;
		return ((cameraX + scroll) % 720.0 + 720.0) % 720.0;
	}

	private static double fieldZ() {
		return ((cameraZ + 3.96) % 720.0 + 720.0) % 720.0;
	}

	public static void update(CloudType type) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		LuceatConfig config = LuceatConfig.get();
		float morph = (float) (System.nanoTime() / 1.0E9 * EVOLVE_PER_SECOND % EVOLVE_WRAP);
		CloudField.drift(morph);
		float[] sun = SunLight.values(level, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false), config);
		double x = fieldX();
		double z = fieldZ();
		CloudSky.sunShade(type, sun[0], sun[1], sun[2], x, z, cameraY, cloudHeight);

		SCRATCH.clear();
		SCRATCH.putFloat(sun[0]).putFloat(sun[1]).putFloat(sun[2]).putFloat(sun[3]);
		SCRATCH.putFloat((float) x).putFloat(me.bewf.luceat.client.shader.TaaPass.jitterPhase()).putFloat((float) z).putFloat(me.bewf.luceat.client.light.ShaderClock.seconds());
		SCRATCH.putFloat((float) velocityX).putFloat((float) velocityY).putFloat((float) velocityZ).putFloat(wake(minecraft.player, type, config));
		float[] rain = CloudSky.curtain(level, config);
		SCRATCH.putFloat(rain[0]).putFloat(rain[1]).putFloat(morph).putFloat(0.0F);
		SCRATCH.flip();

		if (handle == 0) {
			handle = GL15.glGenBuffers();
			GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, handle);
			GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, SIZE, GL15.GL_DYNAMIC_DRAW);
		} else {
			GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, handle);
		}
		GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, 0L, SCRATCH);
		GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
		GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, handle);
	}

	private static float wake(LocalPlayer player, CloudType type, LuceatConfig config) {
		long now = System.nanoTime();
		double seconds = Math.min((now - lastNanos) / 1.0E9, 0.25);
		lastNanos = now;
		mistStamp = now;
		if (player == null || !config.cloudWake) {
			velocityX = velocityY = velocityZ = 0.0;
			mist = 0.0F;
			inside = false;
			return 0.0F;
		}
		double base = cloudHeight + type.lift();
		double outside = Math.max(Math.max(base - cameraY, cameraY - (base + type.depth() * 1.3)), 0.0);
		Vec3 motion = player.getDeltaMovement().scale(20.0);
		double blend = 1.0 - Math.exp(-seconds * 6.0);
		velocityX += (motion.x - velocityX) * blend;
		velocityY += (motion.y - velocityY) * blend;
		velocityZ += (motion.z - velocityZ) * blend;
		double speed = Math.sqrt(velocityX * velocityX + velocityY * velocityY + velocityZ * velocityZ);
		double fast = smooth(5.0, 22.0, speed);
		double near = 1.0 - smooth(0.0, 60.0, outside);
		inside = outside <= 0.0 && CloudField.ready() && CloudField.lightPath(type, fieldX(), fieldZ(), cameraY - base) > 0.12F;
		if (inside) {
			mist = (float) fast;
		} else {
			mist = Math.max(0.0F, mist - (float) (seconds / 1.3));
		}
		return (float) (fast * near);
	}

	public static float exitMist() {
		return inside || System.nanoTime() - mistStamp > 250_000_000L ? 0.0F : mist;
	}

	private static double smooth(double from, double to, double value) {
		double t = Math.max(0.0, Math.min(1.0, (value - from) / (to - from)));
		return t * t * (3.0 - 2.0 * t);
	}

	public static int programId(Object compiledPipeline) {
		return programId(compiledPipeline, 0);
	}

	public static boolean attach(Object compiledPipeline) {
		int program = programId(compiledPipeline, 0);
		if (program <= 0) {
			return false;
		}
		int index = GL31.glGetUniformBlockIndex(program, BLOCK_NAME);
		if (index == GL31.GL_INVALID_INDEX) {
			return false;
		}
		GL31.glUniformBlockBinding(program, index, BINDING);
		return true;
	}

	private static int programId(Object holder, int depth) {
		if (holder == null || depth > 2) {
			return -1;
		}
		try {
			Method direct = holder.getClass().getMethod("getProgramId");
			Object value = direct.invoke(holder);
			if (value instanceof Integer id) {
				return id;
			}
		} catch (ReflectiveOperationException | RuntimeException ignored) {
		}
		for (Method method : holder.getClass().getMethods()) {
			if (method.getParameterCount() != 0 || method.getReturnType().isPrimitive() || method.getReturnType() == String.class
					|| method.getDeclaringClass() == Object.class) {
				continue;
			}
			String type = method.getReturnType().getName();
			if (!type.contains("GlProgram") && !type.contains("Program")) {
				continue;
			}
			try {
				int id = programId(method.invoke(holder), depth + 1);
				if (id > 0) {
					return id;
				}
			} catch (ReflectiveOperationException | RuntimeException ignored) {
			}
		}
		for (Field field : holder.getClass().getDeclaredFields()) {
			if (!field.getType().getName().contains("Program")) {
				continue;
			}
			try {
				field.setAccessible(true);
				int id = programId(field.get(holder), depth + 1);
				if (id > 0) {
					return id;
				}
			} catch (ReflectiveOperationException | RuntimeException ignored) {
			}
		}
		return -1;
	}
}
