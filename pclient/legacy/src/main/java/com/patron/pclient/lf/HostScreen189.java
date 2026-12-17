package com.patron.pclient.lf;

import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.gui.MenuThemes;
import com.patron.pclient.gui.MessageToasts;
import com.patron.pclient.gui.PcScreen;
import com.patron.pclient.platform.Keys;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

/** Bir çekirdek PcScreen'i Minecraft 1.8.9 ekranı olarak barındırır: boyut, çizim ve girdi olaylarını çekirdeğe iletir. */
public final class HostScreen189 extends Screen {
	private final PcScreen screen;
	/** Çekirdek koordinatı × scale = oyunun arayüz koordinatı. */
	private float scale = 1f;
	private int lastX, lastY;

	private HostScreen189(PcScreen screen) { this.screen = screen; }

	/** Çekirdek ekranın (varsa mevcut) barındırıcısı; aynı ekran için hep aynı Minecraft ekranı döner. */
	public static synchronized HostScreen189 of(PcScreen screen) {
		if (screen.host instanceof HostScreen189) return (HostScreen189) screen.host;
		HostScreen189 host = new HostScreen189(screen);
		screen.host = host;
		return host;
	}

	public PcScreen screen() { return screen; }

	@Override public void init() {
		Keyboard.enableRepeatEvents(true);
		scale = screen.fixedScale() ? Gfx189.fixedScale() : 1f;
		screen.resize((int) Math.ceil(width / scale), (int) Math.ceil(height / scale));
	}

	@Override public boolean shouldPauseGame() { return screen.isPauseScreen(); }

	@Override public void tick() { screen.tick(); }

	private void drawBackground() {
		Gfx189 g = Gfx189.INSTANCE;
		PcScreen.Background bg = screen.background();
		if (bg == PcScreen.Background.NONE) return;
		boolean menu = client.world == null || bg == PcScreen.Background.THEME || bg == PcScreen.Background.TITLE;
		if (bg == PcScreen.Background.PLAIN && client.world != null) return;
		if (menu) {
			if (!MenuThemes.draw(g, width, height)) Panorama189.draw(width, height);
			g.gradient(0, 0, width, height, 0x6604050A, 0xB804050A);
			return;
		}
		// Bulanıklaştırma yok: dünya daha koyu bir geçişle örtülür (1.20.5 öncesi gibi).
		g.gradient(0, 0, width, height, PClientConfig.get().blur ? 0xC404050A : 0xB004050A, 0xE404050A);
	}

	/** Geliştirme: son ölçümden beri çizilen kare sayısı ve toplam süre (ns). */
	static int devFrames;
	static long devNanos;

	@Override public void render(int mx, int my, float delta) {
		long started = DevShots189.active() ? System.nanoTime() : 0;
		draw(mx, my);
		if (started != 0) {
			org.lwjgl.opengl.GL11.glFinish();
			devFrames++;
			devNanos += System.nanoTime() - started;
		}
	}

	private void draw(int mx, int my) {
		GlStateManager.disableLighting();
		GlStateManager.disableDepthTest();
		drawBackground();
		Gfx189 g = Gfx189.INSTANCE;
		GlStateManager.pushMatrix();
		GlStateManager.scale(scale, scale, 1f);
		g.uiScale(scale);
		try {
			screen.render(g, (int) Math.floor(mx / scale), (int) Math.floor(my / scale));
			MessageToasts.render(g);
		} finally {
			g.uiScale(1f);
			GlStateManager.popMatrix();
			GlStateManager.enableDepthTest();
		}
	}

	@Override protected void mouseClicked(int x, int y, int button) {
		lastX = x;
		lastY = y;
		screen.mouseClicked(x / scale, y / scale, LwjglKeys.mouse(button));
	}

	@Override protected void mouseReleased(int x, int y, int button) {
		if (button >= 0) screen.mouseReleased(x / scale, y / scale, LwjglKeys.mouse(button));
	}

	@Override protected void mouseDragged(int x, int y, int button, long time) {
		screen.mouseDragged(x / scale, y / scale, LwjglKeys.mouse(button), (x - lastX) / scale, (y - lastY) / scale);
		lastX = x;
		lastY = y;
	}

	@Override public void handleMouse() {
		super.handleMouse();
		int wheel = Mouse.getEventDWheel();
		if (wheel == 0) return;
		int x = Mouse.getEventX() * width / client.width, y = height - Mouse.getEventY() * height / client.height - 1;
		screen.mouseScrolled(x / scale, y / scale, 0, Math.signum(wheel));
	}

	/** Açık PClient ekranının bekleyen fare ve klavye olaylarını işler (her karenin başında). */
	public static void frameInput() {
		Screen open = MinecraftClient.getInstance().currentScreen;
		if (open instanceof HostScreen189 && Display.isCreated()) open.handleInput();
	}

	private static int mods() {
		return (hasControlDown() ? Keys.MOD_CONTROL : 0) | (hasShiftDown() ? Keys.MOD_SHIFT : 0) | (hasAltDown() ? Keys.MOD_ALT : 0);
	}

	/** Ekranı açan tuş olayının zamanı: aynı olay ekrana da gelirse yok sayılır. */
	private static long ignoredEvent = -1;

	/** Şu an işlenen klavye olayı bir kısayolla ekran açtı. */
	public static void ignoreCurrentKey() { ignoredEvent = Keyboard.getEventNanoseconds(); }

	/** ESC'yi de çekirdek ekran işler (kapanmayan ana menüde yutar); vanilla kapatma yolu çağrılmaz. */
	@Override protected void keyPressed(char c, int key) {
		boolean opener = ignoredEvent != -1 && ignoredEvent == Keyboard.getEventNanoseconds();
		ignoredEvent = -1;
		if (opener) return;
		screen.keyTyped(c, LwjglKeys.toSdl(key), key, mods());
	}

	@Override public void removed() {
		Keyboard.enableRepeatEvents(false);
		screen.removed();
	}
}
