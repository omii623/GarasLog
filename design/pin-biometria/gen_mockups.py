"""PIN / biometria mockupok: SVG-forrásokat ír (csak szövegsablon, grafikai könyvtár nélkül).

A PNG-t és a .figcraft fájlt a FigCraft CLI készíti belőlük (lásd render.sh).
Futtatás: python gen_mockups.py  →  light/*.svg, dark/*.svg, osszes-light.svg, osszes-dark.svg
"""

from pathlib import Path

OUT = Path(__file__).parent

THEMES = {
    "light": dict(
        outer="#E9ECF2", screen="#F5F6FA", frame="#BBBBBB", card="#FFFFFF", text="#222222",
        section="#888888", hint="#757575", divider="#EEEEEE", primary="#1E3A5F", on_primary="#FFFFFF",
        secondary="#1565C0", error="#C62828", warn_bg="#FFF3E0", warn="#E65100", key="#FFFFFF",
        dot_empty="#C5CAD3", track_off="#D5D8DE", thumb_off="#FFFFFF", scrim="#000000", scrim_op="0.32",
        sheet="#FFFFFF", primary_soft="#E3EAF3",
    ),
    "dark": dict(
        outer="#0A0B0E", screen="#121418", frame="#3A3F48", card="#1E2128", text="#E6E8EC",
        section="#9AA0A6", hint="#9AA0A6", divider="#2C3038", primary="#90B4E0", on_primary="#0D1B2E",
        secondary="#42A5F5", error="#EF5350", warn_bg="#3E2A12", warn="#FFB74D", key="#1E2128",
        dot_empty="#444A55", track_off="#3A3F48", thumb_off="#8A9099", scrim="#000000", scrim_op="0.55",
        sheet="#1E2128", primary_soft="#243B5A",
    ),
}

W, H = 400, 780


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def text(x, y, s, size=14, fill="#222", weight="normal", anchor="start", extra=""):
    w = ' font-weight="bold"' if weight == "bold" else ""
    return (f'<text x="{x}" y="{y}" font-size="{size}"{w} fill="{fill}" '
            f'text-anchor="{anchor}"{extra}>{esc(s)}</text>')


def switch(x, y, on, c):
    """x,y = bal felső sarok; 40x24."""
    if on:
        return (f'<rect x="{x}" y="{y}" width="40" height="24" rx="12" fill="{c["primary"]}"/>'
                f'<circle cx="{x + 28}" cy="{y + 12}" r="9" fill="{c["on_primary"]}"/>')
    return (f'<rect x="{x}" y="{y}" width="40" height="24" rx="12" fill="{c["track_off"]}"/>'
            f'<circle cx="{x + 12}" cy="{y + 12}" r="8" fill="{c["thumb_off"]}"/>')


def chevron(x, y, c):
    return f'<path d="M{x - 3} {y - 5} L{x + 2} {y} L{x - 3} {y + 5}" stroke="{c["hint"]}" stroke-width="1.6" fill="none"/>'


def lock_icon(cx, cy, c, color=None, scale=1.0):
    col = color or c["primary"]
    s = scale
    return (f'<g transform="translate({cx},{cy}) scale({s})">'
            f'<path d="M-9 -4 V-10 A9 9 0 0 1 9 -10 V-4" stroke="{col}" stroke-width="3" fill="none"/>'
            f'<rect x="-13" y="-4" width="26" height="20" rx="4" fill="{col}"/>'
            f'<circle cx="0" cy="5" r="3" fill="{c["screen"]}"/></g>')


def fingerprint(cx, cy, col, scale=1.0):
    arcs = []
    for r in (4, 8, 12, 16):
        arcs.append(f'<path d="M{-r} 2 A{r} {r} 0 0 1 {r} 2" stroke="{col}" stroke-width="2" fill="none" stroke-linecap="round"/>')
    arcs.append(f'<path d="M-4 2 V10 M4 2 V12 M-8 2 V8 M8 2 V9 M-12 2 V5 M12 2 V6" stroke="{col}" stroke-width="2" stroke-linecap="round"/>')
    return f'<g transform="translate({cx},{cy}) scale({scale})">{"".join(arcs)}</g>'


def backspace(cx, cy, col):
    return (f'<g transform="translate({cx},{cy})">'
            f'<path d="M-14 0 L-6 -9 H13 V9 H-6 Z" stroke="{col}" stroke-width="2" fill="none" stroke-linejoin="round"/>'
            f'<path d="M-1 -4 L7 4 M7 -4 L-1 4" stroke="{col}" stroke-width="2" stroke-linecap="round"/></g>')


def frame_open(c):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}" '
            f'font-family="Arial, sans-serif"><rect width="{W}" height="{H}" fill="{c["outer"]}"/>'
            f'<g transform="translate(20,20)"><rect width="360" height="740" rx="24" fill="{c["screen"]}" stroke="{c["frame"]}"/>')


FRAME_CLOSE = "</g></svg>"


def topbar(title, c):
    return text(20, 44, f"←  {title}", 20, c["text"], "bold")


def dots(n_filled, n_total, cy, c, color=None):
    gap = 24
    x0 = 180 - (n_total - 1) * gap / 2
    out = []
    for i in range(n_total):
        x = x0 + i * gap
        if i < n_filled:
            out.append(f'<circle cx="{x}" cy="{cy}" r="7" fill="{color or c["primary"]}"/>')
        else:
            out.append(f'<circle cx="{x}" cy="{cy}" r="7" fill="none" stroke="{color or c["dot_empty"]}" stroke-width="2"/>')
    return "".join(out)


def keypad(top, c, bottom_left=None, dim=False, bio_active=True, order="1234567890"):
    """3x4 billentyűzet; bottom_left: None | 'bio'. order: a 10 számjegy sorrendje (kevert billentyűzethez)."""
    xs = (90, 180, 270)
    o = order
    rows = [(o[0], o[1], o[2]), (o[3], o[4], o[5]), (o[6], o[7], o[8]), (None, o[9], "back")]
    letters = {"2": "ABC", "3": "DEF", "4": "GHI", "5": "JKL", "6": "MNO", "7": "PQRS", "8": "TUV", "9": "WXYZ"}
    if order != "1234567890":
        letters = {}
    out = []
    op = ' opacity="0.35"' if dim else ""
    for r, row in enumerate(rows):
        cy = top + r * 76
        for i, k in enumerate(row):
            cx = xs[i]
            if k is None:
                if bottom_left == "bio":
                    o = "" if bio_active else op
                    out.append(f'<g{o}><circle cx="{cx}" cy="{cy}" r="32" fill="{c["primary_soft"]}"/>'
                               f'{fingerprint(cx, cy - 3, c["primary"], 1.15)}</g>')
                continue
            if k == "back":
                out.append(f'<g{op}>{backspace(cx, cy, c["text"])}</g>')
                continue
            out.append(f'<g{op}><circle cx="{cx}" cy="{cy}" r="32" fill="{c["key"]}"/>'
                       + text(cx, cy + 6 if k not in letters else cy + 3, k, 24, c["text"], anchor="middle")
                       + (text(cx, cy + 18, letters[k], 8, c["hint"], anchor="middle") if k in letters else "")
                       + "</g>")
    return "".join(out)


def button(x, y, w, label, c, filled=True, enabled=True):
    op = "" if enabled else ' opacity="0.4"'
    if filled:
        return (f'<g{op}><rect x="{x}" y="{y}" width="{w}" height="44" rx="22" fill="{c["primary"]}"/>'
                + text(x + w / 2, y + 27, label, 15, c["on_primary"], "bold", "middle") + "</g>")
    return text(x + w / 2, y + 27, label, 14, c["secondary"], "bold", "middle")


# ---------------------------------------------------------------- képernyők

def s01_settings(c):
    p = [frame_open(c), topbar("Beállítások", c)]
    p.append(text(20, 84, "MEGJELENÉS", 12, c["section"], "bold"))
    p.append(f'<rect x="16" y="94" width="328" height="116" rx="12" fill="{c["card"]}"/>')
    p.append(text(32, 126, "Nyelv", 14, c["text"]) + text(328, 126, "Magyar ▾", 14, c["secondary"], anchor="end"))
    p.append(f'<line x1="32" y1="148" x2="328" y2="148" stroke="{c["divider"]}"/>')
    p.append(text(32, 172, "Összegek elrejtése", 14, c["text"]))
    p.append(text(32, 190, "Indításkor csillagok a főoldalon", 11, c["hint"]))
    p.append(switch(288, 166, False, c))

    p.append(text(20, 240, "BIZTONSÁG", 12, c["section"], "bold"))
    y = 250
    p.append(f'<rect x="16" y="{y}" width="328" height="344" rx="12" fill="{c["card"]}"/>')
    rows = [
        ("switch", "Alkalmazászár", "PIN-kód indításkor és visszatéréskor", True),
        ("link", "PIN-kód módosítása", None, None),
        ("switch", "Feloldás biometriával", "Ujjlenyomat vagy arc", True),
        ("value", "Automatikus zárolás", "Ennyi idő után a háttérben", "1 perc ▾"),
        ("switch", "Kevert számbillentyűzet", "A számjegyek minden alkalommal máshol", False),
    ]
    ry = y
    for i, (kind, label, hint, val) in enumerate(rows):
        h = 72 if hint else 56
        if i == 1:
            h = 56
        mid = ry + h / 2
        if hint:
            p.append(text(32, mid - 2, label, 14, c["text"]))
            p.append(text(32, mid + 16, hint, 11, c["hint"]))
        else:
            p.append(text(32, mid + 5, label, 14, c["text"]))
        if kind == "switch":
            p.append(switch(288, mid - 12, val, c))
        elif kind == "link":
            p.append(chevron(324, mid, c))
        else:
            p.append(text(328, mid + 5, val, 14, c["secondary"], anchor="end"))
        ry += h
        if i < len(rows) - 1:
            p.append(f'<line x1="32" y1="{ry}" x2="328" y2="{ry}" stroke="{c["divider"]}"/>')

    p.append(text(20, 624, "PÉNZNEM", 12, c["section"], "bold"))
    p.append(f'<rect x="16" y="634" width="328" height="100" rx="12" fill="{c["card"]}"/>')
    p.append(text(32, 666, "Alap pénznem", 14, c["text"]) + text(328, 666, "HUF ▾", 14, c["secondary"], anchor="end"))
    p.append(f'<line x1="32" y1="688" x2="328" y2="688" stroke="{c["divider"]}"/>')
    p.append(text(32, 716, "Pénznemek és árfolyamok", 14, c["text"]) + chevron(324, 711, c))
    p.append(FRAME_CLOSE)
    return "".join(p)


def pin_entry(c, title, step, heading, sub, filled, total, msg=None, msg_color=None, dot_color=None,
              bottom="ok", ok_enabled=True):
    p = [frame_open(c), topbar(title, c)]
    if step:
        p.append(text(180, 84, step, 12, c["section"], "bold", "middle"))
    p.append(f'<circle cx="180" cy="134" r="30" fill="{c["primary_soft"]}"/>' + lock_icon(180, 137, c))
    p.append(text(180, 200, heading, 18, c["text"], "bold", "middle"))
    p.append(text(180, 224, sub, 13, c["hint"], anchor="middle"))
    p.append(dots(filled, total, 262, c, dot_color))
    if msg:
        p.append(text(180, 300, msg, 13, msg_color or c["error"], anchor="middle"))
    p.append(keypad(352, c, None))
    if bottom == "ok":
        p.append(button(40, 668, 280, "Tovább", c, enabled=ok_enabled))
    p.append(FRAME_CLOSE)
    return "".join(p)


def s02_setup(c):
    return pin_entry(c, "PIN-kód beállítása", "1. LÉPÉS / 2", "Adj meg egy új PIN-kódot",
                     "4–8 számjegy", 4, 4)


def s03_confirm_error(c):
    return pin_entry(c, "PIN-kód beállítása", "2. LÉPÉS / 2", "Írd be újra a PIN-kódot",
                     "Ellenőrzés", 4, 4, "A két PIN-kód nem egyezik. Kezdd újra.",
                     dot_color=c["error"], ok_enabled=False)


def s09_change_current(c):
    return pin_entry(c, "PIN-kód módosítása", "1. LÉPÉS / 3", "Add meg a jelenlegi PIN-kódot",
                     "Utána kérjük az újat", 2, 4, ok_enabled=False)


def lock_base(c, filled=0, dot_color=None, msg=None, msg_color=None, dim=False, warn=None, order="1234567890"):
    p = [frame_open(c)]
    p.append(f'<circle cx="180" cy="108" r="34" fill="{c["primary"]}"/>'
             + lock_icon(180, 111, c, c["on_primary"], 1.05))
    p.append(text(180, 172, "GarasLog", 20, c["text"], "bold", "middle"))
    p.append(text(180, 198, "Add meg a PIN-kódot", 14, c["hint"], anchor="middle"))
    p.append(dots(filled, 4, 240, c, dot_color))
    if msg:
        p.append(text(180, 280, msg, 13, msg_color or c["error"], anchor="middle"))
    if warn:
        t1, t2 = warn
        p.append(f'<rect x="40" y="262" width="280" height="56" rx="12" fill="{c["warn_bg"]}"/>')
        p.append(text(180, 284, t1, 13, c["warn"], "bold", "middle"))
        p.append(text(180, 304, t2, 13, c["warn"], anchor="middle"))
    p.append(keypad(370, c, "bio", dim=dim, order=order))
    p.append(text(180, 704, "Elfelejtetted a PIN-kódot?", 13, c["secondary"], "bold", "middle"))
    return p


def s04_lock(c):
    p = lock_base(c, 0)
    p.append(FRAME_CLOSE)
    return "".join(p)


def s05_lock_error(c):
    p = lock_base(c, 4, c["error"], "Hibás PIN-kód. Még 2 próbálkozás.")
    p.append(FRAME_CLOSE)
    return "".join(p)


def s06_lock_wait(c):
    p = lock_base(c, 0, None, dim=True, warn=("Túl sok hibás próbálkozás", "Próbáld újra 0:28 múlva"))
    p.append(FRAME_CLOSE)
    return "".join(p)


def s07_biometric(c):
    p = lock_base(c, 0)
    p.append(f'<rect width="360" height="740" rx="24" fill="{c["scrim"]}" opacity="{c["scrim_op"]}"/>')
    p.append(f'<path d="M0 440 Q0 420 24 420 H336 Q360 420 360 440 V716 Q360 740 336 740 H24 Q0 740 0 716 Z" fill="{c["sheet"]}"/>')
    p.append(text(180, 470, "GarasLog feloldása", 20, c["text"], "bold", "middle"))
    p.append(text(180, 496, "Érintsd meg az ujjlenyomat-érzékelőt", 13, c["hint"], anchor="middle"))
    p.append(f'<circle cx="180" cy="582" r="40" fill="{c["primary_soft"]}"/>' + fingerprint(180, 578, c["primary"], 1.9))
    p.append(text(180, 690, "PIN-kód használata", 14, c["secondary"], "bold", "middle"))
    p.append(text(180, 724, "(a rendszer biometrikus ablaka)", 10, c["hint"], anchor="middle"))
    p.append(FRAME_CLOSE)
    return "".join(p)


def s08_forgot(c):
    p = lock_base(c, 0)
    p.append(f'<rect width="360" height="740" rx="24" fill="{c["scrim"]}" opacity="{c["scrim_op"]}"/>')
    p.append(f'<rect x="24" y="236" width="312" height="252" rx="28" fill="{c["sheet"]}"/>')
    p.append(text(48, 280, "Elfelejtett PIN-kód", 20, c["text"], "bold"))
    lines = ["Új PIN-kódot a telefon képernyőzárával",
             "(minta, PIN vagy jelszó) állíthatsz be.",
             "Az adataid megmaradnak.", "",
             "Ha a telefonon nincs képernyőzár, csak",
             "az összes adat törlése segít – utána",
             "visszaállíthatod a legutóbbi mentést."]
    for i, ln in enumerate(lines):
        p.append(text(48, 312 + i * 20, ln, 13, c["hint"]))
    p.append(text(200, 470, "Mégse", 14, c["secondary"], "bold", "end"))
    p.append(text(312, 470, "Képernyőzár", 14, c["secondary"], "bold", "end"))
    p.append(FRAME_CLOSE)
    return "".join(p)


def s10_lock_scrambled(c):
    p = lock_base(c, 1, order="7305926148")
    p.append(FRAME_CLOSE)
    return "".join(p)


def s11_reauth(c):
    p = [frame_open(c), topbar("Megerősítés", c)]
    p.append(f'<circle cx="180" cy="134" r="30" fill="{c["primary_soft"]}"/>' + lock_icon(180, 137, c))
    p.append(text(180, 200, "Add meg a PIN-kódot", 18, c["text"], "bold", "middle"))
    p.append(text(180, 224, "A mentés fájlba írásához szükséges", 13, c["hint"], anchor="middle"))
    p.append(dots(0, 4, 262, c))
    p.append(keypad(352, c, "bio"))
    p.append(text(180, 688, "Ugyanez kell az összes adat törlése előtt is.", 11, c["hint"], anchor="middle"))
    p.append(FRAME_CLOSE)
    return "".join(p)


def backup_bg(c):
    """Az Export / import képernyő egyszerűsítve (háttérnek a párbeszédablakok mögé)."""
    p = [frame_open(c), topbar("Export / import", c)]
    cards = [("Teljes mentés (JSON)", "Minden adat egy fájlba", "Mentés fájlba"),
             ("Visszaállítás mentésből", "Korábbi mentés betöltése", "Mentés kiválasztása…"),
             ("Tételek táblázatként (CSV)", "Excelben megnyitható", "CSV export")]
    for i, (t1, t2, b) in enumerate(cards):
        y = 72 + i * 168
        p.append(f'<rect x="16" y="{y}" width="328" height="152" rx="12" fill="{c["card"]}"/>')
        p.append(text(32, y + 32, t1, 15, c["text"], "bold"))
        p.append(text(32, y + 56, t2, 12, c["hint"]))
        p.append(f'<rect x="32" y="{y + 92}" width="160" height="40" rx="20" fill="{c["primary"]}"/>')
        p.append(text(112, y + 117, b, 13, c["on_primary"], "bold", "middle"))
    p.append(f'<rect width="360" height="740" rx="24" fill="{c["scrim"]}" opacity="{c["scrim_op"]}"/>')
    return p


def field(x, y, w, label, value, c, focused=False, enabled=True, error=None):
    op = "" if enabled else ' opacity="0.38"'
    col = c["error"] if error else (c["primary"] if focused else c["hint"])
    sw = 2 if focused or error else 1
    out = [f'<g{op}><rect x="{x}" y="{y}" width="{w}" height="52" rx="6" fill="none" stroke="{col}" stroke-width="{sw}"/>',
           f'<rect x="{x + 10}" y="{y - 8}" width="{len(label) * 6.4 + 8}" height="14" fill="{c["sheet"]}"/>',
           text(x + 14, y + 3, label, 11, col),
           text(x + 16, y + 32, value, 15, c["text"]) if value else "",
           f'<path d="M{x + w - 32} {y + 26} q10 -10 20 0 q-10 10 -20 0 Z" stroke="{c["hint"]}" stroke-width="1.6" fill="none"/>'
           f'<circle cx="{x + w - 22}" cy="{y + 26}" r="2.5" fill="{c["hint"]}"/></g>']
    if error:
        out.append(text(x + 14, y + 70, error, 11, c["error"]))
    return "".join(out)


def checkbox(x, y, checked, label, c):
    if checked:
        box = (f'<rect x="{x}" y="{y}" width="18" height="18" rx="3" fill="{c["primary"]}"/>'
               f'<path d="M{x + 4} {y + 9} l4 4 l7 -8" stroke="{c["on_primary"]}" stroke-width="2" fill="none"/>')
    else:
        box = f'<rect x="{x + 1}" y="{y + 1}" width="16" height="16" rx="3" fill="none" stroke="{c["hint"]}" stroke-width="2"/>'
    return box + text(x + 28, y + 14, label, 13, c["text"])


def export_dialog(c, plain):
    p = backup_bg(c)
    p.append(f'<rect x="20" y="150" width="320" height="{396 if plain else 384}" rx="28" fill="{c["sheet"]}"/>')
    p.append(text(44, 192, "Mentés titkosítása", 20, c["text"], "bold"))
    p.append(text(44, 220, "A fájlt csak ezzel a jelszóval lehet majd", 13, c["hint"]))
    p.append(text(44, 238, "visszaállítani. Az app nem jegyzi meg.", 13, c["hint"]))
    p.append(field(44, 262, 272, "Jelszó", "" if plain else "••••••••••", c, focused=not plain, enabled=not plain))
    p.append(field(44, 334, 272, "Jelszó újra", "" if plain else "••••••••••", c, enabled=not plain))
    p.append(checkbox(44, 404, plain, "Jelszó nélkül (nem titkosított)", c))
    if plain:
        p.append(f'<rect x="44" y="436" width="272" height="56" rx="10" fill="{c["warn_bg"]}"/>')
        p.append(text(56, 459, "A fájlt bárki elolvashatja, aki", 12, c["warn"]))
        p.append(text(56, 477, "hozzáfér (pl. felhő, e-mail).", 12, c["warn"]))
        by = 524
    else:
        p.append(text(44, 452, "Legalább 8 karakter. Ha elfelejted,", 12, c["hint"]))
        p.append(text(44, 470, "a mentés nem állítható vissza.", 12, c["hint"]))
        by = 512
    p.append(text(214, by, "Mégse", 14, c["secondary"], "bold", "end"))
    p.append(text(316, by, "Mentés…", 14, c["secondary"], "bold", "end"))
    p.append(FRAME_CLOSE)
    return "".join(p)


def s12_export_password(c):
    return export_dialog(c, plain=False)


def s13_export_plain(c):
    return export_dialog(c, plain=True)


def s14_import_password(c):
    p = backup_bg(c)
    p.append(f'<rect x="20" y="200" width="320" height="300" rx="28" fill="{c["sheet"]}"/>')
    p.append(text(44, 242, "Titkosított mentés", 20, c["text"], "bold"))
    p.append(text(44, 270, "garaslog-mentes-2026-12-21.json", 13, c["text"]))
    p.append(text(44, 290, "Add meg a mentéskor választott jelszót.", 13, c["hint"]))
    p.append(field(44, 314, 272, "Jelszó", "•••••••", c, focused=True, error="Hibás jelszó, vagy a fájl sérült."))
    p.append(text(214, 472, "Mégse", 14, c["secondary"], "bold", "end"))
    p.append(text(316, 472, "Megnyitás", 14, c["secondary"], "bold", "end"))
    p.append(FRAME_CLOSE)
    return "".join(p)


SCREENS = [
    ("01-beallitasok-biztonsag", s01_settings),
    ("02-pin-beallitasa", s02_setup),
    ("03-pin-megerosites-hiba", s03_confirm_error),
    ("04-zarolas", s04_lock),
    ("05-zarolas-hibas-pin", s05_lock_error),
    ("06-zarolas-varakozas", s06_lock_wait),
    ("07-biometria", s07_biometric),
    ("08-elfelejtett-pin", s08_forgot),
    ("09-pin-modositasa", s09_change_current),
    ("10-zarolas-kevert", s10_lock_scrambled),
    ("11-megerosites-exporthoz", s11_reauth),
    ("12-export-jelszo", s12_export_password),
    ("13-export-jelszo-nelkul", s13_export_plain),
    ("14-import-jelszo", s14_import_password),
]
COLS = 5


def inner(svg):
    """Egy képernyő SVG-jének belseje (az összesítő laphoz)."""
    start = svg.index(">", svg.index("<svg")) + 1
    return svg[start:svg.rindex("</svg>")]


def main():
    for theme, c in THEMES.items():
        d = OUT / theme
        d.mkdir(exist_ok=True)
        cells = []
        for i, (name, fn) in enumerate(SCREENS):
            svg = fn(c)
            (d / f"{name}.svg").write_text(svg, encoding="utf-8")
            col, row = i % COLS, i // COLS
            cells.append(f'<g transform="translate({col * W},{row * H})">{inner(svg)}</g>')
        rows = -(-len(SCREENS) // COLS)
        sw, sh = COLS * W, rows * H
        sheet = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{sw}" height="{sh}" '
                 f'viewBox="0 0 {sw} {sh}" font-family="Arial, sans-serif">'
                 f'<rect width="{sw}" height="{sh}" fill="{c["outer"]}"/>{"".join(cells)}</svg>')
        (OUT / f"osszes-{theme}.svg").write_text(sheet, encoding="utf-8")


if __name__ == "__main__":
    main()
