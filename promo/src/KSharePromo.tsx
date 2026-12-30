import React from "react";
import {
  AbsoluteFill,
  Img,
  Sequence,
  interpolate,
  spring,
  staticFile,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";

type Lang = "tr" | "en";

const COPY: Record<
  Lang,
  {
    hookTop: string;
    hookMain: string;
    hookSub: string;
    s2Badge: string;
    s2Title: string;
    s2Sub: string;
    s3Badge: string;
    s3Title: string;
    s3Pills: string[];
    s4Badge: string;
    s4Title: string;
    s4Sub: string;
    s5Badge: string;
    s5Title: string;
    s5Sub: string;
  }
> = {
  tr: {
    hookTop: "HÂLÂ KENDİNE DOSYA MI ATIYORSUN?",
    hookMain: "K-Share ile Tanış",
    hookSub: "Kablo yok. İnternet yok. Bulut yok.",
    s2Badge: "TEK UYGULAMA • TÜM CİHAZLAR",
    s2Title: "Telefon, PC, TV ve Saat",
    s2Sub: "Android • Windows • Linux • Android TV • Wear OS",
    s3Badge: "UÇTAN UCA ŞİFRELİ LAN",
    s3Title: "Işık Hızında Aktarım",
    s3Pills: ["AES-256-GCM", "Paralel TCP", "Duraklat / Devam Et", "100% Çevrimdışı"],
    s4Badge: "TV • SAAT • TARAYICI",
    s4Title: "Her Ekrana Anında",
    s4Sub: "iPhone dahil herhangi bir tarayıcıya QR ile paylaş",
    s5Badge: "ÜCRETSİZ & AÇIK KAYNAK",
    s5Title: "Hemen İndir",
    s5Sub: "github.com/kazikate/K-Share",
  },
  en: {
    hookTop: "STILL SENDING FILES TO YOURSELF?",
    hookMain: "Meet K-Share",
    hookSub: "No cables. No internet. No cloud.",
    s2Badge: "ONE APP • EVERY DEVICE",
    s2Title: "Phone, PC, TV & Watch",
    s2Sub: "Android • Windows • Linux • Android TV • Wear OS",
    s3Badge: "END-TO-END ENCRYPTED LAN",
    s3Title: "Blazing Fast Transfers",
    s3Pills: ["AES-256-GCM", "Parallel TCP", "Pause & Resume", "100% Offline"],
    s4Badge: "TV • WATCH • BROWSER",
    s4Title: "Any Screen, Instantly",
    s4Sub: "Share with iPhone & any browser via local QR",
    s5Badge: "FREE & OPEN SOURCE",
    s5Title: "Download Now",
    s5Sub: "github.com/kazikate/K-Share",
  },
};

const BG: React.CSSProperties = {
  background:
    "radial-gradient(circle at 20% 15%, #2b1d52 0%, #0d0d14 48%, #050508 100%)",
  fontFamily: "Ubuntu, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif",
  color: "#FFFFFF",
};

const Pill: React.FC<{ text: string; accent?: boolean }> = ({ text, accent }) => (
  <div
    style={{
      padding: "14px 28px",
      borderRadius: 999,
      background: accent ? "rgba(124, 92, 255, 0.22)" : "rgba(255, 255, 255, 0.08)",
      border: accent
        ? "2px solid rgba(124, 92, 255, 0.7)"
        : "1.5px solid rgba(255, 255, 255, 0.16)",
      fontSize: 28,
      fontWeight: 600,
      letterSpacing: 1,
      color: accent ? "#D5C8FF" : "#EAEAF2",
    }}
  >
    {text}
  </div>
);

const StoreCard: React.FC<{ name: string; sub: string; color: string }> = ({
  name,
  sub,
  color,
}) => (
  <div
    style={{
      width: 410,
      padding: "26px 30px",
      borderRadius: 28,
      background: "rgba(255, 255, 255, 0.06)",
      border: `2px solid ${color}`,
      display: "flex",
      flexDirection: "column",
      alignItems: "center",
      gap: 8,
    }}
  >
    <div style={{ fontSize: 34, fontWeight: 700, color: "#FFFFFF" }}>{name}</div>
    <div style={{ fontSize: 22, color: "#B8B8CC" }}>{sub}</div>
  </div>
);

const Scene1Hook: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const iconScale = spring({ frame: frame - 15, fps, config: { damping: 12 } });
  const textOpacity = interpolate(frame, [0, 18], [0, 1], { extrapolateRight: "clamp" });
  const subY = interpolate(frame, [28, 48], [40, 0], { extrapolateRight: "clamp" });
  const subOp = interpolate(frame, [28, 48], [0, 1], { extrapolateRight: "clamp" });

  return (
    <AbsoluteFill
      style={{
        justifyContent: "center",
        alignItems: "center",
        padding: 70,
        textAlign: "center",
        gap: 44,
      }}
    >
      <div style={{ opacity: textOpacity }}>
        <Pill text={t.hookTop} accent />
      </div>
      <div
        style={{
          transform: `scale(${iconScale})`,
          padding: 28,
          borderRadius: 64,
          background: "rgba(124, 92, 255, 0.14)",
          boxShadow: "0 0 120px rgba(124, 92, 255, 0.55)",
        }}
      >
        <Img
          src={staticFile("docs/icon.png")}
          style={{ width: 240, height: 240, borderRadius: 52 }}
        />
      </div>
      <div
        style={{
          fontSize: 88,
          fontWeight: 800,
          lineHeight: 1.08,
          opacity: subOp,
          transform: `translateY(${subY}px)`,
        }}
      >
        {t.hookMain}
      </div>
      <div
        style={{
          fontSize: 40,
          color: "#C4C4D8",
          fontWeight: 500,
          opacity: subOp,
          transform: `translateY(${subY}px)`,
        }}
      >
        {t.hookSub}
      </div>
    </AbsoluteFill>
  );
};

const Scene2Devices: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const desktopSpring = spring({ frame: frame - 8, fps, config: { damping: 14 } });
  const phoneSpring = spring({ frame: frame - 22, fps, config: { damping: 14 } });

  return (
    <AbsoluteFill
      style={{
        alignItems: "center",
        padding: "130px 60px",
        textAlign: "center",
        gap: 32,
      }}
    >
      <Pill text={t.s2Badge} accent />
      <div style={{ fontSize: 72, fontWeight: 800, lineHeight: 1.1 }}>{t.s2Title}</div>
      <div style={{ fontSize: 30, color: "#B8B8CC" }}>{t.s2Sub}</div>

      <div
        style={{
          marginTop: 40,
          position: "relative",
          width: "100%",
          height: 1050,
          display: "flex",
          justifyContent: "center",
          alignItems: "flex-start",
        }}
      >
        <Img
          src={staticFile("docs/desktop-receive.png")}
          style={{
            width: 920,
            borderRadius: 28,
            border: "2px solid rgba(255,255,255,0.16)",
            boxShadow: "0 30px 90px rgba(0,0,0,0.65)",
            transform: `translateY(${interpolate(desktopSpring, [0, 1], [120, 0])}px) scale(${desktopSpring})`,
          }}
        />
        <Img
          src={staticFile("docs/phone-home.png")}
          style={{
            position: "absolute",
            bottom: 30,
            right: 40,
            width: 360,
            borderRadius: 44,
            border: "4px solid rgba(124, 92, 255, 0.7)",
            boxShadow: "0 30px 90px rgba(0,0,0,0.85)",
            transform: `translateY(${interpolate(phoneSpring, [0, 1], [160, 0])}px) scale(${phoneSpring})`,
          }}
        />
      </div>
    </AbsoluteFill>
  );
};

const Scene3Speed: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const cardSpring = spring({ frame: frame - 10, fps, config: { damping: 14 } });

  return (
    <AbsoluteFill
      style={{
        alignItems: "center",
        padding: "130px 60px",
        textAlign: "center",
        gap: 36,
      }}
    >
      <Pill text={t.s3Badge} accent />
      <div style={{ fontSize: 74, fontWeight: 800, lineHeight: 1.1 }}>{t.s3Title}</div>

      <div
        style={{
          display: "flex",
          flexWrap: "wrap",
          justifyContent: "center",
          gap: 18,
          maxWidth: 900,
        }}
      >
        {t.s3Pills.map((p) => (
          <Pill key={p} text={p} />
        ))}
      </div>

      <div
        style={{
          marginTop: 28,
          display: "flex",
          flexDirection: "column",
          alignItems: "center",
          gap: 28,
          transform: `scale(${cardSpring})`,
        }}
      >
        <Img
          src={staticFile("docs/desktop-transfer.png")}
          style={{
            width: 920,
            borderRadius: 28,
            border: "2px solid rgba(124, 92, 255, 0.5)",
            boxShadow: "0 24px 80px rgba(124, 92, 255, 0.25)",
          }}
        />
        <Img
          src={staticFile("docs/phone-transfer.png")}
          style={{
            width: 340,
            borderRadius: 40,
            border: "3px solid rgba(255,255,255,0.2)",
            boxShadow: "0 24px 70px rgba(0,0,0,0.8)",
          }}
        />
      </div>
    </AbsoluteFill>
  );
};

const Scene4Ecosystem: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const tvSpring = spring({ frame: frame - 8, fps, config: { damping: 14 } });
  const watchSpring = spring({ frame: frame - 24, fps, config: { damping: 14 } });

  return (
    <AbsoluteFill
      style={{
        alignItems: "center",
        padding: "130px 60px",
        textAlign: "center",
        gap: 32,
      }}
    >
      <Pill text={t.s4Badge} accent />
      <div style={{ fontSize: 74, fontWeight: 800, lineHeight: 1.1 }}>{t.s4Title}</div>
      <div style={{ fontSize: 34, color: "#C4C4D8", maxWidth: 860 }}>{t.s4Sub}</div>

      <Img
        src={staticFile("docs/tv-receive.png")}
        style={{
          marginTop: 24,
          width: 920,
          borderRadius: 28,
          border: "2px solid rgba(0, 172, 193, 0.65)",
          boxShadow: "0 24px 80px rgba(0, 172, 193, 0.22)",
          transform: `scale(${tvSpring})`,
        }}
      />

      <div
        style={{
          marginTop: 20,
          display: "flex",
          gap: 36,
          alignItems: "center",
          transform: `scale(${watchSpring})`,
        }}
      >
        <Img
          src={staticFile("docs/watch-transfer.png")}
          style={{
            width: 300,
            height: 300,
            borderRadius: 999,
            border: "4px solid rgba(66, 133, 244, 0.7)",
            boxShadow: "0 20px 60px rgba(66, 133, 244, 0.3)",
          }}
        />
        <Img
          src={staticFile("docs/phone-web-qr.png")}
          style={{
            width: 320,
            borderRadius: 36,
            border: "3px solid rgba(255,255,255,0.2)",
          }}
        />
      </div>
    </AbsoluteFill>
  );
};

const Scene5Outro: React.FC<{ lang: Lang }> = ({ lang }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = COPY[lang];

  const pop = spring({ frame: frame - 8, fps, config: { damping: 13 } });

  return (
    <AbsoluteFill
      style={{
        justifyContent: "center",
        alignItems: "center",
        padding: 70,
        textAlign: "center",
        gap: 38,
      }}
    >
      <Img
        src={staticFile("docs/icon.png")}
        style={{
          width: 180,
          height: 180,
          borderRadius: 42,
          transform: `scale(${pop})`,
          boxShadow: "0 0 90px rgba(124, 92, 255, 0.6)",
        }}
      />
      <Pill text={t.s5Badge} accent />
      <div style={{ fontSize: 84, fontWeight: 800 }}>{t.s5Title}</div>

      <div
        style={{
          display: "flex",
          flexWrap: "wrap",
          justifyContent: "center",
          gap: 24,
          maxWidth: 880,
          marginTop: 10,
          transform: `scale(${pop})`,
        }}
      >
        <StoreCard name="Microsoft Store" sub="Windows 10 / 11" color="#0078D6" />
        <StoreCard name="Snap Store" sub="Linux" color="#82BEA0" />
        <StoreCard name="Orion Store" sub="Android & TV" color="#7C5CFF" />
        <StoreCard name="GitHub Releases" sub="APK • EXE • DEB • AppImage" color="#A6A6A6" />
      </div>

      <div
        style={{
          marginTop: 24,
          fontSize: 34,
          fontWeight: 700,
          color: "#D5C8FF",
          letterSpacing: 0.5,
        }}
      >
        {t.s5Sub}
      </div>
    </AbsoluteFill>
  );
};

export const KSharePromo: React.FC<{ lang: Lang }> = ({ lang }) => {
  return (
    <AbsoluteFill style={BG}>
      <Sequence from={0} durationInFrames={120}>
        <Scene1Hook lang={lang} />
      </Sequence>
      <Sequence from={120} durationInFrames={150}>
        <Scene2Devices lang={lang} />
      </Sequence>
      <Sequence from={270} durationInFrames={150}>
        <Scene3Speed lang={lang} />
      </Sequence>
      <Sequence from={420} durationInFrames={150}>
        <Scene4Ecosystem lang={lang} />
      </Sequence>
      <Sequence from={570} durationInFrames={150}>
        <Scene5Outro lang={lang} />
      </Sequence>
    </AbsoluteFill>
  );
};
