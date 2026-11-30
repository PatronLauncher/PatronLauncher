import { useRef, useState } from "react";
import type { Run } from "../backend";
import { t } from "../i18n";
import { statusText } from "../statusText";
import type { CrashStep, Snapshot } from "../types/core";
import Modal from "./Modal";

/** Adımın oyuncuya anlatımı. */
function describe(step: CrashStep): string {
  switch (step.action) {
    case "update":
      return t("{name} uyumlu bir sürüme güncellenecek.", { name: step.name });
    case "install":
      return t("Eksik {name} modu kurulacak.", { name: step.id });
    case "disable":
      return t("{name} kapatılacak. Modlar listesinden yeniden açabilirsin.", { name: step.name });
    case "set_aside":
      return t("{name} kenara alınacak (patron-disabled-mods klasörüne).", { name: step.name });
    case "reinstall":
      return t("Bozuk {name} dosyası yeniden indirilecek.", { name: step.name });
  }
}

/**
 * Fabric "Incompatible mods" ya da bozuk mod yüzünden açılmayan oyun için anlaşılır pencere: sebep, düzeltme
 * adımları ve tek tıkla düzeltme. Düzeltme bitince aynı oyun yeniden başlatılabilir.
 */
export default function CrashDialog({ s, run }: { s: Snapshot; run: Run }) {
  const [details, setDetails] = useState(false);
  // Düzeltmeden sonra hangi oyunun yeniden açılacağı (rapor düzeltilince çekirdekten silinir).
  const pclient = useRef(true);
  const report = s.crash;
  if (report) pclient.current = report.pclient;
  const close = () => void run("crash_dismiss", {});
  if (!report && s.crash_fixed) {
    return (
      <Modal title={t("Mod sorunu düzeltildi")} close={close}>
        <ul className="crash-steps">
          {s.crash_fixed.map((line) => (
            <li key={line}>{statusText(line)}</li>
          ))}
        </ul>
        <div className="import-actions">
          <button className="btn" onClick={close}>
            {t("Kapat")}
          </button>
          <button
            className="btn primary"
            disabled={s.busy || s.running}
            onClick={async () => {
              await run("crash_dismiss", {});
              await run(pclient.current ? "pclient_play" : "launch_game", {});
            }}
          >
            {t("Oyunu başlat")}
          </button>
        </div>
      </Modal>
    );
  }
  if (!report) return null;
  const d = report.diagnosis;
  const names = d.involved.map((m) => m.name);
  const reason = d.corrupt.length
    ? t("Bozuk indirilmiş mod dosyası: {mods}.", { mods: d.corrupt.join(", ") })
    : d.add.length
      ? t("Bir mod, kurulu olmayan başka bir moda ihtiyaç duyuyor: {mods}.", { mods: d.add.join(", ") })
      : names.length >= 2
        ? t("Şu modlar birbiriyle uyumsuz: {mods}.", { mods: names.join(", ") })
        : names.length
          ? t("Kurulu modlardan biri bu Minecraft sürümüyle uyumsuz.")
          : t("Modlar yüklenirken bir sorun çıktı.");
  const understood = names.length > 0 || d.corrupt.length > 0 || d.add.length > 0;
  return (
    <Modal title={t("Oyun açılamadı")} close={close}>
      <p className="crash-reason">{reason}</p>
      {report.fixable ? (
        <>
          <p className="lbl">{t("Otomatik düzeltme şunları yapacak:")}</p>
          <ul className="crash-steps">
            {report.steps.map((step, i) => (
              <li key={i}>{describe(step)}</li>
            ))}
          </ul>
        </>
      ) : (
        <p className="lbl">
          {!understood
            ? t("Hatanın sebebi tam anlaşılamadı, bu yüzden otomatik düzeltilemiyor. Ayrıntıları destek ekibimize iletebilirsin.")
            : report.pclient
              ? t("Sorun PClient'ın kendi modlarından kaynaklanıyor ve otomatik düzeltilemiyor. Ayrıntıları destek ekibimize iletebilirsin.")
              : t("Sorun bu profilin temel dosyalarından kaynaklanıyor ve otomatik düzeltilemiyor. Ayrıntıları destek ekibimize iletebilirsin.")}
        </p>
      )}
      {details && d.details && <pre className="technical-details">{d.details}</pre>}
      {s.busy && <p className="lbl">{statusText(s.status)}</p>}
      <div className="import-actions">
        {d.details && (
          <button className="btn" onClick={() => setDetails((v) => !v)}>
            {details ? t("Ayrıntıları gizle") : t("Ayrıntılar")}
          </button>
        )}
        <button className="btn" onClick={close}>
          {t("Kapat")}
        </button>
        {report.fixable && (
          <button className="btn primary" disabled={s.busy || s.running} onClick={() => void run("crash_fix", {})}>
            {t("Otomatik düzelt")}
          </button>
        )}
      </div>
    </Modal>
  );
}
