"""További widgetek: látványtervek SVG-ben (keretek, kedvencek, árfolyam, esedékes tételek, egyenleg, beállítás, különleges állapotok).

A közös elemek a gyors rögzítés tervéből (../gyors-rogzites/gen_mockups.py) jönnek. Minden adat kitalált.
Futtatás: bash render.sh  →  light/, dark/, osszes-*.png
"""

import importlib.util
from pathlib import Path

OUT = Path(__file__).parent
_spec = importlib.util.spec_from_file_location("elso", OUT.parent / "gyors-rogzites" / "gen_mockups.py")
q = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(q)
g, t, ic, r, ln, badge, END, THEMES, CATS = q.g, q.t, q.ic, q.r, q.ln, q.badge, q.END, q.THEMES, q.CATS
switch, app_icon, dark, op, wallpaper = q.switch, q.app_icon, q.dark, q.op, q.wallpaper
g.IC["warn"] = "M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z"
WHITE = "#FFFFFF"
SCRIM = '<rect width="360" height="740" rx="24" fill="#000000" fill-opacity="0.5"/>'
COL = {n: (icn, col) for n, icn, col in CATS}
# név, elköltött százalék, összeges szöveg, állapot
BUDGETS = (("Élelmiszer", 85, "18 400 Ft maradt", "warn"), ("Közlekedés", 55, "18 000 Ft maradt", "ok"), ("Szórakozás", 111, "3 200 Ft túllépés", "over"))


def home(c, clock=True):
    p = op(c) + wallpaper(c) + t(22, 26, "17:42", 13, WHITE, True)
    if clock:
        p += t(180, 104, "17:42", 52, WHITE, a="middle") + t(180, 130, "december 28., hétfő", 14, WHITE, a="middle")
    apps = (("chat", "#3E7CB1", "Üzenetek"), ("cal", "#B5653A", "Naptár"), ("bag", "#7A5C99", "Bolt"), ("beach", "#3B8F6B", "Időjárás"))
    return p + "".join(app_icon(60 + i * 80, 610, n, col, l) for i, (n, col, l) in enumerate(apps))


def note(c, *rows, y=500):
    """Magyarázó sáv a kezdőképernyő alján (nem a widget része)."""
    h = 22 + 19 * len(rows)
    return (f'<rect x="16" y="{y}" width="328" height="{h}" rx="14" fill="#000000" fill-opacity="0.35"/>'
            + "".join(t(180, y + 25 + i * 19, s, 13, WHITE, a="middle") for i, s in enumerate(rows)))


def tap(c, x, y):
    return f'<circle cx="{x}" cy="{y}" r="19" fill="{c["secondary"]}" fill-opacity="0.3" stroke="{c["secondary"]}" stroke-width="2"/>'


def level(c, state):
    return {"ok": c["income"], "warn": c["warn"], "over": c["expense"]}[state]


def meter(x, y, w, pct, state, c, h=8):
    return r(x, y, w, h, h / 2, c["divider"]) + r(x, y, round(w * min(pct, 100) / 100, 1), h, h / 2, level(c, state))


def head(x, y, w, title, right, c):
    return t(x + 16, y + 28, title, 14, c["text"], True) + t(x + w - 16, y + 28, right, 12.5, c["hint"], a="end")


def budget_row(x, y, w, b, c, hidden):
    n, pct, amount, st = b
    icn, col = COL[n]
    val = f"{pct}%" if hidden else amount
    p = badge(icn, x + 34, y + 22, col, c, 18) + t(x + 62, y + 18, n, 14, c["text"])
    p += t(x + w - 16, y + 18, val, 14, level(c, st) if st != "ok" else c["text"], True, "end")
    if st == "over":
        p += ic("warn", x + w - (28 if hidden else 30) - len(val) * (7.7 if hidden else 7), y + 13, level(c, st), 16)
    return p + meter(x + 62, y + 28, w - 78, pct, st, c)


def budgets(x, y, w, c, hidden=False):
    p = r(x, y, w, 204, 24, c["card"]) + head(x, y, w, "Keretek", "december", c)
    return p + "".join(budget_row(x, y + 44 + i * 52, w, b, c, hidden) for i, b in enumerate(BUDGETS))


def budget_small(x, y, w, c, hidden=False):
    n, pct, _, st = BUDGETS[0]
    icn, col = COL[n]
    p = r(x, y, w, 158, 24, c["card"]) + badge(icn, x + 32, y + 32, col, c, 17) + t(x + 56, y + 37, n, 14, c["text"], True)
    p += t(x + 16, y + 82, f"{pct}%" if hidden else "18 400 Ft", 24, level(c, st), True)
    p += t(x + 16, y + 102, "elköltve" if hidden else "maradt", 12.5, c["hint"]) + meter(x + 16, y + 114, w - 32, pct, st, c)
    return p + t(x + 16, y + 142, "még 4 nap" if hidden else "4 napra, napi 4 600 Ft", 11.5, c["hint"])


def s_budgets(c):
    return home(c) + budgets(16, 172, 328, c) + note(c, "Sorra koppintva: új kiadás ebben a kategóriában.", "Fejlécre koppintva: Kategóriák oldal.", y=400) + END


def s_budgets_hidden(c):
    return home(c) + budgets(16, 172, 328, c, True) + note(c, "Alapból így kerül ki: arány igen, összeg nem.", "Összeget csak akkor mutat, ha bekapcsolod.", y=400) + END


def s_budget_small(c):
    p = home(c) + budget_small(16, 172, 158, c) + app_icon(220, 180, "car", "#4B7F52", "Térkép") + app_icon(300, 180, "fun", "#A34A5E", "Filmek")
    return p + budget_small(186, 346, 158, c, True) + app_icon(60, 360, "work", "#5A6B8C", "Munka") + app_icon(140, 360, "bills", "#8C6B3F", "Jegyzet") + note(c, "Fent összeggel, lent összeg nélkül", y=530) + END


def keypad(c, ready):
    fg = c["on_accent"] if ready else c["hint"]
    face, p = c["key"] if dark(c) else c["screen"], ""
    keys = [(k, j, i) for i, row in enumerate(("123", "456", "789")) for j, k in enumerate(row)]
    keys += [("00", 0, 3), ("0", 1, 3), ("000", 2, 3), ("<", 3, 0), (",", 3, 1)]
    for k, col, row in keys:
        x, y = 12 + col * 85, 494 + row * 58
        p += r(x, y, 81, 52, 14, c["divider"] if k == "<" else face)
        p += ic("bksp", x + 40.5, y + 26, c["text"]) if k == "<" else t(x + 40.5, y + 34, k, 22, c["text"], a="middle")
    return p + r(267, 610, 81, 110, 14, c["expense"] if ready else "none", None if ready else c["divider"], 2) + ic("check", 307.5, 654, fg, 28) + t(307.5, 688, "Mentés", 13, fg, True, "middle")


def window(c, back, amount, subs, sel=None, press=False):
    """A mostani gyors rögzítés ablaka, előre kitöltve."""
    p = back.removesuffix(END) + SCRIM
    p += f'<path d="M0 220 A28 28 0 0 1 28 192 H332 A28 28 0 0 1 360 220 V716 A24 24 0 0 1 336 740 H24 A24 24 0 0 1 0 716 Z" fill="{c["sheet"]}"/>'
    p += t(16, 232, "Új kiadás", 15, c["expense"], True) + ic("close", 332, 226, c["text"])
    has = amount != "0"
    p += t(180, 280, ("−" if has else "") + f"{amount} Ft", 34, c["expense"] if has else c["hint"], True, "middle")
    for x, w, icn, l in ((82, 114, "cash", "Készpénz"), (204, 74, "cal", "Ma")):
        p += r(x, 298, w, 32, 9, "none", c["outline"]) + ic(icn, x + 18, 314, c["primary"], 20) + t(x + 34, 319, l, 13.5, c["text"])
    p += r(16, 344, 104, 138, 12, c["expense"]) + ic("cart", 68, 402, c["on_accent"], 26) + t(68, 434, "Élelmiszer", 13.5, c["on_accent"], True, "middle") + ic("close", 106, 358, c["on_accent"], 14)
    for i, s in enumerate(subs):
        x, y, on = 128 + (i % 2) * 112, 344 + (i // 2) * 73, s == sel
        p += r(x, y, 104, 65, 12, c["tint_exp"] if on else c["tile"], c["expense"] if on else c["outline"]) + t(x + 52, y + 37, s, 13.5, c["expense"] if on else c["text"], a="middle")
    return p + keypad(c, has) + (tap(c, 330, 630) if press else "") + END


SUBS = ("Bevásárlás", "Rendelés", "Étterem", "Kávézó")


def s_budget_tap(c):
    return window(c, s_budgets(c), "0", SUBS)


FAVS = (("Kávé", "890 Ft", "cup", "#EF5350"), ("Ebéd", "2 400 Ft", "cart", "#EF5350"), ("Parkolás", "600 Ft", "car", "#26A69A"), ("Vásárlás", None, "bag", "#FF7043"))


def favourites(x, y, w, c, hidden=False, items=FAVS):
    gap = 8
    bw = (w - gap * (len(items) - 1)) / len(items)
    p = ""
    for i, (n, a, icn, col) in enumerate(items):
        bx = x + i * (bw + gap)
        cx, plain = bx + bw / 2, hidden or a is None
        p += r(round(bx, 1), y, round(bw, 1), 84, 20, c["card"]) + badge(icn, cx, y + (30 if plain else 24), col, c, 16)
        p += t(cx, y + (68 if plain else 57), n, 12.5, c["text"], True, "middle")
        p += "" if plain else t(cx, y + 73, a, 11.5, c["hint"], a="middle")
    return p


def s_favs(c, press=True):
    p = home(c) + favourites(16, 172, 328, c)
    p += note(c, "Te választod ki, mi legyen rajta.", "Összeg nélkül csak a kategóriát tölti ki.", y=276)
    p += t(180, 372, "Fél szélesen, összegek nélkül:", 13, WHITE, a="middle") + favourites(100, 386, 160, c, True, FAVS[:2])
    return p + (tap(c, 78, 180) if press else "") + END


def s_favs_tap(c):
    return window(c, s_favs(c, False), "890", SUBS, "Kávézó", True)


def due_row(x, y, w, icn, col, name, when, amount, c, late=False):
    p = badge(icn, x + 34, y + 20, col, c, 17) + t(x + 62, y + 17, name, 14, c["text"], True)
    return p + t(x + 62, y + 34, when, 12.5, c["warn"] if late else c["hint"], late) + (t(x + w - 16, y + 25, amount, 13.5, c["text"], True, "end") if amount else "")


def due(x, y, w, c, hidden=True):
    p = r(x, y, w, 214, 24, c["card"]) + t(x + 16, y + 29, "Esedékes", 14, c["text"], True)
    p += r(x + w - 174, y + 11, 160, 28, 14, c["warn_bg"]) + t(x + w - 94, y + 30, "2 vár jóváhagyásra", 12.5, c["warn"], True, "middle")
    rows = (("bills", "#FFA726", "Villanyszámla", "tegnap lejárt", "−14 200 Ft", True), ("home", "#5C6BC0", "Lakbér", "ma", "−165 000 Ft", True), ("work", "#66BB6A", "Fizetés", "január 5., 8 nap múlva", "+412 000 Ft", False))
    return p + "".join(due_row(x, y + 50 + i * 53, w, a, b, n, wh, None if hidden else am, c, late) for i, (a, b, n, wh, am, late) in enumerate(rows))


def s_due(c):
    return home(c) + due(16, 172, 328, c) + note(c, "Koppintva: Ismétlődő tételek oldal.", "Könyvelni csak ott, jóváhagyással lehet.", y=410) + END


def balance(x, y, w, c, hidden, name="Készpénz", icn="cash"):
    p = r(x, y, w, 78, 24, c["card"]) + badge(icn, x + 38, y + 39, "#2E7D32" if not dark(c) else "#66BB6A", c, 20)
    return p + t(x + 70, y + 31, name, 13, c["hint"]) + t(x + 70, y + 58, "••••••" if hidden else "42 350 Ft", 22, c["text"], True) + ic("eyeoff" if hidden else "right", x + w - 28, y + 40, c["hint"], 22)


def s_balance(c):
    p = home(c) + balance(16, 172, 328, c, True) + t(180, 276, "Alapból takarva", 13, WHITE, a="middle")
    p += balance(16, 306, 328, c, False) + t(180, 410, "Csak ha külön bekapcsolod", 13, WHITE, a="middle")
    return p + note(c, "Koppintva: a számla oldala.", "Bekapcsolt zárnál előbb PIN kell.", y=440) + END


RATES = (("€", "Euró", "1 € = 399,00 Ft", "#29B6F6"), ("$", "Amerikai dollár", "1 $ = 367,10 Ft", "#66BB6A"), ("din", "Szerb dinár", "1 din. = 3,41 Ft", "#AB47BC"))


def coin(cx, cy, sym, col, c, rad=17):
    """Pénznem jele körben, a kategóriajelvények mintájára."""
    return (f'<circle cx="{cx}" cy="{cy}" r="{rad}" fill="{col}" fill-opacity="{c["badge_op"]}"/>'
            + t(cx, cy + (5 if len(sym) > 1 else 6), sym, 12 if len(sym) > 1 else 17, c["text"], True, "middle"))


def rates(x, y, w, c, when, stale=False, n=3):
    p = r(x, y, w, 54 + n * 44, 24, c["card"]) + t(x + 16, y + 28, "Árfolyam", 14, c["text"], True)
    p += t(x + w - 16, y + 28, when, 12.5, c["warn"] if stale else c["hint"], stale, "end")
    for i, (sym, name, val, col) in enumerate(RATES[:n]):
        ry = y + 44 + i * 44
        p += coin(x + 34, ry + 20, sym, col, c) + t(x + 62, ry + 25, name, 14, c["text"]) + t(x + w - 16, ry + 25, val, 14.5, c["text"], True, "end")
    return p


def rate_small(x, y, w, c):
    sym, _, _, col = RATES[0]
    return (r(x, y, w, 78, 24, c["card"]) + coin(x + 32, y + 39, sym, col, c) + t(x + 58, y + 37, "399,00 Ft", 17, c["text"], True)
            + t(x + 58, y + 56, "ma, 8:12", 12, c["hint"]))


def s_rates(c):
    p = home(c) + rates(16, 160, 328, c, "ma, 8:12") + rate_small(16, 362, 158, c)
    p += app_icon(220, 366, "car", "#4B7F52", "Térkép") + app_icon(300, 366, "fun", "#A34A5E", "Filmek")
    return p + note(c, "Koppintva: Pénznemek oldal, átváltóval.", "Nem személyes adat, ezért nincs mit elrejteni.", y=500) + END


def s_rates_old(c):
    p = home(c) + t(180, 170, "Napok óta nem volt internet", 13, WHITE, True, "middle") + rates(16, 182, 328, c, "3 napos, dec. 25.", True, 2)
    p += t(180, 356, "Még soha nem sikerült letölteni", 13, WHITE, True, "middle") + r(16, 368, 328, 84, 24, c["card"])
    p += t(180, 404, "Még nincs árfolyam", 14.5, c["text"], True, "middle") + t(180, 428, "Letöltés", 14, c["secondary"], True, "middle")
    return p + note(c, "A régi árfolyam is látszik,", "de mindig ott van mellette a kora.", y=480) + END


def s_config(c):
    p = home(c) + SCRIM
    p += f'<path d="M0 208 A28 28 0 0 1 28 180 H332 A28 28 0 0 1 360 208 V716 A24 24 0 0 1 336 740 H24 A24 24 0 0 1 0 716 Z" fill="{c["sheet"]}"/>'
    p += t(180, 222, "Widget beállítása", 20, c["text"], True, "middle") + t(20, 258, "KERETEK", 13, c["hint"], True)
    for i, (n, on) in enumerate((("Élelmiszer", True), ("Közlekedés", True), ("Szórakozás", True), ("Vásárlás", False))):
        y = 274 + i * 50
        icn, col = COL[n]
        p += badge(icn, 38, y + 22, col, c, 17) + t(66, y + 27, n, 15, c["text"])
        p += r(318, y + 11, 22, 22, 5, c["primary"] if on else "none", None if on else c["outline"], 2) + (ic("check", 329, y + 22, c["on_accent"], 18) if on else "")
    p += ln(20, 482, 340, c["divider"]) + t(20, 516, "Összegek mutatása", 15.5, c["text"], True) + switch(314, 520, False, c)
    p += q.lines(20, 540, ["Kikapcsolva csak az arány látszik."], c, 13)
    p += r(20, 562, 320, 64, 14, c["tint_sel"]) + ic("lock", 44, 594, c["secondary"], 22) + q.lines(66, 590, ["Bekapcsoláshoz PIN kell. Utána bárki látja,", "aki a kezdőképernyődre ránéz."], c, 12.5, c["text"])
    return p + q.btn(16, 658, 328, "Kész", c, h=52) + END


def s_states(c):
    p = home(c, False)
    y = 50
    for title, h in (("Nincs még keret", 84), ("Új hónap első napja", 96), ("Hiányzó árfolyam", 96), ("Betöltés, hiba", 72)):
        p += t(24, y + 12, title, 13, WHITE, True) + r(16, y + 20, 328, h, 24, c["card"])
        top = y + 20
        if h == 84:
            p += t(180, top + 36, "Még nincs havi kereted", 14.5, c["text"], True, "middle") + t(180, top + 60, "Keret megadása", 14, c["secondary"], True, "middle")
        elif title.startswith("Új"):
            p += head(16, top, 328, "Keretek", "január", c) + budget_row(16, top + 42, 328, ("Élelmiszer", 0, "120 000 Ft maradt", "ok"), c, False)
        elif title.startswith("Hi"):
            p += head(16, top, 328, "Keretek", "nem minden kiadás számít bele", c) + budget_row(16, top + 42, 328, ("Élelmiszer", 85, "legfeljebb 18 400 Ft", "warn"), c, False)
        else:
            p += t(180, top + 32, "GarasLog", 14.5, c["text"], True, "middle") + t(180, top + 54, "Koppints a megnyitáshoz", 13, c["hint"], a="middle")
        y = top + h + 22
    return p + END


def s_large(c):
    p = home(c) + r(16, 172, 328, 214, 24, c["card"]) + t(32, 208, "Keretek", 20, c["text"], True) + t(328, 208, "dec.", 18, c["hint"], a="end")
    for i, (n, pct, amount, st) in enumerate(BUDGETS[:2]):
        y = 226 + i * 78
        p += t(32, y + 26, n, 20, c["text"]) + t(328, y + 26, amount.replace(" maradt", ""), 20, level(c, st) if st != "ok" else c["text"], True, "end") + meter(32, y + 42, 296, pct, st, c, 10)
    return p + note(c, "Nagy betűnél kevesebb sor fér ki,", "és az ikon marad el, nem az összeg.", y=410) + END


def s_quick_settings(c):
    """Beállítások → Gyors rögzítés, az új kapcsolóval (a többi sor a mostani oldalé)."""
    p = op(c) + q.bar("Gyors rögzítés", c) + q.section(88, "WIDGETEK", c) + r(16, 100, 328, 128, 14, c["card"])
    for i, n in enumerate(("Kiadás", "Kiadás és bevétel")):
        p += t(32, 138 + i * 64, n, 15, c["text"]) + t(328, 138 + i * 64, "Hozzáadás", 13.5, c["primary"], True, "end")
    p += ln(32, 164, 328, c["divider"]) + q.section(262, "ALAPÉRTÉKEK", c) + r(16, 274, 328, 70, 14, c["card"])
    p += t(32, 304, "Alapszámla", 15, c["text"]) + t(32, 325, "Ezzel nyílik meg az ablak", 12.5, c["hint"]) + t(306, 314, "Készpénz", 15, c["secondary"], a="end") + ic("down", 320, 309, c["secondary"], 18)
    p += q.section(378, "MEGJELENÉS", c) + r(16, 390, 328, 92, 14, c["card"], c["secondary"], 2) + t(32, 422, "Animáció nélküli mód", 15, c["text"])
    p += q.lines(32, 443, ["Csúszás helyett rövid", "áttűnéssel nyílik az ablak"], c, 12.5) + switch(304, 436, True, c)
    p += q.section(516, "BIZTONSÁG", c) + r(16, 528, 328, 92, 14, c["card"]) + t(32, 560, "PIN kérése", 15, c["text"])
    return p + q.lines(32, 581, ["Gyors rögzítés előtt is"], c, 12.5) + switch(304, 574, True, c) + END


FLOW = [
    ("01-keretek", s_budgets, "1. Keretek"),
    ("02-keretek-osszeg-nelkul", s_budgets_hidden, "1. Keretek, összegek nélkül"),
    ("03-keret-kicsi", s_budget_small, "1. Egy keret, kis méretben"),
    ("04-keret-koppintas", s_budget_tap, "1. Koppintás az Élelmiszerre"),
    ("05-kedvencek", s_favs, "2. Kedvencek"),
    ("06-kedvenc-koppintas", s_favs_tap, "2. Koppintás a Kávéra, majd Mentés"),
    ("07-arfolyam", s_rates, "3. Árfolyam"),
    ("08-arfolyam-regi", s_rates_old, "3. Árfolyam, ha nincs friss adat"),
    ("09-esedekes", s_due, "4. Esedékes tételek"),
    ("10-egyenleg", s_balance, "Később: egy számla egyenlege"),
    ("11-widget-beallitasa", s_config, "Widget beállítása"),
    ("12-kulonleges-allapotok", s_states, "Üres és hibás állapotok"),
    ("13-nagy-betu", s_large, "Nagy betűméret"),
    ("14-animacio-kapcsolo", s_quick_settings, "Animáció nélküli mód"),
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
