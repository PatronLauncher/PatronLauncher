package com.patron.pclient.lf;

import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.platform.NewWorld;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.input.Keyboard;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Geliştirme: gradle -p legacy runClient -Pdevshots=<klasör> -Pdevbench. Gerçek bir J tuş olayıyla müzik katmanını
 * dener, sonra yoğun bir PvP profiliyle kare süresini HUD açık ve kapalı ölçer. Normal oyunda hiçbir şey yapmaz.
 */
public final class DevBench189 {
	static final boolean ON = Boolean.getBoolean("pclient.devbench");
	/** Bir oyuncunun gerçek PvP profilindeki HUD modülleri. */
	private static final Set<String> HUD = new HashSet<>(Arrays.asList("keystrokes", "coords", "fps", "cps", "ping", "armor", "effects", "clock",
		"speed", "minimap", "direction", "target", "items", "combo", "reach", "saturation", "day", "playtime", "stopwatch", "memory", "packs",
		"light", "rotation", "worldtime", "helditem", "session", "mount", "tnttimer", "durawarn", "lowhealth", "serverip", "players", "waypoints"));
	private static int tick;
	private static long start;
	private static int frames;

	private DevBench189() {}

	/** Klavye arabelleğine gerçek bir basma olayı koyar; oyun onu kendi yolundan okur. */
	private static void press(int key) {
		try {
			Field f = Keyboard.class.getDeclaredField("readBuffer");
			f.setAccessible(true);
			ByteBuffer b = (ByteBuffer) f.get(null);
			b.compact();
			b.putInt(key).put((byte) 1).putInt('j').putLong(System.nanoTime()).put((byte) 0);
			b.flip();
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String screen(MinecraftClient mc) {
		return mc.currentScreen instanceof HostScreen189 ? ((HostScreen189) mc.currentScreen).screen().getClass().getSimpleName() : String.valueOf(mc.currentScreen);
	}

	private static final long[] TIMES = new long[200_000];
	private static long last, gc;

	public static void frame() {
		long now = System.nanoTime();
		if (frames < TIMES.length) TIMES[frames] = now - last;
		last = now;
		frames++;
	}

	private static long gcMs() {
		long sum = 0;
		for (java.lang.management.GarbageCollectorMXBean b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) sum += b.getCollectionTime();
		return sum;
	}

	private static void begin() {
		frames = 0;
		last = System.nanoTime();
		gc = gcMs();
		start = System.nanoTime();
	}

	private static void end(String name) {
		double ms = (System.nanoTime() - start) / 1e6;
		long[] t = Arrays.copyOf(TIMES, Math.min(frames, TIMES.length));
		Arrays.sort(t);
		int slow = 0;
		for (long f : t) if (f > 50_000_000L) slow++;
		DevShots189.note(String.format("%-22s %6.1f FPS  kare %.2f ms  %%99 %.1f ms  en kötü %.1f ms  50 ms üstü %d  çöp %d ms", name, frames * 1000 / ms,
			ms / Math.max(1, frames), t.length == 0 ? 0 : t[t.length * 99 / 100] / 1e6, t.length == 0 ? 0 : t[t.length - 1] / 1e6, slow, gcMs() - gc));
	}

	private static void huds(boolean on) {
		for (Module m : ModuleManager.all()) if (m instanceof HudModule) m.setEnabled(on && HUD.contains(m.id));
	}

	static void tick(MinecraftClient mc) {
		if (mc.world == null || mc.player == null) {
			if (tick++ == 40) {
				mc.options.maxFramerate = 260;
				mc.options.viewDistance = 12;
				mc.options.vsync = false;
				Worlds189.create(new NewWorld("PClient Bench", "1", "creative", "peaceful", "default", true, false, false));
				tick = 1000;
			}
			return;
		}
		int t = ++tick - 1000;
		if (t == 60) mc.setScreen(null);
		if (t == 100) {
			huds(false);
			ModuleManager.byId("music").setEnabled(true);
			press(Keyboard.KEY_J);
		}
		if (t == 110) {
			DevShots189.note("J, modül açık: " + screen(mc));
			mc.setScreen(null);
			ModuleManager.byId("music").setEnabled(false);
			press(Keyboard.KEY_J);
		}
		if (t == 120) {
			DevShots189.note("J, modül kapalı: " + screen(mc));
			press(Keyboard.KEY_J);
		}
		if (t == 130) {
			DevShots189.note("J ikinci kez: " + screen(mc));
			mc.setScreen(null);
		}
		for (int i = 0; i < 2; i++) {
			int base = 600 + i * 400;
			if (t == base) huds(false);
			if (t == base + 20) begin();
			if (t == base + 180) end("HUD kapalı");
			if (t == base + 200) huds(true);
			if (t == base + 220) begin();
			if (t == base + 380) end("HUD açık");
		}
		if (t == 1410) modules();
		if (t == 1420) DevShots189.shot(mc, "40-bench");
		String[] scenes = { "12 chunk, guzel", "8 chunk, guzel", "12 chunk, hizli", "8 chunk, hizli", "8 hizli + 250 varlik", "8 hizli + 250 duvar arkasi" };
		for (int i = 0; i < scenes.length; i++) {
			int base = 1440 + i * 360;
			if (t == base) scene(mc, i);
			if (t == base + 200) begin();
			if (t == base + 200 && i >= 3) sampler = new Sampler();
			if (t == base + 340) {
				end(scenes[i]);
				if (sampler != null) sampler.finish(scenes[i]);
				sampler = null;
				DevShots189.shot(mc, "41-scene-" + i);
			}
		}
		// Hızlı uçuş: sürekli yeni chunk yüklenir ve derlenir (sunucuda ışınlanma ve koşma gibi).
		int fly = 1440 + scenes.length * 360;
		if (t >= fly && t < fly + 1300) {
			int part = (t - fly) / 650, at = (t - fly) % 650;
			if (at == 0) {
				mc.options.viewDistance = part == 0 ? 12 : 8;
				mc.options.fancyGraphics = part == 0;
				mc.worldRenderer.reload();
				mc.player.abilities.flying = true;
				mc.player.updatePosition(part * 4000, 120, 3000);
			}
			if (at > 100) mc.player.updatePosition(mc.player.x, 120, mc.player.z + 1.5);
			if (at == 150) begin();
			if (at == 640) end(part == 0 ? "ucus, 12 guzel" : "ucus, 8 hizli");
		}
		if (t == fly + 1310) mc.scheduleStop();
	}

	private static Sampler sampler;
	private static int spawned;

	private static void scene(MinecraftClient mc, int i) {
		mc.options.viewDistance = i == 0 || i == 2 ? 12 : 8;
		mc.options.fancyGraphics = i < 2;
		mc.worldRenderer.reload();
		if (i < 4) return;
		double x = mc.player.x, y = mc.player.y, z = mc.player.z;
		mc.player.yaw = mc.player.prevYaw = 0;
		mc.player.pitch = mc.player.prevPitch = 0;
		if (i == 4) for (int n = 0; n < 250; n++) {
			net.minecraft.entity.LivingEntity e = n % 2 == 0 ? new net.minecraft.entity.decoration.ArmorStandEntity(mc.world) : new net.minecraft.entity.mob.ZombieEntity(mc.world);
			e.refreshPositionAndAngles(x - 12 + n % 25, y, z + 8 + n / 25 * 2, 180, 0);
			e.setCustomName("Varlik " + n);
			e.setCustomNameVisible(true);
			//#if MC < 1.12
			for (int slot = 0; slot < 4; slot++) e.setArmorSlot(slot + 1, new net.minecraft.item.ItemStack(new net.minecraft.item.Item[] {
				net.minecraft.item.Items.DIAMOND_BOOTS, net.minecraft.item.Items.DIAMOND_LEGGINGS, net.minecraft.item.Items.DIAMOND_CHESTPLATE, net.minecraft.item.Items.DIAMOND_HELMET }[slot]));
			//#endif
			mc.world.addEntity(-1000 - n, e);
			spawned++;
		}
		if (i == 5) for (int a = -40; a <= 40; a++) for (int b = -6; b < 30; b++)
			mc.world.setBlockState(new net.minecraft.util.math.BlockPos(x + a, y + b, z + 5), net.minecraft.block.Blocks.STONE.getDefaultState());
	}

	/** Oyun iş parçacığını 4 ms'de bir örnekler; en çok süre geçen yöntemleri yazar. */
	private static final class Sampler extends Thread {
		private final Thread target = Thread.currentThread();
		private final java.util.Map<String, Integer> top = new java.util.HashMap<>(), any = new java.util.HashMap<>();
		private volatile boolean stop;
		private int n;

		Sampler() {
			setDaemon(true);
			start();
		}

		@Override public void run() {
			while (!stop) {
				StackTraceElement[] st = target.getStackTrace();
				if (st.length > 0) {
					n++;
					top.merge(st[0].getClassName() + "." + st[0].getMethodName(), 1, Integer::sum);
					Set<String> seen = new HashSet<>();
					for (StackTraceElement e : st) if (seen.add(e.getClassName() + "." + e.getMethodName())) any.merge(e.getClassName() + "." + e.getMethodName(), 1, Integer::sum);
				}
				try {
					Thread.sleep(4);
				} catch (InterruptedException e) {
					return;
				}
			}
		}

		void finish(String name) {
			stop = true;
			for (java.util.Map<String, Integer> m : Arrays.asList(top, any)) {
				DevShots189.note("-- " + name + (m == top ? " (dogrudan)" : " (toplam)"));
				m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(m == top ? 14 : 45)
					.forEach(e -> DevShots189.note(String.format("   %5.1f%% %s", 100.0 * e.getValue() / Math.max(1, n), e.getKey())));
			}
		}
	}

	/** Her HUD modülünün tek başına çizim süresi (işlemci). */
	private static void modules() {
		for (Module m : ModuleManager.all()) {
			if (!(m instanceof HudModule) || !m.isEnabled()) continue;
			org.lwjgl.opengl.GL11.glFinish();
			long from = System.nanoTime();
			Gfx189.INSTANCE.drawFixed(() -> {
				for (int i = 0; i < 200; i++) ((HudModule) m).render(Gfx189.INSTANCE, false);
			});
			org.lwjgl.opengl.GL11.glFinish();
			DevShots189.note(String.format("  %-14s %6.1f us", m.id, (System.nanoTime() - from) / 200e3));
		}
	}
}
