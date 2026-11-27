package com.patron.pclient.platform;

/**
 * Bir karelik çizim yüzeyi (arayüz ölçekli koordinatlar). Her Minecraft sürüm katmanı bunu kendi çizim API'siyle
 * karşılar; PClient ekranları ve HUD modülleri yalnızca bunu kullanır.
 */
public interface Gfx {
	int width();

	int height();

	void fill(int x1, int y1, int x2, int y2, int argb);

	void gradient(int x1, int y1, int x2, int y2, int argbTop, int argbBottom);

	void outline(int x, int y, int w, int h, int argb);

	/** Metin; § renk kodları geçerlidir. */
	void text(String s, int x, int y, int argb, boolean shadow);

	void push();

	void pop();

	void translate(float x, float y);

	void scale(float x, float y);

	void rotate(float radians);

	void scissor(int x1, int y1, int x2, int y2);

	void endScissor();

	void blit(Texture t, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH);

	/** Eşya simgesi; stack nesnesi sürüm katmanına aittir. */
	void item(Object itemStack, int x, int y);

	/** Sonraki çizimleri üst katmana alır (26.x: nextStratum; diğer sürümlerde etkisiz). */
	void nextLayer();

	Fonts fonts();

	/** Fonts.splitStyled satırını (ya da String) kendi biçimiyle çizer; renk biçimde yoksa argb kullanılır. */
	void styledText(Object line, int x, int y, int argb, boolean shadow);

	/** İksir etkisi simgesi (oyunun sprite'ı). */
	void effectIcon(String effectId, int x, int y, int size);
}
