import React from "react";
import { AbsoluteFill, Sequence, interpolate, useCurrentFrame } from "remotion";
import { AtmosphereBg } from "../components/AtmosphereBg";
import { ChibiSticker } from "../components/ChibiSticker";
import { PhoneMockup } from "../components/PhoneMockup";
import { SceneFrame } from "../components/SceneFrame";
import { FeatureChip, SectionHeader } from "../components/SectionHeader";
import { CUES, FONT_FAMILY, PALETTES, SCENES, SUBTITLE_SAFE_BOTTOM } from "../theme";

export const S4DailyChallenges: React.FC = () => {
  const frame = useCurrentFrame();
  const sleep = PALETTES.sleep;
  const blue = PALETTES.blue;

  const sleepF = CUES.s4Sleep - SCENES.S4.from;
  const moreF = CUES.s4More - SCENES.S4.from;
  const todosF = CUES.s4Todos - SCENES.S4.from;
  const claimF = CUES.s4Claim - SCENES.S4.from;
  const futureF = CUES.s4Future - SCENES.S4.from;

  const isBeatA = frame < sleepF + 2;
  const isBeatB = frame >= sleepF - 11 && frame < moreF + 2;
  const isBeatC = frame >= moreF - 11;

  const beatBIn = interpolate(frame, [sleepF - 11, sleepF + 1], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const beatCIn = interpolate(frame, [moreF - 11, moreF + 1], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

  const beatCTodos = frame >= todosF;
  const beatCFuture = frame >= futureF;
  // Align 240-frame redeem_claim.mp4 so button tap (~75f in) lands on claimF ("一键到账") without hitting EOF
  const claimSeqFrom = Math.max(moreF, claimF - 75, SCENES.S4.duration - 236);

  return (
    <SceneFrame durationInFrames={SCENES.S4.duration}>
      {/* Beat A: 早起挑战 */}
      {isBeatA && (
        <AbsoluteFill>
          <AtmosphereBg bgTop="#FFF9EF" bgBottom="#FBEFD9" accent="#D98218" secondaryAccent="#E7A23A" />
          <AbsoluteFill
            style={{
              padding: `48px 104px ${SUBTITLE_SAFE_BOTTOM}px 104px`,
              display: "flex",
              flexDirection: "row",
              alignItems: "center",
              justifyContent: "space-between",
              gap: 56,
              fontFamily: FONT_FAMILY,
            }}
          >
          <div style={{ flex: 1, maxWidth: 880, display: "flex", flexDirection: "column", gap: 24 }}>
            <SectionHeader
              eyebrow="可选习惯 · 早起挑战"
              title="想养成早起？开启早起挑战"
              subtitle="醒来走几步或扫码确认清醒，才算完成任务。"
              accent="#D98218"
              ink="#2D1D06"
              muted="#7A5A2B"
              titleSize={64}
              maxWidth={860}
              delayFrames={4}
            />

            <div style={{ display: "flex", flexDirection: "column", gap: 14, maxWidth: 740 }}>
              <FeatureChip
                indexLabel="✓"
                title="走几步 / 扫码确认清醒"
                metric="防按掉再睡"
                accent="#D98218"
                ink="#2D1D06"
                muted="#7A5A2B"
                active={frame < sleepF * 0.55}
                delayFrames={16}
              />
              <FeatureChip
                indexLabel="+"
                title="完成任务获取可用时长"
                metric="可选开启"
                accent="#D98218"
                ink="#2D1D06"
                muted="#7A5A2B"
                active={frame >= sleepF * 0.55}
                delayFrames={Math.round(sleepF * 0.45)}
              />
            </div>

            <div style={{ marginTop: 4 }}>
              <ChibiSticker
                src="assets/chibi/chibi_hug_clock.png"
                size={265}
                delayFrames={10}
                caption="清醒才完成任务哦～"
                captionColor="#D98218"
                captionTextColor="#FFFFFF"
                captionPosition="right"
                glowColor="rgba(217, 130, 24, 0.30)"
              />
            </div>
          </div>

          <div style={{ paddingRight: 18 }}>
            <PhoneMockup
              src="screenshots/04_early_wake.png"
              height={825}
              tiltDeg={2}
              rotateYDeg={-6}
              scale={interpolate(frame, [0, sleepF], [1.0, 1.04], {
                extrapolateLeft: "clamp",
                extrapolateRight: "clamp",
              })}
              glowColor="rgba(217, 130, 24, 0.34)"
            />
          </div>
          </AbsoluteFill>
        </AbsoluteFill>
      )}

      {/* Beat B: 早睡挑战 */}
      {isBeatB && (
        <AbsoluteFill style={{ opacity: beatBIn }}>
          <AtmosphereBg
            bgTop={sleep.bgTop}
            bgBottom={sleep.bgBottom}
            accent={sleep.accent}
            secondaryAccent="#6366F1"
            dark
            stardust
          />
          <AbsoluteFill
            style={{
              padding: `48px 104px ${SUBTITLE_SAFE_BOTTOM}px 104px`,
              display: "flex",
              flexDirection: "row",
              alignItems: "center",
              justifyContent: "space-between",
              gap: 56,
              fontFamily: FONT_FAMILY,
            }}
          >
          <div style={{ flex: 1, maxWidth: 880, display: "flex", flexDirection: "column", gap: 24 }}>
            <SectionHeader
              eyebrow="可选习惯 · 早睡挑战"
              title="想改掉熬夜？试试早睡挑战"
              subtitle="到点锁机，打卡完成获取第二天的可用时长。"
              accent={sleep.accent}
              ink={sleep.ink}
              muted={sleep.muted}
              dark
              titleSize={64}
              maxWidth={860}
              delayFrames={sleepF}
            />

            <div style={{ display: "flex", flexDirection: "column", gap: 14, maxWidth: 740 }}>
              <FeatureChip
                indexLabel="🌙"
                title="到点全屏锁机守护睡眠"
                metric="可选开启"
                accent={sleep.accent}
                ink={sleep.ink}
                muted={sleep.muted}
                dark
                active={frame < sleepF + Math.round((moreF - sleepF) * 0.5)}
                delayFrames={sleepF + 14}
              />
              <FeatureChip
                indexLabel="☀️"
                title="打卡完成获取第二天可用时长"
                metric="养成规律作息"
                accent="#6366F1"
                ink={sleep.ink}
                muted={sleep.muted}
                dark
                active={frame >= sleepF + Math.round((moreF - sleepF) * 0.5)}
                delayFrames={sleepF + Math.round((moreF - sleepF) * 0.4)}
              />
            </div>

            <div style={{ marginTop: 4 }}>
              <ChibiSticker
                src="assets/chibi/chibi_sleepy_calm.png"
                size={265}
                delayFrames={sleepF + 8}
                caption="晚安好梦～"
                captionColor="rgba(30, 48, 86, 0.94)"
                captionTextColor="#E2F2FF"
                captionPosition="right"
                glowColor="rgba(56, 189, 248, 0.34)"
              />
            </div>
          </div>

          <div style={{ paddingRight: 18 }}>
            <PhoneMockup
              src="screenshots/12_sleep_lock.png"
              height={825}
              darkBezel={false}
              tiltDeg={-2}
              rotateYDeg={-6}
              scale={interpolate(frame, [sleepF, moreF], [1.0, 1.04], {
                extrapolateLeft: "clamp",
                extrapolateRight: "clamp",
              })}
              glowColor="rgba(56, 189, 248, 0.42)"
            />
          </div>
          </AbsoluteFill>
        </AbsoluteFill>
      )}

      {/* Beat C: 区域打卡、待办、走路计步 & 欢迎提意见 */}
      {isBeatC && (
        <AbsoluteFill style={{ opacity: beatCIn }}>
          <AtmosphereBg bgTop={blue.bgTop} bgBottom={blue.bgBottom} accent={blue.accent} secondaryAccent="#0E9AA7" />
          <AbsoluteFill
            style={{
              padding: `46px 86px ${SUBTITLE_SAFE_BOTTOM}px 86px`,
              display: "flex",
              flexDirection: "row",
              alignItems: "center",
              justifyContent: "space-between",
              gap: 44,
              fontFamily: FONT_FAMILY,
            }}
          >
          <div style={{ flex: 1, maxWidth: 830, display: "flex", flexDirection: "column", gap: 20 }}>
            <SectionHeader
              eyebrow="更多正向行为 · 一键到账"
              title="这些正向行为，都能换时长"
              subtitle="以后还会加更多挑战哦，欢迎大家提供意见！"
              accent={blue.accent}
              ink={blue.ink}
              muted={blue.muted}
              titleSize={62}
              maxWidth={820}
              delayFrames={moreF}
            />

            <div style={{ display: "flex", flexDirection: "column", gap: 14, maxWidth: 740 }}>
              <FeatureChip
                indexLabel="📍"
                title="区域打卡"
                metric="到达设定地点兑换"
                accent="#0E8A8C"
                ink={blue.ink}
                muted={blue.muted}
                active={!beatCTodos}
                delayFrames={moreF + 4}
              />
              <FeatureChip
                indexLabel="✓"
                title="待办清单 · 走路计步"
                metric="一键到账"
                accent={blue.accent}
                ink={blue.ink}
                muted={blue.muted}
                active={beatCTodos && !beatCFuture}
                delayFrames={todosF - 6}
              />
              <FeatureChip
                indexLabel="💡"
                title="以后还会加更多挑战哦"
                metric="欢迎提供意见"
                accent="#6366F1"
                ink={blue.ink}
                muted={blue.muted}
                active={beatCFuture}
                delayFrames={futureF - 10}
              />
            </div>

            <div style={{ marginTop: 4 }}>
              <ChibiSticker
                src="assets/chibi/chibi_cheer_star.png"
                size={245}
                delayFrames={moreF + 6}
                caption={beatCFuture ? "欢迎大家提供意见！" : "一键到账！"}
                captionColor="#1A6BFF"
                captionTextColor="#FFFFFF"
                captionPosition="right"
                glowColor="rgba(26, 107, 255, 0.28)"
              />
            </div>
          </div>

          <div style={{ display: "flex", flexDirection: "row", alignItems: "flex-end", gap: 30 }}>
            <div style={{ display: "flex", flexDirection: "column", alignItems: "center", gap: 12 }}>
              <PhoneMockup
                src={beatCTodos ? "screenshots/21_redeem_todos_steps.png" : "screenshots/05_area_checkin.png"}
                height={745}
                tiltDeg={-1.5}
                scale={1.0}
                glowColor="rgba(14, 138, 140, 0.34)"
              />
              <span
                style={{
                  padding: "10px 24px",
                  borderRadius: 999,
                  backgroundColor: "rgba(255,255,255,0.92)",
                  fontSize: 23,
                  fontWeight: 800,
                  color: blue.ink,
                }}
              >
                {beatCTodos ? "待办与走路计步" : "指定区域定位打卡"}
              </span>
            </div>

            <div style={{ display: "flex", flexDirection: "column", alignItems: "center", gap: 12 }}>
              {frame < claimSeqFrom ? (
                <PhoneMockup
                  src="screenshots/03_redeem_light.png"
                  height={745}
                  tiltDeg={1.5}
                  scale={1.03}
                  glowColor="rgba(26, 107, 255, 0.38)"
                />
              ) : (
                <Sequence from={claimSeqFrom} layout="none">
                  <PhoneMockup
                    videoSrc="clips/redeem_claim.mp4"
                    height={745}
                    tiltDeg={1.5}
                    scale={1.03}
                    glowColor="rgba(26, 107, 255, 0.42)"
                  />
                </Sequence>
              )}
              <span
                style={{
                  padding: "10px 24px",
                  borderRadius: 999,
                  backgroundColor: blue.accent,
                  fontSize: 23,
                  fontWeight: 800,
                  color: "#FFFFFF",
                  boxShadow: "0 10px 24px rgba(26, 107, 255, 0.32)",
                }}
              >
                点一下一键到账
              </span>
            </div>
          </div>
          </AbsoluteFill>
        </AbsoluteFill>
      )}
    </SceneFrame>
  );
};
