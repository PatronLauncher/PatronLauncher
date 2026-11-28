import { useState } from "react";
import { t } from "../i18n";
import type { Account, Snapshot } from "../types/core";
import type { Run } from "../backend";
import "../styles/account-manager.css";

/** Yerel hesap sınırı (çekirdek: model::LOCAL_ACCOUNT_LIMIT). */
export const LOCAL_ACCOUNT_LIMIT = 20;

export type AccountTab = "all" | "microsoft" | "local" | "hidden";

/** Sekmeye ve aramaya uyan hesaplar (kayıtlı sırayla). Gizli hesaplar yalnızca "Gizli" sekmesinde. */
export function visibleAccounts(accounts: Account[], tab: AccountTab, query: string): Account[] {
  const q = query.trim().toLowerCase();
  return accounts.filter((a) => {
    const inTab =
      tab === "hidden"
        ? !!a.hidden
        : !a.hidden && (tab === "all" || (tab === "microsoft") === (a.kind === "Microsoft"));
    return inTab && (!q || a.name.toLowerCase().includes(q));
  });
}

/** Hesap menülerinde gösterilenler: gizlenmemişler ve (gizli olsa da) seçili hesap. */
export function menuAccounts(s: Snapshot): Account[] {
  return s.accounts.filter((a) => !a.hidden || a.id === s.selected_account);
}

/** Sayfaların ortak durumu: sekme, arama ve görünen liste. */
export function useAccountView(s: Snapshot) {
  const [tab, setTab] = useState<AccountTab>("all"),
    [query, setQuery] = useState("");
  return { tab, setTab, query, setQuery, view: visibleAccounts(s.accounts, tab, query) };
}

/** Sekmeler, arama, yerel hesap sayacı ve A→Z düğmesi. */
export function AccountToolbar({
  s,
  run,
  tab,
  setTab,
  query,
  setQuery,
  disabled,
}: {
  s: Snapshot;
  run: Run;
  tab: AccountTab;
  setTab: (t: AccountTab) => void;
  query: string;
  setQuery: (q: string) => void;
  disabled: boolean;
}) {
  const tabs: [AccountTab, string][] = [
    ["all", t("Tümü")],
    ["microsoft", t("Microsoft")],
    ["local", t("Yerel")],
    ["hidden", t("Gizli")],
  ];
  const locals = s.accounts.filter((a) => a.kind === "Local").length;
  return (
    <div className="am-toolbar">
      <div className="am-tabs" role="tablist" aria-label={t("Hesap türü")}>
        {tabs.map(([id, label]) => (
          <button
            key={id}
            role="tab"
            aria-selected={tab === id}
            className={tab === id ? "on" : ""}
            onClick={() => setTab(id)}
          >
            {label}
          </button>
        ))}
      </div>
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

/** Hesabın yanındaki ↑ ↓, gizle/göster ve sil (onaylı) düğmeleri. */
export function AccountActions({
  s,
  run,
  account,
  view,
  disabled,
}: {
  s: Snapshot;
  run: Run;
  account: Account;
  view: Account[];
  disabled: boolean;
}) {
  const [confirm, setConfirm] = useState(false);
  const i = view.findIndex((a) => a.id === account.id);
  const fullIndex = (a: Account) => s.accounts.findIndex((x) => x.id === a.id);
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
        aria-label={t("Yukarı taşı: {name}", { name })}
        title={t("Yukarı taşı")}
        disabled={disabled || i <= 0}
        onClick={() => void run("move_account", { id: account.id, to: fullIndex(view[i - 1]) })}
      >
        ↑
      </button>
      <button
        aria-label={t("Aşağı taşı: {name}", { name })}
        title={t("Aşağı taşı")}
        disabled={disabled || i < 0 || i >= view.length - 1}
        onClick={() => void run("move_account", { id: account.id, to: fullIndex(view[i + 1]) })}
      >
        ↓
      </button>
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
