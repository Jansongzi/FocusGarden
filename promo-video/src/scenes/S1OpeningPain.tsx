import React from "react";
import {
  AbsoluteFill,
  Img,
  interpolate,
  spring,
  staticFile,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";
import { AtmosphereBg } from "../components/AtmosphereBg";
import { ChibiSticker } from "../components/ChibiSticker";
import { PhoneMockup } from "../components/PhoneMockup";
import { SceneFrame } from "../components/SceneFrame";
import { FeatureChip, SectionHeader } from "../components/SectionHeader";
import { CUES, FONT_FAMILY, PALETTES, SCENES, SUBTITLE_SAFE_BOTTOM } from "../theme";

export const S1OpeningPain: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const p = PALETTES.sage;

  // Exact local frame cues relative to SCENES.S1.from (0)
  const hookF = CUES.hook;
  const pain1F = CUES.pain1;
  const pain2F = CUES.pain2;
  const pain3F = CUES.pain3;
  const devIntroF = CUES.devIntro;
  const inSongshiF = CUES.inSongshi;
  const lockOnEmptyF = CUES.lockOnEmpty;
  const earnBackF = CUES.earnBack;
  const solidPlayF = CUES.solidPlay;

  const isPhaseA = frame < hookF + 2;
  const isPhaseB = frame >= hookF - 11 && frame < devIntroF + 2;
  const isPhaseC = frame >= devIntroF - 11;

  const pBIn = interpolate(frame, [hookF - 11, hookF + 1], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const pCIn = interpolate(frame, [devIntroF - 11, devIntroF + 1], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

  // Reacting chibi inside Phase B matched to exact voiceover beats
  let painChibiSrc = "assets/chibi/chibi_panic.png";
  let painBubble = "糟糕，又两点啦！";
  let activePainIdx = -1;
  if (frame >= pain1F && frame < pain2F) {
    painChibiSrc = "assets/chibi/chibi_confused.png";
    painBubble = "手一滑就跳过限额…";
    activePainIdx = 0;
  } else if (frame >= pain2F && frame < pain3F) {
    painChibiSrc = "assets/chibi/chibi_stomp_angry.png";
    painBubble = "憋久了气得卸载！";
    activePainIdx = 1;
  } else if (frame >= pain3F) {
    painChibiSrc = "assets/chibi/chibi_cry_sigh.png";
    painBubble = "心痒根本管不住…";
    activePainIdx = 2;
  }

  const blockScale = interpolate(frame, [hookF, devIntroF], [1.0, 1.04], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const homeScale = interpolate(frame, [devIntroF, SCENES.S1.duration], [1.0, 1.045], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const activeSolIdx = frame < earnBackF ? 0 : frame < solidPlayF ? 1 : 2;
  const logoSpring = spring({ frame, fps, config: { damping: 14, stiffness: 140 } });

  const PAIN_CHIPS = [
    {
      idx: "01",
      title: "手机自带限额，手一滑就跳过",
      metric: "点完接着刷",
      accent: "#DC4C3E",
      showAt: pain1F,
    },
    {
      idx: "02",
      title: "强制锁机憋久了，气得直接卸载",
      metric: "越忍越难受",
      accent: "#D97706",
      showAt: pain2F,
    },
    {
      idx: "03",
      title: "纯打卡呢，心痒起来管不住",
      metric: "缺少强约束",
      accent: "#6366F1",
      showAt: pain3F,
    },
  ];

  const SOLUTION_CHIPS = [
    { idx: "01", title: "消耗完时间就锁起来", metric: "不留跳过空子", delay: lockOnEmptyF },
    { idx: "02", title: "去学一会儿又能攒回来", metric: "靠自律挣时间", delay: earnBackF },
    { idx: "03", title: "玩得特别踏实", metric: "不内耗 · 不焦虑", delay: solidPlayF },
  ];

  return (
    <SceneFrame durationInFrames={SCENES.S1.duration} fadeInFrames={0}>
      {/* Phase A: 招呼与提问 */}
      {isPhaseA && (
        <AbsoluteFill>
          <AtmosphereBg bgTop={p.bgTop} bgBottom={p.bgBottom} accent={p.accent} secondaryAccent="#1A6BFF" />
          <AbsoluteFill
            style={{
              padding: `48px 100px ${SUBTITLE_SAFE_BOTTOM}px 100px`,
              display: "flex",
              flexDirection: "column",
              alignItems: "center",
              justifyContent: "center",
              gap: 20,
              fontFamily: FONT_FAMILY,
            }}
          >
            <div style={{ display: "flex", alignItems: "center", gap: 38 }}>
              <ChibiSticker
                src="assets/chibi/chibi_wave.png"
                size={370}
                glowColor="rgba(127, 164, 123, 0.35)"
              />
              <div
                style={{
                  width: 140,
                  height: 140,
                  borderRadius: 34,
                  overflow: "hidden",
                  border: "4px solid #FFFFFF",
                  boxShadow: "0 20px 44px rgba(45, 78, 45, 0.20)",
                  backgroundColor: "#FFFFFF",
                  transform: `scale(${logoSpring})`,
                }}
              >
                <Img
                  src={staticFile("assets/ic_focus.png")}
                  style={{ width: "100%", height: "100%", objectFit: "cover" }}
                />
              </div>
            </div>
            <h1
              style={{
                margin: 0,
                fontSize: 82,
                fontWeight: 800,
                color: p.ink,
                letterSpacing: "0.02em",
              }}
            >
              哈喽大家好呀～
            </h1>
            <p style={{ margin: 0, fontSize: 38, fontWeight: 700, color: p.deep }}>
              不知道大家平时是否有这样的烦恼呢？
            </p>
          </AbsoluteFill>
        </AbsoluteFill>
      )}

      {/* Phase B: 刷短视频熬夜 & 三大痛点 */}
      {isPhaseB && (
        <AbsoluteFill style={{ opacity: pBIn }}>
          <AtmosphereBg bgTop="#FBF6EC" bgBottom="#F5EBD8" accent="#DE7A22" secondaryAccent="#1A6BFF" />
          <AbsoluteFill
            style={{
              padding: `48px 96px ${SUBTITLE_SAFE_BOTTOM}px 96px`,
              display: "flex",
              flexDirection: "row",
              alignItems: "center",
              justifyContent: "space-between",
              gap: 54,
              fontFamily: FONT_FAMILY,
            }}
          >
            <div style={{ flex: 1, maxWidth: 960, display: "flex", flexDirection: "column", gap: 22 }}>
              <SectionHeader
                eyebrow="真实痛点 · 越憋越难坚持"
                title="本来只想刷 5 分钟……"
                subtitle="结果一抬头，就凌晨两点啦？"
                accent="#DC4C3E"
                ink={p.ink}
                muted={p.muted}
                titleSize={66}
                maxWidth={940}
                delayFrames={hookF}
              />

              <div style={{ display: "flex", flexDirection: "column", gap: 14, maxWidth: 780 }}>
                {PAIN_CHIPS.map((item, idx) => (
                  <FeatureChip
                    key={item.idx}
                    indexLabel={item.idx}
                    title={item.title}
                    metric={item.metric}
                    accent={item.accent}
                    ink={p.ink}
                    muted={p.muted}
                    active={activePainIdx === idx}
                    delayFrames={item.showAt}
                  />
                ))}
              </div>

              <div style={{ marginTop: 4, display: "flex", alignItems: "center" }}>
                <ChibiSticker
                  key={painChibiSrc}
                  src={painChibiSrc}
                  size={250}
                  caption={painBubble}
                  captionColor="#FFFFFF"
                  captionTextColor="#2B2620"
                  captionPosition="right"
                  glowColor="rgba(222, 122, 34, 0.25)"
                />
              </div>
            </div>

            <div style={{ paddingRight: 18 }}>
              <PhoneMockup
                src="screenshots/18_block_screen.png"
                height={810}
                tiltDeg={2.5}
                rotateYDeg={-7}
                scale={blockScale}
                glowColor="rgba(78, 117, 77, 0.30)"
              />
            </div>
          </AbsoluteFill>
        </AbsoluteFill>
      )}

      {/* Phase C: 开发者破题 · 松时 */}
      {isPhaseC && (
        <AbsoluteFill style={{ opacity: pCIn }}>
          <AtmosphereBg bgTop={p.bgTop} bgBottom={p.bgBottom} accent={p.accent} secondaryAccent="#1A6BFF" />
          <AbsoluteFill
            style={{
              padding: `48px 96px ${SUBTITLE_SAFE_BOTTOM}px 96px`,
              display: "flex",
              flexDirection: "row",
              alignItems: "center",
              justifyContent: "space-between",
              gap: 54,
              fontFamily: FONT_FAMILY,
            }}
          >
            <div style={{ flex: 1, maxWidth: 960, display: "flex", flexDirection: "column", gap: 22 }}>
              <div style={{ display: "flex", alignItems: "center", gap: 20 }}>
                <div
                  style={{
                    width: 96,
                    height: 96,
                    borderRadius: 24,
                    overflow: "hidden",
                    border: "3px solid #FFFFFF",
                    boxShadow: "0 14px 30px rgba(45, 78, 45, 0.20)",
                    backgroundColor: "#FFFFFF",
                  }}
                >
                  <Img
                    src={staticFile("assets/ic_focus.png")}
                    style={{ width: "100%", height: "100%", objectFit: "cover" }}
                  />
                </div>
                <span
                  style={{
                    padding: "10px 22px",
                    borderRadius: 999,
                    backgroundColor: "rgba(255,255,255,0.92)",
                    border: `1.5px solid ${p.accent}55`,
                    fontSize: 22,
                    fontWeight: 800,
                    color: p.deep,
                  }}
                >
                  通过正向行为获取娱乐时间 · 松时
                </span>
              </div>

              <h1
                style={{
                  margin: 0,
                  fontSize: 70,
                  lineHeight: 1.14,
                  fontWeight: 800,
                  color: p.ink,
                  letterSpacing: "-0.02em",
                }}
              >
                {frame < inSongshiF ? "通过正向行为，获取娱乐时长" : "刷手机的时间，靠自律挣！"}
              </h1>

              <div style={{ display: "flex", flexDirection: "column", gap: 14, maxWidth: 760 }}>
                {SOLUTION_CHIPS.map((item, idx) => (
                  <FeatureChip
                    key={item.idx}
                    indexLabel={item.idx}
                    title={item.title}
                    metric={item.metric}
                    accent={p.deep}
                    ink={p.ink}
                    muted={p.muted}
                    active={frame >= lockOnEmptyF && activeSolIdx === idx}
                    delayFrames={item.delay}
                  />
                ))}
              </div>

              <div style={{ marginTop: 4 }}>
                <ChibiSticker
                  src="assets/chibi/chibi_bulb_happy.png"
                  size={255}
                  delayFrames={devIntroF + 4}
                  caption={frame < inSongshiF ? "所以我做了「松时」！" : "玩得特别踏实！"}
                  captionColor="#4E754D"
                  captionTextColor="#FFFFFF"
                  captionPosition="right"
                  glowColor="rgba(127, 164, 123, 0.35)"
                />
              </div>
            </div>

            <div style={{ paddingRight: 18 }}>
              <PhoneMockup
                src="screenshots/01_home_sage.png"
                height={820}
                tiltDeg={-2}
                rotateYDeg={-6}
                scale={homeScale}
                glowColor="rgba(78, 117, 77, 0.36)"
              />
            </div>
          </AbsoluteFill>
        </AbsoluteFill>
      )}
    </SceneFrame>
  );
};
