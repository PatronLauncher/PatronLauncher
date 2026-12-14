//#if MC < 1.20.2 && MC >= 1.15
//$ package com.patron.pclient.fabric;
//$
//$ import com.mojang.authlib.minecraft.MinecraftProfileTexture;
//$ import com.mojang.blaze3d.platform.Lighting;
//$ import com.mojang.math.Axis;
//$ import com.patron.pclient.platform.Gfx;
//$ import com.patron.pclient.platform.Keys;
//$ import com.patron.pclient.platform.PlayerModel;
//$ import net.minecraft.client.Minecraft;
//#if MC >= 1.17
//$ import net.minecraft.client.model.geom.ModelLayers;
//#endif
//$ import net.minecraft.client.renderer.texture.OverlayTexture;
//$ import net.minecraft.client.resources.DefaultPlayerSkin;
//$
//$ /**
//$  * 1.20.2 öncesi ana menü oyuncu modeli. Oyunun PlayerSkinWidget'ı henüz yoktu; aynı çizim burada yapılır: oyuncu
//$  * modeli skin dokusuyla 3D çizilir ve sürükleyerek döndürülür (yatayda serbest, dikeyde sınırlı).
//$  */
//$ final class PlayerModel120 implements PlayerModel {
//$ 	/** Tek yön, iki ışık: Unshaded her normali bu yöne çevirdiğinden her yüz tam aydınlanır. */
//$ 	private static final org.joml.Vector3f LIGHT_0 = new org.joml.Vector3f(0f, 0f, 1f), LIGHT_1 = new org.joml.Vector3f(0f, 0f, 1f);
//$ 	/** Son oluşturulan model (yalnızca DevShots döndürme testi için). */
//$ 	static PlayerModel120 last;
//$
//$ 	PlayerModel120() { last = this; }
//$
//$ 	void devRotate(float y) { rotationY = y; }
//$
//$ 	private net.minecraft.client.model.PlayerModel<?> wide, slim;
//$ 	private float rotationX = -5f, rotationY = 30f;
//$ 	private int x, y, w, h;
//$ 	private boolean dragging;
//$
//$ 	/**
//$ 	 * Gölgesiz görünüm: ışıklar ve (Unshaded ile) her yüzün normali aynı yöne bakar; model her açıda düz ve parlak
//$ 	 * görünür. Yönlü ışıkta açıya göre yüzler kararıyordu (0, 90, 180, 270 derecede ölçüldü).
//$ 	 */
//$ 	private static void lights() {
//#if MC >= 1.17
//$ 		com.mojang.blaze3d.systems.RenderSystem.setShaderLights(LIGHT_0, LIGHT_1);
//#else
//$ 		// 1.16 sabit işlevli ışık: düz (önden) ışık; Unshaded normalleri öne çevirir.
//$ 		Lighting.setupForFlatItems();
//#endif
//$ 	}
//$
//$ 	private net.minecraft.client.model.PlayerModel<?> model(boolean slimArms) {
//#if MC >= 1.17
//$ 		var models = Minecraft.getInstance().getEntityModels();
//$ 		if (slimArms) {
//$ 			if (slim == null) slim = new net.minecraft.client.model.PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER_SLIM), true);
//$ 			return slim;
//$ 		}
//$ 		if (wide == null) wide = new net.minecraft.client.model.PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER), false);
//#else
//$ 		if (slimArms) {
//$ 			if (slim == null) slim = new net.minecraft.client.model.PlayerModel<>(0f, true);
//$ 			return slim;
//$ 		}
//$ 		if (wide == null) wide = new net.minecraft.client.model.PlayerModel<>(0f, false);
//#endif
//$ 		return wide;
//$ 	}
//$
//$ 	/**
//$ 	 * Skin bilgisi (textures) içeren profil. 1.20.2 öncesinde oturumun profili bunu taşımaz; hesap başına bir kez arka
//$ 	 * planda alınır, gelene kadar varsayılan skin görünür. Hazır başlatmada hesap değişince yeniden alınır.
//$ 	 */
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
//$ 	/**
//$ 	 * 1.20 öncesi Sodium (0.4) model parçalarını kendi yazıcısıyla çizer ve başka bir köşe tüketicisini kabul etmez
//$ 	 * (Unshaded ile oyun çöküyordu). O zaman model oyunun tüketicisine, envanterdeki ışıkla çizilir.
//$ 	 */
//$ 	private static final boolean PLAIN_BUFFER = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("sodium")
//$ 		.map(c -> c.getMetadata().getVersion().getFriendlyString().startsWith("0.4")).orElse(false);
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
//#if MC >= 1.19
//$ 		var skin = mc.getSkinManager().getInsecureSkinLocation(profile);
//#else
//$ 		var skin = info != null ? mc.getSkinManager().registerTexture(info, MinecraftProfileTexture.Type.SKIN) : DefaultPlayerSkin.getDefaultSkin(profile.getId());
//#endif
//$ 		boolean slimArms = info != null ? "slim".equals(info.getMetadata("model")) : "slim".equals(DefaultPlayerSkin.getSkinModelName(profile.getId()));
//$ 		var own = com.patron.pclient.gui.AccountSkin.current();
//$ 		if (own != null) {
//$ 			skin = ((Textures121.Tex) own.texture).id();
//$ 			slimArms = own.slim;
//$ 		}
//$ 		var model = model(slimArms);
//$ 		model.setAllVisible(true);
//$ 		model.young = false;
//$ 		var raw = Gfx121.raw(g);
//$ 		raw.flush();
//$ 		var pose = raw.pose();
//$ 		pose.pushPose();
//$ 		// PlayerSkinWidget (1.20.2) ile aynı yerleşim: ayak alanın altında, boy alanın yüksekliği kadar.
//$ 		pose.translate(x + w / 2.0, y + h, 100.0);
//$ 		float scale = h / 2.125f;
//$ 		pose.scale(scale, scale, scale);
//$ 		pose.translate(0, -0.0625, 0);
//$ 		pose.translate(0, -1.0625, 0);
//$ 		pose.mulPose(Axis.XP.rotationDegrees(rotationX));
//$ 		pose.translate(0, 1.0625, 0);
//$ 		pose.mulPose(Axis.YP.rotationDegrees(rotationY));
//$ 		// Işıklar modelle birlikte döner: hangi açıdan bakılırsa bakılsın model önden görüldüğü gibi aydınlanır
//$ 		// (sabit ışıkta döndürülen yüz gölgede kalıyordu).
//#if MC >= 1.17
//$ 		if (PLAIN_BUFFER) Lighting.setupForEntityInInventory();
//#else
//$ 		if (PLAIN_BUFFER) Lighting.setupFor3DItems();
//#endif
//$ 		else lights();
//$ 		pose.pushPose();
//$ 		pose.scale(1f, 1f, -1f);
//$ 		pose.translate(0, -1.5, 0);
//$ 		var target = raw.bufferSource().getBuffer(model.renderType(skin));
//$ 		var buffer = PLAIN_BUFFER ? target : new Unshaded(target);
//$ 		model.renderToBuffer(pose, buffer, 15728880, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
//$ 		pose.popPose();
//$ 		raw.flush();
//$ 		// Model ekranın önünde (z=100) çizilir; derinlik temizlenmezse sonra çizilen ipucu yazısı modelin arkasında kalır.
//$ 		com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
//$ 		Lighting.setupFor3DItems();
//$ 		pose.popPose();
//$ 	}
//$
//$ 	/**
//$ 	 * Gölgesiz çizim: her yüzün normali ışığa çevrilir, böylece model hangi açıdan bakılırsa bakılsın her yüzü
//$ 	 * tam parlaklıkta görünür (ışık yönüne göre değişen gölge yok).
//$ 	 */
//$ 	private static final class Unshaded implements com.mojang.blaze3d.vertex.VertexConsumer {
//$ 		private final com.mojang.blaze3d.vertex.VertexConsumer out;
//$
//$ 		Unshaded(com.mojang.blaze3d.vertex.VertexConsumer out) { this.out = out; }
//$
//$ 		@Override public com.mojang.blaze3d.vertex.VertexConsumer vertex(double x, double y, double z) { out.vertex(x, y, z); return this; }
//$ 		@Override public com.mojang.blaze3d.vertex.VertexConsumer color(int r, int g, int b, int a) { out.color(r, g, b, a); return this; }
//$ 		@Override public com.mojang.blaze3d.vertex.VertexConsumer uv(float u, float v) { out.uv(u, v); return this; }
//$ 		@Override public com.mojang.blaze3d.vertex.VertexConsumer overlayCoords(int u, int v) { out.overlayCoords(u, v); return this; }
//$ 		@Override public com.mojang.blaze3d.vertex.VertexConsumer uv2(int u, int v) { out.uv2(u, v); return this; }
//$ 		@Override public com.mojang.blaze3d.vertex.VertexConsumer normal(float x, float y, float z) { out.normal(LIGHT_0.x(), LIGHT_0.y(), LIGHT_0.z()); return this; }
//$ 		@Override public void endVertex() { out.endVertex(); }
//#if MC >= 1.17
//$ 		@Override public void defaultColor(int r, int g, int b, int a) { out.defaultColor(r, g, b, a); }
//$ 		@Override public void unsetDefaultColor() { out.unsetDefaultColor(); }
//#endif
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
