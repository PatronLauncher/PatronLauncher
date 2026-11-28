import { statusText } from "../statusText";
import { useState } from "react";
import type { Snapshot } from "../types/core";
import type { Run } from "../backend";
import { t } from "../i18n";
import logo from "../assets/patronlauncher3transparent-mark.png";
import { PcIcon } from "./icons";
import PatronAccountCard from "../components/PatronAccountCard";
import { AccountList, AccountToolbar, useAccountView } from "../components/AccountManager";

/**
 * PClient hesap ekranı. Klasik Hesaplar sayfasıyla aynı çekirdek komutlarını
 * ve hesap yönetimini (AccountManager: sürükleyerek sıralama, gizleme, silme) kullanır.
 */
export default function PClientAccounts({ s, run }: { s: Snapshot; run: Run }) {
  const [name, setName] = useState(""),
    [error, setError] = useState("");
  const disabled = s.busy || s.load_failed;
  // Hesap yönetimine oyun açıkken de izin verilir (oyunun kullandığı hesabın silinmesi hariç).
  const manageDisabled = s.load_failed || (s.busy && !s.running);
  const { query, setQuery, view } = useAccountView(s);
  const signingIn = s.busy && s.status.startsWith("Microsoft giriş");
  const device = s.busy
    ? s.status.match(
        /^Microsoft girişi: https:\/\/microsoft\.com\/devicelogin adresini açın\. Kod: ([A-Za-z0-9-]{1,64})$/,
      )
    : null;
  return (
    <div className="pc-accounts">
      <section className="pc-accounts-list">
        <PatronAccountCard variant="pclient" />
        <header className="pc-section-head">
          <h3>{t("Hesapların")}</h3>
          <span className="pc-count">{s.accounts.length}</span>
        </header>
        <p className="pc-muted">{t("Oyuncunu seç, macerana devam et.")}</p>
        {s.accounts.length > 0 && (
          <AccountToolbar s={s} run={run} query={query} setQuery={setQuery} disabled={manageDisabled} />
        )}
        {s.accounts.length === 0 ? (
          <div className="pc-empty">{t("Nasıl oynamak istersin?")}</div>
        ) : (
          <>
            {!view.length && <p className="pc-muted">{t("Aramaya uyan hesap yok.")}</p>}
            <AccountList s={s} run={run} view={view} query={query} disabled={manageDisabled} selectDisabled={disabled} />
          </>
        )}
      </section>
      <section className="pc-welcome">
        <img className="pc-welcome-logo" src={logo} alt="" />
        <h2>{t("Nasıl oynamak istersin?")}</h2>
        <p className="pc-muted">{t("Microsoft hesabını bağla veya yerel bir oyuncu oluştur.")}</p>
        <button
          className="pc-ms"
          disabled={disabled}
          onClick={() => void run("microsoft_login", {})}
        >
          <PcIcon name="windows" />
          {t("Microsoft ile giriş yap")}
        </button>
        <p className="pc-fine">{t("Parolan PatronLauncher'a girilmez.")}</p>
        {signingIn && (
          <div className="pc-device" role="region" aria-label={t("Microsoft cihaz girişi")}>
            <p role="status">{device ? t("Microsoft sayfasında bu kodu girin.") : statusText(s.status)}</p>
            {device && (
              <>
                <output aria-label={t("Microsoft giriş kodu")}>{device[1]}</output>
                <button
                  className="pc-link"
                  onClick={() =>
                    void run("open_external", { url: "https://microsoft.com/devicelogin" })
                  }
                >
                  https://microsoft.com/devicelogin
                </button>
              </>
            )}
            <button className="pc-btn ghost" onClick={() => void run("cancel_operation", {})}>
              {t("Microsoft girişini iptal et")}
            </button>
          </div>
        )}
        <div className="pc-divider" aria-hidden="true" />
        <form
          className="pc-local"
          noValidate
          onSubmit={async (e) => {
            e.preventDefault();
            if (disabled) return;
            if (!/^[A-Za-z0-9_]{3,16}$/.test(name.trim())) {
              setError(
                t("Oyuncu adı 3–16 karakter olmalı; yalnızca harf, rakam ve alt çizgi kullanılabilir."),
              );
              return;
            }
            setError("");
            if (await run("add_local_account", { name })) setName("");
          }}
        >
          <label htmlFor="pc-local-name">{t("Yerel oyuncu")}</label>
          <div className="pc-local-row">
            <input
              id="pc-local-name"
              className="pc-field"
              placeholder={t("Oyuncu adı")}
              aria-describedby={error ? "pc-account-error" : undefined}
              value={name}
              onChange={(e) => {
                setName(e.target.value);
                setError("");
              }}
            />
            <button className="pc-btn" disabled={disabled}>
              {t("Yerel hesap oluştur")}
            </button>
          </div>
          {error && (
            <p className="pc-error" role="alert" id="pc-account-error">
              {error}
            </p>
          )}
        </form>
        <p className="pc-fine">
          {t("Yerel hesaplar Microsoft doğrulaması isteyen sunuculara giriş sağlamaz.")}
        </p>
      </section>
    </div>
  );
}
