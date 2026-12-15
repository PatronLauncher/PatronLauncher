import { useState } from "react";
import type { Run } from "../backend";
import { useAppearance } from "../appearance";
import { t } from "../i18n";
import type { Snapshot } from "../types/core";
import Modal from "./Modal";
import RepairDialog from "./RepairDialog";

/** Oyun art arda açılamazsa uygulama dosyalarını onarmayı önerir; "Tekrar gösterme" ile kalıcı kapatılır. */
export default function RepairHint({ s, run }: { s: Snapshot; run: Run }) {
  const { prefs, update } = useAppearance();
  const [never, setNever] = useState(false);
  const [repairing, setRepairing] = useState(false);
  if (repairing) return <RepairDialog s={s} close={() => setRepairing(false)} />;
  if (!s.suggest_repair || prefs.repair_hint_off || s.crash || s.crash_fixed || s.running) return null;
  const close = () => {
    if (never) update({ repair_hint_off: true });
    void run("repair_hint_dismiss", {});
  };
  return (
    <Modal title={t("Oyun açılmıyor mu?")} close={close}>
      <p>{t("Oyun birkaç kez üst üste açılamadı. Uygulama dosyalarını onarmak çoğu zaman sorunu çözer; dünyalarına, ayarlarına ve modlarına dokunulmaz.")}</p>
      <label className="repair-hint-never">
        <input type="checkbox" checked={never} onChange={(e) => setNever(e.target.checked)} />
        {t("Tekrar gösterme")}
      </label>
      <div className="import-actions">
        <button className="btn" onClick={close}>
          {t("Kapat")}
        </button>
        <button
          className="btn primary"
          disabled={s.busy}
          onClick={() => {
            if (never) update({ repair_hint_off: true });
            setRepairing(true);
            void run("repair", {});
          }}
        >
          {t("Onar")}
        </button>
      </div>
    </Modal>
  );
}
