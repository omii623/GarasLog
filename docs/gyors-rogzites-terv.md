# Gyors rögzítés: műszaki terv

Új kiadás vagy bevétel felvétele a kezdőképernyőről, az app teljes megnyitása nélkül.
Látványterv: [világos](../design/gyors-rogzites/v2/osszes-light.png), [sötét](../design/gyors-rogzites/v2/osszes-dark.png).

## Lépések

| Lépés | Tartalom |
|---|---|
| **1. (ez a változat)** | Kis ablak kiadáshoz és bevételhez, Kiadás és Kiadás + Bevétel widget, hosszú nyomás az ikonon, alkategória, visszavonás mentés után, PIN-kezelés, beállítások |
| 2. | Gyors váltás, gyorsbeállítás-gomb, gyakori tételek, „+” gomb |
| 3. | Esti emlékeztető |

## Működés

- **Mentés:** mindig a Mentés gomb ment, magától soha, akkor sem, ha már minden ki van töltve. Az összeg és a kategória sorrendje tetszőleges. Kategória választása után a többi kategória helyére az alkategóriák jönnek; a kiválasztott csempéje balra rögzítve marad, rákoppintva visszajön az összes. Alkategóriát választani nem kötelező.
- **Mentés után:** kártya a rögzített tétellel, Visszavonás és Részletek gombbal; az alkategória itt már nem módosítható. Magától bezárul; az idő a telefon kisegítő beállításait követi. Visszavonás után az ablak kitöltve tér vissza, így a mellényúlás javítható.
- **Dátum:** ha a felhasználó nem választ, a mentés pillanatának napja (éjfélkor nyitva maradt ablaknál is helyes).
- **Pénznem:** mindig a számláé, ezért árfolyam nem kell. Más pénznemhez a teljes űrlap való.
- **Számla:** a beállított alapszámla; ha nincs vagy archiválták, az első aktív.
- **Tizedesvessző:** minden pénznemnél van. A forintot az app egész számban tárolja, ezért ott a beírt összeg egészre kerekítve rögzül (a „Mentve” kártyán már a rögzített összeg látszik).
- **Szöveg az ablakban** csak hibánál van: ha a Mentés gombnál hiányzik az összeg vagy a kategória, vagy a mentés nem sikerült.
- **Kategóriák:** négyig egy sorban, öttől két, oldalra görgethető sorban, a Kategóriák oldal sorrendjében. A típust a gomb dönti el, amelyikről az ablak nyílt; az ablakban nem váltható. A helyük nem változik magától.
- **Fekvő telefon:** balra az összeg és a kategóriák, jobbra a billentyűzet; osztott képernyőn az egész lap görgethető.

## PIN-zár

| Az app zárja | „Rögzítés PIN nélkül” | Mi történik? |
|---|---|---|
| Nincs, vagy most fel van oldva | – | Az ablak megnyílik |
| Zárolva | Nincs még eldöntve, vagy nem | PIN kell |
| Zárolva | Igen | Az ablak megnyílik, az app zárolva marad |

- A kérdés („Kérjen PIN-t?”) csak **feloldott** állapotban jelenik meg, így idegen nem kapcsolhatja ki a PIN-t.
- Az ablak egyenleget és korábbi tételt sosem mutat. A Részletek a főablakot nyitja, amely a saját zárját kéri.
- A választás a `security` DataStore-ban van: nem kerül mentésbe, és a zár kikapcsolásakor törlődik.

## Felépítés

| Elem | Hol |
|---|---|
| Beírás logikája (tiszta Kotlin) | `domain/quick/QuickAmount.kt` |
| Kis ablak, állapot, PIN-döntés | `ui/quick/` |
| Widgetek | `widget/` (RemoteViews, új könyvtár nélkül) |
| Hosszú nyomás | `res/xml/shortcuts.xml` |

Az adatbázis nem változik, új engedély nem kell. A `QuickEntryActivity` nem exportált: más app nem nyithatja meg.

## Tesztek

Beírás, PIN-döntés, mentés/visszavonás/alkategória/éjfél/dupla koppintás valódi (memóriabeli) adatbázissal, az ablak koppintásai, a widget gombjai és a parancsikonok célja, valamint képernyőképek világos, sötét és nagy betűs változatban.

**Widget beállítása:** minden kitett widget minden gombjához külön számla választható, a neve a gombon is látszik; választás nélkül az alapszámla érvényes. Elérhető a widget hosszú nyomásából és a Beállítások → Gyors rögzítés oldalról. A választás (`WidgetAccounts`) a beállítások tárolójában van. Az app saját mentésébe nem kerül, mert a widget azonosítója csak az adott telefonon érvényes. Az Android mentése átviszi, de új telefonon csak akkor lép életbe, ha a rendszer a widgetet is átköltözteti. Bekapcsolt zárnál a beállító ablakra ugyanaz a szabály, mint a rögzítésre.

**Emulátoron kipróbálva (Android 17, 2026.12.28.):** rögzítés hosszú nyomásból és widgetről, alkategória, Részletek, widget hozzáadása a beállításokból, és a PIN teljes útja: zárolt ablak → PIN → kérdés → PIN nélküli rögzítés → a Részletek újra PIN-t kér.

**Még telefonon ellenőrizendő:** a gyártói kezdőképernyők, régebbi Android, a félszéles widget és az ujjlenyomatos feloldás a kis ablakban.
