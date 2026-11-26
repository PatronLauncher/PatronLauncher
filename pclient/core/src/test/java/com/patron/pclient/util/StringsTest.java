package com.patron.pclient.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Java 11 String.strip/stripTrailing/isBlank ile aynı kurallar (Character.isWhitespace), Java 8'de. */
class StringsTest {
	@Test
	void stripRemovesUnicodeWhitespaceLikeJava11() {
		assertEquals("x", Strings.strip("  x  "));
		assertEquals("", Strings.strip(" \t\n"));
		assertEquals("a b", Strings.strip("  a b  "));
	}

	@Test
	void stripTrailingKeepsLeadingSpace() {
		assertEquals("  a", Strings.stripTrailing("  a  "));
	}

	@Test
	void isBlank() {
		assertTrue(Strings.isBlank("  \t"));
		assertFalse(Strings.isBlank(" a "));
	}
}
