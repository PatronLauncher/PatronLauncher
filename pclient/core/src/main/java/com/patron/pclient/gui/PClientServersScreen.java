package com.patron.pclient.gui;

import com.patron.pclient.platform.Texture;
import com.patron.pclient.platform.Pinger;
import com.patron.pclient.platform.ServerBook;
import com.patron.pclient.platform.ServerEntry;
import com.patron.pclient.util.Lists;
import com.patron.pclient.util.Strings;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.L;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * PClient sunucu ekranı. "Önerilen" sekmesi PatronLauncher sunucu listesini (launcher başlatırken
 * oyun klasörüne yazar) bölge, etiket ve sıralama seçenekleriyle gösterir; "Sunucularım" sekmesi
 * Minecraft'ın kendi kayıtlı sunucularıdır. Sağdaki panel seçili sunucunun ayrıntılarıdır.
 */
public final class PClientServersScreen extends PcScreen {
	private enum Tab { FEATURED, MINE }

	private enum Sort { FEATURED, PLAYERS, PING, NAME }

	/** Launcher listesindeki bir sunucu. */
	static final class Listed {
		private final String id;
		private final String name;
		private final String address;
		private final String country;
		private final List<String> languages;
		private final List<String> tags;
		private final String description;
		private final boolean featured;
		private final boolean sponsored;
		private final String versions;
		private final String website;
		private final String discord;

		public Listed(String id, String name, String address, String country, List<String> languages, List<String> tags, String description, boolean featured, boolean sponsored, String versions, String website, String discord) {
			this.id = id;
			this.name = name;
			this.address = address;
			this.country = country;
			this.languages = languages;
			this.tags = tags;
			this.description = description;
			this.featured = featured;
			this.sponsored = sponsored;
			this.versions = versions;
			this.website = website;
			this.discord = discord;
		}

		public String id() { return id; }

		public String name() { return name; }

		public String address() { return address; }

		public String country() { return country; }

		public List<String> languages() { return languages; }

		public List<String> tags() { return tags; }

		public String description() { return description; }

		public boolean featured() { return featured; }

		public boolean sponsored() { return sponsored; }

		public String versions() { return versions; }

		public String website() { return website; }

		public String discord() { return discord; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Listed)) return false;
			Listed other = (Listed) o;
			return java.util.Objects.equals(id, other.id) && java.util.Objects.equals(name, other.name) && java.util.Objects.equals(address, other.address) && java.util.Objects.equals(country, other.country) && java.util.Objects.equals(languages, other.languages) && java.util.Objects.equals(tags, other.tags) && java.util.Objects.equals(description, other.description) && java.util.Objects.equals(featured, other.featured) && java.util.Objects.equals(sponsored, other.sponsored) && java.util.Objects.equals(versions, other.versions) && java.util.Objects.equals(website, other.website) && java.util.Objects.equals(discord, other.discord);
		}

		@Override public int hashCode() { return java.util.Objects.hash(id, name, address, country, languages, tags, description, featured, sponsored, versions, website, discord); }

		@Override public String toString() { return "Listed[" + "id=" + id + ", " + "name=" + name + ", " + "address=" + address + ", " + "country=" + country + ", " + "languages=" + languages + ", " + "tags=" + tags + ", " + "description=" + description + ", " + "featured=" + featured + ", " + "sponsored=" + sponsored + ", " + "versions=" + versions + ", " + "website=" + website + ", " + "discord=" + discord + "]"; }
	}

	private static final int ROW = 34;
	private static Tab lastTab;
	private static Sort sort = Sort.FEATURED;
	/** Bölge filtresi (ülke kodu) ve etiket filtresi; null: tümü. */
	private static String region, tag;
	/** Yalnızca yerel hesapla girilebilen sunucular. */

	private Tab tab;
	private final PcTextField search = new PcTextField(40, L.t("servers.search")).clearOnEscape();
	private final Pinger pinger = Platform.game().newPinger();
	private ServerBook saved;
	private List<Listed> featured = Lists.of();
	/** Önerilen sunucuların ping verisi (adrese göre). */
	private final Map<String, ServerEntry> featuredData = new HashMap<>();
	/** Sunucu simgesi dokuları (adrese göre) ve son yüklenen PNG baytları. */
	private final Map<String, Texture> icons = new HashMap<>();
	private final Map<String, byte[]> iconBytes = new HashMap<>();
	private Object selected;
	private long deleteArmedUntil, lastClick, copiedAt;
	private Object lastClicked;
	private double scroll, scrollTarget, maxScroll;
	private int listY1, listY2;

	public PClientServersScreen(ScreenRef parent) {
		super("title.servers", parent);
		search.onChange(v -> scrollTarget = 0);
	}

	@Override protected String dock() { return !Platform.game().inWorld() ? "servers" : null; }

	@Override protected void init() {
		if (saved == null) {
			saved = Platform.game().serverBook();
			saved.load();
			featured = readFeatured();
			tab = lastTab != null ? lastTab : featured.isEmpty() ? Tab.MINE : Tab.FEATURED;
		}
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	private static List<String> strings(JsonObject o, String k) {
		List<String> out = new ArrayList<>();
		if (o.get(k) != null && o.get(k).isJsonArray()) o.getAsJsonArray(k).forEach(t -> out.add(t.getAsString()));
		return out;
	}

	/** Launcher'ın yazdığı sunucu listesi: <oyun klasörü>/pclient/servers.json. */
	static List<Listed> readFeatured() {
		Path file = Platform.game().gameDir().resolve("pclient").resolve("servers.json");
		if (!Files.isRegularFile(file)) return Lists.of();
		String lang = Platform.game().languageCode() == null ? "en" : Platform.game().languageCode().substring(0, 2);
		List<Listed> out = new ArrayList<>();
		try {
			JsonObject root = new JsonParser().parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)).getAsJsonObject();
			for (JsonElement el : root.getAsJsonArray("servers")) {
				try {
					JsonObject o = el.getAsJsonObject();
					String address = str(o, "address");
					if (o.has("port") && !o.get("port").isJsonNull()) address += ":" + o.get("port").getAsInt();
					String desc = "";
					JsonObject d = o.get("description") instanceof JsonObject ? (JsonObject) o.get("description") : null;
					if (d != null)
						desc = d.has(lang) ? d.get(lang).getAsString() : d.has("en") ? d.get("en").getAsString() : d.has("tr") ? d.get("tr").getAsString() : "";
					out.add(new Listed(str(o, "id"), str(o, "name"), address, str(o, "country").toLowerCase(Locale.ROOT), strings(o, "languages"),
						strings(o, "tags"), desc, o.has("featured") && o.get("featured").getAsBoolean(),
						o.has("sponsored") && o.get("sponsored").getAsBoolean(), str(o, "versions"), str(o, "website"), str(o, "discord")));
				} catch (RuntimeException e) {
					Platform.log().warn("PClient sunucu kaydı atlandı", e);
				}
			}
		} catch (Exception e) {
			Platform.log().warn("PClient sunucu listesi okunamadı", e);
		}
		return out;
	}

	private ServerEntry dataFor(Listed l) {
		return featuredData.computeIfAbsent(l.address, a -> Platform.game().newServer(l.name, a));
	}

	private ServerEntry data(Object o) { return o instanceof Listed ? dataFor((Listed) o) : (ServerEntry) o; }

	private static int players(ServerEntry d) { return d.hasPlayers() ? d.online() : -1; }

	private static long latency(ServerEntry d) {
		return d.state() == ServerEntry.State.SUCCESSFUL || d.state() == ServerEntry.State.INCOMPATIBLE ? d.ping() : Long.MAX_VALUE;
	}

	private List<Object> visible() {
		String q = search.value().toLowerCase(Locale.ROOT).trim();
		List<Object> out = new ArrayList<>();
		if (tab == Tab.FEATURED) {
			for (Listed l : featured) {
				if (region != null && !region.equals(l.country)) continue;
				if (tag != null && !l.tags.contains(tag)) continue;
				String hay = l.name + " " + l.address + " " + String.join(" ", l.tags) + " " + l.description + " " + l.versions;
				if (q.isEmpty() || hay.toLowerCase(Locale.ROOT).contains(q)) out.add(l);
			}
		} else {
			for (int i = 0; i < saved.size(); i++) {
				ServerEntry d = saved.get(i);
				if (q.isEmpty() || (d.name() + " " + d.address()).toLowerCase(Locale.ROOT).contains(q)) out.add(d);
			}
		}
		Comparator<Object> cmp;
		if (sort == Sort.FEATURED) cmp = tab == Tab.FEATURED
			? Comparator.comparingInt(o -> -(((Listed) o).sponsored ? 2 : 0) - (((Listed) o).featured ? 1 : 0)) : null;
		else if (sort == Sort.PLAYERS) cmp = Comparator.comparingInt(o -> -players(data(o)));
		else if (sort == Sort.PING) cmp = Comparator.comparingLong(o -> latency(data(o)));
		else cmp = Comparator.comparing(o -> data(o).name().toLowerCase(Locale.ROOT));
		if (cmp != null) out.sort(cmp);
		return out;
	}

	@Override public void tick() { pinger.tick(); }

	private void ping(ServerEntry d) { pinger.ping(d); }

	private static String countryName(String code) {
		String key = "country." + code;
		String t = L.t(key);
		return t.equals("pclient." + key) ? code.toUpperCase(Locale.ROOT) : t;
	}

	@Override protected void draw(Gfx g, int mx, int my) {
		frame(g, 640, 350, L.up("servers.title"));
		// Sekmeler başlık satırında.
		int tx = fx + 34 + Theme.spacedWidth(L.up("servers.title"), 2) + 14;
		for (Tab t : Tab.values()) {
			String label = L.up(t == Tab.FEATURED ? "servers.featured" : "servers.mine") + "  " + (t == Tab.FEATURED ? featured.size() : saved.size());
			int w = Theme.spacedWidth(label, 1) + 16;
			boolean active = t == tab, hov = hit(tx, fy + 6, tx + w, fy + 22, () -> {
				tab = lastTab = t;
				selected = null;
				scrollTarget = 0;
			});
			Theme.notched(g, tx, fy + 6, tx + w, fy + 22, 3, active ? Theme.withAlpha(Theme.accent(), 0x38) : hov ? 0x1AFFFFFF : 0x0AFFFFFF);
			Theme.notchedOutline(g, tx, fy + 6, tx + w, fy + 22, 3, active ? Theme.accent() : Theme.LINE);
			Theme.spaced(g, label, tx + 8, fy + 10, active || hov ? Theme.TEXT : Theme.MUTED, 1);
			tx += w + 6;
		}

		int x1 = fx + 12, x2 = fx + fw - 12, top = fy + FRAME_HEADER + 8;
		// Üst satır: arama, sıralama, yenile, doğrudan bağlan
		String direct = L.up("servers.direct");
		int dw = Theme.spacedWidth(direct, 1) + 16;
		String sortLabel = L.up("servers.sort." + sort.name().toLowerCase(Locale.ROOT));
		int sw = Theme.spacedWidth(sortLabel, 1) + 26;
		int searchX2 = x2 - dw - sw - 34;
		textField(g, x1, top, searchX2, top + 18, search, 11, "search");
		if (button(g, searchX2 + 6, top, searchX2 + 6 + sw, top + 18, sortLabel, Style.GHOST,
			() -> sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length])) tipNow(L.t("servers.sortHint"));
		if (iconButton(g, x2 - dw - 24, top, 18, "refresh", this::refresh)) tipNow(L.t("servers.refresh"));
		button(g, x2 - dw, top, x2, top + 18, direct, Style.GHOST, () -> open(PClientServerEditScreen.direct(this, this::join)));
		int y = top + 24;

		// Bölge ve etiket çipleri (yalnızca önerilenler)
		if (tab == Tab.FEATURED && !featured.isEmpty()) {
			y = chips(g, x1, x2, y);
		}

		int split = x1 + (int) ((x2 - x1) * 0.57f);
		listY1 = y;
		listY2 = fy + fh - 10;
		List<Object> list = visible();
		if (!list.contains(selected)) selected = list.isEmpty() ? null : list.get(0);
		int addH = tab == Tab.MINE ? 24 : 0;
		int contentH = list.size() * (ROW + 3) + addH;
		maxScroll = Math.max(0, contentH - (listY2 - listY1));
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
		scroll += (scrollTarget - scroll) * Math.min(1, dt * 16);
		int lx2 = split - 6 - (maxScroll > 0 ? 6 : 0);
		if (list.isEmpty()) {
			String empty = !Strings.isBlank(search.value()) || region != null || tag != null ? L.t("servers.noMatch")
				: tab == Tab.FEATURED ? L.t("servers.featuredEmpty") : L.t("servers.mineEmpty");
			List<String> lines = font().split(empty, split - x1 - 20);
			for (int i = 0; i < lines.size(); i++) Draw.centeredText(g, lines.get(i), (x1 + split) / 2, listY1 + 24 + i * 10, Theme.MUTED, true);
		}
		g.scissor(x1 - 2, listY1, split, listY2);
		for (int i = 0; i < list.size(); i++) {
			int ry = listY1 + i * (ROW + 3) - (int) Math.round(scroll);
			if (ry + ROW < listY1 || ry > listY2) continue;
			row(g, list.get(i), x1, ry, lx2);
		}
		if (tab == Tab.MINE) {
			int ay = listY1 + list.size() * (ROW + 3) - (int) Math.round(scroll);
			if (ay + 20 > listY1 && ay < listY2)
				button(g, x1, Math.max(ay, listY1), lx2, Math.min(ay + 20, listY2), "+ " + L.up("servers.add"), Style.GHOST, () -> open(PClientServerEditScreen.add(this, d -> {
					saved.add(d);
					saved.save();
					tab = lastTab = Tab.MINE;
					selected = d;
				})));
		}
		g.endScissor();
		if (maxScroll > 0) {
			int trackH = listY2 - listY1, barH = Math.max(18, trackH * trackH / Math.max(1, contentH));
			int barY = listY1 + (int) ((trackH - barH) * (scroll / maxScroll));
			g.fill(split - 8, listY1, split - 6, listY2, 0x14FFFFFF);
			g.fill(split - 8, barY, split - 6, barY + barH, Theme.withAlpha(Theme.accent(), 0xB0));
		}
		detail(g, selected, split + 4, listY1, x2, listY2);
	}

	/** Bölge çipleri (ülke kodu + sayı) ve en sık etiketler; bir sonraki satırın y'sini döner. */
	private int chips(Gfx g, int x1, int x2, int y) {
		Map<String, Integer> countries = new LinkedHashMap<>();
		Map<String, Integer> tags = new HashMap<>();
		for (Listed l : featured) {
			if (!l.country.isEmpty()) countries.merge(l.country, 1, Integer::sum);
			for (String t : l.tags) tags.merge(t, 1, Integer::sum);
		}
		int x = x1;
		x = chip(g, x, y, L.up("servers.allRegions") + " " + featured.size(), region == null, () -> region = null, null);
		List<Map.Entry<String, Integer>> sortedCountries = new ArrayList<>(countries.entrySet());
		sortedCountries.sort((a, b) -> b.getValue() - a.getValue());
		for (Map.Entry<String, Integer> c : sortedCountries) {
			String code = c.getKey();
			String label = code.toUpperCase(Locale.ROOT) + " " + c.getValue();
			if (x + Theme.spacedWidth(label, 1) + 16 > x2) break;
			x = chip(g, x, y, label, code.equals(region), () -> {
				region = code.equals(region) ? null : code;
				scrollTarget = 0;
			}, countryName(code));
		}
		y += 20;
		x = x1;
		List<Map.Entry<String, Integer>> sortedTags = new ArrayList<>(tags.entrySet());
		sortedTags.sort((a, b) -> b.getValue() - a.getValue() != 0 ? b.getValue() - a.getValue() : a.getKey().compareTo(b.getKey()));
		Theme.spaced(g, L.up("servers.tags"), x, y + 4, Theme.FAINT, 1);
		x += Theme.spacedWidth(L.up("servers.tags"), 1) + 8;
		for (Map.Entry<String, Integer> t : sortedTags) {
			String name = t.getKey();
			if (x + font().width(name) + 12 > x2) break;
			x = chip(g, x, y, name, name.equals(tag), () -> {
				tag = name.equals(tag) ? null : name;
				scrollTarget = 0;
			}, null);
		}
		return y + 22;
	}

	private int chip(Gfx g, int x, int y, String label, boolean active, Runnable action, String tooltip) {
		int w = Theme.spacedWidth(label, 1) + 12;
		boolean hov = hit(x, y, x + w, y + 15, action);
		Theme.notched(g, x, y, x + w, y + 15, 2, active ? Theme.accent() : hov ? 0x26FFFFFF : 0x12FFFFFF);
		Theme.spaced(g, label, x + 6, y + 4, active || hov ? Theme.TEXT : Theme.MUTED, 1);
		if (hov && tooltip != null) tipNow(tooltip);
		return x + w + 4;
	}

	private void row(Gfx g, Object entry, int x1, int y, int x2) {
		ServerEntry d = data(entry);
		ping(d);
		Listed l = entry instanceof Listed ? (Listed) entry : null;
		Listed listed = l != null ? l : null;
		boolean sel = entry.equals(selected), inList = mouseY >= listY1 && mouseY < listY2;
		int cy1 = Math.max(y, listY1), cy2 = Math.min(y + ROW, listY2);
		boolean hov = inList && cy2 > cy1 && hit(x1, cy1, x2, cy2, () -> pick(entry));
		Theme.notched(g, x1, y, x2, y + ROW, 4, sel ? Theme.withAlpha(Theme.accent(), 0x2A) : hov ? Theme.CARD_HOVER : Theme.CARD);
		Theme.notchedOutline(g, x1, y, x2, y + ROW, 4, sel ? Theme.withAlpha(Theme.accent(), 0xB0) : hov ? Theme.LINE_STRONG : Theme.LINE);

		int ix = x1 + 4, iy = y + 3;
		icon(g, d, ix, iy, 28);

		int rx = x2 - 6;
		pingBars(g, d, rx - 18, y + 6);
		String players = d.hasPlayers() ? d.online() + "/" + d.max() : "";
		if (!players.isEmpty()) g.text(players, rx - 22 - font().width(players), y + 6, Theme.MUTED, false);

		int tx = ix + 34, room = x2 - tx - 60;
		String name = Theme.ellipsize(d.name(), room);
		g.text(name, tx, y + 6, Theme.TEXT, false);
		int after = tx + font().width(name) + 5;
		if (listed != null && !listed.country.isEmpty() && after + 16 < x2 - 60) {
			String cc = listed.country.toUpperCase(Locale.ROOT);
			g.fill(after, y + 5, after + font().width(cc) * 3 / 4 + 6, y + 14, 0x30FFFFFF);
			Theme.scaledText(g, cc, after + 3, y + 7, 0.75f, Theme.MUTED, false);
			after += font().width(cc) * 3 / 4 + 10;
		}
		if (listed != null && (listed.featured || listed.sponsored) && after + 30 < x2 - 60) {
			String t = L.up(listed.sponsored ? "servers.sponsored" : "servers.highlight");
			int tw = (int) (font().width(t) * 0.75f) + 8;
			Theme.notched(g, after, y + 5, after + tw, y + 14, 2, Theme.withAlpha(Theme.accent(), 0x40));
			Theme.scaledText(g, t, after + 4, y + 7, 0.75f, Theme.TEXT, false);
		}
		// MOTD ya da açıklamanın ilk satırı
		List<Object> lines = Strings.isBlank(d.motdText())
			? (listed != null && !listed.description.isEmpty() ? font().splitStyled(listed.description, x2 - tx - 8) : Lists.<Object>of())
			: font().splitStyled(d.motd(), x2 - tx - 8);
		int motdColor = d.state() == ServerEntry.State.UNREACHABLE ? 0xFFE5484D : Theme.MUTED;
		if (!lines.isEmpty()) g.styledText(lines.get(0), tx, y + 19, motdColor, false);
	}

	private void icon(Gfx g, ServerEntry d, int x, int y, int size) {
		Theme.notched(g, x, y, x + size, y + size, 2, 0xFF16181F);
		Texture icon = favicon(d, icons, iconBytes);
		if (icon != null) g.blit(icon, x, y, 0f, 0f, size, size, icon.width(), icon.height(), icon.width(), icon.height());
		else {
			String letter = d.name().isEmpty() ? "?" : d.name().substring(0, 1).toUpperCase(Locale.ROOT);
			float s = size / 16f;
			Theme.scaledText(g, letter, x + size / 2f - font().width(letter) * s / 2f, y + size / 2f - 4 * s, s, Theme.accent(), false);
		}
	}

	private void pingBars(Gfx g, ServerEntry d, int x, int y) {
		long ms = d.ping();
		int bars = d.state() == ServerEntry.State.SUCCESSFUL || d.state() == ServerEntry.State.INCOMPATIBLE
			? ms < 0 ? 0 : ms < 150 ? 5 : ms < 300 ? 4 : ms < 600 ? 3 : ms < 1000 ? 2 : 1 : 0;
		int barColor = d.state() == ServerEntry.State.INCOMPATIBLE ? 0xFFE5A04D : bars >= 4 ? 0xFF4ADE80 : bars >= 2 ? 0xFFF5C542 : 0xFFE5484D;
		boolean pinging = d.state() == ServerEntry.State.PINGING || d.state() == ServerEntry.State.INITIAL;
		for (int i = 0; i < 5; i++) {
			int h = 2 + i * 2, bx = x + i * 4;
			int c = pinging ? ((System.currentTimeMillis() / 120) % 5 == i ? Theme.MUTED : 0x30FFFFFF) : i < bars ? barColor : 0x30FFFFFF;
			g.fill(bx, y + 10 - h, bx + 3, y + 10, c);
		}
	}

	/** Sağ panel: seçili sunucunun ayrıntıları ve eylemleri. */
	private void detail(Gfx g, Object entry, int x1, int y1, int x2, int y2) {
		Theme.notched(g, x1, y1, x2, y2, 5, 0x14FFFFFF);
		Theme.notchedOutline(g, x1, y1, x2, y2, 5, Theme.LINE);
		if (entry == null) {
			PixelIcons.drawCentered(g, "server", (x1 + x2) / 2, (y1 + y2) / 2 - 10, 3, Theme.FAINT);
			Draw.centeredText(g, L.t("servers.pick"), (x1 + x2) / 2, (y1 + y2) / 2 + 12, Theme.MUTED, true);
			return;
		}
		ServerEntry d = data(entry);
		Listed li = entry instanceof Listed ? (Listed) entry : null;
		Listed l = li != null ? li : null;
		int x = x1 + 10, w = x2 - x1 - 20, y = y1 + 10;
		icon(g, d, x, y, 40);
		int tx = x + 48;
		g.text(Theme.ellipsize(d.name(), x2 - tx - 10), tx, y + 2, Theme.TEXT, false);
		boolean copied = System.currentTimeMillis() - copiedAt < 1500;
		String addr = copied ? L.t("servers.copied") : d.address();
		boolean ha = hit(tx, y + 13, tx + Math.min(font().width(addr), x2 - tx - 10), y + 23, () -> {
			Platform.game().setClipboard(d.address());
			copiedAt = System.currentTimeMillis();
		});
		g.text(Theme.ellipsize(addr, x2 - tx - 10), tx, y + 14, copied ? 0xFF4ADE80 : ha ? Theme.TEXT : Theme.accent(), false);
		if (ha && !copied) tipNow(L.t("servers.copy"));
		if (l != null) {
			String sub = (l.country.isEmpty() ? "" : countryName(l.country)) + (l.languages.isEmpty() ? "" : "  ·  " + String.join(", ", l.languages).toUpperCase(Locale.ROOT));
			g.text(Theme.ellipsize(sub, x2 - tx - 10), tx, y + 26, Theme.FAINT, false);
		}
		y += 48;

		// Oyuncu doluluğu ve gecikme
		if (d.hasPlayers() && d.max() > 0) {
			float f = Math.min(1f, d.online() / (float) d.max());
			String p = L.t("servers.playersOf", d.online(), d.max());
			g.text(p, x, y, Theme.TEXT, false);
			if (latency(d) != Long.MAX_VALUE) {
				String ms = d.ping() + " ms";
				g.text(ms, x + w - font().width(ms), y, Theme.MUTED, false);
			}
			y += 11;
			g.fill(x, y, x + w, y + 3, 0x22FFFFFF);
			g.fill(x, y, x + Math.round(w * f), y + 3, Theme.accent());
			y += 8;
		} else {
			String status = d.state() == ServerEntry.State.UNREACHABLE ? L.t("servers.offline")
				: d.state() == ServerEntry.State.INITIAL || d.state() == ServerEntry.State.PINGING ? L.t("servers.checking") : "";
			if (!status.isEmpty()) {
				g.text(status, x, y, d.state() == ServerEntry.State.UNREACHABLE ? 0xFFE5484D : Theme.MUTED, false);
				y += 14;
			}
		}
		if (d.state() == ServerEntry.State.INCOMPATIBLE && d.version() != null) {
			g.text(Theme.ellipsize(L.t("servers.needsVersion", d.version()), w), x, y, 0xFFE5A04D, false);
			y += 12;
		}
		if (l != null && !l.versions.isEmpty()) {
			g.text(Theme.ellipsize(L.t("servers.versions", l.versions), w), x, y, Theme.MUTED, false);
			y += 12;
		}
		int buttonsY = y2 - 26;
		int linksH = l != null && (!l.website.isEmpty() || !l.discord.isEmpty()) ? 20 : 0;
		int textBottom = buttonsY - linksH - 6;

		// MOTD
		if (!Strings.isBlank(d.motdText())) {
			List<Object> motd = font().splitStyled(d.motd(), w - 8);
			int mh = Math.min(2, motd.size()) * 10 + 6;
			if (y + mh < textBottom) {
				g.fill(x, y, x + w, y + mh, 0x40000000);
				for (int i = 0; i < Math.min(2, motd.size()); i++) g.styledText(motd.get(i), x + 4, y + 3 + i * 10, Theme.MUTED, false);
				y += mh + 6;
			}
		}
		// Açıklama
		if (l != null && !l.description.isEmpty()) {
			List<String> desc = font().split(l.description, w);
			for (String line : desc) {
				if (y + 10 > textBottom - (l.tags.isEmpty() ? 0 : 16)) break;
				g.text(line, x, y, Theme.TEXT, false);
				y += 10;
			}
			y += 4;
		}
		// Etiketler
		if (l != null && !l.tags.isEmpty() && y + 13 <= textBottom) {
			int cx = x;
			for (String t : l.tags) {
				int tw = (int) (font().width(t) * 0.75f) + 8;
				if (cx + tw > x + w) break;
				g.fill(cx, y, cx + tw, y + 11, 0x22FFFFFF);
				Theme.scaledText(g, t, cx + 4, y + 2, 0.75f, Theme.MUTED, false);
				cx += tw + 3;
			}
		}
		// Bağlantılar
		if (linksH > 0) {
			int lx = x, ly = buttonsY - linksH;
			if (!l.website.isEmpty()) {
				String label = L.up("servers.website");
				int lw = Theme.spacedWidth(label, 1) + 16;
				button(g, lx, ly, lx + lw, ly + 16, label, Style.GHOST, () -> openLink(l.website));
				lx += lw + 4;
			}
			if (!l.discord.isEmpty()) {
				String label = "DISCORD";
				int lw = Theme.spacedWidth(label, 1) + 16;
				button(g, lx, ly, lx + lw, ly + 16, label, Style.GHOST, () -> openLink(l.discord));
			}
		}
		// Eylemler
		int bx2 = x + w;
		String joinLabel = L.up("servers.join");
		int jw = Math.max(70, Theme.spacedWidth(joinLabel, 1) + 24);
		button(g, bx2 - jw, buttonsY, bx2, buttonsY + 20, joinLabel, Style.PRIMARY, () -> join(d));
		int bx = bx2 - jw - 4;
		ServerEntry sd = entry instanceof ServerEntry ? (ServerEntry) entry : null;
		if (sd != null) {
			boolean armed = System.currentTimeMillis() < deleteArmedUntil;
			String del = L.up(armed ? "servers.deleteConfirm" : "servers.delete");
			int dw = Theme.spacedWidth(del, 1) + 16;
			button(g, bx - dw, buttonsY, bx, buttonsY + 20, del, armed ? Style.DANGER : Style.GHOST, () -> delete(sd));
			bx -= dw + 4;
			String edit = L.up("servers.edit");
			int ew = Theme.spacedWidth(edit, 1) + 16;
			if (bx - ew >= x)
				button(g, bx - ew, buttonsY, bx, buttonsY + 20, edit, Style.GHOST, () -> open(PClientServerEditScreen.edit(this, sd, () -> {
					saved.save();
					sd.resetPing();
				})));
		} else if (l != null) {
			boolean already = saved.find(l.address) != null;
			String save = L.up(already ? "servers.saved" : "servers.saveToMine");
			int svw = Theme.spacedWidth(save, 1) + 16;
			if (bx - svw >= x)
				button(g, bx - svw, buttonsY, bx, buttonsY + 20, save, Style.GHOST, already ? null : () -> {
					saved.add(Platform.game().newServer(l.name, l.address));
					saved.save();
				});
		}
	}

	/** Yalnızca http(s) bağlantıları açılır (liste launcher'da doğrulanmıştır). */
	private void openLink(String url) {
		try {
			URI uri = URI.create(url);
			if ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) Platform.game().openUri(url);
		} catch (RuntimeException e) {
			Platform.log().warn("Bağlantı açılamadı: {}", url, e);
		}
	}

	/** Ping'le gelen sunucu simgesi; gelmediyse null (baş harf çizilir). */
	/** Ping'le gelen sunucu simgesi (baytlar değişince yeniden yüklenir); gelmediyse null (baş harf çizilir). */
	static Texture favicon(ServerEntry d, Map<String, Texture> icons, Map<String, byte[]> iconBytes) {
		String ip = d.address();
		byte[] bytes = d.icon();
		if (bytes == null) return icons.get(ip);
		if (Arrays.equals(bytes, iconBytes.get(ip))) return icons.get(ip);
		iconBytes.put(ip, bytes);
		try {
			java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
			if (image == null) throw new java.io.IOException("biçim desteklenmiyor");
			Texture t = Platform.textures().dynamic("server:" + ip, Platform.textures().prepare(image));
			if (t == null) throw new java.io.IOException("doku yüklenemedi");
			icons.put(ip, t);
			return t;
		} catch (Exception e) {
			Texture old = icons.remove(ip);
			if (old != null) Platform.textures().release(old);
			return null;
		}
	}

	/** Ekran kapanınca simge dokuları bırakılır. */
	static void releaseIcons(Map<String, Texture> icons, Map<String, byte[]> iconBytes) {
		for (Texture t : icons.values()) Platform.textures().release(t);
		icons.clear();
		iconBytes.clear();
	}

	private void pick(Object entry) {
		long now = System.currentTimeMillis();
		if (entry.equals(lastClicked) && now - lastClick < 350) {
			join(data(entry));
			return;
		}
		lastClicked = entry;
		lastClick = now;
		selected = entry;
		deleteArmedUntil = 0;
	}

	private void refresh() {
		pinger.stop();
		featuredData.clear();
		saved.load();
		featured = readFeatured();
	}

	private void delete(ServerEntry d) {
		if (System.currentTimeMillis() >= deleteArmedUntil) {
			deleteArmedUntil = System.currentTimeMillis() + 3000;
			return;
		}
		deleteArmedUntil = 0;
		saved.remove(d);
		saved.save();
		selected = null;
	}

	/** Sunucuya bağlanır; bağlantı başarısız olursa bu ekrana dönülür. */
	void join(ServerEntry d) {
		if (!Platform.game().isValidAddress(d.address())) return;
		Platform.game().join(d, this);
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - v * 30));
		return true;
	}

	@Override public void removed() {
		super.removed();
		pinger.stop();
		releaseIcons(icons, iconBytes);
	}
}
