package com.patron.pclient.fabric;

import com.patron.pclient.L;
import com.patron.pclient.platform.Pinger;
import com.patron.pclient.platform.ServerBook;
import com.patron.pclient.platform.ServerEntry;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.Component;
//#if MC >= 1.21.9
import net.minecraft.server.network.EventLoopGroupHolder;
//#endif

/** Minecraft 1.21.11 sunucu kayıtları: ServerData sarmalayıcısı, kayıtlı liste (servers.dat) ve ping'leyici. */
final class Servers121 {
	private Servers121() {}

	/** Aynı ServerData için hep aynı kayıt (ekranlar seçimi kimlikle karşılaştırır). */
	private static final Map<ServerData, java.lang.ref.WeakReference<Entry>> ENTRIES = new WeakHashMap<>();

	/** Değer zayıf tutulur: kayıt sunucu nesnesini tuttuğu için güçlü değer haritayı hiç boşaltmazdı. */
	static synchronized Entry wrap(ServerData d) {
		java.lang.ref.WeakReference<Entry> ref = ENTRIES.get(d);
		Entry e = ref == null ? null : ref.get();
		if (e == null) ENTRIES.put(d, new java.lang.ref.WeakReference<>(e = new Entry(d)));
		return e;
	}

	static ServerData data(ServerEntry e) { return ((Entry) e).data; }

	static final class Entry implements ServerEntry {
		final ServerData data;

		Entry(ServerData data) { this.data = data; }

		@Override public String name() { return data.name; }
		@Override public String address() { return data.ip; }

		@Override public void set(String name, String address) {
			data.name = name;
			data.ip = address;
		}

		//#if MC >= 1.20.5
		@Override public State state() { return State.valueOf(data.state().name()); }
		@Override public void resetPing() { data.setState(ServerData.State.INITIAL); }
		//#else
		//$ // 1.20.3 öncesinde durum alanı yoktu: vanilla gibi "pinged" bayrağı ve ping değeri (-2 bekleniyor, -1 ulaşılamadı).
		//$ @Override public State state() {
		//$ 	if (!data.pinged) return State.INITIAL;
		//$ 	if (data.ping == -2L) return State.PINGING;
		//$ 	if (data.ping < 0) return State.UNREACHABLE;
		//$ 	return data.protocol == Mc.protocolVersion() ? State.SUCCESSFUL : State.INCOMPATIBLE;
		//$ }
		//$ @Override public void resetPing() { data.pinged = false; }
		//#endif
		@Override public long ping() { return data.ping; }
		//#if MC >= 1.19
		@Override public boolean hasPlayers() { return data.players != null; }
		@Override public int online() { return data.players == null ? 0 : data.players.online(); }
		@Override public int max() { return data.players == null ? 0 : data.players.max(); }
		//#else
		//$ // 1.19 öncesi oyuncu sayısı yalnızca "çevrimiçi/en çok" çevirisinin bağımsız değişkenlerinde durur.
		//$ private int[] players() {
		//#if MC >= 1.15
		//$ 	if (data.status instanceof net.minecraft.network.chat.TranslatableComponent t && t.getArgs().length == 2
		//$ 		&& t.getArgs()[0] instanceof Integer on && t.getArgs()[1] instanceof Integer max) return new int[] { on, max };
		//#else
		//$ 	// 1.15 öncesi durum renk kodlu "çevrimiçi/en çok" metnidir.
		//$ 	String plain = data.status == null ? "" : net.minecraft.ChatFormatting.stripFormatting(data.status);
		//$ 	java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([0-9]+)/([0-9]+)$").matcher(plain == null ? "" : plain.trim());
		//$ 	if (m.matches()) return new int[] { Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) };
		//#endif
		//$ 	return null;
		//$ }
		//$ @Override public boolean hasPlayers() { return players() != null; }
		//$ @Override public int online() { int[] p = players(); return p == null ? 0 : p[0]; }
		//$ @Override public int max() { int[] p = players(); return p == null ? 0 : p[1]; }
		//#endif
		@Override public Object motd() { return data.motd; }
		//#if MC >= 1.15
		@Override public String motdText() { return data.motd == null ? "" : data.motd.getString(); }
		@Override public String version() { return data.version == null ? null : data.version.getString(); }
		//#else
		//$ // 1.15 öncesi MOTD ve sürüm renk kodlu düz metin.
		//$ @Override public String motdText() { return data.motd == null ? "" : net.minecraft.ChatFormatting.stripFormatting(data.motd); }
		//$ @Override public String version() { return data.version == null ? null : net.minecraft.ChatFormatting.stripFormatting(data.version); }
		//#endif
		//#if MC >= 1.19
		@Override public byte[] icon() { return data.getIconBytes(); }
		//#else
		//$ @Override public byte[] icon() {
		//$ 	String b64 = data.getIconB64();
		//$ 	try {
		//$ 		return b64 == null ? null : java.util.Base64.getMimeDecoder().decode(b64);
		//$ 	} catch (IllegalArgumentException e) {
		//$ 		return null;
		//$ 	}
		//$ }
		//#endif
	}

	static final class Book implements ServerBook {
		private final ServerList list = new ServerList(Minecraft.getInstance());

		@Override public void load() { list.load(); }
		@Override public void save() { list.save(); }
		@Override public int size() { return list.size(); }
		@Override public ServerEntry get(int index) { return wrap(list.get(index)); }

		@Override public ServerEntry find(String address) {
			//#if MC >= 1.19
			ServerData d = list.get(address);
			return d == null ? null : wrap(d);
			//#else
			//$ for (int i = 0; i < list.size(); i++) if (list.get(i).ip.equals(address)) return wrap(list.get(i));
			//$ return null;
			//#endif
		}

		//#if MC >= 1.19
		@Override public void add(ServerEntry entry) { list.add(data(entry), false); }
		//#else
		//$ @Override public void add(ServerEntry entry) { list.add(data(entry)); }
		//#endif
		@Override public void remove(ServerEntry entry) { list.remove(data(entry)); }
	}

	/** Ad çözümleme engelleyici olduğundan ping'ler ayrı iş parçacıklarında yapılır (vanilla gibi). */
	private static final ExecutorService PING_POOL = Executors.newFixedThreadPool(4, r -> {
		Thread t = new Thread(r, "PClient sunucu ping");
		t.setDaemon(true);
		return t;
	});

	static final class Ping implements Pinger {
		private final ServerStatusPinger pinger = new ServerStatusPinger();

		@Override public void ping(ServerEntry entry) {
			ServerData d = data(entry);
			//#if MC >= 1.20.5
			if (d.state() != ServerData.State.INITIAL) return;
			d.setState(ServerData.State.PINGING);
			//#else
			//$ if (d.pinged) return;
			//$ d.pinged = true;
			//$ d.ping = -2L;
			//#endif
			//#if MC >= 1.15
			d.motd = Component.empty();
			d.status = Component.empty();
			//#else
			//$ d.motd = "";
			//$ d.status = "";
			//#endif
			PING_POOL.submit(() -> {
				try {
					//#if MC >= 1.20.5
					Runnable done = () -> d.setState(d.protocol == SharedConstants.getProtocolVersion()
						? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE);
					//#endif
					//#if MC >= 1.21.9
					pinger.pingServer(d, () -> {}, done, EventLoopGroupHolder.remote(Minecraft.getInstance().options.useNativeTransport()));
					//#elif MC >= 1.20.5
					//$ pinger.pingServer(d, () -> {}, done);
					//#elif MC >= 1.15
					//$ pinger.pingServer(d, () -> {});
					//#else
					//$ pinger.pingServer(d);
					//#endif
				} catch (UnknownHostException e) {
					unreachable(d);
					//#if MC >= 1.15
					d.motd = Component.literal(L.t("servers.unknownHost"));
					//#else
					//$ d.motd = L.t("servers.unknownHost");
					//#endif
				} catch (Exception e) {
					unreachable(d);
					//#if MC >= 1.15
					d.motd = Component.literal(L.t("servers.cantConnect"));
					//#else
					//$ d.motd = L.t("servers.cantConnect");
					//#endif
				}
			});
		}

		private static void unreachable(ServerData d) {
			//#if MC >= 1.20.5
			d.setState(ServerData.State.UNREACHABLE);
			//#else
			//$ d.ping = -1L;
			//#endif
		}

		@Override public void tick() { pinger.tick(); }
		@Override public void stop() { pinger.removeAll(); }
	}
}
