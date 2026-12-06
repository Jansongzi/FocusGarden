import React from "react";
import { AbsoluteFill, interpolate, spring, useCurrentFrame, useVideoConfig } from "remotion";
import { BilibiliBadge } from "../components/AppBrandBadges";
import { AtmosphereBg } from "../components/AtmosphereBg";
import { ChibiSticker } from "../components/ChibiSticker";
import { PhoneMockup } from "../components/PhoneMockup";
import { SceneFrame } from "../components/SceneFrame";
import { SectionHeader } from "../components/SectionHeader";
import { CUES, FONT_FAMILY, PALETTES, SCENES, SUBTITLE_SAFE_BOTTOM } from "../theme";

export const S3PurposeMode: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const p = PALETTES.aurora;

  // Fires right as "开启目的模式" is spoken
  const activateF = Math.max(16, CUES.s3Activate - SCENES.S3.from);
  const isActivated = frame >= activateF;
  const cardSpring = spring({ frame: Math.max(0, frame - 8), fps, config: { damping: 14, stiffness: 135 } });
  const phoneScale = interpolate(frame, [0, SCENES.S3.duration], [1.0, 1.045], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

  return (
    <SceneFrame durationInFrames={SCENES.S3.duration}>
      <AtmosphereBg bgTop="#EDF8F8" bgBottom="#DFEFF0" accent="#0E8A8C" secondaryAccent="#1A6BFF" />

      <AbsoluteFill
        style={{
          padding: `48px 110px ${SUBTITLE_SAFE_BOTTOM}px 110px`,
          display: "flex",
          flexDirection: "row",
          alignItems: "center",
          justifyContent: "space-between",
          gap: 64,
          fontFamily: FONT_FAMILY,
        }}
      >
        <div style={{ flex: 1, maxWidth: 920, display: "flex", flexDirection: "column", gap: 26 }}>
          <SectionHeader
            eyebrow="目的模式 · 定好时间不跑偏"
            title="去 B 站搜教程，不怕刷上头"
            subtitle="定好目的和规定时间，完成后到点就停。"
            accent="#0E8A8C"
            ink="#112A2E"
            muted="#436569"
            titleSize={66}
            maxWidth={900}
          />

          <div
            style={{
              display: "flex",
              flexDirection: "row",
              alignItems: "center",
              gap: 24,
              padding: "24px 30px",
              borderRadius: 28,
              backgroundColor: "rgba(255,255,255,0.92)",
              border: "1.5px solid rgba(14, 138, 140, 0.22)",
              boxShadow: "0 18px 40px rgba(14, 70, 74, 0.10)",
              opacity: cardSpring,
              transform: `translateY(${interpolate(cardSpring, [0, 1], [18, 0])}px)`,
              maxWidth: 820,
            }}
          >
            <BilibiliBadge size={88} delayFrames={6} />

            <div style={{ display: "flex", flexDirection: "column", gap: 10, flex: 1 }}>
              <div style={{ display: "flex", alignItems: "center", gap: 12, flexWrap: "wrap" }}>
                <span
                  style={{
                    padding: "8px 18px",
                    borderRadius: 14,
                    backgroundColor: "#E8F6F6",
                    color: "#0C6B6D",
                    fontSize: 25,
                    fontWeight: 800,
                  }}
                >
                  ① 定好目的：搜个教程
                </span>
                <span style={{ fontSize: 24, fontWeight: 900, color: "#0E8A8C" }}>→</span>
                <span
                  style={{
                    padding: "8px 18px",
                    borderRadius: 14,
                    backgroundColor: isActivated ? "#0E8A8C" : "#EEF2F7",
                    color: isActivated ? "#FFFFFF" : "#1E2A2E",
                    fontSize: 25,
                    fontWeight: 800,
                  }}
                >
                  ② 规定时间：到点就停
                </span>
              </div>
              <span style={{ fontSize: 24, fontWeight: 600, color: "#436569" }}>
                避免搜完资料不知不觉刷起推荐视频，完成后自动止步。
              </span>
            </div>
          </div>

          <div style={{ marginTop: 4 }}>
            <ChibiSticker
              key={isActivated ? "thumbsup" : "confused"}
              src={isActivated ? "assets/chibi/chibi_thumbsup.png" : "assets/chibi/chibi_confused.png"}
              size={270}
              caption={isActivated ? "开启目的模式，到点就停！" : "怕一不注意刷上头？"}
              captionColor={isActivated ? "#0E8A8C" : "#FFFFFF"}
              captionTextColor={isActivated ? "#FFFFFF" : p.ink}
              captionPosition="right"
              glowColor="rgba(14, 138, 140, 0.28)"
            />
          </div>
        </div>

        <div style={{ paddingRight: 20 }}>
          <PhoneMockup
            src="screenshots/20_purpose_mode.png"
            height={825}
            tiltDeg={-2}
            rotateYDeg={-6}
            scale={phoneScale}
            glowColor="rgba(14, 138, 140, 0.38)"
          />
        </div>
      </AbsoluteFill>
    </SceneFrame>
  );
};
