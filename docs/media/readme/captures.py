#!/usr/bin/env python3
"""Puts real app captures into a phone frame for the README.

    python3 docs/media/readme/captures.py DIR

DIR holds 1080x2400 captures of the app: {chat,running,confirm}-{en,ko}-{light,dark}.png and
demo-{en,ko}-light.mp4. Writes app-*.webp next to this file, and app-demo-*.webp from the videos at
their real speed. Nothing inside the screen is changed. Needs macOS (swift), Google Chrome, img2webp and cwebp.
Use demo data only: no personal information, no real accounts.
"""
import subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from build import CHROME, OUT

FPS, WIDTH, EDGE = 8, 480, 12  # frames per second, width of the screen, thickness of the frame
W, H = WIDTH + 2 * EDGE, WIDTH * 2400 // 1080 + 2 * EDGE

FRAMES = """
import AVFoundation
import AppKit
let a = CommandLine.arguments
let asset = AVURLAsset(url: URL(fileURLWithPath: a[1]))
let gen = AVAssetImageGenerator(asset: asset)
gen.requestedTimeToleranceBefore = .zero
gen.requestedTimeToleranceAfter = .zero
let fps = Double(a[3])!
for i in 0..<Int(CMTimeGetSeconds(asset.duration) * fps) {
  let cg = try gen.copyCGImage(at: CMTime(seconds: Double(i) / fps, preferredTimescale: 600), actualTime: nil)
  let png = NSBitmapImageRep(cgImage: cg).representation(using: .png, properties: [:])!
  try png.write(to: URL(fileURLWithPath: a[2] + String(format: "/v%04d.png", i)))
}
"""


def framed(src, out, *encode):
    """One capture inside the frame, as WebP."""
    with tempfile.TemporaryDirectory() as tmp:
        page, png = Path(tmp) / "page.html", Path(tmp) / "page.png"
        page.write_text(f'<style>body{{margin:0}}div{{box-sizing:border-box;width:{W}px;height:{H}px;border:2px solid #4A505C;padding:{EDGE - 2}px;'
                        f'border-radius:54px;overflow:hidden;background:#0B0C0F;}}img{{display:block;width:{WIDTH}px;border-radius:42px}}'
                        f'</style><div><img src="{Path(src).resolve().as_uri()}"></div>')
        subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--allow-file-access-from-files", f"--user-data-dir={tmp}/profile",
                        "--default-background-color=00000000", f"--window-size={W},{H}", f"--screenshot={png}", page.as_uri()],
                       check=True, capture_output=True, timeout=90)
        subprocess.run(["cwebp", "-quiet", *encode, str(png), "-o", str(out)], check=True)
    return str(out)


def demo(pool, src, out):
    with tempfile.TemporaryDirectory() as tmp:
        script = Path(tmp) / "frames.swift"
        script.write_text(FRAMES)
        subprocess.run(["swift", str(script), str(src), tmp, str(FPS)], check=True, capture_output=True)
        shots = sorted(Path(tmp).glob("v*.png"))
        done = list(pool.map(lambda p: framed(p, p.with_suffix(".webp"), "-lossless", "-z", "1"), shots))
        args = [x for f in done for x in ("-d", str(1000 // FPS if f != done[-1] else 2500), f)]
        subprocess.run(["img2webp", "-loop", "3", "-lossy", "-q", "80", "-m", "4", "-kmin", "3", "-kmax", "12", *args, "-o", str(out)], check=True, capture_output=True)  # full frames now and then, or old scenes shine through


if __name__ == "__main__":
    folder = Path(sys.argv[1])
    with ThreadPoolExecutor(6) as pool:
        stills = sorted(folder.glob("*-*-*.png"))
        list(pool.map(lambda p: framed(p, OUT / f"app-{p.stem}.webp", "-q", "88", "-sharp_yuv"), stills))
        for video in sorted(folder.glob("demo-*-light.mp4")):
            demo(pool, video, OUT / f"app-{video.stem.removesuffix('-light')}.webp")
