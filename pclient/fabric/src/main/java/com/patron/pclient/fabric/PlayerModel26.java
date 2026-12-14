package com.patron.pclient.fabric;

import com.patron.pclient.gui.AccountSkin;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.PlayerModel;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** Ana menüdeki 3D oyuncu modeli: oyunun PlayerSkinWidget'ı; sürükleme vanilla ekranlardaki gibi iletilir. */
final class PlayerModel26 implements PlayerModel {
	private PlayerSkinWidget widget;
	/** Bileşenin kurulduğu profil: hesap kimliği ve skin bilgisinin gelip gelmediği. */
	private String profileKey;
	private boolean dragging;

	PlayerModel26() { sync(); }

	/**
	 * Hesabın profili (skin bilgisiyle) oyun açıldıktan biraz sonra gelir; hazır başlatmada hesap da sonradan değişir.
	 * Bileşen skinini kurulurken sabitlediği için profil değişince yeniden kurulur, yoksa varsayılan skin kalırdı.
	 */
	private void sync() {
		Minecraft mc = Minecraft.getInstance();
		var profile = mc.getGameProfile();
		String key = profile.id() + (profile.properties().containsKey("textures") ? "+" : "-");
		if (key.equals(profileKey)) return;
		profileKey = key;
		widget = new PlayerSkinWidget(60, 100, mc.getEntityModels(), withAccountSkin(mc.getSkinManager().createLookup(profile, false)));
	}

	/** Launcher'ın verdiği hesap skini; yoksa oyunun kendi bulduğu (pelerin her durumda oyunun bildiğidir). */
	private static Supplier<PlayerSkin> withAccountSkin(Supplier<PlayerSkin> game) {
		return () -> {
			PlayerSkin base = game.get();
			AccountSkin.Skin own = AccountSkin.current();
			if (own == null) return base;
			var id = ((Textures26.Tex) own.texture).id();
			return new PlayerSkin(new ClientAsset.ResourceTexture(id, id), base.cape(), base.elytra(),
				own.slim ? PlayerModelType.SLIM : PlayerModelType.WIDE, base.secure());
		};
	}

	private static MouseButtonEvent event(double x, double y, int button) {
		//#if MC >= 26.3
		return new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
		//#else
		//$ // 26.3 öncesi oyun GLFW kodlarını kullanır (sol 0); çekirdeğin kodu SDL'dir (sol 1).
		//$ return new MouseButtonEvent(x, y, new MouseButtonInfo(com.patron.pclient.platform.KeyCodes.mouseToGlfw(button), 0));
		//#endif
	}

	/** Ekranın sabit ölçeği (çekirdek koordinatı × k = arayüz koordinatı); fare olayları da bununla çevrilir. */
	private float k = 1f;

	@Override public void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float delta) {
		if (!dragging) sync();
		// Oyuncu modeli çizim dönüşümünü yok sayıp arayüz koordinatıyla çizilir: ölçek bu çizim için geri alınır.
		k = ((Gfx26) g).uiScale();
		widget.setX(Math.round(x * k));
		widget.setY(Math.round(y * k));
		widget.setSize(Math.round(w * k), Math.round(h * k));
		if (w <= 0 || h <= 0) return;
		var pose = Gfx26.raw(g).pose();
		pose.pushMatrix();
		pose.scale(1f / k, 1f / k);
		widget.extractRenderState(Gfx26.raw(g), Math.round(mouseX * k), Math.round(mouseY * k), delta);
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
