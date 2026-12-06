import React from "react";
import { Img, interpolate, spring, staticFile, useCurrentFrame, useVideoConfig } from "remotion";
import { FONT_FAMILY } from "../theme";

export interface ChibiStickerProps {
  src: string;
  size?: number;
  delayFrames?: number;
  bobAmp?: number;
  tiltAmp?: number;
  flipX?: boolean;
  glowColor?: string;
  caption?: string;
  captionColor?: string;
  captionTextColor?: string;
  captionPosition?: "top" | "right";
  style?: React.CSSProperties;
}

export const ChibiSticker: React.FC<ChibiStickerProps> = ({
  src,
  size = 280,
  delayFrames = 0,
  bobAmp = 7,
  tiltAmp = 2.6,
  flipX = false,
  glowColor,
  caption,
  captionColor = "#FFFFFF",
  captionTextColor = "#1E2A20",
  captionPosition = "right",
  style,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const localFrame = Math.max(0, frame - delayFrames);
  const pop = spring({
    frame: localFrame,
    fps,
    config: { damping: 12, stiffness: 150, mass: 0.9 },
  });

  const popScale = interpolate(pop, [0, 1], [0.72, 1]);
  const bobY = Math.sin(frame * 0.085 + delayFrames * 0.2) * bobAmp;
  const tilt = Math.sin(frame * 0.065 + delayFrames * 0.15) * tiltAmp;

  return (
    <div
      style={{
        position: "relative",
        display: "inline-flex",
        alignItems: "center",
        justifyContent: "center",
        width: size,
        height: size,
        opacity: pop,
        transform: `translateY(${bobY}px) rotate(${tilt}deg) scale(${popScale})`,
        flexShrink: 0,
        ...style,
      }}
    >
      {glowColor && (
        <div
          style={{
            position: "absolute",
            inset: size * 0.08,
            borderRadius: "50%",
            background: `radial-gradient(circle, ${glowColor} 0%, transparent 72%)`,
            filter: "blur(20px)",
            pointerEvents: "none",
          }}
        />
      )}

      <Img
        src={staticFile(src)}
        style={{
          width: "100%",
          height: "100%",
          objectFit: "contain",
          transform: flipX ? "scaleX(-1)" : undefined,
          filter: "drop-shadow(0 16px 26px rgba(20, 30, 45, 0.18))",
          userSelect: "none",
        }}
      />

      {caption && (
        <div
          style={{
            position: "absolute",
            ...(captionPosition === "top"
              ? { top: -18, left: "50%", transform: "translateX(-50%)" }
              : { top: Math.round(size * 0.1), left: Math.round(size * 0.86) }),
            padding: "10px 20px",
            borderRadius: 999,
            backgroundColor: captionColor,
            color: captionTextColor,
            border: "2px solid rgba(25, 38, 32, 0.12)",
            boxShadow: "0 12px 28px rgba(15, 25, 35, 0.16)",
            fontFamily: FONT_FAMILY,
            fontSize: 24,
            fontWeight: 800,
            whiteSpace: "nowrap",
            zIndex: 2,
          }}
        >
          {caption}
        </div>
      )}
    </div>
  );
};
