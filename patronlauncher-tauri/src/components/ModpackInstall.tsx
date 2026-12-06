import { useEffect, useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import type { Reply, Snapshot } from "../types/core";
import { t } from "../i18n";
import { statusText } from "../statusText";
import { Select } from "./Controls";
import Modal from "./Modal";

type Blocked = { name: string; file: string; url?: string | null };
type Info = {
  token: string;
  name: string;
  version: string;
  mc: string;
  loader: string;
  loader_version?: string | null;
  files: number;
  total_bytes: number;
  blocked: Blocked[];
};
type Check = {
  compatible: boolean;
  reason?: string | null;
  loader_change?: { from?: string | null; to: string } | null;
  conflicts: string[];
  overwrite: number;
};

const modLoaders = ["Fabric", "Quilt", "NeoForge", "Forge"];
const size = (bytes: number) => (bytes >= 1024 ** 3 ? `${(bytes / 1024 ** 3).toFixed(1)} GB` : `${Math.max(1, Math.round(bytes / 1024 ** 2))} MB`);

/**
 * Mod paketi kurulumu (Modrinth ve CurseForge). Önerilen yol paketle yeni profil oluşturmaktır; seçili profile
 * eklemede uyum denetlenir: sürüm ya da yükleyici uymazsa yalnızca yeni profil önerilir, paketteki modların
 * profilde başka sürümleri varsa (çökme düzeltmesindeki gibi) listelenir ve oyuncu "Düzelt ve kur" ile onları
 * kenara alabilir ya da vazgeçebilir.
 */
export default function ModpackInstall({
  s,
  source,
  project,
  title,
  close,
  onState,
}: {
  s: Snapshot;
  source: "modrinth" | "curseforge";
  project: string;
  title: string;
  close: () => void;
  onState: (s: Snapshot) => void;
}) {
  const [info, setInfo] = useState<Info | null>(null);
  const [error, setError] = useState("");
  const [mode, setMode] = useState<"new" | "add">("new");
  const [name, setName] = useState(title.slice(0, 32));
  const candidates = s.profiles.filter((p) => p.kind !== "Quick" && modLoaders.includes(p.loader ?? ""));
  const [target, setTarget] = useState(
    candidates.some((p) => p.id === s.selected_profile) ? (s.selected_profile ?? "") : (candidates[0]?.id ?? ""),
  );
  const [check, setCheck] = useState<Check | null>(null);
  const [checking, setChecking] = useState(false);
  const [phase, setPhase] = useState<"choose" | "installing">("choose");
  // Kurulum işi çekirdeğe teslim edildi mi (öncesinde "bitti" gösterilmez).
  const [started, setStarted] = useState(false);

  useEffect(() => {
    let live = true;
    invoke<Info>("modpack_inspect", { source, project })
      .then((i) => {
        if (!live) return;
        setInfo(i);
        setName(i.name.slice(0, 32));
      })
      .catch((e) => live && setError(String(e)));
    return () => {
      live = false;
    };
  }, [source, project]);

  useEffect(() => {
    setCheck(null);
    if (!info || mode !== "add" || !target) return;
    let live = true;
    setChecking(true);
    invoke<Check>("modpack_check", { token: info.token, id: target })
      .then((c) => live && setCheck(c))
      .catch((e) => live && setError(String(e)))
      .finally(() => live && setChecking(false));
    return () => {
      live = false;
    };
  }, [info, mode, target]);

  const busy = s.busy || s.running;
  const install = async (fix: boolean) => {
    if (!info) return;
    setError("");
    setPhase("installing");
    try {
      const reply = await invoke<Reply>("modpack_install", {
        token: info.token,
        id: mode === "new" ? null : target,
        name: mode === "new" ? name : null,
        fix,
      });
      onState(reply.state);
      setStarted(true);
    } catch (e) {
      setPhase("choose");
      setError(String(e));
    }
  };

  if (phase === "installing") {
    const done = started && !busy;
    return (
      <Modal title={t("Mod paketi kuruluyor")} close={close} locked={!done}>
        <p className="crash-reason">{info?.name ?? title}</p>
        <p className="lbl" role="status">
          {statusText(s.status)}
        </p>
        {done && (
          <div className="import-actions">
            <button className="btn primary" onClick={close}>
              {t("Kapat")}
            </button>
          </div>
        )}
      </Modal>
    );
  }

  const incompatible = mode === "add" && !!check && !check.compatible;
  const conflicts = mode === "add" && check?.compatible ? check.conflicts : [];
  return (
    <Modal title={t("Mod paketini kur")} close={close}>
      <p className="crash-reason">{info ? `${info.name} ${info.version}` : title}</p>
      {!info && !error && <p className="lbl">{t("Mod paketi inceleniyor…")}</p>}
      {info && (
        <>
          <p className="lbl">
            {t("Minecraft {mc} · {loader} · {files} dosya · {size}", {
              mc: info.mc,
              loader: info.loader,
              files: info.files,
              size: size(info.total_bytes),
            })}
          </p>
          <div className="modpack-choice" role="radiogroup" aria-label={t("Kurulum biçimi")}>
            <label className={"modpack-option" + (mode === "new" ? " on" : "")}>
              <input type="radio" name="modpack-mode" checked={mode === "new"} onChange={() => setMode("new")} />
              <span>
                <strong>{t("Yeni profil oluştur (önerilen)")}</strong>
                <small>{t("Paket kendi profilinde çalışır; mevcut profillerine dokunulmaz.")}</small>
              </span>
            </label>
            {mode === "new" && (
              <input
                className="field"
                aria-label={t("Profil adı")}
                maxLength={32}
                value={name}
                onChange={(e) => setName(e.target.value)}
              />
            )}
            <label className={"modpack-option" + (mode === "add" ? " on" : "") + (candidates.length ? "" : " off")}>
              <input
                type="radio"
                name="modpack-mode"
                disabled={!candidates.length}
                checked={mode === "add"}
                onChange={() => setMode("add")}
              />
              <span>
                <strong>{t("Seçili profile ekle")}</strong>
                <small>
                  {candidates.length
                    ? t("Paketin modları ve ayarları seçtiğin profile eklenir.")
                    : t("Mod yükleyicili bir profilin yok.")}
                </small>
              </span>
            </label>
            {mode === "add" && (
              <Select aria-label={t("Hedef profil")} className="field" value={target} onChange={(e) => setTarget(e.target.value)}>
                {candidates.map((p) => (
                  <option key={p.id} value={p.id}>
                    {`${p.name} · ${p.version} · ${p.loader}`}
                  </option>
                ))}
              </Select>
            )}
          </div>
          {mode === "add" && checking && <p className="lbl">{t("Uyumluluk denetleniyor…")}</p>}
          {incompatible && (
            <p className="modpack-warn">
              {check?.reason} {t("Bu paket yalnızca yeni bir profil olarak kurulabilir.")}
            </p>
          )}
          {mode === "add" && check?.compatible && check.loader_change && (
            <p className="lbl">
              {t("Profilin yükleyici sürümü {from} → {to} olarak değişecek.", {
                from: check.loader_change.from ?? "-",
                to: check.loader_change.to,
              })}
            </p>
          )}
          {conflicts.length > 0 && (
            <>
              <p className="modpack-warn">
                {t("Profilde bu paketteki modların başka sürümleri var. Düzeltirsen kenara alınacaklar (patron-disabled-mods klasörüne):")}
              </p>
              <ul className="crash-steps">
                {conflicts.map((c) => (
                  <li key={c}>{c}</li>
                ))}
              </ul>
            </>
          )}
          {mode === "add" && check?.compatible && check.overwrite > 0 && (
            <p className="lbl">{t("{n} ayar dosyası paketteki sürümüyle değiştirilecek.", { n: check.overwrite })}</p>
          )}
          {info.blocked.length > 0 && (
            <>
              <p className="modpack-warn">
                {t("Bu dosyaların yazarı başka launcher'lardan indirmeye izin vermiyor. Kurulumdan sonra elle indirip profilin mods klasörüne ekle:")}
              </p>
              <ul className="crash-steps modpack-blocked">
                {info.blocked.map((b) => (
                  <li key={b.file}>
                    <span>{b.name}</span>
                    {b.url && (
                      <button className="btn" onClick={() => void invoke("open_external", { url: b.url })}>
                        {t("Elle indir")}
                      </button>
                    )}
                  </li>
                ))}
              </ul>
            </>
          )}
        </>
      )}
      {error && (
        <p className="modpack-warn" role="alert">
          {error}
        </p>
      )}
      <div className="import-actions">
        <button className="btn" onClick={close}>
          {t("Vazgeç")}
        </button>
        {info && (incompatible || conflicts.length > 0) && (
          <button className="btn" disabled={busy} onClick={() => setMode("new")}>
            {t("Yeni profil oluştur")}
          </button>
        )}
        {info && mode === "new" && (
          <button className="btn primary" disabled={busy || !name.trim()} onClick={() => void install(false)}>
            {t("Kur")}
          </button>
        )}
        {info && mode === "add" && check?.compatible && (
          <button className="btn primary" disabled={busy || checking} onClick={() => void install(conflicts.length > 0)}>
            {conflicts.length ? t("Düzelt ve kur") : t("Kur")}
          </button>
        )}
      </div>
    </Modal>
  );
}
