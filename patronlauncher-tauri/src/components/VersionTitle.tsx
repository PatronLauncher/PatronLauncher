import type { CSSProperties } from "react";
import { versionEffect } from "../versionEffects";
import "../styles/version-title.css";

/**
 * Sürüm kapağının üstündeki büyük sürüm yazısı (PClient sürümleri ve PatronLauncher sürümleri). Yazı düz beyazdır ve
 * arkasındaki koyu hale ile her kapakta okunur; sürüm ailesinin renkleri parlamada ve alttaki çizgide kalır.
 */
export default function VersionTitle({ version, size = 38 }: { version: string; size?: number }) {
  const fx = versionEffect(version);
  return (
    <div className="vtitle" aria-hidden="true" style={{ "--va": fx.a, "--vb": fx.b, "--vt-size": `${size}px` } as CSSProperties}>
      <span className="vtitle-glow" />
      <small>Minecraft</small>
      <strong>{version}</strong>
      <i className="vtitle-bar" />
    </div>
  );
}
