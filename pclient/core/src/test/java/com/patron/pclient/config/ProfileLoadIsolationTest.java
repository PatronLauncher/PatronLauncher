package com.patron.pclient.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.module.Category;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.Platform;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Bir modülün açma/kapama kodu yükleme sırasında hata verirse (1.21.x'te oyun ayarları henüz yokken tuşa dokunan
 * sprint gibi) yalnızca o modül etkilenir: kalan modüller ve genel ayarlar yine yüklenir, dosya bozuk sayılmaz.
 */
class ProfileLoadIsolationTest {
	static final class Fragile extends Module {
		Fragile() { super("sprint", Category.MECHANIC, "run", false); }

		@Override protected void onDisable() { throw new NullPointerException("oyun ayarları henüz yok"); }
	}

	static final class Plain extends Module {
		Plain() { super("fullbright", Category.VISUAL, "sun", false); }
	}

	@Test
	void oneFailingModuleDoesNotAbortTheProfile() throws Exception {
		Path dir = Paths.get("build", "tmp", "profile-isolation");
		Files.createDirectories(dir.resolve("pclient").resolve("profiles"));
		Files.deleteIfExists(dir.resolve("pclient.json.bozuk"));
		Files.write(dir.resolve("pclient.json"), "{\"version\":2,\"accent\":\"gold\",\"profile\":\"default\"}".getBytes(StandardCharsets.UTF_8));
		// sprint varsayılanda açık; kayıtlı profil kapatır (onDisable hata verir). fullbright ondan sonra gelir.
		Files.write(dir.resolve("pclient/profiles/default.json"),
			"{\"modules\":{\"sprint\":{\"enabled\":false},\"fullbright\":{\"enabled\":true}}}".getBytes(StandardCharsets.UTF_8));
		Platform.init(FakeGame.install(), null, null, null, dir);
		Fragile sprint = new Fragile();
		Plain fullbright = new Plain();
		ModuleManager.init(Arrays.<Module>asList(sprint, fullbright));

		PClientConfig.load();

		assertEquals("gold", PClientConfig.get().accent);
		assertTrue(fullbright.isEnabled(), "hatadan sonraki modül de yüklenmeli");
		assertFalse(sprint.isEnabled(), "kayıtlı durum yine de uygulanır");
		assertFalse(Files.exists(dir.resolve("pclient.json.bozuk")), "ayar dosyası bozuk sayılmamalı");
	}
}
