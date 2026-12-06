import React from "react";
import { AbsoluteFill, Img, interpolate, spring, staticFile, useCurrentFrame, useVideoConfig } from "remotion";
import { AtmosphereBg } from "../components/AtmosphereBg";
import { ChibiSticker } from "../components/ChibiSticker";
import { SceneFrame } from "../components/SceneFrame";
import { CUES, FONT_FAMILY, PALETTES, SCENES, SUBTITLE_SAFE_BOTTOM } from "../theme";

export const S6Outro: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const p = PALETTES.sage;

  const sloganDelay = Math.max(10, CUES.s6Slogan - SCENES.S6.from);
  const logoProg = spring({ frame, fps, config: { damping: 14, stiffness: 130 } });
  const sloganProg = spring({ frame: Math.max(0, frame - sloganDelay), fps, config: { damping: 15, stiffness: 125 } });
  const pillsProg = spring({ frame: Math.max(0, frame - sloganDelay - 16), fps, config: { damping: 16, stiffness: 130 } });

  return (
    <SceneFrame durationInFrames={SCENES.S6.duration} fadeOutFrames={14}>
      <AtmosphereBg bgTop={p.bgTop} bgBottom={p.bgBottom} accent={p.accent} secondaryAccent="#1A6BFF" />

      <AbsoluteFill
        style={{
          padding: `52px 100px ${SUBTITLE_SAFE_BOTTOM}px 100px`,
          display: "flex",
          flexDirection: "column",
          alignItems: "center",
          justifyContent: "center",
          fontFamily: FONT_FAMILY,
        }}
      >
        <div
          style={{
            display: "flex",
            flexDirection: "row",
            alignItems: "center",
            justifyContent: "center",
            gap: 44,
            marginBottom: 24,
          }}
        >
          <ChibiSticker
            src="assets/chibi/chibi_wave.png"
            size={260}
            delayFrames={4}
            glowColor="rgba(127, 164, 123, 0.30)"
          />

          <div
            style={{
              width: 186,
              height: 186,
              borderRadius: 44,
              overflow: "hidden",
              border: "4px solid #FFFFFF",
              boxShadow: "0 26px 56px rgba(45, 78, 45, 0.24)",
              backgroundColor: "#FFFFFF",
              opacity: logoProg,
              transform: `scale(${interpolate(logoProg, [0, 1], [0.8, 1])})`,
            }}
          >
            <Img
              src={staticFile("assets/ic_focus.png")}
              style={{ width: "100%", height: "100%", objectFit: "cover" }}
            />
          </div>

          <ChibiSticker
            src="assets/chibi/chibi_hug_clock.png"
            size={260}
            delayFrames={10}
            glowColor="rgba(26, 107, 255, 0.24)"
          />
        </div>

        <h1
          style={{
            margin: 0,
            fontSize: 98,
            fontWeight: 800,
            color: p.ink,
            letterSpacing: "0.06em",
            opacity: logoProg,
            transform: `translateY(${interpolate(logoProg, [0, 1], [18, 0])}px)`,
          }}
        >
          松时
        </h1>

        <p
          style={{
            margin: "16px 0 0 0",
            fontSize: 48,
            fontWeight: 800,
            color: p.deep,
            opacity: sloganProg,
            transform: `translateY(${interpolate(sloganProg, [0, 1], [20, 0])}px)`,
          }}
        >
          把自律存成时间，把自由还给自己
        </p>

        <div
          style={{
            display: "flex",
            flexDirection: "row",
            alignItems: "center",
            gap: 20,
            marginTop: 34,
            opacity: pillsProg,
            transform: `translateY(${interpolate(pillsProg, [0, 1], [16, 0])}px)`,
          }}
        >
          {["无广告 · 开源免费", "Android 8.1+ 原生构建", "FocusGarden · v1.7.12"].map((txt) => (
            <span
              key={txt}
              style={{
                padding: "13px 28px",
                borderRadius: 999,
                backgroundColor: "rgba(255,255,255,0.94)",
                border: `1.5px solid ${p.accent}52`,
                fontSize: 24,
                fontWeight: 700,
                color: p.ink,
                boxShadow: "0 12px 26px rgba(30,50,35,0.08)",
              }}
            >
              {txt}
            </span>
          ))}
        </div>
      </AbsoluteFill>
    </SceneFrame>
  );
};
