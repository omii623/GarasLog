"""Egyenleg-egyeztetés látványtervek: SVG-forrásokat ír (csak szövegsablon, grafikai könyvtár nélkül).

A PNG-t és a .figcraft fájlt a FigCraft CLI készíti belőlük (lásd render.sh).
Futtatás: python gen_mockups.py  →  light/*.svg, dark/*.svg, osszes-*.svg, valtozatok-*.svg
A színek az app témájából valók (ui/theme/Theme.kt + a Material 3 alapértékei).
"""

from pathlib import Path

OUT = Path(__file__).parent
W, H = 400, 780

THEMES = {
    "light": dict(
        outer="#E1E5EC", screen="#F5F6FA", frame="#B4B9C2", card="#FFFFFF", text="#1D1B20", hint="#757575",
        divider="#E4E2E8", outline="#79747E", hero="#1E3A5F", on_hero="#FFFFFF", hero_muted="#B8C7DD",
        primary="#1E3A5F", secondary="#1565C0", income="#2E7D32", expense="#C62828", exchange="#1565C0",
        warn="#E65100", warn_bg="#FFF3E0", ok_bg="#E3F1E4", ex_bg="#E3ECF7", kb="#DDE1E9", key="#FFFFFF",
        scrim_op="0.36", sheet="#FFFFFF", snack="#322F35", snack_text="#F5EFF7", snack_action="#90B4E0", tile="#FFFFFF",
        badge_op="0.16", neutral="#5F6B7A",
    ),
    "dark": dict(
        outer="#07080A", screen="#121418", frame="#3A3F48", card="#1E2128", text="#E6E0E9", hint="#CAC4D0",
        divider="#383B43", outline="#938F99", hero="#243B5A", on_hero="#FFFFFF", hero_muted="#B8C7DD",
        primary="#90B4E0", secondary="#42A5F5", income="#66BB6A", expense="#EF5350", exchange="#42A5F5",
        warn="#FFB74D", warn_bg="#3E2A12", ok_bg="#1D3323", ex_bg="#1C2F45", kb="#191B20", key="#2C3038",
        scrim_op="0.6", sheet="#1E2128", snack="#E6E0E9", snack_text="#322F35", snack_action="#1E3A5F", tile="#262A32",
        badge_op="0.24", neutral="#A5B0BF",
    ),
}

# Material ikonok (24x24)
IC = dict(
    back="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z",
    edit="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z",
    cart="M7 18c-1.1 0-1.99.9-1.99 2S5.9 22 7 22s2-.9 2-2-.9-2-2-2zM1 2v2h2l3.6 7.59-1.35 2.45c-.16.28-.25.61-.25.96 0 1.1.9 2 2 2h12v-2H7.42c-.14 0-.25-.11-.25-.25l.03-.12.9-1.63h7.45c.75 0 1.41-.41 1.75-1.03l3.58-6.49c.08-.14.12-.31.12-.48 0-.55-.45-1-1-1H5.21l-.94-2H1zm16 16c-1.1 0-1.99.9-1.99 2s.89 2 1.99 2 2-.9 2-2-.9-2-2-2z",
    bank="M4 10v7h3v-7H4zm6 0v7h3v-7h-3zM2 22h19v-3H2v3zm14-12v7h3v-7h-3zm-4.5-9L2 6v2h19V6l-9.5-5z",
    check="M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z",
    car="M18.92 6.01C18.72 5.42 18.16 5 17.5 5h-11c-.66 0-1.21.42-1.42 1.01L3 12v8c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-1h12v1c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-8l-2.08-5.99zM6.5 16c-.83 0-1.5-.67-1.5-1.5S5.67 13 6.5 13s1.5.67 1.5 1.5S7.33 16 6.5 16zm11 0c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5zM5 11l1.5-4.5h11L19 11H5z",
    home="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z",
    beach="M13.127 14.56l1.43-1.43 6.44 6.443L19.57 21zM17.42 8.83l2.86-2.86c-3.95-3.95-10.35-3.96-14.3-.02 3.93-1.3 8.31-.25 11.44 2.88zM5.95 5.98c-3.94 3.95-3.93 10.35.02 14.3l2.86-2.86C5.7 14.29 4.65 9.91 5.95 5.98zM5.97 5.96l-.01.01c-.38 3.01 1.17 6.88 4.3 10.02l5.73-5.73c-3.13-3.13-7.01-4.68-10.02-4.3z",
    cash="M19 14V6c0-1.1-.9-2-2-2H3c-1.1 0-2 .9-2 2v8c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zm-9-1c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm13-6v11c0 1.1-.9 2-2 2H4v-2h17V7h2z",
    balance="M13 7.83c.85-.3 1.53-.98 1.83-1.83H18l-3 7c0 1.66 1.57 3 3.5 3s3.5-1.34 3.5-3l-3-7h2V4h-6.17c-.41-1.17-1.52-2-2.83-2s-2.42.83-2.83 2H3v2h2l-3 7c0 1.66 1.57 3 3.5 3S9 14.66 9 13L6 6h3.17c.3.85.98 1.53 1.83 1.83V19H2v2h20v-2h-9V7.83zM20.37 13h-3.74l1.87-4.36L20.37 13zm-13 0H3.63L5.5 8.64 7.37 13z",
    cal="M20 3h-1V1h-2v2H7V1H5v2H4c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 18H4V8h16v13z",
    eye="M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z",
    eyeoff="M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2z",
    add="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z",
    remove="M19 13H5v-2h14v2z",
    close="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z",
    swap="M9.01 14H2v2h7.01v3L13 15l-3.99-4v3zm5.98-1v-3H22V8h-7.01V5L11 9l3.99 4z",
    right="M8.59 16.59L13.17 12 8.59 7.41 10 6l6 6-6 6-1.41-1.41z",
    down="M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6 1.41-1.41z",
    info="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z",
    repeat="M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z",
    work="M20 6h-4V4c0-1.11-.89-2-2-2h-4c-1.11 0-2 .89-2 2v2H4c-1.11 0-1.99.89-1.99 2L2 19c0 1.11.89 2 2 2h16c1.11 0 2-.89 2-2V8c0-1.11-.89-2-2-2zm-6 0h-4V4h4v2z",
    bills="M18 17H6v-2h12v2zm0-4H6v-2h12v2zm0-4H6V7h12v2zM3 22l1.5-1.5L6 22l1.5-1.5L9 22l1.5-1.5L12 22l1.5-1.5L15 22l1.5-1.5L18 22l1.5-1.5L21 22V2l-1.5 1.5L18 2l-1.5 1.5L15 2l-1.5 1.5L12 2l-1.5 1.5L9 2 7.5 3.5 6 2 4.5 3.5 3 2v20z",
    fun="M18 3v2h-2V3H8v2H6V3H4v18h2v-2h2v2h8v-2h2v2h2V3h-2zM8 17H6v-2h2v2zm0-4H6v-2h2v2zm0-4H6V7h2v2zm10 8h-2v-2h2v2zm0-4h-2v-2h2v2zm0-4h-2V7h2v2z",
    bag="M18 6h-2c0-2.21-1.79-4-4-4S8 3.79 8 6H6c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2zm-6-2c1.1 0 2 .9 2 2h-4c0-1.1.9-2 2-2zm6 16H6V8h12v12z",
    bksp="M22 3H7c-.69 0-1.23.35-1.59.88L0 12l5.41 8.11c.36.53.9.89 1.59.89h15c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-3 12.59L17.59 17 14 13.41 10.41 17 9 15.59 12.59 12 9 8.41 10.41 7 14 10.59 17.59 7 19 8.41 15.41 12 19 15.59z",
    split="M14 4l2.29 2.29-2.88 2.88 1.42 1.42 2.88-2.88L20 10V4h-6zm-4 0H4v6l2.29-2.29 4.71 4.7V20h2v-8.41l-5.29-5.3L10 4z",
)
CASH, BANK, EUR, RSD, USD = "#2E7D32", "#1565C0", "#29B6F6", "#AB47BC", "#66BB6A"


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def t(x, y, s, size=14, fill="#222", b=False, a="start"):
    w = ' font-weight="bold"' if b else ""
    return f'<text x="{x}" y="{y}" font-size="{size}"{w} fill="{fill}" text-anchor="{a}">{esc(s)}</text>'


def ic(name, cx, cy, col, size=24):
    s = size / 24
    return f'<g transform="translate({cx - size / 2},{cy - size / 2}) scale({s:.4f})"><path d="{IC[name]}" fill="{col}"/></g>'


def r(x, y, w, h, rx, fill, stroke=None, sw=1):
    st = f' stroke="{stroke}" stroke-width="{sw}"' if stroke else ""
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}"{st}/>'


def ln(x1, y, x2, col):
    return f'<line x1="{x1}" y1="{y}" x2="{x2}" y2="{y}" stroke="{col}"/>'


def badge(name, cx, cy, col, c, rad=16):
    return (f'<circle cx="{cx}" cy="{cy}" r="{rad}" fill="{col}" fill-opacity="{c["badge_op"]}"/>'
            + ic(name, cx, cy, col, rad * 1.15))


def op(c):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}" '
            f'font-family="Arial, sans-serif"><rect width="{W}" height="{H}" fill="{c["outer"]}"/>'
            f'<g transform="translate(20,20)">' + r(0, 0, 360, 740, 24, c["screen"], c["frame"]))


END = "</g></svg>"


def bar(title, c, *actions):
    p = ic("back", 28, 36, c["text"]) + t(56, 43, title, 20, c["text"], True)
    for i, a in enumerate(actions):
        p += ic(a, 332 - i * 44, 36, c["text"])
    return p


def nav(c, active=3):
    items = [("home", "Főoldal"), ("bills", "Tranzakciók"), ("work", "Kimutatások"), ("add", "Továbbiak")]
    p = f'<path d="M0 676 H360 V716 A24 24 0 0 1 336 740 H24 A24 24 0 0 1 0 716 Z" fill="{c["card"]}"/>'
    for i, (n, l) in enumerate(items):
        cx = 45 + i * 90
        col = c["primary"] if i == active else c["hint"]
        if i == 2:
            p += "".join(r(cx - 9 + k * 7, 704 - h, 4, h, 1, col) for k, h in enumerate((10, 16, 7)))
        elif i == 3:
            p += "".join(f'<circle cx="{cx - 7 + k * 7}" cy="696" r="2.4" fill="{col}"/>' for k in range(3))
        else:
            p += ic(n, cx, 696, col, 22)
        p += t(cx, 722, l, 11, col, i == active, "middle")
    return p


def btn(x, y, w, label, c, kind="fill", h=48, icon=None, size=15):
    if kind == "fill":
        bg, fg, st = c["hero"], "#FFFFFF", None
    elif kind == "ok":
        bg, fg, st = "#2E7D32", "#FFFFFF", None
    elif kind == "off":
        bg, fg, st = c["divider"], c["hint"], None
    else:
        bg, fg, st = "none", c["primary"], c["outline"]
    p = r(x, y, w, h, 14, bg, st)
    cx = x + w / 2
    if icon:
        half = len(label) * size * 0.27
        p += ic(icon, cx - half - 6, y + h / 2, fg, 20)
        cx += 12
    return p + t(cx, y + h / 2 + 5, label, size, fg, True, "middle")


def keyboard(c, top=508):
    p = f'<path d="M0 {top} H360 V716 A24 24 0 0 1 336 740 H24 A24 24 0 0 1 0 716 Z" fill="{c["kb"]}"/>'
    rows = ["123-", "456 ", "789<", ",0.>"]
    lab = {"-": "−", " ": "szóköz"}
    for ri, row in enumerate(rows):
        for ci, k in enumerate(row):
            x, y = 8 + ci * 87, top + 8 + ri * 54
            special = ci == 3
            p += r(x, y, 82, 48, 8, c["hero"] if k == ">" else (c["divider"] if special else c["key"]))
            cx, cy = x + 41, y + 24
            if k == "<":
                p += ic("bksp", cx, cy, c["text"], 22)
            elif k == ">":
                p += ic("check", cx, cy, "#FFFFFF", 22)
            else:
                p += t(cx, cy + (5 if k == " " else 8), lab.get(k, k), 12 if k == " " else 22, c["text"], a="middle")
    return p


def txrow(y, icon, col, title, sub, amount, acol, c, x=16, w=328):
    return (badge(icon, x + 28, y + 29, col, c) + t(x + 56, y + 25, title, 14, c["text"])
            + t(x + 56, y + 43, sub, 12, c["hint"]) + t(x + w - 12, y + 34, amount, 14, acol, True, "end"))


def acc_head(y, icon, col, name, sub, c):
    return badge(icon, 36, y + 20, col, c, 20) + t(68, y + 17, name, 16, c["text"], True) + t(68, y + 35, sub, 12, c["hint"])


def compare(y, c, have, real, diff, note, dcol, dbg, icon=None):
    p = r(16, y, 328, 128, 12, c["card"])
    p += t(32, y + 28, "Nyilvántartva", 14, c["hint"]) + t(328, y + 28, have, 14, c["text"], a="end")
    p += t(32, y + 52, "Valójában", 14, c["hint"]) + t(328, y + 52, real, 14, c["text"], a="end")
    p += f'<path d="M16 {y + 68} H344 V{y + 116} A12 12 0 0 1 332 {y + 128} H28 A12 12 0 0 1 16 {y + 116} Z" fill="{dbg}"/>'
    if icon:
        return p + ic(icon, 42, y + 98, dcol, 24) + t(62, y + 104, diff, 17, dcol, True)
    return p + t(32, y + 93, "Eltérés", 14, dcol, True) + t(32, y + 113, note, 12, dcol) + t(328, y + 101, diff, 20, dcol, True, "end")


def amount(y, value, sym, c, cursor=True, label="Mennyi van rajta valójában?"):
    p = t(180, y, label, 14, c["hint"], a="middle")
    p += t(180, y + 48, f"{value} {sym}", 36, c["text"], True, "middle")
    p += r(80, y + 62, 200, 2, 1, c["primary"])
    p += f'<circle cx="40" cy="{y + 36}" r="17" fill="none" stroke="{c["outline"]}"/>' + t(40, y + 42, "±", 18, c["text"], a="middle")
    return p


def datechip(y, c, label="2026.12.26. (ma)"):
    return (r(104, y, 152, 34, 17, c["card"], c["divider"]) + ic("cal", 124, y + 17, c["hint"], 16)
            + t(138, y + 22, label, 13, c["text"]))


def info(y, lines, c, h=None, icon="info", action=None):
    h = h or 24 + 18 * len(lines)
    p = r(16, y, 328, h, 12, c["warn_bg"]) + ic(icon, 38, y + h / 2, c["warn"], 20)
    y0 = y + h / 2 - 9 * len(lines) + 13
    for i, l in enumerate(lines):
        p += t(58, y0 + i * 18, l, 12.5, c["warn"], i == 0)
    if action:
        p += ic("right", 328, y + h / 2, c["warn"], 22)
    return p


# ------------------------------------------------------------------ képernyők

def account_page(c, balance, last, rows, entry="button", snack=None):
    p = [op(c), bar("Készpénz", c, *(("edit", "balance") if entry == "icon" else ("edit",)))]
    p.append(r(16, 64, 328, 108, 16, c["hero"]))
    p.append('<circle cx="56" cy="118" r="24" fill="#66BB6A" fill-opacity="0.28"/>' + ic("cash", 56, 118, "#8FD694", 28))
    p.append(t(96, 94, "Egyenleg (HUF)", 12, c["hero_muted"]))
    p.append(t(96, 126, balance, 26, "#FFFFFF", True))
    p.append(t(96, 152, "Kezdő egyenleg: 50 000 Ft", 12, c["hero_muted"]))
    y = 184
    if entry == "button":
        p.append(btn(16, y, 328, "Egyenleg egyeztetése", c, "line", icon="balance"))
        p.append(t(180, y + 68, last, 12, c["hint"], a="middle"))
        y += 88
    p.append(t(16, y + 24, "Tételek", 16, c["text"], True))
    y += 38
    p.append(r(16, y, 328, 58 * len(rows), 12, c["card"]))
    for i, row in enumerate(rows):
        if i:
            p.append(ln(28, y + 58 * i, 332, c["divider"]))
        p.append(txrow(y + 58 * i, *row, c))
    if snack:
        p.append(r(12, 678, 336, 48, 8, c["snack"]) + t(28, 707, snack, 13.5, c["snack_text"]))
        p.append(t(332, 707, "Visszavonás", 13.5, c["snack_action"], True, "end"))
    p.append(END)
    return "".join(p)


def base_rows(c):
    return [
        ("cart", "#EF5350", "Élelmiszer · Bevásárlás", "dec. 23. · Készpénz", "−9 840 Ft", c["expense"]),
        ("work", "#66BB6A", "Egyéb bevétel · Eladás", "dec. 20. · Készpénz", "+15 000 Ft", c["income"]),
        ("car", "#26A69A", "Közlekedés · Parkolás", "dec. 18. · Készpénz", "−1 200 Ft", c["expense"]),
        ("fun", "#AB47BC", "Szórakozás · Mozi/színház", "dec. 14. · Készpénz", "−5 600 Ft", c["expense"]),
        ("cart", "#EF5350", "Élelmiszer · Étterem", "dec. 11. · Készpénz", "−7 350 Ft", c["expense"]),
    ]


def s01(c):
    return account_page(c, "84 300 Ft", "Utoljára egyeztetve: nov. 30.", base_rows(c))


def s01c(c):
    return account_page(c, "84 300 Ft", "", base_rows(c), entry="icon")


def s02(c):
    p = [op(c), t(16, 42, "Főoldal", 24, c["text"], True), t(344, 41, "2026. december", 14, c["hint"], a="end")]
    p.append(r(16, 60, 328, 164, 16, c["hero"]))
    p.append(t(32, 92, "Teljes egyenleg (HUF)", 12, c["hero_muted"]) + ic("eye", 320, 88, c["hero_muted"], 22))
    p.append(t(32, 128, "895 140 Ft", 28, "#FFFFFF", True))
    p.append(t(32, 152, "696 780 Ft · 240,00 € · 18 000 din. · 120,00 $", 12, c["hero_muted"]))
    p.append('<rect x="32" y="172" width="296" height="36" rx="18" fill="#FFFFFF" fill-opacity="0.13"/>')
    p.append(ic("balance", 54, 190, "#FFFFFF", 18) + t(72, 195, "Egyeztetés", 13.5, "#FFFFFF", True)
             + t(312, 195, "26 napja volt", 12, c["hero_muted"], a="end"))
    for i, (l, v, col) in enumerate((("Bevétel", "+620 000", c["income"]), ("Kiadás", "−410 500", c["expense"]), ("Havi egyenleg", "+209 500", c["text"]))):
        x = 16 + i * 111.5
        p.append(r(x, 236, 105, 62, 12, c["card"]) + t(x + 12, 258, l, 11, c["hint"]) + t(x + 12, 282, v, 14, col, True))
    for i, (l, n, col) in enumerate((("Bevétel", "add", c["income"]), ("Kiadás", "remove", c["expense"]), ("Váltás", "swap", c["exchange"]))):
        x = 16 + i * 111.5
        p.append(r(x, 310, 105, 80, 16, col) + ic(n, x + 52, 336, "#FFFFFF") + t(x + 52.5, 371, l, 15, "#FFFFFF", True, "middle"))
    p.append(t(16, 422, "Legutóbbi tételek", 16, c["text"], True) + r(16, 436, 328, 232, 12, c["card"]))
    rows = [("cart", "#EF5350", "Élelmiszer · Bevásárlás", "dec. 23. · Készpénz", "−9 840 Ft", c["expense"]),
            ("bills", "#FFA726", "Számlák · Internet", "dec. 22. · Bankszámla", "−6 990 Ft", c["expense"]),
            ("swap", c["exchange"], "Váltás HUF → EUR", "dec. 21. · 1 € = 399 Ft", "240,00 €", c["exchange"]),
            ("work", "#2E7D32", "Fizetés · Alapbér", "dec. 10. · Bankszámla", "+620 000 Ft", c["income"])]
    for i, row in enumerate(rows):
        if i:
            p.append(ln(28, 436 + 58 * i, 332, c["divider"]))
        p.append(txrow(436 + 58 * i, *row, c))
    p += [nav(c, 0), END]
    return "".join(p)


def head_amount(c, val="71 850", sym="Ft", icon="cash", col=CASH, name="Készpénz", code="HUF", title="Egyeztetés", extra=()):
    return [op(c), bar(title, c, *extra), acc_head(62, icon, col, name, code, c), datechip(65, c).replace('x="104"', 'x="192"')
            .replace("translate(116", "translate(204").replace('x="138"', 'x="226"'), amount(136, val, sym, c)]


def s03(c):
    p = head_amount(c)
    p.append(compare(216, c, "84 300 Ft", "71 850 Ft", "−12 450 Ft", "Ennyivel kevesebb van", c["expense"], tint(c, "expense")))
    p.append(btn(16, 356, 328, "Megadom, mire ment el", c, "line", icon="split"))
    p.append(btn(16, 412, 328, "Rögzítés korrekcióként", c))
    p.append(t(180, 484, "A korrekció beleszámít a havi kiadásba", 12, c["hint"], a="middle"))
    p += [keyboard(c), END]
    return "".join(p)


def tint(c, k):
    dark = c["screen"] == "#121418"
    return {"expense": "#3A2024" if dark else "#FCEAEA", "income": c["ok_bg"]}[k]


def s04(c):
    p = head_amount(c, "84 300")
    p.append(compare(216, c, "84 300 Ft", "84 300 Ft", "Pontosan egyezik", "", c["income"], c["ok_bg"], icon="check"))
    p.append(btn(16, 412, 328, "Kész, egyezik", c))
    p.append(t(180, 372, "Nem kerül be új tétel, csak feljegyezzük,", 12.5, c["hint"], a="middle"))
    p.append(t(180, 390, "hogy ma egyeztettél.", 12.5, c["hint"], a="middle"))
    p += [keyboard(c), END]
    return "".join(p)


CATS = [("Lakhatás", "home", "#5C6BC0"), ("Számlák", "bills", "#FFA726"), ("Élelmiszer", "cart", "#EF5350"),
        ("Közlekedés", "car", "#26A69A"), ("Szórakozás", "fun", "#AB47BC"), ("Vásárlás", "bag", "#FF7043"),
        ]


def seg(x, y, w, labels, sel, col, c):
    p = r(x, y, w, 36, 18, "none", c["outline"])
    hw = w / len(labels)
    p += r(x + sel * hw, y, hw, 36, 18, col)
    for i, l in enumerate(labels):
        p += t(x + hw * i + hw / 2, y + 23, l, 13.5, "#FFFFFF" if i == sel else c["text"], i == sel, "middle")
    return p


def scrim(c):
    return f'<rect width="360" height="740" rx="24" fill="#000000" fill-opacity="{c["scrim_op"]}"/>'


def cat_grid(y, sel, c, accent):
    p = ""
    for i, (n, icn, col) in enumerate(CATS):
        x, yy = 16 + (i % 3) * 112, y + (i // 3) * 76
        s = n == sel
        p += r(x, yy, 104, 68, 10, accent if s else c["tile"], None if s else col, 0.8)
        p += (ic(icn, x + 52, yy + 24, "#FFFFFF", 24) if s else badge(icn, x + 52, yy + 24, col, c, 14))
        p += t(x + 52, yy + 57, n, 12, "#FFFFFF" if s else c["text"], a="middle")
    return p


def settle(c, items, left, leftnote, btnlabel, close=True, total="−12 450 Ft", zero=False):
    p = [op(c), bar("Mire ment el?", c), t(56, 64, "Készpénz · 2026.12.26.", 12, c["hint"])]
    p.append(r(16, 84, 328, 100, 14, c["card"]))
    p.append(t(32, 112, "Eltérés", 13, c["hint"]) + t(328, 112, total, 15, c["text"], True, "end"))
    frac = 1 if zero else 8000 / 12450 if items else 0
    p.append(r(32, 124, 296, 8, 4, c["divider"]))
    if frac:
        p.append(r(32, 124, round(296 * frac), 8, 4, c["income"] if zero else c["secondary"]))
    p.append(t(32, 162, "Még megmagyarázatlan", 14, c["text"], True) + t(328, 163, left, 18, c["income"] if zero else c["warn"], True, "end"))
    y = 200
    if items:
        p.append(r(16, y, 328, 58 * len(items), 12, c["card"]))
        for i, (icn, col, ti, sub, am) in enumerate(items):
            if i:
                p.append(ln(28, y + 58 * i, 332, c["divider"]))
            p.append(badge(icn, 44, y + 58 * i + 29, col, c) + t(72, y + 58 * i + 25, ti, 14, c["text"]) + t(72, y + 58 * i + 43, sub, 12, c["hint"]))
            p.append(t(300, y + 58 * i + 34, am, 14, c["expense"], True, "end") + ic("close", 322, y + 58 * i + 29, c["hint"], 18))
        y += 58 * len(items) + 12
    p.append(btn(16, y, 328, "Tétel hozzáadása", c, "line", icon="add"))
    y += 64
    if leftnote:
        p.append(r(16, y, 328, 78, 12, "none", c["divider"]) + badge("balance", 44, y + 39, c["neutral"], c))
        p.append(t(72, y + 25, f"A maradék {left}", 13.5, c["text"], True))
        p.append(t(72, y + 44, "korrekcióként kerül be. Később is", 12, c["hint"]))
        p.append(t(72, y + 61, "megadhatod, mi volt.", 12, c["hint"]))
    p.append(btn(16, 672, 328, btnlabel, c, h=52))
    return p


ITEMS = [("cart", "#EF5350", "Élelmiszer · Bevásárlás", "dec. 24. · karácsonyi piac", "−6 500 Ft"),
         ("car", "#26A69A", "Közlekedés · Parkolás", "dec. 26.", "−1 500 Ft")]


def s05(c):
    p = settle(c, [], "−12 450 Ft", False, "Rögzítés")
    p.append(scrim(c))
    p.append(f'<path d="M0 158 A28 28 0 0 1 28 130 H332 A28 28 0 0 1 360 158 V716 A24 24 0 0 1 336 740 H24 A24 24 0 0 1 0 716 Z" fill="{c["sheet"]}"/>')
    p.append(r(164, 142, 32, 4, 2, c["outline"]))
    p.append(t(16, 178, "Tétel hozzáadása", 18, c["text"], True))
    p.append(seg(16, 194, 328, ("Kiadás", "Bevétel", "Átvezetés"), 0, "#C62828", c))
    p.append(t(180, 278, "6 500 Ft", 32, c["text"], True, "middle") + r(80, 292, 200, 2, 1, c["primary"]))
    p.append(t(180, 314, "Megmagyarázatlan: 12 450 Ft", 12, c["hint"], a="middle"))
    p.append(t(16, 344, "Kategória", 13, c["hint"], True) + cat_grid(356, "Élelmiszer", c, "#C62828"))
    p.append(t(180, 526, "Összes kategória  ▾", 13, c["secondary"], True, "middle"))
    x = 16
    for i, l in enumerate(("Bevásárlás", "Étterem", "Rendelés", "Reggeli")):
        w = [90, 74, 80, 72][i]
        p.append(r(x, 542, w, 32, 8, tint(c, "expense") if i == 0 else "none", c["expense"] if i == 0 else c["outline"])
                 + t(x + w / 2, 563, l, 12.5, c["expense"] if i == 0 else c["text"], i == 0, "middle"))
        x += w + 4
    p.append(r(16, 588, 150, 52, 4, "none", c["outline"]) + t(28, 606, "Dátum", 11, c["hint"]) + t(28, 627, "2026.12.24.", 14, c["text"]))
    p.append(r(174, 588, 170, 52, 4, "none", c["outline"]) + t(186, 606, "Megjegyzés", 11, c["hint"]) + t(186, 627, "karácsonyi piac", 14, c["text"]))
    p.append(btn(16, 656, 328, "Hozzáadás", c, h=52))
    p.append(END)
    return "".join(p)


def s06(c):
    return "".join(settle(c, ITEMS, "−4 450 Ft", True, "Rögzítés") + [END])


def s07(c):
    rows = [
        ("balance", c["neutral"], "Korrekció", "Ma · Készpénz", "−4 450 Ft", c["expense"]),
        ("car", "#26A69A", "Közlekedés · Parkolás", "Ma · Készpénz", "−1 500 Ft", c["expense"]),
        ("cart", "#EF5350", "Élelmiszer · Bevásárlás", "dec. 24. · Készpénz", "−6 500 Ft", c["expense"]),
    ] + base_rows(c)[:2]
    return account_page(c, "71 850 Ft", "Ma egyeztetve", rows, snack="Rendben, a számla egyezik.")


def s07b(c):
    p = [op(c)]
    p.append(f'<circle cx="180" cy="190" r="56" fill="{c["ok_bg"]}"/>' + ic("check", 180, 190, c["income"], 64))
    p.append(t(180, 288, "A számla egyezik", 24, c["text"], True, "middle"))
    p.append(t(180, 314, "Készpénz · 71 850 Ft", 15, c["hint"], a="middle"))
    p.append(r(16, 346, 328, 174, 12, c["card"]))
    for i, row in enumerate([
        ("cart", "#EF5350", "Élelmiszer · Bevásárlás", "dec. 24.", "−6 500 Ft", c["expense"]),
        ("car", "#26A69A", "Közlekedés · Parkolás", "Ma", "−1 500 Ft", c["expense"]),
        ("balance", c["neutral"], "Korrekció", "Kategória nélkül", "−4 450 Ft", c["expense"]),
    ]):
        if i:
            p.append(ln(28, 346 + 58 * i, 332, c["divider"]))
        p.append(txrow(346 + 58 * i, *row, c))
    p.append(btn(16, 612, 328, "Visszavonás", c, "line") + btn(16, 672, 328, "Kész", c, h=52) + END)
    return "".join(p)


ACCS = [("cash", CASH, "Készpénz", "84 300 Ft", "71 850 Ft", "−12 450 Ft"),
        ("bank", BANK, "Bankszámla", "612 480 Ft", "612 480 Ft", "ok"),
        ("cash", EUR, "Készpénz EUR", "240,00 €", "86,50 €", "−153,50 €"),
        ("cash", RSD, "Készpénz RSD", "18 000 din.", None, None),
        ("cash", USD, "Készpénz USD", "120,00 $", None, None)]


def s09(c):
    p = [op(c), bar("Számlák egyeztetése", c), t(16, 80, "Írd be, amelyiket megszámoltad. A többi kimarad.", 13, c["hint"])]
    y = 94
    for i, (icn, col, n, have, real, d) in enumerate(ACCS):
        h = 92 if d else 72
        p.append(r(16, y, 328, h, 12, c["card"]))
        p.append(badge(icn, 44, y + 36, col, c, 18) + t(72, y + 32, n, 14, c["text"], True) + t(72, y + 50, f"Eddig: {have}", 12, c["hint"]))
        foc = i == 2
        p.append(r(216, y + 14, 116, 42, 6, "none", c["primary"] if foc else c["outline"], 2 if foc else 1))
        p.append(t(322, y + 40, real or "összeg", 14, c["text"] if real else c["hint"], bool(real), "end"))
        if d == "ok":
            p.append(ic("check", 80, y + 74, c["income"], 16) + t(92, y + 79, "Egyezik", 13, c["income"], True))
        elif d:
            p.append(t(72, y + 79, "Eltérés", 13, c["expense"]) + t(322, y + 79, d, 14, c["expense"], True, "end"))
        y += h + 8
    p.append(t(180, 644, "3 számla kitöltve · 2 eltér", 13, c["hint"], a="middle") + btn(16, 660, 328, "Tovább", c, h=52) + END)
    return "".join(p)


def s10(c):
    p = [op(c), bar("Eltérések rendezése", c)]
    p.append(t(16, 84, "Mindet ugyanoda?", 14, c["text"], True))
    x = 16
    for l, w, on, icn, col in (("Nyaralás", 108, True, "beach", "#00ACC1"), ("Korrekció", 112, False, "balance", c["neutral"]), ("Más…", 72, False, None, None)):
        p.append(r(x, 96, w, 36, 18, c["ex_bg"] if on else "none", c["secondary"] if on else c["outline"], 1.5 if on else 1))
        if icn:
            p.append(ic(icn, x + 22, 114, col, 18))
        p.append(t(x + (36 if icn else w / 2), 119, l, 13.5, c["text"], on, "start" if icn else "middle"))
        x += w + 8
    y = 152
    for icn, col, n, sub, d in (("cash", CASH, "Készpénz", "84 300 → 71 850 Ft", "−12 450 Ft"), ("cash", EUR, "Készpénz EUR", "240,00 → 86,50 €", "−153,50 €")):
        p.append(r(16, y, 328, 124, 12, c["card"]) + badge(icn, 44, y + 34, col, c, 18))
        p.append(t(72, y + 30, n, 14, c["text"], True) + t(72, y + 48, sub, 12, c["hint"]) + t(332, y + 40, d, 16, c["expense"], True, "end"))
        p.append(ln(28, y + 68, 332, c["divider"]) + badge("beach", 44, y + 96, "#00ACC1", c, 14) + t(72, y + 101, "Nyaralás", 14, c["text"]))
        p.append(t(306, y + 101, "Módosítás", 13, c["secondary"], True, "end") + ic("right", 322, y + 96, c["secondary"], 18))
        y += 136
    p.append(r(16, y, 328, 60, 12, c["card"]) + badge("bank", 44, y + 30, BANK, c, 18) + t(72, y + 35, "Bankszámla", 14, c["text"], True))
    p.append(ic("check", 266, y + 30, c["income"], 16) + t(332, y + 35, "Egyezik", 13.5, c["income"], True, "end"))
    y += 84
    p.append(t(180, y, "2 kiadás kerül be a Nyaralás kategóriába,", 12.5, c["hint"], a="middle"))
    p.append(t(180, y + 18, "és beleszámít a havi kiadásba.", 12.5, c["hint"], a="middle"))
    p.append(btn(16, 672, 328, "Mind rögzítése", c, h=52) + END)
    return "".join(p)


def s08(c):
    """Szélső esetek: többlet + jövőbeli tétel + jóváhagyásra váró tétel."""
    p = head_amount(c, "618 000", icon="bank", col=BANK, name="Bankszámla")
    p.append(compare(216, c, "612 480 Ft", "618 000 Ft", "+5 520 Ft", "Ennyivel több van", c["income"], c["ok_bg"]))
    p.append(info(356, ["2 tétel jóváhagyásra vár ezen a számlán", "Netflix, Edzőterem · ez is lehet az oka"], c, action=True))
    p.append(r(16, 428, 328, 56, 12, c["card"]) + ic("cal", 38, 456, c["hint"], 18))
    p.append(t(58, 452, "1 jövőbeli tétel nem számít bele", 12.5, c["text"], True) + t(58, 470, "Lakbér · 2027.01.02. · −145 000 Ft", 12, c["hint"]))
    p.append(btn(16, 604, 328, "Megadom, honnan jött", c, "line", icon="split"))
    p.append(btn(16, 664, 328, "Rögzítés korrekcióként", c, h=52) + END)
    return "".join(p)


def s11(c):
    """Összegek elrejtése mód + mínuszos számla."""
    p = head_amount(c, "−38 200", icon="bank", col="#78909C", name="Hitelkártya", extra=("eyeoff",))
    p.append(compare(216, c, "*****", "−38 200 Ft", "*****", "Van eltérés", c["warn"], c["warn_bg"]))
    p.append(t(180, 366, "Az összegek el vannak rejtve. A szem ikonnal", 12.5, c["hint"], a="middle"))
    p.append(t(180, 384, "csak ezen a képernyőn jelennek meg.", 12.5, c["hint"], a="middle"))
    p.append(btn(16, 400, 328, "Megadom, mi volt", c, "line", icon="split", h=44))
    p.append(btn(16, 452, 328, "Rögzítés korrekcióként", c, h=48))
    p += [keyboard(c), END]
    return "".join(p)


def s12(c):
    p = [op(c), bar("Készpénz számolása", c), t(16, 80, "Írd be, melyikből hány darab van.", 13, c["hint"])]
    den = [("20 000", 2), ("10 000", 2), ("5 000", 1), ("2 000", 2), ("1 000", 2), ("500", 1), ("200", 1), ("100", 1), ("50", 1)]
    p.append(r(16, 94, 328, 54 * len(den), 12, c["card"]))
    for i, (d, n) in enumerate(den):
        y = 94 + 54 * i
        if i:
            p.append(ln(28, y, 332, c["divider"]))
        val = int(d.replace(" ", "")) * n
        p.append(t(108, y + 32, d + " Ft", 14, c["text"], True, "end"))
        p.append(f'<circle cx="150" cy="{y + 27}" r="15" fill="none" stroke="{c["outline"]}"/>' + ic("remove", 150, y + 27, c["text"], 16))
        p.append(t(184, y + 32, str(n), 15, c["text"], True, "middle"))
        p.append(f'<circle cx="218" cy="{y + 27}" r="15" fill="none" stroke="{c["outline"]}"/>' + ic("add", 218, y + 27, c["text"], 16))
        p.append(t(332, y + 32, f"{val:,}".replace(",", " ") + " Ft", 14, c["hint"], a="end"))
    total = sum(int(d.replace(" ", "")) * n for d, n in den)
    p.append(t(16, 624, "Összesen", 15, c["text"], True) + t(344, 626, f"{total:,}".replace(",", " ") + " Ft", 22, c["text"], True, "end"))
    p.append(btn(16, 664, 328, "Ezt írom be", c, h=52) + END)
    return "".join(p)


def s03b(c):
    base = account_page(c, "84 300 Ft", "Utoljára egyeztetve: nov. 30.", base_rows(c)).replace(END, "")
    p = [base, scrim(c), f'<path d="M0 252 A28 28 0 0 1 28 224 H332 A28 28 0 0 1 360 252 V508 H0 Z" fill="{c["sheet"]}"/>', r(164, 236, 32, 4, 2, c["outline"])]
    p.append(t(180, 270, "Mennyi van rajta valójában?", 13.5, c["hint"], a="middle"))
    p.append(t(180, 314, "71 850 Ft", 32, c["text"], True, "middle") + r(80, 328, 200, 2, 1, c["primary"]))
    p.append(t(24, 362, "Eddig: 84 300 Ft", 13, c["hint"]) + t(336, 362, "Eltérés: −12 450 Ft", 14.5, c["expense"], True, "end"))
    p.append(btn(16, 380, 328, "Megadom, mire ment el", c, "line", icon="split") + btn(16, 440, 328, "Rögzítés korrekcióként", c))
    p += [keyboard(c), END]
    return "".join(p)


def s06b(c):
    p = [op(c), bar("Mi volt ez?", c), t(56, 64, "Készpénz · 2026.12.26.", 12, c["hint"])]
    p.append(r(16, 84, 328, 72, 14, c["card"]) + t(32, 126, "Eltérés", 14, c["hint"]) + t(328, 128, "−12 450 Ft", 22, c["expense"], True, "end"))
    opts = [("cart", "#EF5350", "Egy kiadás volt", "Kategóriát választasz, és kész", True), ("split", c["secondary"], "Több kiadás volt", "Felosztod több tételre", False),
            ("balance", c["neutral"], "Nem tudom", "Korrekció, kategória nélküli kiadás", False)]
    y = 176
    for icn, col, a, b, on in opts:
        p.append(r(16, y, 328, 84, 14, c["card"], c["secondary"] if on else c["divider"], 2 if on else 1) + badge(icn, 52, y + 42, col, c, 20))
        p.append(t(88, y + 38, a, 15, c["text"], True) + t(88, y + 58, b, 12.5, c["hint"]))
        p.append(f'<circle cx="320" cy="{y + 42}" r="9" fill="none" stroke="{c["secondary"] if on else c["outline"]}" stroke-width="2"/>')
        if on:
            p.append(f'<circle cx="320" cy="{y + 42}" r="4.5" fill="{c["secondary"]}"/>')
        y += 96
    p.append(btn(16, 672, 328, "Tovább", c, h=52) + END)
    return "".join(p)


FLOW = [
    ("01-belepes-szamla", s01, "1. Belépés a számlánál"),
    ("02-tenyleges-osszeg", s03, "2. Beírod, mennyi van"),
    ("03-tetel-hozzaadasa", s05, "3. Megadod, mi volt"),
    ("04-felosztas", s06, "4. Látszik, mennyi maradt"),
    ("05-kesz", s07, "5. Kész, visszavonható"),
    ("06-nincs-elteres", s04, "Nincs eltérés"),
    ("07-tobblet-es-jelzesek", s08, "Több van, és jelzések"),
    ("08-rejtett-es-minusz", s11, "Rejtett összegek, mínusz"),
    ("09-tobb-szamla", s09, "Több számla: beírás"),
    ("10-tobb-szamla-rendezes", s10, "Több számla: rendezés"),
]
ALT = [
    [("v1a-gomb", s01, "A) Gomb a számlánál · ajánlott"), ("v1b-fooldal", s02, "B) Főoldali gomb · ajánlott, a listához"), ("v1c-ikon", s01c, "C) Csak ikon a fejlécben")],
    [("v2a-kepernyo", s03, "A) Teljes képernyő · ajánlott"), ("v2b-lap", s03b, "B) Felugró lap")],
    [("v3a-maradek", s06, "A) Tételek és maradék · ajánlott"), ("v3b-harom-ut", s06b, "B) Előbb választás")],
    [("v4a-uzenet", s07, "A) Rövid üzenet · ajánlott"), ("v4b-kepernyo", s07b, "B) Külön záró képernyő")],
    [("v5-cimletszamlalo", s12, "Későbbre: címletszámláló")],
]
ALT_NAMES = ["belepes", "beiras", "rendezes", "befejezes", "kesobbi-cimletek"]


def inner(svg):
    return svg[svg.index(">", svg.index("<svg")) + 1:svg.rindex("</svg>")]


def sheet(path, screens, c, cols):
    rows = -(-len(screens) // cols)
    ch, sw = H + 44, cols * W
    cells = []
    for i, (_, fn, label) in enumerate(screens):
        x, y = (i % cols) * W, (i // cols) * ch
        cells.append(t(x + W / 2, y + 40, label, 17, c["text"], True, "middle") + f'<g transform="translate({x},{y + 40})">{inner(fn(c))}</g>'
                     .replace(f'<rect width="{W}" height="{H}" fill="{c["outer"]}"/>', ""))
    path.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" width="{sw}" height="{rows * ch}" viewBox="0 0 {sw} {rows * ch}" '
                    f'font-family="Arial, sans-serif"><rect width="{sw}" height="{rows * ch}" fill="{c["outer"]}"/>{"".join(cells)}</svg>', encoding="utf-8")


def main():
    for theme, c in THEMES.items():
        d = OUT / theme
        d.mkdir(exist_ok=True)
        for name, fn, _ in FLOW + [("11-fooldali-belepes", s02, ""), ("12-kesobb-cimletszamlalo", s12, "")]:
            (d / f"{name}.svg").write_text(fn(c), encoding="utf-8")
        sheet(OUT / f"osszes-{theme}.svg", FLOW, c, 5)
        for n, group in zip(ALT_NAMES[:4], ALT):
            sheet(OUT / f"valtozat-{n}-{theme}.svg", group, c, len(group))


if __name__ == "__main__":
    main()
