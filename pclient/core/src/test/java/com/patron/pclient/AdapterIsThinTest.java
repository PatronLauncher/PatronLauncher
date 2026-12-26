package com.patron.pclient;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Sürüm katmanları ince kalmalı: PClient'ın mantığı çekirdekte, her sürüm katmanında (fabric = 26.3, fabric-1.21 = 1.21.11, …)
 * yalnızca oyuna bağlanan kod olur (karışımlar ve ekran görüntüsü aracı DevShots hariç en çok 3.000 satır). Bir katman birden
 * çok Minecraft sürümüne derleniyorsa yalnızca varsayılan sürümde derlenen satırlar sayılır: diğer sürümlerin "//$" satırları
 * ve "//#" yönergeleri sayılmaz (Pose2D, Mc gibi sürüm yardımcıları sınırı 2.500'den 2.600'e, hayalet yapının
 * çizimi — oyunun blok çizicisine ve grafik katmanına bağlı olduğu için çekirdeğe taşınamaz — 2.900'e,
 * yapı atölyesinin dünyadaki blokları okuyup koyması 3.000'e, kolay yerleştirme — bloğu oyuncu koymuş gibi sunucuda koyup
 * envanterden düşmesi — ve önizlemenin oyunun dokularını okuması 3.100'e çıkardı).
 */
class AdapterIsThinTest {
	private static final int LIMIT = 3_100;

	/** pclient/ altındaki "fabric" ile başlayan her proje bir sürüm katmanıdır. */
	private static List<Path> adapters() {
		List<Path> out = new ArrayList<>();
		File[] dirs = Paths.get("..").toFile().listFiles();
		if (dirs != null)
			for (File d : dirs)
				if (d.isDirectory() && d.getName().startsWith("fabric") && new File(d, "src/main/java").isDirectory())
					out.add(d.toPath().resolve("src").resolve("main").resolve("java"));
		return out;
	}

	private static long lines(Path root) throws IOException {
		List<Path> files;
		try (Stream<Path> s = Files.walk(root)) {
			files = s.filter(p -> p.toString().endsWith(".java"))
				.filter(p -> !p.toString().replace('\\', '/').contains("/mixin/"))
				.filter(p -> !p.getFileName().toString().equals("DevShots.java"))
				.collect(Collectors.toList());
		}
		long lines = 0;
		for (Path f : files)
			lines += Files.readAllLines(f).stream().map(String::trim).filter(l -> !l.startsWith("//$") && !l.startsWith("//#")).count();
		return lines;
	}

	@Test
	void everyVersionAdapterIsFound() {
		List<String> names = adapters().stream().map(p -> p.getParent().getParent().getParent().getFileName().toString())
			.collect(Collectors.toList());
		assertTrue(names.contains("fabric") && names.contains("fabric-1.21"), "bulunan katmanlar: " + names);
	}

	@Test
	void everyAdapterStaysUnderTheLimit() throws IOException {
		for (Path root : adapters()) {
			long lines = lines(root);
			assertTrue(lines <= LIMIT, root + " katmanı " + lines + " satır (sınır " + LIMIT + ")");
		}
	}
}
