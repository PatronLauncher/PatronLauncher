package com.patron.pclient;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Çekirdek hiçbir Minecraft sürümüne bağlı olmamalı: her sürüm katmanı onu olduğu gibi kullanır. */
class CoreHasNoMinecraftTest {
	private static final String[] FORBIDDEN = { "import net.minecraft", "import com.mojang", "import org.lwjgl", "import java.net.http", "import net.fabricmc" };

	@Test
	void coreSourcesImportNoGameOrJava11Apis() throws IOException {
		List<String> bad = new ArrayList<>();
		Path root = Paths.get("src", "main", "java");
		try (Stream<Path> files = Files.walk(root)) {
			files.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
				try {
					for (String line : Files.readAllLines(p, StandardCharsets.UTF_8))
						for (String f : FORBIDDEN) if (line.trim().startsWith(f)) bad.add(root.relativize(p) + ": " + line.trim());
				} catch (IOException e) {
					bad.add(p + ": " + e);
				}
			});
		}
		assertTrue(bad.isEmpty(), "core must not import game/loader/Java 11 APIs:\n" + String.join("\n", bad));
	}
}
