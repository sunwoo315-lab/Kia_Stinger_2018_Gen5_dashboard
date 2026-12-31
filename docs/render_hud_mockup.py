# -*- coding: utf-8 -*-
"""F1 page 1 background + HUD / NowPlaying overlay mockups (Pillow)."""
import math, os
from PIL import Image, ImageDraw, ImageFont

S = 2
W, H = 800, 480

# F1 palette (Ui.java)
F1_BG = 0x050607
F1_PANEL = 0x111417
F1_EDGE = 0x2c3237
F1_INK = 0xf2f0ec
F1_DIM = 0x959b9f
F1_RED = 0xff3b30
F1_AMBER = 0xffd21f
F1_CYAN = 0x5bc8f5
F1_GREEN = 0x8fe3b4
F1_TRACK = 0x1b2024

# HUD / NowPlaying palette (Gx.java)
GX_INK = 0xf4f2ee
GX_SOFT = 0xc4c1ba
GX_DIM = 0xa19f99
GX_MUTE = 0x6f6e6a
GX_EDGE = 0x474b52
CARD = 0x15171a
KEY = 0x23262b

FONT_R = r"C:\Windows\Fonts\malgun.ttf"
FONT_B = r"C:\Windows\Fonts\malgunbd.ttf"
_fc = {}
def font(size, bold=False):
    key = (round(size * S, 2), bold)
    if key not in _fc:
        _fc[key] = ImageFont.truetype(FONT_B if bold else FONT_R, max(1, int(round(size * S))))
    return _fc[key]

def rgb(c, a=None):
    if isinstance(c, tuple):
        return c
    r, g, b = (c >> 16) & 255, (c >> 8) & 255, c & 255
    return (r, g, b) if a is None else (r, g, b, a)

def p(v):
    return int(round(v * S))

class Canvas:
    def __init__(self, img, draw, ox=0, oy=0):
        self.img, self.d, self.ox, self.oy = img, draw, ox, oy
    def rect(self, x, y, w, h, r, col, outline=None, ow=1):
        box = [p(self.ox + x), p(self.oy + y), p(self.ox + x + w) - 1, p(self.oy + y + h) - 1]
        self.d.rounded_rectangle(box, radius=p(r), fill=rgb(col) if col is not None else None,
                                 outline=rgb(outline) if outline is not None else None,
                                 width=max(1, p(ow)) if outline is not None else 0)
    def line(self, pts, col, width):
        pp = [(p(self.ox + x), p(self.oy + y)) for x, y in pts]
        wpx = max(1, int(round(width * S)))
        self.d.line(pp, fill=rgb(col), width=wpx, joint="curve")
        for x, y in pp:
            rr = wpx / 2
            self.d.ellipse([x - rr, y - rr, x + rr, y + rr], fill=rgb(col))
    def circle(self, x, y, r, col):
        self.d.ellipse([p(self.ox + x - r), p(self.oy + y - r), p(self.ox + x + r), p(self.oy + y + r)], fill=rgb(col))
    def ellipse(self, x, y, w, h, col):
        self.d.ellipse([p(self.ox + x), p(self.oy + y), p(self.ox + x + w), p(self.oy + y + h)], fill=rgb(col))
    def text(self, s, x, y, size, col, bold=False, align='l', maxw=None):
        f = font(size, bold)
        w = self.d.textlength(s, font=f) / S
        if maxw is not None and w > maxw and w > 0:
            k = maxw / w
            size = size * k
            f = font(size, bold)
            w = self.d.textlength(s, font=f) / S
        a = {'l': 'ls', 'c': 'ms', 'r': 'rs'}[align]
        self.d.text((p(self.ox + x), p(self.oy + y)), s, font=f, fill=rgb(col), anchor=a)
        return w
    def val(self, v, u, x, y, size, usize, col, align='l', maxw=9999):
        if v is None:
            return self.text("—", x, y - size * .35, size, F1_DIM, False, align, maxw)
        v = str(v)
        f = font(size, True); fu = font(usize, False)
        a = self.d.textlength(v, font=f) / S
        unit = u is not None and len(str(u)) > 0
        b = (self.d.textlength(str(u), font=fu) / S + 4) if unit else 0
        k = min(1.0, maxw / (a + b)) if a + b > 0 else 1
        a *= k; b *= k
        if align == 'l': l = x
        elif align == 'c': l = x - (a + b) / 2
        else: l = x - (a + b)
        self.text(v, l, y, size * k, col, True, 'l', None)
        if unit:
            self.text(str(u), l + a + 4 * k, y, usize * k, F1_DIM, False, 'l', None)
        return a + b

# ---------------------------------------------------------------- F1 page 1
def arc_gauge(c, cx, cy, r, inner, lo, hi, frac, title, value, unit):
    frac = max(0.0, min(1.0, frac))
    seg = 48
    bw = max(5.0, r * 0.055)
    for i in range(seg):
        a = math.radians(140 + i * 260.0 / (seg - 1))
        x = cx + math.cos(a) * r; y = cy + math.sin(a) * r
        on = i <= round(frac * (seg - 1))
        col = (F1_CYAN if i < seg * .60 else F1_AMBER if i < seg * .84 else F1_RED) if on else F1_TRACK
        c.rect(x - bw / 2, y - bw / 2, bw, bw, bw / 2, col)
    la, ra = math.radians(140), math.radians(40)
    off = r + bw + 11
    c.text(lo, cx + math.cos(la) * off, cy + math.sin(la) * off, 13, F1_DIM, False, 'c', 46)
    c.text(hi, cx + math.cos(ra) * off, cy + math.sin(ra) * off, 13, F1_DIM, False, 'c', 46)
    na = math.radians(140 + frac * 260)
    c.line([(cx + math.cos(na) * (r - inner * .25), cy + math.sin(na) * (r - inner * .25)),
            (cx + math.cos(na) * (r - bw), cy + math.sin(na) * (r - bw))], F1_INK, 2.5)
    c.circle(cx, cy, 5, F1_INK); c.circle(cx, cy, 2.5, F1_RED)
    c.text(title, cx, 116, 18, F1_DIM, True, 'c', 170)
    c.text(value, cx, 204, 48, F1_INK, True, 'c', 176)
    c.text(unit, cx, 227, 13, F1_DIM, False, 'c', 170)

def graph_box(c, x, y, w, h, title, value, unit, col, values, lo, hi, signed, mode, line_mode=False):
    c.rect(x, y, w, h, 12, F1_PANEL); c.rect(x, y, w, h, 12, None, F1_EDGE, 1)
    c.text(title, x + 14, y + 15, 12, F1_DIM, True, 'l', 70)
    c.val(value, unit, x + w - 12, y + 17, 15, 10, col, 'r', 150)
    gx0, gw, gy0, gh = x + 14, w - 28, y + 21, h - 24
    c.rect(gx0, gy0, gw, gh, 5, F1_TRACK)
    baseY = gy0 + gh * (1 - (0 - lo) / (hi - lo)) if signed else gy0 + gh
    if signed:
        c.rect(gx0, baseY - 0.5, gw, 1, 0, F1_DIM)
    if line_mode:
        return gx0, gy0, gw, gh
    n = len(values); step = gw / 40.0; bw = max(2.0, step - 1.2)
    for i, v in enumerate(values):
        cc = max(lo, min(hi, v))
        vy = gy0 + gh * (1 - (cc - lo) / (hi - lo))
        bx = gx0 + i * step
        top, bot = min(vy, baseY), max(vy, baseY)
        bc = (F1_AMBER if cc >= 0 else F1_CYAN) if mode == 0 else (F1_RED if cc >= 50 else F1_AMBER if cc >= 25 else F1_CYAN)
        c.rect(bx, top, bw, max(1.5, bot - top), 0, bc)
    return None

def f1_page1():
    img = Image.new("RGBA", (W * S, H * S), rgb(F1_BG) + (255,))
    d = ImageDraw.Draw(img)
    c = Canvas(img, d)
    # top bar
    c.rect(0, 0, W, 48, 0, F1_BG)
    c.rect(16, 10, 5, 28, 2, F1_RED)
    c.text("F1", 30, 32, 22, F1_INK, True, 'l', 120)
    tw = c.text("13:42", 96, 32, 16, F1_DIM, False, 'l', 300)
    c.text("2026. 12. 31. 목", 96 + tw + 8, 31, 12, F1_DIM, False, 'l', 100)
    for i in range(6):
        on = 2850 >= 2500 + i * 125
        col = (F1_AMBER if i < 3 else F1_RED) if on else F1_TRACK
        c.rect(244 + i * 30, 18, 26, 12, 3, col)
    # drive mode
    c.rect(428, 12, 104, 28, 14, F1_PANEL); c.rect(428, 12, 104, 28, 14, None, F1_EDGE, 1)
    c.text("SPORT", 480, 31, 13, F1_INK, True, 'c', 92)
    c.rect(540, 12, 110, 28, 14, F1_PANEL); c.rect(540, 12, 110, 28, 14, None, F1_EDGE, 1)
    c.text("● SYSTEM OK", 595, 31, 13, F1_GREEN, True, 'c', 98)
    c.rect(660, 12, 124, 28, 14, F1_PANEL); c.rect(660, 12, 124, 28, 14, None, F1_EDGE, 1)
    c.text("설정", 722, 31, 14, F1_DIM, True, 'c', 112)

    # RPM gauge
    c.rect(16, 54, 252, 192, 12, F1_PANEL); c.rect(16, 54, 252, 192, 12, None, F1_EDGE, 1)
    arc_gauge(c, 142, 162, 98, 82, "0", "6.8", 2850 / 6800.0, "RPM", "2,850", "×1000")
    # gear box
    c.rect(276, 54, 248, 90, 12, F1_PANEL); c.rect(276, 54, 248, 90, 12, None, F1_EDGE, 1)
    c.text("4", 338, 132, 70, F1_RED, True, 'c', 120)
    # lock line centered at 462, y74
    lw = c.d.textlength("락업", font=font(10, False)) / S
    vw = c.d.textlength("ON", font=font(17, True)) / S
    total = lw + 5 + vw
    lx = 462 - total / 2
    c.text("락업", lx, 74, 10, F1_DIM, False, 'l', 999)
    c.text("ON", lx + lw + 5, 74, 17, F1_GREEN, True, 'l', 999)
    c.text("순간분사량", 430, 103, 9, F1_DIM, False, 'c', 58)
    c.val("1,925", "cc/m", 430, 131, 14, 9, F1_INK, 'c', 58)
    c.text("순간 토크", 492, 103, 9, F1_DIM, False, 'c', 58)
    c.val("37.6", "Nm", 492, 131, 14, 9, F1_AMBER, 'c', 58)

    # middle graphs
    boost = []
    for i in range(36):
        boost.append(0.45 + 0.18 * math.sin(i * .36) + (0.12 if 12 < i < 26 else 0))
    graph_box(c, 276, 150, 248, 62, "BOOST", "+0.62", "bar", F1_AMBER, boost, -0.8, 1.4, True, 0)
    maf = []
    for i in range(36):
        maf.append(22 + 8 * math.sin(i * .22) + (6 if 10 < i < 28 else 0))
    graph_box(c, 276, 219, 248, 62, "공기량", "28.4", "g/s", F1_CYAN, maf, 0, 60, False, 1)
    dp = []
    for i in range(36):
        dp.append(16 + 3 * math.sin(i * .2) + (4 if 14 < i < 24 else 0))
    graph_box(c, 276, 288, 248, 62, "차압", "18", "hPa", F1_CYAN, dp, 0, 40, False, 1)
    # battery graph (voltage cyan + current amber in one card)
    bx, by, bw, bh = 276, 357, 248, 62
    c.rect(bx, by, bw, bh, 12, F1_PANEL); c.rect(bx, by, bw, bh, 12, None, F1_EDGE, 1)
    c.text("배터리", bx + 12, by + 19, 12, F1_DIM, True, 'l', 54)
    c.val("14.1", "V", bx + bw - 112, by + 20, 15, 10, F1_CYAN, 'r', 60)
    c.val("6.5", "A", bx + bw - 12, by + 20, 15, 10, F1_AMBER, 'r', 60)
    gx0, gy0, gw, gh = bx + 12, by + 26, bw - 24, bh - 29
    c.rect(gx0, gy0, gw, gh, 4, F1_TRACK)
    pts_v, pts_a = [], []
    for i in range(36):
        x = gx0 + (gw / 35.0) * i
        v = 14.0 + 0.15 * math.sin(i * .25)
        a = 3 + 4 * (0.5 + 0.5 * math.sin(i * .3 + 1))
        pts_v.append((x, gy0 + gh * (1 - max(0, min(1, (v - 10) / 5)))))
        pts_a.append((x, gy0 + gh * (1 - max(0, min(1, (a - 0) / 10)))))
    for pts, col in ((pts_v, F1_CYAN), (pts_a, F1_AMBER)):
        wpx = max(1, int(round(2 * S)))
        c.d.line([(p(x), p(y)) for x, y in pts], fill=rgb(col), width=wpx, joint="curve")

    # SPEED gauge
    c.rect(532, 54, 252, 192, 12, F1_PANEL); c.rect(532, 54, 252, 192, 12, None, F1_EDGE, 1)
    arc_gauge(c, 658, 162, 98, 82, "0", "220", 76 / 220.0, "SPEED", "76", "km/h")

    # small tiles
    tw = (252 - 12) / 3.0
    for i, (lab, v, u, col) in enumerate([
        ("미션오일", "86", "°C", F1_CYAN), ("냉각수", "88", "°C", F1_CYAN), ("흡기온/외기온", "31 / 22", "°C", F1_CYAN)]):
        x = 16 + i * (tw + 6)
        c.rect(x, 252, tw, 64, 10, F1_PANEL); c.rect(x, 252, tw, 64, 10, None, F1_EDGE, 1)
        c.text(lab, x + tw / 2, 276, 11, F1_DIM, False, 'c', tw - 12)
        c.val(v, u, x + tw / 2, 305, 22, 12, col, 'c', tw - 12)

    # DPF panel 3x2
    c.rect(16, 322, 252, 97, 12, F1_PANEL); c.rect(16, 322, 252, 97, 12, None, F1_EDGE, 1)
    cols = [58, 142, 226]
    row1 = [("DPF 잔량", "14.4", "g", F1_GREEN), ("온도", "320", "°C", F1_INK), ("DPF 전단", "380", "°C", F1_AMBER)]
    row2 = [("재생 후 주행", "5", "km", F1_GREEN), ("DPF 황", "24", "mg", F1_DIM), ("차압", "18", "hPa", F1_CYAN)]
    for i, (lab, v, u, col) in enumerate(row1):
        c.text(lab, cols[i], 338, 11, F1_DIM, False, 'c', 76)
        c.val(v, u, cols[i], 360, 18, 11, col, 'c', 76)
    for i, (lab, v, u, col) in enumerate(row2):
        c.text(lab, cols[i], 384, 11, F1_DIM, False, 'c', 76)
        c.val(v, u, cols[i], 406, 18, 11, col, 'c', 76)

    # trip panel
    c.rect(532, 252, 252, 64, 10, F1_PANEL); c.rect(532, 252, 252, 64, 10, None, F1_EDGE, 1)
    tcols = [574, 658, 742]
    trow1 = [("주행거리", "45.2", "km", F1_GREEN), ("평균연비", "12.9", "km/L", F1_GREEN), ("남은연료", "36", "L", F1_GREEN)]
    trow2 = [("주행시간", "0:42", None, F1_GREEN), ("소모연료량", "2.8", "L", F1_GREEN), ("주행가능거리", "540", "km", F1_GREEN)]
    for i, (lab, v, u, col) in enumerate(trow1):
        c.text(lab, tcols[i], 266, 9, F1_DIM, False, 'c', 78)
        c.val(v, u, tcols[i], 280, 13, 9, col, 'c', 78)
    for i, (lab, v, u, col) in enumerate(trow2):
        c.text(lab, tcols[i], 295, 9, F1_DIM, False, 'c', 78)
        c.val(v, u, tcols[i], 309, 13, 9, col, 'c', 78)

    # tire panel
    c.rect(532, 322, 252, 97, 12, F1_PANEL); c.rect(532, 322, 252, 97, 12, None, F1_EDGE, 1)
    c.text("타이어", 544, 340, 12, F1_DIM, True, 'l', 50)
    c.text("psi / °C", 770, 340, 10, F1_DIM, False, 'r', 48)
    for cx, y, psi, temp in [(595, 371, "36", "24"), (721, 371, "37", "24"), (595, 403, "36", "23"), (721, 403, "37", "23")]:
        pw = c.d.textlength(psi, font=font(16, True)) / S
        tw2 = c.d.textlength(temp + "°", font=font(11, False)) / S
        x = cx - (pw + 5 + tw2) / 2
        c.text(psi, x, y, 16, F1_INK, True, 'l', 999)
        c.text(temp + "°", x + pw + 5, y, 11, F1_DIM, False, 'l', 999)
    return img.convert("RGB")

# ---------------------------------------------------------------- overlays
def hud_window(c, x, y, kind=1, dist="300m", road="→ 테헤란로"):
    w, h = 248, 100
    # soft shadow for the mockup
    sh = Image.new("RGBA", (w * S + 20, h * S + 20), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    sd.rounded_rectangle([10, 14, 10 + w * S, 14 + h * S], radius=p(12), fill=(0, 0, 0, 120))
    c.img.alpha_composite(sh, (p(x) - 10, p(y) - 10)) if c.img.mode == "RGBA" else None
    # 눈에 띄는 HUD: 밝은 청록 바탕 + 시안 3px 테두리 + 노란 거리, 폭 248(중앙 그래프와 같음)
    c.rect(x, y, w, h, 12, (14, 61, 87, 245), 0x2ee6ff, 3)
    c.rect(x + 10, y + 10, 80, 80, 10, 0x0f86ad)
    ix, iy, sz = x + 10, y + 10, 80.0
    def pt(px, py):
        return ix + px * sz / 100.0, iy + py * sz / 100.0
    if kind == 1:  # left turn
        c.line([pt(68, 86), pt(68, 52), pt(32, 52)], 0xffffff, 9.6)
        c.line([pt(48, 34), pt(28, 52), pt(48, 70)], 0xffffff, 9.6)
    elif kind == 2:  # right turn
        c.line([pt(32, 86), pt(32, 52), pt(68, 52)], 0xffffff, 9.6)
        c.line([pt(52, 34), pt(72, 52), pt(52, 70)], 0xffffff, 9.6)
    else:  # straight
        c.line([pt(50, 86), pt(50, 32)], 0xffffff, 9.6)
        c.line([pt(30, 48), pt(50, 26), pt(70, 48)], 0xffffff, 9.6)
    c.text(dist, x + 100, y + 46, 32, 0xffe14d, True, 'l', w - 112)
    if road:
        c.text(road, x + 100, y + 80, 17, 0xd9f7ff, False, 'l', w - 112)

def note_icon(c, x, y, size, col):
    def pt(px, py):
        return x + px * size / 100.0, y + py * size / 100.0
    # two note heads
    hx, hy = pt(18, 58); c.ellipse(hx, hy, 30 * size / 100.0, 20 * size / 100.0, col)
    hx, hy = pt(56, 50); c.ellipse(hx, hy, 30 * size / 100.0, 20 * size / 100.0, col)
    c.line([pt(43, 66), pt(43, 27), pt(81, 19), pt(81, 58)], col, 9 * size / 100.0)

def media_window(c, x_ref, y, title="Hype Boy", artist="NewJeans", album="NewJeans 1st EP", app="Melon", progress=0.42):
    # 앱과 동일: 가장 긴 줄 + 좌우 여백 36px, 최소 180 / 최대 368. 오른쪽 끝은 고정.
    sub = artist + " · " + album if artist and album else (artist or album)
    widths = [c.d.textlength(title, font=font(28, True)) / S]
    if sub:
        widths.append(c.d.textlength(sub, font=font(19, False)) / S)
    if app:
        widths.append(c.d.textlength(app, font=font(15, False)) / S)
    w = max(180, min(368, int(math.ceil(max(widths))) + 36))
    x = x_ref + 368 - w
    h = 120
    sh = Image.new("RGBA", (w * S + 20, h * S + 20), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    sd.rounded_rectangle([10, 14, 10 + w * S, 14 + h * S], radius=p(14), fill=(0, 0, 0, 120))
    if c.img.mode == "RGBA":
        c.img.alpha_composite(sh, (p(x) - 10, p(y) - 10))
    # 음표 없이 글자를 크게: 짙은 보라 바탕 + 마젠타 3px 테두리 + 노란 진행 막대
    c.rect(x, y, w, h, 14, (38, 17, 64, 245), 0xff4fe0, 3)
    tx = x + 18; maxw = w - 36
    c.text(title, tx, y + 42, 28, 0xffffff, True, 'l', maxw)
    if sub:
        c.text(sub, tx, y + 70, 19, 0xffd6fa, False, 'l', maxw)
    if app:
        c.text(app, tx, y + 94, 15, 0x8ef7ff, False, 'l', maxw)
    if progress is not None:
        c.rect(tx, y + 105, maxw, 5, 2, 0x532060)
        fw = int(round(maxw * progress))
        if fw > 0:
            c.rect(tx, y + 105, fw, 5, 2, 0xffe14d)

# ---------------------------------------------------------------- composition
def make_example(bg, kind):
    img = bg.copy().convert("RGBA")
    d = ImageDraw.Draw(img)
    c = Canvas(img, d)
    if kind in ("route", "both"):
        hud_window(c, 16, 52, 1, "300m", "→ 테헤란로")
    if kind in ("music", "both"):
        media_window(c, 416, 52, "Hype Boy", "NewJeans", "NewJeans 1st EP", "Melon", 0.42)
    return img.convert("RGB")

def label_bar(text, sub):
    hbar = 110
    img = Image.new("RGB", (W * S, hbar), rgb(0x0d0f12))
    d = ImageDraw.Draw(img)
    f1 = ImageFont.truetype(FONT_B, 34)
    f2 = ImageFont.truetype(FONT_R, 21)
    d.text((36, 18), text, font=f1, fill=rgb(0xf4f2ee), anchor="la")
    d.text((36, 62), sub, font=f2, fill=rgb(0xa19f99), anchor="la")
    return img

def main():
    out_dir = os.path.dirname(os.path.abspath(__file__))
    bg = f1_page1()
    bg.save(os.path.join(out_dir, "hud-f1-background.png"))
    ex = {
        "example1-route": ("예시 1 · 길 안내 HUD만 (폭 248로 축소)", "F1 페이지 1 배경 · 중앙 그래프와 같은 폭 248×100 (16, 52) · 청록 바탕 + 시안 3px 테두리 + 노란 거리", "route"),
        "example2-music": ("예시 2 · 음악 정보만 (음표 삭제 · 폭 자동)", "F1 페이지 1 배경 · 내용 폭에 맞춰 좌우 폭 자동(180~368) · 오른쪽 끝 고정 · 최대 368×120", "music"),
        "example3-both": ("예시 3 · 길 안내 + 음악 동시", "F1 페이지 1 배경 · HUD(16, 52) + 노래 창(416, 52) · 노래 창은 제목 표시 시간에만 나타남", "both"),
    }
    rows = []
    for key, (title, sub, kind) in ex.items():
        im = make_example(bg, kind)
        im.save(os.path.join(out_dir, "hud-f1-%s.png" % key))
        rows.append((label_bar(title, sub), im))
    total_h = sum(a.height + b.height for a, b in rows) + 24 * (len(rows) + 1)
    sheet = Image.new("RGB", (W * S, total_h), rgb(0x07080a))
    y = 24
    for lab, im in rows:
        sheet.paste(lab, (0, y)); y += lab.height
        sheet.paste(im, (0, y)); y += im.height + 24
    sheet.save(os.path.join(out_dir, "hud-f1-mockup.png"))
    print("saved", out_dir, sheet.size)

if __name__ == "__main__":
    main()
