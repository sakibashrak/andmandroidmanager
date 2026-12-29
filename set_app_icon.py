#!/usr/bin/env python3
"""
Replace the app's launcher icon with any picture.

    python3 set_app_icon.py                  # opens a file picker
    python3 set_app_icon.py path/to/icon.png

It writes every launcher icon file under app/src/main/res (all screen densities,
round and square, the themed-icon layer) and a preview to build/icon-preview.png.
Rebuild and reinstall the app afterwards to see it.

Works best with a square picture. White or transparent corners around a rounded
icon are found and cropped off by themselves.

Needs ImageMagick 7 (the `magick` command). No Python packages.
"""
import argparse
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
RES = ROOT / "app" / "src" / "main" / "res"
PREVIEW = ROOT / "build" / "icon-preview.png"
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
CANVAS = 1080   # working size of the 108dp adaptive-icon layer (10 px per dp)
VISIBLE = 720   # the middle 72dp of it, which is all the launcher shows
SAMPLE = 200    # size the picture is shrunk to when looking for corners and colours

ADAPTIVE_XML = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
{monochrome}</adaptive-icon>
"""
MONOCHROME_LINE = '    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />\n'
COLOR_XML = """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">{color}</color>
</resources>
"""


def magick(*args, capture=False):
    result = subprocess.run(["magick", *map(str, args)], check=True, capture_output=capture)
    return result.stdout


def pick_file():
    try:
        import tkinter as tk
        from tkinter import filedialog

        window = tk.Tk()
        window.withdraw()
        path = filedialog.askopenfilename(
            title="Choose the new app icon",
            initialdir=ROOT,
            filetypes=[("Images", "*.png *.PNG *.jpg *.JPG *.jpeg *.JPEG *.webp *.WEBP"), ("All files", "*")],
        )
        window.destroy()
        return path or None
    except Exception:
        return input("Path to the picture: ").strip().strip("'\"") or None


def read_pixels(path):
    """The picture shrunk to SAMPLE x SAMPLE, as a list of (r, g, b, a) rows."""
    data = magick(path, "-resize", f"{SAMPLE}x{SAMPLE}!", "-alpha", "on", "-depth", "8", "rgba:-", capture=True)
    flat = [tuple(data[i:i + 4]) for i in range(0, len(data), 4)]
    return [flat[y * SAMPLE:(y + 1) * SAMPLE] for y in range(SAMPLE)]


def find_padding(px):
    """
    How much to cut off each side, as a fraction, so white or transparent corners
    around a rounded icon disappear. Walks in from each corner along the diagonal
    until the colour changes. 0 when the picture already fills its square.
    """
    n = SAMPLE

    def differs(a, b):
        if a[3] < 20 and b[3] < 20:
            return False
        return max(abs(a[i] - b[i]) for i in range(4)) > 60

    corners = [lambda d: (d, d), lambda d: (n - 1 - d, d), lambda d: (d, n - 1 - d), lambda d: (n - 1 - d, n - 1 - d)]
    deepest = 0
    for at in corners:
        x0, y0 = at(0)
        ref = px[y0][x0]
        for d in range(n // 5):
            x, y = at(d)
            if differs(px[y][x], ref):
                break
        else:
            return 0  # the corner colour runs far in: it is the picture, not padding
        deepest = max(deepest, d)
    return 0 if deepest <= 1 else (deepest + 3) / n


def edge_colour(px):
    """Median colour of the picture's outer ring, or None if that ring is transparent."""
    n = SAMPLE
    ring = [px[y][x] for y in range(n) for x in range(n) if min(x, y, n - 1 - x, n - 1 - y) < 4]
    solid = [p for p in ring if p[3] > 200]
    if len(solid) < len(ring) / 2:
        return None
    median = [sorted(p[i] for p in solid)[len(solid) // 2] for i in range(3)]
    return "#{:02X}{:02X}{:02X}".format(*median)


def main():
    parser = argparse.ArgumentParser(description="Replace the app's launcher icon with a picture.")
    parser.add_argument("image", nargs="?", help="the picture to use; leave out to choose one in a file picker")
    parser.add_argument("--size", type=float, default=66,
                        help="how many dp of the 72dp the launcher shows the picture fills (default 66). "
                             "Bigger risks round launcher shapes cutting off its edges")
    parser.add_argument("--padding", type=float,
                        help="percent to crop off each side, instead of finding white or transparent corners "
                             "by itself; 0 crops nothing")
    parser.add_argument("--background", help="colour behind the picture, like #FFFFFF; "
                                             "matters only where the picture is transparent")
    parser.add_argument("--no-monochrome", action="store_true",
                        help="skip the one-colour layer Android 13+ uses for themed icons")
    parser.add_argument("--mono-threshold", type=float, default=20,
                        help="percent difference from the background colour that counts as the logo "
                             "in the themed-icon layer (default 20); lower takes in more")
    args = parser.parse_args()

    if not shutil.which("magick"):
        sys.exit("ImageMagick 7 is needed: the `magick` command was not found.")
    if not RES.is_dir():
        sys.exit(f"Cannot find {RES}. Keep this script in the project's root folder.")

    image = args.image or pick_file()
    if not image:
        sys.exit("No picture chosen.")
    image = Path(image).expanduser().resolve()
    if not image.is_file():
        sys.exit(f"No such file: {image}")

    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)

        # 1. Square it.
        w, h = map(int, magick("identify", "-format", "%w %h", f"{image}[0]", capture=True).split())
        side = min(w, h)
        square = tmp / "square.png"
        magick(f"{image}[0]", "-alpha", "on", "-gravity", "center", "-crop", f"{side}x{side}+0+0", "+repage", square)
        if w != h:
            print(f"The picture is {w}x{h}: using the middle {side}x{side} square.")

        # 2. Crop off padding around a rounded icon.
        pad = args.padding / 100 if args.padding is not None else find_padding(read_pixels(square))
        inset = round(pad * side)
        cropped = tmp / "cropped.png"
        magick(square, "-gravity", "center", "-crop", f"{side - 2 * inset}x{side - 2 * inset}+0+0", "+repage", cropped)
        print(f"Cropped {pad * 100:.1f}% off each side." if inset else "Nothing cropped off the sides.")

        pixels = read_pixels(cropped)
        found = edge_colour(pixels)
        transparent = found is None
        background = args.background or found or "#FFFFFF"

        # 3. Foreground layer: the picture in the middle. A picture with its own background
        #    gets its edges blurred outwards to fill the margin launchers show while
        #    animating the icon; a transparent one sits on the background colour instead.
        logo = round(args.size * 10)
        offset = (CANVAS - logo) // 2
        small = tmp / "small.png"
        magick(cropped, "-filter", "Lanczos", "-resize", f"{logo}x{logo}!", small)
        foreground = tmp / "foreground.png"
        if transparent:
            magick(small, "-background", "none", "-gravity", "center", "-extent", f"{CANVAS}x{CANVAS}", foreground)
        else:
            magick("(", small, "-virtual-pixel", "Edge", "-set", "option:distort:viewport",
                   f"{CANVAS}x{CANVAS}-{offset}-{offset}", "-distort", "SRT", "0", "+repage", "-blur", "0x25", ")",
                   small, "-gravity", "center", "-compose", "over", "-composite", foreground)

        # 4. Themed-icon layer: white where the logo is, transparent elsewhere.
        monochrome = None
        if not args.no_monochrome:
            mask = tmp / "mask.png"
            if transparent:
                magick(small, "-alpha", "extract", mask)
            else:
                r = logo / 2
                t = args.mono_threshold
                magick(small, "-alpha", "off", "(", "+clone", "-fill", background, "-colorize", "100", ")",
                       "-compose", "difference", "-composite", "-separate", "-evaluate-sequence", "max",
                       "-level", f"{t}%,{t + 12}%",
                       "(", "-size", f"{logo}x{logo}", "xc:black", "-fill", "white",
                       "-draw", f"circle {r},{r} {r},{r - r * 0.96}", ")",
                       "-compose", "multiply", "-composite", mask)
            monochrome = tmp / "monochrome.png"
            magick("-size", f"{CANVAS}x{CANVAS}", "xc:white",
                   "(", mask, "-background", "black", "-gravity", "center", "-extent", f"{CANVAS}x{CANVAS}", ")",
                   "-alpha", "off", "-compose", "CopyOpacity", "-composite", monochrome)

        # 5. Ready-cut square and round icons for anything that ignores adaptive icons.
        visible = tmp / "visible.png"
        magick(foreground, "-gravity", "center", "-crop", f"{VISIBLE}x{VISIBLE}+0+0", "+repage",
               "-background", background, "-flatten", visible)
        shapes = {}
        for name, draw in {"square": f"roundrectangle 0,0 {VISIBLE - 1},{VISIBLE - 1} 160,160",
                           "round": f"circle {VISIBLE // 2},{VISIBLE // 2} {VISIBLE // 2},0"}.items():
            shapes[name] = tmp / f"{name}.png"
            magick(visible, "(", "-size", f"{VISIBLE}x{VISIBLE}", "xc:none", "-fill", "white", "-draw", draw, ")",
                   "-compose", "DstIn", "-composite", shapes[name])

        # 6. Write the app's files.
        for folder, scale in DENSITIES.items():
            out = RES / f"mipmap-{folder}"
            out.mkdir(exist_ok=True)
            layer, legacy = round(108 * scale), round(48 * scale)

            def save(src, name, px):
                magick(src, "-filter", "Lanczos", "-resize", f"{px}x{px}", "-define", "webp:lossless=true",
                       out / f"{name}.webp")

            save(foreground, "ic_launcher_foreground", layer)
            save(shapes["square"], "ic_launcher", legacy)
            save(shapes["round"], "ic_launcher_round", legacy)
            mono_file = out / "ic_launcher_monochrome.webp"
            if monochrome:
                save(monochrome, "ic_launcher_monochrome", layer)
            elif mono_file.exists():
                mono_file.unlink()

        anydpi = RES / "mipmap-anydpi"
        anydpi.mkdir(exist_ok=True)
        xml = ADAPTIVE_XML.format(monochrome=MONOCHROME_LINE if monochrome else "")
        for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
            (anydpi / name).write_text(xml)
        (RES / "values" / "ic_launcher_background.xml").write_text(COLOR_XML.format(color=background))
        for old in ("ic_launcher_background.xml", "ic_launcher_foreground.xml"):
            (RES / "drawable" / old).unlink(missing_ok=True)

        # 7. Preview: the whole layer, then as a circle, a rounded square and a themed icon.
        PREVIEW.parent.mkdir(exist_ok=True)
        tiles = [foreground, shapes["round"], shapes["square"]]
        if monochrome:
            themed = tmp / "themed.png"
            c = VISIBLE // 2
            magick("-size", f"{VISIBLE}x{VISIBLE}", "xc:#3B4A5A",
                   "(", monochrome, "-gravity", "center", "-crop", f"{VISIBLE}x{VISIBLE}+0+0", "+repage", ")",
                   "-compose", "over", "-composite",
                   "(", "-size", f"{VISIBLE}x{VISIBLE}", "xc:none", "-fill", "white", "-draw", f"circle {c},{c} {c},0", ")",
                   "-compose", "DstIn", "-composite", themed)
            tiles.append(themed)
        magick(*tiles, "-resize", "300x300", "-background", "#777777", "-splice", "10x0", "+append", PREVIEW)

    print(f"Background colour: {background}")
    print(f"Icon files written under {RES.relative_to(ROOT)}")
    print(f"Preview: {PREVIEW.relative_to(ROOT)}")
    print("Rebuild and reinstall the app to see it. If the old icon stays, uninstall the app first.")


if __name__ == "__main__":
    main()
