package com.patron.pclient.module;

import com.patron.pclient.platform.Gfx;

/** Ayarlar sayfasının başlığında küçük önizleme çizen modül (ör. nişangah). Önizleme alanı 40×28'dir. */
public interface Preview {
	void drawPreview(Gfx g, int cx, int cy);
}
