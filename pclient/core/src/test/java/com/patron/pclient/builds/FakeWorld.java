package com.patron.pclient.builds;

import com.patron.pclient.platform.WorldPort;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Bellekte dünya: durumlar BlockDef'in kendisidir (aynı blok aynı nesne), zemin y = 63. */
public final class FakeWorld implements WorldPort {
	private final Map<BlockDef, BlockDef> states = new HashMap<>();
	public final Map<String, BlockDef> blocks = new TreeMap<>();
	public final Map<String, byte[]> inside = new TreeMap<>();
	public final List<String> missing = new ArrayList<>();
	public int carried, puts, swings;
	public boolean creative;
	/** Kolay yerleştirmeyle konan bloklar "x y z ad" ve envanterden eksilip eksilmediği. */
	public final List<String> placed = new ArrayList<>();

	private static String key(int x, int y, int z) { return x + " " + y + " " + z; }

	public BlockDef def(String text) { return (BlockDef) state(BlockDef.parse(text)); }

	public void set(int x, int y, int z, String text) { blocks.put(key(x, y, z), def(text)); }

	@Override public boolean has(String name) { return !missing.contains(name); }
	@Override public Object state(BlockDef def) { return states.computeIfAbsent(def, d -> d); }
	@Override public Object mesh(Ghost ghost, int x, int y, int z) { return "m"; }
	@Override public Object boxes(List<Boxes.Box> boxes) { return "b"; }
	@Override public void free(Object mesh) {}
	@Override public Object models() { return this; }
	@Override public Object block(int x, int y, int z) {
		BlockDef d = blocks.get(key(x, y, z));
		return d != null ? d : def(y <= 63 ? "dirt" : "air");
	}
	@Override public boolean open(Object state) { return ((BlockDef) state).name.equals("air"); }
	@Override public BlockDef describe(Object state) { return (BlockDef) state; }
	@Override public int bottom() { return 0; }
	@Override public int top() { return 256; }
	@Override public int carried(Object stack) { return carried; }
	@Override public void turn(double dx, double dy) {}
	@Override public Object level() { return this; }
	@Override public void server(Runnable job) { job.run(); }
	@Override public Object at(Object level, int x, int y, int z) { return y < 0 || y >= 256 ? null : block(x, y, z); }
	@Override public byte[] contents(Object level, int x, int y, int z) { return inside.get(key(x, y, z)); }
	@Override public void put(Object level, int x, int y, int z, Object state, byte[] contents) {
		puts++;
		String k = key(x, y, z);
		if (state == def(y <= 63 ? "dirt" : "air")) blocks.remove(k);
		else blocks.put(k, (BlockDef) state);
		if (contents == null) inside.remove(k);
		else inside.put(k, contents);
	}

	@Override public boolean creative() { return creative; }
	@Override public void swing() { swings++; }
	/** Eldeki blok (null: elde blok yok); kendiliğinden ele alınan eşyalar ve sunucuya giden koyma istekleri. */
	public BlockDef held;
	public final List<Object> picked = new ArrayList<>();
	public final List<String> used = new ArrayList<>();
	@Override public boolean pick(Object stack) {
		picked.add(stack);
		return carried > 0 || creative;
	}
	@Override public boolean holdsBlock() { return held != null; }
	@Override public BlockDef heldBlock() { return held; }
	@Override public void useOn(int x, int y, int z, int face, double hy) { used.add(key(x, y, z) + " " + face); }
	@Override public void place(Object level, int x, int y, int z, Object state, Object stack, boolean consume) {
		placed.add(key(x, y, z) + " " + ((BlockDef) state).name + (consume ? " -1" : ""));
		put(level, x, y, z, state, null);
	}

	/** Bütün dünya, karşılaştırmak için. */
	public String copy() {
		StringBuilder s = new StringBuilder(blocks.toString());
		for (Map.Entry<String, byte[]> e : inside.entrySet()) s.append(e.getKey()).append(java.util.Arrays.toString(e.getValue()));
		return s.toString();
	}
}
