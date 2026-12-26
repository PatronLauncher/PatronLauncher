package com.patron.pclient.module;

import com.patron.pclient.gui.BuildSiteScreen;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Modül kaydı, tik ve HUD çizimi. Etkin modüller dizilerde hazır tutulur: kapalı modüller kare ve tik
 * başına hiçbir iş yaptırmaz, her karede yeni liste de oluşturulmaz.
 */
public final class ModuleManager {
	private static final List<Module> MODULES = new ArrayList<>();
	private static final Map<Class<?>, Module> BY_CLASS = new HashMap<>();
	private static final Map<String, Module> BY_ID = new HashMap<>();
	private static final List<HudModule> HUDS = new ArrayList<>();
	private static final List<HudModule> HUDS_VIEW = Collections.unmodifiableList(HUDS);
	private static final Module[] NO_MODULES = {};
	private static final HudModule[] NO_HUDS = {};
	private static final Overlay[] NO_OVERLAYS = {};
	private static Module[] activeModules = NO_MODULES;
	private static HudModule[] activeHuds = NO_HUDS;
	private static Overlay[] activeOverlays = NO_OVERLAYS;
	private static boolean stale = true;

	private ModuleManager() {}

	private static void add(Module m) {
		MODULES.add(m);
		BY_CLASS.put(m.getClass(), m);
		BY_ID.put(m.id, m);
		if (m instanceof HudModule) HUDS.add((HudModule) m);
	}

	/** Modülleri kaydeder (sıra = modül listesindeki sıra). Sürüm katmanı modülleri oluşturup verir. */
	public static void init(List<Module> modules) {
		if (!MODULES.isEmpty()) return;
		for (Module m : modules) add(m);
	}

	public static List<Module> all() { return Collections.unmodifiableList(MODULES); }

	public static Module byId(String id) { return BY_ID.get(id); }

	@SuppressWarnings("unchecked")
	public static <T extends Module> T get(Class<T> type) {
		Module m = BY_CLASS.get(type);
		if (m == null) throw new IllegalStateException(type.getName());
		return (T) m;
	}

	public static List<HudModule> huds() { return HUDS_VIEW; }

	/** Bir modül açılıp kapandığında etkin diziler bir sonraki kullanımda yeniden kurulur. */
	static void markStale() { stale = true; }

	private static void refreshActive() {
		if (!stale) return;
		stale = false;
		List<Module> modules = new ArrayList<>();
		List<HudModule> huds = new ArrayList<>();
		List<Overlay> overlays = new ArrayList<>();
		for (Module m : MODULES) {
			if (!m.isEnabled()) continue;
			modules.add(m);
			if (m instanceof HudModule) huds.add((HudModule) m);
			if (m instanceof Overlay) overlays.add((Overlay) m);
		}
		activeModules = modules.toArray(NO_MODULES);
		activeHuds = huds.toArray(NO_HUDS);
		activeOverlays = overlays.toArray(NO_OVERLAYS);
	}

	public static void tick() {
		refreshActive();
		for (Module m : activeModules) m.tick();
	}

	/** Oyun içi HUD. Çağıran, oyuncu yokken ya da HUD düzenleyicisi açıkken çağırmaz (öğeleri düzenleyici çizer). */
	public static void renderHud(Gfx g) {
		// Yapı yerleştirirken ekran yapıya kalır.
		if (Platform.screens().current() instanceof BuildSiteScreen) return;
		refreshActive();
		for (HudModule h : activeHuds) h.render(g, false);
		for (Overlay o : activeOverlays) o.renderOverlay(g);
		com.patron.pclient.gui.BuildControls.render(g);
	}
}
