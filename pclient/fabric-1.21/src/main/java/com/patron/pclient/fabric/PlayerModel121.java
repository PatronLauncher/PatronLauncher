//#if MC >= 1.20.2
// PlayerSkinWidget 1.20.2'de geldi; öncesinde PlayerModel120 aynı çizimi kendisi yapar.
package com.patron.pclient.fabric;

import com.patron.pclient.gui.AccountSkin;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.PlayerModel;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerSkinWidget;
//#if MC >= 1.21.9
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
//#else
//$ import net.minecraft.client.resources.PlayerSkin;
//#endif

/** Ana menüdeki 3D oyuncu modeli: oyunun PlayerSkinWidget'ı; sürükleme vanilla ekranlardaki gibi iletilir. */
final class PlayerModel121 implements PlayerModel {
	private PlayerSkinWidget widget;
	/** Bileşenin kurulduğu profil: hesap kimliği ve skin bilgisinin gelip gelmediği. */
	private String profileKey;
	private boolean dragging;

	PlayerModel121() { sync(); }

	/**
	 * Hesabın profili (skin bilgisiyle) oyun açıldıktan biraz sonra gelir; hazır başlatmada hesap da sonradan değişir.
	 * Bileşen skinini kurulurken sabitlediği için profil değişince yeniden kurulur, yoksa varsayılan skin kalırdı.
	 */
	private void sync() {
		Minecraft mc = Minecraft.getInstance();
		var profile = mc.getGameProfile();
		//#if MC >= 1.21.9
		String key = profile.id() + (profile.properties().containsKey("textures") ? "+" : "-");
		//#else
		//$ String key = profile.getId() + (profile.getProperties().containsKey("textures") ? "+" : "-");
		//#endif
		if (key.equals(profileKey)) return;
		profileKey = key;
		//#if MC >= 1.21.9
		widget = new PlayerSkinWidget(60, 100, mc.getEntityModels(), withAccountSkin(mc.getSkinManager().createLookup(profile, false)));
		//#else
		//$ widget = new PlayerSkinWidget(60, 100, mc.getEntityModels(), withAccountSkin(mc.getSkinManager().lookupInsecure(profile)));
		//#endif
	}

	/** Launcher'ın verdiği hesap skini; yoksa oyunun kendi bulduğu (pelerin her durumda oyunun bildiğidir). */
	private static Supplier<PlayerSkin> withAccountSkin(Supplier<PlayerSkin> game) {
		return () -> {
			PlayerSkin base = game.get();
			AccountSkin.Skin own = AccountSkin.current();
			if (own == null) return base;
			var id = ((Textures121.Tex) own.texture).id();
			//#if MC >= 1.21.9
			return new PlayerSkin(new ClientAsset.ResourceTexture(id, id), base.cape(), base.elytra(),
				own.slim ? PlayerModelType.SLIM : PlayerModelType.WIDE, base.secure());
			//#else
			//$ return new PlayerSkin(id, null, base.capeTexture(), base.elytraTexture(),
			//$ 	own.slim ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, base.secure());
			//#endif
		};
	}

	/** Çekirdeğin düğme kodu (SDL: sol 1) oyunun bileşenine GLFW koduyla (sol 0) verilir. */
	private static int glfw(int button) {
		return com.patron.pclient.platform.KeyCodes.mouseToGlfw(button);
	}

	//#if MC >= 1.21.9
	private static MouseButtonEvent event(double x, double y, int button) {
		return new MouseButtonEvent(x, y, new MouseButtonInfo(glfw(button), 0));
	}
	//#endif

	/** Ekranın sabit ölçeği (çekirdek koordinatı × k = arayüz koordinatı); fare olayları da bununla çevrilir. */
	private float k = 1f;

	@Override public void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float delta) {
		if (!dragging) sync();
		// Oyuncu modeli çizim dönüşümünü yok sayıp arayüz koordinatıyla çizilir: ölçek bu çizim için geri alınır.
		k = ((Gfx121) g).uiScale();
		widget.setX(Math.round(x * k));
		widget.setY(Math.round(y * k));
		widget.setSize(Math.round(w * k), Math.round(h * k));
		if (w <= 0 || h <= 0) return;
		var raw = Gfx121.raw(g);
		Pose2D.push(raw);
		Pose2D.scale(raw, 1f / k, 1f / k);
		widget.render(raw, Math.round(mouseX * k), Math.round(mouseY * k), delta);
		Pose2D.pop(raw);
		//#if MC < 1.21
		//$ // Model ekranın önünde (z=100) çizilir; derinlik temizlenmezse sonra çizilen ipucu yazısı modelin arkasında kalır.
		//$ raw.flush();
		//$ com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
		//#endif
	}

	@Override public boolean mouseClicked(double x, double y, int button) {
		//#if MC >= 1.21.9
		boolean hit = widget.mouseClicked(event(x * k, y * k, button), false);
		//#else
		//$ boolean hit = widget.mouseClicked(x * k, y * k, glfw(button));
		//#endif
		if (hit && button == Keys.MOUSE_LEFT) dragging = true;
		return hit;
	}

	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		//#if MC >= 1.21.9
		return dragging && button == Keys.MOUSE_LEFT && widget.mouseDragged(event(x * k, y * k, button), dx * k, dy * k);
		//#else
		//$ return dragging && button == Keys.MOUSE_LEFT && widget.mouseDragged(x * k, y * k, glfw(button), dx * k, dy * k);
		//#endif
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		if (button != Keys.MOUSE_LEFT || !dragging) return false;
		dragging = false;
		//#if MC >= 1.21.9
		return widget.mouseReleased(event(x * k, y * k, button));
		//#else
		//$ return widget.mouseReleased(x * k, y * k, glfw(button));
		//#endif
	}
}
//#endif
