#!/usr/bin/env python3
"""Add silky lo-fi percussion, room reverb, voice-carve EQ & auto-ducking mix to produce standalone BGM and songshi-promo-16x9-bgm.mp4."""

import math
import subprocess
import warnings
from pathlib import Path
import numpy as np
from scipy import signal
from scipy.io import wavfile

warnings.filterwarnings("ignore", category=wavfile.WavFileWarning)

BPM = 104.0
BEAT_SEC = 60.0 / BPM
BAR_SEC = BEAT_SEC * 4.0
SR = 48000


def biquad_peaking(fc: float, fs: float, gain_db: float, q: float):
    a = 10 ** (gain_db / 40.0)
    w0 = 2.0 * math.pi * fc / fs
    alpha = math.sin(w0) / (2.0 * q)
    cosw = math.cos(w0)
    b0 = 1.0 + alpha * a
    b1 = -2.0 * cosw
    b2 = 1.0 - alpha * a
    a0 = 1.0 + alpha / a
    a1 = -2.0 * cosw
    a2 = 1.0 - alpha / a
    return np.array([b0 / a0, b1 / a0, b2 / a0]), np.array([1.0, a1 / a0, a2 / a0])


def read_wav_float_stereo(path: Path) -> tuple[int, np.ndarray]:
    sr, data = wavfile.read(str(path))
    if np.issubdtype(data.dtype, np.integer):
        max_v = float(np.iinfo(data.dtype).max)
        arr = data.astype(np.float64) / max_v
    else:
        arr = data.astype(np.float64)
    if arr.ndim == 1:
        arr = np.stack([arr, arr], axis=1)
    elif arr.shape[1] == 1:
        arr = np.repeat(arr, 2, axis=1)
    return int(sr), arr[:, :2]


def synth_lofi_percussion(total_samples: int) -> np.ndarray:
    perc = np.zeros((total_samples, 2), dtype=np.float64)
    rng = np.random.default_rng(20261129)

    def place_stereo(start_s: float, sig: np.ndarray, pan: float = 0.0):
        idx = int(round(start_s * SR))
        if idx < 0 or idx >= total_samples:
            return
        end = min(total_samples, idx + len(sig))
        seg = sig[: end - idx]
        l_gain = math.cos((pan + 1.0) * math.pi * 0.25) * math.sqrt(2) * 0.707
        r_gain = math.sin((pan + 1.0) * math.pi * 0.25) * math.sqrt(2) * 0.707
        perc[idx:end, 0] += seg * l_gain
        perc[idx:end, 1] += seg * r_gain

    # Soft lo-fi kick template (150ms)
    kt = np.arange(int(0.15 * SR)) / SR
    kf = 45.0 + 58.0 * np.exp(-kt / 0.022)
    phase = 2.0 * math.pi * np.cumsum(kf) / SR
    kick_env = np.minimum(1.0, kt / 0.004) * np.exp(-kt / 0.048)
    kick = np.sin(phase) * kick_env * 0.24
    sos_k = signal.butter(2, 230.0, btype="low", fs=SR, output="sos")
    kick = signal.sosfilt(sos_k, kick)

    # Soft wooden rim / muted brush snap (55ms)
    st = np.arange(int(0.055 * SR)) / SR
    noise_s = rng.standard_normal(len(st))
    sos_s = signal.butter(2, [900.0, 2200.0], btype="bandpass", fs=SR, output="sos")
    rim = signal.sosfilt(sos_s, noise_s) * np.exp(-st / 0.011) * 0.095
    rim += np.sin(2.0 * math.pi * 410.0 * st) * np.exp(-st / 0.008) * 0.032

    # Whisper-soft brushed shaker (42ms)
    ht = np.arange(int(0.042 * SR)) / SR
    noise_h = rng.standard_normal(len(ht))
    sos_h = signal.butter(2, [4600.0, 8400.0], btype="bandpass", fs=SR, output="sos")
    shaker = signal.sosfilt(sos_h, noise_h) * np.minimum(1.0, ht / 0.004) * np.exp(-ht / 0.012) * 0.036

    max_bars = int(total_samples / (BAR_SEC * SR)) + 1
    for bar in range(max_bars):
        # Active groove bars matching V4.1 narration: 8..25 and 29..40
        in_groove = (8 <= bar <= 25) or (29 <= bar <= 40)
        if not in_groove:
            continue
        t_bar = bar * BAR_SEC
        # Kicks on beat 0 and beat 2.5 (+ subtle anticipation on 3.5 every other bar)
        place_stereo(t_bar + 0.0 * BEAT_SEC, kick, pan=0.0)
        place_stereo(t_bar + 2.5 * BEAT_SEC, kick * 0.85, pan=0.0)
        if bar % 2 == 1:
            place_stereo(t_bar + 3.5 * BEAT_SEC, kick * 0.55, pan=0.0)

        # Rim on beats 1 and 3
        place_stereo(t_bar + 1.0 * BEAT_SEC, rim, pan=0.14)
        place_stereo(t_bar + 3.0 * BEAT_SEC, rim * 0.92, pan=-0.12)

        # Soft swung 8th shakers
        for beat in range(4):
            place_stereo(t_bar + beat * BEAT_SEC, shaker * (0.95 if beat % 2 == 0 else 0.72), pan=0.22)
            place_stereo(t_bar + (beat + 0.54) * BEAT_SEC, shaker * 0.52, pan=-0.20)

    return perc


def make_warm_room_ir() -> np.ndarray:
    ir_len = int(0.95 * SR)
    ir = np.zeros((ir_len, 2), dtype=np.float64)
    rng = np.random.default_rng(77)
    t = np.arange(ir_len) / SR
    tail = np.exp(-t / 0.24)
    ir[:, 0] = rng.standard_normal(ir_len) * tail
    ir[:, 1] = rng.standard_normal(ir_len) * tail
    # Pre-delay 14ms + early taps
    ir[: int(0.014 * SR), :] = 0.0
    ir[int(0.018 * SR), 0] += 0.35
    ir[int(0.024 * SR), 1] += 0.35
    ir[int(0.036 * SR), 0] += 0.22
    ir[int(0.043 * SR), 1] += 0.20
    sos = signal.butter(2, 4200.0, btype="low", fs=SR, output="sos")
    ir[:, 0] = signal.sosfilt(sos, ir[:, 0])
    ir[:, 1] = signal.sosfilt(sos, ir[:, 1])
    norm = np.sqrt(np.sum(ir[:, 0] ** 2)) + 1e-9
    return ir / norm


def envelope_follow(mono_abs: np.ndarray, attack_ms: float = 45.0, release_ms: float = 170.0) -> np.ndarray:
    a_att = math.exp(-1.0 / (SR * (attack_ms / 1000.0)))
    a_rel = math.exp(-1.0 / (SR * (release_ms / 1000.0)))
    env = np.empty_like(mono_abs)
    cur = 0.0
    for i, val in enumerate(mono_abs):
        if val > cur:
            cur = a_att * cur + (1.0 - a_att) * val
        else:
            cur = a_rel * cur + (1.0 - a_rel) * val
        env[i] = cur
    return env


def get_video_duration(video_path: Path) -> float:
    out = subprocess.check_output(
        [
            "ffprobe",
            "-v",
            "error",
            "-show_entries",
            "format=duration",
            "-of",
            "default=noprint_wrappers=1:nokey=1",
            str(video_path),
        ],
        text=True,
    ).strip()
    return float(out)


def main() -> int:
    root = Path(__file__).resolve().parent.parent
    video_no_bgm = root / "out" / "songshi-promo-16x9.mp4"
    video_bgm = root / "out" / "songshi-promo-16x9-bgm.mp4"
    bgm_stem_out = root / "public" / "audio" / "bgm_songshi.wav"
    melodic_in = Path("/tmp/bgm_melodic_48k.wav")
    voice_in = root / "public" / "audio" / "narration_chixin.wav"
    mixed_tmp = Path("/tmp/songshi_mixed_48k.wav")

    target_dur = get_video_duration(video_no_bgm)
    n_samples = int(round(target_dur * SR))
    print(f"Target video duration: {target_dur:.3f}s ({n_samples} samples @ {SR}Hz)")

    # 1. Load melodic stems rendered by Swift AVAudioEngine
    sr_m, melodic = read_wav_float_stereo(melodic_in)
    assert sr_m == SR
    if len(melodic) >= n_samples:
        melodic = melodic[:n_samples]
    else:
        melodic = np.pad(melodic, ((0, n_samples - len(melodic)), (0, 0)))

    # 2. Layer silky lo-fi percussion
    perc = synth_lofi_percussion(n_samples)
    bgm = melodic + perc

    # 3. Warm studio EQ + voice-carve dip around 2.2 kHz
    sos_hp = signal.butter(2, 38.0, btype="high", fs=SR, output="sos")
    sos_lp = signal.butter(2, 9200.0, btype="low", fs=SR, output="sos")
    b_eq, a_eq = biquad_peaking(2200.0, SR, gain_db=-4.2, q=0.85)
    for ch in range(2):
        bgm[:, ch] = signal.sosfilt(sos_hp, bgm[:, ch])
        bgm[:, ch] = signal.sosfilt(sos_lp, bgm[:, ch])
        bgm[:, ch] = signal.lfilter(b_eq, a_eq, bgm[:, ch])

    # 4. Warm stereo room reverb (15% wet)
    ir = make_warm_room_ir()
    wet_l = signal.fftconvolve(bgm[:, 0], ir[:, 0], mode="full")[:n_samples]
    wet_r = signal.fftconvolve(bgm[:, 1], ir[:, 1], mode="full")[:n_samples]
    bgm[:, 0] = bgm[:, 0] * 0.92 + wet_l * 0.17
    bgm[:, 1] = bgm[:, 1] * 0.92 + wet_r * 0.17

    # 5. Clean intro fade-in & outro fade-out + -2.5 dBFS normalize for standalone track
    fade_in_n = int(0.40 * SR)
    fade_out_n = int(1.90 * SR)
    bgm[:fade_in_n] *= np.linspace(0.0, 1.0, fade_in_n)[:, None]
    bgm[-fade_out_n:] *= np.linspace(1.0, 0.0, fade_out_n)[:, None]
    bgm_peak = float(np.max(np.abs(bgm))) + 1e-9
    bgm = bgm * (0.7499 / bgm_peak)  # -2.5 dBFS

    wavfile.write(str(bgm_stem_out), SR, np.clip(bgm * 32767.0, -32768, 32767).astype(np.int16))
    print(f"Saved standalone BGM WAV: {bgm_stem_out}")

    # 6. Load & broadcast-polish voice narration to 48kHz stereo centered
    sr_v, voice = read_wav_float_stereo(voice_in)
    voice_mono = voice[:, 0]
    if sr_v != SR:
        g = math.gcd(SR, sr_v)
        voice_mono = signal.resample_poly(voice_mono, SR // g, sr_v // g)
    if len(voice_mono) >= n_samples:
        voice_mono = voice_mono[:n_samples]
    else:
        voice_mono = np.pad(voice_mono, (0, n_samples - len(voice_mono)))

    sos_vhp = signal.butter(2, 80.0, btype="high", fs=SR, output="sos")
    voice_mono = signal.sosfilt(sos_vhp, voice_mono)
    v_peak = float(np.max(np.abs(voice_mono))) + 1e-9
    voice_mono = voice_mono * (0.841 / v_peak)  # -1.5 dBFS crystal clear narration

    # 7. Auto-ducking envelope (-11.5 dB under speech, blooming smoothly to -6.5 dB in pauses & outro)
    env = envelope_follow(np.abs(voice_mono), attack_ms=45.0, release_ms=170.0)
    speech_presence = np.clip((env - 0.015) / 0.065, 0.0, 1.0)
    gain_under_speech = 10 ** (-11.5 / 20.0)  # ~0.266
    gain_in_pauses = 10 ** (-6.5 / 20.0)      # ~0.473
    duck_gain = gain_in_pauses - speech_presence * (gain_in_pauses - gain_under_speech)

    mixed = np.stack([voice_mono, voice_mono], axis=1) + bgm * duck_gain[:, None]
    mix_peak = float(np.max(np.abs(mixed)))
    if mix_peak > 0.94:
        mixed = np.tanh(mixed / 0.94) * 0.94
    print(
        f"Mixed peak: {float(np.max(np.abs(mixed))):.3f} | "
        f"Speech presence mean: {float(np.mean(speech_presence)):.3f} | "
        f"Duck gain range: {float(np.min(duck_gain)):.3f}..{float(np.max(duck_gain)):.3f}"
    )

    wavfile.write(str(mixed_tmp), SR, np.clip(mixed * 32767.0, -32768, 32767).astype(np.int16))

    # 8. Lossless video stream copy mux onto songshi-promo-16x9-bgm.mp4 (leaving songshi-promo-16x9.mp4 untouched)
    subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            "-i",
            str(video_no_bgm),
            "-i",
            str(mixed_tmp),
            "-map",
            "0:v:0",
            "-map",
            "1:a:0",
            "-c:v",
            "copy",
            "-c:a",
            "aac",
            "-b:a",
            "192k",
            "-ar",
            str(SR),
            "-ac",
            "2",
            "-shortest",
            str(video_bgm),
        ],
        check=True,
    )
    print(f"Muxed BGM version cleanly: {video_bgm} (preserved no-BGM {video_no_bgm})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
