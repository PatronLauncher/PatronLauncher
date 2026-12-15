import { useEffect, useRef, useState } from "react";
import type { Snapshot } from "../types/core";
import type { Run } from "../backend";
import { t } from "../i18n";
import support from "../../src-tauri/resources/pclient/support.json";
import { openHelp } from "../patronAccount";
import { statusText } from "../statusText";
import { PcIcon } from "./icons";

/** Çekirdeğin oyun hata koduyla kapandığında yazdığı durum metni (game.rs). */
const CRASH = "hata koduyla kapandı";

/**
 * Üst çubuktaki Destek düğmesinden açılır; oyun açılamadan kapanırsa kendiliğinden "Oyun açılamadı" olarak gelir.
 * Çökmede oyuncuya sırayla ne yapabileceği gösterilir: önce onarım, olmazsa günlük dosyasını destekle paylaşmak.
 */
export default function SupportDialog({
  s,
  run,
  open,
  onOpen,
  onClose,
}: {
  s: Snapshot | null;
  run: Run;
  open: boolean;
  onOpen: () => void;
  onClose: () => void;
}) {
  const [crashed, setCrashed] = useState(false);
  const [repairing, setRepairing] = useState(false);
  const wasCrashed = useRef(false);
  const status = s?.status ?? "";
  // Tanınan mod çökmesinde launcher'ın düzeltme penceresi (CrashDialog) açılır; bu genel pencere açılmaz.
  const recognised = !!s?.crash;

  useEffect(() => {
    const now = status.includes(CRASH);
    if (now && !wasCrashed.current && !recognised) {
      setCrashed(true);
      onOpen();
    }
    wasCrashed.current = now;
  }, [status, onOpen, recognised]);

  if (!open) return null;
  const close = () => {
    // Üst üste çökmede gelen "Onar" önerisi bu pencerede gösterildi; ayrıca açılmasın.
    if (crashed && s?.suggest_repair) void run("repair_hint_dismiss", {});
    setCrashed(false);
    setRepairing(false);
    onClose();
  };
  const busy = !!s?.busy || !!s?.running;
  const repairDone = repairing && !s?.busy && !!s?.repair_result;
  const contact = (
    <div className="pc-crash-contact">
      <button
        className="pc-ghost-btn"
        disabled={!support.discord}
        title={support.discord ? undefined : t("Yakında")}
        onClick={() => void run("open_external", { url: support.discord })}
      >
        <PcIcon name="chat" />
        Discord
      </button>
      <button
        className="pc-ghost-btn"
        disabled={!support.website}
        title={support.website ? t("Destek formunu sürüm bilgilerinle doldurulmuş açar") : t("Yakında")}
        onClick={() => void openHelp().catch(() => run("open_external", { url: support.website }))}
      >
        <PcIcon name="globe" />
        {t("Yardım al")}
      </button>
    </div>
  );
  return (
    <div className="pc-launch-overlay" role="dialog" aria-modal="true" aria-label={crashed ? t("Oyun açılamadı") : t("Destek")} onClick={close}>
      <div className={crashed ? "pc-crash-card" : "pc-launch-card"} onClick={(e) => e.stopPropagation()}>
        {crashed ? (
          <>
            <button className="pc-crash-x" aria-label={t("Kapat")} title={t("Kapat")} onClick={close}>
              ×
            </button>
            <header className="pc-crash-head">
              <span className="pc-crash-badge">
                <PcIcon name="alert" />
              </span>
              <div>
                <h3>{t("Oyun açılamadı")}</h3>
                <p>{t("Oyun beklenmedik şekilde kapandı. Uyumsuz bir mod ya da bozuk bir dosya sebep olmuş olabilir.")}</p>
              </div>
            </header>
            {s?.suggest_repair && !repairing && (
              <p className="pc-crash-note">{t("Oyun birkaç kez üst üste açılamadı. Önce onarmayı dene.")}</p>
            )}
            <ol className="pc-crash-steps">
              <li>
                <span className="pc-crash-num">1</span>
                <div>
                  <strong>{t("Dosyaları onar")}</strong>
                  <small>{t("Oyun dosyalarını baştan denetler; dünyalarına, ayarlarına ve modlarına dokunmaz.")}</small>
                  {repairing &&
                    (repairDone ? (
                      <ul className="crash-steps">
                        {(s?.repair_result ?? []).map((line) => (
                          <li key={line}>{statusText(line)}</li>
                        ))}
                        <li>{t("Oyunu yeniden dene. Yine açılmazsa sorun dosyalarda değildir: 2. adımdaki günlüğü bize gönder.")}</li>
                      </ul>
                    ) : (
                      <p className="pc-launch-status" role="status">
                        {statusText(s?.status)}
                      </p>
                    ))}
                </div>
                <button
                  className="pc-crash-primary"
                  disabled={busy}
                  onClick={() => {
                    setRepairing(true);
                    void run("repair", {});
                  }}
                >
                  <PcIcon name="wrench" />
                  {repairDone ? t("Tekrar onar") : t("Onar")}
                </button>
              </li>
              <li>
                <span className="pc-crash-num">2</span>
                <div>
                  <strong>{t("Bize günlük dosyasını gönder")}</strong>
                  <small>{t("Sorun sürerse günlük dosyasını Discord sunucumuza veya web sitemizdeki yardım formuna ekle; hatayı birlikte bulalım.")}</small>
                  {contact}
                </div>
                <button className="pc-crash-secondary" onClick={() => void run("open_folder", { target: "pclient_crash_log" })}>
                  <PcIcon name="file" />
                  {t("Günlük dosyası")}
                </button>
              </li>
            </ol>
          </>
        ) : (
          <>
            <h3>{t("Destek")}</h3>
            <p>{t("Bir sorunla karşılaşırsan Discord sunucumuzdan veya web sitemizden bize ulaşabilirsin.")}</p>
            <div className="pc-launch-actions">
              {contact}
              <button className="pc-ghost-btn" onClick={() => void run("open_folder", { target: "pclient" })}>
                {t("Oyun klasörü")}
              </button>
              <button className="pc-ghost-btn" onClick={close}>
                {t("Kapat")}
              </button>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
