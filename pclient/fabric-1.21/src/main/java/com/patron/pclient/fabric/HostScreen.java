package com.patron.pclient.fabric;

import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.gui.MenuThemes;
import com.patron.pclient.gui.MessageToasts;
import com.patron.pclient.gui.PcScreen;
import com.patron.pclient.platform.KeyCodes;
import com.patron.pclient.platform.Keys;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
//#if MC >= 1.21.9
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//#endif
import net.minecraft.network.chat.Component;

/**
 * Bir çekirdek PcScreen'i Minecraft 1.21.11 ekranı olarak barındırır: boyut, çizim ve girdi olaylarını çekirdeğe iletir.
 * Yalnızca Minecraft'a özgü kısımlar (dönen manzara, bulanıklaştırma, mesaj bildirimleri) burada kalır.
 */
public final class HostScreen extends Screen {
	private final PcScreen screen;

	private HostScreen(PcScreen screen) {
		super(Component.literal(screen.title()));
		this.screen = screen;
	}

	/** Çekirdek ekranın (varsa mevcut) barındırıcısı; aynı ekran için hep aynı Minecraft ekranı döner. */
	public static synchronized HostScreen of(PcScreen screen) {
		// Ekranın kendi alanında tutulur: statik bir haritada (WeakHashMap değeri anahtarı tuttuğu için) hiç silinmiyordu.
		if (screen.host instanceof HostScreen) return (HostScreen) screen.host;
		HostScreen host = new HostScreen(screen);
		screen.host = host;
		return host;
	}

	public PcScreen screen() { return screen; }

	/** Çekirdek koordinatı × scale = oyunun arayüz koordinatı. Sabit ölçekli ekranlarda arayüz ölçeği ne olursa olsun ölçek 2. */
	private float scale = 1f;

	private float fixedScale() {
		if (!screen.fixedScale()) return 1f;
		return Gfx121.fixedScale();
	}

	@Override protected void init() {
		scale = fixedScale();
		screen.resize((int) Math.ceil(width / scale), (int) Math.ceil(height / scale));
	}

	@Override public boolean isPauseScreen() { return screen.isPauseScreen(); }

	/** ESC'yi çekirdek ekran işler (kapanmayan ana menüde yutar). */
	@Override public boolean shouldCloseOnEsc() { return false; }

	@Override public void tick() { screen.tick(); }

	//#if MC >= 1.20.2
	@Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) { drawBackground(g, delta); }
	//#endif

	//#if MC < 1.20.5
	//$ // 1.20.5 öncesinde Screen'in panoraması yoktu; ana menünün küp haritası burada çizilir.
	//$ private static final net.minecraft.client.renderer.PanoramaRenderer PANORAMA =
	//$ 	new net.minecraft.client.renderer.PanoramaRenderer(net.minecraft.client.gui.screens.TitleScreen.CUBE_MAP);
	//#endif

	private void panorama(GuiGraphics g, float delta) {
		//#if MC >= 1.20.5
		renderPanorama(g, delta);
		//#else
		//$ PANORAMA.render(delta, 1f);
		//#endif
	}

	private void drawBackground(GuiGraphics g, float delta) {
		if (screen.background() == PcScreen.Background.THEME) {
			// Temalar ekranı: oyun içindeyken de tema görünür, bulanıklaştırma yok.
			if (!MenuThemes.draw(Gfx121.of(g), width, height)) panorama(g, delta);
			g.fillGradient(0, 0, width, height, 0x7004050A, 0xB804050A);
			return;
		}
		if (screen.background() == PcScreen.Background.NONE) return;
		if (screen.background() == PcScreen.Background.TITLE) {
			if (!MenuThemes.draw(Gfx121.of(g), width, height)) panorama(g, delta);
			g.fillGradient(0, 0, width, height, 0x6604050A, 0xB804050A);
			return;
		}
		if (screen.background() == PcScreen.Background.PLAIN) {
			// HUD düzenleyici: oyunda dünya bulanıklaştırılmadan görünür (karartmayı ekran kendisi çizer).
			if (minecraft.level == null && !MenuThemes.draw(Gfx121.of(g), width, height)) panorama(g, delta);
			return;
		}
		if (minecraft.level == null && !MenuThemes.draw(Gfx121.of(g), width, height)) panorama(g, delta);
		//#if MC >= 1.21.6
		if (PClientConfig.get().blur) renderBlurredBackground(g);
		//#elif MC >= 1.21.2
		//$ if (PClientConfig.get().blur) renderBlurredBackground();
		//#elif MC >= 1.20.5
		//$ if (PClientConfig.get().blur) renderBlurredBackground(delta);
		//#endif
		//#if MC >= 1.20.5
		g.fillGradient(0, 0, width, height, 0x8C04050A, 0xC804050A);
		//#else
		//$ // Bulanıklaştırma yok: dünya ve HUD daha koyu bir geçişle örtülür.
		//$ g.fillGradient(0, 0, width, height, 0xC404050A, 0xE404050A);
		//#endif
	}

	//#if MC >= 1.20
	@Override public void render(GuiGraphics g, int mx, int my, float delta) {
	//#elif MC >= 1.15
	//$ @Override public void render(com.mojang.blaze3d.vertex.PoseStack pose, int mx, int my, float delta) {
	//$ 	GuiGraphics g = GuiGraphics.of(pose);
	//#else
	//$ @Override public void render(int mx, int my, float delta) {
	//$ 	GuiGraphics g = GuiGraphics.of(com.patron.pclient.legacy.PoseStack.GL);
	//#endif
		//#if MC < 1.21.6
		//$ // 1.21.6 öncesi arka planı oyun değil Screen.render çizer; super.render çağrılmadığı için burada.
		//$ drawBackground(g, delta);
		//#endif
		Gfx121 gfx = Gfx121.of(g);
		Pose2D.push(g);
		Pose2D.scale(g, scale, scale);
		gfx.uiScale(scale);
		gfx.splitStrata(true);
		try {
			screen.render(gfx, (int) Math.floor(mx / scale), (int) Math.floor(my / scale));
		} finally {
			gfx.splitStrata(false);
		}
		MessageToasts.render(gfx);
		gfx.uiScale(1f);
		Pose2D.pop(g);
	}

	//#if MC >= 1.21.9
	@Override public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		return screen.mouseClicked(e.x() / scale, e.y() / scale, KeyCodes.mouseFromGlfw(e.button())) || super.mouseClicked(e, doubleClick);
	}

	@Override public boolean mouseReleased(MouseButtonEvent e) {
		return screen.mouseReleased(e.x() / scale, e.y() / scale, KeyCodes.mouseFromGlfw(e.button())) || super.mouseReleased(e);
	}

	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		return screen.mouseDragged(e.x() / scale, e.y() / scale, KeyCodes.mouseFromGlfw(e.button()), dx / scale, dy / scale) || super.mouseDragged(e, dx, dy);
	}

	//#else
	//$ @Override public boolean mouseClicked(double x, double y, int button) {
	//$ 	return screen.mouseClicked(x / scale, y / scale, KeyCodes.mouseFromGlfw(button)) || super.mouseClicked(x, y, button);
	//$ }
	//$
	//$ @Override public boolean mouseReleased(double x, double y, int button) {
	//$ 	return screen.mouseReleased(x / scale, y / scale, KeyCodes.mouseFromGlfw(button)) || super.mouseReleased(x, y, button);
	//$ }
	//$
	//$ @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
	//$ 	return screen.mouseDragged(x / scale, y / scale, KeyCodes.mouseFromGlfw(button), dx / scale, dy / scale) || super.mouseDragged(x, y, button, dx, dy);
	//$ }
	//#endif

	//#if MC >= 1.20.2
	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		return screen.mouseScrolled(x / scale, y / scale, h, v) || super.mouseScrolled(x, y, h, v);
	}
	//#else
	//$ @Override public boolean mouseScrolled(double x, double y, double v) {
	//$ 	return screen.mouseScrolled(x / scale, y / scale, 0, v) || super.mouseScrolled(x, y, v);
	//$ }
	//#endif

	//#if MC >= 1.21.9
	private static int mods(KeyEvent e) {
		return (e.hasControlDown() ? Keys.MOD_CONTROL : 0) | (e.hasShiftDown() ? Keys.MOD_SHIFT : 0);
	}

	@Override public boolean keyPressed(KeyEvent e) {
		// 1.21.11 GLFW tuş kodu gönderir; çekirdek SDL kodlarıyla çalışır (KeyCodes çevirir). ESC'yi çekirdek ekran işler.
		return screen.keyPressed(KeyCodes.fromGlfw(e.key()), 0, mods(e)) || super.keyPressed(e);
	}

	@Override public boolean charTyped(CharacterEvent e) {
		String s = e.codepointAsString();
		return !s.isEmpty() && screen.charTyped(s.codePointAt(0), 0) || super.charTyped(e);
	}
	//#else
	//$ /** GLFW değiştirici bitleri: Shift = 1, Ctrl = 2. */
	//$ private static int mods(int modifiers) {
	//$ 	return ((modifiers & 2) != 0 ? Keys.MOD_CONTROL : 0) | ((modifiers & 1) != 0 ? Keys.MOD_SHIFT : 0);
	//$ }
	//$
	//$ @Override public boolean keyPressed(int key, int scancode, int modifiers) {
	//$ 	return screen.keyPressed(KeyCodes.fromGlfw(key), 0, mods(modifiers)) || super.keyPressed(key, scancode, modifiers);
	//$ }
	//$
	//$ @Override public boolean charTyped(char c, int modifiers) {
	//$ 	return screen.charTyped(c, 0) || super.charTyped(c, modifiers);
	//$ }
	//#endif

	@Override public void removed() { screen.removed(); }

	@Override public void onClose() { screen.onClose(); }
}
