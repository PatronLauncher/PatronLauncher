import { useEffect, useRef, useState } from "react";
import { t } from "../i18n";
import { statusText } from "../statusText";
import type { Snapshot } from "../types/core";
import Modal from "./Modal";

/** Onarımın ilerlemesi ve sonucu: ne denetlendi, bozuk dosya var mıydı. Onar düğmeleri bu pencereyi açar. */
export default function RepairDialog({ s, close }: { s: Snapshot; close: () => void }) {
  // Pencere açılırken önceki onarımın sonucu durabilir; yeni sonuç ancak işlem başladıktan sonra gösterilir.
  const previous = useRef(s.repair_result);
  const [began, setBegan] = useState(s.busy);
  useEffect(() => {
    if (s.busy || s.repair_result !== previous.current) setBegan(true);
  }, [s.busy, s.repair_result]);
  const done = began && !s.busy;
  return (
    <Modal title={t("Onarım")} close={close}>
      {done ? (
        <ul className="crash-steps">
          {(s.repair_result ?? [s.status]).map((line) => (
            <li key={line}>{statusText(line)}</li>
          ))}
        </ul>
      ) : (
        <div className="import-progress" role="status">
          <span className="import-spinner" aria-hidden="true" />
          <span>{statusText(s.status)}</span>
        </div>
      )}
      <div className="import-actions">
        <button className="btn primary" disabled={s.busy} onClick={close}>
          {t("Kapat")}
        </button>
      </div>
    </Modal>
  );
}
