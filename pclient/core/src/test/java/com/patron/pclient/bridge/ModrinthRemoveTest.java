package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.Platform;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Oyun içinden indirilen paketlerin kaldırılması. */
class ModrinthRemoveTest {
	private Path pack, registry;

	@BeforeEach
	void setUp() throws Exception {
		FakeGame.install();
		pack = Platform.game().gameDir().resolve("resourcepacks").resolve("sil.zip");
		registry = Platform.configDir().resolve("pclient").resolve("modrinth.json");
		Files.createDirectories(pack.getParent());
		Files.createDirectories(registry.getParent());
		Files.write(pack, new byte[] {1});
		write("{\"abc\":{\"file\":\"sil.zip\",\"kind\":\"RESOURCE\",\"title\":\"Sil\"}}");
	}

	@AfterEach
	void tearDown() throws Exception {
		if (Files.exists(pack)) Files.walk(pack).sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
		Files.deleteIfExists(registry);
		Modrinth.reload();
	}

	private void write(String json) throws Exception {
		Files.write(registry, json.getBytes(StandardCharsets.UTF_8));
		Modrinth.reload();
	}

	private static Modrinth.Hit hit() { return Modrinth.installedHits().stream().filter(h -> h.id().equals("abc")).findFirst().get(); }

	@Test
	void removingDeletesTheFileAndTheRecord() throws Exception {
		Modrinth.remove(hit()).get();
		assertFalse(Files.exists(pack));
		Modrinth.reload();
		assertNull(Modrinth.installedFile("abc"));
	}

	@Test
	void aLockedFileLeavesTheListAndIsDeletedLater() throws Exception {
		// İçi dolu klasör silinemez: kilitli dosyanın yerine geçer.
		Files.delete(pack);
		Files.createDirectories(pack);
		Files.write(pack.resolve("x"), new byte[] {1});
		write("{\"deleted:RESOURCE:sil.zip\":{\"file\":\"sil.zip\",\"kind\":\"RESOURCE\"}}");
		assertFalse(Modrinth.sweep());
		assertTrue(Modrinth.installedHits().isEmpty());
		assertTrue(Modrinth.localHits().stream().noneMatch(h -> h.title().startsWith("sil")));
		Files.delete(pack.resolve("x"));
		Modrinth.reload();
		assertTrue(Modrinth.sweep());
		assertFalse(Files.exists(pack));
		assertEquals("{}", new String(Files.readAllBytes(registry), StandardCharsets.UTF_8).trim());
	}

	@Test
	void packsAddedByHandAreNotRemovable() throws Exception {
		write("{}");
		Modrinth.Hit local = Modrinth.localHits().stream().filter(h -> h.title().equals("sil")).findFirst().orElse(null);
		assertNotNull(local);
		assertFalse(Modrinth.removable(local.id()));
		Modrinth.remove(local).get();
		assertTrue(Files.exists(pack));
	}
}
