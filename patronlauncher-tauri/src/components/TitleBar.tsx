import { useEffect, useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import Modal from "./Modal";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { t } from "../i18n";
import Icon from "./Icon";
import { MusicToggle } from "./MusicPlayer";
import { useAppearance } from "../appearance";
export default function TitleBar({
  onError,
}: {
  onError: (m: string) => void;
}) {
  const { prefs, update } = useAppearance();
  const [trayNotice, setTrayNotice] = useState(false);
  useEffect(() => {
    const key = (e: KeyboardEvent) => {
      if (e.key === "F11") {
        e.preventDefault();
        void getCurrentWindow()
          .isFullscreen()
          .then((full) => getCurrentWindow().setFullscreen(!full))
          .catch(() => onError(t("Tam ekran değiştirilemedi.")));
      }
    };
    window.addEventListener("keydown", key);
    return () => window.removeEventListener("keydown", key);
  }, [onError]);
  const act = async (a: "minimize" | "toggleMaximize" | "close") => {
    // Arka planda çalışma açıksa ilk kapatışta launcher'ın tepside kalacağı bir kez anlatılır.
    if (a === "close" && !prefs.tray_notice_seen && (await invoke<boolean>("background_state").catch(() => false))) {
      setTrayNotice(true);
      return;
    }
    try {
      await getCurrentWindow()[a]();
    } catch {
      onError(t("Pencere işlemi tamamlanamadı."));
    }
  };
  return (
    <>
    {trayNotice && (
      <Modal title={t("PatronLauncher arka planda çalışacak")} close={() => setTrayNotice(false)}>
        <p>{t("Pencereyi kapatınca launcher sistem tepsisinde (saatin yanında) çalışmaya devam eder; böylece oyun hazır bekler ve Oyna'ya basınca anında açılır. Tepsideki simgeye tıklayarak geri açabilirsin. Bunu Ayarlar › Oyun bölümünden kapatabilirsin.")}</p>
        <div className="import-actions">
          <button className="btn" onClick={() => void invoke("quit_app")}>
            {t("Tamamen kapat")}
          </button>
          <button
            className="btn primary"
            onClick={() => {
              setTrayNotice(false);
              update({ tray_notice_seen: true });
              void getCurrentWindow().close();
            }}
          >
            {t("Tamam, arka planda kalsın")}
          </button>
        </div>
      </Modal>
    )}
    <div
      className="titlebar"
      data-tauri-drag-region
      onDoubleClick={(e) => {
        if (!(e.target as HTMLElement).closest("button"))
          void act("toggleMaximize");
      }}
    >
      <span data-tauri-drag-region>
        {prefs.ui_mode === "pclient" ? "PClient · PatronLauncher" : "PatronLauncher"}
      </span>
      <div className="titlebar-tools">
        <MusicToggle />
      </div>
      {/* Soldan sağa: küçült, büyüt, kapat. */}
      <div className="window-controls">
        <button
          className="window-minimize"
          aria-label={t("Küçült")}
          title={t("Küçült")}
          onClick={() => void act("minimize")}
        >
          <Icon name="minimize" />
        </button>
        <button
          className="window-maximize"
          aria-label={t("Büyüt veya geri yükle")}
          title={t("Büyüt veya geri yükle")}
          onClick={() => void act("toggleMaximize")}
        >
          <Icon name="maximize" />
        </button>
        <button
          className="window-close"
          aria-label={t("Kapat")}
          title={t("Kapat")}
          onClick={() => void act("close")}
        >
          <Icon name="close" />
        </button>
      </div>
    </div>
    </>
  );
}
