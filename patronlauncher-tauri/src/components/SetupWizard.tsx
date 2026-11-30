import { useEffect, useState } from "react";
import { invoke, isTauri } from "@tauri-apps/api/core";
import { t, type Language } from "../i18n";
import { statusText } from "../statusText";
import type { DataFolder } from "../types/core";
import LanguageGrid from "./LanguageGrid";
import ImportPanel from "./ImportPanel";
import logo from "../assets/patronlauncher3transparent-mark.png";

type Step = "language" | "loading" | "folder" | "import";

/**
 * İlk açılış kurulumu: Dil → Veri klasörü → İçe aktar. Dil seçilince `setup_pending` kaydedilir; başka bir veri
 * klasörü seçilirse launcher yeniden başlar ve kurulum içe aktarma adımından sürer.
 */
export default function SetupWizard({
  language,
  chosen,
  setDraft,
  save,
}: {
  /** Ekranda gösterilen dil (seçilmediyse taslak). */
  language: Language;
  /** Kayıtlı dil (seçilmediyse null). */
  chosen: Language | null;
  setDraft: (l: Language) => void;
  save: (p: { language?: Language; setup_pending?: boolean }) => void;
}) {
  const [step, setStep] = useState<Step>(chosen ? "loading" : "language"),
    [folder, setFolder] = useState<DataFolder | null>(null),
    [custom, setCustom] = useState<string | null>(null),
    [error, setError] = useState(""),
    [restarting, setRestarting] = useState(false);
  // Klasör adımı yalnızca taze kurulumda ve henüz varsayılan klasördeyken gösterilir.
  const afterLanguage = () => {
    if (!isTauri()) return setStep("import");
    setStep("loading");
    invoke<DataFolder>("data_folder")
      .then((f) => {
        setFolder(f);
        setStep(f.fresh && f.path.toLowerCase() === f.default_path.toLowerCase() ? "folder" : "import");
      })
      .catch(() => setStep("import"));
  };
  useEffect(() => {
    if (chosen) afterLanguage();
  }, []);
  const pick = async () => {
    setError("");
    const path = await invoke<string | null>("pick_folder").catch((e) => {
      setError(statusText(String(e)));
      return null;
    });
    if (path) setCustom(path);
  };
  const confirmFolder = async () => {
    if (!custom) return setStep("import");
    setError("");
    setRestarting(true);
    try {
      // Başarılı olursa launcher yeni klasörle yeniden başlar; dönen yol aynı klasörse burada sürer.
      await invoke<string>("set_data_folder", { path: custom });
      setRestarting(false);
      setStep("import");
    } catch (e) {
      setRestarting(false);
      setError(statusText(String(e)));
    }
  };
  const steps: [Step, string][] = [
    ["language", t("Dil")],
    ["folder", t("Klasör")],
    ["import", t("İçe aktar")],
  ];
  const current = step === "loading" ? 1 : steps.findIndex(([s]) => s === step);
  return (
    <div className="language-onboarding setup-wizard" role="dialog" aria-modal="true" aria-label={t("Kurulum")}>
      <div className="language-onboarding-card setup-card">
        <ol className="setup-steps" aria-label={t("Kurulum adımları")}>
          {steps.map(([key, label], i) => (
            <li key={key} className={i < current ? "done" : i === current ? "active" : ""} aria-current={i === current ? "step" : undefined}>
              <span>{i + 1}</span>
              {label}
            </li>
          ))}
        </ol>
        <img src={logo} alt="" />
        {step === "language" && (
          <>
            <h2>{t("PatronLauncher’a hoş geldin")}</h2>
            <p className="lbl">
              {t("Başlamak için launcher dilini seç. Daha sonra Ayarlar › Genel bölümünden değiştirebilirsin.")}
            </p>
            <LanguageGrid value={language} onChange={setDraft} />
            <button
              className="btn primary language-continue"
              onClick={() => {
                save({ language, setup_pending: true });
                afterLanguage();
              }}
            >
              {t("Devam et")} →
            </button>
          </>
        )}
        {step === "loading" && <p className="lbl">{t("Hazırlanıyor…")}</p>}
        {step === "folder" && folder && (
          <>
            <h2>{t("PatronLauncher nerede dursun?")}</h2>
            <p className="lbl">
              {t("Dünyaların, modların ve oyun ayarların bu klasörde saklanır. Çoğu oyuncu için varsayılan klasör uygundur.")}
            </p>
            <div className="setup-folders" role="radiogroup" aria-label={t("Veri klasörü")}>
              <button
                role="radio"
                aria-checked={!custom}
                className={"import-choice" + (!custom ? " active" : "")}
                disabled={restarting}
                onClick={() => setCustom(null)}
              >
                <strong>{t("Varsayılan klasör")}</strong>
                <code>{folder.default_path}</code>
              </button>
              <button
                role="radio"
                aria-checked={!!custom}
                className={"import-choice" + (custom ? " active" : "")}
                disabled={restarting}
                onClick={() => void pick()}
              >
                <strong>{t("Başka klasör seç")}</strong>
                {custom ? <code>{custom}</code> : <span>{t("Örneğin daha büyük bir sürücü.")}</span>}
              </button>
            </div>
            {custom && (
              <p className="lbl">
                {t("Klasör doluysa içinde \"PatronLauncher\" adında yeni bir klasör açılır. Launcher yeni klasörle yeniden başlar.")}
              </p>
            )}
            {error && (
              <p className="import-error" role="alert">
                {error}
              </p>
            )}
            <div className="import-actions">
              <button className="btn" disabled={restarting} onClick={() => setStep("language")}>
                ← {t("Geri")}
              </button>
              <button className="btn primary" disabled={restarting} onClick={() => void confirmFolder()}>
                {restarting ? t("Yeniden başlatılıyor…") : t("Devam et") + " →"}
              </button>
            </div>
          </>
        )}
        {step === "import" && (
          <>
            <h2>{t("Minecraft dosyalarını getir")}</h2>
            <p className="lbl">
              {t("Başka bir launcher kullandıysan dünyalarını, sunucularını ve tuş ayarlarını PatronLauncher'a kopyalayabilirsin.")}
            </p>
            <ImportPanel finish={() => save({ setup_pending: false })} finishLabel={t("Başla")} />
          </>
        )}
      </div>
    </div>
  );
}
