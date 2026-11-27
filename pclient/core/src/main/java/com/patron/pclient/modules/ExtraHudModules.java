package com.patron.pclient.modules;

import com.patron.pclient.util.Angles;
import com.patron.pclient.platform.VehicleInfo;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.util.Lists;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.L;
import com.patron.pclient.gui.Theme;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.Overlay;
import com.patron.pclient.module.setting.SliderSetting;
import java.util.ArrayList;
import java.util.List;

/** Ek HUD modülleri. Dünyayı okuyanlar değerlerini tikte (saniyede 20) günceller, karede yalnızca çizer. */
public final class ExtraHudModules {
	private ExtraHudModules() {}

	private static String tenths(double v) { return Double.toString(Math.round(v * 10) / 10.0); }

	/** Bulunduğun bloğun ışık düzeyi. */
	public static final class Light extends HudModule {
		private int block, sky;

		public Light() { super("light", Category.HUD, "sun", false, 0.22, 0.24); }

		@Override public void tick() {
			PlayerView p = Platform.game().player();
			if (p == null) return;
			block = p.blockLight();
			sky = p.skyLight();
		}

		@Override protected void draw(Gfx g, boolean preview) {
			int b = preview ? 12 : block, s = preview ? 15 : sky;
			textBox(g, L.t("hud.light", Math.max(b, s), b, s));
		}
	}

	/** Yatay ve dikey bakış açısı. */
	public static final class Rotation extends HudModule {
		public Rotation() { super("rotation", Category.HUD, "compass", false, 0.22, 0.30); }

		@Override protected void draw(Gfx g, boolean preview) {
			PlayerView p = Platform.game().player();
			double yaw = preview || p == null ? 45.5 : Angles.wrap(p.yaw()), pitch = preview || p == null ? -12.3 : p.pitch();
			textBox(g, L.t("hud.rotation", tenths(yaw), tenths(pitch)));
		}
	}

	/** Dünyadaki saat (SS:DD). */
	public static final class WorldTime extends HudModule {
		private static final long DAY = 24_000, DAWN_OFFSET = 6_000, TICKS_PER_HOUR = 1_000;

		public WorldTime() { super("worldtime", Category.HUD, "clock", false, 0.25, 0.11); }

		@Override protected void draw(Gfx g, boolean preview) {
			long time = Platform.game().dayTime();
			long t = preview || time < 0 ? 12_000 : (time + DAWN_OFFSET) % DAY;
			long hour = t / TICKS_PER_HOUR, minute = t % TICKS_PER_HOUR * 60 / TICKS_PER_HOUR;
			textBox(g, L.t("hud.worldtime", (hour < 10 ? "0" : "") + hour + ":" + (minute < 10 ? "0" : "") + minute));
		}
	}

	/** Sunucudaki oyuncu sayısı. */
	public static final class Players extends HudModule {
		public Players() { super("players", Category.SERVER, "user", false, 0.75, 0.11); }

		@Override protected void draw(Gfx g, boolean preview) {
			int online = Platform.game().onlinePlayers();
			textBox(g, L.t("hud.players", preview ? 128 : online < 0 ? 1 : online));
		}
	}

	/** Eldeki eşya: simge, ad ve dayanıklılık. */
	public static final class HeldItem extends HudModule {
		private ItemInfo stack;
		private String name = "", detail = "";

		public HeldItem() { super("helditem", Category.HUD, "bag", false, 0.18, 0.96); }

		@Override public void tick() {
			PlayerView p = Platform.game().player();
			ItemInfo held = p == null ? null : p.mainHand();
			if (held == null || held.empty) {
				stack = null;
				return;
			}
			stack = held;
			name = held.name;
			detail = held.damageable ? (held.maxDamage - held.damage) + " / " + held.maxDamage : "x" + held.count;
		}

		@Override public boolean visible(boolean preview) { return preview || stack != null; }

		@Override protected void draw(Gfx g, boolean preview) {
			String title = preview ? L.t("hud.targetSample") : name, sub = preview ? "1248 / 1561" : detail;
			int textX = preview ? 6 : 24;
			w = textX + Math.max(g.fonts().width(title), g.fonts().width(sub)) + 6;
			h = 26;
			if (background.on()) Theme.hudBox(g, 0, 0, w, h);
			if (!preview && stack != null) g.item(stack.stack, 4, 5);
			g.text(title, textX, 4, color.get(), true);
			g.text(sub, textX, 14, 0xFFAEB3BF, true);
		}
	}

	/** Bu oturumdaki vuruş, kırılan blok ve ölüm sayıları. */
	public static final class Session extends HudModule {
		private int hits, blocks, deaths;
		private boolean wasDead;

		public Session() { super("session", Category.HUD, "chip", false, 0.22, 0.36); }

		public static void onAttack() {
			Session m = ModuleManager.get(Session.class);
			if (m.isEnabled()) m.hits++;
		}

		public static void onBlockBroken() {
			Session m = ModuleManager.get(Session.class);
			if (m.isEnabled()) m.blocks++;
		}

		@Override public void tick() {
			PlayerView p = Platform.game().player();
			boolean dead = p != null && p.dead();
			if (dead && !wasDead) deaths++;
			wasDead = dead;
		}

		@Override protected void draw(Gfx g, boolean preview) {
			linesBox(g, Lists.of(
				L.t("hud.sessionHits", preview ? 128 : hits),
				L.t("hud.sessionBlocks", preview ? 342 : blocks),
				L.t("hud.sessionDeaths", preview ? 3 : deaths)));
		}
	}

	/** Bindiğin hayvanın ya da aracın adı, hızı ve canı. */
	public static final class Mount extends HudModule {
		private final List<String> lines = new ArrayList<>();
		private double lastX, lastZ;
		private Object last;

		public Mount() { super("mount", Category.HUD, "run", false, 0.996, 0.86); }

		@Override public void tick() {
			PlayerView p = Platform.game().player();
			VehicleInfo vehicle = p == null ? null : p.vehicle();
			lines.clear();
			if (vehicle == null) {
				last = null;
				return;
			}
			double speed = vehicle.identity == last ? Math.hypot(vehicle.x - lastX, vehicle.z - lastZ) * 20 : 0;
			last = vehicle.identity;
			lastX = vehicle.x;
			lastZ = vehicle.z;
			lines.add(vehicle.name);
			lines.add(L.t("hud.mountSpeed", tenths(speed)));
			if (vehicle.living) lines.add(L.t("hud.mountHealth", tenths(vehicle.health), tenths(vehicle.maxHealth)));
		}

		@Override public boolean visible(boolean preview) { return preview || !lines.isEmpty(); }

		@Override protected void draw(Gfx g, boolean preview) {
			linesBox(g, preview ? Lists.of(L.t("hud.mountSample"), L.t("hud.mountSpeed", "12.4"), L.t("hud.mountHealth", "24.0", "30.0")) : lines);
		}
	}

	/** Yakındaki ateşlenmiş TNT'lerin üstünde patlamaya kalan saniye. */
	public static final class TntTimer extends Module implements Overlay {
		private static final double RANGE_SQ = 48 * 48;
		private static final int FUSE_WARNING_TICKS = 20, TICKS_PER_SECOND = 20;

		public TntTimer() { super("tnttimer", Category.HUD, "fire", false); }

		/** Yakındakiler tikte toplanır; ekrandaki yerleri her karede sürüm katmanı hesaplar (kamera). */
		@Override public void tick() { Platform.game().trackTnt(Math.sqrt(RANGE_SQ)); }

		@Override public void renderOverlay(Gfx g) {
			for (int[] mark : Platform.game().tntMarks(g.width(), g.height())) {
				int sx = mark[0], sy = mark[1], fuse = mark[2];
				String text = tenths((double) fuse / TICKS_PER_SECOND) + "s";
				int half = g.fonts().width(text) / 2 + 3;
				g.fill(sx - half, sy - 6, sx + half, sy + 6, 0x90000000);
				g.text(text, sx - half + 3, sy - 4, fuse <= FUSE_WARNING_TICKS ? 0xFFFF6B6B : 0xFFFFD43B, true);
			}
		}
	}

	/** Dayanıklılığı azalan eşya için ekranda uyarı. */
	public static final class DurabilityWarning extends Module implements Overlay {
		private static final int CHECK_EVERY_TICKS = 10;
		public final SliderSetting threshold = add(new SliderSetting("threshold", "setting.warnBelow", 10, 1, 50, 1, "%%%.0f"));
		private String warning;
		private int timer;

		public DurabilityWarning() { super("durawarn", Category.HUD, "armor", false); }

		@Override public void tick() {
			if (++timer < CHECK_EVERY_TICKS) return;
			timer = 0;
			PlayerView p = Platform.game().player();
			warning = null;
			if (p == null) return;
			int lowest = (int) Math.round(threshold.get()) + 1;
			for (ItemInfo s : p.equipment()) {
				if (s.empty || !s.damageable) continue;
				int left = (s.maxDamage - s.damage) * 100 / s.maxDamage;
				if (left < lowest) {
					lowest = left;
					warning = L.t("hud.durabilityLow", s.name, left);
				}
			}
		}

		@Override public void renderOverlay(Gfx g) {
			if (warning == null) return;
			g.text(warning, (g.width() - g.fonts().width(warning)) / 2, g.height() - 92, 0xFFFF6B6B, true);
		}
	}

	/** Canın azalınca ekran kenarları kırmızı yanıp söner. */
	public static final class LowHealth extends Module implements Overlay {
		private static final int EDGE = 56, RED = 0xFF2A3D, MAX_ALPHA = 150;
		private static final double PULSE_MS = 260;
		public final SliderSetting threshold = add(new SliderSetting("threshold", "setting.warnBelow", 30, 10, 60, 5, "%%%.0f"));

		public LowHealth() { super("lowhealth", Category.HUD, "potion", false); }

		@Override public void renderOverlay(Gfx g) {
			PlayerView p = Platform.game().player();
			if (p == null || p.dead() || p.health() / p.maxHealth() * 100 > threshold.get()) return;
			double pulse = 0.65 + 0.35 * Math.sin(System.currentTimeMillis() / PULSE_MS);
			int solid = (int) (MAX_ALPHA * pulse) << 24 | RED, clear = RED;
			int width = g.width(), height = g.height();
			g.gradient(0, 0, width, EDGE, solid, clear);
			g.gradient(0, height - EDGE, width, height, clear, solid);
		}
	}
}
