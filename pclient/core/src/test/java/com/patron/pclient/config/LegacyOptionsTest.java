package com.patron.pclient.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 1.8.9/1.12.2 kendi ayar dosyasını kullanır; ortak ayarlar (tuşlar, FOV, ses, dil…) options.txt ile eşitlenir. */
class LegacyOptionsTest {
	@TempDir Path dir;

	private void write(String name, String text) throws Exception {
		Files.write(dir.resolve(name), text.getBytes(StandardCharsets.UTF_8));
	}

	private String read(String name) throws Exception {
		return new String(Files.readAllBytes(dir.resolve(name)), StandardCharsets.UTF_8);
	}

	@Test
	void translatesKeysBothWays() {
		assertEquals("57", LegacyOptions.toLegacy("key_key.jump", "key.keyboard.space", false));
		assertEquals("30", LegacyOptions.toLegacy("key_key.left", "key.keyboard.a", false));
		assertEquals("-100", LegacyOptions.toLegacy("key_key.attack", "key.mouse.left", false));
		assertEquals("-97", LegacyOptions.toLegacy("key_key.pickItem", "key.mouse.4", false));
		assertEquals("0", LegacyOptions.toLegacy("key_key.chat", "key.keyboard.unknown", false));
		assertNull(LegacyOptions.toLegacy("key_key.chat", "key.keyboard.f20", false));
		assertEquals("key.keyboard.space", LegacyOptions.toModern("key_key.jump", "57"));
		assertEquals("key.keyboard.left.shift", LegacyOptions.toModern("key_key.sneak", "42"));
		assertEquals("key.mouse.right", LegacyOptions.toModern("key_key.use", "-99"));
		assertEquals("key.mouse.5", LegacyOptions.toModern("key_key.x", "-96"));
		assertEquals("key.keyboard.unknown", LegacyOptions.toModern("key_key.chat", "0"));
		assertNull(LegacyOptions.toModern("key_key.chat", "abc"));
	}

	@Test
	void translatesLanguageCase() {
		assertEquals("tr_TR", LegacyOptions.toLegacy("lang", "tr_tr", true));
		assertEquals("tr_tr", LegacyOptions.toLegacy("lang", "tr_tr", false));
		assertEquals("tr_tr", LegacyOptions.toModern("lang", "tr_TR"));
	}

	@Test
	void translatesGraphicsMode() {
		assertEquals("false", LegacyOptions.toLegacy("graphicsMode", "0", false));
		assertEquals("true", LegacyOptions.toLegacy("graphicsMode", "2", false));
		assertEquals("0", LegacyOptions.toModern("fancyGraphics", "false"));
		assertEquals("1", LegacyOptions.toModern("fancyGraphics", "true"));
	}

	@Test
	void ignoresUnsharedOptions() {
		assertNull(LegacyOptions.toLegacy("narrator", "0", false));
		assertNull(LegacyOptions.toLegacy("resourcePacks", "[\"vanilla\"]", false));
		assertNull(LegacyOptions.toModern("useVbo", "true"));
		assertEquals("0.25", LegacyOptions.toLegacy("fov", "0.25", false));
		assertEquals("0.3", LegacyOptions.toModern("soundCategory_master", "0.3"));
	}

	@Test
	void pullCopiesSharedModernOptionsIntoLegacyFile() throws Exception {
		write("options.txt", "version:4189\nfov:0.5\nnarrator:0\nkey_key.jump:key.keyboard.j\nlang:tr_tr\ngraphicsMode:2\n");
		write(LegacyOptions.FILE, "fov:0.0\nuseVbo:true\nkey_key.jump:57\nfancyGraphics:false\n");
		LegacyOptions.pull(dir, true);
		assertEquals("fov:0.5\nuseVbo:true\nkey_key.jump:36\nfancyGraphics:true\nlang:tr_TR\n", read(LegacyOptions.FILE));
	}

	@Test
	void pullCreatesLegacyFileFromModernOptions() throws Exception {
		write("options.txt", "version:4189\nfov:0.5\nnarrator:0\n");
		LegacyOptions.pull(dir, false);
		assertEquals("fov:0.5\n", read(LegacyOptions.FILE));
	}

	@Test
	void pullWithoutModernOptionsLeavesNothing() throws Exception {
		LegacyOptions.pull(dir, false);
		assertFalse(Files.exists(dir.resolve(LegacyOptions.FILE)));
	}

	@Test
	void pushMergesSharedLegacyOptionsIntoModernFile() throws Exception {
		write("options.txt", "version:4189\nfov:0.0\nnarrator:2\nkey_key.jump:key.keyboard.space\ngraphicsMode:2\n");
		write(LegacyOptions.FILE, "fov:0.5\nuseVbo:true\nkey_key.jump:36\nfancyGraphics:true\nlang:tr_TR\n");
		LegacyOptions.push(dir);
		assertEquals("version:4189\nfov:0.5\nnarrator:2\nkey_key.jump:key.keyboard.j\ngraphicsMode:2\nlang:tr_tr\n",
				read("options.txt"));
	}

	@Test
	void pushDoesNotAddKeysModernVersionsDoNotHave() throws Exception {
		write("options.txt", "version:4189\nkey_key.jump:key.keyboard.space\n");
		write(LegacyOptions.FILE, "key_key.streamStartStop:64\nkey_key.jump:36\n");
		LegacyOptions.push(dir);
		assertEquals("version:4189\nkey_key.jump:key.keyboard.j\n", read("options.txt"));
	}

	@Test
	void pushTurnsFancyOffAndKeepsFabulousWhenFancy() throws Exception {
		write("options.txt", "version:4189\ngraphicsMode:2\n");
		write(LegacyOptions.FILE, "fancyGraphics:false\n");
		LegacyOptions.push(dir);
		assertEquals("version:4189\ngraphicsMode:0\n", read("options.txt"));
	}

	@Test
	void pushCreatesModernFileInOldFormatSoMinecraftUpgradesIt() throws Exception {
		write(LegacyOptions.FILE, "version:1343\nfov:0.5\nuseVbo:true\nkey_key.jump:36\nlang:tr_TR\n");
		LegacyOptions.push(dir);
		assertEquals("version:1343\nfov:0.5\nkey_key.jump:36\nlang:tr_TR\n", read("options.txt"));
	}

	@Test
	void hasOptionsSeesEitherFile() throws Exception {
		assertFalse(LegacyOptions.hasOptions(dir));
		write("options.txt", "fov:0.0\n");
		assertTrue(LegacyOptions.hasOptions(dir));
	}
}
