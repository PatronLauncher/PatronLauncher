package com.patron.pclient.lf;

import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.platform.Texture;
import com.patron.pclient.platform.Textures;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Minecraft 1.8.9 doku kaydı. PClient varlıkları kaynak paketi yerine sınıf yolundan okunur (Legacy Fabric'in kaynak
 * yükleyicisi gerekmez); oyunun kendi dokuları ("minecraft:...") oyunun kaynaklarından gelir.
 */
public final class Textures189 implements Textures {
	public static final class Tex implements Texture {
		final Identifier id;
		private final int width, height;

		Tex(Identifier id, int width, int height) {
			this.id = id;
			this.width = width;
			this.height = height;
		}

		public Identifier id() { return id; }
		@Override public int width() { return width; }
		@Override public int height() { return height; }
	}

	private final Map<String, Tex> assets = new ConcurrentHashMap<>(), dynamic = new ConcurrentHashMap<>();
	private int counter;

	private static MinecraftClient mc() { return MinecraftClient.getInstance(); }

	@Override public Texture asset(String path) {
		Tex cached = assets.get(path);
		if (cached != null) return cached;
		Tex tex = path.contains(":") ? vanilla(new Identifier(path)) : bundled(path);
		assets.put(path, tex);
		return tex;
	}

	/** PClient'ın kendi dokusu (1.8.9/1.12.2 mod dokularını kaynak olarak yüklemez; ilk istekte jar'dan yüklenir). */
	public static Identifier bundledId(String path) {
		return ((Tex) com.patron.pclient.platform.Platform.textures().asset(path)).id;
	}

	private static Tex vanilla(Identifier id) {
		try (InputStream in = mc().getResourceManager().getResource(id).getInputStream()) {
			BufferedImage image = ImageIO.read(in);
			return new Tex(id, image.getWidth(), image.getHeight());
		} catch (Exception e) {
			return new Tex(id, 0, 0);
		}
	}

	private static Tex bundled(String path) {
		Identifier id = new Identifier("pclient", path);
		try (InputStream in = Textures189.class.getResourceAsStream("/assets/pclient/" + path)) {
			if (in == null) return new Tex(id, 0, 0);
			BufferedImage image = ImageIO.read(in);
			mc().getTextureManager().loadTexture(id, new NativeImageBackedTexture(image));
			return new Tex(id, image.getWidth(), image.getHeight());
		} catch (Exception e) {
			PClientLegacy.LOG.warn("PClient dokusu yüklenemedi: " + path, e);
			return new Tex(id, 0, 0);
		}
	}

	@Override public Object prepare(BufferedImage source) {
		BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
		copy.getGraphics().drawImage(source, 0, 0, null);
		return copy;
	}

	@Override public Texture dynamic(String key, Object prepared, boolean smooth) {
		try {
			BufferedImage image = (BufferedImage) prepared;
			Tex old = dynamic.remove(key);
			if (old != null) mc().getTextureManager().close(old.id);
			Identifier id = new Identifier("pclient", "platform/" + counter++);
			NativeImageBackedTexture texture = new NativeImageBackedTexture(image);
			mc().getTextureManager().loadTexture(id, texture);
			// Kapak ve sunucu simgeleri küçültülerek çizilir: doğrusal süzgeç (1.21'deki gibi).
			GlStateManager.bindTexture(texture.getGlId());
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST);
			Tex tex = new Tex(id, image.getWidth(), image.getHeight());
			dynamic.put(key, tex);
			return tex;
		} catch (Exception e) {
			return null;
		}
	}

	@Override public Texture stream(String key, int[] argb, int w, int h) {
		Tex tex = dynamic.get(key);
		Object live = tex == null || tex.width != w || tex.height != h ? null : mc().getTextureManager().getTexture(tex.id);
		if (!(live instanceof NativeImageBackedTexture)) {
			BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			image.setRGB(0, 0, w, h, argb, 0, w);
			return dynamic(key, image, false);
		}
		NativeImageBackedTexture texture = (NativeImageBackedTexture) live;
		System.arraycopy(argb, 0, texture.getPixels(), 0, w * h);
		texture.upload();
		return tex;
	}

	@Override public void release(Texture t) {
		if (!(t instanceof Tex)) return;
		Tex tex = (Tex) t;
		dynamic.values().remove(tex);
		mc().getTextureManager().close(tex.id);
	}
}
