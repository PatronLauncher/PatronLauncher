package com.patron.pclient.lf;

import com.patron.pclient.L;
import com.patron.pclient.platform.Pinger;
import com.patron.pclient.platform.ServerBook;
import com.patron.pclient.platform.ServerEntry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.MultiplayerServerListPinger;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;

import java.lang.ref.WeakReference;
import java.net.UnknownHostException;
import java.util.Base64;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Minecraft 1.8.9 sunucu kayıtları: ServerInfo sarmalayıcısı, kayıtlı liste (servers.dat) ve ping'leyici. */
final class Servers189 {
	/** Minecraft 1.8.9'un ağ protokolü. */
	static final int PROTOCOL = 47;
	private static final Pattern PLAYERS = Pattern.compile("([0-9]+)/([0-9]+)");
	private static final Map<ServerInfo, WeakReference<Entry>> ENTRIES = new WeakHashMap<>();

	private Servers189() {}

	static synchronized Entry wrap(ServerInfo d) {
		WeakReference<Entry> ref = ENTRIES.get(d);
		Entry e = ref == null ? null : ref.get();
		if (e == null) ENTRIES.put(d, new WeakReference<>(e = new Entry(d)));
		return e;
	}

	static ServerInfo data(ServerEntry e) { return ((Entry) e).data; }

	/** § kodlarını siler. */
	static String plain(String s) { return s == null ? "" : s.replaceAll("§.", ""); }

	static final class Entry implements ServerEntry {
		final ServerInfo data;
		/** 1.8.9 kaydında durum alanı yok; ping'in kendi durumu burada tutulur. */
		volatile State state = State.INITIAL;
		volatile boolean failed;

		Entry(ServerInfo data) { this.data = data; }

		@Override public String name() { return data.name; }
		@Override public String address() { return data.address; }

		@Override public void set(String name, String address) {
			data.name = name;
			data.address = address;
		}

		@Override public State state() {
			if (state != State.PINGING) return state;
			if (failed) return State.UNREACHABLE;
			if (data.version != null && data.ping >= 0) return data.protocolVersion == PROTOCOL ? State.SUCCESSFUL : State.INCOMPATIBLE;
			// Ping'leyici bağlanamayınca açıklamayı koyu kırmızı "bağlanılamıyor" yapar, sürüm boş kalır.
			if (data.version == null && data.label != null && data.label.startsWith("§4")) return State.UNREACHABLE;
			return State.PINGING;
		}

		@Override public void resetPing() {
			state = State.INITIAL;
			failed = false;
		}

		@Override public long ping() { return data.ping; }

		private Matcher players() {
			Matcher m = PLAYERS.matcher(plain(data.playerCountLabel));
			return m.find() ? m : null;
		}

		@Override public boolean hasPlayers() { return players() != null; }

		@Override public int online() {
			Matcher m = players();
			return m == null ? 0 : Integer.parseInt(m.group(1));
		}

		@Override public int max() {
			Matcher m = players();
			return m == null ? 0 : Integer.parseInt(m.group(2));
		}

		@Override public Object motd() { return data.label == null ? "" : data.label; }
		@Override public String motdText() { return plain(data.label); }
		@Override public String version() { return data.version; }

		@Override public byte[] icon() {
			String b64 = data.getIcon();
			if (b64 == null) return null;
			try {
				return Base64.getDecoder().decode(b64);
			} catch (IllegalArgumentException e) {
				return null;
			}
		}
	}

	static final class Book implements ServerBook {
		private final ServerList list = new ServerList(MinecraftClient.getInstance());

		@Override public void load() { list.loadFile(); }
		@Override public void save() { list.saveFile(); }
		@Override public int size() { return list.size(); }
		@Override public ServerEntry get(int index) { return wrap(list.get(index)); }

		@Override public ServerEntry find(String address) {
			for (int i = 0; i < list.size(); i++)
				if (list.get(i).address.equalsIgnoreCase(address)) return wrap(list.get(i));
			return null;
		}

		@Override public void add(ServerEntry entry) { list.add(data(entry)); }

		@Override public void remove(ServerEntry entry) {
			ServerInfo d = data(entry);
			for (int i = 0; i < list.size(); i++)
				if (list.get(i) == d) {
					list.remove(i);
					return;
				}
		}
	}

	/** Ad çözümleme engelleyici olduğundan ping'ler ayrı iş parçacıklarında yapılır (vanilla gibi). */
	private static final ExecutorService PING_POOL = Executors.newFixedThreadPool(4, r -> {
		Thread t = new Thread(r, "PClient sunucu ping");
		t.setDaemon(true);
		return t;
	});

	static final class Ping implements Pinger {
		private final MultiplayerServerListPinger pinger = new MultiplayerServerListPinger();

		@Override public void ping(ServerEntry entry) {
			Entry e = (Entry) entry;
			if (e.state != ServerEntry.State.INITIAL) return;
			ServerInfo d = e.data;
			e.state = ServerEntry.State.PINGING;
			e.failed = false;
			d.ping = -2L;
			d.label = "";
			d.playerCountLabel = "";
			d.version = null;
			PING_POOL.submit(() -> {
				try {
					pinger.add(d);
				} catch (UnknownHostException ex) {
					e.failed = true;
					d.label = L.t("servers.unknownHost");
				} catch (Exception ex) {
					e.failed = true;
					d.label = L.t("servers.cantConnect");
				}
			});
		}

		@Override public void tick() { pinger.tick(); }
		@Override public void stop() { pinger.cancel(); }
	}
}
