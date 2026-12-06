import React from "react";
import { Img, OffthreadVideo, interpolate, staticFile, useCurrentFrame } from "remotion";

export interface PhoneMockupProps {
  src?: string;
  videoSrc?: string;
  videoStartFrom?: number;
  height?: number;
  darkBezel?: boolean;
  tiltDeg?: number;
  rotateYDeg?: number;
  scale?: number;
  opacity?: number;
  glowColor?: string;
  floatAmp?: number;
  floatPhase?: number;
  sheenSpeed?: number;
  screenScale?: number;
  screenOrigin?: string;
  style?: React.CSSProperties;
}

const SCREEN_ASPECT = 1080 / 2340;

export const PhoneMockup: React.FC<PhoneMockupProps> = ({
  src,
  videoSrc,
  videoStartFrom = 0,
  height = 770,
  darkBezel = true,
  tiltDeg = 0,
  rotateYDeg = 0,
  scale = 1,
  opacity = 1,
  glowColor,
  floatAmp = 5,
  floatPhase = 0,
  sheenSpeed = 0.035,
  screenScale = 1,
  screenOrigin = "50% 50%",
  style,
}) => {
  const frame = useCurrentFrame();
  const screenH = height;
  const screenW = Math.round(screenH * SCREEN_ASPECT);
  const bezelPad = Math.max(8, Math.round(height * 0.013));
  const outerW = screenW + bezelPad * 2;
  const outerH = screenH + bezelPad * 2;
  // Tighter Android corner radius so status bar 9:41 never gets clipped
  const outerRadius = Math.round(height * 0.044);
  const innerRadius = Math.round(outerRadius - bezelPad * 0.72);

  const floatY = Math.sin(frame * 0.055 + floatPhase) * floatAmp;
  const sheenPos = interpolate((frame * sheenSpeed + floatPhase) % 2.4, [0, 2.4], [-40, 140]);

  const frameBg = darkBezel
    ? "linear-gradient(145deg, #2B313E 0%, #141820 55%, #0D1017 100%)"
    : "linear-gradient(145deg, #FFFFFF 0%, #DCE2EC 50%, #C8D1DF 100%)";
  const rimHighlight = darkBezel
    ? "1.5px solid rgba(255,255,255,0.22)"
    : "1.5px solid rgba(255,255,255,0.9)";

  return (
    <div
      style={{
        position: "relative",
        width: outerW,
        height: outerH,
        opacity,
        transform: `perspective(1400px) translateY(${floatY}px) rotateY(${rotateYDeg}deg) rotate(${tiltDeg}deg) scale(${scale})`,
        transformStyle: "preserve-3d",
        flexShrink: 0,
        ...style,
      }}
    >
      {glowColor && (
        <div
          style={{
            position: "absolute",
            inset: -28,
            borderRadius: outerRadius + 30,
            background: `radial-gradient(circle at 50% 45%, ${glowColor}, transparent 72%)`,
            filter: "blur(26px)",
            opacity: 0.75,
            pointerEvents: "none",
          }}
        />
      )}

      {/* Side hardware buttons */}
      <div
        style={{
          position: "absolute",
          right: -3,
          top: Math.round(outerH * 0.24),
          width: 3,
          height: Math.round(outerH * 0.085),
          borderRadius: "0 3px 3px 0",
          background: darkBezel ? "#384052" : "#B8C2D1",
        }}
      />
      <div
        style={{
          position: "absolute",
          right: -3,
          top: Math.round(outerH * 0.36),
          width: 3,
          height: Math.round(outerH * 0.055),
          borderRadius: "0 3px 3px 0",
          background: darkBezel ? "#384052" : "#B8C2D1",
        }}
      />

      {/* Outer titanium shell */}
      <div
        style={{
          position: "relative",
          width: outerW,
          height: outerH,
          borderRadius: outerRadius,
          padding: bezelPad,
          background: frameBg,
          border: rimHighlight,
          boxShadow: [
            "0 34px 72px -18px rgba(10, 18, 36, 0.34)",
            "0 12px 26px -8px rgba(10, 18, 36, 0.18)",
            "inset 0 1px 2px rgba(255, 255, 255, 0.28)",
          ].join(", "),
          boxSizing: "border-box",
        }}
      >
        <div
          style={{
            position: "relative",
            width: screenW,
            height: screenH,
            borderRadius: innerRadius,
            overflow: "hidden",
            backgroundColor: "#0B0E14",
            boxShadow: "inset 0 0 0 1px rgba(255,255,255,0.06)",
          }}
        >
          <div
            style={{
              width: "100%",
              height: "100%",
              transform: `scale(${screenScale})`,
              transformOrigin: screenOrigin,
            }}
          >
            {videoSrc ? (
              <OffthreadVideo
                src={staticFile(videoSrc)}
                muted
                startFrom={videoStartFrom}
                style={{
                  width: "100%",
                  height: "100%",
                  objectFit: "cover",
                  display: "block",
                }}
              />
            ) : src ? (
              <Img
                src={staticFile(src)}
                style={{
                  width: "100%",
                  height: "100%",
                  objectFit: "cover",
                  display: "block",
                }}
              />
            ) : null}
          </div>

          {/* Centered micro punch-hole camera */}
          <div
            style={{
              position: "absolute",
              top: Math.max(6, Math.round(screenH * 0.011)),
              left: "50%",
              transform: "translateX(-50%)",
              width: Math.max(8, Math.round(screenH * 0.012)),
              height: Math.max(8, Math.round(screenH * 0.012)),
              borderRadius: "50%",
              background: "radial-gradient(circle at 35% 35%, #232A3B 0%, #06080D 75%)",
              boxShadow: "0 0 0 1.2px rgba(255,255,255,0.14)",
              pointerEvents: "none",
            }}
          />

          <div
            style={{
              position: "absolute",
              inset: 0,
              background: `linear-gradient(120deg, transparent ${sheenPos - 18}%, rgba(255,255,255,0.10) ${sheenPos}%, transparent ${sheenPos + 18}%)`,
              pointerEvents: "none",
            }}
          />
        </div>
      </div>
    </div>
  );
};
