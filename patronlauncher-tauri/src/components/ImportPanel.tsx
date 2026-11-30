import { useEffect, useRef, useState } from "react";
import { invoke, isTauri } from "@tauri-apps/api/core";
import { call } from "../backend";
import { formatBytes, t } from "../i18n";
import { statusText } from "../statusText";
import type { ImportScan, ImportSummary, Snapshot } from "../types/core";

/**
 * Başka launcher'ın Minecraft klasöründen dünyaları, sunucuları ve ayarları kopyalar. Kaynağa dokunmaz.
 * İlk açılış sihirbazının son adımı ve Ayarlar'daki "Başka launcher'dan içe aktar" aynı bileşeni kullanır.
 */
export default function ImportPanel({
  finish,
  finishLabel,
}: {
  /** Kullanıcı bitirdi ya da atladı. */
  finish: () => void;
  finishLabel: string;
}) {
  const [scan, setScan] = useState<ImportScan | null | undefined>(undefined),
    [copy, setCopy] = useState(true),
    [pclient, setPclient] = useState(true),
    [profile, setProfile] = useState(true),
    [packs, setPacks] = useState(false),
    [error, setError] = useState(""),
    [running, setRunning] = useState(false),
    [status, setStatus] = useState(""),
    [result, setResult] = useState<ImportSummary | null>(null);
  const alive = useRef(true);
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
    };
  }, []);
  const load = (path: string | null) => {
    setError("");
    setScan(undefined);
    if (!isTauri()) return setScan(null);
    invoke<ImportScan | null>("import_scan", { path })
      .then((found) => {
        if (!alive.current) return;
        setScan(found);
        setCopy(!!found && (found.worlds.length > 0 || found.servers > 0 || found.options));
      })
      .catch((e) => {
        if (!alive.current) return;
        setError(statusText(String(e)));
        setScan(null);
      });
  };
  useEffect(() => load(null), []);
  const pick = async () => {
    const path = await invoke<string | null>("pick_folder").catch((e) => {
      setError(statusText(String(e)));
      return null;
    });
    if (path) load(path);
  };
  // Kopyalama sürerken çekirdeğin durumu izlenir; iş bitince özet gelir.
  const watch = () => {
    const tick = async () => {
      if (!alive.current) return;
      const state = await call("get_state", {})
        .then((r) => r.state as Snapshot)
        .catch(() => null);
      if (!alive.current) return;
      if (state?.busy) {
        setStatus(statusText(state.status));
        setTimeout(tick, 400);
        return;
      }
      setRunning(false);
      if (state?.import_result) setResult(state.import_result);
      else setError(statusText(state?.status) || t("İçe aktarma tamamlanamadı."));
    };
    setTimeout(tick, 400);
  };
  const start = async () => {
    if (!scan) return;
    setError("");
    setResult(null);
    setRunning(true);
    setStatus(t("İçe aktarma başladı…"));
    try {
      await call("import_start", {
        source: scan.path,
        pclient,
        profileVersion: profile ? scan.suggested_version : null,
        packs,
      });
      watch();
    } catch (e) {
      setRunning(false);
      setError(statusText(String(e)));
    }
  };
  const needed =
    (scan?.worlds.reduce((sum, w) => sum + w.bytes, 0) ?? 0) +
    (scan?.screenshots_bytes ?? 0) +
    (packs ? scan?.packs_bytes ?? 0 : 0);
  const targets = Number(pclient) + Number(profile && !!scan?.suggested_version);
  const empty = !!scan && scan.worlds.length === 0 && scan.servers === 0 && !scan.options && scan.screenshots === 0;

  if (result)
    return (
      <div className="import-panel">
        <div className="import-result" role="status">
          <strong>{result.cancelled ? t("İçe aktarma iptal edildi") : t("İçe aktarma tamamlandı")}</strong>
          <ul>
            <li>{t("{count} dünya", { count: result.worlds })}</li>
            <li>{t("{count} sunucu", { count: result.servers })}</li>
            <li>{t("{count} ekran görüntüsü", { count: result.screenshots })}</li>
            {result.packs > 0 && <li>{t("{count} kaynak paketi ya da shader", { count: result.packs })}</li>}
            {result.options && <li>{t("Tuşlar, ses ve görüş açısı ayarları")}</li>}
          </ul>
          {result.renamed > 0 && (
            <p className="lbl">
              {t("{count} dünya zaten vardı; yenisi \"(içe aktarıldı)\" ekiyle kaydedildi.", { count: result.renamed })}
            </p>
          )}
          {result.servers_unreadable && <p className="lbl">{t("Sunucu listesi okunamadı; diğer her şey aktarıldı.")}</p>}
          {result.cancelled && <p className="lbl">{t("Tamamlanan öğeler korundu; yarım kopya bırakılmadı.")}</p>}
        </div>
        <div className="import-actions">
          <button className="btn primary" onClick={finish}>
            {finishLabel}
          </button>
        </div>
      </div>
    );

  return (
    <div className="import-panel">
      {scan === undefined && <p className="lbl">{t("Minecraft klasörü aranıyor…")}</p>}
      {scan === null && !error && (
        <p className="lbl">{t("Bu bilgisayarda Minecraft klasörü bulunamadı. İstersen klasörü kendin seçebilirsin.")}</p>
      )}
      {scan && (
        <div className="import-source">
          <strong>{t("Bulunan klasör")}</strong>
          <code>{scan.path}</code>
          <span className="lbl">
            {empty
              ? t("Burada aktarılacak bir şey yok.")
              : t("{worlds} dünya · {servers} sunucu · {shots} ekran görüntüsü", {
                  worlds: scan.worlds.length,
                  servers: scan.servers,
                  shots: scan.screenshots,
                }) + (scan.options ? " · " + t("ayarlar") : "")}
          </span>
        </div>
      )}
      <button className="btn" disabled={running} onClick={() => void pick()}>
        {t("Başka klasör seç")}
      </button>
      {scan && !empty && (
        <div className="import-options" role="radiogroup" aria-label={t("İçe aktarma")}>
          <button
            role="radio"
            aria-checked={copy}
            className={"import-choice" + (copy ? " active" : "")}
            disabled={running}
            onClick={() => setCopy(true)}
          >
            <strong>{t("Dosyalarımı kopyala")}</strong>
            <span>{t("Dünyalar, sunucular, ayarlar ve ekran görüntüleri kopyalanır. Eski dosyalar olduğu gibi kalır; modlar ve hesaplar aktarılmaz.")}</span>
          </button>
          <button
            role="radio"
            aria-checked={!copy}
            className={"import-choice" + (!copy ? " active" : "")}
            disabled={running}
            onClick={() => setCopy(false)}
          >
            <strong>{t("Aktarma")}</strong>
            <span>{t("Temiz başla. Hiçbir şey kopyalanmaz.")}</span>
          </button>
        </div>
      )}
      {scan && !empty && copy && (
        <div className="import-targets">
          <label>
            <input type="checkbox" checked={pclient} disabled={running} onChange={(e) => setPclient(e.target.checked)} />
            {t("PClient")}
          </label>
          <label>
            <input
              type="checkbox"
              checked={profile && !!scan.suggested_version}
              disabled={running || !scan.suggested_version}
              onChange={(e) => setProfile(e.target.checked)}
            />
            {scan.suggested_version
              ? t("Yeni launcher profili · Minecraft {version}", { version: scan.suggested_version })
              : t("Yeni launcher profili (sürüm listesi yüklenemedi)")}
          </label>
          {scan.packs_bytes > 0 && (
            <label>
              <input type="checkbox" checked={packs} disabled={running} onChange={(e) => setPacks(e.target.checked)} />
              {t("Kaynak paketleri ve shader'lar ({size})", { size: formatBytes(scan.packs_bytes) })}
            </label>
          )}
          <span className="lbl">{t("Gereken alan: {size}", { size: formatBytes(needed * Math.max(targets, 1)) })}</span>
        </div>
      )}
      {running && (
        <div className="import-progress" role="status">
          <span className="import-spinner" aria-hidden="true" />
          <span>{status}</span>
        </div>
      )}
      {error && (
        <p className="import-error" role="alert">
          {error}
        </p>
      )}
      <div className="import-actions">
        {running ? (
          <button className="btn" onClick={() => void call("cancel_operation", {})}>
            {t("İptal")}
          </button>
        ) : scan && !empty && copy ? (
          <>
            <button className="btn" onClick={finish}>
              {t("Atla")}
            </button>
            <button className="btn primary" disabled={targets === 0} onClick={() => void start()}>
              {t("Kopyala")}
            </button>
          </>
        ) : (
          <button className="btn primary" onClick={finish}>
            {finishLabel}
          </button>
        )}
      </div>
    </div>
  );
}
