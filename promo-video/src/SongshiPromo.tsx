import React from "react";
import { AbsoluteFill, Audio, Sequence, staticFile } from "remotion";
import { S1OpeningPain } from "./scenes/S1OpeningPain";
import { S2FocusEarn } from "./scenes/S2FocusEarn";
import { S3PurposeMode } from "./scenes/S3PurposeMode";
import { S4DailyChallenges } from "./scenes/S4DailyChallenges";
import { S5VaultAndRewards } from "./scenes/S5VaultAndRewards";
import { S6Outro } from "./scenes/S6Outro";
import { SCENES } from "./theme";

export const SongshiPromo: React.FC = () => {
  return (
    <AbsoluteFill style={{ backgroundColor: "#F9F6ED" }}>
      <Audio src={staticFile("audio/narration_chixin.wav")} />

      <Sequence from={SCENES.S1.from} durationInFrames={SCENES.S1.duration}>
        <S1OpeningPain />
      </Sequence>
      <Sequence from={SCENES.S2.from} durationInFrames={SCENES.S2.duration}>
        <S2FocusEarn />
      </Sequence>
      <Sequence from={SCENES.S3.from} durationInFrames={SCENES.S3.duration}>
        <S3PurposeMode />
      </Sequence>
      <Sequence from={SCENES.S4.from} durationInFrames={SCENES.S4.duration}>
        <S4DailyChallenges />
      </Sequence>
      <Sequence from={SCENES.S5.from} durationInFrames={SCENES.S5.duration}>
        <S5VaultAndRewards />
      </Sequence>
      <Sequence from={SCENES.S6.from} durationInFrames={SCENES.S6.duration}>
        <S6Outro />
      </Sequence>
    </AbsoluteFill>
  );
};
