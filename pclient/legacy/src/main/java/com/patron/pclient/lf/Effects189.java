package com.patron.pclient.lf;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/** 1.8.9 etkileri sayı kimlikli; çekirdek "minecraft:speed" gibi adlarla çalışır. */
final class Effects189 {
	private static Map<Integer, String> names;

	private Effects189() {}

	/** "minecraft:speed" ya da "speed" → etki; bilinmiyorsa null. */
	static StatusEffect byId(String id) {
		if (id == null) return null;
		return StatusEffect.get(id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id);
	}

	/** Etkinin çekirdekteki adı ("minecraft:speed"). */
	static synchronized String name(StatusEffect effect) {
		if (names == null) {
			names = new HashMap<>();
			for (Identifier id : StatusEffect.method_10923()) {
				StatusEffect e = StatusEffect.get(id.toString());
				if (e != null) names.put(e.id, id.getNamespace() + ":" + id.getPath());
			}
		}
		String name = names.get(effect.id);
		return name != null ? name : "minecraft:effect_" + effect.id;
	}
}
