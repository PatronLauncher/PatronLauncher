package com.patron.gradle;


import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.TaskAction;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;

/**
 * Uyarlama kaynağını (src/main: java + resources) bir Minecraft sürümü için {@link VersionedSource} ile işleyip çıktı
 * klasörüne yazar. .java ve .json dosyaları işlenir, diğerleri olduğu gibi kopyalanır. Kaynağın varsayılan sürüm için
 * yazıldığı da denetlenir; sorun varsa derleme durur.
 */
public abstract class PreprocessTask extends DefaultTask {
	@InputDirectory
	public abstract DirectoryProperty getSource();

	@Input
	public abstract Property<String> getMinecraft();

	@Input
	public abstract Property<String> getDefaultMinecraft();

	/** Bu sürüm için .java dosyalarında tam sözcük olarak değişen adlar (ör. Identifier → ResourceLocation). */
	@Input
	public abstract MapProperty<String, String> getRenames();

	@OutputDirectory
	public abstract DirectoryProperty getOutput();

	@TaskAction
	public void run() throws IOException {
		Path from = getSource().get().getAsFile().toPath();
		Path out = getOutput().get().getAsFile().toPath();
		getProject().delete(out.toFile());
		String mc = getMinecraft().get();
		String defaultMc = getDefaultMinecraft().get();
		List<String> problems = new ArrayList<>();
		List<Path> files;
		try (Stream<Path> walk = Files.walk(from)) {
			files = walk.filter(Files::isRegularFile).toList();
		}
		for (Path f : files) {
			Path rel = from.relativize(f);
			Path target = out.resolve(rel);
			Files.createDirectories(target.getParent());
			String name = f.getFileName().toString();
			if (!name.endsWith(".java") && !name.endsWith(".json")) {
				Files.copy(f, target);
				continue;
			}
			String text = Files.readString(f, StandardCharsets.UTF_8);
			try {
				for (String p : VersionedSource.lint(text, defaultMc)) problems.add(rel + ": " + p);
				Files.writeString(target, (name.endsWith(".java") ? VersionedSource.replace(VersionedSource.process(text, mc), getRenames().get()) : VersionedSource.process(text, mc)), StandardCharsets.UTF_8);
			} catch (IllegalArgumentException e) {
				problems.add(rel + ": " + e.getMessage());
			}
		}
		if (!problems.isEmpty()) {
			throw new GradleException("Sürüm koşullu kaynak hataları:\n" +String.join("\n", problems));
		}
	}
}
