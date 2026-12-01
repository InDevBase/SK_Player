#!/usr/bin/env python3
"""Generates design previews for the SK Player UI.

These are layout-accurate renders built from the app's Compose specs
(360dp portrait, 800x360dp landscape). They are design previews, not
device screenshots.
"""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math
import os

OUT = os.path.join(os.path.dirname(os.path.dirname(__file__)), "previews")
os.makedirs(OUT, exist_ok=True)

SS = 6  # pixels per dp on the 2x render canvas (3x density, then downscaled)

NAVY = (6, 13, 24, 255)
NAVY_2 = (11, 27, 46, 255)
PANEL = (13, 26, 43, 255)
PANEL_SOFT = (16, 32, 52, 255)
ACCENT = (67, 181, 255, 255)
ACCENT_DEEP = (23, 104, 245, 255)
TEXT = (247, 251, 255, 255)
TEXT2 = (147, 169, 192, 255)
TEXT3 = (120, 140, 160, 255)
BORDER = (255, 255, 255, 26)
NEW_RED = (255, 59, 78, 255)

FONT_DIR = "/usr/share/fonts/truetype/dejavu"
F_REG = os.path.join(FONT_DIR, "DejaVuSans.ttf")
F_BOLD = os.path.join(FONT_DIR, "DejaVuSans-Bold.ttf")

LOGO = Image.open(os.path.join(os.path.dirname(os.path.dirname(__file__)), "previews", "sk-logo.png")).convert("RGBA")


def dp(value):
    return int(round(value * SS))


def font(size_dp, bold=False):
    return ImageFont.truetype(F_BOLD if bold else F_REG, dp(size_dp))


def text(draw, xy, value, size=13, color=TEXT, bold=False, anchor="la"):
    draw.text((dp(xy[0]), dp(xy[1])), value, font=font(size, bold), fill=color, anchor=anchor)


def text_w(value, size=13, bold=False):
    return font(size, bold).getlength(value) / SS


def flatten(canvas, base):
    out = Image.new("RGBA", canvas.size, base)
    out.alpha_composite(canvas)
    return out


def vgrad(size, top, bottom):
    w, h = size
    base = Image.new("RGBA", (1, h))
    for y in range(h):
        t = y / max(1, h - 1)
        base.putpixel((0, y), tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(4)))
    return base.resize((w, h))


def rounded_mask(size, radius):
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, size[0] - 1, size[1] - 1], radius, fill=255)
    return mask


def paste_rounded(canvas, image, box, radius):
    x, y, w, h = box
    image = image.resize((w, h))
    image.putalpha(rounded_mask((w, h), radius))
    canvas.alpha_composite(image, (x, y))


def circle(draw, center, radius, fill=None, outline=None, width=1):
    cx, cy = center
    draw.ellipse([dp(cx - radius), dp(cy - radius), dp(cx + radius), dp(cy + radius)], fill=fill, outline=outline, width=width)


def line(draw, points, color, width=1):
    draw.line([(dp(x), dp(y)) for x, y in points], fill=color, width=dp(width))


def rounded(draw, box, radius, fill=None, outline=None, width=1):
    x, y, w, h = box
    draw.rounded_rectangle(
        [dp(x), dp(y), dp(x + w), dp(y + h)],
        radius=dp(radius), fill=fill, outline=outline, width=max(1, dp(width)),
    )


def logo(canvas, x, y, size):
    img = LOGO.resize((dp(size), dp(size)), Image.LANCZOS)
    canvas.alpha_composite(img, (dp(x), dp(y)))


# ---------------------------------------------------------------- icons ----
def icon_search(draw, cx, cy, s=10, color=TEXT):
    draw.ellipse([dp(cx - s * 0.55), dp(cy - s * 0.55), dp(cx + s * 0.35), dp(cy + s * 0.35)], outline=color, width=dp(1.7))
    line(draw, [(cx + s * 0.3, cy + s * 0.3), (cx + s * 0.75, cy + s * 0.75)], color, 1.8)


def icon_globe(draw, cx, cy, s=10, color=TEXT):
    draw.ellipse([dp(cx - s * 0.62), dp(cy - s * 0.62), dp(cx + s * 0.62), dp(cy + s * 0.62)], outline=color, width=dp(1.4))
    draw.ellipse([dp(cx - s * 0.28), dp(cy - s * 0.62), dp(cx + s * 0.28), dp(cy + s * 0.62)], outline=color, width=dp(1.2))
    line(draw, [(cx - s * 0.62, cy), (cx + s * 0.62, cy)], color, 1.2)


def icon_gear(draw, cx, cy, s=10, color=TEXT):
    draw.ellipse([dp(cx - s * 0.38), dp(cy - s * 0.38), dp(cx + s * 0.38), dp(cy + s * 0.38)], outline=color, width=dp(1.8))
    for i in range(8):
        a = i * math.pi / 4
        x1, y1 = cx + math.cos(a) * s * 0.62, cy + math.sin(a) * s * 0.62
        x2, y2 = cx + math.cos(a) * s * 0.92, cy + math.sin(a) * s * 0.92
        line(draw, [(x1, y1), (x2, y2)], color, 2.1)


def icon_more(draw, cx, cy, s=10, color=TEXT):
    for dx in (-0.5, 0, 0.5):
        draw.ellipse([dp(cx + dx * s - 1.2), dp(cy - 1.2), dp(cx + dx * s + 1.2), dp(cy + 1.2)], fill=color)


def icon_chevron(draw, cx, cy, s=6, color=TEXT):
    line(draw, [(cx - s * 0.35, cy - s * 0.55), (cx + s * 0.35, cy), (cx - s * 0.35, cy + s * 0.55)], color, 1.7)


def icon_back(draw, cx, cy, s=10, color=TEXT):
    line(draw, [(cx + s * 0.3, cy), (cx - s * 0.45, cy)], color, 1.9)
    line(draw, [(cx - s * 0.05, cy - s * 0.45), (cx - s * 0.5, cy)], color, 1.9)
    line(draw, [(cx - s * 0.05, cy + s * 0.45), (cx - s * 0.5, cy)], color, 1.9)


def icon_lock(draw, cx, cy, s=10, color=TEXT):
    rounded(draw, (cx - s * 0.55, cy - s * 0.1, s * 1.1, s * 0.72), 2, outline=color, width=1.6)
    draw.arc([dp(cx - s * 0.38), dp(cy - s * 0.62), dp(cx + s * 0.38), dp(cy + s * 0.12)], 180, 360, fill=color, width=dp(1.6))


def icon_skip(draw, cx, cy, s=10, color=TEXT, forward=True):
    d = 1 if forward else -1
    draw.polygon([(dp(cx - d * s * 0.45), dp(cy - s * 0.5)), (dp(cx + d * s * 0.35), dp(cy)), (dp(cx - d * s * 0.45), dp(cy + s * 0.5))], fill=color)
    line(draw, [(cx + d * s * 0.52, cy - s * 0.5), (cx + d * s * 0.52, cy + s * 0.5)], color, 2.0)


def icon_ten(draw, cx, cy, s=10, color=TEXT, forward=True):
    d = 1 if forward else -1
    draw.arc([dp(cx - s * 0.5), dp(cy - s * 0.5), dp(cx + s * 0.5), dp(cy + s * 0.5)], 40, 320, fill=color, width=dp(1.5))
    # arrow head
    ax = cx + d * s * 0.5
    draw.polygon([(dp(ax - d * 2.6), dp(cy - s * 0.36)), (dp(ax + d * 1.4), dp(cy - s * 0.5)), (dp(ax - d * 0.4), dp(cy - s * 0.02))], fill=color)
    text(draw, (cx, cy + 0.5), "10", size=6.2, color=color, bold=True, anchor="mm")


def icon_play(draw, cx, cy, s=10, color=(255, 255, 255, 255)):
    draw.polygon([(dp(cx - s * 0.35), dp(cy - s * 0.52)), (dp(cx + s * 0.55), dp(cy)), (dp(cx - s * 0.35), dp(cy + s * 0.52))], fill=color)


def icon_pause(draw, cx, cy, s=10, color=(255, 255, 255, 255)):
    rounded(draw, (cx - s * 0.42, cy - s * 0.52, s * 0.26, s * 1.04), 1.4, fill=color)
    rounded(draw, (cx + s * 0.16, cy - s * 0.52, s * 0.26, s * 1.04), 1.4, fill=color)


def icon_pip(draw, cx, cy, s=10, color=TEXT):
    rounded(draw, (cx - s * 0.62, cy - s * 0.48, s * 1.24, s * 0.96), 2, outline=color, width=1.5)
    rounded(draw, (cx + s * 0.02, cy + s * 0.02, s * 0.56, s * 0.38), 1.2, fill=color)


def icon_fullscreen(draw, cx, cy, s=10, color=TEXT, inward=True):
    for dx in (-1, 1):
        for dy in (-1, 1):
            x = cx + dx * s * 0.55
            y = cy + dy * s * 0.55
            if inward:
                line(draw, [(x, y - dy * s * 0.38), (x, y)], color, 1.7)
                line(draw, [(x - dx * s * 0.38, y), (x, y)], color, 1.7)
            else:
                line(draw, [(x, y + dy * s * 0.38), (x, y)], color, 1.7)
                line(draw, [(x + dx * s * 0.38, y), (x, y)], color, 1.7)


def icon_folder(draw, cx, cy, s=10, color=ACCENT):
    rounded(draw, (cx - s * 0.62, cy - s * 0.36, s * 1.24, s * 0.82), 2.2, fill=color)
    rounded(draw, (cx - s * 0.62, cy - s * 0.55, s * 0.6, s * 0.35), 1.8, fill=color)


def icon_aspect(draw, cx, cy, s=10, color=TEXT):
    rounded(draw, (cx - s * 0.78, cy - s * 0.5, s * 1.56, s * 0.9), 1.6, outline=color, width=1.25)
    line(draw, [(cx - s * 0.78, cy + s * 0.08), (cx + s * 0.78, cy + s * 0.08)], color, 1.1)


def icon_check(draw, cx, cy, s=10, color=ACCENT):
    line(draw, [(cx - s * 0.46, cy + 0.1), (cx - s * 0.12, cy + s * 0.4), (cx + s * 0.5, cy - s * 0.38)], color, 1.5)


# ------------------------------------------------------------- surfaces ----
def glass_button(canvas, draw, cx, cy, radius=20, active=False):
    if active:
        g = vgrad((dp(radius * 2), dp(radius * 2)), ACCENT, ACCENT_DEEP)
        paste_rounded(canvas, g, (dp(cx - radius), dp(cy - radius), dp(radius * 2), dp(radius * 2)), dp(radius))
    else:
        circle(draw, (cx, cy), radius, fill=(18, 29, 44, 255), outline=(46, 58, 74, 255), width=dp(1))
        circle(draw, (cx, cy), radius, outline=(52, 64, 82, 255), width=dp(1))


def new_badge(draw, x, y, scale=1.0):
    label = "NEW"
    w = text_w(label, 8, True) + 8 * scale
    h = 12 * scale
    rounded(draw, (x, y, w, h), h / 2, fill=NEW_RED)
    text(draw, (x + w / 2, y + h / 2 + 0.2), label, size=8 * scale, color=(255, 255, 255, 255), bold=True, anchor="mm")
    return w


def watched_chip(draw, x, y):
    rounded(draw, (x, y, 48, 14), 3.5, fill=(10, 20, 36, 255))
    icon_check(draw, x + 6.5, y + 7, 5.2)
    text(draw, (x + 13, y + 7.2), "Watched", size=8, color=(255, 255, 255, 255), anchor="lm")


def split_name(value, max_w, size=13, bold=True):
    def fits(candidate):
        return text_w(candidate, size, bold) <= max_w

    if fits(value):
        return [value]

    limit = 0
    for i in range(1, len(value) + 1):
        if fits(value[:i]):
            limit = i
        else:
            break

    cut = max(value.rfind(".", 0, limit), value.rfind(" ", 0, limit))
    if cut > limit * 0.45:
        first = value[:cut + 1]
    else:
        first = value[:limit]
    rest = value[len(first):].lstrip(". ")
    if not fits(rest):
        while rest and not fits(rest + "…"):
            rest = rest[:-1]
        rest = rest + "…"
    return [first, rest]


def status_bar(draw, w=360, dark=True):
    text(draw, (18, 14), "9:41", size=11, color=TEXT, bold=True, anchor="lm")
    # signal, wifi, battery
    for i, h in enumerate((4, 6, 8, 10)):
        rounded(draw, (w - 74 + i * 5, 17 - h / 2, 3, h), 1, fill=TEXT)
    draw.arc([dp(w - 54), dp(8), dp(w - 38), dp(22)], 210, 330, fill=TEXT, width=dp(1.4))
    rounded(draw, (w - 31, 9, 17, 9), 2.4, outline=TEXT, width=1.2)
    rounded(draw, (w - 29.5, 10.5, 12, 6), 1.2, fill=TEXT)
    rounded(draw, (w - 13, 11.4, 2, 3.6), 1, fill=TEXT)


# ------------------------------------------------------------ home page ----
def folder_thumb(canvas, draw, x, y, size, hue):
    g = vgrad((dp(size), dp(size)), (26, 62, 96, 255), (12, 30, 50, 255))
    paste_rounded(canvas, g, (dp(x), dp(y), dp(size), dp(size)), dp(15))
    # fold preview
    rounded(draw, (x + 6, y + 8, size - 12, size - 16), 3, fill=(30, 47, 68, 255))
    circle(draw, (x + size * 0.62, y + size * 0.36), size * 0.16, fill=hue)
    line(draw, [(x + 6, y + size * 0.66), (x + size * 0.4, y + size * 0.5), (x + size * 0.62, y + size * 0.72), (x + size - 6, y + size * 0.58)], (7, 15, 27, 255), 2)
    rounded(draw, (x + size - 19, y + size - 19, 16, 16), 8, fill=(9, 19, 33, 255), outline=(48, 61, 78, 255), width=1)
    icon_folder(draw, x + size - 11, y + size - 11, 4.4)


def make_home():
    W, H = 360, 800
    canvas = vgrad((dp(W), dp(H)), NAVY, NAVY_2).convert("RGBA")
    draw = ImageDraw.Draw(canvas)
    status_bar(draw)

    logo(canvas, 16, 40, 30)
    text(draw, (54, 44), "SK Player", 21, TEXT, True, "lm")
    text(draw, (54, 62), "8 folders · 61 videos", 10.5, TEXT2, anchor="lm")
    for cx in (240, 288, 336):
        circle(draw, (cx, 55), 16, fill=(18, 29, 44, 255))
    icon_globe(draw, 240, 55, 8.6)
    icon_search(draw, 288, 55, 8.6)
    icon_gear(draw, 336, 55, 8.6)

    folders = [
        ("Movies", 18, "2 NEW"),
        ("Downloads", 12, ""),
        ("WhatsApp Video", 9, ""),
        ("Camera", 7, ""),
        ("Screen Recorder", 4, "1 NEW"),
        ("Telegram", 3, ""),
        ("Instagram", 6, ""),
        ("Edited", 2, ""),
    ]
    y = 96
    for i, (name, count, tag) in enumerate(folders):
        folder_thumb(canvas, draw, 16, y + 8, 50, ACCENT if i % 2 == 0 else ACCENT_DEEP)
        text(draw, (78, y + 24), name, 14.5, TEXT, True, "lm")
        nw = text_w(name, 14.5, True)
        if tag:
            new_badge(draw, 78 + nw + 8, y + 16.5)
        text(draw, (78, y + 43), f"{count} videos", 10.5, TEXT2, anchor="lm")
        icon_chevron(draw, 337, y + 33, 5, (150, 170, 190, 255))
        line(draw, [(80, y + 66), (344, y + 66)], (30, 39, 53, 255), 1)
        y += 66

    canvas = flatten(canvas, NAVY)
    canvas = canvas.resize((W * 3, H * 3), Image.LANCZOS)
    canvas.convert("RGB").save(os.path.join(OUT, "home.png"), quality=95)
    return canvas


# ---------------------------------------------------------- folder page ----
def video_thumb(canvas, draw, x, y, w, h, kind):
    if kind == "space":
        g = vgrad((dp(w), dp(h)), (24, 52, 86, 255), (7, 16, 28, 255))
        paste_rounded(canvas, g, (dp(x), dp(y), dp(w), dp(h)), dp(12))
        circle(draw, (x + w * 0.68, y + h * 0.34), 9, fill=(120, 196, 255, 255))
        circle(draw, (x + w * 0.68, y + h * 0.34), 14, outline=(52, 100, 140, 255), width=1)
        line(draw, [(x, y + h * 0.78), (x + w * 0.34, y + h * 0.6), (x + w * 0.62, y + h * 0.8), (x + w, y + h * 0.66), (x + w, y + h)], (5, 11, 20, 255), 2)
        for sx, sy in ((0.14, 0.2), (0.3, 0.34), (0.46, 0.14), (0.82, 0.7), (0.22, 0.5)):
            circle(draw, (x + w * sx, y + h * sy), 0.7, fill=(220, 238, 252, 255))
    elif kind == "city":
        g = vgrad((dp(w), dp(h)), (52, 40, 78, 255), (10, 14, 26, 255))
        paste_rounded(canvas, g, (dp(x), dp(y), dp(w), dp(h)), dp(12))
        for bx in (0.08, 0.2, 0.34, 0.5, 0.64, 0.78):
            bh = h * (0.28 + ((bx * 37) % 0.3))
            rounded(draw, (x + w * bx, y + h - bh, w * 0.11, bh), 1, fill=(8, 13, 24, 255))
            for wy in range(int((bh / h) * 4)):
                circle(draw, (x + w * bx + w * 0.04, y + h - bh + 5 + wy * 5), 0.7, fill=(255, 214, 140, 255))
        circle(draw, (x + w * 0.84, y + h * 0.22), 6, fill=(255, 236, 190, 255))
    elif kind == "desert":
        g = vgrad((dp(w), dp(h)), (96, 62, 36, 255), (20, 16, 20, 255))
        paste_rounded(canvas, g, (dp(x), dp(y), dp(w), dp(h)), dp(12))
        draw.polygon([(dp(x), dp(y + h * 0.72)), (dp(x + w * 0.4), dp(y + h * 0.48)), (dp(x + w * 0.68), dp(y + h * 0.7)), (dp(x + w), dp(y + h * 0.55)), (dp(x + w), dp(y + h)), (dp(x), dp(y + h))], fill=(14, 12, 16, 255))
        circle(draw, (x + w * 0.3, y + h * 0.26), 8, fill=(255, 200, 140, 255))
    else:
        g = vgrad((dp(w), dp(h)), (18, 44, 62, 255), (6, 13, 22, 255))
        paste_rounded(canvas, g, (dp(x), dp(y), dp(w), dp(h)), dp(12))
        circle(draw, (x + w * 0.5, y + h * 0.45), 12, fill=(67, 181, 255, 255))
        for a in range(0, 360, 45):
            line(draw, [(x + w * 0.5 + math.cos(math.radians(a)) * 18, y + h * 0.45 + math.sin(math.radians(a)) * 18),
                        (x + w * 0.5 + math.cos(math.radians(a)) * 26, y + h * 0.45 + math.sin(math.radians(a)) * 26)], (200, 220, 240, 255), 1)


def make_folder():
    W, H = 360, 800
    canvas = vgrad((dp(W), dp(H)), NAVY, NAVY_2).convert("RGBA")
    draw = ImageDraw.Draw(canvas)
    status_bar(draw)

    circle(draw, (30, 55), 17, fill=(18, 29, 44, 255))
    icon_back(draw, 30, 55, 9)
    text(draw, (54, 45), "Movies", 21, TEXT, True, "lm")
    text(draw, (54, 65), "18 videos", 10.5, TEXT2, anchor="lm")
    circle(draw, (334, 55), 17, fill=(18, 29, 44, 255))
    icon_gear(draw, 334, 55, 9)

    items = [
        ("Interstellar.2014.1080p.BluRay.mkv", "1080p · 4.2 GB · 2 days ago", "2:49:12", "new", None, "space"),
        ("Inception.2010.1080p.mkv", "1080p · 3.1 GB · 4 days ago", "2:28:07", "new", None, "city"),
        ("The.Dark.Knight.2008.1080p.mp4", "1080p · 2.9 GB · 1 week ago", "2:32:13", "watched", None, "city"),
        ("Dune.Part.Two.2024.2160p.mkv", "2160p · 8.4 GB · 3 weeks ago", "2:46:02", "progress", 0.42, "desert"),
        ("Oppenheimer.2023.1080p.mp4", "1080p · 3.6 GB · 1 month ago", "3:00:49", "", None, "space"),
        ("Arrival.2016.1080p.mkv", "1080p · 2.2 GB · 1 month ago", "1:56:30", "watched", None, "space"),
    ]
    y = 100
    for name, meta, dur, state, progress, art in items:
        video_thumb(canvas, draw, 16, y + 8, 132, 74, art)
        if state == "new":
            new_badge(draw, 22, y + 13)
        if state == "watched":
            watched_chip(draw, 22, y + 63)
        rounded(draw, (108, y + 63, 34, 13), 3, fill=(0, 0, 0, 255))
        text(draw, (125, y + 69.5), dur, 7.6, (255, 255, 255, 255), True, "mm")
        if progress:
            line(draw, [(16, y + 81), (148, y + 81)], (120, 132, 146, 255), 2.4)
            line(draw, [(16, y + 81), (16 + 132 * progress, y + 81)], ACCENT, 2.4)

        lines = split_name(name, 148, 13, True)
        for index, chunk in enumerate(lines):
            text(draw, (162, y + 25 + index * 15), chunk, 13, TEXT, True, "lm")
        text(draw, (162, y + 25 + len(lines) * 15 + 8), meta, 10, TEXT2, anchor="lm")
        icon_more(draw, 331, y + 37, 8, (150, 170, 190, 255))
        line(draw, [(162, y + 88), (344, y + 88)], (30, 39, 53, 255), 1)
        y += 94

    canvas = flatten(canvas, NAVY)
    canvas = canvas.resize((W * 3, H * 3), Image.LANCZOS)
    canvas.convert("RGB").save(os.path.join(OUT, "folder.png"), quality=95)
    return canvas


# ---------------------------------------------------------- player page ----
def make_player():
    W, H = 800, 360
    canvas = Image.new("RGBA", (dp(W), dp(H)), (0, 0, 0, 255))
    draw = ImageDraw.Draw(canvas)

    vw, vh = 640, 360
    vx = (W - vw) / 2
    art = vgrad((dp(vw), dp(vh)), (10, 34, 54, 255), (3, 8, 15, 255)).convert("RGBA")
    ad = ImageDraw.Draw(art)

    # stars
    import random
    random.seed(11)
    for _ in range(150):
        sx = random.randint(0, dp(vw) - 1)
        sy = random.randint(0, int(dp(vh) * 0.62))
        r = random.choice([0, 0, 0, 1])
        a = random.randint(40, 170)
        ad.ellipse([sx - r, sy - r, sx + r, sy + r], fill=(220, 240, 255, a))

    # planet glow
    glow = Image.new("RGBA", (dp(vw), dp(vh)), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    pcx, pcy, pr = dp(vw * 0.66), dp(vh * 0.40), dp(52)
    gd.ellipse([pcx - pr * 2, pcy - pr * 2, pcx + pr * 2, pcy + pr * 2], fill=(67, 181, 255, 120))
    glow = glow.filter(ImageFilter.GaussianBlur(dp(34)))
    art.alpha_composite(glow)
    ad = ImageDraw.Draw(art)
    ad.ellipse([pcx - pr, pcy - pr, pcx + pr, pcy + pr], fill=(116, 196, 255, 255))
    ad.ellipse([pcx - pr * 0.86, pcy - pr * 0.86, pcx + pr * 0.86, pcy + pr * 0.86], fill=(150, 214, 255, 120))
    ad.ellipse([pcx - pr, pcy - pr, pcx + pr, pcy + pr], outline=(220, 245, 255, 200), width=dp(1.2))

    # mountains
    ad.polygon([
        (0, dp(vh * 0.78)), (dp(vw * 0.16), dp(vh * 0.62)), (dp(vw * 0.3), dp(vh * 0.76)),
        (dp(vw * 0.46), dp(vh * 0.58)), (dp(vw * 0.64), dp(vh * 0.78)), (dp(vw * 0.8), dp(vh * 0.66)),
        (dp(vw), dp(vh * 0.8)), (dp(vw), dp(vh)), (0, dp(vh)),
    ], fill=(4, 10, 17, 245))
    ad.polygon([
        (0, dp(vh * 0.88)), (dp(vw * 0.24), dp(vh * 0.76)), (dp(vw * 0.42), dp(vh * 0.9)),
        (dp(vw * 0.62), dp(vh * 0.74)), (dp(vw * 0.84), dp(vh * 0.9)), (dp(vw), dp(vh * 0.82)),
        (dp(vw), dp(vh)), (0, dp(vh)),
    ], fill=(2, 6, 11, 255))

    canvas.alpha_composite(art, (dp(vx), 0))
    draw = ImageDraw.Draw(canvas)

    # top scrim
    top = vgrad((dp(W), dp(96)), (5, 10, 18, 235), (5, 10, 18, 0))
    canvas.alpha_composite(top, (0, 0))
    bottom = vgrad((dp(W), dp(150)), (5, 11, 20, 0), (5, 11, 20, 245))
    canvas.alpha_composite(bottom, (0, dp(H - 150)))
    draw = ImageDraw.Draw(canvas)

    # top bar
    glass_button(canvas, draw, 30, 32, 23)
    icon_back(draw, 30, 32, 9)
    logo(canvas, 58, 16, 32)
    text(draw, (100, 26), "Interstellar.2014.1080p.BluRay.mkv", 13.5, TEXT, True, "lm")
    text(draw, (100, 45), "1920×1080  ·  4.2 GB  ·  2:49:12", 9.6, TEXT2, anchor="lm")

    for cx, kind in ((618, "sub"), (668, "gear"), (718, "more")):
        glass_button(canvas, draw, cx, 32, 23)
    text(draw, (618, 32), "CC", 8.4, TEXT, True, "mm")
    icon_gear(draw, 668, 32, 8.4)
    icon_more(draw, 718, 32, 8.4)

    # centre pause
    cx, cy, r = 400, 152, 36
    circle(draw, (cx, cy), r + 1.5, fill=None, outline=(67, 181, 255, 200), width=dp(1.6))
    circle(draw, (cx, cy), r, fill=(9, 18, 30, 225))
    circle(draw, (cx, cy), r - 6, fill=(255, 255, 255, 18))
    icon_pause(draw, cx, cy, 18)

    # timeline
    text(draw, (18, 256), "00:42", 11, TEXT, True, "lm")
    text(draw, (782, 256), "2:49:12", 11, TEXT, True, "rm")
    line(draw, [(70, 256), (730, 256)], (112, 124, 138, 255), 2.4)
    line(draw, [(70, 256), (70 + 660 * 0.27, 256)], (178, 188, 200, 255), 2.4)
    bx = 70 + 660 * 0.245
    line(draw, [(70, 256), (bx, 256)], ACCENT, 2.4)
    line(draw, [(bx - 20, 256), (bx, 256)], ACCENT_DEEP, 2.4)
    circle(draw, (bx, 256), 6.5, fill=(67, 181, 255, 255))
    circle(draw, (bx, 256), 4.2, fill=(255, 255, 255, 255))

    # transport row (matches SpaceBetween layout: pad 14, widths 40/52)
    widths = [48, 48, 48, 64, 48, 48, 48, 48]
    pad = 20
    gaps = (W - pad * 2 - sum(widths)) / (len(widths) - 1)
    x = pad
    centers = []
    for w in widths:
        centers.append(x + w / 2)
        x += w + gaps

    y = 312
    glass_button(canvas, draw, centers[0], y, 24)
    icon_lock(draw, centers[0], y, 11.5)
    glass_button(canvas, draw, centers[1], y, 24)
    icon_skip(draw, centers[1], y, 11.5, forward=False)
    glass_button(canvas, draw, centers[2], y, 24)
    icon_ten(draw, centers[2], y, 10.8, forward=False)
    glass_button(canvas, draw, centers[3], y, 32, active=True)
    icon_pause(draw, centers[3], y, 15)
    glass_button(canvas, draw, centers[4], y, 24)
    icon_ten(draw, centers[4], y, 10.8, forward=True)
    glass_button(canvas, draw, centers[5], y, 24)
    icon_skip(draw, centers[5], y, 11.5, forward=True)
    glass_button(canvas, draw, centers[6], y, 24)
    icon_pip(draw, centers[6], y, 10.8)
    glass_button(canvas, draw, centers[7], y, 24)
    icon_aspect(draw, centers[7], y - 3, 8.6)
    text(draw, (centers[7], y + 9), "CROP", 4.8, TEXT, True, "mm")

    canvas = flatten(canvas, (0, 0, 0, 255))
    canvas = canvas.resize((W * 3, H * 3), Image.LANCZOS)
    canvas.convert("RGB").save(os.path.join(OUT, "player.png"), quality=95)
    return canvas


def make_network():
    W, H = 360, 800
    canvas = vgrad((dp(W), dp(H)), NAVY, NAVY_2).convert("RGBA")
    draw = ImageDraw.Draw(canvas)
    status_bar(draw)

    circle(draw, (30, 55), 17, fill=(18, 29, 44, 255))
    icon_back(draw, 30, 55, 9)
    logo(canvas, 52, 40, 30)
    text(draw, (92, 45), "Network stream", 20, TEXT, True, "lm")
    text(draw, (92, 65), "Direct video link", 10.5, TEXT2, anchor="lm")

    # info card
    rounded(draw, (16, 100, 328, 76), 20, fill=PANEL_SOFT, outline=BORDER, width=1)
    rounded(draw, (30, 116, 42, 42), 14, fill=(30, 58, 88, 255))
    # link glyph
    draw.arc([dp(44), dp(129), dp(54), dp(139)], 300, 120, fill=ACCENT, width=dp(1.8))
    draw.arc([dp(50), dp(135), dp(60), dp(145)], 120, 300, fill=ACCENT, width=dp(1.8))
    line(draw, [(50, 137), (54, 133)], ACCENT, 1.6)
    text(draw, (84, 123), "Paste a video link", 15, TEXT, True, "lm")
    text(draw, (84, 143), "MP4, MKV, WebM, HLS (.m3u8), DASH (.mpd)", 9.2, TEXT2, anchor="lm")
    text(draw, (84, 157), "or RTSP.", 9.2, TEXT2, anchor="lm")

    # url field
    rounded(draw, (16, 192, 328, 54), 16, fill=(10, 22, 38, 255), outline=(52, 74, 98, 255), width=1)
    draw.arc([dp(32), dp(211), dp(42), dp(221)], 300, 120, fill=ACCENT, width=dp(1.6))
    draw.arc([dp(37), dp(216), dp(47), dp(226)], 120, 300, fill=ACCENT, width=dp(1.6))
    text(draw, (56, 219), "https://cdn.example.com/trailer.mp4", 11, TEXT, anchor="lm")
    text(draw, (331, 219), "×", 13, TEXT2, anchor="mm")

    # play button
    g = vgrad((dp(328), dp(50)), ACCENT, ACCENT_DEEP)
    paste_rounded(canvas, g, (dp(16), dp(260), dp(328), dp(50)), dp(16))
    label = "Play stream"
    label_w = text_w(label, 13.5, True)
    group_start = 180 - (13 + 8 + label_w) / 2
    icon_play(draw, group_start + 6, 285, 6.2)
    text(draw, (group_start + 13 + 8, 285), label, 13.5, (255, 255, 255, 255), True, "lm")

    # paste button
    rounded(draw, (16, 322, 328, 48), 16, fill=(18, 29, 44, 255), outline=(56, 74, 96, 255), width=1)
    rounded(draw, (150, 338, 14, 16), 2, outline=TEXT, width=1)
    rounded(draw, (154, 342, 9, 10), 1.5, fill=TEXT)
    text(draw, (206, 346), "Paste Link", 13, TEXT, True, "mm")

    # clipboard card
    rounded(draw, (16, 388, 328, 62), 16, fill=PANEL, outline=BORDER, width=1)
    rounded(draw, (30, 404, 16, 16), 2, outline=ACCENT, width=1)
    rounded(draw, (34, 408, 10, 10), 1.5, fill=ACCENT)
    text(draw, (58, 404), "Link on clipboard", 12, TEXT, True, "lm")
    text(draw, (58, 421), "https://cdn.example.com/trailer.mp4", 9.5, TEXT2, anchor="lm")
    text(draw, (322, 412), "USE", 9, ACCENT, True, "rm")

    text(draw, (20, 482), "Playback opens in the landscape player and uses the same", 9.5, TEXT3, anchor="lm")
    text(draw, (20, 496), "Media3 engine as your local videos.", 9.5, TEXT3, anchor="lm")

    canvas = flatten(canvas, NAVY)
    canvas = canvas.resize((W * 3, H * 3), Image.LANCZOS)
    canvas.convert("RGB").save(os.path.join(OUT, "network.png"), quality=95)


if __name__ == "__main__":
    make_home()
    make_folder()
    make_player()
    make_network()
    print("written to", OUT)
