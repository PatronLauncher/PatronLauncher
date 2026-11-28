package com.patron.pclient.fabric;

import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.PlayerModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Ana menüdeki 3D oyuncu modeli: oyunun PlayerSkinWidget'ı; sürükleme vanilla ekranlardaki gibi iletilir. */
final class PlayerModel121 implements PlayerModel {
	private final PlayerSkinWidget widget;
	private boolean dragging;

	PlayerModel121() {
		Minecraft mc = Minecraft.getInstance();
		widget = new PlayerSkinWidget(60, 100, mc.getEntityModels(), mc.getSkinManager().createLookup(mc.getGameProfile(), false));
	}

	/** Çekirdeğin düğme kodu (SDL: sol 1) 1.21.11 bileşenine GLFW koduyla (sol 0) verilir. */
	private static MouseButtonEvent event(double x, double y, int button) {
		return new MouseButtonEvent(x, y, new MouseButtonInfo(com.patron.pclient.platform.KeyCodes.mouseToGlfw(button), 0));
	}

	/** Ekranın sabit ölçeği (çekirdek koordinatı × k = arayüz koordinatı); fare olayları da bununla çevrilir. */
	private float k = 1f;

	@Override public void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float delta) {
		// Oyuncu modeli çizim dönüşümünü yok sayıp arayüz koordinatıyla çizilir: ölçek bu çizim için geri alınır.
		k = ((Gfx121) g).uiScale();
		widget.setX(Math.round(x * k));
		widget.setY(Math.round(y * k));
		widget.setSize(Math.round(w * k), Math.round(h * k));
		if (w <= 0 || h <= 0) return;
		var pose = Gfx121.raw(g).pose();
		pose.pushMatrix();
		pose.scale(1f / k, 1f / k);
		widget.render(Gfx121.raw(g), Math.round(mouseX * k), Math.round(mouseY * k), delta);
		pose.popMatrix();
	}

	@Override public boolean mouseClicked(double x, double y, int button) {
		boolean hit = widget.mouseClicked(event(x * k, y * k, button), false);
		if (hit && button == Keys.MOUSE_LEFT) dragging = true;
		return hit;
	}

	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		return dragging && button == Keys.MOUSE_LEFT && widget.mouseDragged(event(x * k, y * k, button), dx * k, dy * k);
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		if (button != Keys.MOUSE_LEFT || !dragging) return false;
		dragging = false;
		return widget.mouseReleased(event(x * k, y * k, button));
	}
}
