"""Cuts app art out of the mocks. Run from the project root: python design/cut_assets.py

All boxes are (left, top, right, bottom) in mock pixels.
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

RES = Path("app/src/main/res")
NODPI = RES / "drawable-nodpi"
NODPI.mkdir(parents=True, exist_ok=True)

home = Image.open("design/mock_home.webp").convert("RGB")
onboarding = Image.open("design/mock_onboarding.webp").convert("RGB")


def save(image, name):
    image.save(NODPI / f"{name}.webp", lossless=True)


def fill(rgb, holes, scale=4):
    """Repaints the holes by diffusing the surrounding background into them."""
    h, w = rgb.shape[:2]
    mask = np.zeros((h, w), bool)
    for left, top, right, bottom in holes:
        mask[top:bottom, left:right] = True
    small = np.array(Image.fromarray(rgb).resize((w // scale, h // scale), Image.BILINEAR), float)
    small_mask = np.array(Image.fromarray(mask).resize((w // scale, h // scale), Image.NEAREST))
    small_mask[[0, -1], :] = False
    small_mask[:, [0, -1]] = False
    small[small_mask] = small[~small_mask].mean(axis=0)
    for _ in range(6000):
        average = (np.roll(small, 1, 0) + np.roll(small, -1, 0) + np.roll(small, 1, 1) + np.roll(small, -1, 1)) / 4
        small[small_mask] = average[small_mask]
    big = Image.fromarray(small.astype(np.uint8)).resize((w, h), Image.BILINEAR)
    # Soft edge, so the repainted rectangles leave no visible seams.
    soft = Image.fromarray(mask.astype(np.uint8) * 255).filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(8))
    weight = np.maximum(np.array(soft, float) / 255, mask)[..., None]
    return (rgb * (1 - weight) + np.array(big) * weight).round().astype(np.uint8)


# Onboarding: the whole background with art, minus everything the app draws itself.
save(Image.fromarray(fill(np.array(onboarding), [
    (20, 15, 130, 75), (620, 10, 820, 75),  # status bar
    (90, 895, 770, 1052),  # wordmark and underline
    (160, 1055, 680, 1175),  # tagline
    (45, 1205, 800, 1375),  # feature tiles
    (345, 1430, 500, 1482),  # page dots
    (30, 1490, 640, 1715),  # button and shadow over plain background
    (640, 1515, 735, 1656), (735, 1525, 760, 1646), (760, 1542, 774, 1630),  # rounded end, over the waves
    (600, 1650, 735, 1700),  # shadow under the rounded end
    (315, 1690, 530, 1740),  # privacy link
])), "onboarding_art")

for i, left in enumerate([60, 213, 366, 517, 668]):
    save(onboarding.crop((left, 1217, left + 115, 1322)), f"feature_{i}")

for i, left in enumerate([53, 209, 365, 521, 677]):
    save(home.crop((left, 489, left + 115, 588)), f"quick_{i}")

save(home.crop((42, 85, 142, 177)), "header_logo")
save(home.crop((70, 1083, 202, 1213)), "thumb_list")
save(home.crop((70, 1295, 202, 1424)), "thumb_mountains")
save(home.crop((70, 1503, 202, 1630)), "thumb_heart")

# Bulb art sits on the pinned card; paint out the overflow menu that overlaps it.
bulb = np.array(home.crop((500, 742, 801, 932)))
save(Image.fromarray(fill(bulb, [(250, 52, 276, 92)], scale=1)), "pinned_art")

# Purple wave behind the greeting: background becomes transparent, search field is cut away.
wave = np.array(home.crop((520, 160, 842, 410)).convert("RGBA"))
background = np.array((246, 244, 254))
distance = np.abs(wave[..., :3].astype(int) - background).max(axis=2)
wave[..., 3] = np.clip((distance - 5) * 30, 0, 255)
wave[198:, :281, 3] = 0
save(Image.fromarray(wave), "home_wave")


def icon(name, box):
    """Turns a flat icon into a white alpha mask that Compose can tint."""
    pixels = np.array(home.crop(box), float)
    corner = pixels[0, 0]
    distance = np.sqrt(((pixels - corner) ** 2).sum(axis=2))
    alpha = np.clip((distance - 12) / (np.percentile(distance, 98) - 12) * 255, 0, 255)
    out = np.full((*alpha.shape, 4), 255, np.uint8)
    out[..., 3] = alpha.astype(np.uint8)
    save(Image.fromarray(out), name)


icon("ic_gear", (756, 98, 804, 146))
icon("ic_crown", (566, 106, 604, 138))
icon("ic_search", (71, 388, 115, 432))
icon("ic_filter", (730, 390, 770, 430))
icon("ic_pin", (42, 676, 82, 718))
icon("ic_clock_section", (44, 985, 90, 1029))
icon("ic_clock", (85, 878, 109, 902))
icon("ic_nav_notes", (90, 1710, 140, 1756))
icon("ic_nav_folders", (294, 1710, 344, 1756))
icon("ic_nav_calendar", (500, 1710, 548, 1756))
icon("ic_nav_settings", (703, 1710, 753, 1756))

# Launcher icon: artwork inside the adaptive-icon safe zone.
art = Image.open("design/app_icon.webp").convert("RGBA")
canvas = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
art = art.crop(art.getbbox())
art.thumbnail((264, 264), Image.LANCZOS)
canvas.paste(art, ((432 - art.width) // 2, (432 - art.height) // 2), art)
save(canvas, "ic_launcher_foreground")
