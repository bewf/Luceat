package me.bewf.luceat.client.light;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;

/**
 * Remembers answers from the driver that do not change between frames. Asking again makes a
 * threaded driver stop and catch up, many times a frame.
 */
public final class GlLookups {
	private static final Int2ObjectOpenHashMap<Object2IntOpenHashMap<String>> uniforms = new Int2ObjectOpenHashMap<>();
	private static final Int2ObjectOpenHashMap<Object2IntOpenHashMap<String>> blocks = new Int2ObjectOpenHashMap<>();
	private static int held = -1;

	private GlLookups() {
	}

	public static int location(int program, String name) {
		Object2IntOpenHashMap<String> known = uniforms.computeIfAbsent(program, id -> new Object2IntOpenHashMap<>());
		if (known.containsKey(name)) {
			return known.getInt(name);
		}
		int location = GL20.glGetUniformLocation(program, name);
		known.put(name, location);
		return location;
	}

	public static int block(int program, String name) {
		Object2IntOpenHashMap<String> known = blocks.computeIfAbsent(program, id -> new Object2IntOpenHashMap<>());
		if (known.containsKey(name)) {
			return known.getInt(name);
		}
		int index = GL31.glGetUniformBlockIndex(program, name);
		known.put(name, index);
		return index;
	}

	/** Program numbers are reused, so this has to run whenever a shader is built again. */
	public static void forget() {
		uniforms.clear();
		blocks.clear();
	}

	public static int activeUnit() {
		return held >= 0 ? held : GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
	}

	/** Asks for the active texture unit once for a run of binds that each put it back. */
	public static void hold() {
		held = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
	}

	public static void release() {
		held = -1;
	}
}
