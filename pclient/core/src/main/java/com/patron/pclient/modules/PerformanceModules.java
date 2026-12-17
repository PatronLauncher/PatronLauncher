package com.patron.pclient.modules;

import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.setting.BoolSetting;
import com.patron.pclient.module.setting.SliderSetting;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Kare hızını artıran modüller. Bu yollar kare başına binlerce kez çağrılır; bu yüzden değerler
 * alanlarda hazır tutulur ve modül kapalıyken tek bir boolean okumasıyla çıkılır.
 */
public final class PerformanceModules {
	private PerformanceModules() {}

	/** Uzaktaki varlıkları ve blok varlıklarını çizmez. Oyuncular her zaman çizilir. */
	public static final class FpsBoost extends Module {
		public final SliderSetting entityDistance = add(new SliderSetting("entityDistance", "setting.entityDistance", 64, 16, 160, 8, "%.0f"));
		public final SliderSetting blockEntityDistance = add(new SliderSetting("blockEntityDistance", "setting.blockEntityDistance", 48, 16, 128, 8, "%.0f"));
		public final BoolSetting hideArmorStands = add(new BoolSetting("hideArmorStands", "setting.hideArmorStands", false));

		private static boolean on, hideStands;
		private static double entitySq, blockSq, camX, camY, camZ;

		/** Duvar arkası eleme ayarı; Sodium'un kendi elemesi olan sürümlerde yoktur (null). */
		private static BoolSetting walls;

		public FpsBoost() { super("fpsboost", Category.PERFORMANCE, "speed", false); }

		/** Sodium'un olmadığı sürümler: duvarın arkasındaki varlıklar çizilmez. Modül kapalıyken de çalışır. */
		public FpsBoost withWallCulling() {
			walls = add(new BoolSetting("wallCulling", "setting.wallCulling", true));
			return this;
		}

		public static boolean culling() { return walls != null && walls.on(); }

		private void refreshLimits() {
			double e = entityDistance.get(), b = blockEntityDistance.get();
			entitySq = e * e;
			blockSq = b * b;
			hideStands = hideArmorStands.on();
		}

		@Override protected void onEnable() {
			refreshLimits();
			on = true;
		}

		@Override protected void onDisable() { on = false; }

		@Override public void tick() {
			refreshLimits();
			double[] p = Platform.game().cameraPos();
			if (p == null) return;
			camX = p[0];
			camY = p[1];
			camZ = p[2];
		}

		/** Modül açık mı (karışımlar pahalı okumaları yalnızca o zaman yapar). */
		public static boolean active() { return on; }

		/** Varlık çizilmesin mi? Tür ve kameraya uzaklığın karesi sürüm katmanından gelir. */
		public static boolean skipEntity(boolean player, boolean armorStand, double distanceSq) {
			if (!on || player) return false;
			if (hideStands && armorStand) return true;
			return distanceSq > entitySq;
		}

		/** Blok varlığı (blok konumu x, y, z) çizilmesin mi? İşaret ışıkları her zaman çizilir. */
		public static boolean skipBlockEntity(boolean beacon, int x, int y, int z) {
			if (!on || beacon) return false;
			double dx = x + 0.5 - camX, dy = y + 0.5 - camY, dz = z + 0.5 - camZ;
			return dx * dx + dy * dy + dz * dz > blockSq;
		}
	}

	/** Oluşan parçacıkların yalnızca ayarlanan yüzdesi çizilir. */
	public static final class Particles extends Module {
		public final SliderSetting amount = add(new SliderSetting("amount", "setting.particleAmount", 50, 0, 100, 5, "%.0f%%"));

		private static boolean on;
		private static double keep = 100;

		public Particles() { super("particles", Category.PERFORMANCE, "star", false); }

		@Override protected void onEnable() {
			keep = amount.get();
			on = true;
		}

		@Override protected void onDisable() { on = false; }

		@Override public void tick() { keep = amount.get(); }

		public static boolean drop() { return on && ThreadLocalRandom.current().nextDouble(100) >= keep; }
	}
}
