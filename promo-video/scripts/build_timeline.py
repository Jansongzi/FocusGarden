#!/usr/bin/env python3
"""Build frame-accurate timeline.ts and SRT subtitles from narration_chixin_timestamps.json."""

import json
import math
from pathlib import Path

FPS = 30
OVERLAP_FRAMES = 12

ROOT = Path(__file__).resolve().parent.parent
TS_JSON = ROOT / "public" / "audio" / "narration_chixin_timestamps.json"
OUT_TS = ROOT / "src" / "timeline.ts"
OUT_SRT = ROOT / "out" / "songshi-promo-16x9.srt"

# Monotonically ordered spoken cues
ANCHOR_SPEC = [
    ("hook", "本来只想刷"),
    ("pain1", "手机自带"),
    ("pain2", "强制锁机"),
    ("pain3", "纯打卡"),
    ("devIntro", "所以我开发"),
    ("inSongshi", "在松时里"),
    ("lockOnEmpty", "消耗完"),
    ("earnBack", "去学一会儿"),
    ("solidPlay", "玩得特别踏实"),
    ("s2Start", "学习时"),
    ("s2Douyin", "获取限制应用"),
    ("s2Study", "用背单词"),
    ("s3Start", "想去"),
    ("s3Activate", "开启目的模式"),
    ("s4Start", "想养成早起"),
    ("s4Sleep", "想改掉熬夜"),
    ("s4More", "还有区域打卡"),
    ("s4Todos", "待办"),
    ("s4Claim", "一键到账"),
    ("s4Future", "以后还会加"),
    ("s5Start", "当天获取"),
    ("s5VaultUp", "通过自律最多"),
    ("s5Indulgent", "不过嘛"),
    ("s5Double", "放纵卡"),
    ("s5LayFlat", "甚至干脆"),
    ("s5Shop", "时间商店"),
    ("s6Start", "来试试"),
    ("s6Slogan", "把自律存成时间"),
]


def format_srt_ts(sec: float) -> str:
    ms_total = max(0, int(round(sec * 1000)))
    h = ms_total // 3_600_000
    m = (ms_total % 3_600_000) // 60_000
    s = (ms_total % 60_000) // 1000
    ms = ms_total % 1000
    return f"{h:02d}:{m:02d}:{s:02d},{ms:03d}"


def build_srt(tokens: list[dict]) -> list[tuple[float, float, str]]:
    """Group word_timestamps into clean sentence-level SRT cues."""
    major_punc = set("？。；！")
    soft_punc = set("，、：")
    cues = []
    cur_text = ""
    cur_start = None
    cur_end = None

    for t in tokens:
        w = t["word"]
        ts = float(t["start"])
        te = float(t["end"])
        if cur_start is None:
            cur_start = ts
        cur_text += w
        if w not in major_punc and w not in soft_punc:
            cur_end = te

        stripped = cur_text.strip()
        is_major = w in major_punc
        is_soft_long = (w in soft_punc and len(stripped) >= 18)
        if (is_major or is_soft_long) and stripped:
            clean = stripped.rstrip("，。；！？、：——「」")
            if clean:
                # Preserve internal quotes/punctuation cleanly, strip only trailing comma
                out_line = stripped[:-1] if stripped[-1] in "，；、" else stripped
                cues.append((cur_start, max(cur_start + 0.3, cur_end or te), out_line))
            cur_text = ""
            cur_start = None
            cur_end = None

    if cur_text.strip():
        out_line = cur_text.strip()
        cues.append((cur_start or 0.0, max((cur_start or 0.0) + 0.3, cur_end or 0.0), out_line))

    return cues


def main() -> int:
    data = json.loads(TS_JSON.read_text(encoding="utf-8"))
    tokens = data["word_timestamps"]
    total_dur = float(data["total_duration"])

    joined = ""
    spans = []
    for t in tokens:
        s = len(joined)
        joined += t["word"]
        spans.append((s, len(joined), float(t["start"]), float(t["end"]), t["word"]))

    cue_secs: dict[str, float] = {}
    cue_frames: dict[str, int] = {}
    cursor_char = 0
    prev_sec = -0.01

    for key, phrase in ANCHOR_SPEC:
        idx = joined.find(phrase, cursor_char)
        if idx < 0:
            raise RuntimeError(f"Could not find cue {key} ({phrase!r}) from char {cursor_char}")
        found_ts = None
        for s, e, ts, _, _ in spans:
            if s <= idx < e:
                found_ts = ts
                break
        if found_ts is None or found_ts < prev_sec:
            raise RuntimeError(f"Non-monotonic timestamp for {key}: {found_ts} < {prev_sec}")
        cue_secs[key] = found_ts
        cue_frames[key] = round(found_ts * FPS)
        cursor_char = idx + len(phrase)
        prev_sec = found_ts
        print(f"  {key:12s}: {found_ts:6.3f}s (frame {cue_frames[key]:4d})  [{phrase}]")

    # Scene cuts sit 10 frames (~0.33s) before each opening phrase so the 12-frame (0.40s)
    # crossfade runs cleanly inside the ~0.52s vocal pause and finishes right on the new beat
    total_frames = math.ceil((total_dur + 0.7) * FPS)
    s1_from = 0
    s2_from = max(0, cue_frames["s2Start"] - 10)
    s3_from = max(s2_from + 30, cue_frames["s3Start"] - 10)
    s4_from = max(s3_from + 30, cue_frames["s4Start"] - 10)
    s5_from = max(s4_from + 30, cue_frames["s5Start"] - 10)
    s6_from = max(s5_from + 30, cue_frames["s6Start"] - 10)

    scenes = {
        "S1": (s1_from, (s2_from - s1_from) + OVERLAP_FRAMES),
        "S2": (s2_from, (s3_from - s2_from) + OVERLAP_FRAMES),
        "S3": (s3_from, (s4_from - s3_from) + OVERLAP_FRAMES),
        "S4": (s4_from, (s5_from - s4_from) + OVERLAP_FRAMES),
        "S5": (s5_from, (s6_from - s5_from) + OVERLAP_FRAMES),
        "S6": (s6_from, total_frames - s6_from),
    }

    ts_lines = [
        "// Auto-generated from narration_chixin_timestamps.json via scripts/build_timeline.py",
        f"export const AUDIO_DURATION_SEC = {total_dur:.3f};",
        f"export const TOTAL_FRAMES = {total_frames}; // {(total_frames / FPS):.2f}s @ {FPS}fps",
        f"export const OVERLAP_FRAMES = {OVERLAP_FRAMES};",
        "",
        "export const CUES = {",
    ]
    for k, _ in ANCHOR_SPEC:
        ts_lines.append(f"  {k}: {cue_frames[k]}, // {cue_secs[k]:.2f}s")
    ts_lines.append("} as const;")
    ts_lines.append("")
    ts_lines.append("export const CUE_SECONDS = {")
    for k, _ in ANCHOR_SPEC:
        ts_lines.append(f"  {k}: {cue_secs[k]:.3f},")
    ts_lines.append("} as const;")
    ts_lines.append("")
    ts_lines.append("export const SCENES = {")
    for sname, (sfrom, sdur) in scenes.items():
        ts_lines.append(f"  {sname}: {{ from: {sfrom}, duration: {sdur} }},")
    ts_lines.append("} as const;")
    ts_lines.append("")

    OUT_TS.write_text("\n".join(ts_lines), encoding="utf-8")
    print(f"Wrote {OUT_TS} (TOTAL_FRAMES={total_frames}, {total_frames/FPS:.2f}s)")

    srt_cues = build_srt(tokens)
    srt_lines = []
    for idx, (st, et, txt) in enumerate(srt_cues, start=1):
        srt_lines.append(f"{idx}\n{format_srt_ts(st)} --> {format_srt_ts(et)}\n{txt}\n")
    OUT_SRT.write_text("\n".join(srt_lines), encoding="utf-8")
    print(f"Wrote {OUT_SRT} ({len(srt_cues)} cues)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
