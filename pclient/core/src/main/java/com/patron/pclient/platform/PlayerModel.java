package com.patron.pclient.platform;

/** Oyuncunun 3D modeli (oyunun kendi bileşeni); sürükleyerek döndürülür. Fare olayları ekran tarafından iletilir. */
public interface PlayerModel {
	/** Verilen alana çizer; alan sıfırsa çizmez ve sürükleme alanı kapanır. */
	void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float delta);

	boolean mouseClicked(double x, double y, int button);

	boolean mouseDragged(double x, double y, int button, double dx, double dy);

	boolean mouseReleased(double x, double y, int button);
}
