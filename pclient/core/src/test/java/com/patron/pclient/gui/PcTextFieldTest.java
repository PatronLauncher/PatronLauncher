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
}
