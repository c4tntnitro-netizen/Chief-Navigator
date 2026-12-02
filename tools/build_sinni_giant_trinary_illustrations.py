"""Builds the giant-star and trinary vignette illustrations.

Sources (supplied by the user, November 30, 2026), copied unchanged into
graphics/source/sinni_giant_trinary_20261130/:
  red_sun_supplied.png  2000x1500  ESO eso1726b, artist's impression of Antares
  trinary_supplied.png   778x885   TIC 470710327, Nora Eisner (NASA/Planet Hunters TESS)

Outputs in graphics/illustrations/ (512 tall at most, like the other Sinni
vignette pictures, so each fits a 1024x512 texture):
  chief_navigator_sinni_red_supergiant.png   8:5 crop, 819x512
  chief_navigator_sinni_blue_supergiant.png  same crop, hue rotated to blue
  chief_navigator_sinni_trinary.png          8:5 crop around all three suns, 778x486

The blue copy is a purpose-built asset for blue giants and blue supergiants;
the game never tints the picture at runtime.

Usage: py -3 tools/build_sinni_giant_trinary_illustrations.py
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "graphics" / "source" / "sinni_giant_trinary_20261130"
OUT = ROOT / "graphics" / "illustrations"

# Blue copy: every pixel takes this hue (degrees), and saturation is scaled
# down so the hot spots stay blue-white instead of turning violet.
BLUE_HUE = 215
BLUE_SATURATION = 0.8


def crop_to_8_5(image, top):
    """Crop to the 8:5 panel ratio at full width, starting at `top`."""
    width = image.width
    height = round(width * 5 / 8)
    return image.crop((0, top, width, top + height))


def blue_shift(image):
    """Recolor to one blue hue, keeping brightness."""
    hsv = image.convert("HSV")
    h, s, v = hsv.split()
    hue = round(BLUE_HUE * 255 / 360)
    h = h.point(lambda value: hue)
    s = s.point(lambda value: round(value * BLUE_SATURATION))
    return Image.merge("HSV", (h, s, v)).convert("RGB")


def main():
    red_source = Image.open(SOURCE / "red_sun_supplied.png").convert("RGB")
    trinary_source = Image.open(SOURCE / "trinary_supplied.png").convert("RGB")

    # Star disk spans roughly y 180-1330 of 1500; 1250-tall crop from y 125.
    red = crop_to_8_5(red_source, 125).resize((819, 512), Image.LANCZOS)
    red.save(OUT / "chief_navigator_sinni_red_supergiant.png", optimize=True)
    blue_shift(red).save(
        OUT / "chief_navigator_sinni_blue_supergiant.png", optimize=True)

    # Suns sit near y 243, 455 and 612; 486-tall crop from y 190 keeps all three.
    trinary = crop_to_8_5(trinary_source, 190)
    trinary.save(OUT / "chief_navigator_sinni_trinary.png", optimize=True)

    for name in ("chief_navigator_sinni_red_supergiant.png",
                 "chief_navigator_sinni_blue_supergiant.png",
                 "chief_navigator_sinni_trinary.png"):
        print(name, Image.open(OUT / name).size)


if __name__ == "__main__":
    main()
