package com.patron.pclient.gui;

import java.util.function.Consumer;
import java.util.function.IntPredicate;

/**
 * PClient metin kutusunun verisi. Çizim ve odak {@link PcScreen#textField} tarafından yapılır;
 * Minecraft 26.3'te karakter olayları yalnızca metin girişi başlatıldığında gelir, bu yüzden odak
 * PcScreen üzerinden yönetilir.
 */
public final class PcTextField {
	public final int maxLength;
	public final String placeholder;
	private String value = "";
	/** Ctrl+A ile tüm metin seçili: yazmak yerine koyar, silmek temizler. */
	private boolean all;
	/** İzin verilen karakterler (varsayılan: tümü). */
	IntPredicate allowed = c -> true;
	/** Değer her değiştiğinde çağrılır. */
	Consumer<String> onChange = v -> {};
	/** ESC önce metni temizler (arama kutuları için). */
	boolean clearOnEscape;
	/** Emojiler renkli resim olarak çizilir ve tek parça silinir (mesaj kutusu). */
	boolean emoji;
	/** Enter'a basılınca çağrılır. */
	Runnable onSubmit;

	public PcTextField(int maxLength, String placeholder) {
		this.maxLength = maxLength;
		this.placeholder = placeholder;
	}

	public String value() { return value; }

	public PcTextField set(String v) {
		v = v == null ? "" : v;
		if (v.length() > maxLength) v = v.substring(0, maxLength);
		all = false;
		if (!v.equals(value)) {
			value = v;
			onChange.accept(v);
		}
		return this;
	}

	public PcTextField onChange(Consumer<String> c) {
		onChange = c;
		return this;
	}

	public PcTextField onSubmit(Runnable r) {
		onSubmit = r;
		return this;
	}

	public PcTextField clearOnEscape() {
		clearOnEscape = true;
		return this;
	}

	public PcTextField emoji() {
		emoji = true;
		return this;
	}

	public PcTextField allow(IntPredicate p) {
		allowed = p;
		return this;
	}

	public boolean allSelected() { return all; }

	void selectAll() { all = !value.isEmpty(); }

	void deselect() { all = false; }

	void type(String s) {
		StringBuilder b = new StringBuilder(all ? "" : value);
		s.codePoints().filter(c -> c >= 32 && c != 127 && allowed.test(c)).forEach(b::appendCodePoint);
		set(b.toString());
	}

	void backspace(boolean word) {
		if (value.isEmpty()) return;
		if (all) {
			set("");
			return;
		}
		if (!word) {
			set(emoji ? ChatEmoji.dropLast(value) : value.substring(0, value.offsetByCodePoints(value.length(), -1)));
			return;
		}
		String v = com.patron.pclient.util.Strings.stripTrailing(value);
		int i = v.lastIndexOf(' ');
		set(i < 0 ? "" : v.substring(0, i + 1));
	}

	/**
	 * Basılı tutulan Backspace: ilk basışta bir kez siler, kısa beklemeden sonra düzenli aralıklarla siler. Bazı
	 * sürümler tekrar olayı göndermediği için tekrarı PClient kendisi yapar; gelen sistem tekrarları yok sayılır.
	 */
	static final class Repeat {
		static final long DELAY_MS = 450, STEP_MS = 35;
		private long next = -1;
		private boolean word;

		void press(PcTextField f, boolean word, long now) {
			if (next >= 0) return;
			f.backspace(word);
			this.word = word;
			next = now + DELAY_MS;
		}

		void tick(PcTextField f, boolean down, long now) {
			if (next < 0) return;
			if (!down || f == null) {
				next = -1;
				return;
			}
			while (now >= next) {
				f.backspace(word);
				next += STEP_MS;
			}
		}

		void stop() { next = -1; }
	}
}
