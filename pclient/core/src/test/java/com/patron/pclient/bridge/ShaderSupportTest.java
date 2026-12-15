package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Shader'ı Iris çalıştırır; Iris 1.16.5 öncesine çıkmadı, o sürümlerde oyuncu boşuna shader indirmesin. */
class ShaderSupportTest {
	@Test
	void shadersNeedAVersionThatIrisSupports() {
		for (String mc : new String[] {"1.8.9", "1.12.2", "1.14.4"}) assertFalse(Modrinth.shadersSupported(mc), mc);
		for (String mc : new String[] {"1.16.5", "1.20.1", "1.21.11", "26.1.2", "26.3"}) assertTrue(Modrinth.shadersSupported(mc), mc);
	}
}
