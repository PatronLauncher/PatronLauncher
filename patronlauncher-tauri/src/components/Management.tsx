import type { Snapshot } from "../types/core";
import type { Run } from "../backend";
import { t } from "../i18n";
import { ORACLE_JAVA_URL, javaPercent } from "./JavaPrompt";
import { statusText } from "../statusText";
import Icon from "./Icon";
/**
 * Ayarlar'daki Java bölümü: "Java gerekli" penceresiyle aynı görünüm (halkalı simge, başlık, büyük kur düğmesi,
 * kurulurken ilerleme). Java eksikse kur düğmesi öne çıkar; hazırsa durum ve kontrol düğmesi görünür.
 */
export function JavaCard({
  s,
  run,
  embedded = false,
}: {
  s: Snapshot;
  run: Run;
  embedded?: boolean;
}) {
  const status = s.java_status;
  const missing = status?.kind === "missing" ? status : null;
  const ready = status?.kind === "ready" ? status : null;
  const installing = s.busy && /^Java|Mojang|Eclipse/.test(s.status);
  const progress = installing ? javaPercent(s.status) : null;
  const canInstall = !s.busy && !s.load_failed && (!!s.selected_version || !!missing);
  return (
    <div className={"java-card" + (missing ? " missing" : ready ? " ready" : "") + (embedded ? " embedded" : "")}>
      <div className="java-card-glow" aria-hidden="true" />
      <div className={"java-prompt-icon" + (installing ? " busy" : "")} aria-hidden="true">
        {(missing || installing) && <span className="java-prompt-ring" />}
        <Icon name={ready && !installing ? "check" : "java"} />
      </div>
      <div className="java-card-body">
        <p className="java-prompt-kicker">
          {missing ? t("Oyunu başlatmak için bir adım kaldı") : ready ? t("Hazır") : t("Java")}
        </p>
        <h3>
          {missing
            ? t("Java {major} gerekli", { major: missing.major })
            : ready
              ? t("Java {major} hazır", { major: ready.major })
              : t("Java yönetimi")}
        </h3>
        <p className="java-prompt-text">
          {missing ? missing.reason : ready ? t("Seçili sürüm bu Java ile çalışır.") : t("Seçilen sürümün Java uyumluluğunu kontrol edin.")}
        </p>
        {installing ? (
          <div className="java-prompt-progress" role="status">
            <div className="java-prompt-bar">
              <i style={{ width: `${progress ?? 8}%` }} className={progress === null ? "indeterminate" : ""} />
            </div>
            <small>{statusText(s.status)}</small>
          </div>
        ) : (
          <div className="java-card-actions">
            {missing ? (
              <button className="btn primary java-prompt-main" disabled={!canInstall} onClick={() => void run("install_java", {})}>
                <Icon name="rocket" /> {t("Java {major}'i kur", { major: missing.major })}
              </button>
            ) : (
              <button className="btn" disabled={s.busy || s.load_failed || !s.selected_version} onClick={() => void run("check_java", {})}>
                {t("Java kontrol et")}
              </button>
            )}
            {!missing && (
              <button className="btn" disabled={!canInstall} onClick={() => void run("install_java", {})}>
                {t("PatronLauncher ile Java indir")}
              </button>
            )}
            <button className="btn ghost" onClick={() => void run("open_external", { url: ORACLE_JAVA_URL })}>
              {t("Oracle'dan kendim indireyim")}
            </button>
          </div>
        )}
        <small className="java-prompt-foot">
          {t("Kurulum yalnızca PatronLauncher klasörüne yapılır; bilgisayarındaki diğer Java'lara dokunulmaz.")}
        </small>
      </div>
    </div>
  );
}
