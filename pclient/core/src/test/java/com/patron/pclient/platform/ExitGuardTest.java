package com.patron.pclient.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Kapanışta takılan oyun arkada açık kalmamalı: PClient.jar'ı kilitleyip bütün sürümlerin açılmasını engelliyordu. */
class ExitGuardTest {
	/** Kapanış kancası hiç bitmeyen oyun (AWT'nin 1.8.9'da takılması gibi). */
	public static final class Hanging {
		public static void main(String[] args) {
			ExitGuard.install(300, 60_000);
			Runtime.getRuntime().addShutdownHook(new Thread(() -> {
				while (true) try { Thread.sleep(1000); } catch (InterruptedException ignored) { /* takılı kalır */ }
			}));
			System.exit(1);
		}
	}

	@Test
	void aGameStuckWhileExitingIsEnded() throws Exception {
		String java = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
		Process p = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), Hanging.class.getName())
			.redirectErrorStream(true).redirectOutput(new File("build/tmp/exit-guard.txt")).start();
		try {
			assertTrue(p.waitFor(30, TimeUnit.SECONDS), "oyun kapanışta takılı kaldı");
			assertEquals(0, p.exitValue());
		} finally {
			p.destroyForcibly();
		}
	}

	@Test
	void aWorldStillBeingSavedGetsMoreTime() {
		assertFalse(ExitGuard.expired(7_000, false, 8_000, 60_000));
		assertTrue(ExitGuard.expired(8_000, false, 8_000, 60_000));
		assertFalse(ExitGuard.expired(59_000, true, 8_000, 60_000));
		assertTrue(ExitGuard.expired(60_000, true, 8_000, 60_000));
	}
}
