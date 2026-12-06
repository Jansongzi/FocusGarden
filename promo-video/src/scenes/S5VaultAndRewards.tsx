import React from "react";
import { AbsoluteFill, Sequence, interpolate, useCurrentFrame } from "remotion";
import { AtmosphereBg } from "../components/AtmosphereBg";
import { ChibiSticker } from "../components/ChibiSticker";
import { PhoneMockup } from "../components/PhoneMockup";
import { SceneFrame } from "../components/SceneFrame";
import { FeatureChip, SectionHeader } from "../components/SectionHeader";
import { CUES, FONT_FAMILY, PALETTES, SCENES, SUBTITLE_SAFE_BOTTOM } from "../theme";

const SHOP_GALLERY = [
  { label: "时光杂货铺", src: "screenshots/06_shop_shelf.png", dark: false, accent: "#5A8478" },
  { label: "春日柔粉", src: "screenshots/14_theme_sakura_boba.png", dark: false, accent: "#D67B96" },
  { label: "冰川极光", src: "screenshots/16_theme_aurora_moon.png", dark: true, accent: "#2AB3B5" },
  { label: "暖灯书房", src: "screenshots/17_theme_study_bonsai.png", dark: true, accent: "#D2953B" },
];

export const S5VaultAndRewards: React.FC = () => {
  const frame = useCurrentFrame();
  const sage = PALETTES.sage;
  const ind = PALETTES.indulgent;
  const lf = PALETTES.layflat;
  const shop = PALETTES.shop;

  const vaultUpF = CUES.s5VaultUp - SCENES.S5.from;
  const indulgentF = CUES.s5Indulgent - SCENES.S5.from;
  const doubleF = CUES.s5Double - SCENES.S5.from;
  const layFlatF = CUES.s5LayFlat - SCENES.S5.from;
  const shopF = CUES.s5Shop - SCENES.S5.from;

  const isBeatA = frame < indulgentF + 2;
  const isBeatB1 = frame >= indulgentF - 11 && frame < layFlatF + 2;
  const isBeatB2 = frame >= layFlatF - 11 && frame < shopF + 2;
  const isBeatC = frame >= shopF - 11;

  const beatB1In = interpolate(frame, [indulgentF - 11, indulgentF + 1], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const beatB2In = interpolate(frame, [layFlatF - 11, layFlatF + 1], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const beatCIn = interpolate(frame, [shopF - 11, shopF + 1], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

  const sweepProg = interpolate(frame, [layFlatF - 12, layFlatF + 14], [-25, 125], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const sweepAlpha = interpolate(frame, [layFlatF - 12, layFlatF, layFlatF + 14], [0, 0.9, 0], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

  return (
    <SceneFrame durationInFrames={SCENES.S5.duration}>
      {/* Beat A: 小猪储蓄罐 */}
      {isBeatA && (
        <AbsoluteFill>
          <AtmosphereBg bgTop={sage.bgTop} bgBottom={sage.bgBottom} accent={sage.accent} secondaryAccent={sage.deep} />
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
              eyebrow="时间储蓄罐 · 不会清零"
              title="没花完？存进小猪储蓄罐"
              subtitle="当天获取当天用；不过别担心，没花完可存进不会清零的储蓄罐。"
              accent={sage.deep}
              ink={sage.ink}
              muted={sage.muted}
              titleSize={62}
              maxWidth={860}
              delayFrames={4}
            />

            <div style={{ display: "flex", flexDirection: "column", gap: 14, maxWidth: 760 }}>
              <FeatureChip
                indexLabel="01"
                title="当天可用，没花完不用急"
                metric="随时存入不浪费"
                accent={sage.deep}
                ink={sage.ink}
                muted={sage.muted}
                active={frame < vaultUpF}
                delayFrames={24}
              />
              <FeatureChip
                indexLabel="02"
                title="通过自律最多可升级到 2 小时"
                metric="不会清零"
                accent={sage.deep}
                ink={sage.ink}
                muted={sage.muted}
                active={frame >= vaultUpF}
                delayFrames={Math.max(40, vaultUpF - 30)}
              />
            </div>

            <div style={{ marginTop: 4 }}>
              <ChibiSticker
                src="assets/chibi/chibi_clock_heart.png"
                size={265}
                delayFrames={16}
                caption="最多可升级到 2 小时！"
                captionColor={sage.deep}
                captionTextColor="#FFFFFF"
                captionPosition="right"
                glowColor="rgba(78, 117, 77, 0.34)"
              />
            </div>
          </div>

          <div style={{ paddingRight: 18 }}>
            <PhoneMockup
              src="screenshots/01_home_sage.png"
              height={825}
              rotateYDeg={-6}
              scale={interpolate(frame, [0, indulgentF], [1.0, 1.045], {
                extrapolateLeft: "clamp",
                extrapolateRight: "clamp",
              })}
              glowColor="rgba(78, 117, 77, 0.36)"
            />
          </div>
          </AbsoluteFill>
        </AbsoluteFill>
      )}

      {/* Beat B1: 放纵卡双倍时间 */}
      {isBeatB1 && (
        <AbsoluteFill style={{ opacity: beatB1In }}>
          <AtmosphereBg bgTop={ind.bgTop} bgBottom={ind.bgBottom} accent={ind.accent} secondaryAccent={ind.deep} />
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
          <div style={{ flex: 1, maxWidth: 880, display: "flex", flexDirection: "column", gap: 26 }}>
            <SectionHeader
              eyebrow="劳逸结合 · 放纵卡"
              title="达成自律目标，解锁放纵卡"
              subtitle="谁也不可能天天绷着一根弦，获取双倍时间吧！"
              accent={ind.accent}
              ink={ind.ink}
              muted={ind.muted}
              titleSize={64}
              maxWidth={860}
              delayFrames={indulgentF}
            />

            <div style={{ display: "flex", flexDirection: "column", gap: 14, maxWidth: 740 }}>
              <FeatureChip
                indexLabel="×2"
                title="拿放纵卡获取双倍时间"
                metric="自律 1 分钟得 2 分钟"
                accent={ind.accent}
                ink={ind.ink}
                muted={ind.muted}
                active={frame >= doubleF - 30}
                delayFrames={indulgentF + 16}
              />
            </div>

            <div style={{ marginTop: 4 }}>
              <ChibiSticker
                src="assets/chibi/chibi_cheer_jump.png"
                size={275}
                delayFrames={indulgentF + 6}
                caption="双倍时间啦！"
                captionColor={ind.accent}
                captionTextColor="#FFFFFF"
                captionPosition="right"
                glowColor="rgba(222, 122, 34, 0.34)"
              />
            </div>
          </div>

          <div style={{ paddingRight: 18 }}>
            <PhoneMockup
              src="screenshots/08_home_indulgent.png"
              height={825}
              rotateYDeg={-6}
              scale={interpolate(frame, [indulgentF, layFlatF], [1.0, 1.04], {
                extrapolateLeft: "clamp",
                extrapolateRight: "clamp",
              })}
              glowColor="rgba(222, 122, 34, 0.42)"
            />
          </div>
          </AbsoluteFill>
        </AbsoluteFill>
      )}

      {/* Beat B2: 躺平一天 + 真机紫色星尘 */}
      {isBeatB2 && (
        <AbsoluteFill style={{ opacity: beatB2In }}>
          <AtmosphereBg
            bgTop={lf.bgTop}
            bgBottom={lf.bgBottom}
            accent={lf.accent}
            secondaryAccent="#C4B5FD"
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
              gap: 64,
              fontFamily: FONT_FAMILY,
            }}
          >
          <div style={{ paddingLeft: 18 }}>
            {frame < layFlatF + 134 ? (
              <Sequence from={layFlatF - 4} layout="none">
                <PhoneMockup
                  videoSrc="clips/layflat_live.mp4"
                  height={825}
                  darkBezel={false}
                  rotateYDeg={6}
                  scale={interpolate(frame, [layFlatF, shopF], [1.0, 1.035], {
                    extrapolateLeft: "clamp",
                    extrapolateRight: "clamp",
                  })}
                  glowColor="rgba(156, 132, 255, 0.60)"
                />
              </Sequence>
            ) : (
              <PhoneMockup
                src="screenshots/09_home_layflat.png"
                height={825}
                darkBezel={false}
                rotateYDeg={6}
                scale={1.035}
                glowColor="rgba(156, 132, 255, 0.60)"
              />
            )}
          </div>

          <div style={{ flex: 1, maxWidth: 880, display: "flex", flexDirection: "column", gap: 26 }}>
            <SectionHeader
              eyebrow="安心休整 · 躺平模式"
              title="全天解除限制，躺平一天"
              subtitle="小猪储蓄罐安稳保留，轻松给自己放个假～"
              accent={lf.accent}
              ink={lf.ink}
              muted={lf.muted}
              dark
              titleSize={66}
              maxWidth={860}
              delayFrames={layFlatF}
            />

            <div style={{ display: "flex", flexDirection: "column", gap: 14, maxWidth: 740 }}>
              <FeatureChip
                indexLabel="✨"
                title="紫色星尘全天免限 · 轻松放假"
                metric="明日自动恢复"
                accent={lf.accent}
                ink={lf.ink}
                muted={lf.muted}
                dark
                active
                delayFrames={layFlatF + 8}
              />
            </div>

            <div style={{ marginTop: 4 }}>
              <ChibiSticker
                src="assets/chibi/chibi_sleepy_calm.png"
                size={270}
                delayFrames={layFlatF + 6}
                caption="轻松放个假～"
                captionColor="#6D4EE8"
                captionTextColor="#FFFFFF"
                captionPosition="right"
                glowColor="rgba(156, 132, 255, 0.45)"
              />
            </div>
          </div>
          </AbsoluteFill>
        </AbsoluteFill>
      )}

      {/* Beat C: 时间商店换喜欢的主题和造型 */}
      {isBeatC && (
        <AbsoluteFill style={{ opacity: beatCIn }}>
          <AtmosphereBg bgTop={shop.bgTop} bgBottom={shop.bgBottom} accent={shop.accent} secondaryAccent="#D99C28" awning />
          <AbsoluteFill
            style={{
              padding: `48px 72px ${SUBTITLE_SAFE_BOTTOM}px 72px`,
              display: "flex",
              flexDirection: "column",
              alignItems: "center",
              justifyContent: "space-between",
              fontFamily: FONT_FAMILY,
            }}
          >
          <div style={{ textAlign: "center" }}>
            <span
              style={{
                display: "inline-block",
                padding: "9px 22px",
                borderRadius: 999,
                backgroundColor: "rgba(255,255,255,0.92)",
                border: `1.5px solid ${shop.accent}48`,
                fontSize: 22,
                fontWeight: 800,
                color: shop.accent,
                marginBottom: 10,
              }}
            >
              时间商店 · LITTLE TIME STORE
            </span>
            <h2 style={{ margin: 0, fontSize: 60, fontWeight: 800, color: shop.ink }}>
              时间商店还能换喜欢的主题和造型
            </h2>
          </div>

          <div
            style={{
              display: "flex",
              flexDirection: "row",
              alignItems: "flex-end",
              justifyContent: "center",
              gap: 32,
              width: "100%",
            }}
          >
            {SHOP_GALLERY.map((item, idx) => (
              <div
                key={item.label}
                style={{
                  display: "flex",
                  flexDirection: "column",
                  alignItems: "center",
                  gap: 12,
                }}
              >
                <PhoneMockup
                  src={item.src}
                  height={625}
                  darkBezel={!item.dark}
                  floatPhase={idx * 0.9}
                  glowColor={`${item.accent}44`}
                />
                <span
                  style={{
                    padding: "8px 22px",
                    borderRadius: 999,
                    backgroundColor: item.dark ? "#1B212C" : "#FFFFFF",
                    color: item.dark ? "#FFFFFF" : shop.ink,
                    border: `1.5px solid ${item.accent}44`,
                    fontSize: 22,
                    fontWeight: 800,
                    boxShadow: "0 10px 22px rgba(25, 22, 18, 0.08)",
                  }}
                >
                  {item.label}
                </span>
              </div>
            ))}
          </div>

          <div style={{ position: "absolute", right: 34, bottom: 54 }}>
            <ChibiSticker
              src="assets/chibi/chibi_sparkle_pray.png"
              size={225}
              delayFrames={shopF}
              caption="换个好心情！"
              captionColor="#5A8478"
              captionTextColor="#FFFFFF"
              captionPosition="top"
              glowColor="rgba(90, 132, 120, 0.35)"
            />
          </div>
          </AbsoluteFill>
        </AbsoluteFill>
      )}

      {sweepAlpha > 0 && (
        <div
          style={{
            position: "absolute",
            top: -100,
            bottom: -100,
            left: `${sweepProg}%`,
            width: "34%",
            background: "linear-gradient(90deg, transparent, rgba(131,104,238,0.88), transparent)",
            filter: "blur(36px)",
            opacity: sweepAlpha,
            pointerEvents: "none",
          }}
        />
      )}
    </SceneFrame>
  );
};
