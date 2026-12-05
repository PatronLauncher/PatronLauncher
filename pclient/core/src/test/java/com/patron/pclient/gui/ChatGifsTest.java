package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Sohbet GIF'leri: kare seçimi döngülüdür, büyük GIF'ler sınıra küçültülür. */
class ChatGifsTest {
	@Test
	void frameFollowsTheDelaysAndLoops() {
		int[] ends = { 100, 300, 400 };
		assertEquals(0, ChatGifs.frameAt(ends, 0));
		assertEquals(0, ChatGifs.frameAt(ends, 99));
		assertEquals(1, ChatGifs.frameAt(ends, 100));
		assertEquals(2, ChatGifs.frameAt(ends, 350));
		assertEquals(0, ChatGifs.frameAt(ends, 400));
		assertEquals(1, ChatGifs.frameAt(ends, 1_000_000_150L));
		assertEquals(0, ChatGifs.frameAt(new int[] { 100 }, 50));
	}

	@Test
	void bigGifsAreScaledDownKeepingTheShape() throws Exception {
		BufferedImage img = new BufferedImage(480, 240, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		assertTrue(ImageIO.write(img, "gif", out));
		ChatGifs.Strip s = ChatGifs.decode(out.toByteArray());
		assertEquals(160, s.w);
		assertEquals(80, s.h);
		assertEquals(1, s.ends.length);
		assertEquals(80, s.image.getHeight());
		assertTrue(s.ends[0] > 0);
	}

	@Test
	void hugeGifsAreRefusedBeforeDecoding() throws Exception {
		BufferedImage img = new BufferedImage(1500, 10, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		assertTrue(ImageIO.write(img, "gif", out));
		assertThrows(java.io.IOException.class, () -> ChatGifs.decode(out.toByteArray()));
	}
}
