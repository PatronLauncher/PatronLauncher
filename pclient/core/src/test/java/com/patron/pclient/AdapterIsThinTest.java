package com.patron.pclient;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Sürüm katmanı ince kalmalı: PClient'ın mantığı çekirdekte, 26.3 katmanında yalnızca oyuna bağlanan kod olur
 * (karışımlar ve ekran görüntüsü aracı DevShots hariç en çok 2.500 satır). Her yeni sürüm bu kadarını yazar.
 */
class AdapterIsThinTest {
	private static final int LIMIT = 2_500;

	@Test
	void fabricAdapterStaysUnderTheLimit() throws IOException {
		Path root = Paths.get("..", "fabric", "src", "main", "java");
		assertTrue(Files.isDirectory(root), root.toAbsolutePath().toString());
		long lines = 0;
		List<Path> files;
		try (Stream<Path> s = Files.walk(root)) {
			files = s.filter(p -> p.toString().endsWith(".java"))
				.filter(p -> !p.toString().replace('\\', '/').contains("/mixin/"))
				.filter(p -> !p.getFileName().toString().equals("DevShots.java"))
				.collect(Collectors.toList());
		}
		for (Path f : files) lines += Files.readAllLines(f).size();
		assertTrue(lines <= LIMIT, "26.3 katmanı " + lines + " satır (sınır " + LIMIT + ")");
	}
}
