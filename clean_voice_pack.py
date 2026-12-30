#!/usr/bin/env python3
"""
clean_voice_pack.py
-------------------
Raw phone/mic recording (mp3, m4a, wav, ogg, webm, etc.) ko clean,
trimmed, normalized mono WAV voice-pack clip mein convert karta hai.

Requires: ffmpeg (free, https://ffmpeg.org)

Examples:
    python3 clean_voice_pack.py raw_neutral.m4a voice_pack/neutral.wav
    python3 clean_voice_pack.py --input-dir raw_clips --output-dir voice_pack
"""

from __future__ import annotations

import argparse
import shutil
import subprocess
import sys
from pathlib import Path

SUPPORTED_EXTS = {".wav", ".mp3", ".m4a", ".aac", ".ogg", ".opus", ".webm", ".flac"}


def check_ffmpeg() -> None:
    if shutil.which("ffmpeg") is None or shutil.which("ffprobe") is None:
        print(
            "Error: ffmpeg/ffprobe installed nahi mila.\n"
            "Install karne ke liye:\n"
            "  - Windows: winget install Gyan.FFmpeg\n"
            "  - Ubuntu/Colab: sudo apt-get install -y ffmpeg\n"
            "  - macOS: brew install ffmpeg",
            file=sys.stderr,
        )
        sys.exit(1)


def get_duration(path: Path) -> float | None:
    cmd = [
        "ffprobe",
        "-v",
        "error",
        "-show_entries",
        "format=duration",
        "-of",
        "default=noprint_wrappers=1:nokey=1",
        str(path),
    ]
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        return None
    try:
        return float(res.stdout.strip())
    except ValueError:
        return None


def clean_audio(
    input_path: Path,
    output_path: Path,
    sample_rate: int = 24000,
    target_lufs: float = -16.0,
) -> bool:
    output_path.parent.mkdir(parents=True, exist_ok=True)

    # Filter chain:
    # 1. highpass=80Hz  -> removes fan/table rumble & heavy plosives
    # 2. lowpass=11kHz  -> gentle cleanup of high-end hiss (keeps crisp speech)
    # 3. silenceremove  -> trims dead silence at start & end of recording
    # 4. loudnorm       -> YouTube-friendly consistent loudness (-16 LUFS)
    af_chain = ",".join(
        [
            "highpass=f=80",
            "lowpass=f=11000",
            "silenceremove=start_periods=1:start_duration=0.1:start_threshold=-42dB",
            "areverse",
            "silenceremove=start_periods=1:start_duration=0.1:start_threshold=-42dB",
            "areverse",
            f"loudnorm=I={target_lufs}:TP=-1.5:LRA=11",
        ]
    )

    cmd = [
        "ffmpeg",
        "-y",
        "-hide_banner",
        "-loglevel",
        "error",
        "-i",
        str(input_path),
        "-vn",
        "-ac",
        "1",
        "-ar",
        str(sample_rate),
        "-c:a",
        "pcm_s16le",
        "-af",
        af_chain,
        str(output_path),
    ]

    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        print(f"[FAILED] {input_path.name}: {res.stderr.strip()}", file=sys.stderr)
        return False

    dur = get_duration(output_path)
    dur_str = f"{dur:.1f}s" if dur is not None else "unknown"
    print(f"[OK] {input_path.name} -> {output_path} ({dur_str}, {sample_rate}Hz mono WAV)")

    if dur is not None:
        if dur < 5.0:
            print(
                f"  [WARN] Clip chhoti hai ({dur:.1f}s). Best cloning ke liye 10–25s record karein."
            )
        elif dur > 35.0:
            print(
                f"  [WARN] Clip kaafi lambi hai ({dur:.1f}s). Best result ke liye 10–25s tak rakhein."
            )
    return True


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Clean & normalize raw voice recordings into a TTS voice pack."
    )
    parser.add_argument("input", nargs="?", help="Single raw audio file path")
    parser.add_argument("output", nargs="?", help="Output clean WAV file path")
    parser.add_argument("--input-dir", help="Folder containing multiple raw recordings")
    parser.add_argument(
        "--output-dir", default="voice_pack", help="Output folder for cleaned clips"
    )
    parser.add_argument(
        "--sample-rate",
        type=int,
        default=24000,
        help="Output sample rate in Hz (default: 24000)",
    )
    parser.add_argument(
        "--lufs",
        type=float,
        default=-16.0,
        help="Target loudness in LUFS (default: -16.0)",
    )
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    check_ffmpeg()

    if args.input_dir:
        in_dir = Path(args.input_dir)
        out_dir = Path(args.output_dir)
        if not in_dir.is_dir():
            print(f"Error: folder nahi mila: {in_dir}", file=sys.stderr)
            sys.exit(1)

        files = sorted(
            p for p in in_dir.iterdir() if p.is_file() and p.suffix.lower() in SUPPORTED_EXTS
        )
        if not files:
            print(f"Error: {in_dir} mein koi audio file nahi mili.", file=sys.stderr)
            sys.exit(1)

        ok_count = 0
        for src in files:
            dst = out_dir / f"{src.stem}.wav"
            if clean_audio(src, dst, args.sample_rate, args.lufs):
                ok_count += 1
        print(f"\nDone! {ok_count}/{len(files)} clips saved in: {out_dir}")
        return

    if not args.input or not args.output:
        print(
            "Usage:\n"
            "  python3 clean_voice_pack.py raw_neutral.m4a voice_pack/neutral.wav\n"
            "  python3 clean_voice_pack.py --input-dir raw_clips --output-dir voice_pack",
            file=sys.stderr,
        )
        sys.exit(1)

    src = Path(args.input)
    if not src.is_file():
        print(f"Error: file nahi mili: {src}", file=sys.stderr)
        sys.exit(1)

    dst = Path(args.output)
    if not clean_audio(src, dst, args.sample_rate, args.lufs):
        sys.exit(1)


if __name__ == "__main__":
    main()
