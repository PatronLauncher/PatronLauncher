package com.patron.pclient.modules;

import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.BoolSetting;
import com.patron.pclient.module.setting.KeySetting;

/** Kamera modülleri: serbest bakış ve anlık bakış. Yalnızca görüntüyü değiştirir, sunucuya bir şey gitmez. */
public final class CameraModules {
	private CameraModules() {}

	/**
	 * Serbest bakış: tuş basılıyken kamera karakterden bağımsız döner, karakter baktığı yöne bakmaya devam eder.
	 * Kamera açısı Camera karışımında, fare hareketi MouseHandler karışımında yönlendirilir.
	 */
	public static final class Freelook extends Module {
		public final KeySetting key = add(new KeySetting("key", "setting.key", Keys.LEFT_ALT));
		public final BoolSetting toggle = add(new BoolSetting("toggle", "setting.toggleMode", false));
		public final BoolSetting invert = add(new BoolSetting("invert", "setting.invertPitch", false));
		public final BoolSetting firstPerson = add(new BoolSetting("firstPerson", "setting.stayFirstPerson", false));

		private boolean active, wasDown, toggled;
		private float yaw, pitch;
		/** Önceki kamera görünümü ("first" | "back" | "front"). */
		private String saved;

		public Freelook() { super("freelook", Category.MECHANIC, "eye", false); }

		public static Freelook instance() { return ModuleManager.get(Freelook.class); }

		public boolean active() { return active && isEnabled(); }

		public float yaw() { return yaw; }

		public float pitch() { return pitch; }

		/** Fare hareketi: Entity.turn ile aynı ölçek (0.15). */
		public void turn(double dx, double dy) {
			yaw += (float) dx * 0.15f;
			pitch = Math.max(-90f, Math.min(90f, pitch + (float) (invert.on() ? -dy : dy) * 0.15f));
		}

		@Override public void tick() {
			PlayerView p = Platform.game().player();
			if (p == null) {
				stop();
				return;
			}
			boolean down = key.isDown() && !Platform.game().screenOpen();
			if (toggle.on()) {
				if (down && !wasDown) toggled = !toggled;
			} else toggled = down;
			wasDown = down;
			if (toggled && !active) {
				yaw = p.yaw();
				pitch = p.pitch();
				saved = Platform.game().cameraView();
				if (saved.equals("first") && !firstPerson.on()) Platform.game().setCameraView("back");
				active = true;
			} else if (!toggled && active) stop();
		}

		private void stop() {
			if (!active) return;
			active = false;
			toggled = false;
			if (saved != null) Platform.game().setCameraView(saved);
			saved = null;
		}

		@Override protected void onDisable() { stop(); }
	}

	/** Anlık bakış: tuş basılıyken kamerayı önden (ya da arkadan) gösterir, bırakınca eski görünüme döner. */
	public static final class Snaplook extends Module {
		public final KeySetting key = add(new KeySetting("key", "setting.key", Keys.V));
		public final BoolSetting front = add(new BoolSetting("front", "setting.frontView", true));
		private String saved;

		public Snaplook() { super("snaplook", Category.MECHANIC, "swap", false); }

		@Override public void tick() {
			boolean down = Platform.game().player() != null && key.isDown() && !Platform.game().screenOpen();
			if (down && saved == null) {
				saved = Platform.game().cameraView();
				Platform.game().setCameraView(front.on() ? "front" : "back");
			} else if (!down && saved != null) {
				Platform.game().setCameraView(saved);
				saved = null;
			}
		}

		@Override protected void onDisable() {
			if (saved != null) Platform.game().setCameraView(saved);
			saved = null;
		}
	}
}
