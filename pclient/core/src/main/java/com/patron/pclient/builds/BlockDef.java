package com.patron.pclient.builds;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** Bir blok durumu, metin olarak: ad ("oak_stairs"; ad alanı yalnızca "minecraft" değilse yazılır) ve özellikler. Değişmez. */
public final class BlockDef {
	public static final BlockDef AIR = new BlockDef("air", Collections.<String, String>emptyMap());

	public final String name;
	public final Map<String, String> props;

	public BlockDef(String name, Map<String, String> props) {
		this.name = name.startsWith("minecraft:") ? name.substring(10) : name;
		this.props = props.isEmpty() ? Collections.<String, String>emptyMap() : Collections.unmodifiableMap(new TreeMap<>(props));
	}

	/** "minecraft:oak_stairs[facing=east,half=top]" → blok. */
	public static BlockDef parse(String text) {
		int open = text.indexOf('[');
		if (open < 0) return new BlockDef(text.trim(), Collections.<String, String>emptyMap());
		Map<String, String> props = new TreeMap<>();
		int end = text.lastIndexOf(']');
		for (String p : text.substring(open + 1, end < open ? text.length() : end).split(",")) {
			int eq = p.indexOf('=');
			if (eq > 0) props.put(p.substring(0, eq).trim(), p.substring(eq + 1).trim());
		}
		return new BlockDef(text.substring(0, open).trim(), props);
	}

	public String id() { return name.indexOf(':') < 0 ? "minecraft:" + name : name; }

	public String get(String key) { return props.get(key); }

	public BlockDef with(String key, String value) {
		Map<String, String> p = new TreeMap<>(props);
		p.put(key, value);
		return new BlockDef(name, p);
	}

	public BlockDef named(String other) { return new BlockDef(other, props); }

	/** Yapıda yer kaplamayan ya da oyuncuya ait olmayan bloklar: boş sayılır. */
	public boolean empty() {
		switch (name) {
			case "air": case "cave_air": case "void_air": case "structure_void": case "structure_block": case "jigsaw": case "barrier": case "light":
			case "command_block": case "chain_command_block": case "repeating_command_block": case "moving_piston": case "test_block": case "test_instance_block":
				return true;
			default:
				return false;
		}
	}

	@Override public boolean equals(Object o) { return o instanceof BlockDef && ((BlockDef) o).name.equals(name) && ((BlockDef) o).props.equals(props); }

	@Override public int hashCode() { return name.hashCode() * 31 + props.hashCode(); }

	@Override public String toString() {
		if (props.isEmpty()) return name;
		StringBuilder s = new StringBuilder(name);
		char sep = '[';
		for (Map.Entry<String, String> e : props.entrySet()) {
			s.append(sep).append(e.getKey()).append('=').append(e.getValue());
			sep = ',';
		}
		return s.append(']').toString();
	}
}
