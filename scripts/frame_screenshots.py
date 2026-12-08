#!/usr/bin/env python3
"""Turns CI emulator screenshots into framed 1080x1920 store images with a caption.

Usage: frame_screenshots.py <screens dir> <output dir>
Needs rsvg-convert and the Inter font (Inter Display Bold / Inter Regular) installed.
"""
import base64
import pathlib
import subprocess
import sys

SHOTS = [
    ("20-light-home.png", "Never miss a LIVE", "Record your favourite creators automatically", "light"),
    ("22-dark-profile.png", "One tap to record", "Start, stop, or let auto-record handle it", "dark"),
    ("21-dark-library.png", "Every LIVE, kept", "Saved as MP4, ready to rewatch any time", "dark"),
    ("24-dark-player.png", "Rewatch anywhere", "A smooth player with glass controls", "dark"),
    ("27-light-pro-sheet.png", "Record them all", "TLRecord Pro records several LIVEs at once", "light"),
    ("28-light-settings-pro.png", "Make it yours", "Quality, check interval, light and dark", "light"),
]

W, H = 1080, 1920
PHONE_W = 780
PHONE_H = int(PHONE_W * 2400 / 1080)
PHONE_X = (W - PHONE_W) // 2
PHONE_Y = 400


def frame(src: pathlib.Path, title: str, subtitle: str, mode: str, out: pathlib.Path) -> None:
    data = base64.b64encode(src.read_bytes()).decode()
    dark = mode == "dark"
    bg_top, bg_bottom = ("#1B1730", "#0C0C11") if dark else ("#FBEFF3", "#EEEAFB")
    text = "#F7F6FA" if dark else "#14131B"
    sub = "#B9B7C9" if dark else "#5D5B6E"
    rim = "rgba(255,255,255,0.35)" if dark else "rgba(20,19,27,0.10)"
    svg = f"""<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="{W}" height="{H}">
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="{bg_top}"/><stop offset="1" stop-color="{bg_bottom}"/>
    </linearGradient>
    <radialGradient id="red" cx="0.1" cy="0.08" r="0.7">
      <stop offset="0" stop-color="#FF4757" stop-opacity="{0.45 if dark else 0.30}"/>
      <stop offset="1" stop-color="#FF4757" stop-opacity="0"/>
    </radialGradient>
    <radialGradient id="violet" cx="0.95" cy="0.3" r="0.7">
      <stop offset="0" stop-color="#7B61FF" stop-opacity="{0.45 if dark else 0.30}"/>
      <stop offset="1" stop-color="#7B61FF" stop-opacity="0"/>
    </radialGradient>
    <clipPath id="phone"><rect x="{PHONE_X}" y="{PHONE_Y}" width="{PHONE_W}" height="{PHONE_H}" rx="56" ry="56"/></clipPath>
  </defs>
  <rect width="{W}" height="{H}" fill="url(#bg)"/>
  <rect width="{W}" height="{H}" fill="url(#red)"/>
  <rect width="{W}" height="{H}" fill="url(#violet)"/>
  <text x="{W // 2}" y="200" text-anchor="middle" font-family="Inter Display" font-weight="700" font-size="84" fill="{text}" letter-spacing="-2">{title}</text>
  <text x="{W // 2}" y="280" text-anchor="middle" font-family="Inter" font-size="38" fill="{sub}">{subtitle}</text>
  <rect x="{PHONE_X - 14}" y="{PHONE_Y - 14}" width="{PHONE_W + 28}" height="{PHONE_H + 28}" rx="68" ry="68" fill="#0B0B10"/>
  <image x="{PHONE_X}" y="{PHONE_Y}" width="{PHONE_W}" height="{PHONE_H}" clip-path="url(#phone)" xlink:href="data:image/png;base64,{data}"/>
  <rect x="{PHONE_X - 14}" y="{PHONE_Y - 14}" width="{PHONE_W + 28}" height="{PHONE_H + 28}" rx="68" ry="68" fill="none" stroke="{rim}" stroke-width="3"/>
</svg>"""
    tmp = out.with_suffix(".svg")
    tmp.write_text(svg)
    subprocess.run(["rsvg-convert", "-w", str(W), "-h", str(H), str(tmp), "-o", str(out)], check=True)
    tmp.unlink()


def main() -> None:
    screens, out_dir = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    out_dir.mkdir(parents=True, exist_ok=True)
    for i, (name, title, subtitle, mode) in enumerate(SHOTS, 1):
        src = screens / name
        if src.exists():
            frame(src, title, subtitle, mode, out_dir / f"{i:02d}.png")
            print("framed", name)
        else:
            print("missing", name)


if __name__ == "__main__":
    main()
