"""A kis ablak megnyílása: lejátszható összehasonlítás (animacio.html). A rajzok a gen_mockups.py elemeiből készülnek.

Futtatás: python gen_animacio.py
"""

import gen_mockups as m

VIEW = 'viewBox="20 20 360 740"'


def svg(body, cls):
    head = f'<svg class="{cls}" xmlns="http://www.w3.org/2000/svg" {VIEW} font-family="Arial, sans-serif"><g transform="translate(20,20)">'
    return head + body + "</g></svg>"


def back(c):
    full = m.home(c).split('<g transform="translate(20,20)">', 1)[1]
    return svg(full + m.q.expense_widget(16, 328, c), "back")


def sheet(c):
    """Az új kiadás lapja a kategóriákkal, háttér nélkül."""
    body = m.window(c, m.END, "0", ()).removesuffix(m.END).replace(m.SCRIM, "")
    grid = ""
    for i, (n, icn, col) in enumerate(m.CATS):
        x, y = 16 + (i % 3) * 112, 344 + (i // 3) * 73
        grid += m.r(x, y, 104, 65, 12, c["tile"], col) + m.badge(icn, x + 52, y + 24, col, c, 14) + m.t(x + 52, y + 55, n, 12, c["text"], a="middle")
    # A kiválasztott kategória csempéje helyett a teljes rács.
    start = body.index(m.r(16, 344, 104, 138, 12, c["expense"]))
    end = body.index(m.ic("close", 106, 358, c["on_accent"], 14)) + len(m.ic("close", 106, 358, c["on_accent"], 14))
    return svg(body[:start] + grid + body[end:], "sheet")


VARIANTS = (
    ("most", "Most", "A tartalom egyetlen képkockán ugrik be. Záráskor a sötétítés is lecsúszik, éles éllel."),
    ("a", "A: felúszó lap (ez lesz az alap)", "Rögtön sötétedik, a lap alulról úszik be. Záráskor a lap lecsúszik, a sötétítés elhalványul."),
    ("b", "B: a gombból nyílik ki (nem ez lesz)", "A widget gombja nő a lappá, és oda is megy vissza. Látványosabb, több munka és kockázat."),
    ("c", "C: animáció nélküli mód", "Semmi nem mozog, csak rövid áttűnés van. A Gyors rögzítés beállításainál kapcsolható be."),
)

CSS = """
:root{--bg:#E1E5EC;--fg:#1D1B20;--mut:#5F5B66;--card:#fff;--pri:#1E3A5F;--exp:#C62828;--sh:#fff}
body.dark{--bg:#07080A;--fg:#E6E0E9;--mut:#CAC4D0;--card:#1E2128;--pri:#90B4E0;--exp:#EF5350;--sh:#1E2128}
*{box-sizing:border-box}body{margin:0;padding:20px;background:var(--bg);color:var(--fg);font:15px/1.45 Arial,sans-serif}
h1{font-size:20px;margin:0 0 4px}p{margin:0;color:var(--mut)}.bar{display:flex;flex-wrap:wrap;gap:10px;margin:16px 0}
button{font:bold 15px Arial,sans-serif;min-height:44px;padding:0 18px;border-radius:22px;border:1px solid var(--pri);background:none;color:var(--pri);cursor:pointer}
button[aria-pressed=true],#play{background:var(--pri);color:var(--bg)}button:focus-visible{outline:3px solid #42A5F5;outline-offset:2px}
.row{display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:20px}figure{margin:0;max-width:300px}
figcaption b{display:block;margin:10px 0 2px}figcaption{color:var(--mut)}figcaption b{color:var(--fg)}
.phone{position:relative;overflow:hidden;border-radius:7%/3.4%;aspect-ratio:360/740;isolation:isolate}
.phone svg{position:absolute;inset:0;width:100%;height:100%;display:block}
.win,.scrim,.morph{position:absolute;inset:0}.scrim{background:#000}.win,.scrim,.sheet,.morph{opacity:0}
.morph{background:var(--exp);inset:auto}
.d{display:none}body.dark .d{display:block}body.dark .l{display:none}
"""

JS = """
let slow=1,run=0;const $=(p,s)=>[...p.querySelectorAll(s)];
const wait=ms=>new Promise(r=>setTimeout(r,ms*slow));
const an=(els,k,ms,easing='linear')=>Promise.all(els.map(e=>e.animate(k,{duration:ms*slow,easing,fill:'forwards'}).finished.catch(()=>{})));
const OUT='cubic-bezier(.05,.7,.1,1)',IN='cubic-bezier(.3,0,.8,.15)',STD='cubic-bezier(.2,0,0,1)';
const W=[{left:'4.44%',top:'23.24%',width:'91.12%',height:'8.65%',borderRadius:'22px'},{left:'0%',top:'25.95%',width:'100%',height:'74.05%',borderRadius:'22px'}];
const V={
 async most(p){const w=$(p,'.win'),s=$(p,'.scrim'),h=$(p,'.sheet');await wait(500);
  an(s,{opacity:[.5,.5]},1);an(h,{opacity:[1,1]},1);an(w,{opacity:[1,1]},1);return async()=>{await an(w,{transform:['none','translateY(100%)']},200,'ease-in')}},
 async a(p){const w=$(p,'.win'),s=$(p,'.scrim'),h=$(p,'.sheet');an(w,{opacity:[1,1]},1);an(h,{opacity:[1,1]},1);
  an(s,{opacity:[0,.5]},150);await an(h,{transform:['translateY(75%)','none']},280,OUT);
  return async()=>{an(s,{opacity:[.5,0]},200);await an(h,{transform:['none','translateY(75%)']},200,IN)}},
 async b(p){const w=$(p,'.win'),s=$(p,'.scrim'),h=$(p,'.sheet'),m=$(p,'.morph'),c=getComputedStyle(document.body);
  const e=c.getPropertyValue('--exp'),f=c.getPropertyValue('--sh');an(w,{opacity:[1,1]},1);an(m,{opacity:[1,1]},1);an(s,{opacity:[0,.5]},200);
  an(h,[{opacity:0,offset:0},{opacity:0,offset:.45},{opacity:1,offset:1}],340);
  await an(m,[{...W[0],background:e},{...W[1],background:f}],340,STD);
  return async()=>{an(s,{opacity:[.5,0]},260);an(h,{opacity:[1,0]},90);await an(m,[{...W[1],background:f},{...W[0],background:e}],260,STD)}},
 async c(p){const w=$(p,'.win'),s=$(p,'.scrim'),h=$(p,'.sheet');an(w,{opacity:[1,1]},1);an(s,{opacity:[0,.5]},150);
  await an(h,{opacity:[0,1]},150);
  return async()=>{an(s,{opacity:[.5,0]},120);await an(h,{opacity:[1,0]},120)}}};
const reset=p=>$(p,'.win,.scrim,.sheet,.morph').forEach(e=>e.getAnimations().forEach(a=>a.cancel()));
async function play(){const id=++run,ps=[...document.querySelectorAll('.phone')];ps.forEach(reset);await wait(350);if(id!==run)return;
 await Promise.all(ps.map(async p=>{const close=await V[p.dataset.v](p);await wait(p.dataset.v==='most'?1000:1150);if(id!==run)return;await close();if(id===run)reset(p)}))}
document.getElementById('play').onclick=play;
const tog=(id,f)=>{const b=document.getElementById(id);b.onclick=()=>{const on=b.getAttribute('aria-pressed')!=='true';b.setAttribute('aria-pressed',on);f(on);play()}};
tog('slow',on=>slow=on?4:1);tog('dark',on=>document.body.classList.toggle('dark',on));play();
"""


def main():
    layers = {k: (back(c), sheet(c)) for k, c in m.THEMES.items()}
    phones = ""
    for key, title, text in VARIANTS:
        both = "".join(f'<div class="{k[0]}">{b}<div class="win"><div class="scrim"></div><div class="morph"></div>{s}</div></div>' for k, (b, s) in layers.items())
        phones += f'<figure><div class="phone" data-v="{key}">{both}</div><figcaption><b>{title}</b>{text}</figcaption></figure>'
    (m.OUT / "animacio.html").write_text(
        '<!DOCTYPE html><html lang="hu"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
        f"<title>Hogyan nyíljon meg a kis ablak?</title><style>{CSS}</style></head><body><h1>Hogyan nyíljon meg a kis ablak?</h1>"
        "<p>Koppintás a Kiadás widgetre, majd bezárás. A „Most” emulátoros felvétel alapján készült, a várakozás rövidítve látszik.</p>"
        '<div class="bar"><button id="play">Lejátszás újra</button><button id="slow" aria-pressed="false">Négyszer lassabban</button>'
        f'<button id="dark" aria-pressed="false">Sötét téma</button></div><div class="row">{phones}</div><script>{JS}</script></body></html>',
        encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
