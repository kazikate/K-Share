import React from "react";
import {
  AbsoluteFill,
  Easing,
  Img,
  Sequence,
  interpolate,
  interpolateColors,
  spring,
  staticFile,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";
import { loadFont as loadInter } from "@remotion/google-fonts/Inter";
import { loadFont as loadMono } from "@remotion/google-fonts/JetBrainsMono";

const { fontFamily: SANS } = loadInter();
const { fontFamily: MONO } = loadMono();

type Lang = "tr" | "en";

const CLAMP = {
  extrapolateLeft: "clamp" as const,
  extrapolateRight: "clamp" as const,
};

const COPY = {
  tr: {
    pills: ["Telefon", "PC", "TV", "Saat", "Web QR"],
    selectFiles: "3 dosya seçildi • 2.24 GB",
    nearby: "YEREL AĞDA BULUNAN CİHAZLAR",
    sendNow: "Hemen Gönder",
    pcStatus: "Yerel Wi-Fi • Hazır",
    tvStatus: "Android TV • Hazır",
    watchStatus: "Wear OS • Hazır",
    handshakeTag: "KSL2 KARŞILIKLI DOĞRULAMA",
    handshakeTitle: "Uçtan Uca Şifreli",
    handshakeSub: "ECDH P-256 + AES-256-GCM",
    verified: "Kimlik Doğrulandı",
    toastTitle: "Kazikate's PC",
    toastSub: "Aktarım isteği kabul edildi",
    transferTag: "PARALEL V3E AKTARIM",
    transferDone: "Aktarım Tamamlandı",
    transferTime: "14.2 sn • %0 Bulut • %100 Yerel",
    stream: "Akış",
    tvLabel: "Android TV",
    tvSub: "Kumanda uyumlu yerel arayüz",
    watchLabel: "Wear OS",
    watchSub: "Bilekten doğrudan gönder",
    qrLabel: "iPhone & Tarayıcı",
    qrSub: "Uygulamasız QR paylaşımı",
    punch: ["Kablo yok.", "İnternet yok.", "Sınır yok."],
    outroBadge: "ÜCRETSİZ & AÇIK KAYNAK",
    outroTag: "Tüm cihazların tek ağda.",
  },
  en: {
    pills: ["Phone", "PC", "TV", "Watch", "Web QR"],
    selectFiles: "3 files selected • 2.24 GB",
    nearby: "NEARBY DEVICES ON LAN",
    sendNow: "Send Now",
    pcStatus: "Local Wi-Fi • Ready",
    tvStatus: "Android TV • Ready",
    watchStatus: "Wear OS • Ready",
    handshakeTag: "KSL2 MUTUAL AUTHENTICATION",
    handshakeTitle: "End-to-End Encrypted",
    handshakeSub: "ECDH P-256 + AES-256-GCM",
    verified: "Identity Verified",
    toastTitle: "Kazikate's PC",
    toastSub: "Transfer request accepted",
    transferTag: "PARALLEL V3E ENGINE",
    transferDone: "Transfer Complete",
    transferTime: "14.2s • 0% Cloud • 100% Local",
    stream: "Stream",
    tvLabel: "Android TV",
    tvSub: "Native D-pad TV interface",
    watchLabel: "Wear OS",
    watchSub: "Send right from your wrist",
    qrLabel: "iPhone & Browser",
    qrSub: "Instant QR web server",
    punch: ["No cables.", "No internet.", "No limits."],
    outroBadge: "FREE & OPEN SOURCE",
    outroTag: "Every device. One local network.",
  },
};

/* ---------- Arka Plan: Akan Çapraz Neon Aurora ---------- */
const AuroraCanvas: React.FC<{
  hueShift?: number;
  intensity?: number;
  emeraldBlend?: number;
}> = ({ hueShift = 0, intensity = 1, emeraldBlend = 0 }) => {
  const frame = useCurrentFrame();
  const drift1 = Math.sin(frame * 0.015) * 90;
  const drift2 = Math.cos(frame * 0.012) * 110;

  const c1 = interpolateColors(emeraldBlend, [0, 1], ["#7C5CFF", "#10B981"]);
  const c2 = interpolateColors(emeraldBlend, [0, 1], ["#3B82F6", "#06B6D4"]);
  const c3 = interpolateColors(emeraldBlend, [0, 1], ["#D946EF", "#34D399"]);

  return (
    <AbsoluteFill
      style={{
        backgroundColor: "#030306",
        overflow: "hidden",
      }}
    >
      <div
        style={{
          position: "absolute",
          inset: -300,
          filter: `blur(110px) hue-rotate(${hueShift}deg)`,
          opacity: 0.72 * intensity,
          transform: "rotate(-28deg)",
        }}
      >
        <div
          style={{
            position: "absolute",
            top: 120 + drift1,
            left: 220,
            width: 340,
            height: 2200,
            borderRadius: 999,
            background: `linear-gradient(180deg, transparent 0%, ${c3} 35%, ${c1} 65%, transparent 100%)`,
          }}
        />
        <div
          style={{
            position: "absolute",
            top: -100 + drift2,
            left: 560,
            width: 280,
            height: 2200,
            borderRadius: 999,
            background: `linear-gradient(180deg, transparent 0%, ${c2} 40%, ${c1} 72%, transparent 100%)`,
          }}
        />
      </div>
      {/* Hafif vignette */}
      <AbsoluteFill
        style={{
          background:
            "radial-gradient(circle at 50% 45%, transparent 25%, rgba(0,0,0,0.72) 100%)",
        }}
      />
    </AbsoluteFill>
  );
};

/* ---------- Sahne Geçiş Sarmalayıcı (Zoom + Blur Cross-Morph) ---------- */
const SceneShell: React.FC<{
  duration: number;
  fadeIn?: boolean;
  fadeOut?: boolean;
  children: React.ReactNode;
}> = ({ duration, fadeIn = true, fadeOut = true, children }) => {
  const frame = useCurrentFrame();

  const inProgress = fadeIn
    ? interpolate(frame, [0, 18], [0, 1], {
        ...CLAMP,
        easing: Easing.out(Easing.cubic),
      })
    : 1;
  const outProgress = fadeOut
    ? interpolate(frame, [duration - 18, duration], [1, 0], {
        ...CLAMP,
        easing: Easing.in(Easing.cubic),
      })
    : 1;

  const opacity = Math.min(inProgress, outProgress);
  const scale =
    (fadeIn ? interpolate(inProgress, [0, 1], [0.92, 1]) : 1) *
    (fadeOut ? interpolate(outProgress, [0, 1], [1.08, 1]) : 1);
  const blur =
    (fadeIn ? interpolate(inProgress, [0, 1], [14, 0]) : 0) +
    (fadeOut ? interpolate(outProgress, [0, 1], [14, 0]) : 0);

  return (
    <AbsoluteFill
      style={{
        opacity,
        transform: `scale(${scale})`,
        filter: blur > 0.2 ? `blur(${blur.toFixed(1)}px)` : undefined,
        fontFamily: SANS,
        color: "#FFFFFF",
      }}
    >
      {children}
    </AbsoluteFill>
  );
};

/* ---------- Animasyonlu İmleç + Tıklama Dalgası ---------- */
const CursorPointer: React.FC<{
  x: number;
  y: number;
  clickFrame?: number;
  opacity?: number;
}> = ({ x, y, clickFrame = -999, opacity = 1 }) => {
  const frame = useCurrentFrame();
  const dt = frame - clickFrame;

  const pressScale =
    dt >= 0 && dt < 14
      ? interpolate(dt, [0, 5, 14], [1, 0.82, 1], CLAMP)
      : 1;
  const rippleScale =
    dt >= 0 && dt < 28
      ? interpolate(dt, [0, 28], [0.3, 2.4], {
          ...CLAMP,
          easing: Easing.out(Easing.cubic),
        })
      : 0;
  const rippleOp =
    dt >= 0 && dt < 28 ? interpolate(dt, [0, 28], [0.75, 0], CLAMP) : 0;

  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: y,
        opacity,
        pointerEvents: "none",
        zIndex: 50,
      }}
    >
      {rippleOp > 0 && (
        <div
          style={{
            position: "absolute",
            left: -34,
            top: -34,
            width: 68,
            height: 68,
            borderRadius: 999,
            border: "4px solid rgba(180, 160, 255, 0.9)",
            background: "rgba(124, 92, 255, 0.25)",
            transform: `scale(${rippleScale})`,
            opacity: rippleOp,
          }}
        />
      )}
      <svg
        width="54"
        height="54"
        viewBox="0 0 32 32"
        style={{
          transform: `scale(${pressScale})`,
          filter: "drop-shadow(0 8px 16px rgba(0,0,0,0.65))",
        }}
      >
        <path
          d="M6 3L25 15.5L16.5 17.5L21 26.5L17 28.5L12.5 19.5L6.5 24.5V3Z"
          fill="#FFFFFF"
          stroke="#09090E"
          strokeWidth="2.2"
          strokeLinejoin="round"
        />
      </svg>
    </div>
  );
};

/* ---------- Cam UI Kartı ---------- */
const GlassCard: React.FC<{
  children: React.ReactNode;
  style?: React.CSSProperties;
  glowColor?: string;
}> = ({ children, style, glowColor = "rgba(124, 92, 255, 0.35)" }) => (
  <div
    style={{
      background:
        "linear-gradient(155deg, rgba(24, 24, 36, 0.92) 0%, rgba(11, 11, 18, 0.96) 100%)",
      borderRadius: 40,
      border: "2px solid rgba(255, 255, 255, 0.14)",
      boxShadow: `0 30px 90px rgba(0, 0, 0, 0.75), 0 0 70px ${glowColor}, inset 0 1px 0 rgba(255,255,255,0.22)`,
      ...style,
    }}
  >
    {children}
  </div>
);

/* ---------- SAHNE 1: Aurora Açılış + Platform Çipleri + İmleç Tıklaması ---------- */
const Scene1Intro: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const logoPop = spring({ frame: frame - 6, fps, config: { damping: 13, stiffness: 130 } });
  const logoShiftUp = spring({ frame: frame - 52, fps, config: { damping: 15, stiffness: 110 } });
  const pillsIn = spring({ frame: frame - 58, fps, config: { damping: 14, stiffness: 120 } });

  // İmleç "PC" butonuna (index 1) kayıp frame 114'te tıklıyor
  const cursorT = interpolate(frame, [74, 108], [0, 1], {
    ...CLAMP,
    easing: Easing.inOut(Easing.cubic),
  });
  const cursorX = interpolate(cursorT, [0, 1], [860, 420]);
  const cursorY = interpolate(cursorT, [0, 1], [1340, 1042]);
  const cursorOp = interpolate(frame, [70, 82], [0, 1], CLAMP);

  const clicked = frame >= 114;
  const clickBump = clicked
    ? spring({ frame: frame - 114, fps, config: { damping: 10, stiffness: 200 } })
    : 0;

  // Tıklamadan sonra hafif kamerayla içine dalış
  const camZoom = interpolate(frame, [118, 165], [1, 1.18], {
    ...CLAMP,
    easing: Easing.in(Easing.cubic),
  });

  const title = "K-Share";

  return (
    <SceneShell duration={165} fadeIn={false}>
      <AuroraCanvas intensity={1.15} />
      <AbsoluteFill
        style={{
          justifyContent: "center",
          alignItems: "center",
          transform: `scale(${camZoom})`,
        }}
      >
        {/* Logo + Kinetik Yazı */}
        <div
          style={{
            display: "flex",
            alignItems: "center",
            gap: 32,
            transform: `translateY(${interpolate(logoShiftUp, [0, 1], [0, -140])}px)`,
          }}
        >
          <div
            style={{
              transform: `scale(${logoPop})`,
              borderRadius: 42,
              padding: 10,
              background: "rgba(124, 92, 255, 0.16)",
              boxShadow: "0 0 90px rgba(124, 92, 255, 0.65)",
            }}
          >
            <Img
              src={staticFile("docs/icon.png")}
              style={{ width: 132, height: 132, borderRadius: 34 }}
            />
          </div>

          <div style={{ display: "flex", fontSize: 106, fontWeight: 800, letterSpacing: -3 }}>
            {title.split("").map((ch, idx) => {
              const p = spring({
                frame: frame - (16 + idx * 3),
                fps,
                config: { damping: 14, stiffness: 150 },
              });
              const b = interpolate(p, [0, 1], [16, 0]);
              return (
                <span
                  key={idx}
                  style={{
                    display: "inline-block",
                    opacity: p,
                    transform: `translateY(${interpolate(p, [0, 1], [36, 0])}px)`,
                    filter: b > 0.4 ? `blur(${b.toFixed(1)}px)` : undefined,
                  }}
                >
                  {ch}
                </span>
              );
            })}
          </div>
        </div>

        {/* Cam Platform Çipleri */}
        <div
          style={{
            position: "absolute",
            top: 990,
            display: "flex",
            flexWrap: "wrap",
            justifyContent: "center",
            gap: 18,
            maxWidth: 940,
            opacity: pillsIn,
            transform: `translateY(${interpolate(pillsIn, [0, 1], [60, 0])}px)`,
          }}
        >
          {t.pills.map((label, i) => {
            const isTarget = i === 1;
            const hoverGlow = isTarget && frame >= 104;
            const activeScale =
              isTarget && clicked
                ? interpolate(clickBump, [0, 0.4, 1], [0.92, 1.07, 1.03])
                : hoverGlow
                ? 1.04
                : 1;

            return (
              <div
                key={label}
                style={{
                  padding: "22px 38px",
                  borderRadius: 999,
                  fontSize: 34,
                  fontWeight: 600,
                  transform: `scale(${activeScale})`,
                  background:
                    isTarget && clicked
                      ? "linear-gradient(135deg, #7C5CFF 0%, #3B82F6 100%)"
                      : hoverGlow
                      ? "rgba(124, 92, 255, 0.35)"
                      : "rgba(255, 255, 255, 0.08)",
                  border:
                    isTarget && (hoverGlow || clicked)
                      ? "2px solid rgba(210, 195, 255, 0.9)"
                      : "1.5px solid rgba(255, 255, 255, 0.16)",
                  boxShadow:
                    isTarget && clicked
                      ? "0 0 55px rgba(124, 92, 255, 0.95)"
                      : "0 12px 30px rgba(0,0,0,0.45)",
                }}
              >
                {label}
              </div>
            );
          })}
        </div>

        <CursorPointer x={cursorX} y={cursorY} clickFrame={114} opacity={cursorOp} />
      </AbsoluteFill>
    </SceneShell>
  );
};

/* ---------- SAHNE 2: Canlı Dosya Seçimi + LAN Radar + Gönder Tıklaması ---------- */
const Scene2SendUI: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const cardIn = spring({ frame: frame - 6, fps, config: { damping: 14, stiffness: 120 } });
  const camDrift = interpolate(frame, [0, 195], [0.97, 1.03], CLAMP);
  const tiltY = interpolate(frame, [0, 90, 195], [8, 0, -4], CLAMP);

  const files = [
    { name: "4K_Cinema_Edit.mp4", size: "1.82 GB", color: "#7C5CFF", tag: "MP4" },
    { name: "K-Share-v4.0.0.apk", size: "14.6 MB", color: "#3DDC84", tag: "APK" },
    { name: "RAW_Photos.zip", size: "412 MB", color: "#38BDF8", tag: "ZIP" },
  ];

  const devices = [
    { name: "Kazikate's PC", sub: t.pcStatus, badge: "WIN", color: "#0078D6" },
    { name: "Living Room TV", sub: t.tvStatus, badge: "TV", color: "#00ACC1" },
    { name: "Galaxy Watch 7", sub: t.watchStatus, badge: "WEAR", color: "#4285F4" },
  ];

  // İmleç: önce PC kartına tıklar (frame 96), sonra "Send Now" butonuna (frame 146)
  const move1 = interpolate(frame, [58, 90], [0, 1], {
    ...CLAMP,
    easing: Easing.inOut(Easing.cubic),
  });
  const move2 = interpolate(frame, [110, 140], [0, 1], {
    ...CLAMP,
    easing: Easing.inOut(Easing.cubic),
  });

  const cursorX =
    frame < 110
      ? interpolate(move1, [0, 1], [900, 480])
      : interpolate(move2, [0, 1], [480, 540]);
  const cursorY =
    frame < 110
      ? interpolate(move1, [0, 1], [1560, 1060])
      : interpolate(move2, [0, 1], [1060, 1465]);
  const cursorOp = interpolate(frame, [52, 64], [0, 1], CLAMP);

  const pcSelected = frame >= 96;
  const sendClicked = frame >= 146;
  const radarScale = ((frame * 2.2) % 100) / 100;

  return (
    <SceneShell duration={195}>
      <AuroraCanvas hueShift={12} intensity={0.85} />
      <AbsoluteFill
        style={{
          justifyContent: "center",
          alignItems: "center",
          padding: 54,
          perspective: 1400,
        }}
      >
        <GlassCard
          style={{
            width: "100%",
            padding: 46,
            transform: `scale(${cardIn * camDrift}) rotateY(${tiltY}deg)`,
          }}
        >
          {/* Üst Başlık */}
          <div
            style={{
              display: "flex",
              justifyContent: "space-between",
              alignItems: "center",
              marginBottom: 32,
            }}
          >
            <div style={{ display: "flex", alignItems: "center", gap: 18 }}>
              <Img
                src={staticFile("docs/icon.png")}
                style={{ width: 58, height: 58, borderRadius: 16 }}
              />
              <div>
                <div style={{ fontSize: 34, fontWeight: 800 }}>K-Share</div>
                <div style={{ fontSize: 22, color: "#9C9CB8" }}>{t.selectFiles}</div>
              </div>
            </div>
            <div
              style={{
                padding: "10px 22px",
                borderRadius: 999,
                background: "rgba(61, 220, 132, 0.14)",
                border: "1.5px solid rgba(61, 220, 132, 0.55)",
                color: "#6EE7B7",
                fontSize: 22,
                fontWeight: 700,
                fontFamily: MONO,
              }}
            >
              LAN • KSL2
            </div>
          </div>

          {/* Dosya Kartları */}
          <div style={{ display: "flex", flexDirection: "column", gap: 16, marginBottom: 40 }}>
            {files.map((f, i) => {
              const p = spring({
                frame: frame - (16 + i * 7),
                fps,
                config: { damping: 14, stiffness: 150 },
              });
              return (
                <div
                  key={f.name}
                  style={{
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "space-between",
                    padding: "22px 26px",
                    borderRadius: 24,
                    background: "rgba(255, 255, 255, 0.05)",
                    border: "1.5px solid rgba(255, 255, 255, 0.09)",
                    opacity: p,
                    transform: `translateX(${interpolate(p, [0, 1], [-45, 0])}px)`,
                  }}
                >
                  <div style={{ display: "flex", alignItems: "center", gap: 20 }}>
                    <div
                      style={{
                        width: 68,
                        height: 68,
                        borderRadius: 18,
                        background: `${f.color}25`,
                        border: `1.5px solid ${f.color}88`,
                        display: "flex",
                        justifyContent: "center",
                        alignItems: "center",
                        fontSize: 20,
                        fontWeight: 800,
                        color: f.color,
                        fontFamily: MONO,
                      }}
                    >
                      {f.tag}
                    </div>
                    <div>
                      <div style={{ fontSize: 27, fontWeight: 700 }}>{f.name}</div>
                      <div style={{ fontSize: 22, color: "#9C9CB8", fontFamily: MONO }}>
                        {f.size}
                      </div>
                    </div>
                  </div>
                  <div
                    style={{
                      width: 34,
                      height: 34,
                      borderRadius: 999,
                      background: "#7C5CFF",
                      display: "flex",
                      justifyContent: "center",
                      alignItems: "center",
                      fontSize: 20,
                      fontWeight: 800,
                    }}
                  >
                    ✓
                  </div>
                </div>
              );
            })}
          </div>

          {/* Cihaz Bulucu Başlık + Radar Noktası */}
          <div
            style={{
              display: "flex",
              alignItems: "center",
              gap: 14,
              marginBottom: 20,
              fontSize: 22,
              fontWeight: 700,
              letterSpacing: 1.8,
              color: "#A5A5C2",
            }}
          >
            <div style={{ position: "relative", width: 22, height: 22 }}>
              <div
                style={{
                  position: "absolute",
                  inset: 0,
                  borderRadius: 999,
                  border: "2px solid #7C5CFF",
                  transform: `scale(${1 + radarScale * 1.4})`,
                  opacity: 1 - radarScale,
                }}
              />
              <div
                style={{
                  position: "absolute",
                  inset: 5,
                  borderRadius: 999,
                  background: "#7C5CFF",
                }}
              />
            </div>
            {t.nearby}
          </div>

          {/* Cihaz Listesi */}
          <div style={{ display: "flex", flexDirection: "column", gap: 16, marginBottom: 38 }}>
            {devices.map((d, i) => {
              const p = spring({
                frame: frame - (36 + i * 8),
                fps,
                config: { damping: 14, stiffness: 140 },
              });
              const active = i === 0 && pcSelected;
              return (
                <div
                  key={d.name}
                  style={{
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "space-between",
                    padding: "22px 26px",
                    borderRadius: 26,
                    opacity: p,
                    transform: `scale(${active ? 1.02 : 1})`,
                    background: active
                      ? "rgba(124, 92, 255, 0.22)"
                      : "rgba(255, 255, 255, 0.04)",
                    border: active
                      ? "2.5px solid #8B6EFF"
                      : "1.5px solid rgba(255, 255, 255, 0.09)",
                    boxShadow: active ? "0 0 40px rgba(124, 92, 255, 0.35)" : undefined,
                  }}
                >
                  <div style={{ display: "flex", alignItems: "center", gap: 20 }}>
                    <div
                      style={{
                        width: 64,
                        height: 64,
                        borderRadius: 20,
                        background: `${d.color}28`,
                        border: `1.5px solid ${d.color}`,
                        display: "flex",
                        justifyContent: "center",
                        alignItems: "center",
                        fontSize: 18,
                        fontWeight: 800,
                        fontFamily: MONO,
                      }}
                    >
                      {d.badge}
                    </div>
                    <div>
                      <div style={{ fontSize: 28, fontWeight: 700 }}>{d.name}</div>
                      <div style={{ fontSize: 21, color: "#9C9CB8" }}>{d.sub}</div>
                    </div>
                  </div>
                  <div
                    style={{
                      width: 28,
                      height: 28,
                      borderRadius: 999,
                      border: active ? "8px solid #8B6EFF" : "2px solid rgba(255,255,255,0.28)",
                    }}
                  />
                </div>
              );
            })}
          </div>

          {/* Gönder Butonu */}
          <div
            style={{
              width: "100%",
              padding: "30px 0",
              borderRadius: 999,
              textAlign: "center",
              fontSize: 34,
              fontWeight: 800,
              letterSpacing: 0.4,
              background: pcSelected
                ? "linear-gradient(135deg, #7C5CFF 0%, #3B82F6 100%)"
                : "rgba(255,255,255,0.1)",
              color: pcSelected ? "#FFFFFF" : "rgba(255,255,255,0.4)",
              transform: `scale(${sendClicked ? 0.96 : 1})`,
              boxShadow: pcSelected ? "0 18px 50px rgba(124, 92, 255, 0.55)" : undefined,
            }}
          >
            {t.sendNow} →
          </div>
        </GlassCard>

        <CursorPointer
          x={cursorX}
          y={cursorY}
          clickFrame={frame < 115 ? 96 : 146}
          opacity={cursorOp}
        />
      </AbsoluteFill>
    </SceneShell>
  );
};

/* ---------- SAHNE 3: 3D KSL2 Şifreleme & 6 Haneli Doğrulama + Bildirim ---------- */
const Scene3Crypto: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const cardSpring = spring({ frame: frame - 8, fps, config: { damping: 14, stiffness: 120 } });
  const rotY = interpolate(frame, [0, 75, 180], [-14, 0, 8], CLAMP);
  const rotX = interpolate(frame, [0, 75, 180], [8, 0, -4], CLAMP);

  const verifiedAt = 96;
  const verifiedBlend = interpolate(frame, [verifiedAt, verifiedAt + 20], [0, 1], CLAMP);
  const toastPop = spring({ frame: frame - 112, fps, config: { damping: 14, stiffness: 160 } });

  const targetDigits = [4, 8, 2, 9, 1, 7];

  return (
    <SceneShell duration={180}>
      <AuroraCanvas emeraldBlend={verifiedBlend * 0.85} intensity={1} />
      <AbsoluteFill
        style={{
          justifyContent: "center",
          alignItems: "center",
          padding: 60,
          perspective: 1400,
        }}
      >
        {/* Üstten Kayan Bildirim Kartı */}
        <div
          style={{
            position: "absolute",
            top: 150,
            width: 840,
            padding: "26px 34px",
            borderRadius: 30,
            background: "rgba(16, 28, 24, 0.94)",
            border: "2px solid rgba(52, 211, 153, 0.65)",
            boxShadow: "0 24px 60px rgba(0,0,0,0.7), 0 0 50px rgba(16, 185, 129, 0.35)",
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            opacity: toastPop,
            transform: `translateY(${interpolate(toastPop, [0, 1], [-120, 0])}px)`,
          }}
        >
          <div style={{ display: "flex", alignItems: "center", gap: 22 }}>
            <div
              style={{
                width: 60,
                height: 60,
                borderRadius: 999,
                background: "#10B981",
                display: "flex",
                justifyContent: "center",
                alignItems: "center",
                fontSize: 32,
                fontWeight: 900,
                color: "#03150E",
              }}
            >
              ✓
            </div>
            <div>
              <div style={{ fontSize: 30, fontWeight: 800 }}>{t.toastTitle}</div>
              <div style={{ fontSize: 24, color: "#A7F3D0" }}>{t.toastSub}</div>
            </div>
          </div>
          <div style={{ fontSize: 22, color: "#6EE7B7", fontFamily: MONO }}>NOW</div>
        </div>

        {/* Ana 3D Güvenlik Kartı */}
        <GlassCard
          glowColor={
            verifiedBlend > 0.5
              ? "rgba(16, 185, 129, 0.45)"
              : "rgba(124, 92, 255, 0.45)"
          }
          style={{
            width: "100%",
            padding: "70px 54px",
            display: "flex",
            flexDirection: "column",
            alignItems: "center",
            textAlign: "center",
            gap: 34,
            transform: `scale(${cardSpring}) rotateY(${rotY}deg) rotateX(${rotX}deg)`,
          }}
        >
          {/* Kilit SVG */}
          <div
            style={{
              width: 150,
              height: 150,
              borderRadius: 44,
              background: interpolateColors(
                verifiedBlend,
                [0, 1],
                ["rgba(124, 92, 255, 0.2)", "rgba(16, 185, 129, 0.22)"]
              ),
              border: `2.5px solid ${interpolateColors(
                verifiedBlend,
                [0, 1],
                ["#7C5CFF", "#34D399"]
              )}`,
              display: "flex",
              justifyContent: "center",
              alignItems: "center",
              boxShadow: `0 0 60px ${interpolateColors(
                verifiedBlend,
                [0, 1],
                ["rgba(124, 92, 255, 0.5)", "rgba(16, 185, 129, 0.55)"]
              )}`,
            }}
          >
            <svg width="74" height="74" viewBox="0 0 24 24" fill="none">
              <rect
                x="4"
                y="11"
                width="16"
                height="10"
                rx="3"
                stroke={interpolateColors(verifiedBlend, [0, 1], ["#C4B5FD", "#6EE7B7"])}
                strokeWidth="2.2"
              />
              <path
                d="M8 11V7a4 4 0 0 1 8 0v4"
                stroke={interpolateColors(verifiedBlend, [0, 1], ["#C4B5FD", "#6EE7B7"])}
                strokeWidth="2.2"
                strokeLinecap="round"
              />
              <circle
                cx="12"
                cy="16"
                r="1.6"
                fill={interpolateColors(verifiedBlend, [0, 1], ["#C4B5FD", "#6EE7B7"])}
              />
            </svg>
          </div>

          <div
            style={{
              fontSize: 24,
              fontWeight: 700,
              letterSpacing: 3,
              color: interpolateColors(verifiedBlend, [0, 1], ["#B8A6FF", "#6EE7B7"]),
              fontFamily: MONO,
            }}
          >
            {t.handshakeTag}
          </div>

          <div style={{ fontSize: 66, fontWeight: 800, lineHeight: 1.08 }}>
            {t.handshakeTitle}
          </div>

          {/* 6 Haneli Dönen Kod Kutuları */}
          <div style={{ display: "flex", gap: 16, marginTop: 12 }}>
            {targetDigits.map((digit, i) => {
              const lockFrame = 34 + i * 8;
              const settled = frame >= lockFrame;
              const shown = settled ? digit : (Math.floor(frame / 2) + i * 3) % 10;
              return (
                <div
                  key={i}
                  style={{
                    width: 112,
                    height: 136,
                    borderRadius: 24,
                    background: settled
                      ? "rgba(255, 255, 255, 0.09)"
                      : "rgba(255, 255, 255, 0.04)",
                    border: `2px solid ${
                      settled
                        ? interpolateColors(verifiedBlend, [0, 1], ["#8B6EFF", "#34D399"])
                        : "rgba(255,255,255,0.14)"
                    }`,
                    display: "flex",
                    justifyContent: "center",
                    alignItems: "center",
                    fontSize: 66,
                    fontWeight: 800,
                    fontFamily: MONO,
                    marginRight: i === 2 ? 18 : 0,
                  }}
                >
                  {shown}
                </div>
              );
            })}
          </div>

          <div
            style={{
              marginTop: 8,
              padding: "16px 34px",
              borderRadius: 999,
              fontSize: 28,
              fontWeight: 700,
              fontFamily: MONO,
              background: interpolateColors(
                verifiedBlend,
                [0, 1],
                ["rgba(255,255,255,0.07)", "rgba(16, 185, 129, 0.22)"]
              ),
              color: interpolateColors(verifiedBlend, [0, 1], ["#C8C8DE", "#6EE7B7"]),
            }}
          >
            {verifiedBlend > 0.5 ? `✓ ${t.verified}` : t.handshakeSub}
          </div>
        </GlassCard>
      </AbsoluteFill>
    </SceneShell>
  );
};

/* ---------- SAHNE 4: Paralel V3E Aktarım + Hız Sayacı + Canlı Renk Morph ---------- */
const Scene4Transfer: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const cardIn = spring({ frame: frame - 5, fps, config: { damping: 14, stiffness: 120 } });

  // 0 → 100% ilerleme (frame 16 → 160)
  const progress = interpolate(frame, [16, 160], [0, 1], {
    ...CLAMP,
    easing: Easing.inOut(Easing.quad),
  });
  const percent = Math.round(progress * 100);
  const doneBlend = interpolate(frame, [160, 182], [0, 1], CLAMP);

  // Gerçekçi canlı dalgalanan hız (MB/s)
  const speed =
    progress >= 1
      ? 142.8
      : progress <= 0.02
      ? 0
      : 108 + Math.sin(frame * 0.14) * 14 + progress * 26;

  const sentGB = (progress * 2.24).toFixed(2);
  const accent = interpolateColors(doneBlend, [0, 1], ["#7C5CFF", "#10B981"]);
  const accent2 = interpolateColors(doneBlend, [0, 1], ["#38BDF8", "#34D399"]);

  const radius = 190;
  const circumference = 2 * Math.PI * radius;
  const dashOffset = circumference * (1 - progress);

  const camScale = interpolate(frame, [0, 240], [0.97, 1.04], CLAMP);

  return (
    <SceneShell duration={240}>
      <AuroraCanvas emeraldBlend={doneBlend} intensity={1.1} />
      <AbsoluteFill
        style={{
          justifyContent: "center",
          alignItems: "center",
          padding: 56,
        }}
      >
        <GlassCard
          glowColor={
            doneBlend > 0.5
              ? "rgba(16, 185, 129, 0.5)"
              : "rgba(124, 92, 255, 0.45)"
          }
          style={{
            width: "100%",
            padding: "62px 48px",
            display: "flex",
            flexDirection: "column",
            alignItems: "center",
            gap: 38,
            transform: `scale(${cardIn * camScale})`,
          }}
        >
          <div
            style={{
              fontSize: 24,
              fontWeight: 700,
              letterSpacing: 3,
              color: accent2,
              fontFamily: MONO,
            }}
          >
            {t.transferTag}
          </div>

          {/* Dairesel İlerleme Halkası + Canlı Yüzde */}
          <div
            style={{
              position: "relative",
              width: 440,
              height: 440,
              display: "flex",
              justifyContent: "center",
              alignItems: "center",
            }}
          >
            <svg width="440" height="440" viewBox="0 0 440 440">
              <defs>
                <linearGradient id="ringGrad" x1="0%" y1="0%" x2="100%" y2="100%">
                  <stop offset="0%" stopColor={accent} />
                  <stop offset="100%" stopColor={accent2} />
                </linearGradient>
              </defs>
              <circle
                cx="220"
                cy="220"
                r={radius}
                fill="none"
                stroke="rgba(255,255,255,0.08)"
                strokeWidth="26"
              />
              <circle
                cx="220"
                cy="220"
                r={radius}
                fill="none"
                stroke="url(#ringGrad)"
                strokeWidth="26"
                strokeLinecap="round"
                strokeDasharray={circumference}
                strokeDashoffset={dashOffset}
                transform="rotate(-90 220 220)"
                style={{ filter: `drop-shadow(0 0 24px ${accent})` }}
              />
            </svg>

            <div
              style={{
                position: "absolute",
                display: "flex",
                flexDirection: "column",
                alignItems: "center",
                gap: 6,
              }}
            >
              <div
                style={{
                  fontSize: 108,
                  fontWeight: 800,
                  fontFamily: MONO,
                  letterSpacing: -4,
                }}
              >
                {percent}%
              </div>
              <div
                style={{
                  fontSize: 32,
                  fontWeight: 700,
                  color: accent2,
                  fontFamily: MONO,
                }}
              >
                {speed.toFixed(1)} MB/s
              </div>
              <div style={{ fontSize: 24, color: "#9C9CB8", fontFamily: MONO }}>
                {sentGB} / 2.24 GB
              </div>
            </div>
          </div>

          {/* 3 Paralel TCP Şeridi (Akan Işık Paketleri) */}
          <div style={{ width: "100%", display: "flex", flexDirection: "column", gap: 18 }}>
            {[0, 1, 2].map((lane) => {
              const packetPos = ((frame * (14 + lane * 3) + lane * 260) % 920) - 180;
              return (
                <div
                  key={lane}
                  style={{
                    display: "flex",
                    alignItems: "center",
                    gap: 18,
                  }}
                >
                  <div
                    style={{
                      width: 145,
                      fontSize: 22,
                      fontWeight: 700,
                      color: "#A5A5C2",
                      fontFamily: MONO,
                    }}
                  >
                    TCP #{lane + 1}
                  </div>
                  <div
                    style={{
                      flex: 1,
                      height: 18,
                      borderRadius: 999,
                      background: "rgba(255,255,255,0.07)",
                      overflow: "hidden",
                      position: "relative",
                    }}
                  >
                    <div
                      style={{
                        position: "absolute",
                        left: 0,
                        top: 0,
                        bottom: 0,
                        width: `${progress * 100}%`,
                        borderRadius: 999,
                        background: `linear-gradient(90deg, ${accent}, ${accent2})`,
                      }}
                    />
                    {progress < 1 && (
                      <div
                        style={{
                          position: "absolute",
                          top: 0,
                          bottom: 0,
                          left: packetPos,
                          width: 160,
                          borderRadius: 999,
                          background:
                            "linear-gradient(90deg, transparent, rgba(255,255,255,0.9), transparent)",
                        }}
                      />
                    )}
                  </div>
                </div>
              );
            })}
          </div>

          {/* Alt Durum Rozeti */}
          <div
            style={{
              marginTop: 6,
              padding: "22px 42px",
              borderRadius: 999,
              background:
                doneBlend > 0.5
                  ? "rgba(16, 185, 129, 0.2)"
                  : "rgba(124, 92, 255, 0.16)",
              border: `2px solid ${accent}`,
              fontSize: 30,
              fontWeight: 800,
              color: "#FFFFFF",
              textAlign: "center",
            }}
          >
            {doneBlend > 0.5 ? `✓ ${t.transferDone}` : t.transferTime}
          </div>
        </GlassCard>
      </AbsoluteFill>
    </SceneShell>
  );
};

/* ---------- SAHNE 5: Çoklu Cihaz Bento (TV + Wear OS + Lazerli QR) + Kinetik Slogan ---------- */
const QR_PATTERN = [
  1, 1, 1, 0, 1, 1, 1,
  1, 0, 1, 1, 1, 0, 1,
  1, 1, 1, 0, 1, 1, 1,
  0, 1, 0, 1, 0, 1, 0,
  1, 1, 0, 1, 1, 0, 1,
  1, 0, 1, 0, 1, 1, 0,
  1, 1, 1, 0, 1, 0, 1,
];

const Scene5Ecosystem: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const c1 = spring({ frame: frame - 8, fps, config: { damping: 14, stiffness: 130 } });
  const c2 = spring({ frame: frame - 22, fps, config: { damping: 14, stiffness: 130 } });
  const c3 = spring({ frame: frame - 36, fps, config: { damping: 14, stiffness: 130 } });

  const laserY = interpolate(Math.sin(frame * 0.09), [-1, 1], [6, 174]);

  return (
    <SceneShell duration={195}>
      <AuroraCanvas hueShift={-24} intensity={1} />
      <AbsoluteFill
        style={{
          justifyContent: "center",
          alignItems: "center",
          padding: "90px 54px",
          gap: 36,
        }}
      >
        {/* Kinetik 3 Vurucu Cümle */}
        <div
          style={{
            display: "flex",
            flexDirection: "column",
            alignItems: "center",
            gap: 8,
            marginBottom: 16,
          }}
        >
          {t.punch.map((line, i) => {
            const p = spring({
              frame: frame - (6 + i * 16),
              fps,
              config: { damping: 13, stiffness: 150 },
            });
            return (
              <div
                key={line}
                style={{
                  fontSize: 78,
                  fontWeight: 900,
                  letterSpacing: -2,
                  lineHeight: 1.05,
                  color: i === 2 ? "#A78BFA" : "#FFFFFF",
                  opacity: p,
                  transform: `translateY(${interpolate(p, [0, 1], [40, 0])}px)`,
                }}
              >
                {line}
              </div>
            );
          })}
        </div>

        {/* Android TV Geniş Kartı */}
        <GlassCard
          glowColor="rgba(0, 172, 193, 0.35)"
          style={{
            width: "100%",
            padding: "36px 40px",
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            opacity: c1,
            transform: `translateY(${interpolate(c1, [0, 1], [80, 0])}px)`,
          }}
        >
          <div>
            <div
              style={{
                fontSize: 22,
                fontWeight: 700,
                color: "#22D3EE",
                fontFamily: MONO,
                marginBottom: 8,
              }}
            >
              GOOGLE TV • D-PAD
            </div>
            <div style={{ fontSize: 44, fontWeight: 800 }}>{t.tvLabel}</div>
            <div style={{ fontSize: 26, color: "#A5A5C2", marginTop: 6 }}>{t.tvSub}</div>
          </div>
          <div
            style={{
              width: 140,
              height: 98,
              borderRadius: 22,
              background: "linear-gradient(135deg, #0E7490 0%, #1E1B4B 100%)",
              border: "3px solid #22D3EE",
              display: "flex",
              justifyContent: "center",
              alignItems: "center",
              fontSize: 28,
              fontWeight: 800,
              fontFamily: MONO,
            }}
          >
            4K TV
          </div>
        </GlassCard>

        {/* Alt Bento İkilisi: Wear OS + Web QR */}
        <div style={{ display: "flex", gap: 28, width: "100%" }}>
          {/* Yuvarlak Wear OS Kartı */}
          <GlassCard
            glowColor="rgba(66, 133, 244, 0.35)"
            style={{
              flex: 1,
              padding: "38px 28px",
              display: "flex",
              flexDirection: "column",
              alignItems: "center",
              textAlign: "center",
              gap: 20,
              opacity: c2,
              transform: `translateY(${interpolate(c2, [0, 1], [90, 0])}px)`,
            }}
          >
            <div
              style={{
                width: 186,
                height: 186,
                borderRadius: 999,
                background: "radial-gradient(circle, #172554 0%, #050814 100%)",
                border: "5px solid #60A5FA",
                boxShadow: "0 0 40px rgba(96, 165, 250, 0.45)",
                display: "flex",
                flexDirection: "column",
                justifyContent: "center",
                alignItems: "center",
                gap: 6,
              }}
            >
              <div style={{ fontSize: 38, fontWeight: 900, fontFamily: MONO }}>100%</div>
              <div style={{ fontSize: 18, color: "#93C5FD", fontWeight: 700 }}>AOD READY</div>
            </div>
            <div style={{ fontSize: 36, fontWeight: 800 }}>{t.watchLabel}</div>
            <div style={{ fontSize: 23, color: "#A5A5C2" }}>{t.watchSub}</div>
          </GlassCard>

          {/* Lazer Taramalı Web QR Kartı */}
          <GlassCard
            glowColor="rgba(167, 139, 250, 0.35)"
            style={{
              flex: 1,
              padding: "38px 28px",
              display: "flex",
              flexDirection: "column",
              alignItems: "center",
              textAlign: "center",
              gap: 20,
              opacity: c3,
              transform: `translateY(${interpolate(c3, [0, 1], [90, 0])}px)`,
            }}
          >
            <div
              style={{
                position: "relative",
                width: 186,
                height: 186,
                borderRadius: 26,
                background: "#FFFFFF",
                padding: 18,
                display: "grid",
                gridTemplateColumns: "repeat(7, 1fr)",
                gap: 5,
                overflow: "hidden",
              }}
            >
              {QR_PATTERN.map((cell, idx) => (
                <div
                  key={idx}
                  style={{
                    borderRadius: 3,
                    background: cell ? "#0B0B14" : "transparent",
                  }}
                />
              ))}
              {/* Lazer Tarama Çizgisi */}
              <div
                style={{
                  position: "absolute",
                  left: 0,
                  right: 0,
                  top: laserY,
                  height: 6,
                  background: "#7C5CFF",
                  boxShadow: "0 0 22px 6px rgba(124, 92, 255, 0.85)",
                }}
              />
            </div>
            <div style={{ fontSize: 36, fontWeight: 800 }}>{t.qrLabel}</div>
            <div style={{ fontSize: 23, color: "#A5A5C2" }}>{t.qrSub}</div>
          </GlassCard>
        </div>
      </AbsoluteFill>
    </SceneShell>
  );
};

/* ---------- SAHNE 6: Final — K-Share + 4 Mağaza (F-Droid Yok) ---------- */
const Scene6Outro: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const logoPop = spring({ frame: frame - 8, fps, config: { damping: 13, stiffness: 130 } });

  const stores = [
    { name: "Microsoft Store", sub: "Windows 10 / 11", color: "#00A4EF", tag: "WIN" },
    { name: "Snap Store", sub: "Linux", color: "#82BEA0", tag: "SNAP" },
    { name: "Orion Store", sub: "Android & TV", color: "#7C5CFF", tag: "APK" },
    { name: "GitHub", sub: "Open Source • GPLv3", color: "#E2E8F0", tag: "REPO" },
  ];

  return (
    <SceneShell duration={180} fadeOut={false}>
      <AuroraCanvas intensity={1.15} />
      <AbsoluteFill
        style={{
          justifyContent: "center",
          alignItems: "center",
          padding: 64,
          textAlign: "center",
          gap: 32,
        }}
      >
        <div
          style={{
            transform: `scale(${logoPop})`,
            padding: 16,
            borderRadius: 56,
            background: "rgba(124, 92, 255, 0.16)",
            boxShadow: "0 0 120px rgba(124, 92, 255, 0.7)",
          }}
        >
          <Img
            src={staticFile("docs/icon.png")}
            style={{ width: 184, height: 184, borderRadius: 44 }}
          />
        </div>

        <div
          style={{
            padding: "12px 28px",
            borderRadius: 999,
            background: "rgba(124, 92, 255, 0.2)",
            border: "1.5px solid rgba(167, 139, 250, 0.7)",
            fontSize: 24,
            fontWeight: 800,
            letterSpacing: 2.4,
            color: "#DDD6FE",
            fontFamily: MONO,
          }}
        >
          {t.outroBadge}
        </div>

        <div style={{ fontSize: 102, fontWeight: 900, letterSpacing: -3, lineHeight: 1 }}>
          K-Share
        </div>

        <div style={{ fontSize: 36, color: "#C4C4DC", fontWeight: 500, marginBottom: 14 }}>
          {t.outroTag}
        </div>

        {/* 2×2 Mağaza Kartları */}
        <div
          style={{
            display: "grid",
            gridTemplateColumns: "1fr 1fr",
            gap: 22,
            width: "100%",
            maxWidth: 920,
          }}
        >
          {stores.map((s, i) => {
            const p = spring({
              frame: frame - (28 + i * 7),
              fps,
              config: { damping: 13, stiffness: 150 },
            });
            return (
              <div
                key={s.name}
                style={{
                  padding: "28px 26px",
                  borderRadius: 28,
                  background: "rgba(14, 14, 22, 0.88)",
                  border: `2px solid ${s.color}99`,
                  boxShadow: `0 18px 45px rgba(0,0,0,0.6), 0 0 30px ${s.color}26`,
                  display: "flex",
                  flexDirection: "column",
                  alignItems: "center",
                  gap: 8,
                  opacity: p,
                  transform: `translateY(${interpolate(p, [0, 1], [40, 0])}px) scale(${p})`,
                }}
              >
                <div
                  style={{
                    fontSize: 18,
                    fontWeight: 800,
                    letterSpacing: 2,
                    color: s.color,
                    fontFamily: MONO,
                  }}
                >
                  {s.tag}
                </div>
                <div style={{ fontSize: 33, fontWeight: 800 }}>{s.name}</div>
                <div style={{ fontSize: 22, color: "#A5A5C2" }}>{s.sub}</div>
              </div>
            );
          })}
        </div>

        <div
          style={{
            marginTop: 18,
            fontSize: 30,
            fontWeight: 700,
            color: "#DDD6FE",
            fontFamily: MONO,
          }}
        >
          github.com/kazikate/K-Share
        </div>
      </AbsoluteFill>
    </SceneShell>
  );
};

/* ---------- ANA KOMPOZİSYON ---------- */
export const KSharePromo: React.FC<{ lang: Lang }> = ({ lang }) => {
  return (
    <AbsoluteFill style={{ backgroundColor: "#030306" }}>
      <Sequence from={0} durationInFrames={165}>
        <Scene1Intro lang={lang} />
      </Sequence>
      <Sequence from={150} durationInFrames={195}>
        <Scene2SendUI lang={lang} />
      </Sequence>
      <Sequence from={330} durationInFrames={180}>
        <Scene3Crypto lang={lang} />
      </Sequence>
      <Sequence from={495} durationInFrames={240}>
        <Scene4Transfer lang={lang} />
      </Sequence>
      <Sequence from={720} durationInFrames={195}>
        <Scene5Ecosystem lang={lang} />
      </Sequence>
      <Sequence from={900} durationInFrames={180}>
        <Scene6Outro lang={lang} />
      </Sequence>
    </AbsoluteFill>
  );
};
