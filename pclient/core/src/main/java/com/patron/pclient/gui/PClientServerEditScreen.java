package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.ServerEntry;
import java.util.function.Consumer;

/** Sunucu ekleme, düzenleme ve doğrudan bağlanma formu (PClient tasarımı). */
public final class PClientServerEditScreen extends PcScreen {
	private enum Kind { ADD, EDIT, DIRECT }

	private final Kind kind;
	private final ServerEntry target;
	private final Consumer<ServerEntry> done;
	private final PcTextField name = new PcTextField(48, L.t("servers.nameHint"));
	private final PcTextField address = new PcTextField(128, "play.example.com");
	private String error;

	private PClientServerEditScreen(ScreenRef parent, Kind kind, ServerEntry target, Consumer<ServerEntry> done) {
		super("title.servers", parent);
		this.kind = kind;
		this.target = target;
		this.done = done;
		if (target != null) {
			name.set(target.name());
			address.set(target.address());
		}
		address.allow(c -> c != ' ');
		name.onSubmit(this::save);
		address.onSubmit(this::save);
	}

	public static PClientServerEditScreen add(ScreenRef parent, Consumer<ServerEntry> added) {
		return new PClientServerEditScreen(parent, Kind.ADD, null, added);
	}

	public static PClientServerEditScreen edit(ScreenRef parent, ServerEntry data, final Runnable saved) {
		return new PClientServerEditScreen(parent, Kind.EDIT, data, d -> saved.run());
	}

	public static PClientServerEditScreen direct(ScreenRef parent, Consumer<ServerEntry> join) {
		return new PClientServerEditScreen(parent, Kind.DIRECT, null, join);
	}

	@Override protected String dock() { return null; }

	@Override protected void init() {
		if (!isFocused(address)) focus(kind == Kind.DIRECT ? address : name);
	}

	@Override protected void draw(Gfx g, int mx, int my) {
		String title = L.up(kind == Kind.ADD ? "servers.addTitle" : kind == Kind.EDIT ? "servers.editTitle" : "servers.direct");
		frame(g, 340, kind == Kind.DIRECT ? 130 : 170, title);
		int x1 = fx + 16, x2 = fx + fw - 16, y = fy + FRAME_HEADER + 12;
		if (kind != Kind.DIRECT) {
			Theme.spaced(g, L.up("servers.name"), x1, y, Theme.FAINT, 1);
			y += 11;
			textField(g, x1, y, x2, y + 18, name);
			y += 26;
		}
		Theme.spaced(g, L.up("servers.address"), x1, y, Theme.FAINT, 1);
		y += 11;
		textField(g, x1, y, x2, y + 18, address);

		int by = fy + fh - 32;
		g.fill(fx + 1, by - 6, fx + fw - 1, by - 5, Theme.LINE);
		boolean valid = Platform.game().isValidAddress(address.value().trim());
		String ok = L.up(kind == Kind.DIRECT ? "servers.join" : "common.save");
		button(g, x2 - 110, by, x2, by + 22, ok, Style.PRIMARY, valid ? this::save : null);
		button(g, x2 - 196, by, x2 - 116, by + 22, L.up("common.cancel"), Style.GHOST, this::onClose);
		if (error != null) g.text(Theme.ellipsize(error, x2 - 206 - x1), x1, by + 7, 0xFFE5484D, false);
	}

	private void save() {
		String ip = address.value().trim();
		if (!Platform.game().isValidAddress(ip)) {
			error = L.t("servers.badAddress");
			return;
		}
		String n = name.value().trim().isEmpty() ? L.t("servers.defaultName") : name.value().trim();
		if (kind == Kind.ADD) {
			open(parent);
			done.accept(Platform.game().newServer(n, ip));
		} else if (kind == Kind.EDIT) {
			target.set(n, ip);
			open(parent);
			done.accept(target);
		} else done.accept(Platform.game().newServer(L.t("servers.defaultName"), ip));
	}
}
