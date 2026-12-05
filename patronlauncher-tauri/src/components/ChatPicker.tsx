import { useEffect, useRef, useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import { t, msg, locale } from "../i18n";
import { EMOJI, pushRecent, RECENT_KEY } from "../emoji";
import ModImage from "./ModImage";

/** Seçicinin verdiği GIF: sağlayıcı adresi (site doğrular) ve sitenin vekil önizlemesi. */
export type GifPick = { id: string; url: string; w: number; h: number; src: string; preview: string };

const GROUP: Record<string, string> = {
  recent: msg("Son kullanılanlar"),
  smileys: msg("İfadeler"),
  people: msg("İnsanlar"),
  hearts: msg("Kalpler"),
  animals: msg("Hayvanlar ve doğa"),
  food: msg("Yiyecek"),
  activity: msg("Oyun ve etkinlik"),
  travel: msg("Seyahat ve yerler"),
  objects: msg("Nesneler"),
  symbols: msg("Semboller"),
};

const recent = (): string[] => {
  try {
    const r = JSON.parse(localStorage.getItem(RECENT_KEY) ?? "[]");
    return Array.isArray(r) ? r.filter((x): x is string => typeof x === "string").slice(0, 24) : [];
  } catch {
    return [];
  }
};

/**
 * Discord tarzı emoji / GIF seçici (yazma kutusunun sağ altından açılır). Emoji listesi yereldir; son kullanılanlar
 * yalnızca bu bilgisayarda tutulur. GIF araması ve önizlemeler sitenin vekilinden gelir: oyuncunun adresi sağlayıcıya gitmez.
 */
export default function ChatPicker({
  tab,
  setTab,
  gifs,
  onEmoji,
  onGif,
  close,
}: {
  tab: "emoji" | "gif";
  setTab: (t: "emoji" | "gif") => void;
  gifs: boolean;
  onEmoji: (e: string) => void;
  onGif: (g: GifPick) => void;
  close: () => void;
}) {
  const root = useRef<HTMLDivElement>(null);
  const grid = useRef<HTMLDivElement>(null);
  const [recents, setRecents] = useState(recent);
  const [q, setQ] = useState("");
  const [items, setItems] = useState<GifPick[] | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    const down = (e: PointerEvent) => {
      const el = e.target as HTMLElement;
      if (root.current && !root.current.contains(el) && !el.closest("[data-pick]")) close();
    };
    const key = (e: KeyboardEvent) => e.key === "Escape" && close();
    document.addEventListener("pointerdown", down);
    document.addEventListener("keydown", key);
    return () => {
      document.removeEventListener("pointerdown", down);
      document.removeEventListener("keydown", key);
    };
  }, [close]);

  useEffect(() => {
    if (tab !== "gif") return;
    let alive = true;
    const id = setTimeout(() => {
      setItems(null);
      setFailed(false);
      invoke<{ items: GifPick[] }>("social_api", {
        method: "GET",
        path: `/api/social/gif?locale=${locale().startsWith("tr") ? "tr" : "en"}&q=${encodeURIComponent(q.trim())}`,
        body: null,
      })
        .then((r) => alive && setItems(r.items ?? []))
        .catch(() => {
          if (!alive) return;
          setItems([]);
          setFailed(true);
        });
    }, q ? 350 : 0);
    return () => {
      alive = false;
      clearTimeout(id);
    };
  }, [tab, q]);

  const pickEmoji = (e: string) => {
    const next = pushRecent(recent(), e);
    try {
      localStorage.setItem(RECENT_KEY, JSON.stringify(next));
    } catch {
      /* yer yoksa önemsiz */
    }
    setRecents(next);
    onEmoji(e);
  };
  const groups = [{ id: "recent", icon: "🕘", list: recents }, ...EMOJI].filter((g) => g.list.length);
  const cols: GifPick[][] = [[], []];
  const heights = [0, 0];
  for (const it of items ?? []) {
    const c = heights[0] <= heights[1] ? 0 : 1;
    cols[c].push(it);
    heights[c] += it.h / Math.max(1, it.w);
  }

  return (
    <div className="so-picker" ref={root} role="dialog" aria-label={t("Emoji")}>
      <div className="so-picker-tabs" role="tablist">
        <button type="button" role="tab" aria-selected={tab === "emoji"} onClick={() => setTab("emoji")}>
          {t("Emoji")}
        </button>
        {gifs && (
          <button type="button" role="tab" aria-selected={tab === "gif"} onClick={() => setTab("gif")}>
            GIF
          </button>
        )}
      </div>
      {tab === "emoji" ? (
        <div className="so-picker-pane">
          <div className="so-emoji-cats">
            {groups.map((g) => (
              <button
                key={g.id}
                type="button"
                title={t(GROUP[g.id] ?? g.id)}
                onClick={() => {
                  const head = grid.current?.querySelector(`[data-group="${g.id}"]`) as HTMLElement | null;
                  if (head && grid.current) grid.current.scrollTo({ top: head.offsetTop - grid.current.offsetTop, behavior: "smooth" });
                }}
              >
                {g.icon}
              </button>
            ))}
          </div>
          <div className="so-emoji-grid" ref={grid}>
            {groups.map((g) => (
              <section key={g.id}>
                <h4 data-group={g.id}>{t(GROUP[g.id] ?? g.id)}</h4>
                <div className="so-emo-row">
                  {g.list.map((e) => (
                    <button key={e} type="button" onClick={() => pickEmoji(e)}>
                      {e}
                    </button>
                  ))}
                </div>
              </section>
            ))}
          </div>
        </div>
      ) : (
        <div className="so-picker-pane">
          <input className="so-field" type="search" autoFocus maxLength={60} value={q} placeholder={t("GIF ara")} onChange={(e) => setQ(e.target.value)} />
          <div className="so-gif-grid">
            {items === null ? (
              <p className="so-muted">{t("Yükleniyor…")}</p>
            ) : items.length === 0 ? (
              <p className="so-muted">{failed ? t("GIF'ler şu an yüklenemiyor.") : t("Sonuç bulunamadı.")}</p>
            ) : (
              cols.map((col, i) => (
                <div key={i} className="so-gif-col">
                  {col.map((it) => (
                    <button key={it.id + it.url} type="button" style={{ aspectRatio: `${it.w} / ${it.h}` }} onClick={() => onGif(it)}>
                      <ModImage src={it.preview} alt="GIF" silent />
                    </button>
                  ))}
                </div>
              ))
            )}
          </div>
          <p className="so-gif-credit">{t("KLIPY ile")}</p>
        </div>
      )}
    </div>
  );
}
