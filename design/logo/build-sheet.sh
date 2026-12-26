#!/usr/bin/env bash
# GarasLog logókoncepciók: SVG forrásokat és összehasonlító lapot generál, majd
# a VectorCraft CLI-vel PNG-be rendereli. Futtatás: bash design/logo/build-sheet.sh
# Minden koordináta az Android adaptive icon 108×108-as rétegterében van:
# a látható rész a középső 72×72 (18..90), a biztonsági zóna a középső 66 átmérőjű kör.
set -euo pipefail
cd "$(dirname "$0")"
VC="S:/Program Files/artCraftApps/VectorCraft/vectorcraft-cli.exe"

NAVY="#1E3A5F"; GOLD="#F4B63F"; GOLD_D="#D9951F"; GOLD_E="#B97A0E"; CREAM="#FFF4D6"; MIST="#B8C7DD"

# --- A: Érme-G -------------------------------------------------------------
A_NAME="A · Érme-G"
A_BG="<rect width='108' height='108' fill='$NAVY'/>"
A_FG="<circle cx='54' cy='56' r='25' fill='$GOLD_E'/>
<circle cx='54' cy='54' r='25' fill='$GOLD'/>
<circle cx='54' cy='54' r='20' fill='none' stroke='$GOLD_D' stroke-width='2'/>
<path d='M62.49,45.51 A12,12 0 1 0 66,54 H55' fill='none' stroke='$NAVY' stroke-width='5' stroke-linecap='round' stroke-linejoin='round'/>"
A_MONO="<circle cx='54' cy='54' r='23' fill='none' stroke='MONO' stroke-width='4'/>
<path d='M62.49,45.51 A12,12 0 1 0 66,54 H55' fill='none' stroke='MONO' stroke-width='5' stroke-linecap='round' stroke-linejoin='round'/>"

# --- B: Napló + érme ---------------------------------------------------------
B_NAME="B · Napló + garas"
B_BG="<rect width='108' height='108' fill='$NAVY'/>"
B_FG="<rect x='33' y='29' width='36' height='46' rx='5' fill='#FFFFFF'/>
<path d='M38,29 H42 V75 H38 A5,5 0 0 1 33,70 V34 A5,5 0 0 1 38,29 Z' fill='$MIST'/>
<path d='M48,40 H62 M48,48 H62 M48,56 H55' fill='none' stroke='$NAVY' stroke-width='3' stroke-linecap='round'/>
<circle cx='66' cy='66' r='16' fill='$NAVY'/>
<circle cx='66' cy='67.5' r='13' fill='$GOLD_E'/>
<circle cx='66' cy='66' r='13' fill='$GOLD'/>
<circle cx='66' cy='66' r='9.5' fill='none' stroke='$GOLD_D' stroke-width='1.6'/>"
B_MONO="<g mask='url(#mB)'><rect x='33' y='29' width='36' height='46' rx='5' fill='MONO'/></g>
<circle cx='66' cy='66' r='13' fill='MONO'/>"
B_DEFS="<mask id='mB' maskUnits='userSpaceOnUse' x='0' y='0' width='108' height='108'>
<rect width='108' height='108' fill='#fff'/>
<path d='M48,40 H62 M48,48 H62 M48,56 H55' fill='none' stroke='#000' stroke-width='3' stroke-linecap='round'/>
<path d='M42,29 V75' stroke='#000' stroke-width='2'/>
<circle cx='66' cy='66' r='16' fill='#000'/></mask>"

# --- C: Érmeoszlopok (növekvő grafikon) -------------------------------------
C_NAME="C · Garasoszlopok"
C_BG="<rect width='108' height='108' fill='$NAVY'/>"
coins() { # $1=fill-mód (color|mono)
  local out="" x h i y
  for spec in "30 2" "46 3" "62 4"; do
    read -r x h <<<"$spec"
    for ((i = 0; i < h; i++)); do
      y=$((61 - 7 * i))
      if [ "$1" = mono ]; then
        out+="<rect x='$x' y='$((y + 1))' width='16' height='5.5' rx='2.75' fill='MONO'/>"
      else
        out+="<rect x='$x' y='$y' width='16' height='7' rx='3.5' fill='$GOLD' stroke='$GOLD_E' stroke-width='1.5'/>"
      fi
    done
  done
  echo "$out"
}
C_FG="$(coins color)"
C_MONO="$(coins mono)"

# --- D: Érme-lista (napló sorai az érmén) -----------------------------------
D_NAME="D · Garas-lista"
D_BG="<rect width='108' height='108' fill='$CREAM'/>"
D_LIST="<circle cx='43' cy='46' r='2.4' fill='COL'/><circle cx='43' cy='54' r='2.4' fill='COL'/><circle cx='43' cy='62' r='2.4' fill='COL'/>
<path d='M49,46 H66 M49,54 H66 M49,62 H60' fill='none' stroke='COL' stroke-width='3.2' stroke-linecap='round'/>"
D_FG="<circle cx='54' cy='56' r='25' fill='#0F2440'/>
<circle cx='54' cy='54' r='25' fill='$NAVY'/>
<circle cx='54' cy='54' r='20.5' fill='none' stroke='$GOLD' stroke-width='1.6'/>
${D_LIST//COL/$GOLD}"
D_MONO="<circle cx='54' cy='54' r='23' fill='none' stroke='MONO' stroke-width='4'/>
${D_LIST//COL/MONO}"

# ============ 2. kör: B és C finomított változatai ============================
# oszlop-érmék: stack "x:db x:db ..." érmemagasság alja mód
stack() {
  local out="" x h i y ch=$2 bottom=$3
  for spec in $1; do
    x=${spec%:*}; h=${spec#*:}
    for ((i = 0; i < h; i++)); do
      y=$(awk "BEGIN{print $bottom - $ch * ($i + 1)}")
      if [ "$4" = mono ]; then
        out+="<rect x='$x' y='$(awk "BEGIN{print $y + 0.75}")' width='16' height='$(awk "BEGIN{print $ch - 1.5}")' rx='2.5' fill='MONO'/>"
      else
        out+="<rect x='$x' y='$y' width='16' height='$ch' rx='$(awk "BEGIN{print $ch / 2}")' fill='$GOLD' stroke='$GOLD_E' stroke-width='1.5'/>"
      fi
    done
  done
  echo "$out"
}

# B1: egyszerűsített napló, nagyobb érme, vastagabb sorok
B1_NAME="B1 · Napló + garas, egyszerűbb"
B1_BG="$B_BG"
B1_FG="<rect x='32' y='28' width='38' height='48' rx='6' fill='#FFFFFF'/>
<path d='M38,28 H42 V76 H38 A6,6 0 0 1 32,70 V34 A6,6 0 0 1 38,28 Z' fill='$MIST'/>
<path d='M48,41 H63 M48,50 H57' fill='none' stroke='$NAVY' stroke-width='4' stroke-linecap='round'/>
<circle cx='67' cy='67' r='17.5' fill='$NAVY'/>
<circle cx='67' cy='68.8' r='14' fill='$GOLD_E'/>
<circle cx='67' cy='67' r='14' fill='$GOLD'/>
<circle cx='67' cy='67' r='10' fill='none' stroke='$GOLD_D' stroke-width='1.8'/>"
B1_MONO="<g mask='url(#mB1)'><rect x='32' y='28' width='38' height='48' rx='6' fill='MONO'/></g>
<circle cx='67' cy='67' r='14' fill='MONO'/>"
B1_DEFS="<mask id='mB1' maskUnits='userSpaceOnUse' x='0' y='0' width='108' height='108'>
<rect width='108' height='108' fill='#fff'/>
<path d='M48,41 H63 M48,50 H57' fill='none' stroke='#000' stroke-width='4' stroke-linecap='round'/>
<path d='M42,28 V76' stroke='#000' stroke-width='2.5'/>
<circle cx='67' cy='67' r='17.5' fill='#000'/></mask>"

# B2: spirálgyűrűs napló, arany sorjelölők
B2_NAME="B2 · Gyűrűs napló + garas"
B2_BG="$B_BG"
B2_RINGS="<rect x='31' y='36' width='10' height='4.5' rx='2.25' fill='COL'/><rect x='31' y='48' width='10' height='4.5' rx='2.25' fill='COL'/><rect x='31' y='60' width='10' height='4.5' rx='2.25' fill='COL'/>"
B2_FG="<rect x='35' y='28' width='37' height='48' rx='5' fill='#FFFFFF'/>
${B2_RINGS//COL/$MIST}
<path d='M46,40 H64 M46,49 H64 M46,58 H53' fill='none' stroke='$NAVY' stroke-width='3.5' stroke-linecap='round'/>
<circle cx='68' cy='68' r='16.5' fill='$NAVY'/>
<circle cx='68' cy='69.6' r='13' fill='$GOLD_E'/>
<circle cx='68' cy='68' r='13' fill='$GOLD'/>
<path d='M71.4,64.6 A4.8,4.8 0 1 0 72.8,68 H68.4' fill='none' stroke='$NAVY' stroke-width='2.4' stroke-linecap='round' stroke-linejoin='round'/>"
B2_MONO="${B2_RINGS//COL/MONO}<g mask='url(#mB2)'><rect x='35' y='28' width='37' height='48' rx='5' fill='MONO'/></g>
<circle cx='68' cy='68' r='13' fill='MONO'/>"
B2_DEFS="<mask id='mB2' maskUnits='userSpaceOnUse' x='0' y='0' width='108' height='108'>
<rect width='108' height='108' fill='#fff'/>
<path d='M46,40 H64 M46,49 H64 M46,58 H53' fill='none' stroke='#000' stroke-width='3.5' stroke-linecap='round'/>
<circle cx='68' cy='68' r='16.5' fill='#000'/></mask>"

# V: a választott végleges ikon (B2, G betű nélkül). Csak sima útvonalakból áll,
# maszk nélkül, így ugyanezek az útvonalak mennek az Android vector drawable-ökbe
# (app/src/main/res/drawable/ic_launcher_*.xml).
V_NAME="Végleges · Gyűrűs napló + garas"
V_BG="$B_BG"
# füzet, jobb alsó sarkából kivágva az érme körüli rés (r=16.5, középpont 68,68)
V_BOOK="M40,28 H67 A5,5 0 0 1 72,33 V51.992 A16.5,16.5 0 0 0 53.569,76 H40 A5,5 0 0 1 35,71 V33 A5,5 0 0 1 40,28 Z"
V_LINES="M46,38.25 H64 A1.75,1.75 0 0 1 64,41.75 H46 A1.75,1.75 0 0 1 46,38.25 Z M46,47.25 H64 A1.75,1.75 0 0 1 64,50.75 H46 A1.75,1.75 0 0 1 46,47.25 Z M46,56.25 H52.5 A1.75,1.75 0 0 1 52.5,59.75 H46 A1.75,1.75 0 0 1 46,56.25 Z"
V_RINGS="M33.25,36 H38.75 A2.25,2.25 0 0 1 38.75,40.5 H33.25 A2.25,2.25 0 0 1 33.25,36 Z M33.25,48 H38.75 A2.25,2.25 0 0 1 38.75,52.5 H33.25 A2.25,2.25 0 0 1 33.25,48 Z M33.25,60 H38.75 A2.25,2.25 0 0 1 38.75,64.5 H33.25 A2.25,2.25 0 0 1 33.25,60 Z"
V_COIN_EDGE="M55,69.6 A13,13 0 1 0 81,69.6 A13,13 0 1 0 55,69.6 Z"
V_COIN="M55,68 A13,13 0 1 0 81,68 A13,13 0 1 0 55,68 Z"
V_COIN_RING="M58.5,68 A9.5,9.5 0 1 0 77.5,68 A9.5,9.5 0 1 0 58.5,68 Z"
V_FG="<path d='$V_BOOK' fill='#FFFFFF'/>
<path d='$V_RINGS' fill='$MIST'/>
<path d='$V_LINES' fill='$NAVY'/>
<path d='$V_COIN_EDGE' fill='$GOLD_E'/>
<path d='$V_COIN' fill='$GOLD'/>
<path d='$V_COIN_RING' fill='none' stroke='$GOLD_D' stroke-width='1.6'/>"
V_MONO="<path d='$V_BOOK $V_LINES' fill='MONO' fill-rule='evenodd'/>
<path d='$V_RINGS' fill='MONO'/>
<path d='$V_COIN' fill='MONO'/>"

# C1: oszlopok alapvonallal, középre igazítva
C1_NAME="C1 · Garasoszlopok alapvonallal"
C1_BG="$C_BG"
C1_FG="$(stack "30:2 46:3 62:4" 7 67 color)
<path d='M29,72.5 H79' stroke='$MIST' stroke-width='3' stroke-linecap='round'/>"
C1_MONO="$(stack "30:2 46:3 62:4" 7 67 mono)
<path d='M29,72.5 H79' stroke='MONO' stroke-width='3' stroke-linecap='round'/>"

# C2: oszlopok + emelkedő trendvonal (a napló „grafikonja”)
C2_NAME="C2 · Garasoszlopok + trend"
C2_BG="$C_BG"
C2_TREND="<path d='M33,50 L50,43 L60,45.5 L74,34' fill='none' stroke='COL' stroke-width='3.5' stroke-linecap='round' stroke-linejoin='round'/>
<path d='M66.5,33.5 L75,33 L74.5,41.5' fill='none' stroke='COL' stroke-width='3.5' stroke-linecap='round' stroke-linejoin='round'/>"
C2_FG="$(stack "30:2 46:3 62:4" 6 76 color)
${C2_TREND//COL/#FFFFFF}"
C2_MONO="$(stack "30:2 46:3 62:4" 6 76 mono)
${C2_TREND//COL/MONO}"

# C3: két oszlop + szemből látott garas
C3_NAME="C3 · Oszlopok + garas"
C3_BG="$C_BG"
C3_FG="$(stack "26:2 42:3" 7 72 color)
<circle cx='70' cy='56.5' r='14.5' fill='$GOLD_E'/>
<circle cx='70' cy='54.5' r='14.5' fill='$GOLD'/>
<circle cx='70' cy='54.5' r='10.5' fill='none' stroke='$GOLD_D' stroke-width='1.8'/>
<path d='M74.4,50.1 A6.2,6.2 0 1 0 76.2,54.5 H70.6' fill='none' stroke='$NAVY' stroke-width='3' stroke-linecap='round' stroke-linejoin='round'/>"
C3_MONO="$(stack "26:2 42:3" 7 72 mono)
<g mask='url(#mC3)'><circle cx='70' cy='54.5' r='14.5' fill='MONO'/></g>"
C3_DEFS="<mask id='mC3' maskUnits='userSpaceOnUse' x='0' y='0' width='108' height='108'>
<rect width='108' height='108' fill='#fff'/>
<path d='M74.4,50.1 A6.2,6.2 0 1 0 76.2,54.5 H70.6' fill='none' stroke='#000' stroke-width='3' stroke-linecap='round' stroke-linejoin='round'/></mask>"

ALL="A B C D B1 B2 C1 C2 C3 V"

svg_head() { echo "<svg xmlns='http://www.w3.org/2000/svg' width='$1' height='$2' viewBox='0 0 $1 $2'>"; }

# Egy koncepció forrásfájlja: három réteg külön csoportban + monokróm
for k in $ALL; do
  bg="${k}_BG"; fg="${k}_FG"; mono="${k}_MONO"; defs="${k}_DEFS"; name="${k}_NAME"
  {
    svg_head 108 108
    echo "<title>GarasLog logó – ${!name}</title>"
    echo "<defs>${!defs:-}</defs>"
    echo "<g id='background'>${!bg}</g>"
    echo "<g id='foreground'>${!fg}</g>"
    echo "<g id='monochrome' display='none'>${!mono//MONO/#000000}</g>"
    echo "</svg>"
  } > "concept-$k.svg"
done

# --- Összehasonlító lap -------------------------------------------------------
# icon X Y MÉRET ALAK KONCEPCIÓ [mono-háttér mono-szín]
icon() {
  local x=$1 y=$2 s=$3 shape=$4 k=$5 mbg=${6:-} mfg=${7:-}
  local sc; sc=$(awk "BEGIN{print $s/72}")
  local bg="${k}_BG" fg="${k}_FG" mono="${k}_MONO"
  echo "<g transform='translate($x,$y) scale($sc) translate(-18,-18)'><g clip-path='url(#clip-$shape)'>"
  if [ -n "$mbg" ]; then
    echo "<rect width='108' height='108' fill='$mbg'/>${!mono//MONO/$mfg}"
  else
    echo "${!bg}${!fg}"
  fi
  echo "</g></g>"
}
layers() { # teljes 108-as réteg, a látható terület és a biztonsági zóna jelölésével
  local x=$1 y=$2 s=$3 k=$4
  local sc; sc=$(awk "BEGIN{print $s/108}")
  local bg="${k}_BG" fg="${k}_FG"
  echo "<g transform='translate($x,$y) scale($sc)'>${!bg}<g opacity='.45'><rect width='108' height='18' fill='#000'/><rect y='90' width='108' height='18' fill='#000'/><rect y='18' width='18' height='72' fill='#000'/><rect x='90' y='18' width='18' height='72' fill='#000'/></g>${!fg}
<circle cx='54' cy='54' r='33' fill='none' stroke='#E53935' stroke-width='.6' stroke-dasharray='2 1.5'/></g>"
}
label() { echo "<text x='$1' y='$2' font-family='Segoe UI, Arial, sans-serif' font-size='${4:-14}' fill='${5:-#5F6368}' ${6:-}>$3</text>"; }

sheet() { # $1=kimenet alapneve, $2=cím, többi=koncepciók
  local out=$1 title=$2; shift 2
  local keys=("$@") n=$# i k y name
  local W=1500 ROW=250 TOP=110 H
  H=$((TOP + n * ROW + 20))
  {
    svg_head $W $H
    echo "<defs>
<clipPath id='clip-circle' clipPathUnits='userSpaceOnUse'><circle cx='54' cy='54' r='36'/></clipPath>
<clipPath id='clip-squircle' clipPathUnits='userSpaceOnUse'><path d='M54,18 C79.3,18 90,28.7 90,54 C90,79.3 79.3,90 54,90 C28.7,90 18,79.3 18,54 C18,28.7 28.7,18 54,18 Z'/></clipPath>
<clipPath id='clip-rounded' clipPathUnits='userSpaceOnUse'><rect x='18' y='18' width='72' height='72' rx='14'/></clipPath>
${B_DEFS}${B1_DEFS}${B2_DEFS}${C3_DEFS}</defs>"
    echo "<rect width='$W' height='$H' fill='#FFFFFF'/>"
    echo "<rect x='1010' y='0' width='490' height='$H' fill='#121418'/>"
    label 24 44 "$title" 26 "#1E3A5F" "font-weight='bold'"
    label 24 72 "Réteg (piros: 66 dp biztonsági zóna, sötétítve: maszkon kívül) · kör · squircle · lekerekített · 48 / 32 px · themed (monokróm)" 14
    label 1030 72 "Sötét háttéren · themed (sötét)" 14 "#B0B4BA"
    for ((i = 0; i < n; i++)); do
      k=${keys[$i]}; name="${k}_NAME"
      y=$((TOP + i * ROW))
      label 24 $((y + 18)) "${!name}" 18 "#1E3A5F" "font-weight='bold'"
      layers 24 $((y + 30)) 190 "$k"
      icon 250 $((y + 50)) 150 circle "$k"
      icon 420 $((y + 50)) 150 squircle "$k"
      icon 590 $((y + 77)) 96 rounded "$k"
      icon 710 $((y + 101)) 48 circle "$k"
      icon 775 $((y + 109)) 32 circle "$k"
      icon 830 $((y + 77)) 96 circle "$k" "#D6E3FF" "#0E2B52"
      icon 940 $((y + 101)) 48 squircle "$k" "#D6E3FF" "#0E2B52"
      icon 1030 $((y + 50)) 150 circle "$k"
      icon 1200 $((y + 77)) 96 squircle "$k"
      icon 1315 $((y + 101)) 48 circle "$k"
      icon 1380 $((y + 77)) 96 circle "$k" "#2B3A55" "#D6E3FF"
    done
    echo "</svg>"
  } > "$out.svg"
  "$VC" convert "$(pwd -W)/$out.svg" "$(pwd -W)/$out.png" --scale 1 >/dev/null
  echo "kész: $out.png"
}

sheet sheet "GarasLog – logókoncepciók (1. kör)" A B C D
sheet sheet-2 "GarasLog – B és C finomítva (2. kör)" B B1 B2 C C1 C2 C3
sheet sheet-vegleges "GarasLog – végleges ikon" B2 V
