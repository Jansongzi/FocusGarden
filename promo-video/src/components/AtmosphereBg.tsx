import React from "react";
import { AbsoluteFill, useCurrentFrame } from "remotion";

export interface AtmosphereBgProps {
  bgTop: string;
  bgBottom: string;
  accent: string;
  secondaryAccent?: string;
  dark?: boolean;
  stardust?: boolean;
  awning?: boolean;
}

const PARTICLES = Array.from({ length: 28 }, (_, idx) => {
  const seed = (idx * 73 + 19) % 100;
  return {
    id: idx,
    x: (idx * 67 + 11) % 100,
    y: (idx * 43 + 23) % 100,
    size: 3 + (seed % 5),
    speed: 0.4 + (seed % 7) * 0.12,
    phase: idx * 0.7,
    sideBias: idx % 2 === 0 ? 0 : 1,
  };
});

export const AtmosphereBg: React.FC<AtmosphereBgProps> = ({
  bgTop,
  bgBottom,
  accent,
  secondaryAccent,
  dark = false,
  stardust = false,
  awning = false,
}) => {
  const frame = useCurrentFrame();
  const driftA = Math.sin(frame * 0.022) * 38;
  const driftB = Math.cos(frame * 0.018) * 34;

  const dotColor = dark ? "rgba(255,255,255,0.06)" : "rgba(20,35,28,0.05)";
  const blobAlpha = dark ? "38" : "26";
  const sec = secondaryAccent ?? accent;

  return (
    <AbsoluteFill
      style={{
        background: `linear-gradient(155deg, ${bgTop} 0%, ${bgBottom} 100%)`,
        overflow: "hidden",
      }}
    >
      {/* Subtle paper/tech dot matrix */}
      <div
        style={{
          position: "absolute",
          inset: 0,
          backgroundImage: `radial-gradient(${dotColor} 1.4px, transparent 1.4px)`,
          backgroundSize: "34px 34px",
        }}
      />

      {/* Ambient radial light orbs */}
      <div
        style={{
          position: "absolute",
          top: -180 + driftA,
          left: -120 + driftB,
          width: 780,
          height: 780,
          borderRadius: "50%",
          background: `radial-gradient(circle, ${accent}${blobAlpha} 0%, transparent 68%)`,
          filter: "blur(40px)",
        }}
      />
      <div
        style={{
          position: "absolute",
          bottom: -220 - driftA,
          right: -100 - driftB,
          width: 860,
          height: 860,
          borderRadius: "50%",
          background: `radial-gradient(circle, ${sec}${blobAlpha} 0%, transparent 68%)`,
          filter: "blur(48px)",
        }}
      />

      {/* Optional Time Shop foggy blue/sage awning stripes at top */}
      {awning && (
        <div
          style={{
            position: "absolute",
            top: 0,
            left: 0,
            right: 0,
            height: 22,
            display: "flex",
            opacity: 0.78,
          }}
        >
          {Array.from({ length: 24 }, (_, i) => (
            <div
              key={i}
              style={{
                flex: 1,
                height: "100%",
                backgroundColor: i % 2 === 0 ? "#6A9486" : "#F8F3EA",
                borderBottomLeftRadius: 16,
                borderBottomRightRadius: 16,
              }}
            />
          ))}
        </div>
      )}

      {/* Optional Lay-Flat / Aurora stardust particles */}
      {stardust && (
        <>
          {/* Left & Right edge aura glow like LayFlatAuraView */}
          <div
            style={{
              position: "absolute",
              top: 0,
              bottom: 0,
              left: 0,
              width: 260,
              background: `linear-gradient(90deg, ${accent}38 0%, transparent 100%)`,
              opacity: 0.75 + Math.sin(frame * 0.08) * 0.2,
            }}
          />
          <div
            style={{
              position: "absolute",
              top: 0,
              bottom: 0,
              right: 0,
              width: 260,
              background: `linear-gradient(270deg, ${accent}38 0%, transparent 100%)`,
              opacity: 0.75 + Math.cos(frame * 0.08) * 0.2,
            }}
          />
          {PARTICLES.map((p) => {
            const x = p.sideBias === 0 ? (p.x % 24) + 1 : 99 - (p.x % 24);
            const y = (p.y + frame * p.speed * 0.32) % 100;
            const twinkle = 0.25 + 0.75 * (0.5 + 0.5 * Math.sin(frame * 0.11 + p.phase));
            return (
              <div
                key={p.id}
                style={{
                  position: "absolute",
                  left: `${x}%`,
                  top: `${y}%`,
                  width: p.size,
                  height: p.size,
                  borderRadius: "50%",
                  backgroundColor: p.id % 3 === 0 ? "#FFFFFF" : accent,
                  boxShadow: `0 0 ${p.size * 3}px ${accent}`,
                  opacity: twinkle * 0.85,
                }}
              />
            );
          })}
        </>
      )}
    </AbsoluteFill>
  );
};
