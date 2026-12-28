"""Gyors rögzítés (widget, gyorsbeállítás, kis ablak) – látványtervek SVG-ben.

A közös rajzelemek az értesítés-import és az egyenleg-egyeztetés tervéből jönnek. Az adatok kitaláltak.
Futtatás: bash render.sh  →  light/, dark/, osszes-*.png
"""

import importlib.util
from pathlib import Path

OUT = Path(__file__).parent
_spec = importlib.util.spec_from_file_location("ertesites", OUT.parent / "ertesites-import" / "gen_mockups.py")
e = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(e)
g = e.g
t, ic, r, ln, badge, op, bar, btn, END, THEMES = g.t, g.ic, g.r, g.ln, g.badge, g.op, g.bar, g.btn, g.END, g.THEMES
switch, lines, section, CATS = e.switch, e.lines, e.section, e.CATS
g.IC.update(
    cup="M20 3H4v10c0 2.21 1.79 4 4 4h6c2.21 0 4-1.79 4-4v-3h2c1.11 0 2-.89 2-2V5c0-1.11-.89-2-2-2zm0 5h-2V5h2v3zM2 21h18v-2H2v2z",
    flash="M7 2v11h3v9l7-12h-4l4-8z",
    wifi="M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3c-1.65-1.66-4.34-1.66-6 0zm-4-4l2 2c2.76-2.76 7.24-2.76 10 0l2-2C15.14 9.14 8.87 9.14 5 13z",
    moon="M12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9 9-4.03 9-9c0-.46-.04-.92-.1-1.36-.98 1.37-2.58 2.26-4.4 2.26-2.98 0-5.4-2.42-5.4-5.4 0-1.81.89-3.42 2.26-4.4-.44-.06-.9-.1-1.36-.1z",
)
WHITE = "#FFFFFF"


def dark(c):
    return c["screen"] == "#121418"


def wallpaper(c):
    return r(0, 0, 360, 740, 24, "#1B2A33" if dark(c) else "#4F7480", c["frame"])


def app_icon(x, y, name, col, label):
    return r(x - 24, y, 48, 48, 24, col) + ic(name, x, y + 24, WHITE, 24) + t(x, y + 66, label, 11.5, WHITE, a="middle")


def expense_widget(x, w, c):
    """Egysoros widget: az egész felülete egyetlen Kiadás gomb."""
    cx = x + w / 2
    return r(x, 172, w, 64, 24, c["expense"]) + ic("remove", cx - 36, 204, c["on_accent"], 26) + t(cx - 16, 210, "Kiadás", 17, c["on_accent"], True)


def launcher(c, widget="nagy"):
    """Kitalált kezdőképernyő a választott widgettel (nagy, egysoros, keskeny)."""
    p = [op(c), wallpaper(c), t(22, 26, "17:42", 13, WHITE, True), t(180, 104, "17:42", 52, WHITE, a="middle"),
         t(180, 130, "december 28., hétfő", 14, WHITE, a="middle")]
    apps = [app_icon(60 + i * 80, 560, n, col, l) for i, (n, col, l) in enumerate((
        ("chat", "#3E7CB1", "Üzenetek"), ("cal", "#B5653A", "Naptár"), ("bag", "#7A5C99", "Bolt"), ("beach", "#3B8F6B", "Időjárás")))]
    if widget == "egysoros":
        return "".join(p + [expense_widget(16, 328, c)] + apps)
    if widget == "keskeny":
        return "".join(p + [expense_widget(16, 158, c), app_icon(220, 172, "car", "#4B7F52", "Térkép"), app_icon(300, 172, "fun", "#A34A5E", "Filmek")] + apps)
    p.append(r(16, 168, 328, 176, 24, c["card"]))
    for x, name, label, col in ((28, "remove", "Kiadás", c["expense"]), (184, "add", "Bevétel", c["income"])):
        p.append(r(x, 180, 148, 60, 18, col) + ic(name, x + 40, 210, c["on_accent"]) + t(x + 60, 216, label, 16, c["on_accent"], True))
    for i, k in enumerate((2, 3, 4, 5)):
        n, icn, col = CATS[k]
        x = 65 + i * 76.7
        p.append(badge(icn, x, 276, col, c, 22) + t(x, 320, n, 11.5, c["text"], a="middle"))
    return "".join(p + apps)


def s_widget(c):
    return launcher(c) + END


def s_row(c):
    return launcher(c, "egysoros") + END


def s_narrow(c):
    return launcher(c, "keskeny") + END


def s_tile(c):
    p = [op(c), wallpaper(c), r(0, 0, 360, 740, 24, "#000000").replace("/>", ' fill-opacity="0.55"/>')]
    panel, tile, on = c["card"], c["screen"], c["hero"]
    p.append(f'<path d="M0 24 A24 24 0 0 1 24 0 H336 A24 24 0 0 1 360 24 V372 A28 28 0 0 1 332 400 H28 A28 28 0 0 1 0 372 Z" fill="{panel}"/>')
    p.append(t(24, 44, "17:42", 20, c["text"], True) + t(336, 43, "dec. 28., hétfő", 13, c["hint"], a="end"))
    p.append(r(16, 66, 328, 40, 20, tile) + r(16, 66, 190, 40, 20, c["primary"]))
    tiles = [("wifi", "Wi-Fi", "Bekapcsolva", False), ("moon", "Ne zavarj", "Kikapcsolva", False),
             ("flash", "Zseblámpa", "Kikapcsolva", False), ("remove", "Gyors kiadás", "GarasLog", True)]
    for i, (n, a, b, sel) in enumerate(tiles):
        x, y = 16 + (i % 2) * 168, 122 + (i // 2) * 84
        fg = WHITE if sel else c["text"]
        p.append(r(x, y, 160, 72, 24, on if sel else tile) + ic(n, x + 30, y + 36, fg) + t(x + 52, y + 33, a, 14, fg, True)
                 + t(x + 52, y + 51, b, 12, c["hero_muted"] if sel else c["hint"]))
    p.append(r(160, 380, 40, 4, 2, c["outline"]))
    p.append(t(180, 440, "Bármelyik appból lehúzható,", 14, WHITE, a="middle") + t(180, 460, "a boltban a pénztárnál is.", 14, WHITE, a="middle"))
    return "".join(p + [END])


def keypad(c, top=496):
    p = ""
    for i, k in enumerate(("1", "2", "3", "4", "5", "6", "7", "8", "9", "000", "0", "<")):
        x, y = 16 + (i % 3) * 112, top + (i // 3) * 58
        p += r(x, y, 104, 52, 14, c["key"] if dark(c) else c["screen"])
        p += ic("bksp", x + 52, y + 26, c["text"], 24) if k == "<" else t(x + 52, y + 34, k, 22, c["text"], a="middle")
    return p


def chip(x, y, w, icon, label, c, drop=True, on=False):
    p = r(x, y, w, 36, 18, c["tint_sel"] if on else "none", c["secondary"] if on else c["outline"], 2 if on else 1)
    p += ic(icon, x + 20, y + 18, c["primary"], 18) + t(x + 35, y + 23, label, 13.5, c["text"])
    return p + (ic("down", x + w - 16, y + 18, c["hint"], 18) if drop else "")


def panel(c, amount, title="Gyors kiadás", acc_on=False):
    """A kis ablak közös teteje: a háttérben az marad, ahol a felhasználó épp volt."""
    p = [launcher(c), f'<rect width="360" height="740" rx="24" fill="#000000" fill-opacity="0.5"/>']
    p.append(f'<path d="M0 156 A28 28 0 0 1 28 128 H332 A28 28 0 0 1 360 156 V716 A24 24 0 0 1 336 740 H24 A24 24 0 0 1 0 716 Z" fill="{c["sheet"]}"/>')
    p.append(t(20, 166, title, 17, c["text"], True) + ic("close", 332, 160, c["hint"]))
    has = amount != "0"
    p.append(t(180, 222, ("−" if has else "") + amount + " Ft", 38, c["expense"] if has else c["hint"], True, "middle"))
    p.append(chip(56, 240, 128, "cash", "Készpénz", c, on=acc_on) + chip(194, 240, 110, "cal", "Ma", c))
    return p


def cat_tiles(y, c, active):
    p = ""
    for i, (n, icn, col) in enumerate(CATS):
        x, yy = 16 + (i % 3) * 112, y + (i // 3) * 70
        p += r(x, yy, 104, 62, 12, c["tile"], col) + badge(icn, x + 52, yy + 23, col, c, 15) + t(x + 52, yy + 53, n, 12, c["text"], a="middle")
    return p if active else f'<g opacity="0.45">{p}</g>'


def all_cats(c, y=478):
    return t(174, y, "Összes kategória", 13, c["secondary"], True, "middle") + ic("down", 236, y - 5, c["secondary"], 18)


def s_empty(c):
    p = panel(c, "0")
    p.append(t(16, 306, "Gyakori tételek – egy koppintás, és mentve", 12.5, c["hint"]))
    for i, (icn, col, a, b) in enumerate((("cup", "#EF5350", "Kávé", "890 Ft"), ("cart", "#EF5350", "Ebéd", "2 400 Ft"),
                                          ("car", "#26A69A", "Parkolás", "600 Ft"), ("bag", "#FF7043", "Újság", "750 Ft"))):
        x, y = 16 + (i % 2) * 168, 318 + (i // 2) * 66
        p.append(r(x, y, 160, 58, 14, c["tile"], c["divider"]) + badge(icn, x + 28, y + 29, col, c, 16) + t(x + 54, y + 25, a, 14, c["text"], True) + t(x + 54, y + 44, b, 13, c["hint"]))
    p.append(t(180, 474, "vagy írd be az összeget", 13, c["hint"], a="middle"))
    return "".join(p + [keypad(c), END])


def s_amount(c):
    p = panel(c, "2 490")
    p.append(t(180, 302, "Koppints a kategóriára, és mentve", 13, c["hint"], a="middle"))
    return "".join(p + [cat_tiles(314, c, True), all_cats(c), keypad(c), END])


def s_saved(c):
    p = [launcher(c), r(12, 620, 336, 100, 20, c["sheet"], c["divider"])]
    p.append(f'<circle cx="44" cy="652" r="18" fill="{c["ok_bg"]}"/>' + ic("check", 44, 652, c["income"], 22))
    p.append(t(74, 648, "Mentve: −2 490 Ft", 15.5, c["text"], True) + t(74, 667, "Élelmiszer · Készpénz · ma", 12.5, c["hint"]))
    p.append(t(74, 702, "Visszavonás", 14, c["secondary"], True) + t(332, 702, "Részletek", 14, c["secondary"], True, "end"))
    return "".join(p + [END])


def s_from_widget(c):
    p = panel(c, "7 200")
    p.append(r(16, 298, 328, 60, 14, c["tile"], "#26A69A") + badge("car", 48, 328, "#26A69A", c, 18) + t(78, 334, "Közlekedés", 15.5, c["text"], True)
             + t(328, 333, "Csere", 14, c["secondary"], True, "end"))
    x = 16
    for i, (l, w) in enumerate((("Üzemanyag", 104), ("Parkolás", 90), ("Bérlet", 78))):
        on = i == 0
        p.append(r(x, 370, w, 36, 18, c["tint_exp"] if on else "none", c["expense"] if on else c["outline"]) + t(x + w / 2, 393, l, 13, c["expense"] if on else c["text"], on, "middle"))
        x += w + 8
    p.append(r(16, 422, 328, 56, 16, c["expense"]) + t(180, 456, "Mentés", 17, c["on_accent"], True, "middle"))
    return "".join(p + [keypad(c), END])


def s_account(c):
    p = panel(c, "2 490", acc_on=True)
    p += [cat_tiles(314, c, False), keypad(c)]
    p.append(r(56, 282, 248, 214, 16, c["card"], c["outline"]))
    for i, (n, col, a, b) in enumerate((("cash", "#2E7D32", "Készpénz", "HUF"), ("bank", "#1565C0", "Bankszámla", "HUF"),
                                        ("bank", "#29B6F6", "Bankszámla EUR", "EUR"), ("cash", "#AB47BC", "Dinár", "RSD"))):
        y = 290 + i * 50
        if i == 0:
            p.append(r(62, y, 236, 48, 12, c["tint_sel"]))
        p.append(badge(n, 86, y + 24, col, c, 15) + t(112, y + 29, a, 14.5, c["text"], i == 0) + t(290 if i else 268, y + 29, b, 12.5, c["hint"], a="end"))
        if i == 0:
            p.append(ic("check", 284, y + 24, c["primary"], 18))
    return "".join(p + [END])


def s_settings(c):
    p = [op(c), bar("Gyors rögzítés", c)]
    p.append(section(82, "HONNAN NYÍLJON", c) + r(16, 94, 328, 104, 14, c["card"]) + ln(32, 146, 328, c["divider"]))
    for y, a, b in ((94, "Widget a kezdőképernyőre", "Hozzáadás"), (146, "Gomb a gyorsbeállításokba", "Hozzáadás")):
        p.append(t(32, y + 31, a, 14, c["text"]) + t(328, y + 31, b, 13.5, c["secondary"], True, "end"))
    p.append(section(226, "ALAPÉRTÉKEK", c) + r(16, 238, 328, 156, 14, c["card"]))
    for i, (a, b) in enumerate((("Számla", "Készpénz"), ("Kategóriák sorrendje", "Leggyakoribb elöl"), ("Gyakori tételek", "4 tétel"))):
        y = 238 + i * 52
        if i:
            p.append(ln(32, y, 328, c["divider"]))
        p.append(t(32, y + 31, a, 14, c["text"]) + t(306, y + 31, b, 12.5, c["hint"], a="end") + ic("right", 320, y + 26, c["hint"], 20))
    p.append(section(422, "HA BE VAN KAPCSOLVA A PIN-ZÁR", c) + r(16, 434, 328, 116, 14, c["card"]))
    p.append(t(32, 465, "Rögzítés PIN nélkül", 14.5, c["text"], True) + switch(306, 462, False, c))
    p.append(lines(32, 492, ["Bekapcsolva csak új tételt lehet felvenni.", "Az egyenlegek, a gyakori tételek és a korábbi", "költések ilyenkor sem látszanak."], c, 12.5))
    p.append(r(16, 566, 328, 62, 12, c["ok_bg"]) + ic("lock", 40, 597, c["income"], 20) + lines(62, 592, ["A widgeten nincs egyenleg, így más", "sem láthatja, mennyi pénzed van."], c, 12.5, c["income"]))
    return "".join(p + [END])


FLOW = [
    ("01-widget", s_widget, "1. Nagy widget"),
    ("01b-egysoros-widget", s_row, "1. Egysoros widget: csak Kiadás"),
    ("01c-egysoros-keskeny", s_narrow, "1. Ugyanaz, félszélesen"),
    ("02-gyorsbeallitas", s_tile, "2. Gomb a gyorsbeállításokban"),
    ("03-megnyilik", s_empty, "3. Megnyílik a kis ablak"),
    ("04-osszeg-es-kategoria", s_amount, "4. Összeg, majd kategória"),
    ("05-mentve", s_saved, "5. Mentve, visszavonható"),
    ("06-kategoriaval-indul", s_from_widget, "Widgetről, kategóriával"),
    ("07-masik-szamla", s_account, "Másik számla választása"),
    ("08-beallitasok", s_settings, "Beállítások"),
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
