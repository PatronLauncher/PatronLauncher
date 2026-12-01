//#if MC < 1.20.2
//$ package com.patron.pclient.fabric;
//$
//$ import com.patron.pclient.platform.Gfx;
//$ import com.patron.pclient.platform.PlayerModel;
//$ import net.minecraft.client.Minecraft;
//$
//$ /**
//$  * 1.20.2 öncesi ana menü oyuncu modeli: oyunun PlayerSkinWidget'ı yoktur; skin dokusundan önden görünüm çizilir
//$  * (kafa, gövde, kollar, bacaklar ve üst katmanlar). Döndürülemez.
//$  */
//$ final class PlayerModelFlat implements PlayerModel {
//$ 	/** Skin dokusunda {u, v, genişlik, yükseklik, figürde x, figürde y}: önce taban, sonra üst katman. */
//$ 	private static final int[][] PARTS = {
//$ 		{8, 8, 8, 8, 4, 0}, {20, 20, 8, 12, 4, 8}, {44, 20, 4, 12, 0, 8}, {36, 52, 4, 12, 12, 8}, {4, 20, 4, 12, 4, 20}, {20, 52, 4, 12, 8, 20},
//$ 		{40, 8, 8, 8, 4, 0}, {20, 36, 8, 12, 4, 8}, {44, 36, 4, 12, 0, 8}, {52, 52, 4, 12, 12, 8}, {4, 36, 4, 12, 4, 20}, {4, 52, 4, 12, 8, 20},
//$ 	};
//$
//$ 	@Override public void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float delta) {
//$ 		if (w <= 0 || h <= 0) return;
//$ 		Minecraft mc = Minecraft.getInstance();
//$ 		var skin = mc.getSkinManager().getInsecureSkinLocation(mc.getUser().getGameProfile());
//$ 		// Figür 16x32 skin pikseli; alana sığacak en büyük ölçek, ortada.
//$ 		float s = Math.min(w / 16f, h / 32f);
//$ 		var raw = Gfx121.raw(g);
//$ 		Pose2D.push(raw);
//$ 		Pose2D.translate(raw, x + (w - 16 * s) / 2f, y + (h - 32 * s) / 2f);
//$ 		Pose2D.scale(raw, s, s);
//$ 		for (int[] p : PARTS) Gfx121.blit(raw, skin, p[4], p[5], p[0], p[1], p[2], p[3], p[2], p[3], 64, 64);
//$ 		Pose2D.pop(raw);
//$ 	}
//$
//$ 	@Override public boolean mouseClicked(double x, double y, int button) { return false; }
//$
//$ 	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return false; }
//$
//$ 	@Override public boolean mouseReleased(double x, double y, int button) { return false; }
//$ }
//#endif
