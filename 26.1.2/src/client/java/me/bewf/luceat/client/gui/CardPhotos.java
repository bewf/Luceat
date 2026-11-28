package me.bewf.luceat.client.gui;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import me.bewf.luceat.Luceat;
import me.bewf.luceat.client.sky.CloudType;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

final class CardPhotos {
	record Photo(int[] argb, int width, int height) {
	}

	private static final Map<CloudType, Photo> CACHE = new HashMap<>();

	private CardPhotos() {
	}

	static Photo of(CloudType type) {
		if (CACHE.containsKey(type)) {
			return CACHE.get(type);
		}
		Photo photo = null;
		Identifier id = Identifier.fromNamespaceAndPath(Luceat.MOD_ID, "textures/gui/clouds/" + type.name().toLowerCase(Locale.ROOT) + ".png");
		try (InputStream stream = Minecraft.getInstance().getResourceManager().open(id); NativeImage image = NativeImage.read(stream)) {
			int width = image.getWidth();
			int height = image.getHeight();
			int[] argb = new int[width * height];
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					argb[y * width + x] = image.getPixel(x, y);
				}
			}
			photo = new Photo(argb, width, height);
		} catch (IOException | RuntimeException ignored) {
		}
		CACHE.put(type, photo);
		return photo;
	}
}
