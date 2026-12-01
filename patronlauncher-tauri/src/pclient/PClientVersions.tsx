import { useEffect, useRef, useState, type CSSProperties, type KeyboardEvent, type MouseEvent, type ReactNode } from "react";
import { invoke } from "@tauri-apps/api/core";
import type { Snapshot } from "../types/core";
import type { Run } from "../backend";
import { t } from "../i18n";
import { PcIcon } from "./icons";
import { announceLaunch } from "./launch";
import { versionArt } from "../versionArt";
import { versionEffect } from "../versionEffects";
import VersionFx from "../components/VersionFx";
import { ensurePerformanceChoice, type PClientRelease as Release } from "./PerformancePrompt";

/** Kapaktaki sürüm yazısı ve parlaması o sürüm ailesinin renklerini alır. */
const coverColors = (minecraft: string) => {
  const fx = versionEffect(minecraft);
  return { "--va": fx.a, "--vb": fx.b } as CSSProperties;
};

function Cover({ minecraft, children }: { minecraft: string; children?: ReactNode }) {
  return (
    <div className="pc-edition-cover">
      <img className="pc-edition-art" src={versionArt(minecraft)} alt="" loading="lazy" />
      <VersionFx version={minecraft} />
      <div className="pc-edition-title" aria-hidden="true">
        <span className="pc-edition-glow" />
        <small>Minecraft</small>
        <strong data-text={minecraft}>{minecraft}</strong>
      </div>
      {children}
    </div>
  );
}

/**
 * PClient sürümleri: oyuncu oynamak istediği Minecraft sürümünün kartına tıklar, o sürüm seçilir. Kurulum ve
 * performans modları kartın altındaki tek düğme ve tek anahtarla yönetilir.
 */
export default function PClientVersions({ s, run }: { s: Snapshot; run: Run }) {
  const [releases, setReleases] = useState<Release[]>([]);
  const [error, setError] = useState("");
  const [working, setWorking] = useState("");
  // Yeni seçilen kart kısa bir "seçildi" animasyonu oynatır.
  const [picked, setPicked] = useState("");
  const pickTimer = useRef<number | undefined>(undefined);
  const load = () =>
    invoke<Release[]>("pclient_versions")
      .then(setReleases)
      .catch((e) => setError(String(e)));
  useEffect(() => {
    void load();
    return () => window.clearTimeout(pickTimer.current);
  }, []);
  // Kurulum bitince "Kurulu" durumu yenilenir.
  useEffect(() => {
    if (!s.busy) void load();
  }, [s.busy]);

  const free = !s.busy && !s.running && !s.load_failed;
  const select = (minecraft: string) =>
    invoke<Release[]>("pclient_select_version", { version: minecraft })
      .then((list) => {
        setReleases(list);
        setError("");
        setPicked(minecraft);
        window.clearTimeout(pickTimer.current);
        pickTimer.current = window.setTimeout(() => setPicked(""), 900);
      })
      .catch((e) => setError(String(e)));
  const setPerformance = async (r: Release, install: boolean) => {
    setWorking(r.minecraft);
    setError("");
    try {
      setReleases(await invoke<Release[]>("pclient_performance", { version: r.minecraft, install }));
    } catch (e) {
      setError(String(e));
    } finally {
      setWorking("");
    }
  };
  const install = async (r: Release) => {
    if (!r.selected) await select(r.minecraft);
    if (!(await ensurePerformanceChoice())) return;
    announceLaunch("install");
    await run("pclient_install", {});
  };
  // Kartın kendisi seçim düğmesidir; içindeki düğmeler kendi işini yapar.
  const pick = (r: Release) => {
    if (free && !r.selected) void select(r.minecraft);
  };
  const keyPick = (e: KeyboardEvent, r: Release) => {
    if (e.target !== e.currentTarget || (e.key !== "Enter" && e.key !== " ")) return;
    e.preventDefault();
    pick(r);
  };
  const inside = (e: MouseEvent, action: () => void) => {
    e.stopPropagation();
    action();
  };
  const ready = releases.filter((r) => r.ready);
  const planned = releases.filter((r) => !r.ready);
  const current = ready.find((r) => r.selected);

  return (
    <div className="pc-editions">
      <section className="pc-editions-intro">
        <div>
          <h3>{t("Hangi sürümde oynamak istersin?")}</h3>
          <p>{t("Bir sürüme tıkla; Oyna düğmesi PClient'ı o sürümle açar.")}</p>
        </div>
        {current && (
          <span className="pc-editions-current" style={coverColors(current.minecraft)}>
            <small>{t("Seçili sürüm")}</small>
            <b>{current.minecraft}</b>
          </span>
        )}
      </section>
      {error && (
        <p className="pc-servers-note" role="alert">
          {error}
        </p>
      )}
      <div className="pc-edition-grid">
        {ready.map((r, i) => {
          const perf = r.performance === "installed";
          return (
            <article
              key={r.minecraft}
              className={"pc-edition" + (r.selected ? " on" : "") + (picked === r.minecraft ? " picked" : "") + (free ? "" : " locked")}
              style={{ "--i": i, ...coverColors(r.minecraft) } as CSSProperties}
              role="button"
              tabIndex={0}
              aria-pressed={r.selected}
              aria-label={t("Minecraft {version} sürümünü seç", { version: r.minecraft })}
              onClick={() => pick(r)}
              onKeyDown={(e) => keyPick(e, r)}
            >
              <Cover minecraft={r.minecraft}>
                {r.selected && (
                  <span className="pc-edition-ribbon">
                    <PcIcon name="check" /> {t("Seçili")}
                  </span>
                )}
                <span className={"pc-edition-state" + (r.installed ? " ok" : "")}>
                  <PcIcon name={r.installed ? "check" : "download"} /> {r.installed ? t("Kurulu") : t("İndirilmedi")}
                </span>
              </Cover>
              <button
                className={"pc-edition-perf" + (perf ? " on" : "")}
                role="switch"
                aria-checked={perf}
                disabled={!free || working === r.minecraft}
                title={t("Sodium, Lithium gibi FPS artıran modlar")}
                onClick={(e) => inside(e, () => void setPerformance(r, !perf))}
              >
                <PcIcon name="bolt" />
                <span>{working === r.minecraft ? t("Kuruluyor…") : t("Performans modları")}</span>
                <i aria-hidden="true" />
              </button>
              <footer>
                {!r.selected ? (
                  <button className="pc-edition-pick" disabled={!free} onClick={(e) => inside(e, () => pick(r))}>
                    {t("Bu sürümü seç")}
                  </button>
                ) : (
                  <button
                    className={r.installed ? "pc-edition-pick ghost" : "pc-server-join"}
                    disabled={!free}
                    onClick={(e) => inside(e, () => void install(r))}
                  >
                    {r.installed ? t("Onar / güncelle") : t("Kur")}
                  </button>
                )}
              </footer>
            </article>
          );
        })}
      </div>
      {planned.length > 0 && (
        <section className="pc-editions-soon">
          <h4>{t("Yakında")}</h4>
          <div className="pc-edition-grid small">
            {planned.map((r, i) => (
              <article key={r.minecraft} className="pc-edition soon" style={{ "--i": ready.length + i, ...coverColors(r.minecraft) } as CSSProperties}>
                <Cover minecraft={r.minecraft}>
                  <span className="pc-edition-state">{t("Hazırlanıyor")}</span>
                </Cover>
              </article>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
