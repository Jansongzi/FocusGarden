#!/usr/bin/env python3
"""Synthesize Songshi V4 promo narration in 3 cohesive paragraphs via BreezeBlue TTS (voc_22b2x26tw9sj)."""

import argparse
import base64
import hashlib
import io
import json
import os
import ssl
import struct
import sys
import time
import urllib.error
import urllib.request
import wave
from pathlib import Path

DEFAULT_VOICE_ID = "voc_22b2x26tw9sj"
MODEL_ID = "breeze-tts-2"
OUTPUT_FORMAT = "wav"
SAMPLE_RATE = 24000

UNIFORM_INSTRUCTIONS = (
    "用清脆自然、亲切活泼的普通话少女音向朋友介绍自己开发的手机自律软件。"
    "前后语速保持平稳均匀，不要忽快忽慢也不要急促抢拍，"
    "严格按逗号、分号、问号和句号自然换气，吐字清楚，语气真诚不刻意。"
)

BRISK_INSTRUCTIONS = (
    "用清脆活泼、节奏轻快的普通话少女音向朋友介绍自己开发的手机自律软件。"
    "整体语速轻快流畅、约每秒5.5字，不要拖慢也不要在逗号处长时间停顿，"
    "吐字清晰利落，仅在句号和问号处自然换气，语气真诚亲切。"
)

PARAGRAPHS = [
    (
        "p1_intro_pain",
        "哈喽大家好呀，不知道大家平时是否有这样的烦恼呢？本来只想刷五分钟短视频，结果一抬头就凌晨两点啦？手机自带的限额，手一滑就点跳过了；强制锁机憋久了，气得直接卸载；纯打卡呢，心痒起来根本管不住。所以我开发了一个工具，可以通过正向行为，来获取娱乐应用的可用时间——松时。在松时里，刷手机的时间靠自律挣，消耗完时间就锁起来，去学一会儿又能攒回来，玩得特别踏实。",
        0.52,
        1.05,
        BRISK_INSTRUCTIONS,
    ),
    (
        "p2_core_modes",
        "学习时，可以开启自律模式锁住手机，专注的时间能够获取限制应用的使用时长，用背单词、网课软件也能兑换限制应用的可用时间。想去B站搜个教程又怕刷上头？开启目的模式，定好目的和规定时间，完成后到点就停。想养成早起习惯？可以开启早起挑战，醒来走几步或扫码确认清醒才完成任务。想改掉熬夜？可以试试早睡挑战，到点锁机，打卡完成也能够获取第二天的可用时长。",
        0.52,
        1.05,
        BRISK_INSTRUCTIONS,
    ),
    (
        "p6_more_habits",
        "还有区域打卡、待办、走路计步等正向行为都能换时长，一键到账，以后还会加更多挑战哦，欢迎大家提供意见。",
        0.52,
        0.98,
        UNIFORM_INSTRUCTIONS,
    ),
    (
        "p3_vault_outro",
        "当天获取的时间只有当天能用，不过也别担心，没花完的时间可以存进不会清零的小猪储蓄罐，通过自律最多可升级到 2 小时。不过嘛，谁也不可能天天绷着一根弦呀，当你达成指定自律目标的时候，可以获取一张放纵卡来获取双倍时间，甚至干脆全天解除限制躺平一天，轻松给自己放个假。时间商店还能换喜欢的主题和造型。来试试「松时」吧，把自律存成时间，把自由还给自己。",
        0.78,
        0.98,
        UNIFORM_INSTRUCTIONS,
    ),
]

INTERNAL_PAUSE_FLOORS = {
    "p1_intro_pain": [
        ("本来只想刷", 0.50),
        ("所以我开发", 0.52),
    ],
    "p2_core_modes": [
        ("想去", 0.50),
        ("想养成早起", 0.50),
        ("想改掉熬夜", 0.50),
    ],
    "p3_vault_outro": [
        ("不过嘛", 0.48),
        ("时间商店", 0.48),
        ("来试试", 0.56),
    ],
}


def load_api_key() -> str:
    env_key = os.environ.get("BREEZE_API_KEY", "").strip()
    if env_key:
        return env_key
    tmp_key = Path("/tmp/.breeze_api_key")
    if tmp_key.exists():
        return tmp_key.read_text(encoding="utf-8").strip()
    raise RuntimeError("Missing BREEZE_API_KEY environment variable or /tmp/.breeze_api_key")


def get_balance(api_key: str) -> float:
    for attempt in range(1, 5):
        req = urllib.request.Request(
            "https://api.breeze.blue/v1/balance",
            headers={"xi-api-key": api_key, "User-Agent": "songshi-promo/1.0"},
        )
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                return float(json.loads(resp.read().decode("utf-8"))["balance"])
        except (urllib.error.URLError, ssl.SSLError, ConnectionResetError):
            if attempt == 4:
                return -1.0
            time.sleep(1.0 * attempt)
    return -1.0


def synth_segment(
    api_key: str,
    voice_id: str,
    seg_id: str,
    text: str,
    speed: float,
    guidance: float,
    instructions: str = UNIFORM_INSTRUCTIONS,
) -> dict:
    cache_key = hashlib.sha256(
        f"{voice_id}|{MODEL_ID}|{speed:.3f}|{guidance:.2f}|{text}|{instructions}".encode("utf-8")
    ).hexdigest()[:16]
    cache_dir = Path("/tmp/breeze_tts_cache")
    cache_dir.mkdir(parents=True, exist_ok=True)
    cache_file = cache_dir / f"v4_{seg_id}_{cache_key}.json"
    if cache_file.exists():
        return json.loads(cache_file.read_text(encoding="utf-8"))

    payload = {
        "text": text,
        "model_id": MODEL_ID,
        "language_code": "zh",
        "instructions": instructions,
        "voice_settings": {
            "guidance_scale": guidance,
            "speed": speed,
        },
    }
    url = f"https://api.breeze.blue/v1/text-to-speech/{voice_id}/with-timestamps?output_format={OUTPUT_FORMAT}"
    body_bytes = json.dumps(payload, ensure_ascii=False).encode("utf-8")

    last_err = None
    for attempt in range(1, 5):
        req = urllib.request.Request(
            url,
            data=body_bytes,
            method="POST",
            headers={
                "xi-api-key": api_key,
                "Content-Type": "application/json",
                "User-Agent": "songshi-promo/1.0",
            },
        )
        try:
            with urllib.request.urlopen(req, timeout=120) as resp:
                result = json.loads(resp.read().decode("utf-8"))
                cache_file.write_text(json.dumps(result, ensure_ascii=False), encoding="utf-8")
                return result
        except urllib.error.HTTPError:
            raise
        except (urllib.error.URLError, ssl.SSLError, ConnectionResetError) as e:
            last_err = e
            print(f"  [retry {attempt}/4] transient transport error on {seg_id}: {e}", file=sys.stderr)
            time.sleep(1.5 * attempt)
    raise last_err


def trim_pcm16_safe(raw_pcm: bytes, sample_rate: int, threshold: int = 22, pad_ms: int = 160) -> tuple[bytes, float]:
    """Gently trim only pure digital dead-air while keeping full 160ms syllable tails and 10ms edge fade."""
    samples = list(struct.unpack(f"<{len(raw_pcm) // 2}h", raw_pcm))
    n = len(samples)
    if n == 0:
        return raw_pcm, 0.0
    pad = int(sample_rate * pad_ms / 1000)

    first = 0
    while first < n and abs(samples[first]) < threshold:
        first += 1
    last = n - 1
    while last > first and abs(samples[last]) < threshold:
        last -= 1

    start_idx = max(0, first - pad)
    end_idx = min(n, last + 1 + pad)
    seg = samples[start_idx:end_idx]
    fade = min(int(sample_rate * 0.010), len(seg) // 4)
    for i in range(fade):
        gain = i / fade
        seg[i] = int(seg[i] * gain)
        seg[-1 - i] = int(seg[-1 - i] * gain)

    trimmed = struct.pack(f"<{len(seg)}h", *seg)
    return trimmed, start_idx / sample_rate


def enforce_internal_pause_floors(
    trimmed_pcm: bytes,
    seg_words: list[dict],
    sample_rate: int,
    seg_id: str,
) -> tuple[bytes, list[dict], float]:
    """Ensure clean breathing pauses before internal page-turn phrases without splitting syllables."""
    floors = INTERNAL_PAUSE_FLOORS.get(seg_id, [])
    samples = list(struct.unpack(f"<{len(trimmed_pcm) // 2}h", trimmed_pcm))
    if not floors or not samples:
        return trimmed_pcm, seg_words, len(samples) / sample_rate

    hop = max(1, int(round(0.010 * sample_rate)))
    fade = max(1, int(round(0.008 * sample_rate)))

    for phrase, min_pause_s in floors:
        joined = ""
        spans = []
        for idx, tok in enumerate(seg_words):
            s = len(joined)
            joined += tok["word"]
            spans.append((s, len(joined), idx))
        pos = joined.find(phrase)
        if pos < 0:
            raise RuntimeError(f"Could not locate internal pause anchor {phrase!r} in {seg_id}")
        tok_idx = next(idx for s, e, idx in spans if s <= pos < e)
        t_boundary = float(seg_words[tok_idx]["start"])
        seg_dur_s = len(samples) / sample_rate

        lo_sample = max(0, int(round((t_boundary - 0.65) * sample_rate)))
        hi_sample = min(len(samples), int(round((t_boundary + 0.15) * sample_rate)))

        windows = []
        p = lo_sample
        while p + hop <= hi_sample:
            chunk = samples[p : p + hop]
            rms = (sum(x * x for x in chunk) / hop) ** 0.5
            windows.append((p / sample_rate, p + hop // 2, rms, rms < 180.0))
            p += hop

        if not windows:
            continue

        best_span_len = 0.0
        cur_start = None
        for t, _, _, is_q in windows:
            if is_q and cur_start is None:
                cur_start = t
            elif not is_q and cur_start is not None:
                if cur_start <= t_boundary + 0.12 and t >= t_boundary - 0.18:
                    best_span_len = max(best_span_len, t - cur_start)
                cur_start = None
        if cur_start is not None:
            t_end = windows[-1][0] + 0.010
            if cur_start <= t_boundary + 0.12 and t_end >= t_boundary - 0.18:
                best_span_len = max(best_span_len, t_end - cur_start)

        min_rms = min(w[2] for w in windows)
        min_candidates = [w[1] for w in windows if w[2] <= min_rms + 1e-6]
        min_idx_sample = min_candidates[len(min_candidates) // 2]

        if best_span_len >= min_pause_s:
            continue

        if min_rms >= 150.0:
            print(
                f"  [WARN] coarticulation detected before {phrase!r} in {seg_id} (min_rms={min_rms:.0f})",
                file=sys.stderr,
            )
            raise RuntimeError(f"Coarticulation detected before {phrase!r} in {seg_id} (min_rms={min_rms:.0f})")

        extra_s = min_pause_s - best_span_len
        extra_samples = int(round(extra_s * sample_rate))
        left = samples[:min_idx_sample]
        right = samples[min_idx_sample:]

        l_fade = min(fade, len(left))
        for i in range(l_fade):
            gain = (l_fade - 1 - i) / l_fade
            left[-l_fade + i] = int(round(left[-l_fade + i] * gain))
        r_fade = min(fade, len(right))
        for i in range(r_fade):
            gain = i / r_fade
            right[i] = int(round(right[i] * gain))

        samples = left + ([0] * extra_samples) + right
        for tok in seg_words[tok_idx:]:
            tok["start"] = float(tok["start"]) + extra_s
            tok["end"] = float(tok["end"]) + extra_s
        print(
            f"    padded internal pause before '{phrase}': "
            f"{best_span_len * 1000:.0f}ms -> {min_pause_s * 1000:.0f}ms (+{extra_s * 1000:.0f}ms)"
        )

    out_pcm = struct.pack(f"<{len(samples)}h", *samples)
    return out_pcm, seg_words, len(samples) / sample_rate


def measure_edge_quiet_s(pcm_bytes: bytes, sample_rate: int, rms_thresh: float = 180.0) -> tuple[float, float]:
    """Measure contiguous low-RMS quiet duration at the start and end of a segment in 10ms hops."""
    samples = struct.unpack(f"<{len(pcm_bytes) // 2}h", pcm_bytes)
    hop = max(1, int(round(0.010 * sample_rate)))
    n_hops = len(samples) // hop
    if n_hops == 0:
        return 0.0, 0.0

    lead_hops = 0
    for i in range(n_hops):
        chunk = samples[i * hop : (i + 1) * hop]
        rms = (sum(x * x for x in chunk) / hop) ** 0.5
        if rms < rms_thresh:
            lead_hops += 1
        else:
            break

    trail_hops = 0
    for i in range(n_hops - 1, -1, -1):
        chunk = samples[i * hop : (i + 1) * hop]
        rms = (sum(x * x for x in chunk) / hop) ** 0.5
        if rms < rms_thresh:
            trail_hops += 1
        else:
            break

    return (lead_hops * hop) / sample_rate, (trail_hops * hop) / sample_rate


def decode_and_trim_segment(body: dict) -> tuple[bytes, int, list[dict], float]:
    """Decode base64 mono PCM16 WAV from TTS response, trim dead-air safely, and normalize token timestamps."""
    wav_bytes = base64.b64decode(body["audio_base64"])
    with wave.open(io.BytesIO(wav_bytes), "rb") as w:
        detected_sr = w.getframerate()
        assert w.getnchannels() == 1 and w.getsampwidth() == 2
        raw_pcm = w.readframes(w.getnframes())

    trimmed_pcm, lead_trim_s = trim_pcm16_safe(raw_pcm, detected_sr)
    seg_dur_s = (len(trimmed_pcm) // 2) / detected_sr

    seg_words = []
    for tok in body.get("word_timestamps", []):
        ws = max(0.0, float(tok["start"]) - lead_trim_s)
        we = max(ws, min(seg_dur_s, float(tok["end"]) - lead_trim_s))
        seg_words.append(
            {
                "word": tok["word"],
                "start": ws,
                "end": we,
            }
        )
    return trimmed_pcm, detected_sr, seg_words, seg_dur_s


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--voice", default=DEFAULT_VOICE_ID)
    parser.add_argument("--guidance", type=float, default=1.25)
    parser.add_argument("--name", default="narration_chixin")
    args = parser.parse_args()

    api_key = load_api_key()
    root = Path(__file__).resolve().parent.parent
    out_dir = root / "public" / "audio"
    out_dir.mkdir(parents=True, exist_ok=True)
    wav_path = out_dir / f"{args.name}.wav"
    ts_path = out_dir / f"{args.name}_timestamps.json"

    total_chars = sum(len(b[1]) for b in PARAGRAPHS)
    print(f"Voice: {args.voice} | Guidance: {args.guidance} | Segments: {len(PARAGRAPHS)} | Total chars: {total_chars}")
    bal_before = get_balance(api_key)
    print(f"Credits before: {bal_before:.2f}")

    detected_sr = SAMPLE_RATE
    prepared = []

    for idx, (seg_id, text, target_gap_s, seg_speed, instructions) in enumerate(PARAGRAPHS):
        try:
            body = synth_segment(api_key, args.voice, seg_id, text, seg_speed, args.guidance, instructions)
        except urllib.error.HTTPError as e:
            print(f"HTTP {e.code} on {seg_id}: {e.read().decode('utf-8', errors='replace')}", file=sys.stderr)
            return 1

        trimmed_pcm, detected_sr, seg_words, seg_dur_s = decode_and_trim_segment(body)

        # 1-retry speaking-rate auto-calibration for brisk segments
        if instructions == BRISK_INSTRUCTIONS and seg_dur_s > 0:
            raw_rate = len(text) / seg_dur_s
            if raw_rate < 5.0 or raw_rate > 6.1:
                cal_speed = round(max(0.92, min(1.20, seg_speed * (5.55 / raw_rate))), 2)
                if cal_speed == seg_speed:
                    cal_speed = round(min(1.20, seg_speed + 0.06) if raw_rate < 5.0 else max(0.92, seg_speed - 0.06), 2)
                print(
                    f"  [calibrate {seg_id}] raw_rate={raw_rate:.2f} ch/s (spd={seg_speed:.2f}); "
                    f"retrying once at spd={cal_speed:.2f}"
                )
                try:
                    body2 = synth_segment(api_key, args.voice, seg_id, text, cal_speed, args.guidance, instructions)
                    trimmed2, sr2, words2, dur2 = decode_and_trim_segment(body2)
                    rate2 = len(text) / dur2 if dur2 > 0 else 0.0
                    print(f"  [calibrate {seg_id}] retry rate2={rate2:.2f} ch/s")
                    if abs(rate2 - 5.55) < abs(raw_rate - 5.55):
                        trimmed_pcm, detected_sr, seg_words, seg_dur_s = trimmed2, sr2, words2, dur2
                        seg_speed = cal_speed
                except urllib.error.HTTPError as e:
                    print(f"HTTP {e.code} on calibrate {seg_id}: {e.read().decode('utf-8', errors='replace')}", file=sys.stderr)
                    return 1

        trimmed_pcm, seg_words, seg_dur_s = enforce_internal_pause_floors(
            trimmed_pcm, seg_words, detected_sr, seg_id
        )
        lead_q, trail_q = measure_edge_quiet_s(trimmed_pcm, detected_sr)
        prepared.append((seg_id, text, target_gap_s, seg_speed, trimmed_pcm, seg_words, seg_dur_s, lead_q, trail_q))
        time.sleep(0.25)

    stitched_pcm = bytearray()
    merged_words = []
    segment_meta = []
    cursor_sec = 0.0

    for idx, (seg_id, text, target_gap_s, seg_speed, trimmed_pcm, seg_words, seg_dur_s, lead_q, trail_q) in enumerate(prepared):
        if idx < len(prepared) - 1:
            next_lead_q = prepared[idx + 1][7]
            insert_silence_s = max(0.0, target_gap_s - trail_q - next_lead_q)
        else:
            insert_silence_s = target_gap_s

        seg_start = cursor_sec
        seg_end = seg_start + seg_dur_s
        segment_meta.append(
            {
                "id": seg_id,
                "text": text,
                "speed": seg_speed,
                "start": round(seg_start, 3),
                "end": round(seg_end, 3),
                "duration": round(seg_dur_s, 3),
                "pause_after": round(insert_silence_s, 3),
            }
        )

        for tok in seg_words:
            merged_words.append(
                {
                    "segment_id": seg_id,
                    "word": tok["word"],
                    "start": round(seg_start + float(tok["start"]), 3),
                    "end": round(seg_start + float(tok["end"]), 3),
                }
            )

        stitched_pcm.extend(trimmed_pcm)
        silence_samples = int(round(insert_silence_s * detected_sr))
        stitched_pcm.extend(b"\x00\x00" * silence_samples)
        cursor_sec = seg_end + insert_silence_s
        print(
            f"  [{idx+1}/{len(prepared)}] {seg_id} (spd={seg_speed:.2f}, {len(text)} chars): "
            f"{seg_start:.2f}s -> {seg_end:.2f}s (+{insert_silence_s:.2f}s added; edge quiet l={lead_q*1000:.0f}ms r={trail_q*1000:.0f}ms)"
        )

    with wave.open(str(wav_path), "wb") as out_w:
        out_w.setnchannels(1)
        out_w.setsampwidth(2)
        out_w.setframerate(detected_sr)
        out_w.writeframes(bytes(stitched_pcm))

    os.chmod(wav_path, 0o644)
    ts_payload = {
        "voice_id": args.voice,
        "model_id": MODEL_ID,
        "guidance_scale": args.guidance,
        "total_duration": round(cursor_sec, 3),
        "segments": segment_meta,
        "word_timestamps": merged_words,
    }
    ts_path.write_text(json.dumps(ts_payload, ensure_ascii=False, indent=2), encoding="utf-8")
    os.chmod(ts_path, 0o644)

    bal_after = get_balance(api_key)
    print(f"Saved WAV: {wav_path} (total {cursor_sec:.2f}s)")
    print(f"Saved JSON: {ts_path} ({len(merged_words)} tokens)")
    print(f"Credits after: {bal_after:.2f} (immediate delta: {bal_before - bal_after:.2f})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
