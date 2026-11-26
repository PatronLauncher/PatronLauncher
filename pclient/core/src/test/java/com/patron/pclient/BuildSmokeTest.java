package com.patron.pclient;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.DataInputStream;
import java.io.InputStream;
import org.junit.jupiter.api.Test;

/** Çekirdek Java 8 sınıf dosyası üretmeli (1.8.9 ve 1.12.2 Java 8 ile çalışır). */
class BuildSmokeTest {
	@Test
	void coreCompilesForJava8() throws Exception {
		try (InputStream in = CoreVersion.class.getResourceAsStream("CoreVersion.class")) {
			DataInputStream data = new DataInputStream(in);
			data.readInt(); // 0xCAFEBABE
			data.readUnsignedShort(); // minor
			assertEquals(52, data.readUnsignedShort(), "class-file major version");
		}
	}
}
