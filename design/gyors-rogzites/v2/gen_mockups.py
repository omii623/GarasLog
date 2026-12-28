"""Gyors rögzítés, 2. változat: egy ablak minden esetre, alkategória mentés után, PIN-kérdés.

A közös elemek az első változatból (../gen_mockups.py) jönnek. Az adatok kitaláltak. Futtatás: bash render.sh
"""

import importlib.util
from pathlib import Path

OUT = Path(__file__).parent
_spec = importlib.util.spec_from_file_location("elso", OUT.parent / "gen_mockups.py")
q = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(q)
g, t, ic, r, ln, badge, op, bar, END, THEMES, CATS = q.g, q.t, q.ic, q.r, q.ln, q.badge, q.op, q.bar, q.END, q.THEMES, q.CATS
launcher, switch, lines, section, app_icon, dark = q.launcher, q.switch, q.lines, q.section, q.app_icon, q.dark
WHITE = "#FFFFFF"
SCRIM = '<rect width="360" height="740" rx="24" fill="#000000" fill-opacity="0.5"/>'


KINDS = (("Kiadás", "remove", "expense"), ("Bevétel", "add", "income"), ("Váltás", "swap", "exchange"))


def widget(x, y, w, n, c, h=64):
    """Egysoros widget az első n gombbal (Kiadás / + Bevétel / + Váltás)."""
    gap, p = 8, ""
    bw = (w - gap * (n - 1)) / n
    for i, (l, icn, col) in enumerate(KINDS[:n]):
        bx = x + i * (bw + gap)
        size = 17 if n < 3 else 14
        half = (24 + len(l) * size * 0.56) / 2
        cx = bx + bw / 2
        p += r(bx, y, round(bw, 1), h, 22, c[col]) + ic(icn, cx - half + 9, y + h / 2, c["on_accent"], 22 if n < 3 else 19)
        p += t(cx - half + 24, y + h / 2 + 6, l, size, c["on_accent"], True)
    return p


def s_row(c, n):
    base = launcher(c, "egysoros")
    one = q.expense_widget(16, 328, c)
    assert one in base
    return base.replace(one, widget(16, 172, 328, n, c)) + END


def type_switch(c, sel):
    p = r(16, 102, 282, 36, 18, "none", c["outline"]) + r(16 + sel * 94, 102, 94, 36, 18, c[KINDS[sel][2]])
    for i, (l, _, _) in enumerate(KINDS):
        p += t(63 + i * 94, 125, l, 14, c["on_accent"] if i == sel else c["text"], i == sel, "middle")
    return p + ic("close", 332, 120, c["hint"])


def sheet_bg(c):
    return (SCRIM + f'<path d="M0 116 A28 28 0 0 1 28 88 H332 A28 28 0 0 1 360 116 V716 A24 24 0 0 1 336 740 H24 A24 24 0 0 1 0 716 Z" fill="{c["sheet"]}"/>')


def s_exchange(c):
    p = [launcher(c, "egysoros"), sheet_bg(c), type_switch(c, 2)]
    for y, l, icn, acc, v, on in ((154, "Ebből adok", "cash", "Készpénz EUR", "100,00 €", True), (268, "Ebbe kapok", "cash", "Készpénz", "39 900 Ft", False)):
        p.append(r(16, y, 328, 100, 16, c["tint_sel"] if on else c["tile"], c["secondary"] if on else c["divider"], 2 if on else 1))
        p.append(t(32, y + 26, l, 12.5, c["hint"]) + ic(icn, 42, y + 62, c["primary"], 20) + t(60, y + 67, acc, 14, c["text"]) + ic("down", 60 + len(acc) * 7.6 + 12, y + 63, c["hint"], 18))
        p.append(t(328, y + 69, v, 23, c["exchange"] if on else c["text"], True, "end"))
    p.append(r(16, 382, 328, 48, 14, "none", c["outline"]) + t(32, 411, "Árfolyam", 13, c["hint"]) + t(300, 411, "1 € = 399 Ft", 15, c["text"], True, "end") + ic("edit", 322, 406, c["hint"], 18))
    p.append(t(180, 456, "A tárolt árfolyam. Írd át, ha mást kaptál.", 12.5, c["hint"], a="middle"))
    pad = keypad(c, True, True).replace(f'fill="{c["expense"]}"', f'fill="{c["exchange"]}"')
    return "".join(p + [pad, END])


def s_picker(c):
    p = [op(c), bar("Widget választása", c), lines(16, 80, ["Mindegyik egysoros, a szélessége állítható."], c)]
    for y, n, a, b in ((100, 1, "Csak kiadás", "Fél szélesen is kitehető"), (240, 2, "Kiadás és bevétel", "Fél szélesen csak ikonokkal"), (380, 3, "Kiadás, bevétel, váltás", "Ha gyakran váltasz pénzt")):
        p.append(r(16, y, 328, 128, 16, c["card"]) + widget(28, y + 12, 304, n, c, 52))
        p.append(t(32, y + 90, a, 14.5, c["text"], True) + t(32, y + 110, b, 12.5, c["hint"]) + t(328, y + 100, "Hozzáadás", 13.5, c["secondary"], True, "end"))
    p.append(lines(20, 538, ["Több widgetet is kitehetsz egyszerre.", "Egyiken sem látszik egyenleg."], c, 12.5))
    return "".join(p + [END])


def pill(x, y, w, label, c, on=False, h=36):
    return (r(x, y, w, h, h / 2, c["tint_exp"] if on else "none", c["expense"] if on else c["outline"], 1.5 if on else 1)
            + t(x + w / 2, y + h / 2 + 5, label, 13, c["expense"] if on else c["text"], on, "middle"))


def keypad(c, ready=False, comma=False, top=490):
    p = ""
    rows = ("123", "456", "789")
    keys = [(k, j, i) for i, row in enumerate(rows) for j, k in enumerate(row)]
    keys += [("," if comma else "00", 0, 3), ("0", 1, 3), ("00" if comma else "000", 2, 3), ("<", 3, 0), ("+", 3, 1)]
    face = c["key"] if dark(c) else c["screen"]
    for k, col, row in keys:
        x, y = 12 + col * 85, top + row * 58
        p += r(x, y, 81, 52, 14, c["divider"] if col == 3 else face)
        if k in "<+":
            p += ic("bksp" if k == "<" else "add", x + 40.5, y + 26, c["text"], 24)
        else:
            p += t(x + 40.5, y + 34, k, 22, c["text"], a="middle")
    y = top + 116
    fg = c["on_accent"] if ready else c["hint"]
    p += r(267, y, 81, 110, 14, c["expense"] if ready else "none", None if ready else c["divider"], 2)
    return p + ic("check", 307.5, y + 44, fg, 28) + t(307.5, y + 78, "Mentés", 13, fg, True, "middle")


def window(c, amount, sym="Ft", acc=("cash", "Készpénz"), sum_line=None, sel=None, hint="", frequent=(("Kávé", "890 Ft"), ("Ebéd", "2 400 Ft"), ("Parkolás", "600 Ft")),
           ready=False, comma=False, tap=None):
    p = [launcher(c, "egysoros"), sheet_bg(c), type_switch(c, 0)]
    has = amount != "0"
    if sum_line:
        p.append(t(180, 160, sum_line, 14, c["hint"], a="middle"))
    p.append(t(180, 198, ("−" if has else "") + f"{amount} {sym}", 36, c["expense"] if has else c["hint"], True, "middle"))
    w = 64 + len(acc[1]) * 8.2
    x = (360 - w - 8 - 92) / 2
    p.append(q.chip(x, 212, w, *acc, c) + q.chip(x + w + 8, 212, 92, "cal", "Ma", c))
    for i, (a, b) in enumerate(frequent):
        x = 16 + i * 111.5
        p.append(r(x, 258, 105, 34, 17, c["tint_sel"]) + t(x + 52.5, 280, f"{a} {b}", 12.5 if len(a + b) < 13 else 11.2, c["text"], a="middle"))
    p.append(t(180, 312, hint, 12.5, c["hint"], a="middle"))
    for i, (n, icn, col) in enumerate(CATS):
        x, y = 16 + (i % 3) * 112, 322 + (i // 3) * 68
        on = n == sel
        p.append(r(x, y, 104, 60, 12, c["expense"] if on else c["tile"], None if on else col))
        p.append(ic(icn, x + 52, y + 22, c["on_accent"], 24) if on else badge(icn, x + 52, y + 22, col, c, 14))
        p.append(t(x + 52, y + 51, n, 12, c["on_accent"] if on else c["text"], on, "middle"))
        if n == tap:
            p.append(f'<circle cx="{x + 78}" cy="{y + 40}" r="19" fill="{c["secondary"]}" fill-opacity="0.3" stroke="{c["secondary"]}" stroke-width="2"/>')
    p.append(t(174, 474, "Összes kategória", 13, c["secondary"], True, "middle") + ic("down", 236, 469, c["secondary"], 18))
    p.append(keypad(c, ready, comma))
    return "".join(p + [END])


def s_long(c):
    p = [launcher(c, "egysoros"), r(36, 552, 328 - 40, 84, 0, "#1B2A33" if dark(c) else "#4F7480")]
    p.append(app_icon(60, 560, "cash", c["hero"], "GarasLog"))
    for i, (n, col, l) in enumerate((("chat", "#3E7CB1", "Üzenetek"), ("cal", "#B5653A", "Naptár"))):
        p.append(app_icon(140 + i * 80, 560, n, col, l))
    p.append(r(24, 358, 216, 186, 22, c["card"]))
    for y, n, l, col in ((358, "remove", "Új kiadás", c["expense"]), (420, "add", "Új bevétel", c["income"]), (482, "swap", "Új váltás", c["exchange"])):
        p.append(f'<circle cx="56" cy="{y + 31}" r="17" fill="{col}"/>' + ic(n, 56, y + 31, c["on_accent"], 20) + t(86, y + 36, l, 15, c["text"], True))
    return "".join(p + [ln(40, 420, 224, c["divider"]), ln(40, 482, 224, c["divider"]), END])


def s_saved(c):
    p = [launcher(c, "egysoros"), r(12, 552, 336, 172, 22, c["sheet"], c["divider"])]
    p.append(f'<circle cx="44" cy="596" r="18" fill="{c["ok_bg"]}"/>' + ic("check", 44, 596, c["income"], 22))
    p.append(t(74, 592, "Mentve: −2 490 Ft", 15.5, c["text"], True) + t(74, 611, "Élelmiszer · Készpénz · ma", 12.5, c["hint"]))
    x = 24
    for l, w in (("Bevásárlás", 88), ("Étterem", 72), ("Rendelés", 76), ("Reggeli", 66)):
        p.append(pill(x, 630, w, l, c))
        x += w + 4
    p.append(t(28, 703, "Visszavonás", 14, c["secondary"], True) + t(332, 703, "Részletek", 14, c["secondary"], True, "end"))
    return "".join(p + [END])


def s_pin(c):
    p = [launcher(c, "egysoros"), SCRIM]
    p.append(f'<path d="M0 296 A28 28 0 0 1 28 268 H332 A28 28 0 0 1 360 296 V716 A24 24 0 0 1 336 740 H24 A24 24 0 0 1 0 716 Z" fill="{c["sheet"]}"/>')
    p.append(f'<circle cx="180" cy="312" r="26" fill="{c["tint_sel"]}"/>' + ic("lock", 180, 312, c["secondary"], 28))
    p.append(t(180, 366, "Kérjen PIN-t a gyors rögzítés?", 18, c["text"], True, "middle"))
    for y, on, a, rows in ((386, False, "Nem, legyen gyors", ["Csak új tételt lehet felvenni és visszavonni.", "Egyenleg és korábbi tétel nem látszik."]),
                           (490, True, "Igen, mindig kérje", ["Ugyanúgy zárol, mint az app többi része.", "Ujjlenyomattal is feloldható."])):
        p.append(r(16, y, 328, 94, 16, c["tint_sel"] if on else "none", c["secondary"] if on else c["outline"], 2 if on else 1))
        p.append(f'<circle cx="42" cy="{y + 30}" r="10" fill="none" stroke="{c["secondary"] if on else c["outline"]}" stroke-width="2"/>')
        if on:
            p.append(f'<circle cx="42" cy="{y + 30}" r="5" fill="{c["secondary"]}"/>')
        p.append(t(64, y + 35, a, 15, c["text"], True) + lines(64, y + 58, rows, c, 12.5))
    p.append(q.btn(16, 606, 328, "Tovább", c, h=52) + t(180, 690, "Később a beállításokban módosítható.", 12.5, c["hint"], a="middle"))
    return "".join(p + [END])


def s_settings(c):
    p = [op(c), bar("Gyors rögzítés", c), section(82, "MEGNYITÁS", c) + r(16, 94, 328, 104, 14, c["card"]) + ln(32, 146, 328, c["divider"])]
    p.append(t(32, 125, "Widget a kezdőképernyőre", 14, c["text"]) + t(328, 125, "Hozzáadás", 13.5, c["secondary"], True, "end"))
    p.append(t(32, 177, "Gomb a gyorsbeállításokba", 14, c["text"]) + t(328, 177, "Hozzáadás", 13.5, c["secondary"], True, "end"))
    p.append(section(226, "ALAPÉRTÉKEK", c) + r(16, 238, 328, 156, 14, c["card"]))
    for i, (a, b) in enumerate((("Számla", "Készpénz"), ("Kategóriák és sorrendjük", "6 kiválasztva"), ("Gyakori tételek", "3 tétel"))):
        y = 238 + i * 52
        if i:
            p.append(ln(32, y, 328, c["divider"]))
        p.append(t(32, y + 31, a, 14, c["text"]) + t(306, y + 31, b, 12.5, c["hint"], a="end") + ic("right", 320, y + 26, c["hint"], 20))
    p.append(section(422, "BIZTONSÁG", c) + r(16, 434, 328, 78, 14, c["card"]) + t(32, 465, "PIN kérése", 14.5, c["text"], True) + switch(306, 473, True, c))
    p.append(t(32, 488, "Gyors rögzítés előtt is", 12.5, c["hint"]))
    p.append(section(540, "EMLÉKEZTETŐ", c) + r(16, 552, 328, 78, 14, c["card"]) + t(32, 583, "Esti emlékeztető", 14.5, c["text"], True) + switch(306, 591, False, c))
    p.append(t(32, 606, "„Volt ma készpénzes költésed?”", 12.5, c["hint"]))
    return "".join(p + [END])


FLOW = [
    ("01-widget-kiadas", lambda c: s_row(c, 1), "1. Widget: csak kiadás"),
    ("01b-widget-kiadas-bevetel", lambda c: s_row(c, 2), "1. Widget: kiadás, bevétel"),
    ("01c-widget-kiadas-bevetel-valtas", lambda c: s_row(c, 3), "1. Widget: kiadás, bevétel, váltás"),
    ("02-hosszu-nyomas", s_long, "1. Vagy hosszú nyomás az ikonon"),
    ("03-kis-ablak", lambda c: window(c, "0", hint="Összeg és kategória, bármilyen sorrendben"), "2. A kis ablak"),
    ("04-osszeg-elobb", lambda c: window(c, "2 490", hint="Koppints a kategóriára, és mentve", tap="Élelmiszer"), "3. Összeg, majd kategória = mentés"),
    ("05-mentve-alkategoria", s_saved, "4. Mentve, alkategória ráér"),
    ("06-kategoria-elobb", lambda c: window(c, "890", sel="Élelmiszer", ready=True, hint="Gyakori tétel vagy kategória kitöltve"), "Kategória vagy gyakori tétel előbb"),
    ("07-osszeadas", lambda c: window(c, "2 140", sum_line="890 + 1 250", hint="Koppints a kategóriára, és mentve"), "Több dolog összeadása"),
    ("08-euro", lambda c: window(c, "12,50", "€", ("cash", "Készpénz EUR"), comma=True, hint="Koppints a kategóriára, és mentve",
                                 frequent=(("Kávé", "2,50 €"), ("Ebéd", "9,00 €"))), "Euró: tizedesvesszővel"),
    ("08b-valtas", s_exchange, "Gyors váltás"),
    ("08c-widget-valasztas", s_picker, "Widget választása"),
    ("09-pin-kerdes", s_pin, "Első használat, ha van PIN"),
    ("10-beallitasok", s_settings, "Beállítások"),
]


def main():
    for theme, c in THEMES.items():
        d = OUT / theme
        d.mkdir(exist_ok=True)
        for name, fn, _ in FLOW:
            (d / f"{name}.svg").write_text(fn(c), encoding="utf-8")
        g.sheet(OUT / f"osszes-{theme}.svg", FLOW, c, 7)


if __name__ == "__main__":
    main()
