import { t } from "../i18n";
import { useEffect, useRef, useState, type ReactNode } from "react";
import "../styles/modal.css";

/** Kapanış animasyonunun süresi (modal.css ile aynı). */
const CLOSE_MS = 200;

export default function Modal({
  title,
  close,
  children,
  locked = false,
}: {
  title: string;
  close: () => void;
  children: ReactNode;
  locked?: boolean;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const [closing, setClosing] = useState(false);
  const timer = useRef<number | undefined>(undefined);
  useEffect(() => {
    ref.current?.showModal();
    return () => window.clearTimeout(timer.current);
  }, []);
  // × ya da Esc ile kapanırken pencere önce küçülerek kaybolur, sonra kapatılır.
  const requestClose = () => {
    if (locked || closing) return;
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) return close();
    setClosing(true);
    timer.current = window.setTimeout(close, CLOSE_MS);
  };
  return (
    <dialog
      ref={ref}
      className={"profile-modal v-mod-consent ui-modal" + (closing ? " closing" : "")}
      aria-label={title}
      onCancel={(e) => {
        e.preventDefault();
        requestClose();
      }}
    >
      <div className="actions modal-heading">
        <h2>{title}</h2>
        <button
          className="btn"
          type="button"
          aria-label={t("Pencereyi kapat")}
          disabled={locked}
          onClick={requestClose}
        >
          ×
        </button>
      </div>
      {children}
    </dialog>
  );
}
