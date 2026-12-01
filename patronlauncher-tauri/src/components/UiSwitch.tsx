import { useState, type MouseEvent } from "react";
import { useAppearance, type UiMode } from "../appearance";
import { t } from "../i18n";
import mark from "../assets/patronlauncher3transparent-mark.png";
import "../styles/ui-switch.css";

/**
 * İki arayüz arasında tek, her iki arayüzde de aynı yerde duran geçiş anahtarı (üst çubuğun ortası).
 * Seçili taraf dolu görünür; diğer tarafa tıklayınca vurgu kayar ve geçiş perdesi açılır.
 */
export default function UiSwitch() {
  const { prefs, switchUi } = useAppearance();
  // Vurgu tıklanır tıklanmaz kayar; arayüz perde kapandığında değişir.
  const [target, setTarget] = useState<UiMode | null>(null);
  const active = target ?? prefs.ui_mode;
  const go = (to: UiMode, e: MouseEvent) => {
    if (active === to) return;
    setTarget(to);
    switchUi(to, { x: e.clientX, y: e.clientY });
  };
  return (
    <div className="ui-switch-seg" role="tablist" aria-label={t("Arayüz")} data-active={active}>
      <i className="ui-switch-thumb" aria-hidden="true" />
      <button
        role="tab"
        aria-selected={active === "launcher"}
        className={active === "launcher" ? "on" : ""}
        title={t("Klasik launcher: sürümler, profiller ve modlar")}
        onClick={(e) => go("launcher", e)}
      >
        <img src={mark} alt="" />
        <span>
          Patron<b>Launcher</b>
        </span>
      </button>
      <button
        role="tab"
        aria-selected={active === "pclient"}
        className={active === "pclient" ? "on" : ""}
        title={t("PClient: hazır modüllerle gelen kendi oyun istemcimiz")}
        onClick={(e) => go("pclient", e)}
      >
        <img src={mark} alt="" />
        <span>
          P<b>Client</b>
        </span>
      </button>
    </div>
  );
}
