package com.patron.pclient.module;

import com.patron.pclient.platform.Gfx;

/** Konumu sabit olmayan, tüm ekrana çizen modüller (nişangah, yol noktası işaretleri). */
public interface Overlay {
	void renderOverlay(Gfx g);
}
