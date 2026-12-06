import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { t } from "../i18n";
import "../styles/tour.css";

type Step = { target: string; title: string; text: string };

/** PatronLauncher arayüzünün adımları (ana sayfa açıkken). */
function launcherSteps(): Step[] {
  return [
    {
      target: ".home-play",
      title: t("Oyna"),
      text: t("Bir sürüm ya da profil seç ve Oyna'ya bas. Gereken dosyaları launcher kendisi indirir."),
    },
    {
      target: '.side .nav[data-p="versions"]',
      title: t("Sürümler"),
      text: t("Vanilla, Fabric, Quilt, Forge ve NeoForge sürümlerini tek tıkla kur."),
    },
    {
      target: '.side .nav[data-p="mods"]',
      title: t("Keşfet"),
      text: t("Modrinth ve CurseForge'dan mod, mod paketi, kaynak paketi ve gölgelendirici bul; uyumu launcher denetler."),
    },
    {
      target: '.side .nav[data-p="profiles"]',
      title: t("Profiller"),
      text: t("Her profilin kendi modları, dünyaları ve ayarları olur; profiller birbirini bozmaz."),
    },
    {
      target: '.side .nav[data-p="account"]',
      title: t("Hesaplar"),
      text: t("Microsoft hesabınla giriş yap; birden çok hesabı buradan yönet."),
    },
    {
      target: '.side .nav[data-p="settings"]',
      title: t("Ayarlar"),
      text: t("Görünüm, bellek ve Java ayarları burada. PClient'a geçebilir, bu tanıtımı yeniden açabilirsin."),
    },
  ];
}

/** PClient arayüzünün adımları (Oyna sayfası açıkken). */
function pclientSteps(): Step[] {
  return [
    {
      target: ".pc-launch",
      title: t("Oyna"),
      text: t("PClient arka planda hazır bekler; Oyna'ya basınca oyun birkaç saniyede açılır."),
    },
    {
      target: '.pc-nav[data-p="servers"]',
      title: t("Sunucular"),
      text: t("Sunucuları keşfet, tek tıkla katıl."),
    },
    {
      target: '.pc-nav[data-p="editions"]',
      title: t("Sürümler"),
      text: t("PClient'ın hangi Minecraft sürümüyle açılacağını seç."),
    },
    {
      target: '.pc-nav[data-p="modules"]',
      title: t("Modüller"),
      text: t("Oyundayken Sağ Shift ile PClient menüsünü aç; modülleri oradan açıp kapatabilir, HUD'u düzenleyebilirsin."),
    },
    {
      target: '.pc-nav[data-p="account"]',
      title: t("Hesaplar"),
      text: t("Microsoft hesabınla giriş yap; birden çok hesabı buradan yönet."),
    },
    {
      target: '.pc-nav[data-p="settings"]',
      title: t("Ayarlar"),
      text: t("Görünüm ve oyun ayarları burada. PatronLauncher'a dönebilir, bu tanıtımı yeniden açabilirsin."),
    },
  ];
}

type Box = { top: number; left: number; width: number; height: number };

/** Öğenin ekrandaki alanı; kendi kutusu olmayan (display: contents) öğede alt öğelerinin kapladığı alan. */
function area(el: Element | null): Box | null {
  if (!el) return null;
  const r = el.getBoundingClientRect();
  if (r.width > 0 && r.height > 0) return { top: r.top, left: r.left, width: r.width, height: r.height };
  const parts = [...el.children].map((c) => c.getBoundingClientRect()).filter((c) => c.width > 0 && c.height > 0);
  if (!parts.length) return null;
  const top = Math.min(...parts.map((p) => p.top)),
    left = Math.min(...parts.map((p) => p.left));
  const bottom = Math.max(...parts.map((p) => p.bottom)),
    right = Math.max(...parts.map((p) => p.right));
  return { top, left, width: right - left, height: bottom - top };
}
const PAD = 6;
const CARD_W = 320;
const GAP = 14;

/** Kartın konumu: hedefin sağı, altı, üstü; sığmazsa ortası. Kart her zaman pencerenin içinde kalır. */
function place(box: Box | null, card: { w: number; h: number }) {
  const vw = innerWidth,
    vh = innerHeight;
  const clamp = (v: number, lo: number, hi: number) => Math.max(lo, Math.min(hi, v));
  if (!box) return { left: (vw - card.w) / 2, top: (vh - card.h) / 2 };
  const right = box.left + box.width + GAP;
  if (right + card.w <= vw - 12) return { left: right, top: clamp(box.top, 12, vh - card.h - 12) };
  const below = box.top + box.height + GAP;
  const left = clamp(box.left, 12, vw - card.w - 12);
  if (below + card.h <= vh - 12) return { left, top: below };
  const above = box.top - GAP - card.h;
  if (above >= 12) return { left, top: above };
  return { left: (vw - card.w) / 2, top: (vh - card.h) / 2 };
}

/**
 * Arayüzün kısa tanıtımı: hedef öğe aydınlatılır, yanında ne işe yaradığı yazar. "Geç" her adımda görünür;
 * Esc de tanıtımı kapatır. Tanıtım bitince ya da geçilince bir daha kendiliğinden açılmaz (Ayarlar'dan açılabilir).
 */
export default function Tour({ variant, done }: { variant: "launcher" | "pclient"; done: () => void }) {
  const steps = variant === "pclient" ? pclientSteps() : launcherSteps();
  const [index, setIndex] = useState(0);
  const [box, setBox] = useState<Box | null>(null);
  const [card, setCard] = useState({ w: CARD_W, h: 170 });
  const cardRef = useRef<HTMLDivElement>(null);
  const nextRef = useRef<HTMLButtonElement>(null);
  const step = steps[index];
  const last = index === steps.length - 1;

  // Hedef kayarsa ya da sayfa düzeni değişirse (yumuşak kaydırma, animasyon) spot her karede izler;
  // durum yalnızca konum değişince güncellenir.
  const measure = useCallback(() => {
    const next = area(document.querySelector(step.target));
    setBox((prev) =>
      prev && next && prev.top === next.top && prev.left === next.left && prev.width === next.width && prev.height === next.height
        ? prev
        : next,
    );
    const c = cardRef.current;
    if (c) setCard((prev) => (prev.w === c.offsetWidth && prev.h === c.offsetHeight ? prev : { w: c.offsetWidth, h: c.offsetHeight }));
  }, [step.target]);

  useLayoutEffect(() => {
    document.querySelector(step.target)?.scrollIntoView({ block: "nearest" });
    measure();
    let frame = requestAnimationFrame(function follow() {
      measure();
      frame = requestAnimationFrame(follow);
    });
    return () => cancelAnimationFrame(frame);
  }, [measure, step.target]);

  useEffect(() => {
    nextRef.current?.focus();
  }, [index]);

  const next = useCallback(() => (last ? done() : setIndex((i) => i + 1)), [last, done]);
  const back = useCallback(() => setIndex((i) => Math.max(0, i - 1)), []);
  useEffect(() => {
    const key = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        e.preventDefault();
        done();
      } else if (e.key === "ArrowRight") next();
      else if (e.key === "ArrowLeft") back();
    };
    addEventListener("keydown", key);
    return () => removeEventListener("keydown", key);
  }, [next, back, done]);

  const pos = place(box, card);
  // Pencere içeriği dönüştürülmüş bir kapsayıcıda; sabit konumlu katman doğrudan body'ye eklenir.
  return createPortal(
    <div className={"tour " + variant} role="dialog" aria-modal="true" aria-labelledby="tour-title" aria-describedby="tour-text">
      {box ? (
        <div
          className="tour-spot"
          style={{ top: box.top - PAD, left: box.left - PAD, width: box.width + PAD * 2, height: box.height + PAD * 2 }}
          aria-hidden="true"
        />
      ) : (
        <div className="tour-dim" aria-hidden="true" />
      )}
      <div className="tour-card" ref={cardRef} style={{ top: pos.top, left: pos.left, width: CARD_W }}>
        <div className="tour-head">
          <span className="tour-count">
            {t("{n}/{total}", { n: index + 1, total: steps.length })}
          </span>
          <button className="tour-skip" onClick={done}>
            {t("Geç")}
          </button>
        </div>
        <h3 id="tour-title">{step.title}</h3>
        <p id="tour-text">{step.text}</p>
        <div className="tour-dots" aria-hidden="true">
          {steps.map((s, i) => (
            <i key={s.target} className={i === index ? "on" : ""} />
          ))}
        </div>
        <div className="tour-actions">
          {index > 0 && (
            <button className="tour-btn" onClick={back}>
              {t("Geri")}
            </button>
          )}
          <button className="tour-btn primary" ref={nextRef} onClick={next}>
            {last ? t("Bitir") : t("İleri")}
          </button>
        </div>
      </div>
    </div>,
    document.body,
  );
}
