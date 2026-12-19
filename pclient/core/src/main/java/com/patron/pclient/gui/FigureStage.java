package com.patron.pclient.gui;

import com.patron.pclient.cosmetics.Dress;
import com.patron.pclient.cosmetics.Mannequin;
import com.patron.pclient.cosmetics.Pixels;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Gardırobun 3B vitrini: sürükleyerek döner, imlece bakar, duruş değiştirir; yeni takılan kozmetikte döner ve parlar.
 * Önizlemede oyuncu yerine yalnızca kozmetiği de gösterir ve yakınlaşır.
 */
final class FigureStage {
	/** Ekran birimi başına piksel (PClient ekranları hep ölçek 2'de çizilir). */
	static final int DENSITY = 2;
	private static final float FRONT = 24, BACK = 204, PITCH = -7, ITEM_PITCH = 12, MAX_ZOOM = 3;
	/** Bir karede en çok bu kadar piksel çizilir: büyük vitrin de akıcı kalsın. */
	private static final int MAX_PIXELS = 900_000;
	private static Pixels fallback;

	private final LiveImage image;
	private final Mannequin figure = new Mannequin();
	private Mannequin.Pose pose = Mannequin.Pose.IDLE, from = Mannequin.Pose.IDLE;
	private float blend = 1, yaw = FRONT, target = FRONT, pitch = PITCH, flash, hop, headYaw, headPitch, zoom = 1, zoomTarget = 1, still;
	/** Aura varken 1'e yaklaşır: kadraj genişler, yere yukarıdan bakılır. */
	private float around;
	/** Pet varken 1'e yaklaşır: kadraj genişler, oyuncu kenara çekilir. */
	private float beside;
	private String flashId;
	private boolean dragging;
	private double clock;
	/** Oynayan emote ve saniyesi; null: duruş. */
	private Dress dance;
	private double danceTime;
	/** Emote varken 1'e yaklaşır: zıplayan oyuncu kadrajda kalsın. */
	private float roomy;

	FigureStage(String key) { image = new LiveImage(key); }

	/** Oyuncunun kendi skini; henüz gelmediyse PatronLauncher'ın varsayılan skini. */
	static Pixels skin() {
		AccountSkin.Skin own = AccountSkin.current();
		if (own != null) return own.pixels;
		if (fallback == null) {
			try (InputStream in = FigureStage.class.getResourceAsStream("/assets/pclient/textures/gui/default_skin.png")) {
				fallback = new Pixels(ImageIO.read(in));
			} catch (java.io.IOException e) {
				throw new IllegalStateException(e);
			}
		}
		return fallback;
	}

	static boolean slim() {
		AccountSkin.Skin own = AccountSkin.current();
		return own != null && own.slim;
	}

	Mannequin.Pose pose() { return pose; }

	void pose(Mannequin.Pose next) {
		if (next == pose) return;
		from = pose;
		pose = next;
		blend = 0;
	}

	boolean showsBack() { return Math.abs(Math.IEEEremainder(target - BACK, 360)) < 90; }

	/** Oyuncuyu en kısa yoldan önüne ya da arkasına çevirir. */
	void face(boolean back) { target = yaw + (float) Math.IEEEremainder((back ? BACK : FRONT) - yaw, 360); }

	/** Yeni takılan kozmetik: oyuncu bir tur döner, kozmetik bir an parlar. */
	void celebrate(String id, boolean back) {
		face(back);
		target += 360;
		flashId = id;
		flash = 1;
		hop = 1;
	}

	/** Bakışı başa alır. Tek başına duran kozmetiğe biraz yukarıdan bakılır. */
	void reset(boolean alone) {
		zoomTarget = 1;
		pitch = alone ? ITEM_PITCH : PITCH;
	}

	void zoom(double steps) { zoomTarget = (float) Math.max(1, Math.min(MAX_ZOOM, zoomTarget * Math.pow(1.2, steps))); }

	/** Vitrindeki oyuncunun oynayacağı emote; null: duruşuna döner. */
	void dance(Dress next) {
		if (next == dance) return;
		dance = next;
		danceTime = 0;
	}

	/** alone verilirse oyuncu yerine yalnızca o kozmetik çizilir; focus: yakınlaşınca ortaya gelecek yuva (null: gövde). */
	void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float dt, List<Dress> worn, final Dress alone, String focus) {
		if (w < 20 || h < 20) return;
		clock += dt;
		blend = Math.min(1, blend + dt / 0.28f);
		flash = Math.max(0, flash - dt / 0.7f);
		hop = Math.max(0, hop - dt / 0.5f);
		zoom += (zoomTarget - zoom) * Math.min(1, dt * 10);
		boolean aura = false, pet = false;
		for (Dress d : worn) {
			aura |= d.aura();
			pet |= d.pet();
		}
		around += ((aura ? 1 : 0) - around) * (Platform.devShots() ? 1 : Math.min(1, dt * 6));
		beside += ((pet ? 1 : 0) - beside) * (Platform.devShots() ? 1 : Math.min(1, dt * 6));
		danceTime += dt;
		roomy += ((dance != null ? 1 : 0) - roomy) * (Platform.devShots() ? 1 : Math.min(1, dt * 6));
		// Tek başına duran kozmetik, dokunulmadıkça ağır ağır döner.
		still = dragging ? 0 : still + dt;
		if (alone != null && still > 1.5f && !Platform.devShots()) target += dt * 26;
		yaw += (target - yaw) * Math.min(1, dt * 7);
		// Baş imlece döner; oyuncu arkadan görünüyorsa önüne bakar.
		boolean look = !Platform.devShots() && Math.cos(Math.toRadians(yaw)) > 0.2;
		float wantYaw = look ? clamp((x + w / 2f - mouseX) / 5f, 38) - (float) Math.IEEEremainder(yaw, 360) * 0.4f : 0;
		float wantPitch = look ? clamp((mouseY - y - h * 0.28f) / 7f, 22) : 0;
		headYaw += (wantYaw - headYaw) * Math.min(1, dt * 8);
		headPitch += (wantPitch - headPitch) * Math.min(1, dt * 8);
		if (image.idle()) {
			figure.yaw = yaw;
			figure.pitch = alone == null ? Math.min(45, pitch + 19 * around) : pitch;
			figure.headYaw = headYaw;
			figure.headPitch = headPitch;
			figure.flash = flash;
			figure.flashId = flashId;
			figure.dance = alone == null ? dance : null;
			figure.danceTime = Platform.devShots() && dance != null ? dance.still() : danceTime;
			final List<Dress> list = new ArrayList<>(worn);
			final Pixels skin = skin();
			final boolean slim = slim();
			final Mannequin.Pose a = from, b = pose;
			final float f = blend * blend * (3 - 2 * blend), lift = (float) Math.sin(hop * Math.PI) * h * 0.05f;
			final double time = Platform.devShots() ? 0.4 : clock;
			final float density = (float) Math.min(DENSITY, Math.sqrt(MAX_PIXELS / (double) (w * h))), near = zoom;
			final int pw = Math.round(w * density), ph = Math.round(h * density);
			final float scale = Math.min(ph / 2.75f, pw / 2.3f) * (1 - 0.1f * around - 0.2f * roomy - 0.14f * beside) * near;
			// Oyuncu döndükçe pet öbür yanına geçer: ikisinin ortası ekranın ortasında kalır.
			final float side = beside * 0.4f * scale * (float) Math.cos(Math.toRadians(yaw));
			// Yakınlaştıkça kozmetiğin durduğu yer (baş ya da sırt) ortaya gelir; birim blok.
			final float shift = (focus == null || focus.equals("aura") || focus.equals("pet") || focus.equals("emote") ? 0 : focus.equals("hat") || focus.equals("face") ? 0.75f : 0.2f) * scale * (1 - 1 / near);
			image.paint(pw, ph, out -> {
				if (alone != null) figure.alone(out, pw, ph, ph * 0.47f - lift * density, alone, a, b, f, time, near);
				else figure.draw(out, pw, ph, scale, pw / 2f + side, ph * (0.54f - 0.04f * around + 0.06f * roomy) + shift - lift * density, skin, slim, list, a, b, f, time);
			});
		}
		Texture t = image.texture();
		if (t != null) g.blit(t, x, y, 0, 0, w, h, t.width(), t.height(), t.width(), t.height());
	}

	private static float clamp(float v, float max) { return Math.max(-max, Math.min(max, v)); }

	void press() { dragging = true; }

	boolean dragged(double dx, double dy) {
		if (!dragging) return false;
		target = yaw = yaw - (float) dx * 1.6f;
		pitch = Math.max(-60, Math.min(45, pitch - (float) dy * 0.8f));
		return true;
	}

	boolean released() {
		boolean was = dragging;
		dragging = false;
		return was;
	}
}
