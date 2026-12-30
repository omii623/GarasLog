# További widgetek: ötletek és ajánlás

Állapot: **a Keretek, a Kedvencek, az Árfolyam, az Esedékes tételek és az Egyenleg widget, valamint az ablak új animációja elkészült** (2026.12.30., a 2.3.0
után). A terv alább az eredeti elképzelés; amiben a megvalósítás eltér:
- A Kedvencek miatt az adatbázis új táblát kapott (8-as változat), és a kedvencek a mentésbe is bekerülnek.
- Az összegek engedélye a PIN-zár be- és kikapcsolásakor is megszűnik, nem csak bekapcsoláskor.
- „Rögzítés PIN nélkül” mellett a kedvenc összege PIN nélkül is látszik a kis ablakban; ezt a beállítás szövege kimondja.
- Mentés visszaállítása után a widgetekből csak a „Csak a darabszám” marad meg, a többit újra be kell állítani.

Látványterv: [világos](../design/widget-otletek/osszes-light.png), [sötét](../design/widget-otletek/osszes-dark.png); minden adat kitalált.
Az elkészült widgetek emulátoron, kitalált adatokkal: [világos](../design/widget-otletek/kesz/widgetek-vilagos.png),
[sötét](../design/widget-otletek/kesz/widgetek-sotet.png), [kezdőképernyőn](../design/widget-otletek/kesz/kezdokepernyo.png),
[beállítás](../design/widget-otletek/kesz/beallitas.png).
Megnyílási animációk lejátszva: [animacio.html](../design/widget-otletek/animacio.html) (böngészőben).

## Ajánlás

| Sorrend | Widget | Miért |
|---|---|---|
| **1.** | **Keretek** | A boltban válaszol arra, belefér-e még. Az adat és a számítás megvan, és összeg nélkül, százalékkal is hasznos. |
| **2.** | **Kedvencek** | A gyakori kiadás két koppintás. A gyors rögzítés tervében szereplő „gyakori tételek” kezdőképernyős változata. |
| **3.** | **Árfolyam** | Váltás vagy utazás előtt egy pillantás. Nem személyes adat, és a legkisebb munka. A te kérésedre került be. |
| **4.** | **Esedékes tételek** | Nem kell megnyitni az appot, hogy lásd, mi vár jóváhagyásra és mi jön. |

**Első lépés: a Keretek kis (egy kategóriás) és nagy (legfeljebb négysoros) mérete.** Ezzel elkészül az is, amire minden adatot
mutató widgetnek szüksége van: az összegek elrejtése, a hónapváltás és a widgetenkénti beállítás. Ha nem használsz havi
kereteket, a Kedvencekkel érdemes kezdeni.

## Az ötletek

A munka mérete egymáshoz viszonyított becslés: kicsi, közepes, nagy.

### 1. Keretek

- **Helyzet:** a boltban állsz, és tudni szeretnéd, mennyi maradt élelmiszerre.
- **Mutat:** kategóriánként a sávot és a százalékot, engedéllyel a maradék összeget; kis méretben az egy napra jutó összeget is.
- **Koppintás:** a soron új kiadás nyílik, a kategória már ki van választva. A fejlécen a Kategóriák oldal, ahol a keretek vannak.
- **Méret:** 2×2 egy kategóriával, 4×2-től több sorral.
- **Munka:** közepes. A `BudgetRepository.observeStates()` kész állapotot ad. Új a rajzolás, a beállító ablak, a kategória
  átadása a gyors rögzítésnek és a Kategóriák oldal megnyitása kívülről.
- **Kockázat:** hónapváltáskor elavulhat; keret nélkül üres; a kategóriaikonok ma csak a Compose-felületen léteznek (lásd Technika).

### 2. Kedvencek

- **Helyzet:** minden reggel ugyanaz a kávé, ugyanannyiért.
- **Mutat:** 2–4 általad választott gombot. Egy gomb: név, kategória, és ha akarod, alkategória, összeg és számla.
- **Koppintás:** a gyors rögzítés ablaka nyílik kitöltve, és a **Mentés gomb ment**. Így érvényben marad a szabály, hogy magától
  semmi nem mentődik, és a zsebben megnyomott widget sem könyvel. Összeg nélküli kedvencnél csak a kategória van kitöltve.
- **Méret:** 4×1; keskenyebben kevesebb gomb.
- **Munka:** közepes vagy nagy. A kedvenceket tárolni és szerkeszteni kell. Ha az app saját mentésébe is bekerülnek (érdemes),
  az adatbázis-változással és a mentés bővítésével jár. A kis ablak „gyakori tételek” sora ugyanezt a listát használja.
- **Kockázat:** törölt vagy archivált kategória, illetve számla; elavult ár (az ablakban átírható). Nem az app találgatja ki a
  kedvenceket, mert a gombok helye így nem változik, és a szokásaid sem kerülnek ki kéretlenül.

### 3. Árfolyam

- **Helyzet:** a pénzváltó előtt állsz, vagy külföldön nézed az árakat, és tudni szeretnéd, mennyi most egy euró.
- **Mutat:** a kiválasztott pénznemeket az alap pénznemben („1 € = 399 Ft”), ugyanazzal a kerekítéssel és iránnyal, mint a Pénznemek
  oldal, és mellette **mindig a letöltés idejét**. Ez tájékoztató árfolyam, nem a pénzváltóé.
- **Koppintás:** a Pénznemek oldal az átváltóval; az megnyitáskor magától frissít. Bekapcsolt zárnál előbb PIN kell.
- **Méret:** 2×1 egy pénznemmel, 4×2-től többel. A beállításban a pénznemek választhatók.
- **Frissítés:** az app ma csak induláskor tölt le, ha a tárolt árfolyam 12 óránál régebbi. Amíg van kitett árfolyam widget, ehhez napi egy
  háttérletöltés kell, csak hálózat mellett (WorkManager); a widget levételekor leáll. Gyakrabban nem érdemes, élő árfolyamot úgysem ígérünk.
- **Régi vagy hiányzó adat:** két napnál régebbinél kiemelve látszik a kora („3 napos”), a szám marad. Ha még sosem sikerült letölteni:
  „Még nincs árfolyam” és „Letöltés”.
- **Adatvédelem:** összeg nincs rajta, ezért nincs mit elrejteni, és a zárolt képernyőn is maradhat. A letöltés ugyanaz a kérés, mint eddig, de a
  háttérben is fut; ezt a README adatvédelmi részébe bele kell írni.
- **Munka:** kicsi vagy közepes. A letöltés, a tárolás és a sorok összeállítása (`CurrenciesViewModel.rateLines`) megvan. Kategóriaikon nem kell hozzá.
- **Kockázat:** az akkumulátorkímélés késleltetheti a letöltést; a kiírt idő ezért kötelező. Emelkedést vagy csökkenést nem mutat, mert az app
  a korábbi árfolyamokat nem őrzi meg.

### 4. Esedékes tételek

- **Helyzet:** ma kell fizetni a lakbért, a villanyszámla tegnap járt le.
- **Mutat:** a jóváhagyásra várók számát, és a következő 3–4 tétel nevét, napját; összeget csak engedéllyel.
- **Koppintás:** az Ismétlődő tételek oldal (ezt az értesítés már ma is megnyitja). Jóváhagyni a widgeten nem lehet.
- **Méret:** 4×2; kis méretben csak a darabszám.
- **Munka:** közepes, a Keretek után kicsi. A függő tételek és a szabályok következő dátuma megvan, a banki hitel részlete is ismétlődő tétel.
- **Kockázat:** naponta frissülnie kell; a tétel neve is árulkodó lehet („Hitel”, „Orvos”), ezért legyen „csak a darabszám” mód.

### 5. Egy számla egyenlege

- **Helyzet:** elég-e a készpénz, vagy kell automatához menni.
- **Mutat:** egy kiválasztott számla nevét és egyenlegét, alapból takarva. **Koppintás:** a számla oldala.
- **Méret:** 2×1 vagy 4×1. **Munka:** a Keretek után kicsi.
- **Kockázat:** ez a legérzékenyebb adat, takarva viszont alig több egy parancsikonnál. Ellentmond a mostani „egyenleg egyiken sem
  látszik” elvnek, ezért külön kérésre készült el, és engedély nélkül csillagokat mutat, a mínuszt sem jelezve.

### Kisebb bővítések

| Ötlet | Mire jó | Vélemény |
|---|---|---|
| Váltás gomb a mostani widgeten | euró és forint között gyakran váltóknak | A gyors rögzítés 2. lépésével együtt (gyors váltás), nem új widgetként |
| Gyorsbeállítás-gomb | bármelyik appból elérhető, összeget nem mutat | Szintén ott tervezett; a Kedvencek jó kiegészítője |
| Havi összesítő (bevétel, kiadás) | havi kép egy pillantásra | Kicsi munka a Keretek után, de kevésbé segít dönteni; igény szerint |

### Amit nem érdemes megcsinálni

- **Azonnali mentés vagy jóváhagyás a widgeten:** véletlen koppintásból könyvelt tétel lenne.
- **Teljes vagyon:** a legérzékenyebb szám, és napi döntéshez nem kell.
- **Legutóbbi tételek:** megjegyzést, boltot, szokást árul el a kezdőképernyőn.
- **Magánkölcsönök:** más emberek neve és tartozása kerülne ki.
- **Diagram:** kis helyen olvashatatlan, a kimutatás az appban jobb.
- **Banki hitel külön widgeten:** évekig tartó, havonta változó adat; a következő részlet az Esedékes tételekben úgyis ott van.
- **„Ideje egyeztetni”:** erre a főoldal vagy egy értesítés való, nem állandó hely a kezdőképernyőn.

## Adatvédelem

A kezdőképernyőt bárki látja, aki ránéz. A mostani költségkeret-értesítés már eldöntötte az elvet: százalékot ír, összeget nem.

| Helyzet | Mit mutat |
|---|---|
| Frissen kitett widget | százalék és sáv, illetve név és dátum; összeg nem |
| „Összegek mutatása” bekapcsolva ennél a widgetnél | összeg is |
| Az appban be van kapcsolva az „Összegek elrejtése” | összeg soha, a widget kapcsolójától függetlenül |
| PIN-zár van | ugyanez, de a kapcsolót csak **PIN után** lehet bekapcsolni |
| Be- vagy kikapcsolod a zárat | minden widget visszaáll összeg nélkülire; ezt a widget beállító ablaka előre megírja |

- **Buktató:** a mostani widgetbeállító ablak ugyanazt a szabályt követi, mint a rögzítés, tehát „Rögzítés PIN nélkül” mellett
  zárolva is megnyílik (`QuickAccess.kt`, `QuickWindowActivity.kt`). Az összegek bekapcsolásához ez kevés: ott mindig feloldott app kell,
  különben a telefont kézbe vevő idegen kapcsolhatná be.
- A főoldali **szem ikon** csak a futó appra szól, a widgetet nem változtatja. A Beállítások kapcsolója számít.
- Az elrejtett összeg **el se jusson** a kezdőképernyőhöz: ne láthatatlan szövegként menjen át, és a képernyőolvasó szövegében se legyen.
- A kapcsoló állása widgetenként tárolódik, mentésbe nem kerül; átköltözött telefonon kikapcsolva indul.
- Az Árfolyam widgetre a fenti szabályok nem vonatkoznak.
- A **zárolt képernyőn** is megjelenhet a widget: az Android 16 utáni kiadásoktól a felhasználó odateheti [1]. A saját adatot mutatóknál
  kérjük, hogy ott ne legyen elérhető (`not_keyguard`, API 36, külön `xml-v36` leíróban) [1][2]. Ezt a felületnek kell betartania.
- A widgetválasztó előnézetében csak kitalált adat legyen.

## Működés

**Frissítés és akkumulátor.** Az adat csak az appban változik, ezért nem kell óránként ellenőrizni: módosítás után azonnal
újrarajzolunk, ahogy a mostani widget a számlanévnél (`QuickWidgets.keepUpdated`). Csak akkor fut, ha van kitett widget, hálózatot nem használ
(kivétel az Árfolyam napi egy letöltése).
A rendszer saját időzítése legfeljebb félóránkénti [3], erre nincs szükség.

**Éjfél és hónapváltás.** A `currentDateFlow()` csak futó appnál vált napot. Mellé egy következő éjfél utánra időzített WorkManager-feladat
kell (a könyvtár már benne van az appban), amely utána a következőt is beütemezi. Alvó telefonon ez késhet, ezért:
- a widgeten ott a hónap neve, így a régi adat is felismerhető;
- dátumnál a nap is kint van („január 5.”), nem csak a „8 nap múlva”;
- óra- és időzóna-átállításkor is frissítünk. Ezek a rendszerüzenetek a leíróból figyelhetők, az éjféli dátumváltásé nem [4].

**Kényszerített leállítás.** Android 15-től a rendszer kiszürkíti a widgeteket, amíg az appot újra meg nem nyitják [5]. Megkerülni nem lehet;
a súgóban érdemes megemlíteni.

**Világos és sötét.** A widget a telefon témáját követi, mint a mostaniak, nem az appban választottat. Színerőforrásokkal magától vált.
Android 8–9-en jellemzően világos. A jelzés sosem csak szín: túllépésnél ikon és szöveg is van.

**Magyar és angol.** Minden szöveg a két `strings.xml`-ben; a rajzolás az app választott nyelvét használja, a mostani widget módján
(`getContextForLanguage`). A számnál a `MoneyFormatter`, a „nap” szónál többes számú erőforrás kell. Az angol szöveg hosszát külön nézni kell.

**Android 8-tól.** A legkisebb méretet a leíró régi (dp) és új (cella) mezője is megadja. A több méret egyszerre küldése csak
Android 12-től van [6], ezért a mostani mód marad: a kapott szélesség és magasság alapján döntjük el, mi látszik. Android 12 alatt a beállító
ablak kihelyezéskor mindig megnyílik; fölötte kihagyható, ilyenkor az első keretek jelennek meg, összeg nélkül.

**Különleges állapotok.**

| Állapot | Mit mutat |
|---|---|
| Nincs keret, kedvenc vagy esedékes tétel | egy mondat és a teendő („Keret megadása”), illetve „Nincs esedékes tétel” |
| Törölt vagy archivált kategória | a sor eltűnik; ha egy sem marad, az üres állapot |
| Hiányzó árfolyam | „legfeljebb 18 400 Ft” és „nem minden kiadás számít bele” |
| Betöltés, hiba, adattörlés közben | semleges „Koppints a megnyitáshoz”, sosem 0 Ft |

**Nagy betűméret.** A szöveg a telefon beállításával nő. A sorok számát a magasságból és a betűméretből számoljuk. Először az ikon,
aztán a „maradt” szó marad el; a kategória neve rövidülhet, az összeg nem vágódhat el. A sor teljes felülete koppintható, legalább 48 dp magas.

## Megnyílási animáció

**Elkészült (2026.12.30.):** az A változat és az „Animáció nélküli mód” kapcsoló (`QuickMotion.kt`). Emulátoron, Android 17-en, kiadási builddel
kipróbálva; valódi telefonon és régebbi Androidon még nem.

**Előtte** (Android 17-es emulátor, a 2.3.0-val egyező gyorsrögzítés-kód, fejlesztői build, képernyőfelvétel):

| | Mi látszik | Miért |
|---|---|---|
| Megnyitás | A gomb felvillan, egy ideig semmi, aztán a sötétítés és a lap **egyetlen képkockán** ugrik be (5 megnyitásból 5-ször) | A rendszer egy még üres, átlátszó ablakot animál; a tartalom csak az adatok betöltése után rajzolódik ki |
| Bezárás | Az egész ablak kb. 0,2 mp alatt lecsúszik, a **sötétítés is**, éles vízszintes éllel | A sötétítés az ablak része, ezért együtt mozog a lappal |

A várakozás futó appnál is kb. 1 mp volt, az első indításnál több. Ez emulátor és lassabb, fejlesztői build, a valódi telefon gyorsabb lehet: ott kell megmérni.
Saját animáció a kódban nincs, ezért más Androidon vagy gyártónál más is látszhat.

| Változat | Megnyitás | Bezárás | Munka | Vélemény |
|---|---|---|---|---|
| **A: felúszó lap** (alap) | rögtön sötétedik (150 ms), a lap alulról beúszik (280 ms) | a lap lecsúszik, a sötétítés elhalványul (200 ms) | kicsi | **Ezt választottuk.** Ugyanaz widgetről és hosszú nyomásból, és a várakozást is elfedi |
| B: a gombból nyílik ki | a widget gombja nő a lappá (340 ms) | visszazsugorodik | nagy | Látványos, de a gomb helye nem mindig ismert (hosszú nyomás, elforgatás), és napi többszöri használatnál lassúbbnak hat |
| **C: áttűnés** (animáció nélküli mód) | rövid áttűnés, semmi nem mozog (150 ms) | áttűnés (120 ms) | kicsi | **Beállításban választható** |

**Döntés (2026.12.30.):** alapból az A változat, és legyen egy „Animáció nélküli mód” kapcsoló, amely a C-re vált.

**A kapcsoló** ([világos](../design/widget-otletek/light/14-animacio-kapcsolo.png), [sötét](../design/widget-otletek/dark/14-animacio-kapcsolo.png)):
- **Helye:** Beállítások → Gyors rögzítés, új „Megjelenés” szakasz. Alapból kikapcsolva.
- **Szövege:** „Animáció nélküli mód”, alatta „Csúszás helyett rövid áttűnéssel nyílik az ablak”. Angolul: „No-motion mode”, „The window fades in instead of sliding”.
- **Mire hat:** a gyors rögzítés és a widgetbeállítás ablakára, nyitáskor, záráskor, a „Mentve” kártyánál és a PIN-lapnál is. Az app többi
  oldalváltására nem; ha oda is kell, a kapcsoló a fő Beállítások oldalra kerüljön.
- **Vissza-gesztus:** ebben a módban a lap nem követi az ujjat, elengedéskor áttűnéssel zárul.
- **Ha a telefonon ki vannak kapcsolva az animációk,** az ablak a kapcsolótól függetlenül azonnal, áttűnés nélkül jelenik meg.
- **Tárolás:** a többi beállítással együtt (`SettingsRepository`), és az app mentésébe is bekerül, mint a téma. A régi mentésekből hiányzik,
  ilyenkor kikapcsolt. Az ablak már az első képkocka előtt ismerje az értékét, különben rossz animációval indulna.

**Szabályok (ahol más nincs írva, mindkét módra):**
- A sötétítés ne várja meg az adatokat: ez jelzi, hogy a koppintás megérkezett. A lap akkor úszik be, amikor kész.
- A kezdőképernyő a gombtól **nagyítva** nyitja az ablakot, és ezt az app nem tudja kikapcsolni. Amíg tart, semmit nem rajzolunk, különben a
  sötétítésnek látszana a széle. A végét a rendszer jelzi (`onEnterAnimationComplete`); ha nem, 0,4 mp után mindenképp indulunk.
- Az animáció ne tartson fel: a billentyűk már beúszás közben is működjenek, a mentés pedig ne várjon a bezárásra.
- A rendszer saját ablakanimációját ki kell kapcsolni ennél az ablaknál, különben a kettő egyszerre futna.
- Forgatáskor, témaváltáskor és a már nyitott ablakra érkező újabb koppintásnál ne játszódjon le újra.
- Mentés után az űrlap simán menjen össze a „Mentve” kártyává, ne ugorjon.
- **Vissza-gesztus az A-nál:** a lap kövesse az ujjat, elengedve záruljon vagy ugorjon vissza (`PredictiveBackHandler` [9]).
- **Zárolt app:** a sötétítés jön, majd a PIN-lap ugyanígy úszik be; feloldás után a tartalom áttűnik.
- A telefonon kikapcsolt animációt valódi beállítással is ki kell próbálni.
- A widget beállító ablaka ugyanezt az alapot (`QuickScrim`, `QuickSheet`) használja, így ugyanazt az animációt kapja.

**A teljes appot nyitó widgetek** (Árfolyam, Esedékes tételek, a Keretek fejléce): itt a rendszer animációja a jó. Android 12-től a widgetből
nyílhat ki az app, ha a widget legfelső elemének azonosítója `@android:id/background`; régebbi rendszeren ennek nincs hatása [10]. A kis
ablakot nyitó gombokra ezt ne tegyük: ott a teljes képernyős, átlátszó ablak nőne ki a gombból, nem a lap.

**Hátra van:** a várakozást valódi telefonon, kiadási builddel megmérni; ha ott is érezhető, az indulást is gyorsítani kell. A Keretek widget
sorai és a Kedvencek gombjai is ezt az ablakot nyitják, ugyanezzel az animációval.

## Technika: maradjon a mostani megoldás

| | RemoteViews (mostani) | Glance |
|---|---|---|
| Android 8 | jó | jó (API 23-tól) [7] |
| Új függőség | nincs | `glance-appwidget`, stabil: 1.2.0 (2026. augusztus) [7] |
| Közös felület az appal | nincs | az sincs: a Glance saját elemeket használ, a Compose UI-val nem keverhető [8] |
| Előny | bevált, tesztjei vannak, teljes kontroll | tömörebb kód, kényelmesebb listák és méretek |
| Hátrány | bőbeszédű XML | második rendszer a kész widgetek mellett |

A Glance is RemoteViews-t készít [8], tehát új képességet nem adna. A tervezett widgeteken legfeljebb négy rögzített sor van, görgetés
nincs. **Akkor érdemes újra elővenni, ha** görgethető lista vagy sokféle elrendezés kell. Ekkor se keverjük widgetenként, hanem mindet vigyük át.

Amire figyelni kell:
- **Ikonok:** a 42 választható ikon Compose-kép (`CategoryBadge.kt`), ezt a RemoteViews nem tudja közvetlenül megjeleníteni. Javaslat: kis képpé
  rajzolni; a betűs jelölésnél ugyanígy. Ezt érdemes legelőször kipróbálni.
- **Sáv színe:** régi Androidon a sáv nem színezhető át futás közben, ezért három kész sáv kell (rendben, közeleg, túllépve), amelyből egy látszik.
- **Közös alap:** a `QuickWidget` és a `WidgetAccounts` ma típusra és gombra épül. Az adatos widget külön osztály legyen, a frissítés,
  a visszaállítás és a törlés kezelése közös.

## Első lépés részletesen

1. Próba: egy kategóriaikon képként widgeten, Android 8-on és újon, világosban és sötétben.
2. Tiszta Kotlin rész: mi látszik adott méretnél, betűméretnél és elrejtésnél. Külön tesztelhető.
3. Kis és nagy Keretek widget, beállító ablak (kategóriák, „Összegek mutatása”), PIN-szabály.
4. Koppintás: gyors rögzítés kiválasztott kategóriával.
5. Hónapváltás, különleges állapotok, magyar és angol szöveg, előnézet, Beállítások oldal.
6. Tesztek: elrejtett összeg nincs a widget adataiban sem; zárolt appnál nem kapcsolható be; hónapváltás; képernyőképek világos, sötét és
   nagy betűs változatban. Telefonon: gyártói kezdőképernyő, régi Android, éjszaka kint hagyott widget.

A Keretekhez az adatbázis nem változik, új engedély és új könyvtár nem kell. Telefonos próba még nem volt, csak emulátoros (Android 17).

## Források

1. [Widgets on lock screen: FAQ](https://android-developers.googleblog.com/2025/03/widgets-on-lock-screen-faq.html) (2025. márciusi bejegyzés; az, hogy melyik gyártó és telefon kínálja, eltérhet)
2. [AppWidgetProviderInfo](https://developer.android.com/reference/android/appwidget/AppWidgetProviderInfo)
3. [Widgetek frissítése](https://developer.android.com/develop/ui/views/appwidgets/advanced)
4. [Leíróból is figyelhető rendszerüzenetek](https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions)
5. [Android 15: változások minden appnál](https://developer.android.com/about/versions/15/behavior-changes-all)
6. [Rugalmas widgetméretek](https://developer.android.com/develop/ui/views/appwidgets/layouts)
7. [Glance kiadások](https://developer.android.com/jetpack/androidx/releases/glance)
8. [Glance áttekintés](https://developer.android.com/develop/ui/compose/glance)
9. [Prediktív vissza-gesztus Compose-ban](https://developer.android.com/develop/ui/compose/system/predictive-back)
10. [Simább átmenet widgetből](https://developer.android.com/develop/ui/views/appwidgets/enhance)
