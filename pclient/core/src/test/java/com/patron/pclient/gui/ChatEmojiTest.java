package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/** Sohbet emojileri: Twemoji dosya adlarıyla eşleşme ve emojili metnin satırlara bölünmesi. */
class ChatEmojiTest {
	private static final Map<String, Integer> KEYS = ChatEmoji.keys(Arrays.asList(
		"1f600", "2764", "1f468-200d-1f469-200d-1f467", "1f468", "23-20e3", "a9", "1f1f9-1f1f7", "1f44d"));
	/** Her karakter 6 px, emoji 10 px (9 + 1 aralık). */
	private static final ToIntFunction<String> W = s -> s.length() * 6;
	private static final String GRIN = new String(Character.toChars(0x1F600));

	private static String cps(int... cps) {
		StringBuilder b = new StringBuilder();
		for (int cp : cps) b.appendCodePoint(cp);
		return b.toString();
	}

	private static String runs(String text) {
		StringBuilder b = new StringBuilder();
		for (ChatEmoji.Run r : ChatEmoji.parse(text, KEYS)) b.append(r.emoji >= 0 ? "[" + r.emoji + "]" : r.text).append('|');
		return b.toString();
	}

	@Test
	void emojiSequencesMatchTheLongestTwemojiName() {
		assertEquals("hi |[0]|", runs("hi " + GRIN));
		// Aile (ZWJ dizisi) tek emoji; yalnız "adam" ayrı.
		assertEquals("[2]|[3]|", runs(cps(0x1F468, 0x200D, 0x1F469, 0x200D, 0x1F467, 0x1F468)));
		// Bayrak: iki bölgesel gösterge.
		assertEquals("[6]|", runs(cps(0x1F1F9, 0x1F1F7)));
	}

	@Test
	void variationSelectorsAndSkinTonesAreConsumed() {
		assertEquals("[1]|!|", runs(cps(0x2764, 0xFE0F, '!')));
		assertEquals("[1]|", runs(cps(0x2764)));
		// Ten rengi ayrı dosya değil: temel emoji çizilir.
		assertEquals("[7]|ok|", runs(cps(0x1F44D, 0x1F3FD, 'o', 'k')));
	}

	@Test
	void textStyleSymbolsStayTextUnlessAskedForEmoji() {
		// © ve # yazı tipinde var: yalnızca emoji seçicisiyle (FE0F) ya da tuş başlığıyla emoji olur.
		assertEquals(cps(0xA9, ' ', '#', '1') + "|", runs(cps(0xA9, ' ', '#', '1')));
		assertEquals("[5]|", runs(cps(0xA9, 0xFE0F)));
		assertEquals("[4]|", runs(cps('#', 0xFE0F, 0x20E3)));
	}

	/** Mesaj kutusu: uzun metnin sonu görünür, silme tuşu çok parçalı emojiyi tek seferde siler. */
	@Test
	void typingFieldKeepsEmojiWhole() {
		String family = cps(0x1F468, 0x200D, 0x1F469, 0x200D, 0x1F467);
		assertEquals("bc" + family, ChatEmoji.tail("aabc" + family, 23, KEYS, W));
		assertEquals("ab", ChatEmoji.dropLast("ab" + family, KEYS));
		assertEquals("a", ChatEmoji.dropLast("a" + cps(0x2764, 0xFE0F), KEYS));
		assertEquals("a", ChatEmoji.dropLast("ab", KEYS));
		assertEquals("", ChatEmoji.dropLast("", KEYS));
	}

	@Test
	void widthAndWrapCountEmojiAsOneGlyph() {
		assertEquals(3 * 6 + 10, ChatEmoji.width("abc" + GRIN, KEYS, W));
		List<String> lines = ChatEmoji.wrap("aa " + GRIN + GRIN + " bbbb", 40, KEYS, W);
		assertEquals(Arrays.asList("aa " + GRIN + GRIN, "bbbb"), lines);
		// Sığmayan uzun kelime harf harf bölünür.
		assertEquals(Arrays.asList("aaaaaa", "aaaa"), ChatEmoji.wrap("aaaaaaaaaa", 36, KEYS, W));
		assertEquals(Arrays.asList(""), ChatEmoji.wrap("", 36, KEYS, W));
	}

	@Test
	void ellipsizeNeverCutsAnEmojiInHalf() {
		// "…" de 6 px sayılır: "ab" + emoji + "…" = 12 + 10 + 6 = 28.
		assertEquals("ab" + GRIN + "…", ChatEmoji.ellipsize("ab" + GRIN + "cdef", 30, KEYS, W));
		assertEquals("ab…", ChatEmoji.ellipsize("ab" + GRIN + "cdef", 27, KEYS, W));
		assertEquals("ab" + GRIN, ChatEmoji.ellipsize("ab" + GRIN, 30, KEYS, W));
	}
}
