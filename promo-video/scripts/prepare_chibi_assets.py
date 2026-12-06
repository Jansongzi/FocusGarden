#!/usr/bin/env python3
"""Extract 18 transparent Q-version chibi assets and generate SRT sidecar subtitles."""

import json
from pathlib import Path
from PIL import Image

SRC_DIR = Path("/Users/jinsz/Pictures/免扣背景 Q 版素材")
PROMO_DIR = Path(__file__).resolve().parent.parent
OUT_CHIBI = PROMO_DIR / "public" / "assets" / "chibi"
TIMESTAMPS_JSON = PROMO_DIR / "public" / "audio" / "narration_dafeiyu_clever_timestamps.json"
OUT_SRT = PROMO_DIR / "out" / "songshi-promo-16x9.srt"

STANDALONE = [
    ("3c40dadb-5a56-456d-a922-5535d4185fc5.png", "chibi_stomp_angry.png"),
    ("8af327f9-35b4-4aca-a9f8-28eccab212a0.png", "chibi_pout_angry.png"),
    ("9449c99c-37ec-4390-89b3-917f04f62633.png", "chibi_cry_sigh.png"),
    ("d386f12d-df9a-4dfa-99f1-a1131fd93d1e.png", "chibi_confused.png"),
    ("e483a909-5027-432b-963b-e2c5a9ebfef1.png", "chibi_panic.png"),
]

# Each sheet entry: (filename, y_cuts, row_x_cuts, {(row, col): output_name})
SHEETS = [
    (
        "4a9e2268-8233-4639-ace1-d12d3b2e0fcf.png",
        [0, 486, 1024],
        [[0, 385, 767, 1133, 1536], [0, 385, 767, 1133, 1536]],
        {
            (0, 0): "chibi_wave.png",
            (0, 3): "chibi_bulb_happy.png",
            (1, 0): "chibi_thumbsup.png",
            (1, 1): "chibi_cheer_jump.png",
            (1, 3): "chibi_clock_heart.png",
        },
    ),
    (
        "4dd9168d-a601-424e-9713-7dc4b7d30502.png",
        [0, 481, 1024],
        [[0, 487, 984, 1536], [0, 487, 984, 1536]],
        {
            (0, 1): "chibi_book_idea.png",
            (1, 2): "chibi_hug_clock.png",
        },
    ),
    (
        "e1bdb621-3a5f-4318-9a65-7ac34587a3db.png",
        [0, 480, 1024],
        [[0, 384, 768, 1153, 1536], [0, 374, 753, 1125, 1536]],
        {
            (0, 0): "chibi_pointer_board.png",
            (1, 0): "chibi_gift.png",
            (1, 2): "chibi_cheer_star.png",
            (1, 3): "chibi_sleepy_calm.png",
        },
    ),
    (
        "ec52c295-9144-4414-8931-eb34a98a50e0.png",
        [0, 481, 1024],
        [[0, 398, 751, 1133, 1536], [0, 391, 769, 1106, 1536]],
        {
            (1, 1): "chibi_reading.png",
            (1, 2): "chibi_sparkle_pray.png",
        },
    ),
]


def trim_pad_resize(im: Image.Image, pad: int = 12, max_dim: int = 768) -> Image.Image:
    rgba = im.convert("RGBA")
    alpha = rgba.split()[3].point(lambda a: 255 if a > 12 else 0)
    bbox = alpha.getbbox()
    if bbox:
        rgba = rgba.crop(bbox)
    w, h = rgba.size
    canvas = Image.new("RGBA", (w + pad * 2, h + pad * 2), (0, 0, 0, 0))
    canvas.paste(rgba, (pad, pad))
    cw, ch = canvas.size
    longest = max(cw, ch)
    if longest > max_dim:
        scale = max_dim / longest
        canvas = canvas.resize((round(cw * scale), round(ch * scale)), Image.Resampling.LANCZOS)
    return canvas


def format_srt_ts(sec: float) -> str:
    ms_total = max(0, int(round(sec * 1000)))
    h = ms_total // 3_600_000
    m = (ms_total % 3_600_000) // 60_000
    s = (ms_total % 60_000) // 1000
    ms = ms_total % 1000
    return f"{h:02d}:{m:02d}:{s:02d},{ms:03d}"


def build_srt() -> None:
    if not TIMESTAMPS_JSON.exists():
        print(f"Skipping SRT: missing {TIMESTAMPS_JSON}")
        return
    data = json.loads(TIMESTAMPS_JSON.read_text(encoding="utf-8"))
    OUT_SRT.parent.mkdir(parents=True, exist_ok=True)
    lines = []
    for idx, seg in enumerate(data.get("segments", []), start=1):
        start = format_srt_ts(float(seg["start"]))
        end = format_srt_ts(float(seg["end"]))
        text = str(seg["text"]).strip()
        lines.append(f"{idx}\n{start} --> {end}\n{text}\n")
    OUT_SRT.write_text("\n".join(lines), encoding="utf-8")
    print(f"Generated SRT: {OUT_SRT} ({len(lines)} cues)")


def main() -> int:
    OUT_CHIBI.mkdir(parents=True, exist_ok=True)
    saved = []

    for src_name, out_name in STANDALONE:
        im = Image.open(SRC_DIR / src_name)
        out = trim_pad_resize(im)
        out_path = OUT_CHIBI / out_name
        out.save(out_path, "PNG")
        saved.append((out_name, out.size))

    for src_name, y_cuts, row_x_cuts, mapping in SHEETS:
        sheet = Image.open(SRC_DIR / src_name).convert("RGBA")
        for (row, col), out_name in mapping.items():
            x0, x1 = row_x_cuts[row][col], row_x_cuts[row][col + 1]
            y0, y1 = y_cuts[row], y_cuts[row + 1]
            crop = sheet.crop((x0, y0, x1, y1))
            if src_name.startswith("e1bdb621") and (row, col) == (1, 2):
                # Clear stray neighbor spark tip touching left border around y=825
                px = crop.load()
                for cx in range(min(10, crop.width)):
                    for cy in range(max(0, 320), crop.height):
                        px[cx, cy] = (0, 0, 0, 0)
            out = trim_pad_resize(crop)
            out_path = OUT_CHIBI / out_name
            out.save(out_path, "PNG")
            saved.append((out_name, out.size))

    for name, size in saved:
        print(f"  {name}: {size[0]}x{size[1]}")
    print(f"Total chibi assets: {len(saved)}")
    build_srt()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
