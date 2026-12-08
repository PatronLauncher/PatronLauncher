package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Metin kutusu: Türkçe karakterler, yapıştırma (Ctrl+V metni type() ile girer) ve en çok uzunluk. */
class PcTextFieldTest {
	@Test
	void typesTurkishCharacters() {
		PcTextField f = new PcTextField(32, "");
		f.type("ş");
		f.type("İ");
		f.type("ğ");
		assertEquals("şİğ", f.value());
	}

	@Test
	void pastedNewlinesAreDropped() {
		PcTextField f = new PcTextField(32, "");
		f.type("a\nb");
		assertEquals("ab", f.value());
	}

	@Test
	void maxLengthHolds() {
		PcTextField f = new PcTextField(16, "");
		f.type("abcdefghijklmnopqrstuvwxyz");
		assertEquals("abcdefghijklmnop", f.value());
	}

	@Test
	void wordBackspaceRemovesTheLastWord() {
		PcTextField f = new PcTextField(32, "");
		f.type("hello world ");
		f.backspace(true);
		assertEquals("hello ", f.value());
	}

	@Test
	void selectAllIsReplacedByTypingAndClearedByBackspace() {
		PcTextField f = new PcTextField(32, "");
		f.type("hello");
		f.selectAll();
		assertEquals(true, f.allSelected());
		f.type("x");
		assertEquals("x", f.value());
		assertEquals(false, f.allSelected());
		f.type("yz");
		f.selectAll();
		f.backspace(false);
		assertEquals("", f.value());
	}

	@Test
	void selectAllOnEmptyTextSelectsNothing() {
		PcTextField f = new PcTextField(32, "");
		f.selectAll();
		assertEquals(false, f.allSelected());
	}

	@Test
	void heldBackspaceRepeatsAfterADelay() {
		PcTextField f = new PcTextField(64, "");
		f.type("abcdefghij");
		PcTextField.Repeat r = new PcTextField.Repeat();
		r.press(f, false, 0);
		assertEquals("abcdefghi", f.value());
		// Bekleme süresi dolmadan ek silme yok; ardından her adımda bir harf.
		r.tick(f, true, 400);
		assertEquals("abcdefghi", f.value());
		r.tick(f, true, PcTextField.Repeat.DELAY_MS + 3 * PcTextField.Repeat.STEP_MS);
		assertEquals("abcde", f.value());
		// Bırakınca durur; sistemin tekrar olayları çift silmez.
		r.press(f, false, PcTextField.Repeat.DELAY_MS + 3 * PcTextField.Repeat.STEP_MS + 1);
		assertEquals("abcde", f.value());
		r.tick(f, false, 10_000);
		r.tick(f, true, 20_000);
		assertEquals("abcde", f.value());
	}
}
