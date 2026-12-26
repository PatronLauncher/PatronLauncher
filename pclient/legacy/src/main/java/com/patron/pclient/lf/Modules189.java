package com.patron.pclient.lf;

import com.patron.pclient.module.Module;
import com.patron.pclient.modules.*;

import java.util.ArrayList;
import java.util.List;

/** Minecraft 1.8.9 ve 1.12.2'de kullanılan modüller: diğer sürümlerle aynı liste ve sıra. */
public final class Modules189 {
	private Modules189() {}

	public static List<Module> create() {
		List<Module> out = new ArrayList<>();
		// HUD
		out.add(new KeystrokesModule());
		out.add(new CoordinatesModule());
		out.add(new FpsModule());
		out.add(new CpsModule());
		out.add(new PingModule());
		out.add(new ArmorModule());
		out.add(new EffectsModule());
		out.add(new ClockModule());
		out.add(new SpeedModule());
		out.add(new MinimapModule().fresh());
		out.add(new DirectionModule().fresh());
		out.add(new WorldInfoModules.TargetInfo().fresh());
		out.add(new WorldInfoModules.ItemCounter().fresh());
		out.add(new InfoModules.Combo().fresh());
		out.add(new InfoModules.Reach().fresh());
		out.add(new InfoModules.Saturation().fresh());
		out.add(new InfoModules.Day().fresh());
		out.add(new InfoModules.Playtime().fresh());
		out.add(new InfoModules.Stopwatch().fresh());
		out.add(new InfoModules.Memory().fresh());
		out.add(new WorldInfoModules.Packs().fresh());
		out.add(new ExtraHudModules.Light().fresh());
		out.add(new ExtraHudModules.Rotation().fresh());
		out.add(new ExtraHudModules.WorldTime().fresh());
		out.add(new ExtraHudModules.HeldItem().fresh());
		out.add(new ExtraHudModules.Session().fresh());
		out.add(new ExtraHudModules.Mount().fresh());
		out.add(new ExtraHudModules.TntTimer().fresh());
		out.add(new ExtraHudModules.DurabilityWarning().fresh());
		out.add(new ExtraHudModules.LowHealth().fresh());
		out.add(new MusicModule().fresh());
		// Sunucu
		out.add(new InfoModules.ServerAddress().fresh());
		out.add(new ExtraHudModules.Players().fresh());
		out.add(new AutoTextModule().fresh());
		out.add(new VisualModules.ChatTweaks().fresh());
		out.add(new InterfaceModules.ChatPlus().fresh());
		out.add(new InterfaceModules.TabPing().fresh());
		out.add(new com.patron.pclient.modules.PClientBadge().fresh());
		// Mekanik
		out.add(new ToggleSprintModule());
		out.add(new ZoomModule());
		out.add(new CameraModules.Freelook().fresh());
		out.add(new CameraModules.Snaplook().fresh());
		out.add(new WaypointsModule().fresh());
		// Görsel
		out.add(new FullbrightModule());
		out.add(new VisualModules.Crosshair().fresh());
		out.add(new VisualModules.NoHurtCam().fresh());
		out.add(new VisualModules.LowFire().fresh());
		out.add(new VisualModules.Hitboxes().fresh());
		out.add(new VisualModules.ChunkBorders().fresh());
		out.add(new VisualModules.ClearWeather().fresh());
		out.add(new InterfaceModules.Scoreboard().fresh());
		out.add(new InterfaceModules.BossBar().fresh());
		out.add(new InterfaceModules.ScreenEffects().fresh());
		out.add(new InterfaceModules.HideToasts().fresh());
		out.add(new InterfaceModules.OwnName().fresh());
		out.add(new InterfaceModules.BlockOutline().fresh());
		out.add(new InterfaceModules.HitColor().fresh());
		out.add(new InterfaceModules.HandView().fresh());
		// Performans
		out.add(new PerformanceModules.FpsBoost().withWallCulling().fresh());
		out.add(new PerformanceModules.Particles().fresh());
		// Geliştirme aşamasındakiler
		out.add(new BuildsModule().fresh());
		out.add(new com.patron.pclient.modules.BuildMaterialsModule().fresh());
		out.add(new SoonModule("replay", "rewind", false));
		out.add(new com.patron.pclient.modules.CosmeticsModule());
		return out;
	}
}
