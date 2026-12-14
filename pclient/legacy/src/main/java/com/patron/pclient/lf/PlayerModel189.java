package com.patron.pclient.lf;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.gui.AccountSkin;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.PlayerModel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import java.util.Map;
import java.util.UUID;

/**
 * Ana menüdeki oyuncu modeli (1.8.9): model parçaları sabit işlevli GL ile çizilir; yerleşim ve sürükleyerek döndürme
 * diğer sürümlerdeki modelle aynıdır. Işık kapalıdır: her yüz tam parlaklıkta görünür.
 */
final class PlayerModel189 implements PlayerModel {
	private static PlayerEntityModel wide, slim;
	private float rotationX = -5f, rotationY = 30f;
	private int x, y, w, h;
	private boolean dragging;

	/** Son oluşturulan model (yalnızca DevShots189 döndürme testi için). */
	static PlayerModel189 last;

	PlayerModel189() { last = this; }

	/** DevShots189: varsayılan skini (Steve/Alex) seçtiren kimlik. */
	static UUID devId;

	void devRotate(float y) { rotationY = y; }

	private static PlayerEntityModel model(boolean slimArms) {
		if (slimArms) {
			if (slim == null) slim = new PlayerEntityModel(0f, true);
			return slim;
		}
		if (wide == null) wide = new PlayerEntityModel(0f, false);
		return wide;
	}

	/** Skin bilgisi içeren profil: hesap başına bir kez arka planda alınır, gelene kadar varsayılan skin görünür. */
	private static volatile UUID fetchedFor;
	private static volatile GameProfile filled;

	private static GameProfile profile(MinecraftClient mc) {
		GameProfile base = mc.getSession().getProfile();
		UUID id = base.getId();
		if (id != null && !id.equals(fetchedFor)) {
			fetchedFor = id;
			filled = null;
			MinecraftSessionService service = mc.getSessionService();
			Async.io(() -> service.fillProfileProperties(base, false)).thenAccept(p -> {
				if (p != null && id.equals(fetchedFor)) filled = p;
			});
		}
		GameProfile p = filled;
		return p != null ? p : base;
	}

	@Override public void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float delta) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		if (w <= 0 || h <= 0) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		GameProfile profile = profile(mc);
		Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> textures = mc.getSkinProvider().getTextures(profile);
		MinecraftProfileTexture info = textures.get(MinecraftProfileTexture.Type.SKIN);
		UUID id = DevShots189.active() && devId != null ? devId : profile.getId() == null ? new UUID(0, 0) : profile.getId();
		Identifier skin = info != null ? mc.getSkinProvider().loadSkin(info, MinecraftProfileTexture.Type.SKIN) : DefaultSkinHelper.getTexture(id);
		boolean slimArms = info != null ? "slim".equals(info.getMetadata("model")) : "slim".equals(DefaultSkinHelper.getModel(id));
		AccountSkin.Skin own = AccountSkin.current();
		if (own != null) {
			skin = ((Textures189.Tex) own.texture).id;
			slimArms = own.slim;
		}
		PlayerEntityModel model = model(slimArms);
		model.setVisible(true);
		model.child = false;
		mc.getTextureManager().bindTexture(skin);
		GlStateManager.pushMatrix();
		// Diğer sürümlerle aynı yerleşim: ayak alanın altında, boy alanın yüksekliği kadar.
		GlStateManager.translate(x + w / 2.0, y + h, 100.0);
		float scale = h / 2.125f;
		GlStateManager.scale(scale, scale, scale);
		GlStateManager.translate(0, -0.0625, 0);
		GlStateManager.translate(0, -1.0625, 0);
		GlStateManager.rotate(rotationX, 1f, 0f, 0f);
		GlStateManager.translate(0, 1.0625, 0);
		GlStateManager.rotate(rotationY, 0f, 1f, 0f);
		GlStateManager.scale(1f, 1f, -1f);
		GlStateManager.translate(0, -1.5, 0);
		GlStateManager.disableLighting();
		GlStateManager.enableDepthTest();
		GlStateManager.enableAlphaTest();
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		GlStateManager.color(1f, 1f, 1f, 1f);
		float px = 0.0625f;
		model.head.render(px);
		model.body.render(px);
		model.rightArm.render(px);
		model.leftArm.render(px);
		model.rightLeg.render(px);
		model.leftLeg.render(px);
		// Dış katman (şapka, kollar, bacaklar, ceket) saydam pikselli.
		model.hat.render(px);
		model.jacket.render(px);
		model.rightSleeve.render(px);
		model.leftSleeve.render(px);
		model.rightPants.render(px);
		model.leftPants.render(px);
		GlStateManager.popMatrix();
		// Model ekranın önünde (z=100) çizilir; derinlik temizlenmezse sonra çizilen yazılar modelin arkasında kalır.
		GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
		GlStateManager.disableDepthTest();
	}

	@Override public boolean mouseClicked(double mx, double my, int button) {
		boolean hit = w > 0 && h > 0 && mx >= x && mx < x + w && my >= y && my < y + h;
		if (hit && button == Keys.MOUSE_LEFT) dragging = true;
		return hit;
	}

	@Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
		if (!dragging || button != Keys.MOUSE_LEFT) return false;
		rotationX = Math.max(-50f, Math.min(50f, rotationX - (float) dy * 2.5f));
		rotationY += (float) dx * 2.5f;
		return true;
	}

	@Override public boolean mouseReleased(double mx, double my, int button) {
		if (button != Keys.MOUSE_LEFT || !dragging) return false;
		dragging = false;
		return true;
	}
}
