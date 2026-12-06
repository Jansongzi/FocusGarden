import React from "react";
import { interpolate, spring, useCurrentFrame, useVideoConfig } from "remotion";
import { FONT_FAMILY } from "../theme";

export interface SectionHeaderProps {
  eyebrow: string;
  title: string;
  subtitle?: string;
  accent: string;
  ink: string;
  muted: string;
  dark?: boolean;
  align?: "left" | "center";
  delayFrames?: number;
  titleSize?: number;
  maxWidth?: number;
}

export const SectionHeader: React.FC<SectionHeaderProps> = ({
  eyebrow,
  title,
  subtitle,
  accent,
  ink,
  muted,
  dark = false,
  align = "left",
  delayFrames = 4,
  titleSize = 68,
  maxWidth = 860,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const prog = spring({
    frame: Math.max(0, frame - delayFrames),
    fps,
    config: { damping: 16, stiffness: 135, mass: 0.9 },
  });
  const subProg = spring({
    frame: Math.max(0, frame - delayFrames - 5),
    fps,
    config: { damping: 18, stiffness: 120 },
  });

  const translateY = interpolate(prog, [0, 1], [24, 0]);
  const subY = interpolate(subProg, [0, 1], [16, 0]);

  return (
    <div
      style={{
        display: "flex",
        flexDirection: "column",
        alignItems: align === "center" ? "center" : "flex-start",
        textAlign: align,
        maxWidth,
        fontFamily: FONT_FAMILY,
      }}
    >
      <div
        style={{
          display: "inline-flex",
          alignItems: "center",
          gap: 12,
          padding: "10px 22px",
          borderRadius: 999,
          backgroundColor: dark ? "rgba(255,255,255,0.12)" : "rgba(255,255,255,0.92)",
          border: `1.5px solid ${accent}48`,
          boxShadow: dark
            ? "0 10px 26px rgba(0,0,0,0.24)"
            : "0 10px 26px rgba(15,28,46,0.07)",
          opacity: prog,
          transform: `translateY(${translateY}px)`,
          marginBottom: 18,
        }}
      >
        <span
          style={{
            width: 10,
            height: 10,
            borderRadius: "50%",
            backgroundColor: accent,
            boxShadow: `0 0 12px ${accent}`,
          }}
        />
        <span
          style={{
            fontSize: 22,
            fontWeight: 700,
            letterSpacing: "0.05em",
            color: dark ? "#FFFFFF" : accent,
          }}
        >
          {eyebrow}
        </span>
      </div>

      <h1
        style={{
          margin: 0,
          fontSize: titleSize,
          lineHeight: 1.14,
          fontWeight: 800,
          letterSpacing: "-0.02em",
          color: ink,
          opacity: prog,
          transform: `translateY(${translateY}px)`,
        }}
      >
        {title}
      </h1>

      {subtitle && (
        <p
          style={{
            margin: "16px 0 0 0",
            fontSize: 32,
            lineHeight: 1.42,
            fontWeight: 600,
            color: muted,
            opacity: subProg,
            transform: `translateY(${subY}px)`,
          }}
        >
          {subtitle}
        </p>
      )}
    </div>
  );
};

export interface FeatureChipProps {
  indexLabel?: string;
  title: string;
  metric?: string;
  accent: string;
  ink: string;
  muted?: string;
  dark?: boolean;
  active?: boolean;
  delayFrames?: number;
}

export const FeatureChip: React.FC<FeatureChipProps> = ({
  indexLabel,
  title,
  metric,
  accent,
  ink,
  muted,
  dark = false,
  active = false,
  delayFrames = 8,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const prog = spring({
    frame: Math.max(0, frame - delayFrames),
    fps,
    config: { damping: 16, stiffness: 150 },
  });
  const translateY = interpolate(prog, [0, 1], [16, 0]);

  return (
    <div
      style={{
        display: "flex",
        alignItems: "center",
        justifyContent: "space-between",
        gap: 18,
        padding: "20px 26px",
        borderRadius: 24,
        backgroundColor: active
          ? accent
          : dark
          ? "rgba(255,255,255,0.10)"
          : "rgba(255,255,255,0.92)",
        border: active
          ? `1.5px solid ${accent}`
          : dark
          ? "1px solid rgba(255,255,255,0.18)"
          : "1px solid rgba(20,35,45,0.10)",
        boxShadow: active
          ? `0 18px 38px ${accent}44`
          : dark
          ? "0 12px 28px rgba(0,0,0,0.26)"
          : "0 12px 28px rgba(20,35,45,0.07)",
        opacity: prog,
        transform: `translateY(${translateY}px) scale(${active ? 1.02 : 1})`,
        fontFamily: FONT_FAMILY,
      }}
    >
      <div style={{ display: "flex", alignItems: "center", gap: 16 }}>
        {indexLabel && (
          <span
            style={{
              display: "inline-flex",
              alignItems: "center",
              justifyContent: "center",
              minWidth: 42,
              height: 42,
              borderRadius: 12,
              fontSize: 20,
              fontWeight: 800,
              backgroundColor: active ? "rgba(255,255,255,0.26)" : `${accent}20`,
              color: active ? "#FFFFFF" : accent,
            }}
          >
            {indexLabel}
          </span>
        )}
        <span
          style={{
            fontSize: 30,
            fontWeight: 700,
            color: active ? "#FFFFFF" : ink,
          }}
        >
          {title}
        </span>
      </div>
      {metric && (
        <span
          style={{
            fontSize: 23,
            fontWeight: 700,
            color: active ? "rgba(255,255,255,0.94)" : muted ?? accent,
            whiteSpace: "nowrap",
          }}
        >
          {metric}
        </span>
      )}
    </div>
  );
};
