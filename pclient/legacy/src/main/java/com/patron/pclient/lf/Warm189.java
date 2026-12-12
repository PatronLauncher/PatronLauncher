package com.patron.pclient.lf;

import com.patron.pclient.platform.WarmStart;
import java.awt.Canvas;
import java.awt.Frame;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.SoundCategory;
import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;

/**
 * Hazır bekleyen oyun (LWJGL 2): LWJGL 2 pencereyi oluşturur oluşturmaz gösterir ve öne getirir, gizli oluşturma
 * seçeneği yoktur. Bu yüzden pencere hiç gösterilmeyen bir AWT çerçevesinin içinde (alt pencere olarak) oluşturulur;
 * görünmez ve odak çalmaz. Gösterilirken {@code Display.setParent(null)} pencereyi normal pencere olarak yeniden
 * oluşturur (OpenGL içeriği korunur), öne getirir; tam ekran isteniyorsa o zaman uygulanır.
 */
public final class Warm189 {
	private static Frame frame;

	private Warm189() {}

	/** Pencere oluşturulmadan hemen önce (Minecraft'ın pencere kurulum metodunun başında). */
	public static void beforeCreate() {
		if (!WarmStart.hidden()) return;
		try {
			DisplayMode mode = Display.getDisplayMode();
			Canvas canvas = new Canvas();
			canvas.setSize(mode.getWidth(), mode.getHeight());
			frame = new Frame();
			frame.add(canvas);
			frame.pack();
			Display.setParent(canvas);
		} catch (Throwable e) {
			// Gizlenemezse oyun normal açılır (görünür hazır bekler); açılış bozulmasın.
			PClientLegacy.LOG.warn("Gizli pencere hazırlanamadı: {}", e.toString());
			dispose();
		}
	}

	/** Launcher "Oyna" dedi: pencere gösterilir (oyun iş parçacığında). */
	public static void show() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (frame != null) {
			try {
				Display.setParent(null);
			} catch (LWJGLException e) {
				PClientLegacy.LOG.warn("Pencere gösterilemedi: {}", e.toString());
			}
			dispose();
		}
		// Gizliyken ertelenen tam ekran.
		if (mc.options.fullscreen && !mc.isFullscreen()) mc.toggleFullscreen();
		// Gizliyken çalmaya başlayan sesler sessiz hesaplandı: düzeyler yeniden uygulanır.
		for (SoundCategory category : SoundCategory.values()) {
			mc.getSoundManager().updateSoundVolume(category, mc.options.getSoundVolume(category));
		}
	}

	private static void dispose() {
		if (frame != null) frame.dispose();
		frame = null;
	}
}
