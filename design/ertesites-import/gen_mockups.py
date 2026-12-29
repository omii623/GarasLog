"""Tételek bankértesítésből – látványtervek: SVG-forrásokat ír (szövegsablonok, grafikai könyvtár nélkül).

A közös rajzelemek (színek, ikonok, sorok) az egyenleg-egyeztetés tervéből jönnek.
A PNG-t és a .figcraft fájlt a FigCraft CLI készíti (render.sh). A banknevek és értesítésszövegek kitaláltak.
Futtatás: python gen_mockups.py  →  light/*.svg, dark/*.svg, osszes-*.svg
"""

import importlib.util
from pathlib import Path

OUT = Path(__file__).parent
_spec = importlib.util.spec_from_file_location("egyeztetes", OUT.parent / "egyenleg-egyeztetes" / "gen_mockups.py")
g = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(g)
t, ic, r, ln, badge, op, bar, nav, btn, scrim, END, W, H = (
    g.t, g.ic, g.r, g.ln, g.badge, g.op, g.bar, g.nav, g.btn, g.scrim, g.END, g.W, g.H)

THEMES = g.THEMES
THEMES["light"].update(warn="#C43E00", on_accent="#FFFFFF", hint="#6B6B6B", tint_exp="#FCEAEA", tint_sel="#E3ECF7")
THEMES["dark"].update(on_accent="#0D1B2E", tint_exp="#3A2024", tint_sel="#1C2F45")
g.IC.update(
    bell="M12 22c1.1 0 2-.9 2-2h-4c0 1.1.89 2 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z",
    more="M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z",
    chat="M20 2H4c-1.1 0-1.99.9-1.99 2L2 22l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM6 9h12v2H6V9zm8 5H6v-2h8v2zm4-6H6V6h12v2z",
    lock="M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z",
    help="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 17h-2v-2h2v2zm2.07-7.75l-.9.92C13.45 12.9 13 13.5 13 15h-2v-.5c0-1.1.45-2.1 1.17-2.83l1.24-1.26c.37-.36.59-.86.59-1.41 0-1.1-.9-2-2-2s-2 .9-2 2H8c0-2.21 1.79-4 4-4s4 1.79 4 4c0 .88-.36 1.68-.93 2.25z",
    copy="M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z",
)
MINUS = "−"


def lines(x, y, rows, c, size=13, col=None, step=18, a="start"):
    return "".join(t(x, y + i * step, s, size, col or c["hint"], a=a) for i, s in enumerate(rows))


def switch(cx, cy, on, c):
    if on:
        return r(cx - 26, cy - 16, 52, 32, 16, c["primary"]) + f'<circle cx="{cx + 10}" cy="{cy}" r="12" fill="{c["on_accent"]}"/>'
    return r(cx - 25, cy - 15, 50, 30, 15, c["divider"], c["outline"], 2) + f'<circle cx="{cx - 10}" cy="{cy}" r="8" fill="{c["outline"]}"/>'


def section(y, s, c):
    return t(20, y, s, 13, c["hint"], True)


def field(x, y, w, label, value, c, drop=False):
    p = r(x, y, w, 52, 10, c["card"]) + t(x + 12, y + 19, label, 11, c["hint"]) + t(x + 12, y + 39, value, 14, c["text"])
    return p + (ic("down", x + w - 18, y + 27, c["hint"], 18) if drop else "")


def small(x, y, w, label, c, kind="line", h=40):
    if kind == "ok":
        return r(x, y, w, h, h / 2, c["income"]) + t(x + w / 2, y + h / 2 + 5, label, 14, c["on_accent"], True, "middle")
    if kind == "fill":
        return r(x, y, w, h, h / 2, c["hero"]) + t(x + w / 2, y + h / 2 + 5, label, 14, "#FFFFFF", True, "middle")
    fg = c["expense"] if kind == "danger" else c["primary"]
    return r(x, y, w, h, h / 2, "none", c["outline"]) + t(x + w / 2, y + h / 2 + 5, label, 14, fg, True, "middle")


def tabs(c, sel, labels=("Banki (4)", "Ismétlődő (2)", "Szabályok")):
    p = ""
    for i, l in enumerate(labels):
        p += t(60 + i * 120, 90, l, 13.5, c["primary"] if i == sel else c["hint"], i == sel, "middle")
    return p + ln(0, 106, 360, c["divider"]) + r(60 + sel * 120 - 32, 103, 64, 3, 1.5, c["primary"])


def quote(y, rows, c, src, h=None):
    h = h or 40 + 18 * len(rows)
    return (r(16, y, 328, h, 12, c["card"]) + r(16, y + 12, 4, h - 24, 2, c["secondary"]) + t(32, y + 23, src, 11.5, c["hint"])
            + lines(32, y + 43, rows, c, 13.5, c["text"]))


# ------------------------------------------------------------------ képernyők

def s_home(c):
    p = [op(c), t(16, 42, "Főoldal", 24, c["text"], True), t(344, 41, "2026. december", 14, c["hint"], a="end")]
    p.append(r(16, 60, 328, 164, 16, c["hero"]) + t(32, 92, "Teljes egyenleg (HUF)", 12, c["hero_muted"]) + ic("eye", 320, 88, c["hero_muted"], 22))
    p.append(t(32, 128, "895 140 Ft", 28, "#FFFFFF", True) + t(32, 152, "696 780 Ft · 240,00 € · 18 000 din. · 120,00 $", 12, c["hero_muted"]))
    p.append('<rect x="32" y="172" width="296" height="36" rx="18" fill="#FFFFFF" fill-opacity="0.13"/>' + ic("balance", 54, 190, "#FFFFFF", 18)
             + t(72, 195, "Egyeztetés", 13.5, "#FFFFFF", True) + t(312, 195, "2 napja volt", 12, c["hero_muted"], a="end"))
    for i, (l, v, col) in enumerate((("Bevétel", "+620 000", c["income"]), ("Kiadás", "−410 500", c["expense"]), ("Havi egyenleg", "+209 500", c["text"]))):
        x = 16 + i * 111.5
        p.append(r(x, 236, 105, 62, 12, c["card"]) + t(x + 12, 258, l, 11, c["hint"]) + t(x + 12, 282, v, 14, col, True))
    for i, (l, n, col) in enumerate((("Bevétel", "add", c["income"]), ("Kiadás", "remove", c["expense"]), ("Váltás", "swap", c["exchange"]))):
        x = 16 + i * 111.5
        p.append(r(x, 310, 105, 80, 16, col) + ic(n, x + 52, 336, c["on_accent"]) + t(x + 52.5, 371, l, 15, c["on_accent"], True, "middle"))
    p.append(r(16, 402, 328, 64, 12, c["warn_bg"], c["warn"]) + t(32, 430, "6 tétel jóváhagyásra vár", 15.5, c["warn"], True)
             + t(32, 450, "4 banki · 2 ismétlődő", 12.5, c["warn"]) + ic("right", 322, 434, c["warn"]))
    p.append(t(16, 496, "Legutóbbi tételek", 16, c["text"], True) + r(16, 508, 328, 156, 12, c["card"]))
    for i, row in enumerate([("cart", "#EF5350", "Élelmiszer · Bevásárlás", "dec. 27. · Bankszámla", "−9 840 Ft", c["expense"]),
                             ("swap", c["exchange"], "Váltás HUF → EUR", "dec. 21. · 1 € = 399 Ft", "240,00 €", c["exchange"])]):
        if i:
            p.append(ln(28, 508 + 78 * i, 332, c["divider"]))
        p.append(g.txrow(518 + 78 * i, *row, c))
    return "".join(p + [nav(c, 0), END])


def s_intro(c):
    p = [op(c), bar("Banki értesítések", c)]
    p.append(f'<circle cx="180" cy="116" r="40" fill="{c["tint_sel"]}"/>' + ic("bell", 180, 116, c["secondary"], 40))
    p.append(t(180, 186, "Tételek a bankapp értesítéseiből", 18, c["text"], True, "middle"))
    p.append(lines(180, 210, ["A GarasLog elolvassa a kiválasztott bankappok", "értesítéseit, és tervezetet készít belőlük."], c, a="middle"))
    p.append(r(16, 246, 328, 222, 14, c["card"]))
    for i, (n, col, a, b) in enumerate([
        ("check", c["income"], "Te hagyod jóvá", "Magától semmi nem kerül a könyvelésbe."),
        ("lock", c["income"], "A telefonon marad", "Az értesítés szövegét nem küldjük sehova."),
        ("bank", c["income"], "Csak a kiválasztott appok", "A többi app értesítését azonnal eldobjuk."),
        ("close", c["expense"], "Kódot nem tárolunk", "A kódot tartalmazó szöveget eldobjuk.")]):
        y = 268 + i * 52
        p.append(ic(n, 40, y + 8, col, 22) + t(64, y + 4, a, 14, c["text"], True) + t(64, y + 22, b, 12, c["hint"]))
    p.append(r(16, 482, 328, 108, 12, c["warn_bg"]) + ic("info", 40, 506, c["warn"], 20) + t(60, 511, "Mit engedélyezel?", 13.5, c["warn"], True))
    p.append(lines(32, 534, ["Az Android minden értesítéshez hozzáférést ad,", "nem csak a bankokéhoz. A GarasLog szűri ki", "a többit. Az engedély bármikor visszavonható."], c, 12.5, c["warn"]))
    p.append(btn(16, 612, 328, "Tovább az engedélyhez", c, h=52) + t(180, 697, "Most nem", 15, c["primary"], True, "middle"))
    return "".join(p + [END])


def s_restricted(c):
    p = [op(c), bar("Nem engedi az Android?", c)]
    p.append(lines(16, 82, ["A nem áruházból telepített appoknál az Android külön", "megerősítést kér. Ez egyszeri beállítás."], c))
    steps = [("Próbáld meg bekapcsolni", ["Értesítés-hozzáférés → GarasLog.", "Az Android jelzi, hogy ez korlátozott."], "Megnyitás"),
             ("Nyisd meg az Alkalmazásinfót", ["A jobb felső ⋮ menüben válaszd:", "„Korlátozott beállítások engedélyezése”."], "Megnyitás"),
             ("Kapcsold be újra", ["Vissza az Értesítés-hozzáféréshez, és most", "már bekapcsolható a GarasLog."], "Megnyitás")]
    y = 116
    for i, (h, b, a) in enumerate(steps):
        p.append(r(16, y, 328, 128, 14, c["card"]) + f'<circle cx="44" cy="{y + 32}" r="15" fill="{c["hero"]}"/>' + t(44, y + 37, str(i + 1), 14, "#FFFFFF", True, "middle"))
        # A ⋮ jel a rajzoló betűkészletéből hiányozhat, ezért ikonként kerül be.
        p.append(t(72, y + 37, h, 15, c["text"], True))
        for k, s in enumerate(b):
            if "⋮" in s:
                a1, a2 = s.split("⋮")
                p.append(t(72, y + 60 + k * 18, a1.strip(), 12.5, c["hint"]) + ic("more", 157, y + 56 + k * 18, c["hint"], 16) + t(167, y + 60 + k * 18, a2.strip(), 12.5, c["hint"]))
            else:
                p.append(t(72, y + 60 + k * 18, s, 12.5, c["hint"]))
        p.append(t(72, y + 109, a, 14, c["secondary"], True) + ic("right", 154, y + 104, c["secondary"], 18))
        y += 140
    p.append(r(16, 544, 328, 74, 12, c["warn_bg"]) + ic("info", 40, 581, c["warn"], 20))
    p.append(lines(62, 566, ["Csak olyan appnál engedélyezd, amelyben", "megbízol. A menü neve és helye", "telefononként eltérhet."], c, 12.5, c["warn"], 17))
    p.append(btn(16, 672, 328, "Inkább megosztással használom", c, "line", h=52))
    return "".join(p + [END])


def s_apps(c):
    p = [op(c), bar("Bankappok", c), lines(16, 80, ["Csak a bekapcsolt appok értesítéseit olvassuk."], c)]
    y = 98
    for n, col, on, acc, cards in (("Minta Bank", "#00897B", True, "Bankszámla (HUF)", [("Kártya …4821", "Bankszámla"), ("Kártya …7730", "Bankszámla EUR")]),
                                   ("Példa Pay", "#7E57C2", True, "Bankszámla EUR", []), ("Másik Bank", "#EF6C00", False, None, [])):
        h = 66 + (44 if acc else 0) + 38 * len(cards) + (40 if cards else 0)
        p.append(r(16, y, 328, h, 14, c["card"]) + r(30, y + 16, 40, 40, 12, col) + t(50, y + 42, n[0], 18, "#FFFFFF", True, "middle"))
        p.append(t(84, y + 41, n, 16, c["text"], True) + switch(306, y + 36, on, c))
        yy = y + 66
        if acc:
            p.append(ln(30, yy, 330, c["divider"]) + t(32, yy + 31, "Alap számla", 13.5, c["hint"]) + t(306, yy + 31, acc, 13.5, c["secondary"], True, "end") + ic("down", 320, yy + 27, c["secondary"], 18))
            yy += 44
        for a, b in cards:
            p.append(t(32, yy + 18, a, 13.5, c["hint"]) + t(306, yy + 18, b, 13.5, c["secondary"], True, "end") + ic("down", 320, yy + 14, c["secondary"], 18))
            yy += 38
        if cards:
            p.append(ic("add", 40, yy + 14, c["secondary"], 18) + t(56, yy + 19, "Kártya hozzáadása", 13.5, c["secondary"], True))
        y += h + 10
    p.append(btn(16, y, 328, "Másik app választása", c, "line", icon="add", h=44))
    y += 60
    p.append(lines(16, y + 8, ["SMS-ben értesít a bankod? Azt a megosztás menüből", "tudod átküldeni."], c, 12.5))
    return "".join(p + [btn(16, 672, 328, "Kész", c, h=52), END])


def draft(y, c, src, icon, col, title, sub, amount, acol, buttons, badge_text=None):
    h = 146 if badge_text else 122
    p = r(16, y, 328, h, 14, c["card"]) + t(30, y + 23, src, 11.5, c["hint"], True)
    p += badge(icon, 50, y + 52, col, c, 20) + t(82, y + 48, title, 15, c["text"], True) + t(82, y + 66, sub, 12, c["hint"])
    p += t(330, y + 48, amount, 15, acol, True, "end")
    yy = y + 78
    if badge_text:
        p += ic("info", 38, yy + 11, c["warn"], 16) + t(52, yy + 16, badge_text, 12.5, c["warn"], True)
        yy += 26
    n = len(buttons)
    w = (300 - 8 * (n - 1)) / n
    for i, (l, k) in enumerate(buttons):
        p += small(30 + i * (w + 8), yy, w, l, c, k, 34)
    return p


def s_list(c):
    p = [op(c), bar("Jóváhagyásra vár", c), tabs(c, 0)]
    p.append(draft(120, c, "MINTA BANK · MA 17:42", "cart", "#EF5350", "LIDL", "Élelmiszer · Bankszámla", "−12 990 Ft", c["expense"],
                   [("Jóváhagy", "ok"), ("Szerkeszt", "line"), ("Kihagy", "danger")]))
    p.append(draft(252, c, "PÉLDA PAY · MA 12:05", "help", c["neutral"], "SHOP ONLINE", "Nincs kategória · Bankszámla EUR", "−24,50 €", c["expense"],
                   [("Kategória", "fill"), ("Kihagy", "danger")]))
    p.append(draft(384, c, "MINTA BANK · TEGNAP 19:10", "cart", "#EF5350", "SPAR", "Élelmiszer · Bankszámla", "−9 840 Ft", c["expense"],
                   [("Megnézem", "fill"), ("Kihagy", "danger")], "Lehet, hogy már felvetted"))
    p.append(r(16, 540, 328, 72, 14, c["card"]) + badge("chat", 50, 576, c["neutral"], c, 20) + t(82, 572, "Nem értelmezett szöveg", 14.5, c["text"], True)
             + t(82, 591, "Minta Bank · tegnap 8:30", 12, c["hint"]) + ic("right", 324, 576, c["hint"]))
    p.append(lines(20, 640, ["Automatikusan semmi nem könyvelődik.", "Az értesítés szövegét a döntésed után töröljük."], c, 12.5))
    return "".join(p + [END])


CATS = [("Lakhatás", "home", "#5C6BC0"), ("Számlák", "bills", "#FFA726"), ("Élelmiszer", "cart", "#EF5350"),
        ("Közlekedés", "car", "#26A69A"), ("Szórakozás", "fun", "#AB47BC"), ("Vásárlás", "bag", "#FF7043")]


def cats(y, sel, c):
    p = ""
    for i, (n, icn, col) in enumerate(CATS):
        x, yy = 16 + (i % 3) * 112, y + (i // 3) * 72
        s = n == sel
        p += r(x, yy, 104, 64, 10, c["expense"] if s else c["tile"], None if s else col, 0.8)
        p += ic(icn, x + 52, yy + 23, c["on_accent"], 24) if s else badge(icn, x + 52, yy + 23, col, c, 14)
        p += t(x + 52, yy + 54, n, 12, c["on_accent"] if s else c["text"], a="middle")
    return p


def s_edit(c):
    p = [op(c), bar("Banki tétel", c)]
    p.append(quote(60, ["Vásárlás: 24,50 EUR, SHOP ONLINE,", "kártya: …7730"], c, "PÉLDA PAY · MA 12:05"))
    p.append(t(180, 174, "−24,50 €", 32, c["expense"], True, "middle"))
    p.append(field(16, 192, 160, "Számla", "Bankszámla EUR", c, True) + field(184, 192, 160, "Dátum", "2026.12.28. (ma)", c))
    p.append(field(16, 252, 328, "Megjegyzés", "SHOP ONLINE", c))
    p.append(t(16, 328, "Kategória", 13, c["hint"], True) + cats(340, "Vásárlás", c) + t(180, 504, "Összes kategória", 13, c["secondary"], True, "middle") + ic("down", 246, 500, c["secondary"], 18))
    p.append(r(16, 522, 328, 128, 14, c["card"]) + t(32, 551, "Legközelebb is így legyen", 14.5, c["text"], True) + switch(306, 548, True, c))
    p.append(t(32, 580, "Ha a szövegben ez szerepel:", 12, c["hint"]) + r(32, 590, 296, 38, 8, "none", c["outline"]) + t(44, 614, "SHOP ONLINE", 14, c["text"], True) + ic("edit", 310, 609, c["hint"], 18))
    p.append(btn(16, 672, 328, "Jóváhagyás", c, h=52))
    return "".join(p + [END])


def s_unknown(c):
    p = [op(c), bar("Nem értelmezett szöveg", c)]
    p.append(quote(64, ["Az Ön ügylete megtörtént. Partner: Kovács", "Pékség, érték 1 450, egyenleg 214 300."], c, "MINTA BANK · TEGNAP 8:30"))
    p.append(t(16, 168, "Mi volt ez?", 16, c["text"], True))
    y = 182
    for i, l in enumerate(("Kiadás", "Bevétel", "Nem tétel")):
        x = 16 + i * 111.5
        on = i == 0
        p.append(r(x, y, 105, 40, 20, c["expense"] if on else "none", None if on else c["outline"]) + t(x + 52.5, y + 25, l, 14, c["on_accent"] if on else c["text"], on, "middle"))
    p.append(t(16, 254, "Koppints arra, ami az összeg", 14, c["text"], True) + t(16, 272, "Két szám is lehet az, ezért nem döntöttünk helyetted.", 12.5, c["hint"]))
    p.append(r(16, 284, 160, 44, 10, c["tint_sel"], c["secondary"], 2) + t(96, 312, "1 450", 17, c["text"], True, "middle"))
    p.append(r(184, 284, 160, 44, 10, c["card"], c["divider"]) + t(264, 312, "214 300", 17, c["text"], a="middle"))
    p.append(t(16, 360, "És ki kapta?", 14, c["text"], True))
    x, yy = 16, 372
    for s, w, on in (("Partner", 72, False), ("Kovács", 70, True), ("Pékség", 72, True), ("érték", 58, False)):
        p.append(r(x, yy, w, 36, 18, c["tint_sel"] if on else c["card"], c["secondary"] if on else c["divider"], 2 if on else 1) + t(x + w / 2, yy + 23, s, 13.5, c["text"], on, "middle"))
        x += w + 8
    p.append(r(16, 430, 328, 92, 14, c["card"]) + t(32, 459, "Tanuld meg ezt a formát", 14.5, c["text"], True) + switch(306, 460, True, c))
    p.append(lines(32, 482, ["A Minta Bank hasonló szövegeit", "legközelebb magától felismeri."], c, 12.5))
    p.append(r(16, 534, 328, 58, 12, c["card"]) + ic("copy", 40, 563, c["secondary"], 20) + t(62, 559, "Minta másolása adatok nélkül", 14, c["secondary"], True)
             + t(62, 577, "Számok és nevek kitakarva, hibajelentéshez", 12, c["hint"]))
    p.append(t(180, 626, "Legkésőbb 7 nap múlva magától törlődik.", 12.5, c["hint"], a="middle"))
    p.append(btn(16, 672, 328, "Tovább", c, h=52))
    return "".join(p + [END])


def s_dup(c):
    p = [op(c), bar("Ugyanaz a tétel?", c), lines(16, 80, ["Azonos összeg és számla, 1 napon belül."], c)]
    y = 98
    for head, icn, col, a, b, s in (("AZ ÉRTESÍTÉSBŐL", "bell", c["secondary"], "SPAR", "2026.12.27. 19:10 · Bankszámla", "Minta Bank, kártya …4821"),
                                    ("MÁR FELVETTED", "cart", "#EF5350", "Élelmiszer · Bevásárlás", "2026.12.27. · Bankszámla", "Megjegyzés: heti bevásárlás")):
        p.append(r(16, y, 328, 128, 14, c["card"]) + t(32, y + 26, head, 12, c["hint"], True) + badge(icn, 52, y + 66, col, c, 20))
        p.append(t(84, y + 60, a, 15, c["text"], True) + t(84, y + 80, b, 12.5, c["hint"]) + t(84, y + 98, s, 12.5, c["hint"]))
        p.append(t(328, y + 26, "−9 840 Ft", 15, c["expense"], True, "end"))
        y += 140
    p.append(btn(16, 392, 328, "Igen, ugyanaz", c, h=52) + t(180, 464, "Az értesítés lekerül a listáról,", 12.5, c["hint"], a="middle") + t(180, 482, "a felvett tétel változatlan marad.", 12.5, c["hint"], a="middle"))
    p.append(btn(16, 504, 328, "Nem, ez egy másik vásárlás", c, "line", h=52) + t(180, 576, "Új kiadásként veszed fel.", 12.5, c["hint"], a="middle"))
    return "".join(p + [END])


def s_share(c):
    p = [op(c), f'<path d="M0 24 A24 24 0 0 1 24 0 H336 A24 24 0 0 1 360 24 V60 H0 Z" fill="{c["expense"]}"/>']
    p.append(ic("back", 28, 32, c["on_accent"]) + t(56, 39, "Új kiadás", 20, c["on_accent"], True))
    p.append(quote(74, ["Kártyás vásárlás 12 990 Ft LIDL"], c, "MEGOSZTOTT SZÖVEG"))
    p.append(t(180, 184, "12 990 Ft", 36, c["text"], True, "middle"))
    p.append(field(16, 206, 160, "Számla", "Bankszámla", c, True) + field(184, 206, 160, "Dátum", "2026.12.28. (ma)", c))
    p.append(t(16, 288, "Kategória", 13, c["hint"], True) + cats(300, "Élelmiszer", c))
    p.append(ic("info", 26, 456, c["secondary"], 16) + t(40, 461, "A legutóbbi LIDL-tételed alapján", 12.5, c["secondary"]))
    p.append(t(16, 492, "Alkategória", 13, c["hint"], True))
    x = 16
    for i, (l, w) in enumerate((("Bevásárlás", 90), ("Étterem", 74), ("Rendelés", 80), ("Reggeli", 72))):
        p.append(r(x, 504, w, 34, 17, c["tint_exp"] if i == 0 else "none", c["expense"] if i == 0 else c["outline"]) + t(x + w / 2, 526, l, 12.5, c["expense"] if i == 0 else c["text"], i == 0, "middle"))
        x += w + 4
    p.append(field(16, 554, 328, "Megjegyzés", "LIDL", c))
    p.append(r(16, 672, 328, 52, 14, c["expense"]) + t(180, 703, "Mentés", 16, c["on_accent"], True, "middle"))
    return "".join(p + [END])


def s_status(c):
    p = [op(c), bar("Banki értesítések", c)]
    p.append(r(16, 60, 328, 76, 14, c["ok_bg"]) + ic("check", 42, 98, c["income"], 26) + t(66, 93, "Működik", 16, c["income"], True) + t(66, 113, "Utolsó banki értesítés: ma 17:42", 12.5, c["income"]))
    p.append(section(164, "FORRÁSOK", c) + r(16, 176, 328, 156, 14, c["card"]))
    for i, (a, b) in enumerate((("Bankappok", "2 app, 2 kártya"), ("Megjegyzett kereskedők", "14 szabály"), ("Megtanult szövegformák", "1 forma"))):
        y = 176 + i * 52
        if i:
            p.append(ln(32, y, 328, c["divider"]))
        p.append(t(32, y + 31, a, 14.5, c["text"]) + t(306, y + 31, b, 12.5, c["hint"], a="end") + ic("right", 320, y + 26, c["hint"], 20))
    p.append(section(360, "ÉRTESÍTÉSEK", c) + r(16, 372, 328, 74, 14, c["card"]) + t(32, 402, "Szóljon új banki tételnél", 14.5, c["text"]) + t(32, 422, "Összeg és kereskedő nélkül", 12, c["hint"]) + switch(306, 409, True, c))
    p.append(section(474, "HA NEM ÉRKEZIK TÉTEL", c) + r(16, 486, 328, 104, 14, c["card"]))
    p.append(t(32, 517, "Akkumulátor-beállítások", 14.5, c["text"]) + ic("right", 320, 512, c["hint"], 20) + ln(32, 538, 328, c["divider"]))
    p.append(t(32, 569, "Engedély ellenőrzése", 14.5, c["text"]) + ic("right", 320, 564, c["hint"], 20))
    p.append(r(16, 606, 328, 52, 14, c["card"]) + t(32, 637, "Banki tervezetek és szövegek törlése", 14.5, c["expense"]))
    p.append(btn(16, 672, 328, "Figyelés kikapcsolása", c, "line", h=52))
    return "".join(p + [END])


FLOW = [
    ("01-megosztott-szoveg", s_share, "1. változat: megosztott szöveg"),
    ("02-bevezeto", s_intro, "Figyelés: mit engedélyezel"),
    ("03-korlatozott-beallitas", s_restricted, "Ha az Android letiltja"),
    ("04-bankappok", s_apps, "Appok és számlák"),
    ("05-allapot", s_status, "Bekapcsolva: állapot"),
    ("06-fooldal", s_home, "Jelzés a főoldalon"),
    ("07-jovahagyasra-var", s_list, "Jóváhagyásra vár"),
    ("08-szerkesztes-es-szabaly", s_edit, "Szerkesztés és szabály"),
    ("09-nem-ertelmezett", s_unknown, "Nem értelmezett szöveg"),
    ("10-ugyanaz-a-tetel", s_dup, "Lehetséges duplikátum"),
]


def main():
    for theme, c in THEMES.items():
        d = OUT / theme
        d.mkdir(exist_ok=True)
        for name, fn, _ in FLOW:
            (d / f"{name}.svg").write_text(fn(c), encoding="utf-8")
        g.sheet(OUT / f"osszes-{theme}.svg", FLOW, c, 5)


if __name__ == "__main__":
    main()
