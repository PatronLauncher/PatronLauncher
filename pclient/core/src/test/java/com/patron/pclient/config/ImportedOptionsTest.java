package com.patron.pclient.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Launcher'ın içe aktardığı ayarlar bir sonraki açılışta options.txt'ye birleşir. */
class ImportedOptionsTest {
	@TempDir Path dir;

	private void write(String name, String text) throws Exception {
		Files.write(dir.resolve(name), text.getBytes(StandardCharsets.UTF_8));
	}

	private String read(String name) throws Exception {
		return new String(Files.readAllBytes(dir.resolve(name)), StandardCharsets.UTF_8);
	}

	@Test
	void mergesIntoExistingOptions() throws Exception {
		write("options.txt", "version:4189\nfov:0.0\nrenderDistance:12\nkey_key.jump:key.keyboard.space\n");
		write(ImportedOptions.FILE, "version:3955\nfov:0.5\nkey_key.jump:key.keyboard.j\nsoundCategory_master:0.3\n");
		assertTrue(ImportedOptions.merge(dir));
		assertEquals(
				"version:4189\nfov:0.5\nrenderDistance:12\nkey_key.jump:key.keyboard.j\nsoundCategory_master:0.3\n",
				read("options.txt"));
	}

	@Test
	void createsOptionsWithVersionWhenMissing() throws Exception {
		write(ImportedOptions.FILE, "version:3955\nfov:0.5\n");
		assertTrue(ImportedOptions.merge(dir));
		assertEquals("version:3955\nfov:0.5\n", read("options.txt"));
	}

	@Test
	void noImportFileDoesNothing() throws Exception {
		write("options.txt", "fov:0.0\n");
		assertFalse(ImportedOptions.merge(dir));
		assertEquals("fov:0.0\n", read("options.txt"));
	}

	@Test
	void importFileIsDeletedAfterMerge() throws Exception {
		write(ImportedOptions.FILE, "fov:0.5\n");
		ImportedOptions.merge(dir);
		assertFalse(Files.exists(dir.resolve(ImportedOptions.FILE)));
	}
}
