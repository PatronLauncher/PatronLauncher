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
import VersionTitle from "../components/VersionTitle";
import Modal from "../components/Modal";
import RepairDialog from "../components/RepairDialog";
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
      <VersionTitle version={minecraft} />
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
  // Kaldırma onayı bekleyen sürüm ve kaldırma sonrası bilgi.
  const [removing, setRemoving] = useState<Release | null>(null);
  const [removeBusy, setRemoveBusy] = useState(false);
  const [repairing, setRepairing] = useState(false);
  const [notice, setNoticeText] = useState("");
  // Bilgi satırı birkaç saniye sonra ya da yeni bir işlemde kendiliğinden kaybolur.
  const noticeTimer = useRef<number | undefined>(undefined);
  const setNotice = (text: string) => {
    setNoticeText(text);
    window.clearTimeout(noticeTimer.current);
    if (text) noticeTimer.current = window.setTimeout(() => setNoticeText(""), 6000);
  };
  // Yeni seçilen kart kısa bir "seçildi" animasyonu oynatır.
  const [picked, setPicked] = useState("");
  const pickTimer = useRef<number | undefined>(undefined);
  const load = () =>
    invoke<Release[]>("pclient_versions")
      .then(setReleases)
      .catch((e) => setError(String(e)));
  useEffect(() => {
    void load();
    return () => {
      window.clearTimeout(pickTimer.current);
      window.clearTimeout(noticeTimer.current);
    };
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
        setNotice("");
        setPicked(minecraft);
        window.clearTimeout(pickTimer.current);
        pickTimer.current = window.setTimeout(() => setPicked(""), 900);
      })
      .catch((e) => setError(String(e)));
  const setPerformance = async (r: Release, install: boolean) => {
    setWorking(r.minecraft);
    setError("");
    setNotice("");
    try {
      setReleases(await invoke<Release[]>("pclient_performance", { version: r.minecraft, install }));
    } catch (e) {
      setError(String(e));
    } finally {
      setWorking("");
    }
  };
  const remove = async (r: Release) => {
    setRemoveBusy(true);
    setError("");
    try {
      const done = await invoke<{ releases: Release[]; kept_for: string[] }>("pclient_remove", { version: r.minecraft });
      setReleases(done.releases);
      setNotice(
        done.kept_for.length
          ? t("PClient {version} kaldırıldı. Minecraft dosyaları şu profillerin kullanımı için kaldı: {profiles}", {
              version: r.minecraft,
              profiles: done.kept_for.join(", "),
            })
          : t("PClient {version} kaldırıldı.", { version: r.minecraft }),
      );
    } catch (e) {
      setError(String(e));
    } finally {
      setRemoveBusy(false);
      setRemoving(null);
    }
  };
  const install = async (r: Release) => {
    setNotice("");
    if (!r.selected) await select(r.minecraft);
    if (!(await ensurePerformanceChoice())) return;
    announceLaunch("install");
    await run("pclient_install", {});
  };
  /** Kurulu sürüm: dosyalar baştan denetlenir, PClient ve performans modları güncellenir; sonuç pencerede yazar. */
  const repair = () => {
    setNotice("");
    setRepairing(true);
    void run("repair", { pclientOnly: true });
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
      {notice && !error && (
        <p className="pc-servers-note" role="status">
          {notice}
        </p>
      )}
      <div className="pc-edition-grid">
        {ready.map((r, i) => {
          // Performans modları sürümün kendisiyle birlikte anlamlı: kurulmamış sürümde anahtar kapalı ve pasif.
          const perf = r.installed && r.performance === "installed";
          const installing = s.busy && !s.running && s.working === "PClient " + r.minecraft;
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
                <span className={"pc-edition-state" + (r.installed && !installing ? " ok" : "")}>
                  <PcIcon name={r.installed && !installing ? "check" : "download"} />{" "}
                  {installing ? t("Kuruluyor…") : r.installed ? t("Kurulu") : t("İndirilmedi")}
                </span>
              </Cover>
              <button
                className={"pc-edition-perf" + (perf ? " on" : "")}
                role="switch"
                aria-checked={perf}
                disabled={!free || !r.installed || working === r.minecraft}
                title={r.installed ? r.performance_mods.map(([name]) => name).join(", ") : t("Önce sürümü kur")}
                onClick={(e) => inside(e, () => void setPerformance(r, !perf))}
              >
                <PcIcon name="bolt" />
                <span>{working === r.minecraft ? t("Kuruluyor…") : t("Performans modları")}</span>
                <i aria-hidden="true" />
              </button>
              {r.shaders === false && <p className="pc-edition-note">{t("Bu sürümde shader desteklenmiyor")}</p>}
              <footer>
                {/* Kurulu olmayan sürüm tek adımda seçilip kurulur; kurulu olan seçilir, seçili olan onarılır. */}
                {!r.installed ? (
                  <button className="pc-edition-pick install" disabled={!free} onClick={(e) => inside(e, () => void install(r))}>
                    <PcIcon name="download" /> {t("Bu sürümü kur")}
                  </button>
                ) : !r.selected ? (
                  <button className="pc-edition-pick" disabled={!free} onClick={(e) => inside(e, () => pick(r))}>
                    {t("Bu sürümü seç")}
                  </button>
                ) : (
                  <button className="pc-edition-pick ghost" disabled={!free} onClick={(e) => inside(e, repair)}>
                    {t("Onar / güncelle")}
                  </button>
                )}
                {r.installed && (
                  <button
                    className="pc-edition-remove"
                    disabled={!free}
                    aria-label={t("PClient {version} sürümünü kaldır", { version: r.minecraft })}
                    onClick={(e) => inside(e, () => setRemoving(r))}
                  >
                    <svg viewBox="0 0 24 24" aria-hidden="true">
                      <path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v6M14 11v6" />
                    </svg>
                  </button>
                )}
              </footer>
            </article>
          );
        })}
      </div>
      {repairing && <RepairDialog s={s} close={() => setRepairing(false)} />}
      {removing && (
        <Modal title={t("PClient {version} kaldırılsın mı?", { version: removing.minecraft })} close={() => setRemoving(null)} locked={removeBusy}>
          <p>
            {t(
              "Bu sürümün oyun dosyaları ve performans modları silinir. Ayarların, HUD düzenin ve Modrinth'ten eklediğin modlar kalır; istediğinde tek tıkla yeniden kurabilirsin.",
            )}
          </p>
          <div className="actions pc-perf-actions">
            <button className="btn" disabled={removeBusy} onClick={() => setRemoving(null)}>
              {t("Vazgeç")}
            </button>
            <button className="btn primary" disabled={removeBusy} onClick={() => void remove(removing)}>
              {removeBusy ? t("Kaldırılıyor…") : t("Kaldır")}
            </button>
          </div>
        </Modal>
      )}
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
