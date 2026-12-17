package com.patron.pclient.gui;

import com.patron.pclient.util.Lists;
import com.patron.pclient.util.Strings;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.L;
import com.patron.pclient.bridge.Bridge;
import com.patron.pclient.bridge.ModDuplicates;
import com.patron.pclient.bridge.ModStore;
import com.patron.pclient.bridge.Modrinth;
import com.patron.pclient.bridge.QuickRestart;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.bridge.Support;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Oyun içi Modrinth: filtreli gezinme, proje sayfası (açıklama, galeri, sürümler) ve kurulu paketler. */
public final class PClientModrinthScreen extends PcScreen {
	private enum Tab { RESOURCE, SHADER, MOD, INSTALLED }

	private enum Page { BODY, GALLERY, VERSIONS }

	/** İndirilenler sekmesinin görünüm filtresi. */
	private enum Show { ALL, ACTIVE, MOD, SHADER, RESOURCE, FAVORITE }

	private static final class Section {
		private final String key;
		private final List<String> tags;

		public Section(String key, List<String> tags) {
			this.key = key;
			this.tags = tags;
		}

		public String key() { return key; }

		public List<String> tags() { return tags; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Section)) return false;
			Section other = (Section) o;
			return java.util.Objects.equals(key, other.key) && java.util.Objects.equals(tags, other.tags);
		}

		@Override public int hashCode() { return java.util.Objects.hash(key, tags); }

		@Override public String toString() { return "Section[" + "key=" + key + ", " + "tags=" + tags + "]"; }
	}

	private static final class Act {
		private final String label;
		private final boolean brand;
		private final Runnable run;

		public Act(String label, boolean brand, Runnable run) {
			this.label = label;
			this.brand = brand;
			this.run = run;
		}

		public String label() { return label; }

		public boolean brand() { return brand; }

		public Runnable run() { return run; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Act)) return false;
			Act other = (Act) o;
			return java.util.Objects.equals(label, other.label) && java.util.Objects.equals(brand, other.brand) && java.util.Objects.equals(run, other.run);
		}

		@Override public int hashCode() { return java.util.Objects.hash(label, brand, run); }

		@Override public String toString() { return "Act[" + "label=" + label + ", " + "brand=" + brand + ", " + "run=" + run + "]"; }
	}

	private static final class Line {
		private final String text;
		private final int color;
		private final int indent;
		private final int height;
		private final boolean rule;

		public Line(String text, int color, int indent, int height, boolean rule) {
			this.text = text;
			this.color = color;
			this.indent = indent;
			this.height = height;
			this.rule = rule;
		}

		public String text() { return text; }

		public int color() { return color; }

		public int indent() { return indent; }

		public int height() { return height; }

		public boolean rule() { return rule; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Line)) return false;
			Line other = (Line) o;
			return java.util.Objects.equals(text, other.text) && java.util.Objects.equals(color, other.color) && java.util.Objects.equals(indent, other.indent) && java.util.Objects.equals(height, other.height) && java.util.Objects.equals(rule, other.rule);
		}

		@Override public int hashCode() { return java.util.Objects.hash(text, color, indent, height, rule); }

		@Override public String toString() { return "Line[" + "text=" + text + ", " + "color=" + color + ", " + "indent=" + indent + ", " + "height=" + height + ", " + "rule=" + rule + "]"; }
	}

	private static final int GREEN = Theme.MODRINTH_GREEN, GREEN_HOVER = 0xFF3CE588, GREEN_SOFT = 0x331BD96A, INK = 0xFF08110C;
	private static final int BG = 0xF6141619, RAISED = 0xFF212429, RAISED_HOVER = 0xFF2B2F35, CONTROL = 0xFF30343B, RULE = 0x1EFFFFFF;
	private static final int SUB = 0xFFB0BAC5, DIM = 0xFF7D8590, ORANGE = 0xFFE5A04D, RED = 0xFFE5484D;
	private static final int ROW = 54, GROUP = 17, HEADER = 30, SIDE_W = 134, NARROW = 540, FILTER_ROW = 13;
	private static final long SEARCH_DELAY_MS = 300;
	private static final List<String> SORTS = Lists.of("relevance", "downloads", "follows", "newest", "updated");
	private static final List<Section> RESOURCE_SECTIONS = Lists.of(
		new Section("categories", Lists.of("combat", "cursed", "decoration", "modded", "realistic", "simplistic", "themed", "tweaks", "utility", "vanilla-like")),
		new Section("features", Lists.of("audio", "blocks", "core-shaders", "entities", "environment", "equipment", "fonts", "gui", "items", "locale", "models")),
		new Section("resolutions", Lists.of("8x-", "16x", "32x", "48x", "64x", "128x", "256x", "512x+")));
	private static final List<Section> SHADER_SECTIONS = Lists.of(
		new Section("categories", Lists.of("cartoon", "cursed", "fantasy", "realistic", "semi-realistic", "vanilla-like")),
		new Section("features", Lists.of("atmosphere", "bloom", "colored-lighting", "foliage", "path-tracing", "pbr", "reflections", "shadows")),
		new Section("performance", Lists.of("potato", "low", "medium", "high", "screenshot")));
	private static final List<Section> MOD_SECTIONS = Lists.of(
		new Section("categories", Lists.of("optimization", "utility", "decoration", "adventure", "magic", "technology", "storage",
			"food", "equipment", "mobs", "worldgen", "game-mechanics", "transportation", "library")));
	/** Kurulumu süren modlar (düğme "kuruluyor" gösterir). */
	private static final Set<String> INSTALLING = java.util.Collections.synchronizedSet(new HashSet<>());
	/** Oyuncunun "Sonra" dediği bekleyen değişiklik sayısı; sayı değişince bildirim yeniden çıkar. */
	private static int pendingDismissed = -1;
	/** İndirilenler sekmesindeki modların Modrinth bilgisi (launcher yalnızca kimlik bilir). */
	private static final List<Modrinth.Hit> MOD_HITS = new ArrayList<>();

	private static Tab tab = Tab.RESOURCE;
	private static String sort = "relevance";
	private static final Map<Tab, Set<String>> FILTERS = new EnumMap<>(Tab.class);
	private static final Set<String> COLLAPSED = new HashSet<>(Lists.setOf("features"));
	private static final List<String> LOCAL_SORTS = Lists.of("recent", "name", "active");
	private static final int GOLD = 0xFFF5C451;
	private static Show show = Show.ALL;
	private static String localSort = "recent";

	private final PcTextField search = new PcTextField(64, L.t("modrinth.search")).clearOnEscape();
	private final PcTextField localSearch = new PcTextField(64, L.t("modrinth.searchInstalled")).clearOnEscape();
	private final List<Modrinth.Hit> hits = new ArrayList<>();
	/** İndirilenler sekmesinde filtrelenmemiş tam liste ve her görünümün sayısı. */
	private final List<Modrinth.Hit> installedAll = new ArrayList<>();
	private final Map<Show, Integer> showCounts = new EnumMap<>(Show.class);
	private final Set<String> imageKeys = new HashSet<>();
	private int total, generation, listY1, listY2, sideY1, sideY2;
	private boolean loading, failed, showFilters;
	private long searchAt = 1;
	private double scroll, scrollTarget, maxScroll, sideScroll, sideTarget, sideMax;

	private Modrinth.Hit detail;
	private Modrinth.Project project;
	private boolean detailFailed;
	private Page page = Page.BODY;
	private Modrinth.Shot zoom;
	private List<Line> lines;
	private int linesWidth = -1;

	public PClientModrinthScreen(ScreenRef parent) {
		super("title.modrinth", parent);
		search.onChange(v -> searchAt = System.currentTimeMillis() + SEARCH_DELAY_MS);
		// Yerel arama ağ kullanmaz; her tuşta hemen süzülür.
		localSearch.onChange(v -> {
			if (tab == Tab.INSTALLED) refilter();
		});
		// Bekleyen değişiklik sayısı ve kurulu modlar launcher'dan okunur (kapalıysa sessizce geçilir).
		ModStore.refresh();
	}

	/** Etkin sekmenin arama kutusu. */
	private PcTextField field() { return tab == Tab.INSTALLED ? localSearch : search; }

	/** Ana sayfadaki ön gösterimden doğrudan proje sayfasıyla açılır. */
	public PClientModrinthScreen(ScreenRef parent, Modrinth.Hit open) {
		this(parent);
		tab = open.kind() == Modrinth.Kind.SHADER ? Tab.SHADER : open.kind() == Modrinth.Kind.MOD ? Tab.MOD : Tab.RESOURCE;
		openDetail(open);
	}

	@Override protected void init() {
		if (detail == null && zoom == null) focus(field());
	}

	@Override protected String dock() { return "modrinth"; }

	@Override protected int fieldAccent() { return GREEN; }

	private Set<String> filters() { return FILTERS.computeIfAbsent(tab, t -> new HashSet<>()); }

	private List<Section> sections() { return tab == Tab.SHADER ? SHADER_SECTIONS : tab == Tab.MOD ? MOD_SECTIONS : RESOURCE_SECTIONS; }

	private List<List<String>> filterGroups() {
		List<List<String>> groups = new ArrayList<>();
		for (Section section : sections()) {
			List<String> chosen = section.tags.stream().filter(filters()::contains).collect(java.util.stream.Collectors.toList());
			if (!chosen.isEmpty()) groups.add(chosen);
		}
		return groups;
	}

	private void load(boolean append) {
		if (tab == Tab.INSTALLED) {
			installedAll.clear();
			installedAll.addAll(Modrinth.installedHits());
			installedAll.addAll(Modrinth.localHits());
			synchronized (MOD_HITS) {
				for (Modrinth.Hit h : MOD_HITS) if (ModStore.installed(h.id()) || packActive(h)) installedAll.add(h);
			}
			loading = false;
			failed = false;
			refilter();
			loadModHits();
			return;
		}
		int current = ++generation, offset = append ? hits.size() : 0;
		// Shader'ın çalışmadığı sürümde liste hiç gelmez; yerine açıklama yazılır.
		if (shadersBlocked()) {
			loading = failed = false;
			total = 0;
			return;
		}
		loading = true;
		failed = false;
		Modrinth.Kind kind = tab == Tab.SHADER ? Modrinth.Kind.SHADER : tab == Tab.MOD ? Modrinth.Kind.MOD : Modrinth.Kind.RESOURCE;
		Modrinth.search(kind, Strings.strip(search.value()), offset, sort, filterGroups()).whenComplete((result, error) -> Platform.game().execute(() -> {
			if (current != generation) return;
			loading = false;
			if (error != null) {
				failed = true;
				return;
			}
			if (!append) {
				hits.clear();
				scroll = scrollTarget = 0;
			}
			hits.addAll(result.hits());
			total = result.total();
		}));
	}

	private static boolean shadersBlocked() { return tab == Tab.SHADER && !Modrinth.shadersSupported(); }

	/** Depodaki modların adını ve simgesini Modrinth'ten okur; gelince İndirilenler listesi yenilenir. */
	private void loadModHits() {
		ModStore.refresh().thenCompose(v -> {
			List<String> ids = new ArrayList<>();
			for (ModStore.Item item : ModStore.mods()) ids.add(item.id);
			// Launcher'ın kurduğu performans modları (Sodium, Iris…) depoda yoktur ama oyunda etkindir.
			for (String slug : ModDuplicates.performanceSlugs()) if (packLoaded(slug)) ids.add(slug);
			return Modrinth.projects(ids);
		}).whenComplete((list, error) -> Platform.game().execute(() -> {
			if (error != null || tab != Tab.INSTALLED) return;
			Map<String, Modrinth.Hit> mods = new java.util.LinkedHashMap<>();
			for (Modrinth.Hit h : list) mods.putIfAbsent(h.id(), h);
			synchronized (MOD_HITS) {
				MOD_HITS.clear();
				MOD_HITS.addAll(mods.values());
			}
			installedAll.removeIf(h -> h.kind() == Modrinth.Kind.MOD);
			installedAll.addAll(mods.values());
			refilter();
		}));
	}

	// --- İndirilenler: yerel arama, görünüm ve sıralama ---

	private static boolean packLoaded(String slug) { return Platform.game().isModLoaded(ModDuplicates.fabricId(slug)); }

	/** Launcher'ın performans paketinden yüklenmiş mod (buradan kapatılmaz). */
	private static boolean packActive(Modrinth.Hit h) {
		return h.kind() == Modrinth.Kind.MOD && ModDuplicates.performancePack(h.slug()) && packLoaded(h.slug());
	}

	private static boolean active(Modrinth.Hit h) {
		if (h.kind() == Modrinth.Kind.MOD) return ModStore.enabled(h.id()) || packActive(h);
		String file = Modrinth.installedFile(h.id());
		return file != null && (h.kind() == Modrinth.Kind.RESOURCE ? Modrinth.resourceActive(file) : Modrinth.shaderActive(file));
	}

	private static boolean shows(Show s, Modrinth.Hit h, boolean on) {
		if (s == Show.RESOURCE) return h.kind() == Modrinth.Kind.RESOURCE;
		if (s == Show.SHADER) return h.kind() == Modrinth.Kind.SHADER;
		if (s == Show.MOD) return h.kind() == Modrinth.Kind.MOD;
		if (s == Show.FAVORITE) return Modrinth.favorite(h.id());
		if (s == Show.ACTIVE) return on;
		return true;
	}

	private static boolean matches(Modrinth.Hit h, String query) {
		if (query.isEmpty()) return true;
		for (String text : new String[] {h.title(), h.author(), h.description(), (Modrinth.installedFile(h.id()) != null ? Modrinth.installedFile(h.id()) : "")})
			if (text.toLowerCase(Locale.ROOT).contains(query)) return true;
		return false;
	}

	/**
	 * Tam listeden görünür satırları üretir. Dosya ve etkinlik bilgisi burada bir kez okunur;
	 * çizim sırasında sayılar yeniden hesaplanmaz. Favoriler her sıralamada en üstte kalır.
	 */
	private void refilter() {
		String query = Strings.strip(localSearch.value()).toLowerCase(Locale.ROOT);
		Map<String, Boolean> on = new HashMap<>();
		Map<String, Long> at = new HashMap<>();
		for (Modrinth.Hit h : installedAll) {
			on.put(h.id(), active(h));
			at.put(h.id(), Modrinth.installedAt(h.id()));
		}
		showCounts.clear();
		hits.clear();
		for (Modrinth.Hit h : installedAll) {
			boolean found = matches(h, query);
			for (Show s : Show.values()) if (found && shows(s, h, on.get(h.id()))) showCounts.merge(s, 1, Integer::sum);
			if (found && shows(show, h, on.get(h.id()))) hits.add(h);
		}
		Comparator<Modrinth.Hit> recent = Comparator.comparingLong((Modrinth.Hit h) -> at.get(h.id())).reversed();
		Comparator<Modrinth.Hit> order = localSort.equals("name") ? Comparator.comparing((Modrinth.Hit h) -> h.title().toLowerCase(Locale.ROOT))
			: localSort.equals("active") ? Comparator.comparing((Modrinth.Hit h) -> !on.get(h.id())).thenComparing(recent) : recent;
		order = Comparator.comparing((Modrinth.Hit h) -> !Modrinth.favorite(h.id())).thenComparing(order);
		// Etkinler görünümü türüne göre başlıklarla listelenir: modlar, shaderlar, kaynak paketleri.
		hits.sort(grouped() ? Comparator.<Modrinth.Hit>comparingInt(h -> group(h).ordinal()).thenComparing(order) : order);
		total = hits.size();
	}

	private static boolean grouped() { return tab == Tab.INSTALLED && show == Show.ACTIVE; }

	private static Show group(Modrinth.Hit h) {
		return h.kind() == Modrinth.Kind.MOD ? Show.MOD : h.kind() == Modrinth.Kind.SHADER ? Show.SHADER : Show.RESOURCE;
	}

	/** i. satırın üstünde tür başlığı var mı. */
	private boolean startsGroup(int i) { return grouped() && (i == 0 || group(hits.get(i)) != group(hits.get(i - 1))); }

	private void groupHeader(Gfx g, int i, int x1, int y, int x2) {
		Show kind = group(hits.get(i));
		int count = 0;
		for (Modrinth.Hit h : hits) if (group(h) == kind) count++;
		String label = L.t("modrinth.show." + kind.name().toLowerCase(Locale.ROOT)), n = Integer.toString(count);
		g.text(label, x1 + 2, y + 4, GREEN, false);
		int x = x1 + 8 + font().width(label);
		g.text(n, x, y + 4, DIM, false);
		g.fill(x + font().width(n) + 6, y + 8, x2, y + 9, RULE);
	}

	private void cycleLocalSort() {
		localSort = LOCAL_SORTS.get((LOCAL_SORTS.indexOf(localSort) + 1) % LOCAL_SORTS.size());
		refilter();
	}

	/** Bir işlemden sonra İndirilenler listesi güncel kalsın (etkinlik, favori, silme). */
	private Runnable thenRefresh(Runnable action) {
		if (action == null) return null;
		return () -> {
			action.run();
			if (tab == Tab.INSTALLED) load(false);
		};
	}

	private void select(Tab t) {
		tab = t;
		detail = null;
		zoom = null;
		showFilters = false;
		hits.clear();
		scroll = scrollTarget = sideScroll = sideTarget = 0;
		Modrinth.clearError();
		focus(field());
		load(false);
	}

	private void openDetail(Modrinth.Hit hit) {
		detail = hit;
		project = null;
		detailFailed = false;
		page = Page.BODY;
		lines = null;
		linesWidth = -1;
		scroll = scrollTarget = 0;
		focus(null);
		Modrinth.project(hit).whenComplete((result, error) -> Platform.game().execute(() -> {
			if (detail != hit) return;
			detailFailed = error != null;
			project = result;
		}));
	}

	private void closeDetail() {
		detail = null;
		zoom = null;
		scroll = scrollTarget = 0;
		focus(field());
		// Proje sayfasında favori/silme yapılmış olabilir.
		if (tab == Tab.INSTALLED) load(false);
	}

	@Override public void onClose() {
		if (zoom != null) zoom = null;
		else if (detail != null) closeDetail();
		else super.onClose();
	}

	/** Alt menüdeki düğme her durumda sekmeyi kapatır. */
	@Override protected void closeFromDock() { open(parent); }

	// --- Çizim ---

	@Override protected void draw(Gfx g, int mx, int my) {
		if (searchAt != 0 && System.currentTimeMillis() >= searchAt) {
			searchAt = 0;
			load(false);
		}
		placeFrame(800, 440);
		Theme.rounded(g, fx, fy, fx + fw, fy + fh, 7, BG);
		g.fill(fx + 7, fy, fx + fw - 7, fy + 1, Theme.withAlpha(GREEN, 0x90));
		header(g);
		if (detail != null) drawDetail(g);
		else drawBrowse(g);
		statusStrip(g);
		if (zoom != null) drawZoom(g);
	}

	private void header(Gfx g) {
		Theme.modrinthLogo(g, fx + 10, fy + 7, 16);
		String word = "modrinth";
		Theme.scaledText(g, word, fx + 30, fy + 9, 1.5f, GREEN, false);
		int x = fx + 30 + (int) (font().width(word) * 1.5f) + 12;
		for (Tab t : Tab.values()) {
			String label = L.t("modrinth.tab." + t.name().toLowerCase(Locale.ROOT));
			int w = font().width(label) + 14;
			boolean active = t == tab, hov = hit(x, fy + 7, x + w, fy + 23, () -> select(t));
			Theme.rounded(g, x, fy + 7, x + w, fy + 23, 8, active ? GREEN_SOFT : hov ? RAISED_HOVER : 0);
			g.text(label, x + 7, fy + 11, active ? GREEN : hov ? Theme.TEXT : SUB, false);
			x += w + 3;
		}
		if (iconButton(g, fx + fw - 24, fy + 7, 16, parent != null ? "back" : "close", this::closeFromDock)) tipNow(L.t(parent != null ? "common.back" : "common.close"));
		g.fill(fx + 1, fy + HEADER, fx + fw - 1, fy + HEADER + 1, RULE);
	}

	private boolean brandButton(Gfx g, int x1, int y1, int x2, int y2, String label, boolean brand, Runnable action, boolean clip) {
		boolean hov = action != null && (clip ? clipped(x1, y1, x2, y2, action) : hit(x1, y1, x2, y2, action));
		Theme.rounded(g, x1, y1, x2, y2, 4, brand ? (hov ? GREEN_HOVER : GREEN) : hov ? 0xFF3A3F47 : CONTROL);
		String text = Theme.ellipsize(label, x2 - x1 - 8);
		g.text(text, (x1 + x2 - font().width(text)) / 2, (y1 + y2) / 2 - 4, brand ? INK : action == null ? DIM : hov ? Theme.TEXT : SUB, false);
		return hov;
	}

	private boolean clipped(int x1, int y1, int x2, int y2, Runnable action) {
		int top = Math.max(y1, listY1), bottom = Math.min(y2, listY2);
		return bottom > top && action != null && hit(x1, top, x2, bottom, action);
	}

	private void statusStrip(Gfx g) {
		int x1 = fx + 12, x2 = fx + fw - 12, y = fy + fh - 15;
		String error = Modrinth.error();
		String credit = "modrinth.com";
		int creditX = x2 - font().width(credit) - 12;
		boolean link = hit(creditX, y - 1, x2, y + 10, () -> Platform.game().openUri("https://modrinth.com"));
		g.text(credit, creditX, y, link ? GREEN_HOVER : GREEN, false);
		PixelIcons.drawCentered(g, "external", x2 - 4, y + 4, 1, link ? GREEN_HOVER : GREEN);
		if (link) tipNow(L.t("modrinth.openSite"));
		int room = creditX - x1 - 10;
		if (error != null) {
			Runnable help = Support.opener(Support.discord().isEmpty() ? Support.website() : Support.discord());
			if (help != null) {
				room -= 58;
				brandButton(g, x1 + room + 4, y - 3, x1 + room + 54, y + 10, L.t("support.getHelp"), false, help, false);
			}
			g.text(Theme.ellipsize(error, room), x1, y, ORANGE, false);
			return;
		}
		String note = detail != null ? "" : tab != Tab.INSTALLED ? L.t("modrinth.results", String.format(Locale.ROOT, "%,d", total))
			: hits.size() == installedAll.size() ? L.t("modrinth.count", hits.size()) : L.t("modrinth.countOf", hits.size(), installedAll.size());
		String unofficial = L.t("modrinth.unofficial");
		g.text(Theme.ellipsize(note.isEmpty() ? unofficial : note + "  ·  " + unofficial, room), x1, y, DIM, false);
	}

	private void drawBrowse(Gfx g) {
		int x1 = fx + 12, x2 = fx + fw - 12, y = fy + HEADER + 7, bottom = fy + fh - 20;
		boolean filterable = tab != Tab.INSTALLED, narrow = fw < NARROW;
		int listRight = filterable && !narrow ? x2 - SIDE_W - 8 : x2;
		// Filtre paneli sağ sütunda en üstten başlar; şerit yalnızca liste sütununa çizilir.
		if (ModStore.pending() > 0 && ModStore.pending() != pendingDismissed) y = pendingBanner(g, x1, y, listRight);
		if (!filterable) {
			int sortW = 120, fieldRight = x2 - sortW - 4;
			textField(g, x1, y, fieldRight, y + 17, localSearch, 11, "search");
			String label = L.t("modrinth.sortLabel", L.t("modrinth.sort." + localSort));
			if (brandButton(g, fieldRight + 4, y, x2, y + 17, label, false, this::cycleLocalSort, false)) tipNow(L.t("modrinth.sortHint"));
			y = chips(g, x1, y + 22, x2) + 5;
		}
		if (filterable) {
			int sortW = 110, filterW = narrow ? 60 : 0, fieldRight = listRight - sortW - filterW - (narrow ? 8 : 4);
			textField(g, x1, y, fieldRight, y + 17, search, 11, "search");
			String label = L.t("modrinth.sortLabel", L.t("modrinth.sort." + sort));
			if (brandButton(g, fieldRight + 4, y, fieldRight + 4 + sortW, y + 17, label, false, this::cycleSort, false)) tipNow(L.t("modrinth.sortHint"));
			if (narrow) {
				int count = filters().size();
				brandButton(g, x2 - filterW, y, x2, y + 17, L.t("modrinth.filters") + (count > 0 ? " " + count : ""), showFilters, () -> showFilters = !showFilters, false);
			}
			y += 23;
		}
		if (filterable && !narrow) sidebar(g, listRight + 8, fy + HEADER + 7, x2, bottom);
		if (filterable && narrow && showFilters) {
			sidebar(g, x1, y, x2, bottom);
			return;
		}
		if (tab == Tab.SHADER && Modrinth.shadersSupported() && !Modrinth.irisLoaded()) y = irisBanner(g, x1, y, listRight);
		listY1 = y;
		listY2 = bottom;
		list(g, x1, listRight);
	}

	/** Tür/favori/etkin görünüm çipleri; sığmazsa alt satıra geçer. Alt kenarı döner. */
	private int chips(Gfx g, int x1, int y, int x2) {
		int x = x1;
		for (Show s : Show.values()) {
			String label = L.t("modrinth.show." + s.name().toLowerCase(Locale.ROOT));
			String count = Integer.toString(showCounts.getOrDefault(s, 0));
			boolean star = s == Show.FAVORITE;
			int w = font().width(label) + font().width(count) + 18 + (star ? 13 : 0);
			if (x > x1 && x + w > x2) {
				x = x1;
				y += 17;
			}
			boolean on = s == show, hov = hit(x, y, x + w, y + 14, () -> {
				show = s;
				scroll = scrollTarget = 0;
				refilter();
			});
			Theme.rounded(g, x, y, x + w, y + 14, 7, on ? GREEN_SOFT : hov ? RAISED_HOVER : RAISED);
			int tx = x + 7;
			if (star) {
				PixelIcons.drawCentered(g, "star", tx + 4, y + 7, 1, on ? GOLD : hov ? Theme.TEXT : DIM);
				tx += 13;
			}
			g.text(label, tx, y + 3, on ? GREEN : hov ? Theme.TEXT : SUB, false);
			g.text(count, tx + font().width(label) + 4, y + 3, on ? GREEN : DIM, false);
			x += w + 4;
		}
		return y + 14;
	}

	private void cycleSort() {
		sort = SORTS.get((SORTS.indexOf(sort) + 1) % SORTS.size());
		load(false);
	}

	/** Yeniden başlatınca uygulanacak mod değişiklikleri: şimdi yeniden başlat ya da sonra. */
	private int pendingBanner(Gfx g, int x1, int y, int x2) {
		Theme.rounded(g, x1, y, x2, y + 22, 4, GREEN_SOFT);
		boolean reachable = ModStore.reachable();
		String now = L.t(reachable ? "mods.restartNow" : "mods.quitGame"), later = L.t("mods.later");
		int laterW = font().width(later) + 16, nowW = font().width(now) + 16;
		int room = x2 - x1 - 20 - laterW - nowW;
		g.text(Theme.ellipsize(L.t(reachable ? "mods.pending" : "mods.pendingOffline", ModStore.pending()), room), x1 + 7, y + 7, Theme.TEXT, false);
		brandButton(g, x2 - 4 - laterW, y + 3, x2 - 4, y + 19, later, false, () -> pendingDismissed = ModStore.pending(), false);
		brandButton(g, x2 - 8 - laterW - nowW, y + 3, x2 - 8 - laterW, y + 19, now, true, QuickRestart::restart, false);
		return y + 28;
	}

	private int irisBanner(Gfx g, int x1, int y, int x2) {
		Theme.rounded(g, x1, y, x2, y + 22, 4, 0x30E5A04D);
		String text = L.t(Modrinth.irisInstalled() ? "modrinth.irisRestart" : Modrinth.sodiumLoaded() ? "modrinth.irisMissing" : "modrinth.sodiumMissing");
		boolean canInstall = Modrinth.sodiumLoaded() && !Modrinth.irisInstalled();
		int room = x2 - x1 - 12 - (canInstall ? 110 : 0);
		g.text(Theme.ellipsize(text, room), x1 + 7, y + 7, 0xFFE5C07A, false);
		if (canInstall) {
			boolean working = Modrinth.progress("iris") >= 0;
			brandButton(g, x2 - 104, y + 3, x2 - 4, y + 19, L.t(working ? "modrinth.installing" : "modrinth.installIris"), !working, working ? null : Modrinth::installIris, false);
		}
		return y + 28;
	}

	// --- Filtreler ---

	private void sidebar(Gfx g, int x1, int y1, int x2, int y2) {
		Theme.rounded(g, x1, y1, x2, y2, 5, 0xFF1B1E22);
		g.text(L.t("modrinth.filters"), x1 + 8, y1 + 7, Theme.TEXT, false);
		if (!filters().isEmpty()) {
			String clear = L.t("modrinth.clearFilters");
			int cx = x2 - font().width(clear) - 8;
			boolean hov = hit(cx, y1 + 5, x2 - 6, y1 + 17, () -> {
				filters().clear();
				load(false);
			});
			g.text(clear, cx, y1 + 7, hov ? GREEN_HOVER : GREEN, false);
		}
		sideY1 = y1 + 20;
		sideY2 = y2 - 4;
		int content = 0;
		for (Section section : sections()) content += FILTER_ROW + 3 + (COLLAPSED.contains(section.key) ? 0 : section.tags.size() * FILTER_ROW);
		sideMax = Math.max(0, content - (sideY2 - sideY1));
		sideTarget = Math.max(0, Math.min(sideMax, sideTarget));
		sideScroll += (sideTarget - sideScroll) * Math.min(1, dt * 16);
		int y = sideY1 - (int) Math.round(sideScroll);
		g.scissor(x1, sideY1, x2, sideY2);
		for (Section section : sections()) {
			boolean open = !COLLAPSED.contains(section.key);
			boolean hov = sideHit(x1, y, x2, y + FILTER_ROW, () -> {
				if (!COLLAPSED.remove(section.key)) COLLAPSED.add(section.key);
			});
			g.text(L.t("modrinth.section." + section.key), x1 + 8, y + 3, hov ? Theme.TEXT : SUB, false);
			g.text(open ? "−" : "+", x2 - 13, y + 3, DIM, false);
			y += FILTER_ROW;
			if (open) for (String tag : section.tags) {
				filterRow(g, tag, x1 + 8, y, x2 - 6);
				y += FILTER_ROW;
			}
			y += 3;
		}
		g.endScissor();
		if (sideMax > 0) {
			int track = sideY2 - sideY1, bar = Math.max(14, track * track / (content + 1)), barY = sideY1 + (int) ((track - bar) * (sideScroll / sideMax));
			g.fill(x2 - 3, barY, x2 - 1, barY + bar, Theme.withAlpha(GREEN, 0x90));
		}
	}

	private boolean sideHit(int x1, int y1, int x2, int y2, Runnable action) {
		int top = Math.max(y1, sideY1), bottom = Math.min(y2, sideY2);
		return bottom > top && hit(x1, top, x2, bottom, action);
	}

	private void filterRow(Gfx g, String tag, int x1, int y, int x2) {
		boolean on = filters().contains(tag);
		boolean hov = sideHit(x1, y, x2, y + FILTER_ROW, () -> {
			if (!filters().remove(tag)) filters().add(tag);
			searchAt = System.currentTimeMillis() + 150;
		});
		Theme.rounded(g, x1, y + 2, x1 + 9, y + 11, 2, on ? GREEN : hov ? 0xFF484E57 : CONTROL);
		if (on) {
			g.fill(x1 + 2, y + 6, x1 + 4, y + 8, INK);
			g.fill(x1 + 3, y + 7, x1 + 5, y + 9, INK);
			g.fill(x1 + 5, y + 5, x1 + 7, y + 7, INK);
			g.fill(x1 + 4, y + 6, x1 + 6, y + 8, INK);
		}
		g.text(L.t("modrinth.tag." + tag), x1 + 13, y + 3, on ? GREEN : hov ? Theme.TEXT : SUB, false);
	}

	// --- Liste ---

	private void list(Gfx g, int x1, int x2) {
		int contentH = hits.size() * ROW;
		for (int i = 0; i < hits.size(); i++) if (startsGroup(i)) contentH += GROUP;
		maxScroll = Math.max(0, contentH - (listY2 - listY1));
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
		scroll += (scrollTarget - scroll) * Math.min(1, dt * 16);
		if (!loading && tab != Tab.INSTALLED && hits.size() < total && scrollTarget >= maxScroll - ROW) load(true);
		int cx = (x1 + x2) / 2;
		if (shadersBlocked()) {
			PixelIcons.drawCentered(g, "sun", cx, listY1 + 24, 2, DIM);
			int line = listY1 + 42;
			for (String part : L.t("modrinth.shadersUnsupported", Platform.game().minecraftVersion()).split("(?<=\\.) ")) {
				Draw.centeredText(g, Theme.ellipsize(part, x2 - x1 - 8), cx, line, Theme.MUTED, true);
				line += 12;
			}
			return;
		}
		if (hits.isEmpty()) {
			String key = loading ? "modrinth.loading" : failed ? "modrinth.failed"
				: tab == Tab.INSTALLED ? (installedAll.isEmpty() ? "modrinth.noneInstalled" : show == Show.FAVORITE && Strings.isBlank(localSearch.value()) ? "modrinth.noFavorites" : show == Show.ACTIVE && Strings.isBlank(localSearch.value()) ? "modrinth.noActive" : "modrinth.noMatch")
				: "modrinth.empty";
			Draw.centeredText(g, L.t(key), cx, listY1 + 40, Theme.MUTED, true);
			return;
		}
		int right = x2 - 5;
		g.scissor(x1 - 1, listY1, x2 + 1, listY2);
		int y = listY1 - (int) Math.round(scroll);
		for (int i = 0; i < hits.size(); i++) {
			if (startsGroup(i)) {
				if (y + GROUP >= listY1 && y <= listY2) groupHeader(g, i, x1, y, right);
				y += GROUP;
			}
			if (y + ROW >= listY1 && y <= listY2) row(g, hits.get(i), x1, y, right);
			y += ROW;
		}
		g.endScissor();
		if (maxScroll > 0) {
			int trackH = listY2 - listY1, barH = Math.max(18, trackH * trackH / contentH), barY = listY1 + (int) ((trackH - barH) * (scroll / maxScroll));
			g.fill(x2 - 2, barY, x2, barY + barH, Theme.withAlpha(GREEN, 0x90));
		}
	}

	/** Testler için: bir sonucun ana düğmesinin yazısı. */
	String actionLabel(Modrinth.Hit h) { return action(h).label; }

	/** PClient'ta karşılığı olan modun modülü; yoksa null. */
	private static Module duplicate(Modrinth.Hit h) {
		String id = ModDuplicates.moduleFor(h.slug());
		return id == null ? null : ModuleManager.byId(id);
	}

	/**
	 * Modun ana düğmesi: PClient'ta zaten varsa modülü açar, performans paketindeyse pasif; kuruluysa
	 * aç/kapat, değilse indir. Değişiklikler yeniden başlatınca geçerli olur.
	 */
	private Act modAction(Modrinth.Hit h) {
		if (INSTALLING.contains(h.id())) return new Act(L.t("modrinth.installing"), false, null);
		if (ModStore.installed(h.id())) {
			boolean on = ModStore.enabled(h.id());
			return new Act(L.t(on ? "modrinth.disable" : "modrinth.enable"), !on, () -> modChange(h, ModStore.toggle(h.id(), !on)));
		}
		// Performans paketini reddeden oyuncu bu modları buradan kurabilir; yalnızca yüklüyse "zaten kurulu".
		if (ModDuplicates.performancePack(h.slug()) && Platform.game().isModLoaded(ModDuplicates.fabricId(h.slug())))
			return new Act(L.t("mods.performancePack"), false, null);
		if (ModDuplicates.moduleFor(h.slug()) != null) {
			Module module = duplicate(h);
			return new Act(L.t("mods.openModule"), false, module == null ? null : () -> open(new ModuleSettingsScreen(module, this)));
		}
		return new Act(L.t("modrinth.download"), true, () -> installMod(h, null));
	}

	/** PClient'taki bir özelliğin kopyası olsa da oyuncu isterse orijinal mod kurulur (onaylı). */
	private void forceInstall(Modrinth.Hit h, String version) {
		Module module = duplicate(h);
		String name = module == null ? h.title() : L.t("module." + module.id + ".name");
		askConfirm("download", L.t("mods.forceTitle"), L.t("mods.forceText", h.title(), name), L.t("mods.forceInstall"), () -> installMod(h, version));
	}

	private void installMod(Modrinth.Hit h, String version) {
		INSTALLING.add(h.id());
		Modrinth.clearError();
		modChange(h, ModStore.install(h.id(), version).whenComplete((v, e) -> INSTALLING.remove(h.id())));
	}

	/** Bir mod işleminin sonucu: hata durum satırına yazılır, başarıda liste yenilenir. */
	private void modChange(Modrinth.Hit h, java.util.concurrent.CompletableFuture<Void> work) {
		work.whenComplete((v, e) -> Platform.game().execute(() -> {
			if (e != null) {
				String message = Bridge.message(e);
				Modrinth.fail(message == null ? L.t("mods.launcherClosed") : h.title() + ": " + message);
			}
			if (tab == Tab.INSTALLED) load(false);
		}));
	}

	/** Buradan indirilen mod, kaynak paketi ya da shader kaldırılabilir mi (etkin olsa da). */
	private static boolean removable(Modrinth.Hit h) {
		return h.kind() == Modrinth.Kind.MOD ? ModStore.installed(h.id()) && !INSTALLING.contains(h.id()) : Modrinth.removable(h.id());
	}

	private void askRemove(Modrinth.Hit h) {
		boolean mod = h.kind() == Modrinth.Kind.MOD;
		askConfirm("trash", L.t("modrinth.removeTitle"), L.t(mod ? "modrinth.removeModText" : "modrinth.removeText", h.title()), L.t("modrinth.remove"), () -> {
			Modrinth.clearError();
			if (mod) {
				modChange(h, ModStore.remove(h.id()));
				return;
			}
			Modrinth.remove(h);
			if (tab == Tab.INSTALLED) load(false);
		});
	}

	/** Kırmızı yazılı kaldırma düğmesi. */
	private void removeButton(Gfx g, Modrinth.Hit h, int x1, int y1, int x2, int y2, boolean clip) {
		boolean hov = clip ? clipped(x1, y1, x2, y2, () -> askRemove(h)) : hit(x1, y1, x2, y2, () -> askRemove(h));
		Theme.rounded(g, x1, y1, x2, y2, 4, hov ? Theme.withAlpha(RED, 0x40) : CONTROL);
		int cy = (y1 + y2) / 2;
		if (x2 - x1 < 24) PixelIcons.drawCentered(g, "trash", (x1 + x2) / 2, cy, 1, RED);
		else {
			String text = Theme.ellipsize(L.t("modrinth.remove"), x2 - x1 - 8);
			g.text(text, (x1 + x2 - font().width(text)) / 2, cy - 4, RED, false);
		}
		if (hov) tipNow(L.t(h.kind() == Modrinth.Kind.MOD ? "mods.remove" : "modrinth.removePack"));
	}

	/** Paketin durumuna göre ana düğme: indir, indiriliyor, etkinleştir ya da kapat. */
	private Act action(Modrinth.Hit h) {
		if (h.kind() == Modrinth.Kind.MOD) return modAction(h);
		String file = Modrinth.installedFile(h.id());
		boolean resource = h.kind() == Modrinth.Kind.RESOURCE;
		boolean active = file != null && (resource ? Modrinth.resourceActive(file) : Modrinth.shaderActive(file));
		int progress = Modrinth.progress(h.id());
		if (progress >= 0) return new Act(progress + "%", false, null);
		if (file == null && !resource && !Modrinth.shadersSupported()) return new Act(L.t("modrinth.notSupported"), false, null);
		if (file == null) return new Act(L.t("modrinth.download"), true, () -> install(h, null));
		if (!resource && !Modrinth.irisLoaded()) return new Act(L.t("modrinth.installed"), false, null);
		return new Act(L.t(active ? "modrinth.disable" : "modrinth.enable"), !active, () -> {
			if (resource) Modrinth.toggleResource(file);
			else Modrinth.toggleShader(file);
		});
	}

	private void install(Modrinth.Hit h, Modrinth.Release release) {
		Modrinth.install(h, release).whenComplete((v, e) -> Platform.game().execute(() -> {
			if (tab == Tab.INSTALLED) load(false);
		}));
	}

	private void row(Gfx g, Modrinth.Hit h, int x1, int y, int x2) {
		boolean inList = mouseY >= listY1 && mouseY < listY2 && hover(x1, y, x2, y + ROW - 4);
		if (!Modrinth.local(h.id())) clipped(x1, y, x2, y + ROW - 4, () -> openDetail(h));
		Theme.rounded(g, x1, y, x2, y + ROW - 4, 5, inList ? RAISED_HOVER : RAISED);
		icon(g, h, x1 + 5, y + 5, 40);
		int bw = 84, bx = x2 - bw - 6, by = y + 27;
		Act act = action(h);
		brandButton(g, bx, by, bx + bw, by + 17, act.label, act.brand, thenRefresh(act.run), true);
		String file = Modrinth.installedFile(h.id());
		if (file != null && tab == Tab.INSTALLED) favoriteStar(g, h, x2 - 17, y + 4, true);
		boolean active = active(h);
		int tagRight = bx - 4;
		if (removable(h)) {
			int rw = x2 - x1 >= 290 ? Math.max(44, font().width(L.t("modrinth.remove")) + 12) : 17;
			removeButton(g, h, bx - 4 - rw, by, bx - 4, by + 17, true);
			tagRight = bx - 8 - rw;
		}
		if (h.downloads() > 0) {
			String count = compact(h.downloads()), stars = compact(h.follows());
			int sx = x2 - 6 - font().width(stars);
			g.text(stars, sx, y + 8, SUB, false);
			PixelIcons.drawCentered(g, "star", sx - 7, y + 12, 1, DIM);
			int dx = sx - 18 - font().width(count);
			g.text(count, dx, y + 8, SUB, false);
			PixelIcons.drawCentered(g, "download", dx - 7, y + 12, 1, DIM);
		}
		int tx = x1 + 52, room = bx - tx - 24;
		int nameRoom = Math.max(40, x2 - 100 - tx);
		String title = Theme.ellipsize(h.title(), nameRoom);
		g.text(title, tx, y + 7, inList ? GREEN : Theme.TEXT, false);
		String by2 = Modrinth.local(h.id()) ? L.t("modrinth.local") : h.author().isEmpty() ? "" : L.t("modrinth.by", h.author());
		g.text(Theme.ellipsize(by2, Math.max(0, nameRoom - font().width(title) - 6)), tx + font().width(title) + 6, y + 7, DIM, false);
		g.text(Theme.ellipsize(h.description(), room + 18), tx, y + 19, SUB, false);
		int cx = tx;
		if (tab == Tab.INSTALLED) {
			// İndirilen paketlerde etiket yerine tür, durum ve sürüm gösterilir.
			String kindKey = h.kind() == Modrinth.Kind.SHADER ? "modrinth.kind.shader" : h.kind() == Modrinth.Kind.MOD ? "modrinth.kind.mod" : "modrinth.kind.resource";
			cx = badge(g, L.t(kindKey), cx, y + 33, tagRight, SUB, 0x22FFFFFF);
			if (active) cx = badge(g, L.t("modrinth.activeBadge"), cx, y + 33, tagRight, GREEN, GREEN_SOFT);
			String number = Modrinth.installedNumber(h.id());
			if (!number.isEmpty()) badge(g, "v" + number, cx, y + 33, tagRight, DIM, 0x14FFFFFF);
			return;
		}
		for (String c : h.categories()) {
			String label = L.t("modrinth.tag." + c);
			// "minecraft", "iris" gibi yükleyici etiketleri filtre değildir, gösterilmez.
			if (label.startsWith("pclient.")) continue;
			int w = (int) (font().width(label) * 0.75f) + 8;
			if (cx + w > tagRight) break;
			Theme.rounded(g, cx, y + 33, cx + w, y + 44, 3, 0x22FFFFFF);
			Theme.scaledText(g, label, cx + 4, y + 35.5f, 0.75f, SUB, false);
			cx += w + 3;
		}
	}

	/** Küçük etiket rozeti; sığmazsa çizilmez. Sonraki rozetin x'ini döner. */
	private int badge(Gfx g, String label, int x, int y, int limit, int color, int fill) {
		int w = (int) (font().width(label) * 0.75f) + 8;
		if (x + w > limit) return x;
		Theme.rounded(g, x, y, x + w, y + 11, 3, fill);
		Theme.scaledText(g, label, x + 4, y + 2.5f, 0.75f, color, false);
		return x + w + 3;
	}

	/** Favori yıldızı: doluysa altın, değilse soluk; tıklayınca durum değişir. */
	private void favoriteStar(Gfx g, Modrinth.Hit h, int x, int y, boolean inList) {
		boolean fav = Modrinth.favorite(h.id());
		Runnable toggle = () -> {
			Modrinth.toggleFavorite(h.id());
			if (tab == Tab.INSTALLED && detail == null) refilter();
		};
		boolean hov = inList ? clipped(x, y, x + 13, y + 13, toggle) : hit(x, y, x + 13, y + 13, toggle);
		if (hov) Theme.rounded(g, x, y, x + 13, y + 13, 3, 0x22FFFFFF);
		PixelIcons.drawCentered(g, "star", x + 7, y + 7, 1, fav ? GOLD : hov ? Theme.TEXT : 0xFF555B64);
		if (hov) tipNow(L.t(fav ? "modrinth.unfavorite" : "modrinth.favorite"));
	}

	private void icon(Gfx g, Modrinth.Hit h, int x, int y, int size) {
		PcTextures.Image image = null;
		if (!h.icon().isEmpty()) {
			String key = "mr:" + h.icon();
			imageKeys.add(key);
			image = PcTextures.get(key, () -> Modrinth.icon(h.icon()));
		}
		if (image != null) image.blit(g, x, y, size, size);
		else {
			Theme.rounded(g, x, y, x + size, y + size, 4, 0x20FFFFFF);
			PixelIcons.drawCentered(g, h.kind() == Modrinth.Kind.SHADER ? "sun" : h.kind() == Modrinth.Kind.MOD ? "puzzle" : "image", x + size / 2, y + size / 2, 2, DIM);
		}
	}

	private static String compact(long n) {
		if (n >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", n / 1_000_000.0);
		if (n >= 1_000) return String.format(Locale.ROOT, "%.0fK", n / 1_000.0);
		return Long.toString(n);
	}

	// --- Proje sayfası ---

	private void drawDetail(Gfx g) {
		int x1 = fx + 12, x2 = fx + fw - 12, y = fy + HEADER + 7;
		if (iconButton(g, x1, y, 16, "back", this::closeDetail)) tipNow(L.t("common.back"));
		icon(g, detail, x1 + 22, y, 40);
		int tx = x1 + 70, bw = 104, bx = x2 - bw;
		int room = bx - tx - 8;
		Theme.scaledText(g, Theme.ellipsize(detail.title(), (int) (room / 1.25f)), tx, y + 1, 1.25f, Theme.TEXT, false);
		g.text(Theme.ellipsize(L.t("modrinth.by", detail.author()), room), tx, y + 15, SUB, false);
		g.text(Theme.ellipsize(detail.description(), room), tx, y + 27, DIM, false);
		Act act = action(detail);
		brandButton(g, bx, y, x2, y + 20, act.label, act.brand, act.run, false);
		if (Modrinth.installedFile(detail.id()) != null) favoriteStar(g, detail, bx - 18, y + 3, false);
		boolean removable = removable(detail);
		if (removable) removeButton(g, detail, bx, y + 44, x2, y + 60, false);
		brandButton(g, bx, y + 24, x2, y + 40, L.t("modrinth.openWeb"), false, () -> Platform.game().openUri("https://modrinth.com/project/" + detail.id()), false);
		boolean copy = detail.kind() == Modrinth.Kind.MOD && ModDuplicates.moduleFor(detail.slug()) != null
			&& !ModStore.installed(detail.id()) && !INSTALLING.contains(detail.id());
		if (copy) {
			Modrinth.Hit shown = detail;
			brandButton(g, bx, y + 44, x2, y + 60, L.t("mods.forceInstall"), false, () -> forceInstall(shown, null), false);
		}
		y += copy || removable ? 67 : 47;
		int tabs = x1;
		for (Page p : Page.values()) {
			String label = L.t("modrinth.page." + p.name().toLowerCase(Locale.ROOT)) + (project == null ? "" : p == Page.GALLERY ? " " + project.gallery().size()
				: p == Page.VERSIONS ? " " + project.releases().size() : "");
			int w = font().width(label) + 14;
			boolean active = p == page, hov = hit(tabs, y, tabs + w, y + 15, () -> {
				page = p;
				scroll = scrollTarget = 0;
			});
			g.text(label, tabs + 7, y + 3, active ? GREEN : hov ? Theme.TEXT : SUB, false);
			if (active) g.fill(tabs + 3, y + 13, tabs + w - 3, y + 15, GREEN);
			tabs += w + 2;
		}
		y += 15;
		g.fill(x1, y, x2, y + 1, RULE);
		y += 5;
		listY1 = y;
		listY2 = fy + fh - 20;
		boolean wide = fw >= NARROW;
		int contentRight = wide ? x2 - SIDE_W - 8 : x2;
		if (project == null) {
			Draw.centeredText(g, L.t(detailFailed ? "modrinth.failed" : "modrinth.loading"), (x1 + contentRight) / 2, listY1 + 30, Theme.MUTED, true);
			return;
		}
		if (wide) info(g, contentRight + 8, listY1, x2, listY2);
		int contentH = page == Page.BODY ? bodyHeight(contentRight - x1 - 8)
			: page == Page.GALLERY ? galleryHeight(contentRight - x1 - 8) : project.releases().size() * 28;
		maxScroll = Math.max(0, contentH - (listY2 - listY1));
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
		scroll += (scrollTarget - scroll) * Math.min(1, dt * 16);
		int top = listY1 - (int) Math.round(scroll);
		g.scissor(x1 - 1, listY1, contentRight + 1, listY2);
		if (page == Page.BODY) drawBody(g, x1, top);
		else if (page == Page.GALLERY) drawGallery(g, x1, top, contentRight - x1 - 8);
		else drawVersions(g, x1, top, contentRight - 6);
		g.endScissor();
		if (maxScroll > 0) {
			int trackH = listY2 - listY1, barH = Math.max(18, trackH * trackH / contentH), barY = listY1 + (int) ((trackH - barH) * (scroll / maxScroll));
			g.fill(contentRight - 2, barY, contentRight, barY + barH, Theme.withAlpha(GREEN, 0x90));
		}
	}

	private int bodyHeight(int width) {
		if (lines == null || linesWidth != width) {
			lines = new ArrayList<>();
			linesWidth = width;
			for (MarkdownText.Block block : MarkdownText.parse(project.body())) {
				MarkdownText.Kind kind = block.kind();
				if (kind == MarkdownText.Kind.RULE) lines.add(new Line(null, 0, 0, 10, true));
				else if (kind == MarkdownText.Kind.HEADING) {
					lines.add(new Line(null, 0, 0, 4, false));
					// Başlık kalın: § biçim kodu bölünen her satırda korunur.
					for (String s : font().split("§l" + block.text(), width)) lines.add(new Line(s, Theme.TEXT, 0, 12, false));
					lines.add(new Line(null, 0, 0, 2, false));
				} else if (kind == MarkdownText.Kind.BULLET) {
					boolean first = true;
					for (String s : font().split(block.text(), width - 10)) {
						lines.add(new Line(s, SUB, first ? 10 : -10, 10, false));
						first = false;
					}
					lines.add(new Line(null, 0, 0, 2, false));
				} else {
					for (String s : font().split(block.text(), width)) lines.add(new Line(s, SUB, 0, 10, false));
					lines.add(new Line(null, 0, 0, 6, false));
				}
			}
			if (lines.isEmpty()) lines.add(new Line(font().split(detail.description(), width).get(0), SUB, 0, 10, false));
		}
		return lines.stream().mapToInt(Line::height).sum();
	}

	private void drawBody(Gfx g, int x, int y) {
		for (Line line : lines) {
			if (y + line.height >= listY1 && y <= listY2) {
				if (line.rule) g.fill(x, y + 4, x + linesWidth, y + 5, RULE);
				else if (line.text != null) {
					// Madde işaretinin devam satırları (negatif girinti) aynı hizada başlar.
					if (line.indent > 0) g.fill(x + 3, y + 3, x + 6, y + 6, GREEN);
					g.text(line.text, x + Math.abs(line.indent), y, line.color, false);
				}
			}
			y += line.height;
		}
	}

	private int galleryColumns(int width) { return width >= 330 ? 3 : 2; }

	private int galleryCellH(int width) {
		int columns = galleryColumns(width);
		return ((width - (columns - 1) * 6) / columns) * 9 / 16;
	}

	private int galleryHeight(int width) {
		int size = project.gallery().size(), rows = (size + galleryColumns(width) - 1) / galleryColumns(width);
		return size == 0 ? 40 : rows * (galleryCellH(width) + 6);
	}

	private void drawGallery(Gfx g, int x, int y, int width) {
		List<Modrinth.Shot> gallery = project.gallery();
		if (gallery.isEmpty()) {
			Draw.centeredText(g, L.t("modrinth.noGallery"), x + width / 2, y + 16, Theme.MUTED, true);
			return;
		}
		int columns = galleryColumns(width), cellH = galleryCellH(width), cellW = (width - (columns - 1) * 6) / columns;
		for (int i = 0; i < gallery.size(); i++) {
			Modrinth.Shot shot = gallery.get(i);
			int cx = x + (i % columns) * (cellW + 6), cy = y + (i / columns) * (cellH + 6);
			if (cy + cellH < listY1 || cy > listY2) continue;
			boolean hov = mouseY >= listY1 && mouseY < listY2 && hover(cx, cy, cx + cellW, cy + cellH);
			clipped(cx, cy, cx + cellW, cy + cellH, () -> zoom = shot);
			g.fill(cx, cy, cx + cellW, cy + cellH, 0xFF0D0F12);
			PcTextures.Image image = galleryImage(shot.url(), 512);
			if (image != null) image.cover(g, cx, cy, cellW, cellH);
			else PixelIcons.drawCentered(g, "image", cx + cellW / 2, cy + cellH / 2, 2, DIM);
			if (hov) g.outline(cx, cy, cellW, cellH, GREEN);
		}
	}

	private PcTextures.Image galleryImage(String url, int size) {
		String key = "mrg:" + size + ":" + url;
		imageKeys.add(key);
		return PcTextures.get(key, () -> Modrinth.image(url, size));
	}

	private void drawVersions(Gfx g, int x1, int y, int x2) {
		List<Modrinth.Release> releases = project.releases();
		if (releases.isEmpty()) {
			Draw.centeredText(g, L.t("modrinth.noVersions"), (x1 + x2) / 2, y + 16, Theme.MUTED, true);
			return;
		}
		String installed = Modrinth.installedVersion(detail.id());
		boolean busy = Modrinth.progress(detail.id()) >= 0;
		for (Modrinth.Release release : releases) {
			if (y + 28 >= listY1 && y <= listY2) {
				Theme.rounded(g, x1, y, x2, y + 25, 4, RAISED);
				int badgeColor = release.type().equals("release") ? GREEN : release.type().equals("beta") ? ORANGE : RED;
				String badge = L.t("modrinth.release." + release.type());
				int bw = font().width(badge) + 8;
				Theme.rounded(g, x1 + 5, y + 7, x1 + 5 + bw, y + 18, 3, Theme.withAlpha(badgeColor, 0x38));
				g.text(badge, x1 + 9, y + 9, badgeColor, false);
				int tx = x1 + bw + 11, buttonX = x2 - 74;
				String meta = L.t("modrinth.versionMeta", compact(release.downloads()), release.date());
				int room = buttonX - tx - 8 - font().width(meta);
				g.text(Theme.ellipsize(release.name().isEmpty() ? release.number() : release.name(), Math.max(0, room)), tx, y + 9, Theme.TEXT, false);
				g.text(meta, buttonX - 6 - font().width(meta), y + 9, DIM, false);
				boolean current = release.id().equals(installed);
				Runnable get = () -> install(detail, release);
				if (detail.kind() == Modrinth.Kind.MOD) {
					Modrinth.Hit shown = detail;
					busy = INSTALLING.contains(shown.id());
					current = false;
					get = ModDuplicates.performancePack(shown.slug()) && Platform.game().isModLoaded(ModDuplicates.fabricId(shown.slug())) ? null
						: ModDuplicates.moduleFor(shown.slug()) != null ? () -> forceInstall(shown, release.id()) : () -> installMod(shown, release.id());
				}
				boolean blocked = detail.kind() == Modrinth.Kind.SHADER && !Modrinth.shadersSupported();
				if (blocked) get = null;
				brandButton(g, buttonX, y + 4, x2 - 5, y + 21, L.t(current ? "modrinth.installed" : blocked ? "modrinth.notSupported" : "modrinth.download"), !current && get != null, current || busy ? null : get, true);
			}
			y += 28;
		}
	}

	private void info(Gfx g, int x1, int y1, int x2, int y2) {
		Theme.rounded(g, x1, y1, x2, y2, 5, 0xFF1B1E22);
		int x = x1 + 8, w = x2 - x1 - 16, y = y1 + 8;
		y = fact(g, "modrinth.info.downloads", String.format(Locale.ROOT, "%,d", detail.downloads()), x, y, w);
		y = fact(g, "modrinth.info.followers", String.format(Locale.ROOT, "%,d", project.followers()), x, y, w);
		y = fact(g, "modrinth.info.updated", project.updated(), x, y, w);
		y = fact(g, "modrinth.info.published", project.published(), x, y, w);
		if (!project.license().isEmpty()) y = fact(g, "modrinth.info.license", project.license(), x, y, w);
		y += 2;
		int lx = x;
		for (String[] link : new String[][] {{"modrinth.link.source", project.source()}, {"modrinth.link.issues", project.issues()}, {"modrinth.link.wiki", project.wiki()}, {"modrinth.link.discord", project.discord()}}) {
			if (link[1].isEmpty() || !link[1].startsWith("http") || y + 11 > y2) continue;
			String label = L.t(link[0]);
			int lw = font().width(label);
			if (lx + lw > x + w) {
				lx = x;
				y += 11;
			}
			URI uri = URI.create(link[1]);
			boolean hov = hit(lx, y - 1, lx + lw, y + 10, () -> Platform.game().openUri(uri.toString()));
			g.text(label, lx, y, hov ? GREEN_HOVER : GREEN, false);
			lx += lw + 8;
		}
	}

	private int fact(Gfx g, String key, String value, int x, int y, int w) {
		g.text(L.t(key), x, y, DIM, false);
		g.text(Theme.ellipsize(value, w), x, y + 10, Theme.TEXT, false);
		return y + 24;
	}

	private void drawZoom(Gfx g) {
		g.nextLayer();
		hit(0, 0, width, height, () -> zoom = null);
		g.fill(0, 0, width, height, 0xE0000000);
		PcTextures.Image image = galleryImage(zoom.full(), 1024);
		if (image == null) image = galleryImage(zoom.url(), 512);
		if (image != null) image.contain(g, 24, 16, width - 48, height - 40);
		else Draw.centeredText(g, L.t("modrinth.loading"), width / 2, height / 2, Theme.MUTED, true);
		if (!zoom.title().isEmpty()) Draw.centeredText(g, zoom.title(), width / 2, height - 18, Theme.TEXT, true);
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		if (detail == null && tab != Tab.INSTALLED && y >= sideY1 && y < sideY2 && x >= fx + fw - 12 - SIDE_W) sideTarget = Math.max(0, Math.min(sideMax, sideTarget - v * 26));
		else scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - v * 30));
		return true;
	}

	@Override public void removed() {
		super.removed();
		imageKeys.forEach(PcTextures::release);
		imageKeys.clear();
	}
}
