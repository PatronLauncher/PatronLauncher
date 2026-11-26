package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Modrinth açıklamaları aynı bloklara ayrılmaya devam eder. */
class MarkdownTextTest {
	private static List<String> render(String md) {
		List<String> out = new ArrayList<>();
		for (MarkdownText.Block b : MarkdownText.parse(md)) out.add(b.kind() + ":" + b.text());
		return out;
	}

	@Test
	void headingParagraphBulletsRuleAndTable() {
		String md = "# Title\n\nSome **bold** text with [a link](http://x).\n\n- item one\n- item two\n\n---\n| a | b |\n|---|---|\n| 1 | 2 |";
		List<String> expected = new ArrayList<>();
		expected.add("HEADING:Title");
		expected.add("PARAGRAPH:Some bold text with a link.");
		expected.add("BULLET:item one");
		expected.add("BULLET:item two");
		expected.add("RULE:");
		expected.add("PARAGRAPH:a  ·  b");
		expected.add("PARAGRAPH:1  ·  2");
		assertEquals(expected, render(md));
	}

	@Test
	void htmlTagsImagesAndEmojiAreDropped() {
		List<String> expected = new ArrayList<>();
		expected.add("HEADING:Big");
		expected.add("PARAGRAPH:Hello world");
		assertEquals(expected, render("<h2>Big</h2><p>Hello <b>world</b> ![img](x.png) 😀</p><script>x()</script>"));
	}

	@Test
	void unicodeWhitespaceIsStrippedLikeBefore() {
		List<String> expected = new ArrayList<>();
		expected.add("PARAGRAPH:text");
		assertEquals(expected, render(" text "));
	}
}
