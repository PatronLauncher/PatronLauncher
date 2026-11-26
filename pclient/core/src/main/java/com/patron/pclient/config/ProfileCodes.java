package com.patron.pclient.config;

import com.patron.pclient.platform.Http;
import com.patron.pclient.util.Lists;
import com.patron.pclient.util.Strings;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.Setting;
import com.patron.pclient.module.setting.TextSetting;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Paylaşılabilir profil kodları ve hazır profiller. Kod yalnızca varsayılandan farklı değerleri taşır.
 * Metin ayarları (otomatik mesajlar) koda girmez ve koddan alınmaz: başkasının profili oyuncunun
 * ağzından sohbete ya da komut satırına bir şey yazdıramaz.
 */
public final class ProfileCodes {
	public static final String PREFIX = "PCLIENT1-";
	private static final int MAX_JSON = 256 * 1024;

	public static final class Preset {
		private final String name;
		private final String icon;
		private final List<String> modules;

		public Preset(String name, String icon, List<String> modules) {
			this.name = name;
			this.icon = icon;
			this.modules = modules;
		}

		public String name() { return name; }

		public String icon() { return icon; }

		public List<String> modules() { return modules; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Preset)) return false;
			Preset other = (Preset) o;
			return java.util.Objects.equals(name, other.name) && java.util.Objects.equals(icon, other.icon) && java.util.Objects.equals(modules, other.modules);
		}

		@Override public int hashCode() { return java.util.Objects.hash(name, icon, modules); }

		@Override public String toString() { return "Preset[" + "name=" + name + ", " + "icon=" + icon + ", " + "modules=" + modules + "]"; }
	}

	public static final List<Preset> PRESETS = Lists.of(
		new Preset("PvP", "sword", Lists.of("keystrokes", "cps", "fps", "ping", "armor", "effects", "combo", "reach", "target", "crosshair", "sprint", "hitcolor", "lowfire", "hurtcam", "fpsboost")),
		new Preset("UHC", "food", Lists.of("coords", "direction", "fps", "ping", "armor", "effects", "saturation", "lowhealth", "durawarn", "items", "minimap", "waypoints", "sprint", "zoom")),
		new Preset("SkyBlock", "bag", Lists.of("coords", "fps", "ping", "clock", "items", "helditem", "players", "chat", "chatplus", "scoreboard", "waypoints", "zoom", "sprint")),
		new Preset("Survival", "house", Lists.of("coords", "direction", "minimap", "waypoints", "fps", "day", "worldtime", "armor", "effects", "durawarn", "zoom", "fullbright", "sprint")));

	private ProfileCodes() {}

	public static String iconOf(String profile) {
		for (Preset p : PRESETS) if (p.name.equals(profile)) return p.icon;
		return "user";
	}

	/** Bir profilin modül kaydını en kısa koda çevirir. */
	public static String encode(String name, JsonObject modules) {
		JsonObject out = new JsonObject();
		for (Module m : ModuleManager.all()) {
			JsonObject o = modules.get(m.id) instanceof JsonObject ? (JsonObject) modules.get(m.id) : null;
			if (!m.isAvailable() || o == null) continue;
			JsonObject d = new JsonObject();
			JsonElement e = o.get("enabled") instanceof JsonElement ? (JsonElement) o.get("enabled") : null;
			if (e != null && e.isJsonPrimitive() && e.getAsBoolean() != m.enabledByDefault()) d.add("enabled", e);
			HudModule h = m instanceof HudModule ? (HudModule) m : null;
			if (h != null) {
				if (o.has("x") && Math.abs(o.get("x").getAsDouble() - h.defaultX()) > 1e-4) d.addProperty("x", round(o.get("x").getAsDouble()));
				if (o.has("y") && Math.abs(o.get("y").getAsDouble() - h.defaultY()) > 1e-4) d.addProperty("y", round(o.get("y").getAsDouble()));
			}
			JsonObject saved = o.get("settings") instanceof JsonObject ? (JsonObject) o.get("settings") : null;
			if (saved != null) {
				JsonObject settings = new JsonObject();
				for (Setting<?> s : m.settings())
					if (!(s instanceof TextSetting) && saved.has(s.id) && !saved.get(s.id).equals(s.defaultJson())) settings.add(s.id, saved.get(s.id));
				if (!settings.entrySet().isEmpty()) d.add("settings", settings);
			}
			if (!d.entrySet().isEmpty()) out.add(m.id, d);
		}
		JsonObject root = new JsonObject();
		root.addProperty("name", name);
		root.add("modules", out);
		try {
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			try (GZIPOutputStream gz = new GZIPOutputStream(bytes)) {
				gz.write(root.toString().getBytes(StandardCharsets.UTF_8));
			}
			return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static double round(double v) { return Math.round(v * 10000) / 10000.0; }

	public static final class Decoded {
		private final String name;
		private final JsonObject modules;

		public Decoded(String name, JsonObject modules) {
			this.name = name;
			this.modules = modules;
		}

		public String name() { return name; }

		public JsonObject modules() { return modules; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Decoded)) return false;
			Decoded other = (Decoded) o;
			return java.util.Objects.equals(name, other.name) && java.util.Objects.equals(modules, other.modules);
		}

		@Override public int hashCode() { return java.util.Objects.hash(name, modules); }

		@Override public String toString() { return "Decoded[" + "name=" + name + ", " + "modules=" + modules + "]"; }
	}

	/** Kodu çözer ve yalnızca bilinen modül ve ayarları bırakır; geçersizse null. */
	public static Decoded decode(String text) {
		String code = text == null ? "" : Strings.strip(text);
		if (!code.startsWith(PREFIX)) return null;
		try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(code.substring(PREFIX.length()))))) {
			byte[] raw = Http.readUpTo(in, MAX_JSON + 1);
			if (raw.length > MAX_JSON) return null;
			JsonObject root = new JsonParser().parse(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
			JsonObject modules = root.get("modules") instanceof JsonObject ? (JsonObject) root.get("modules") : null;
			if (modules == null || !root.get("name").isJsonPrimitive()) return null;
			JsonObject clean = new JsonObject();
			for (Module m : ModuleManager.all()) {
				JsonObject o = modules.get(m.id) instanceof JsonObject ? (JsonObject) modules.get(m.id) : null;
				if (!m.isAvailable() || o == null) continue;
				JsonObject d = new JsonObject();
				for (String key : Lists.of("enabled", "x", "y")) if (o.has(key)) d.add(key, o.get(key));
				JsonObject saved = o.get("settings") instanceof JsonObject ? (JsonObject) o.get("settings") : null;
				if (saved != null) {
					JsonObject settings = new JsonObject();
					for (Setting<?> s : m.settings()) if (!(s instanceof TextSetting) && saved.has(s.id)) settings.add(s.id, saved.get(s.id));
					d.add("settings", settings);
				}
				clean.add(m.id, d);
			}
			return new Decoded(root.get("name").getAsString(), clean);
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}
}
