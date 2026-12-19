package com.patron.pclient.modules;

import com.patron.pclient.cosmetics.Cosmetics;
import com.patron.pclient.cosmetics.Emotes;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.BoolSetting;
import com.patron.pclient.module.setting.KeySetting;
import com.patron.pclient.platform.Keys;

/** PatronLauncher kozmetikleri (pelerin, kanat, şapka…) oyuncuların üstünde görünür. Yalnızca PClient'ta görünürler. */
public final class CosmeticsModule extends Module {
	private static final int SYNC_TICKS = 20;

	public final BoolSetting others = add(new BoolSetting("others", "setting.cosmetics.others", true));
	public final BoolSetting auras = add(new BoolSetting("auras", "setting.cosmetics.auras", true));
	public final BoolSetting pets = add(new BoolSetting("pets", "setting.cosmetics.pets", true));
	public final BoolSetting emotes = add(new BoolSetting("emotes", "setting.cosmetics.emotes", true));
	public final BoolSetting emoteCamera = add(new BoolSetting("emoteCamera", "setting.cosmetics.emoteCamera", true));
	public final KeySetting emoteKey = add(new KeySetting("emoteKey", "setting.cosmetics.emoteKey", Keys.B));
	private int ticks;

	public CosmeticsModule() { super("cosmetics", Category.VISUAL, "shirt", true); }

	/** Oyuncunun (self: kendisinin) kozmetikleri çizilsin mi: modül açık; başkalarınınki ayrıca kapatılabilir. */
	public static boolean shows(boolean self) {
		CosmeticsModule m = ModuleManager.get(CosmeticsModule.class);
		return m != null && m.isEnabled() && (self || m.others.on());
	}

	public static boolean showsAuras() {
		CosmeticsModule m = ModuleManager.get(CosmeticsModule.class);
		return m != null && m.auras.on();
	}

	public static boolean showsPets() {
		CosmeticsModule m = ModuleManager.get(CosmeticsModule.class);
		return m != null && m.pets.on();
	}

	/** Emote'lar oynasın mı; başkalarınınki diğer kozmetikleri gibi ayrıca kapatılabilir. */
	public static boolean showsEmotes(boolean self) {
		CosmeticsModule m = ModuleManager.get(CosmeticsModule.class);
		return shows(self) && m.emotes.on();
	}

	/** Birinci kişide emote başlayınca kamera oyuncuyu önden göstersin mi. */
	public static boolean emoteCamera() { return ModuleManager.get(CosmeticsModule.class).emoteCamera.on(); }

	/** Emote çarkının tuşu bu mu (modül ya da emote'lar kapalıysa hiçbir tuş değil). */
	public static boolean opensWheel(int key) {
		CosmeticsModule m = ModuleManager.get(CosmeticsModule.class);
		return m != null && showsEmotes(true) && key == m.emoteKey.get();
	}

	@Override public void tick() {
		Emotes.tick();
		if (ticks++ % SYNC_TICKS == 0) Cosmetics.sync();
	}

	@Override protected void onDisable() { Cosmetics.clear(); }
}
