import React from "react";
import { AbsoluteFill, interpolate, spring, useCurrentFrame, useVideoConfig } from "remotion";
import { BilibiliBadge, DouyinBadge } from "../components/AppBrandBadges";
import { AtmosphereBg } from "../components/AtmosphereBg";
import { ChibiSticker } from "../components/ChibiSticker";
import { PhoneMockup } from "../components/PhoneMockup";
import { SceneFrame } from "../components/SceneFrame";
import { SectionHeader } from "../components/SectionHeader";
import { CUES, FONT_FAMILY, PALETTES, SCENES, SUBTITLE_SAFE_BOTTOM } from "../theme";

export const S2FocusEarn: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const p = PALETTES.blue;

  const douyinF = Math.max(20, CUES.s2Douyin - SCENES.S2.from);
  const studyF = Math.max(douyinF + 24, CUES.s2Study - SCENES.S2.from);
  const isStudyPhase = frame >= studyF;

  const flowSpring = spring({
    frame: Math.max(0, frame - 8),
    fps,
    config: { damping: 14, stiffness: 130 },
  });

  const leftActive = !isStudyPhase;
  const rightActive = isStudyPhase;

  return (
    <SceneFrame durationInFrames={SCENES.S2.duration}>
      <AtmosphereBg bgTop={p.bgTop} bgBottom={p.bgBottom} accent={p.accent} secondaryAccent="#4E754D" />

      <AbsoluteFill
        style={{
          padding: `46px 86px ${SUBTITLE_SAFE_BOTTOM}px 86px`,
          display: "flex",
          flexDirection: "row",
          alignItems: "center",
          justifyContent: "space-between",
          gap: 42,
          fontFamily: FONT_FAMILY,
        }}
      >
        <div style={{ flex: 1, maxWidth: 830, display: "flex", flexDirection: "column", gap: 22 }}>
          <SectionHeader
            eyebrow="学习兑换 · 自律模式与学习应用"
            title="开启自律锁机，专注赚时长"
            subtitle="专注时间或学习软件，都能兑换限制应用的可用时间"
            accent={p.accent}
            ink={p.ink}
            muted={p.muted}
            titleSize={62}
            maxWidth={820}
          />

          {/* Conversion Card with Douyin & Bilibili Badges popping right on cue */}
          <div
            style={{
              display: "flex",
              flexDirection: "row",
              alignItems: "center",
              justifyContent: "space-between",
              padding: "22px 28px",
              borderRadius: 28,
              backgroundColor: "rgba(255,255,255,0.92)",
              border: "1.5px solid rgba(26,107,255,0.18)",
              boxShadow: "0 18px 42px rgba(18, 40, 82, 0.10)",
              opacity: flowSpring,
              transform: `translateY(${interpolate(flowSpring, [0, 1], [18, 0])}px)`,
              maxWidth: 780,
            }}
          >
            <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
              <span
                style={{
                  display: "inline-block",
                  padding: "10px 20px",
                  borderRadius: 16,
                  backgroundColor: !isStudyPhase ? "#4E754D" : "#E8EEF8",
                  color: !isStudyPhase ? "#FFFFFF" : p.ink,
                  fontSize: 24,
                  fontWeight: 800,
                }}
              >
                🔒 开启自律模式锁住手机
              </span>
              <span
                style={{
                  display: "inline-block",
                  padding: "10px 20px",
                  borderRadius: 16,
                  backgroundColor: isStudyPhase ? p.accent : "#E8EEF8",
                  color: isStudyPhase ? "#FFFFFF" : p.ink,
                  fontSize: 24,
                  fontWeight: 800,
                }}
              >
                📚 背单词 / 网课等学习软件
              </span>
            </div>

            <div
              style={{
                display: "flex",
                flexDirection: "column",
                alignItems: "center",
                gap: 4,
                padding: "0 10px",
              }}
            >
              <span style={{ fontSize: 34, fontWeight: 900, color: p.accent }}>→</span>
              <span
                style={{
                  padding: "4px 12px",
                  borderRadius: 999,
                  backgroundColor: "#FFF5DB",
                  border: "1px solid #F3C65F",
                  color: "#9A6208",
                  fontSize: 18,
                  fontWeight: 800,
                }}
              >
                +可用时间
              </span>
            </div>

            <div style={{ display: "flex", alignItems: "center", gap: 22 }}>
              <DouyinBadge size={82} delayFrames={douyinF - 20} />
              <BilibiliBadge size={82} delayFrames={douyinF - 8} />
            </div>
          </div>

          <div style={{ display: "flex", alignItems: "center", marginTop: 4 }}>
            <ChibiSticker
              key={isStudyPhase ? "book" : "read"}
              src={isStudyPhase ? "assets/chibi/chibi_book_idea.png" : "assets/chibi/chibi_reading.png"}
              size={245}
              caption={isStudyPhase ? "背单词、网课都能换！" : "专注时间变娱乐时长！"}
              captionColor="#FFFFFF"
              captionTextColor={p.ink}
              captionPosition="right"
              glowColor="rgba(26, 107, 255, 0.25)"
            />
          </div>
        </div>

        {/* Dual large phones */}
        <div style={{ display: "flex", flexDirection: "row", alignItems: "flex-end", gap: 34 }}>
          <div
            style={{
              display: "flex",
              flexDirection: "column",
              alignItems: "center",
              gap: 14,
              opacity: leftActive ? 1 : 0.72,
            }}
          >
            <PhoneMockup
              src="screenshots/19_focus_timer.png"
              height={745}
              tiltDeg={-1.5}
              scale={leftActive ? 1.04 : 0.96}
              glowColor={leftActive ? "rgba(78, 117, 77, 0.42)" : undefined}
            />
            <span
              style={{
                padding: "10px 24px",
                borderRadius: 999,
                backgroundColor: leftActive ? "#4E754D" : "rgba(255,255,255,0.92)",
                color: leftActive ? "#FFFFFF" : p.ink,
                fontSize: 24,
                fontWeight: 800,
                boxShadow: "0 10px 24px rgba(15,28,46,0.10)",
              }}
            >
              自律模式锁屏计时
            </span>
          </div>

          <div
            style={{
              display: "flex",
              flexDirection: "column",
              alignItems: "center",
              gap: 14,
              opacity: rightActive ? 1 : 0.72,
            }}
          >
            <PhoneMockup
              src="screenshots/03_redeem_light.png"
              height={745}
              tiltDeg={1.5}
              scale={rightActive ? 1.04 : 0.96}
              glowColor={rightActive ? "rgba(26, 107, 255, 0.42)" : undefined}
            />
            <span
              style={{
                padding: "10px 24px",
                borderRadius: 999,
                backgroundColor: rightActive ? p.accent : "rgba(255,255,255,0.92)",
                color: rightActive ? "#FFFFFF" : p.ink,
                fontSize: 24,
                fontWeight: 800,
                boxShadow: "0 10px 24px rgba(15,28,46,0.10)",
              }}
            >
              学习应用兑换时长
            </span>
          </div>
        </div>
      </AbsoluteFill>
    </SceneFrame>
  );
};
