import { useRef, useState } from "react";
import { t } from "../i18n";
import type { Account, Snapshot } from "../types/core";
import type { Run } from "../backend";
import SkinHead from "../pclient/SkinHead";
import "../styles/account-manager.css";

/** Yerel hesap sınırı (çekirdek: model::LOCAL_ACCOUNT_LIMIT). */
export const LOCAL_ACCOUNT_LIMIT = 50;

/** Aramaya uyan hesaplar (kayıtlı sırayla, gizliler dahil). */
export function visibleAccounts(accounts: Account[], query: string): Account[] {
  const q = query.trim().toLowerCase();
  return q ? accounts.filter((a) => a.name.toLowerCase().includes(q)) : accounts;
}

/** Hesap menülerinde gösterilenler: gizlenmemişler ve (gizli olsa da) seçili hesap. */
export function menuAccounts(s: Snapshot): Account[] {
  return s.accounts.filter((a) => !a.hidden || a.id === s.selected_account);
}

/** Sayfaların ortak durumu: arama ve görünen liste. */
export function useAccountView(s: Snapshot) {
  const [query, setQuery] = useState("");
  return { query, setQuery, view: visibleAccounts(s.accounts, query) };
}

/** Arama, yerel hesap sayacı ve A→Z düğmesi. */
export function AccountToolbar({
  s,
  run,
  query,
  setQuery,
  disabled,
}: {
  s: Snapshot;
  run: Run;
  query: string;
  setQuery: (q: string) => void;
  disabled: boolean;
}) {
  const locals = s.accounts.filter((a) => a.kind === "Local").length;
  return (
    <div className="am-toolbar">
      <input
        className="am-search"
        type="search"
        aria-label={t("Hesap ara")}
        placeholder={t("Hesap ara")}
        value={query}
        onChange={(e) => setQuery(e.target.value)}
      />
      <span className={"am-count" + (locals >= LOCAL_ACCOUNT_LIMIT ? " full" : "")}>
        {t("Yerel hesap: {count} / {limit}", { count: locals, limit: LOCAL_ACCOUNT_LIMIT })}
      </span>
      <button
        className="am-sort"
        disabled={disabled || s.accounts.length < 2}
        title={t("Hesapları ada göre sırala")}
        onClick={() => void run("sort_accounts", {})}
      >
        A→Z
      </button>
    </div>
  );
}

/**
 * Hesap listesi: her hesap tam genişlikte bir satır. Satırı tutup sürüklemek sırasını değiştirir
 * (tutamakta ↑/↓ tuşları da), tıklamak hesabı seçer; sağda gizle/göster ve sil (onaylı).
 * Sürükleme fare olaylarıyla yapılır: Tauri'nin dosya bırakma desteği HTML5 sürükle-bırakı Windows'ta engeller.
 */
export function AccountList({
  s,
  run,
  view,
  query,
  disabled,
  selectDisabled,
}: {
  s: Snapshot;
  run: Run;
  view: Account[];
  query: string;
  disabled: boolean;
  selectDisabled: boolean;
}) {
  const [drag, setDrag] = useState<{ id: string; slot: number } | null>(null);
  const press = useRef<{ id: string; y: number; moved: boolean } | null>(null);
  const suppressClick = useRef(false);
  const rows = useRef(new Map<string, HTMLLIElement>());
  // Arama sürerken sıralama kapalı: görünen liste tam liste değildir.
  const sortable = !disabled && !query.trim();
  const indexOf = (id: string) => s.accounts.findIndex((a) => a.id === id);
  const move = (id: string, to: number) => {
    const from = indexOf(id);
    if (from >= 0 && to >= 0 && to < s.accounts.length && to !== from) void run("move_account", { id, to });
  };
  /** Fare yüksekliğine göre bırakma aralığı (0..n): orta noktası üstte kalan satırların sayısı. */
  const slotAt = (y: number) =>
    view.filter((a) => {
      const r = rows.current.get(a.id)?.getBoundingClientRect();
      return r && r.top + r.height / 2 < y;
    }).length;

  // Pencere dinleyicileri basınca bağlanır; en güncel liste ve işlevler bu referanstan okunur.
  const latest = useRef({ slotAt, move, indexOf });
  latest.current = { slotAt, move, indexOf };
  const begin = (id: string, y: number) => {
    press.current = { id, y, moved: false };
    const onMove = (e: PointerEvent) => {
      const p = press.current;
      if (!p || (!p.moved && Math.abs(e.clientY - p.y) < 4)) return;
      p.moved = true;
      setDrag({ id: p.id, slot: latest.current.slotAt(e.clientY) });
    };
    const onUp = (e: PointerEvent) => {
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
      window.removeEventListener("pointercancel", onUp);
      const p = press.current;
      press.current = null;
      setDrag(null);
      if (!p?.moved || e.type === "pointercancel") return;
      // Bırakıştan hemen sonra gelen tıklama yutulur; gelmezse bayrak bir sonraki turda iner.
      suppressClick.current = true;
      setTimeout(() => (suppressClick.current = false), 0);
      const { slotAt: at, move: go, indexOf: index } = latest.current;
      const from = index(p.id),
        slot = at(e.clientY);
      go(p.id, slot > from ? slot - 1 : slot);
    };
    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
    window.addEventListener("pointercancel", onUp);
  };

  return (
    <ul className={"am-list" + (drag ? " am-dragging" : "")}>
      {view.map((a, i) => {
        const on = a.id === s.selected_account;
        const mark = drag && drag.id !== a.id ? (drag.slot === i ? " drop-before" : drag.slot === i + 1 && i === view.length - 1 ? " drop-after" : "") : "";
        return (
          <li
            key={a.id}
            ref={(el) => {
              if (el) rows.current.set(a.id, el);
              else rows.current.delete(a.id);
            }}
            className={"am-row" + (on ? " sel" : "") + (a.hidden ? " hidden" : "") + (drag?.id === a.id ? " dragging" : "") + mark}
            onPointerDown={(e) => {
              if (!sortable || e.button !== 0 || (e.target as HTMLElement).closest(".am-actions")) return;
              begin(a.id, e.clientY);
            }}
            onClickCapture={(e) => {
              // Sürükleme bitince bırakılan yerdeki tıklama hesabı seçmesin.
              if (suppressClick.current) {
                suppressClick.current = false;
                e.preventDefault();
                e.stopPropagation();
              }
            }}
          >
            <button
              className="am-grip"
              aria-label={t("Sırasını değiştir: {name}", { name: a.name })}
              title={sortable ? t("Sürükleyerek sırala") : t("Sıralamak için aramayı temizle")}
              disabled={!sortable}
              onKeyDown={(e) => {
                if (e.key === "ArrowUp" || e.key === "ArrowDown") {
                  e.preventDefault();
                  move(a.id, indexOf(a.id) + (e.key === "ArrowUp" ? -1 : 1));
                }
              }}
            >
              <svg viewBox="0 0 10 16" aria-hidden="true">
                <g fill="currentColor">
                  <circle cx="3" cy="3" r="1.4" />
                  <circle cx="7" cy="3" r="1.4" />
                  <circle cx="3" cy="8" r="1.4" />
                  <circle cx="7" cy="8" r="1.4" />
                  <circle cx="3" cy="13" r="1.4" />
                  <circle cx="7" cy="13" r="1.4" />
                </g>
              </svg>
            </button>
            <button
              className="am-pick"
              disabled={selectDisabled || on}
              aria-pressed={on}
              onClick={() => void run("select_account", { id: a.id })}
            >
              <SkinHead account={a} size={32} />
              <span className="am-name">
                <b title={a.name}>{a.name}</b>
                <small>{a.kind === "Local" ? t("Yerel oyuncu hesabı") : t("Microsoft hesabı")}</small>
              </span>
              {a.hidden && <i className="am-tag">{t("Gizli")}</i>}
              <em>{on ? t("SEÇİLİ") : t("Seç")}</em>
            </button>
            <AccountActions s={s} run={run} account={a} disabled={disabled} />
          </li>
        );
      })}
    </ul>
  );
}

/** Satırın sağındaki gizle/göster ve sil (onaylı) düğmeleri. */
function AccountActions({ s, run, account, disabled }: { s: Snapshot; run: Run; account: Account; disabled: boolean }) {
  const [confirm, setConfirm] = useState(false);
  const name = account.name;
  // Oyun açıkken oyunun kullandığı hesap silinemez.
  const inUse = s.running && account.id === s.selected_account;
  if (confirm)
    return (
      <div className="am-actions am-confirm" role="group" aria-label={t("{name} silinsin mi?", { name })}>
        <span>
          {account.kind === "Microsoft"
            ? t("Microsoft hesabından çıkış yapılır. Silinsin mi?")
            : t("{name} silinsin mi?", { name })}
        </span>
        <button
          className="danger"
          disabled={disabled}
          onClick={() => {
            setConfirm(false);
            void run("remove_account", { id: account.id });
          }}
        >
          {t("Evet, sil")}
        </button>
        <button onClick={() => setConfirm(false)}>{t("Vazgeç")}</button>
      </div>
    );
  return (
    <div className="am-actions">
      <button
        aria-label={account.hidden ? t("Menüde göster: {name}", { name }) : t("Menüde gizle: {name}", { name })}
        title={account.hidden ? t("Menüde göster") : t("Menüde gizle")}
        disabled={disabled}
        onClick={() => void run("set_account_hidden", { id: account.id, hidden: !account.hidden })}
      >
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path fill="currentColor" d="M12 5c-5 0-9 4.5-10 7 1 2.5 5 7 10 7s9-4.5 10-7c-1-2.5-5-7-10-7Zm0 11a4 4 0 1 1 0-8 4 4 0 0 1 0 8Z" />
          {account.hidden && <path d="M3 3 21 21" stroke="currentColor" strokeWidth="2.4" />}
        </svg>
      </button>
      <button
        className="danger"
        aria-label={t("Sil: {name}", { name })}
        title={inUse ? t("Oyunda kullanılan hesap silinemez.") : t("Sil")}
        disabled={disabled || inUse}
        onClick={() => setConfirm(true)}
      >
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path fill="currentColor" d="M9 3h6l1 2h4v2H4V5h4l1-2Zm-3 6h12l-1 12H7L6 9Z" />
        </svg>
      </button>
    </div>
  );
}
