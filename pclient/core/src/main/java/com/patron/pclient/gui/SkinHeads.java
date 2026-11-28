package com.patron.pclient.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.patron.pclient.bridge.Accounts;
import com.patron.pclient.bridge.Bridge;
import com.patron.pclient.platform.Gfx;
import java.io.IOException;
import java.util.Base64;

/**
 * Hesapların skin kafası (yüz + şapka katmanı). Skin launcher'dan (önbellekli) köprüyle bir kez istenir;
 * yüklenene kadar ya da skin yoksa kişi simgesi çizilir.
 */
public final class SkinHeads {
	private SkinHeads() {}

	private static byte[] fetch(String id) throws IOException {
		JsonObject body = new JsonObject();
		body.addProperty("id", id);
		JsonElement png = Bridge.post("/v1/skin", body, 15_000).join().getAsJsonObject().get("png");
		if (png == null || png.isJsonNull()) throw new IOException("skin yok");
		return Base64.getDecoder().decode(png.getAsString());
	}

	/** size×size kafa çizer (x, y sol üst köşe). */
	public static void draw(Gfx g, Accounts.Entry account, int x, int y, int size) {
		final String id = account.id();
		PcTextures.Image skin = PcTextures.get("skin:" + id, () -> fetch(id));
		if (skin == null) {
			PixelIcons.drawCentered(g, "user", x + size / 2, y + size / 2, 1, Theme.FAINT);
			return;
		}
		int w = skin.width(), h = skin.height();
		g.blit(skin.texture(), x, y, 8, 8, size, size, 8, 8, w, h);
		g.blit(skin.texture(), x, y, 40, 8, size, size, 8, 8, w, h);
	}
}
