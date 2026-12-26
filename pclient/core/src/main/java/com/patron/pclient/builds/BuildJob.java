package com.patron.pclient.builds;

import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.WorldPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Yapıyı oyuncunun kendi dünyasına koyma ve geri alma. Sunucu iş parçacığında küçük dilimlerle çalışır: önce eski bloklar okunur,
 * diske yazılır, ancak ondan sonra yeni bloklar konur. Komşu bloklar etkilenmez, eşya düşmez, su akmaz.
 */
final class BuildJob {
	enum Step { READ, SAVE, PUT, LIGHT, DONE, FAILED }

	/** Sunucunun bir tikinden (50 ms) alınan en uzun dilim. */
	private static final long SLICE = 38_000_000;

	/** Bütün alanın saklandığı en büyük hacim. */
	private static final int BOX = 6_000_000;

	final String name;
	final boolean undo;
	private final WorldPort port;
	private final Object level;
	private final Path dir;
	/** Kurulan yapı; geri almada null. */
	private final Ghost ghost;
	private final int ox, oy, oz;
	/** Yapı çalışınca blok iter (piston): alanda dokunulmayan yerler de saklanır ki geri alınca itilen blok kalmasın. */
	private final boolean moves;
	private WorldPort.Relight light;
	private Undo.Cells cells;
	/** Konacak blok durumları, hücre sırasıyla. */
	private Object[] next = new Object[1024];
	private int cursor;
	private volatile Step step;
	private volatile float part;
	private volatile boolean busy, cancelled;
	/** Bitince: geri almak için kayıt (geri almada null). */
	volatile Undo.Info saved;

	private BuildJob(WorldPort port, Object level, Path dir, String name, Ghost ghost, Step first) {
		this.port = port;
		this.level = level;
		this.dir = dir;
		this.name = name;
		this.ghost = ghost;
		undo = ghost == null;
		ox = undo ? 0 : ghost.x;
		oy = undo ? 0 : ghost.y;
		oz = undo ? 0 : ghost.z;
		moves = !undo && moves(ghost) && (long) ghost.build.sx * ghost.build.sy * ghost.build.sz <= BOX;
		step = first;
	}

	private static boolean moves(Ghost g) {
		for (int i = 1; i < g.defs.length; i++) if (g.states[i] != null && g.defs[i].name.endsWith("piston")) return true;
		return false;
	}

	static BuildJob build(WorldPort port, Object level, Path dir, String name, Ghost ghost) {
		BuildJob j = new BuildJob(port, level, dir, name, ghost, Step.READ);
		j.cells = new Undo.Cells();
		return j;
	}

	static BuildJob undo(final WorldPort port, Object level, final Undo.Info info) {
		final BuildJob j = new BuildJob(port, level, null, info.name, null, Step.SAVE);
		j.saved = info;
		Async.io(() -> Undo.read(info.file)).whenComplete((cells, failure) -> {
			if (failure != null) j.fail(failure);
			else {
				j.cells = cells;
				j.next = new Object[Math.max(1, cells.words.size())];
				for (int i = 0; i < cells.words.size(); i++) j.next[i] = port.read(cells.words.get(i));
				j.step = Step.PUT;
			}
		});
		return j;
	}

	Step step() { return step; }

	/** 0–1 arası ilerleme. */
	float part() {
		switch (step) {
			case DONE: return 1;
			case LIGHT: return 0.6f + part * 0.4f;
			case PUT: return undo ? part * 0.6f : 0.35f + part * 0.25f;
			default: return undo ? 0 : step == Step.READ ? part * 0.3f : 0.3f;
		}
	}

	/** Dünyadan çıkılırken: kalan bloklara dokunulmaz; kayıt diskte durduğu için geri alınabilir. */
	void cancel() { cancelled = true; }

	/** Her istemci tikinde: sunucu bir önceki dilimi bitirdiyse yenisini ister. */
	void tick() {
		if (busy || cancelled || step != Step.READ && step != Step.PUT && step != Step.LIGHT) return;
		busy = true;
		port.server(() -> {
			try {
				if (cancelled) return;
				if (step == Step.READ) read();
				else if (step == Step.PUT) put();
				else if (step == Step.LIGHT) light();
			} catch (IOException | RuntimeException e) {
				fail(e);
			} finally {
				busy = false;
			}
		});
	}

	private void fail(Throwable e) {
		Platform.log().error("Yapı {}: {}", undo ? "geri alınamadı" : "kurulamadı", name, e);
		step = Step.FAILED;
	}

	/** Konacak her hücrenin eski halini toplar; zaten doğru olanlara dokunulmaz. */
	private void read() throws IOException {
		Blueprint b = ghost.build;
		long end = System.nanoTime() + SLICE;
		int volume = b.sx * b.sy * b.sz;
		Object air = port.state(BlockDef.AIR);
		for (; cursor < volume; cursor++) {
			if ((cursor & 127) == 127 && System.nanoTime() > end) {
				part = cursor / (float) volume;
				return;
			}
			// Sütun sütun: komşu hücreler aynı bölgede kalır.
			int y = cursor % b.sy, x = cursor / b.sy % b.sx, z = cursor / b.sy / b.sx, want = b.get(x, y, z);
			Object put = want != 0 ? ghost.states[want] : b.inside(x, y, z) ? air : null;
			if (put == null && !moves) continue;
			int wx = ox + x, wy = oy + y, wz = oz + z;
			Object old = port.at(level, wx, wy, wz);
			if (old == null || old == put && !moves) continue;
			if (cells.count == next.length) next = Arrays.copyOf(next, next.length * 2);
			next[cells.count] = put;
			cells.add(wx, wy, wz, cells.word(port.write(old)), port.contents(level, wx, wy, wz));
		}
		step = Step.SAVE;
		final long time = System.currentTimeMillis();
		Async.io(() -> Undo.write(dir, name, cells, time)).whenComplete((info, failure) -> {
			if (failure != null) {
				fail(failure);
				return;
			}
			saved = info;
			cursor = 0;
			part = 0;
			step = Step.PUT;
		});
	}

	private void put() throws IOException {
		long end = System.nanoTime() + SLICE;
		for (; cursor < cells.count; cursor++) {
			if ((cursor & 127) == 127 && System.nanoTime() > end) {
				part = cursor / (float) cells.count;
				return;
			}
			// Kurarken her sütun tepeden, geri alırken alttan: güneş ışığı sütun başına bir kez hesaplanır.
			int i = undo ? cursor : cells.count - 1 - cursor;
			Object state = undo ? next[cells.block[i]] : next[i];
			if (state != null) port.put(level, cells.x[i], cells.y[i], cells.z[i], state, undo ? cells.contents.get(i) : null);
		}
		light = port.relight(level, box());
		part = 0;
		if (light == null) done();
		else step = Step.LIGHT;
	}

	private void light() throws IOException {
		boolean end = light.step(System.nanoTime() + SLICE);
		part = light.part();
		if (end) done();
	}

	private void done() throws IOException {
		if (undo) Files.deleteIfExists(saved.file);
		step = Step.DONE;
	}

	private int[] box() {
		int[] b = { Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE };
		for (int i = 0; i < cells.count; i++) {
			int[] at = { cells.x[i], cells.y[i], cells.z[i] };
			for (int a = 0; a < 3; a++) {
				b[a] = Math.min(b[a], at[a]);
				b[a + 3] = Math.max(b[a + 3], at[a] + 1);
			}
		}
		return b;
	}
}
