import React from "react";
import { AbsoluteFill, interpolate, useCurrentFrame } from "remotion";
import { OVERLAP_FRAMES } from "../theme";

export interface SceneFrameProps {
  durationInFrames: number;
  fadeInFrames?: number;
  fadeOutFrames?: number;
  children: React.ReactNode;
}

export const SceneFrame: React.FC<SceneFrameProps> = ({
  durationInFrames,
  fadeInFrames = OVERLAP_FRAMES,
  fadeOutFrames = 0,
  children,
}) => {
  const frame = useCurrentFrame();
  const inOpacity =
    fadeInFrames > 0
      ? interpolate(frame, [0, fadeInFrames], [0, 1], {
          extrapolateLeft: "clamp",
          extrapolateRight: "clamp",
        })
      : 1;
  const outOpacity =
    fadeOutFrames > 0
      ? interpolate(
          frame,
          [durationInFrames - fadeOutFrames, durationInFrames],
          [1, 0],
          {
            extrapolateLeft: "clamp",
            extrapolateRight: "clamp",
          }
        )
      : 1;

  return (
    <AbsoluteFill style={{ opacity: Math.min(inOpacity, outOpacity) }}>
      {children}
    </AbsoluteFill>
  );
};
