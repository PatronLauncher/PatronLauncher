package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ModrinthLoaderTest {
	@Test
	void oldVersionsSearchLegacyFabricMods() {
		assertEquals("[\"legacy-fabric\",\"fabric\"]", Modrinth.loaders(Modrinth.Kind.MOD, "1.8.9"));
		assertEquals("[\"legacy-fabric\",\"fabric\"]", Modrinth.loaders(Modrinth.Kind.MOD, "1.12.2"));
		assertEquals("[\"fabric\"]", Modrinth.loaders(Modrinth.Kind.MOD, "1.14.4"));
		assertEquals("[\"fabric\"]", Modrinth.loaders(Modrinth.Kind.MOD, "26.3"));
		assertEquals("[\"minecraft\"]", Modrinth.loaders(Modrinth.Kind.RESOURCE, "1.8.9"));
	}

	@Test
	void oldVersionsUseTheLegacyFabricCategory() {
		assertEquals("legacy-fabric", Modrinth.modCategory("1.8.9"));
		assertEquals("fabric", Modrinth.modCategory("1.21.11"));
	}
}
