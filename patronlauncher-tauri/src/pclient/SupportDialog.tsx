import { useEffect, useRef, useState } from "react";
import type { Snapshot } from "../types/core";
import type { Run } from "../backend";
import { t } from "../i18n";
import support from "../../src-tauri/resources/pclient/support.json";
import { openHelp } from "../patronAccount";
import { statusText } from "../statusText";

/** Çekirdeğin oyun hata koduyla kapandığında yazdığı durum metni (game.rs). */
const CRASH = "hata koduyla kapandı";

/** Üst çubuktaki Destek düğmesinden açılır; oyun açılamadan kapanırsa kendiliğinden gelir. */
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
    setCrashed(false);
    setRepairing(false);
    onClose();
  };
  return (
    <div className="pc-launch-overlay" role="dialog" aria-modal="true" aria-label={t("Destek")} onClick={close}>
      <div className="pc-launch-card" onClick={(e) => e.stopPropagation()}>
        <h3>{crashed ? t("Oyun açılamadı") : t("Destek")}</h3>
        <p>
          {crashed
            ? t("Uyumsuz bir mod ya da eksik bir dosya oyunu durdurmuş olabilir. Oyun klasöründeki patronlauncher-game.log dosyasını Discord sunucumuza veya web sitemize göndererek bizden yardım alabilirsin.")
            : t("Bir sorunla karşılaşırsan Discord sunucumuzdan veya web sitemizden bize ulaşabilirsin.")}
        </p>
        {repairing &&
          (s?.busy && !s.repair_result ? (
            <p role="status">{statusText(s.status)}</p>
          ) : (
            <ul className="crash-steps">
              {(s?.repair_result ?? []).map((line) => (
                <li key={line}>{statusText(line)}</li>
              ))}
            </ul>
          ))}
        <div className="pc-launch-actions">
          <button
            className="pc-ghost-btn"
            disabled={!support.discord}
            title={support.discord ? undefined : t("Yakında")}
            onClick={() => void run("open_external", { url: support.discord })}
          >
            Discord
          </button>
          <button
            className="pc-ghost-btn"
            disabled={!support.website}
            title={support.website ? t("Destek formunu sürüm bilgilerinle doldurulmuş açar") : t("Yakında")}
            onClick={() => void openHelp().catch(() => run("open_external", { url: support.website }))}
          >
            {t("Yardım al")}
          </button>
          {crashed && (
            <button
              className="pc-ghost-btn"
              disabled={!!s?.busy || !!s?.running}
              title={t("Oyun dosyalarını baştan denetler; dünyalarına ve ayarlarına dokunmaz")}
              onClick={() => {
                setRepairing(true);
                void run("repair", {});
              }}
            >
              {t("Onar")}
            </button>
          )}
          <button className="pc-ghost-btn" onClick={() => void run("open_folder", { target: "pclient" })}>
            {t("Oyun klasörü")}
          </button>
          <button className="pc-ghost-btn" onClick={close}>
            {t("Kapat")}
          </button>
        </div>
      </div>
    </div>
  );
}
