package com.patron.pclient.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;

/** Klavye tuşu (çekirdeğin SDL scancode değeri, bkz. Keys; GLFW/LWJGL 2 kullanan sürüm katmanları çevirir). */
public final class KeySetting extends Setting<Integer> {
	public KeySetting(String id, String labelKey, int fallback) { super(id, labelKey, fallback); }

	public boolean isDown() { return value != Keys.UNKNOWN && Platform.game().isKeyDown(value); }

	public String display() { return Platform.game().keyName(value); }

	@Override public JsonElement save() { return new JsonPrimitive(value); }

	@Override public void load(JsonElement e) {
		if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) value = e.getAsInt();
	}
}
