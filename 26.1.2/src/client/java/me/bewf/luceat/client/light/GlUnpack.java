package me.bewf.luceat.client.light;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;

public final class GlUnpack {
	private static final int[] STORES = {
		GL11.GL_UNPACK_ALIGNMENT, GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS,
		GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT, GL12.GL_UNPACK_SKIP_IMAGES
	};

	private final int[] stores = new int[STORES.length];
	private final int buffer;

	private GlUnpack() {
		for (int i = 0; i < STORES.length; i++) {
			stores[i] = GL11.glGetInteger(STORES[i]);
			GL11.glPixelStorei(STORES[i], i == 0 ? 1 : 0);
		}
		// with a buffer still bound, a null or client pointer is read as an offset into it and the driver crashes
		buffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
		GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
	}

	public static GlUnpack begin() {
		return new GlUnpack();
	}

	public void end() {
		for (int i = 0; i < STORES.length; i++) {
			GL11.glPixelStorei(STORES[i], stores[i]);
		}
		GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, buffer);
	}
}
