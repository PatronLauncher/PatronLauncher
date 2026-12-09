package com.patron.pclient.lf;

import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.PlayerModel;

/** Ana menüdeki oyuncu modeli: 1.8.9 için henüz çizilmiyor (alan boş kalır). */
final class PlayerModel189 implements PlayerModel {
	@Override public void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float delta) {}
	@Override public boolean mouseClicked(double x, double y, int button) { return false; }
	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return false; }
	@Override public boolean mouseReleased(double x, double y, int button) { return false; }
}
