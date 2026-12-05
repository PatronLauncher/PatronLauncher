package com.patron.pclient.fabric;

import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.gui.MenuThemes;
import com.patron.pclient.gui.MessageToasts;
import com.patron.pclient.gui.PcScreen;
import com.patron.pclient.platform.Keys;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Bir çekirdek PcScreen'i Minecraft 26.3 ekranı olarak barındırır: boyut, çizim ve girdi olaylarını çekirdeğe iletir.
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
		return Gfx26.fixedScale();
	}

	@Override protected void init() {
		scale = fixedScale();
		screen.resize((int) Math.ceil(width / scale), (int) Math.ceil(height / scale));
	}

	@Override public boolean isPauseScreen() { return screen.isPauseScreen(); }

	/** ESC'yi çekirdek ekran işler (kapanmayan ana menüde yutar). */
	@Override public boolean shouldCloseOnEsc() { return false; }

	@Override public void tick() { screen.tick(); }

	@Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
		if (screen.background() == PcScreen.Background.THEME) {
			// Temalar ekranı: oyun içindeyken de tema görünür, bulanıklaştırma yok.
			if (!MenuThemes.draw(Gfx26.of(g), width, height)) extractPanorama(g, delta);
			g.fillGradient(0, 0, width, height, 0x7004050A, 0xB804050A);
			return;
		}
		if (screen.background() == PcScreen.Background.NONE) return;
		if (screen.background() == PcScreen.Background.TITLE) {
			if (!MenuThemes.draw(Gfx26.of(g), width, height)) extractPanorama(g, delta);
			g.fillGradient(0, 0, width, height, 0x6604050A, 0xB804050A);
			return;
		}
		if (screen.background() == PcScreen.Background.PLAIN) {
			// HUD düzenleyici: oyunda dünya bulanıklaştırılmadan görünür (karartmayı ekran kendisi çizer).
			if (minecraft.level == null && !MenuThemes.draw(Gfx26.of(g), width, height)) extractPanorama(g, delta);
			return;
		}
		if (minecraft.level == null && !MenuThemes.draw(Gfx26.of(g), width, height)) extractPanorama(g, delta);
		if (PClientConfig.get().blur) extractBlurredBackground(g);
		g.fillGradient(0, 0, width, height, 0x8C04050A, 0xC804050A);
	}

	@Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		Gfx26 gfx = Gfx26.of(g);
		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		gfx.uiScale(scale);
		gfx.splitStrata(true);
		try {
			screen.render(gfx, (int) Math.floor(mx / scale), (int) Math.floor(my / scale));
		} finally {
			gfx.splitStrata(false);
		}
		MessageToasts.render(gfx);
		gfx.uiScale(1f);
		g.pose().popMatrix();
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		return screen.mouseClicked(e.x() / scale, e.y() / scale, button(e.button())) || super.mouseClicked(e, doubleClick);
	}

	@Override public boolean mouseReleased(MouseButtonEvent e) {
		return screen.mouseReleased(e.x() / scale, e.y() / scale, button(e.button())) || super.mouseReleased(e);
	}

	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		return screen.mouseDragged(e.x() / scale, e.y() / scale, button(e.button()), dx / scale, dy / scale) || super.mouseDragged(e, dx, dy);
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		return screen.mouseScrolled(x / scale, y / scale, h, v) || super.mouseScrolled(x, y, h, v);
	}

	/** Oyunun tuş/düğme kodu → çekirdeğin (SDL) kodu. 26.3 zaten SDL kullanır; öncesi GLFW. */
	private static int key(int code) {
		//#if MC >= 26.3
		return code;
		//#else
		//$ return com.patron.pclient.platform.KeyCodes.fromGlfw(code);
		//#endif
	}

	private static int button(int code) {
		//#if MC >= 26.3
		return code;
		//#else
		//$ return com.patron.pclient.platform.KeyCodes.mouseFromGlfw(code);
		//#endif
	}

	private static int mods(KeyEvent e) {
		return (e.hasControlDown() ? Keys.MOD_CONTROL : 0) | (e.hasShiftDown() ? Keys.MOD_SHIFT : 0);
	}

	@Override public boolean keyPressed(KeyEvent e) {
		// ESC'yi çekirdek ekran işler (önce menü/hesap paneli, sonra üst ekrana dönüş).
		return screen.keyPressed(key(e.key()), 0, mods(e)) || super.keyPressed(e);
	}

	@Override public boolean charTyped(CharacterEvent e) {
		String s = e.codepointAsString();
		return !s.isEmpty() && screen.charTyped(s.codePointAt(0), 0) || super.charTyped(e);
	}

	@Override public void removed() { screen.removed(); }

	@Override public void onClose() { screen.onClose(); }
}
