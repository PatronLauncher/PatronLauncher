package com.patron.pclient.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
//#if MC >= 26.3
import com.mojang.renderpearl.api.textures.FilterMode;
//#else
//$ import com.mojang.blaze3d.textures.FilterMode;
//#endif
import com.patron.pclient.platform.Texture;
import com.patron.pclient.platform.Textures;
import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Minecraft 26.3 doku kaydı. dynamic() ana iş parçacığında çağrılmalıdır. */
public final class Textures26 implements Textures {
	public record Tex(Identifier id, int width, int height) implements Texture {}

	private final Map<String, Tex> assets = new ConcurrentHashMap<>(), dynamic = new ConcurrentHashMap<>();
	private int counter;

	@Override public Texture asset(String path) {
		return assets.computeIfAbsent(path, p -> {
			Identifier id = p.contains(":") ? Identifier.parse(p) : Identifier.fromNamespaceAndPath("pclient", p);
			int[] size = pngSize(id);
			return new Tex(id, size[0], size[1]);
		});
	}

	@Override public Object prepare(BufferedImage source) {
		int w = source.getWidth(), h = source.getHeight();
		NativeImage pixels = new NativeImage(w, h, false);
		int[] row = new int[w];
		for (int y = 0; y < h; y++) {
			source.getRGB(0, y, w, 1, row, 0, w);
			for (int x = 0; x < w; x++) pixels.setPixel(x, y, row[x]);
		}
		return pixels;
	}

	@Override public Texture dynamic(String key, Object prepared, boolean smooth) {
		try {
			NativeImage pixels = (NativeImage) prepared;
			int w = pixels.getWidth(), h = pixels.getHeight();
			Tex old = dynamic.remove(key);
			if (old != null) Minecraft.getInstance().getTextureManager().release(old.id());
			Identifier id = Identifier.fromNamespaceAndPath("pclient", "platform/" + counter++);
			DynamicTexture texture = new DynamicTexture(() -> "PClient " + key, pixels) {
				{ sampler = RenderSystem.getSamplerCache().getClampToEdge(smooth ? FilterMode.LINEAR : FilterMode.NEAREST); }
			};
			Minecraft.getInstance().getTextureManager().register(id, texture);
			Tex tex = new Tex(id, w, h);
			dynamic.put(key, tex);
			return tex;
		} catch (Exception e) {
			return null;
		}
	}

	@Override public Texture stream(String key, int[] argb, int w, int h) {
		Tex tex = dynamic.get(key);
		var manager = Minecraft.getInstance().getTextureManager();
		DynamicTexture live = tex != null && tex.width() == w && tex.height() == h && manager.getTexture(tex.id()) instanceof DynamicTexture d ? d : null;
		NativeImage pixels = live != null ? live.getPixels() : new NativeImage(w, h, false);
		if (pixels == null) return null;
		for (int y = 0, i = 0; y < h; y++) for (int x = 0; x < w; x++) pixels.setPixel(x, y, argb[i++]);
		if (live == null) return dynamic(key, pixels, false);
		live.upload();
		return tex;
	}

	@Override public void release(Texture t) {
		if (!(t instanceof Tex tex)) return;
		dynamic.values().remove(tex);
		Minecraft.getInstance().getTextureManager().release(tex.id());
	}

	/** PNG başlığından boyut (IHDR); okunamazsa 0×0. */
	private static int[] pngSize(Identifier id) {
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(id); DataInputStream data = new DataInputStream(in)) {
			data.skipBytes(16);
			return new int[] { data.readInt(), data.readInt() };
		} catch (Exception e) {
			return new int[] { 0, 0 };
		}
	}
}
