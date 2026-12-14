//#if MC < 1.15
//$ package com.patron.pclient.fabric;
//$
//$ import com.mojang.authlib.minecraft.MinecraftProfileTexture;
//$ import com.mojang.blaze3d.platform.GlStateManager;
//$ import com.patron.pclient.platform.Gfx;
//$ import com.patron.pclient.platform.Keys;
//$ import com.patron.pclient.platform.PlayerModel;
//$ import net.minecraft.client.Minecraft;
//$ import net.minecraft.client.resources.DefaultPlayerSkin;
//$
//$ /**
//$  * 1.15 öncesi ana menü oyuncu modeli. O sürümde model parçaları doğrudan OpenGL ile çizilir; PlayerModel120 ile
//$  * aynı yerleşim ve döndürme burada GL matris yığınıyla yapılır. Işık kapalıdır: her yüz tam parlaklıkta görünür.
//$  */
//$ final class PlayerModel114 implements PlayerModel {
//$ 	/** Son oluşturulan model (yalnızca DevShots döndürme testi için). */
//$ 	static PlayerModel114 last;
//$
//$ 	PlayerModel114() { last = this; }
//$
//$ 	void devRotate(float y) { rotationY = y; }
//$
//$ 	private net.minecraft.client.model.PlayerModel<?> wide, slim;
//$ 	private float rotationX = -5f, rotationY = 30f;
//$ 	private int x, y, w, h;
//$ 	private boolean dragging;
//$
//$ 	private net.minecraft.client.model.PlayerModel<?> model(boolean slimArms) {
//$ 		if (slimArms) {
//$ 			if (slim == null) slim = new net.minecraft.client.model.PlayerModel<>(0f, true);
//$ 			return slim;
//$ 		}
//$ 		if (wide == null) wide = new net.minecraft.client.model.PlayerModel<>(0f, false);
//$ 		return wide;
//$ 	}
//$
//$ 	/** Skin bilgisi içeren profil: hesap başına bir kez arka planda alınır, gelene kadar varsayılan skin görünür. */
//$ 	private volatile java.util.UUID fetchedFor;
//$ 	private volatile com.mojang.authlib.GameProfile filled;
//$
//$ 	private com.mojang.authlib.GameProfile profile(Minecraft mc) {
//$ 		var base = mc.getUser().getGameProfile();
//$ 		var id = base.getId();
//$ 		if (id != null && !id.equals(fetchedFor)) {
//$ 			fetchedFor = id;
//$ 			filled = null;
//$ 			var service = mc.getMinecraftSessionService();
//$ 			com.patron.pclient.platform.Async.io(() -> service.fillProfileProperties(base, false)).thenAccept(p -> {
//$ 				if (p != null && id.equals(fetchedFor)) filled = p;
//$ 			});
//$ 		}
//$ 		var p = filled;
//$ 		return p != null ? p : base;
//$ 	}
//$
//$ 	@Override public void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float delta) {
//$ 		this.x = x;
//$ 		this.y = y;
//$ 		this.w = w;
//$ 		this.h = h;
//$ 		if (w <= 0 || h <= 0) return;
//$ 		Minecraft mc = Minecraft.getInstance();
//$ 		var profile = profile(mc);
//$ 		var info = mc.getSkinManager().getInsecureSkinInformation(profile).get(MinecraftProfileTexture.Type.SKIN);
//$ 		var skin = info != null ? mc.getSkinManager().registerTexture(info, MinecraftProfileTexture.Type.SKIN) : DefaultPlayerSkin.getDefaultSkin(profile.getId());
//$ 		boolean slimArms = info != null ? "slim".equals(info.getMetadata("model")) : "slim".equals(DefaultPlayerSkin.getSkinModelName(profile.getId()));
//$ 		var own = com.patron.pclient.gui.AccountSkin.current();
//$ 		if (own != null) {
//$ 			skin = ((Textures121.Tex) own.texture).id();
//$ 			slimArms = own.slim;
//$ 		}
//$ 		var model = model(slimArms);
//$ 		model.setAllVisible(true);
//$ 		model.young = false;
//$ 		mc.getTextureManager().bind(skin);
//$ 		GlStateManager.pushMatrix();
//$ 		// PlayerModel120 ile aynı yerleşim: ayak alanın altında, boy alanın yüksekliği kadar.
//$ 		GlStateManager.translated(x + w / 2.0, y + h, 100.0);
//$ 		float scale = h / 2.125f;
//$ 		GlStateManager.scalef(scale, scale, scale);
//$ 		GlStateManager.translated(0, -0.0625, 0);
//$ 		GlStateManager.translated(0, -1.0625, 0);
//$ 		GlStateManager.rotatef(rotationX, 1f, 0f, 0f);
//$ 		GlStateManager.translated(0, 1.0625, 0);
//$ 		GlStateManager.rotatef(rotationY, 0f, 1f, 0f);
//$ 		GlStateManager.scalef(1f, 1f, -1f);
//$ 		GlStateManager.translated(0, -1.5, 0);
//$ 		GlStateManager.disableLighting();
//$ 		GlStateManager.enableDepthTest();
//$ 		GlStateManager.enableAlphaTest();
//$ 		GlStateManager.enableBlend();
//$ 		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
//$ 		GlStateManager.color4f(1f, 1f, 1f, 1f);
//$ 		float px = 0.0625f;
//$ 		model.head.render(px);
//$ 		model.body.render(px);
//$ 		model.rightArm.render(px);
//$ 		model.leftArm.render(px);
//$ 		model.rightLeg.render(px);
//$ 		model.leftLeg.render(px);
//$ 		// Dış katman (şapka, kollar, bacaklar, ceket) saydam pikselli.
//$ 		model.hat.render(px);
//$ 		model.jacket.render(px);
//$ 		model.rightSleeve.render(px);
//$ 		model.leftSleeve.render(px);
//$ 		model.rightPants.render(px);
//$ 		model.leftPants.render(px);
//$ 		GlStateManager.disableBlend();
//$ 		GlStateManager.popMatrix();
//$ 		// Model ekranın önünde (z=100) çizilir; derinlik temizlenmezse sonra çizilen ipucu yazısı modelin arkasında kalır.
//$ 		GlStateManager.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
//$ 	}
//$
//$ 	@Override public boolean mouseClicked(double mx, double my, int button) {
//$ 		boolean hit = w > 0 && h > 0 && mx >= x && mx < x + w && my >= y && my < y + h;
//$ 		if (hit && button == Keys.MOUSE_LEFT) dragging = true;
//$ 		return hit;
//$ 	}
//$
//$ 	@Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
//$ 		if (!dragging || button != Keys.MOUSE_LEFT) return false;
//$ 		rotationX = Math.max(-50f, Math.min(50f, rotationX - (float) dy * 2.5f));
//$ 		rotationY += (float) dx * 2.5f;
//$ 		return true;
//$ 	}
//$
//$ 	@Override public boolean mouseReleased(double mx, double my, int button) {
//$ 		if (button != Keys.MOUSE_LEFT || !dragging) return false;
//$ 		dragging = false;
//$ 		return true;
//$ 	}
//$ }
//#endif
