package com.patron.pclient.lf;

import com.patron.pclient.bridge.Social;
import com.patron.pclient.gui.MessageToasts;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Log;
import com.patron.pclient.platform.Platform;
import net.fabricmc.loader.api.FabricLoader;

/** Çekirdeği Minecraft 1.8.9'a bağlar. */
public final class LegacyPlatform {
	private LegacyPlatform() {}

	/** log4j 2.0-beta9 "{}" biçimini desteklemediği için ileti burada doldurulur. */
	static String format(String message, Object... args) {
		StringBuilder b = new StringBuilder();
		int arg = 0;
		for (int i = 0; i < message.length(); i++) {
			if (message.startsWith("{}", i) && arg < args.length) {
				b.append(args[arg++]);
				i++;
			} else b.append(message.charAt(i));
		}
		return b.toString();
	}

	private static Throwable cause(Object... args) {
		return args.length > 0 && args[args.length - 1] instanceof Throwable ? (Throwable) args[args.length - 1] : null;
	}

	public static void install() {
		Platform.init(new Game189(), new Screens189(), new Textures189(), Fonts189.INSTANCE, FabricLoader.getInstance().getConfigDir());
		Platform.setLog(new Log() {
			@Override public void info(String message, Object... args) { PClientLegacy.LOG.info(format(message, args), cause(args)); }
			@Override public void warn(String message, Object... args) { PClientLegacy.LOG.warn(format(message, args), cause(args)); }
			@Override public void error(String message, Object... args) { PClientLegacy.LOG.error(format(message, args), cause(args)); }
			@Override public void debug(String message, Object... args) { PClientLegacy.LOG.debug(format(message, args), cause(args)); }
		});
		Social.toastSink = MessageToasts::show;
		//#if MC < 1.12
		Platform.setWorld(Ghost189.INSTANCE);
		//#endif
		Platform.setDevShots(DevShots189.active());
		checkKeys();
	}

	/** LWJGL 2 kodları çekirdeğin (SDL) değerlerine doğru çevriliyor mu. */
	private static void checkKeys() {
		int[][] pairs = { { Keys.ESCAPE, LwjglKeys.toSdl(1) }, { Keys.ENTER, LwjglKeys.toSdl(28) }, { Keys.BACKSPACE, LwjglKeys.toSdl(14) },
			{ Keys.LEFT, LwjglKeys.toSdl(203) }, { Keys.V, LwjglKeys.toSdl(47) }, { Keys.RIGHT_SHIFT, LwjglKeys.toSdl(54) } };
		for (int[] p : pairs)
			if (p[0] != p[1]) PClientLegacy.LOG.error("PClient tuş kodu uyuşmuyor: çekirdek " + p[0] + " ≠ oyun " + p[1]);
	}
}
