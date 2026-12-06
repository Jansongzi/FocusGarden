import React from "react";
import { interpolate, spring, useCurrentFrame, useVideoConfig } from "remotion";
import { FONT_FAMILY } from "../theme";

interface AppBadgeProps {
  size?: number;
  label?: string;
  delayFrames?: number;
  darkText?: boolean;
}

export const DouyinBadge: React.FC<AppBadgeProps> = ({
  size = 86,
  label = "抖音",
  delayFrames = 0,
  darkText = false,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const pop = spring({
    frame: Math.max(0, frame - delayFrames),
    fps,
    config: { damping: 13, stiffness: 150 },
  });

  const radius = Math.round(size * 0.25);

  return (
    <div
      style={{
        display: "inline-flex",
        flexDirection: "column",
        alignItems: "center",
        gap: 10,
        opacity: pop,
        transform: `scale(${interpolate(pop, [0, 1], [0.76, 1])})`,
        fontFamily: FONT_FAMILY,
      }}
    >
      <div
        style={{
          width: size,
          height: size,
          borderRadius: radius,
          background: "linear-gradient(155deg, #1E1E28 0%, #0D0E13 100%)",
          border: "2px solid rgba(255,255,255,0.22)",
          boxShadow: "0 16px 32px rgba(12, 16, 28, 0.28), inset 0 2px 3px rgba(255,255,255,0.22)",
          display: "flex",
          alignItems: "center",
          justifyContent: "center",
        }}
      >
        <svg width={size * 0.62} height={size * 0.62} viewBox="0 0 64 64" fill="none">
          {/* Cyan chromatic layer */}
          <path
            d="M37 10v29.2a9.8 9.8 0 1 1-7-9.4V23a17 17 0 1 0 14 16.8V24.5c3.4 2.5 7.4 4 12 4.2v-7.4c-5.8-.5-11-4.8-12.2-11.3H37Z"
            transform="translate(-2.4, -2)"
            fill="#25F4EE"
          />
          {/* Magenta chromatic layer */}
          <path
            d="M37 10v29.2a9.8 9.8 0 1 1-7-9.4V23a17 17 0 1 0 14 16.8V24.5c3.4 2.5 7.4 4 12 4.2v-7.4c-5.8-.5-11-4.8-12.2-11.3H37Z"
            transform="translate(2.4, 2)"
            fill="#FE2C55"
          />
          {/* Crisp white core */}
          <path
            d="M37 10v29.2a9.8 9.8 0 1 1-7-9.4V23a17 17 0 1 0 14 16.8V24.5c3.4 2.5 7.4 4 12 4.2v-7.4c-5.8-.5-11-4.8-12.2-11.3H37Z"
            fill="#FFFFFF"
          />
        </svg>
      </div>
      {label && (
        <span
          style={{
            fontSize: 22,
            fontWeight: 800,
            color: darkText ? "#FFFFFF" : "#1D2432",
          }}
        >
          {label}
        </span>
      )}
    </div>
  );
};

export const BilibiliBadge: React.FC<AppBadgeProps> = ({
  size = 86,
  label = "B 站",
  delayFrames = 0,
  darkText = false,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const pop = spring({
    frame: Math.max(0, frame - delayFrames),
    fps,
    config: { damping: 13, stiffness: 150 },
  });

  const radius = Math.round(size * 0.25);

  return (
    <div
      style={{
        display: "inline-flex",
        flexDirection: "column",
        alignItems: "center",
        gap: 10,
        opacity: pop,
        transform: `scale(${interpolate(pop, [0, 1], [0.76, 1])})`,
        fontFamily: FONT_FAMILY,
      }}
    >
      <div
        style={{
          width: size,
          height: size,
          borderRadius: radius,
          background: "linear-gradient(145deg, #FF7DA3 0%, #FB7299 55%, #EC5582 100%)",
          border: "2px solid rgba(255,255,255,0.45)",
          boxShadow: "0 16px 32px rgba(251, 114, 153, 0.34), inset 0 2px 4px rgba(255,255,255,0.42)",
          display: "flex",
          alignItems: "center",
          justifyContent: "center",
        }}
      >
        <svg width={size * 0.68} height={size * 0.68} viewBox="0 0 64 64" fill="none">
          {/* Classic antennas */}
          <path
            d="M21 12l7.5 7.5M43 12l-7.5 7.5"
            stroke="#FFFFFF"
            strokeWidth="4.5"
            strokeLinecap="round"
          />
          {/* TV outline */}
          <rect
            x="11"
            y="20"
            width="42"
            height="31"
            rx="8.5"
            stroke="#FFFFFF"
            strokeWidth="4.4"
            fill="rgba(255,255,255,0.12)"
          />
          {/* Classic expressive eyes */}
          <path
            d="M22.5 33l4.5 2.5-4.5 2.5M41.5 33L37 35.5l4.5 2.5"
            stroke="#FFFFFF"
            strokeWidth="3.8"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
          {/* Cute mouth */}
          <path
            d="M28 42.5c1.5 1.8 6.5 1.8 8 0"
            stroke="#FFFFFF"
            strokeWidth="3.4"
            strokeLinecap="round"
          />
        </svg>
      </div>
      {label && (
        <span
          style={{
            fontSize: 22,
            fontWeight: 800,
            color: darkText ? "#FFFFFF" : "#1D2432",
          }}
        >
          {label}
        </span>
      )}
    </div>
  );
};
