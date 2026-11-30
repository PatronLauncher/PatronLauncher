import { useEffect, useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import { languages, msg, setLanguage, t, type Language } from "../i18n";
import logo from "../assets/patronlauncher3transparent-mark.png";

const REASONS: [string, string][] = [
  ["slow", msg("Yavaş ya da takılıyor")],
  ["broken", msg("Hata aldım ya da oyun açılmadı")],
  ["other_launcher", msg("Başka bir launcher kullanacağım")],
  ["not_needed", msg("Artık ihtiyacım yok")],
  ["other", msg("Başka bir sebep")],
];

/**
 * Windows kaldırıcısının açtığı geri bildirim penceresi (`--uninstall-feedback`). Kişisel bilgi gönderilmez:
 * yalnızca seçilen sebep, isteğe bağlı not, launcher sürümü ve dil.
 */
export default function UninstallPage() {
  const [, setReady] = useState(false),
    [reason, setReason] = useState<string | null>(null),
    [note, setNote] = useState(""),
    [wipe, setWipe] = useState(false),
    [dataPath, setDataPath] = useState(""),
    [busy, setBusy] = useState(false),
    [error, setError] = useState("");
  useEffect(() => {
    invoke<{ language: string; data_path: string }>("uninstall_info")
      .then((info) => {
        if (languages.some((l) => l.code === info.language)) setLanguage(info.language as Language);
        setDataPath(info.data_path);
      })
      .catch(() => {})
      .finally(() => setReady(true));
  }, []);
  const finish = async (send: boolean) => {
    setBusy(true);
    setError("");
    try {
      await invoke("uninstall_finish", { reason: send ? reason : null, note: send ? note : "", wipe });
    } catch (e) {
      setBusy(false);
      setError(String(e));
    }
  };
  return (
    <div className="uninstall-page">
      <img src={logo} alt="" />
      <h1>{t("Neden ayrılıyorsun?")}</h1>
      <p className="lbl">{t("Cevabın PatronLauncher'ı herkes için daha iyi yapmamıza yardım eder. İstersen hiçbir şey göndermeden de kaldırabilirsin.")}</p>
      <div className="uninstall-reasons" role="radiogroup" aria-label={t("Sebep")}>
        {REASONS.map(([key, label]) => (
          <button
            key={key}
            role="radio"
            aria-checked={reason === key}
            className={"import-choice" + (reason === key ? " active" : "")}
            disabled={busy}
            onClick={() => setReason(key)}
          >
            <strong>{t(label)}</strong>
          </button>
        ))}
      </div>
      <label className="uninstall-note">
        <span>{t("Not (isteğe bağlı)")}</span>
        <textarea maxLength={500} rows={3} value={note} disabled={busy} onChange={(e) => setNote(e.target.value)} />
        <small className="lbl">{t("Lütfen kişisel bilgi (ad, e-posta, şifre) yazma. Gönderilen: sebep, not, launcher sürümü ve dil.")}</small>
      </label>
      <label className="uninstall-wipe">
        <input type="checkbox" checked={wipe} disabled={busy} onChange={(e) => setWipe(e.target.checked)} />
        <span>
          <strong>{t("Bütün verilerimi de sil")}</strong>
          <small className="lbl">
            {t("Dünyalar, modlar, ayarlar ve kayıtlı oturumlar kalıcı olarak silinir. Geri alınamaz.")}
            {dataPath && <code>{dataPath}</code>}
          </small>
        </span>
      </label>
      {error && (
        <p className="import-error" role="alert">
          {error}
        </p>
      )}
      <div className="import-actions uninstall-actions">
        <button className="btn" disabled={busy} onClick={() => void finish(false)}>
          {t("Göndermeden kaldır")}
        </button>
        <button className="btn primary" disabled={busy || !reason} onClick={() => void finish(true)}>
          {busy ? t("Kaldırılıyor…") : t("Gönder ve kaldır")}
        </button>
      </div>
    </div>
  );
}
