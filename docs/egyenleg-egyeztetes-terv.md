# Egyenleg egyeztetése – terv

Állapot: elkészült a `claude/egyenleg-egyeztetes-f17d5d` ágon, 2026-12-26. Alap: `origin/develop` (fe8f506, tartalma azonos a 2.1.0-val).

**A cél:** ha egy számla eltér a tényleges pénztől, a felhasználó csak annyit írjon be, mennyi van rajta valójában. A különbséget az app számolja ki, és segít rendezni.

Látványtervek: [`design/egyenleg-egyeztetes/`](../design/egyenleg-egyeztetes/) – [világos](../design/egyenleg-egyeztetes/osszes-light.png), [sötét](../design/egyenleg-egyeztetes/osszes-dark.png).

## 1. Az ajánlás röviden

1. A számla oldalán egy **„Egyenleg egyeztetése”** gomb van.
2. A felhasználó beírja a tényleges összeget. Az app azonnal mutatja: nyilvántartva 84 300 Ft, valójában 71 850 Ft, eltérés −12 450 Ft.
3. Két lehetőség van:
   - **Rögzítés korrekcióként:** egy koppintás, és kész.
   - **Megadom, mire ment el:** egy vagy több kategorizált tétel. Az app közben mutatja, mennyi maradt megmagyarázatlan; a maradékból korrekció lesz.
4. Utána a számla egyezik, és a művelet visszavonható.

**A szabály egy mondatban:** minden rendezett eltérés rendes kiadás vagy bevétel, és beleszámít a hónapba; ami megmagyarázatlan marad, az **korrekció** néven, kategória nélkül kerül be.

## 2. Mi van most az appban?

| Terület | Jelenlegi működés | Mit jelent ez itt? |
|---|---|---|
| Egyenleg | Nincs tárolva. SQL számolja: kezdő egyenleg + bevételek − kiadások − kimenő + bejövő váltások (`AccountDao.ACCOUNT_BALANCE_SQL`). | Az eltérést valódi tétellel kell rendezni; nincs átírható „egyenleg” mező. |
| Jövőbeli tételek | A képlet nem szűr dátumra: a jövő heti tétel már ma benne van az egyenlegben. | Egyeztetéshez külön, **adott napig** számolt egyenleg kell. |
| Kezdő egyenleg | Van (`accounts.initialBalanceMinor`), és bármikor átírható. | Ma ez az egyetlen kerülőút, de fejben kell hozzá számolni, és nyomtalanul átírja a múltat. |
| Tranzakció-űrlap | Az összeg mindig pozitív, az előjelet a típus adja. Kategória kötelező. | Kategória nélküli tételt is be tud tölteni, de menteni csak kategóriával enged. A korrekció így itt is kategóriát kaphat. |
| Havi összesítés, kimutatások | Csak az `INCOME` és `EXPENSE` típust összegzik. | A korrekció ilyen típusú tétel, így magától beleszámít. |
| Keretek | Csak kategóriás kiadást számolnak. | A korrekció kategória nélkül nem érinti őket. |
| Azonos pénznemű átvezetés | Váltásként rögzíthető két saját számla között. | Az elfelejtett készpénzfelvétel valójában átvezetés, nem kiadás (4. pont). |
| Ismétlődő tételek | Jóváhagyásig nem módosítják az egyenleget. | Egy jóvá nem hagyott tétel gyakori oka lehet az eltérésnek. |
| Hitelek | A magánkölcsön és a banki hitel nem számla, külön hátralékuk van. A banki hitelnél már megadható a bank szerinti hátralék. | Az egyeztetés csak számlákra vonatkozik. Hitelkártya mínuszos számlaként egyeztethető. |

## 3. Ötletek és döntések

### 3.1 Honnan induljon?

![Belépési változatok](../design/egyenleg-egyeztetes/valtozat-belepes-light.png)

| Hely | Előny | Hátrány | Döntés |
|---|---|---|---|
| **A) Gomb a számla oldalán** | Ott van, ahol az eltérés feltűnik; a felirat magyarázza magát. | A főoldalról 4 koppintás (Továbbiak → Számlák → számla → gomb). | **Ajánlott, 1. lépés** |
| **B) Gomb a főoldal egyenleg-kártyáján** | Egy koppintás; egyből az összes számla listája nyílik. | Csak a több számlás listával együtt van értelme. | **Ajánlott, 2. lépés** |
| C) Csak ikon a fejlécben | Nem foglal helyet. | A mérleg ikont kevesen értik elsőre. | Nem |
| D) Gomb a Számlák listán | A több számlás folyamat természetes helye. | Mélyen van. | 2. lépés, a főoldali gomb mellett |
| E) Külön pont a Továbbiak menüben | Könnyű megépíteni. | Hosszabbítja a menüt, és nem ott van, ahol a pénz látszik. | Nem |

### 3.2 A tényleges összeg beírása

![Beírási változatok](../design/egyenleg-egyeztetes/valtozat-beiras-light.png)

- **A) Teljes képernyő (ajánlott):** ugyanúgy működik, mint a többi űrlap, és elfér rajta a dátum, a figyelmeztetés és a két gomb.
- B) Felugró lap: gyorsabbnak hat, de a billentyűzet mellett kis telefonon és nagy betűméretnél szűk.

A képernyő visszaírja a beírt összeget megformázva is. Ez azért hasznos, mert EUR-nál a „12.500” ma 12,50 €-t jelent, és így az elírás azonnal kiderül.

### 3.3 Mi legyen a különbséggel?

![Rendezési változatok](../design/egyenleg-egyeztetes/valtozat-rendezes-light.png)

| Megoldás | Előny | Hátrány | Döntés |
|---|---|---|---|
| Kezdő egyenleg csendes átírása | Nem kell új adat. | Nyomtalan, és a múltbeli egyenleget is elrontja. | Nem |
| Egy korrekciós tétel | Egy koppintás. | Nem derül ki, mire ment a pénz. | **Igen, ez a gyors út** |
| Egy kategorizált tétel | Pontos kimutatás. | Kategóriát kell választani. | **Igen** |
| Felosztás több tételre, maradékkal | Annyit ad meg a felhasználó, amennyire emlékszik. | Több lépés. | **Igen** |

Az utolsó kettő **egyetlen képernyő**: a „Megadom, mire ment el” egyből a tétel-lapot nyitja, a teljes hiánnyal kitöltve.
- *Egy kiadás volt:* kategória → Hozzáadás → Rögzítés.
- *Több volt:* az összeg átírható, a maradék látszik, és jöhet a következő tétel.

A „B) Előbb választás” változat egy plusz lépést tenne mindenki elé, ezért nem javaslom.

Részletek:
- A tétel lehet **kiadás, bevétel vagy átvezetés** is (például elfelejtett 15 000 Ft kiadás és 2 550 Ft bevétel).
- Ha a tételek túllépik az eltérést, a maradék előjelet vált. Ez nem hiba, ellenkező irányú korrekció lesz belőle.
- A tételnek **saját dátuma** lehet, legfeljebb az egyeztetés napja. Így a november végi kiadás novemberbe kerül.
- A korrekció később is rendezhető: rákoppintva ugyanez a képernyő nyílik meg („Megadom, mi volt”), vagy törölhető.

### 3.4 Beleszámítson-e a korrekció a havi kiadásba?

**Eldöntve (2026-12-26): igen, beleszámít.** A hiány kiadás, a többlet bevétel lesz, kategória nélkül.

- **Havi összesítés, Tranzakciók lap:** benne van.
- **Kimutatások:** a kategóriák között saját „Korrekció” szeletként látszik.
- **Keretek:** nem érinti őket, mert azok kategóriához tartoznak. Ha a korrekció később kategóriát kap, onnantól a keretbe is beleszámít.

Ennek két következménye van:

1. **Elfelejtett készpénzfelvétel.** Ha 20 000 Ft-ot vettél ki, és nem írtad be, a bankszámlán 20 000 Ft kiadás, a készpénznél 20 000 Ft bevétel jelenne meg. A havi egyenleg jó marad, de a kiadás és a bevétel is hamisan nagyobb lesz. Ezért a tétel-lapon a Kiadás és a Bevétel mellett **Átvezetés** is választható: megadod a másik számlát, és nem számít egyikbe sem. Ez az első változatba kerül.
2. **Téves kezdő egyenleg.** Új számlánál ezt továbbra is a számla szerkesztőjében érdemes javítani, nem korrekcióval.

### 3.5 Egy vagy több számla

- **Egy számla:** az 1–3. pont folyamata.
- **Több számla (nyaralás után):** egy lista az összes aktív számlával, mindegyik mellett egy beviteli mező. Amit a felhasználó üresen hagy, annak az egyenlege változatlan: tétel nem készül hozzá, de egyeztetettnek számít. A második lépésben az összes eltérés látszik, és **mind egyszerre ugyanabba a kategóriába tehető**, például Nyaralás. Számlánként ettől el lehet térni.
- Elvetett változat: számláról számlára léptető varázsló. Öt számlánál öt képernyő lenne, és nincs áttekintés.

A pénznemek nem keverednek: minden számla a saját pénznemében rendeződik, közös végösszeg nincs.

### 3.6 Befejezés, visszavonás

![Befejezési változatok](../design/egyenleg-egyeztetes/valtozat-befejezes-light.png)

- **A) Rövid üzenet a számla oldalán, „Visszavonás” gombbal (ajánlott):** nincs plusz koppintás, és rögtön látszik az új egyenleg.
- B) Külön záró képernyő: látványosabb, de minden alkalommal el kell koppintani.

A visszavonás az egyeztetést és az összes hozzá tartozó tételt egyszerre törli. Az üzenet eltűnése után a tételek egyenként törölhetők.

### 3.7 Dátum, előzmény, emlékeztető, címletszámláló

- **Dátum:** alapból ma, korábbi nap választható, jövőbeli nem. Ha van későbbi egyeztetés a számlán, figyelmeztetés jelenik meg (több számlánál az eltérő számla sorában), mert az akkori egyezés is eltolódik.
- **Előzmény:** az adat az első naptól gyűlik, de elsőre csak az „Utoljára egyeztetve: nov. 30.” látszik. A teljes lista későbbre marad.
- **Emlékeztető:** későbbre, és csak kérésre bekapcsolható havi értesítésként. Addig az „Utoljára egyeztetve” sor elég.
- **Címletszámláló:** későbbre ([vázlat](../design/egyenleg-egyeztetes/light/12-kesobb-cimletszamlalo.png)). Készpénznél kényelmes, de pénznemenként címletlista kell hozzá.

## 4. Szélső esetek

| Eset | Viselkedés |
|---|---|
| Nincs eltérés | Zöld „Pontosan egyezik”. Nem készül tétel, csak az egyeztetés ténye és dátuma marad meg. |
| Üres mező és 0 | A 0 érvényes (üres a pénztárca), az üres nem az. `AmountParser.parseSignedAmount` az üreset 0-nak veszi, ezért az ürességet előbb külön kell vizsgálni. |
| Negatív egyenleg | Beírható. Nem minden számbillentyűzeten van mínusz, ezért az összeg mellett „±” gomb van. |
| Pénznemek | Minden számítás Long minor unitban, a számla tizedeseivel. HUF/RSD: 0, EUR/USD: 2. Túl sok tizedes: hiba a mező alatt. Kivonás `Math.subtractExact`-tel. |
| Más pénznemű tétel a felosztásban | Az első változatban a tétel a számla pénznemében megy. |
| Jövőbeli tételek | Az egyeztetés napja utániak nem számítanak bele; ezt külön sor jelzi. A számla oldalán lévő egyenleg ezeket továbbra is tartalmazza, ezért ilyenkor eltérhet a beírt összegtől. |
| Jóváhagyásra váró ismétlődő tétel | Sárga jelzés visz a jóváhagyáshoz. Így nem lesz ugyanaz a kiadás kétszer könyvelve. |
| Elfelejtett készpénzfelvétel | A tétel-lapon „Átvezetés” választható, így nem lesz belőle hamis kiadás és bevétel (3.4). |
| Összegek elrejtése | A nyilvántartott összeg és az eltérés csillagozott, a beírt összeg látszik. A szem ikon csak ezen a képernyőn mutatja meg őket. |
| Archivált számla | Nem egyeztethető, a gomb nem látszik. |
| Hitelek | Nem számlák, nem jelennek meg. |
| Az egyenleg közben megváltozik | Mentéskor az app ugyanabban az adatbázis-tranzakcióban újraszámolja. Ha eltér a mutatottól, nem ment, hanem frissít és szól. |
| Dupla koppintás | Mentés közben a gomb tiltott, mint a tranzakció-űrlapon. |

## 5. Ütemezés

**1. lépés – egy számla**
- gomb a számla oldalán, „Utoljára egyeztetve” sor;
- beírás élő eltéréssel, dátum, „±” gomb, jelzések (jövőbeli, jóváhagyásra váró);
- korrekció, kategorizálás, átvezetés, felosztás maradékkal;
- visszavonás, korrekció utólagos rendezése;
- „Korrekció” felirat a tranzakciólistán, a CSV-ben és a kimutatásban.

**2. lépés – több számla**
- lista minden aktív számlával, közös kategória az eltérésekhez;
- belépés a főoldalról és a Számlák listáról.

**Eldöntve (2026-12-26):** mindkét lépés ugyanabba a kiadásba (2.2.0) kerül, mert a nyaralás utáni összegzés a 2. lépéssel lesz igazán gyors. Az adatmodell közös, a 2. lépéshez nem kell újabb migráció.

**Későbbre:** előzménylista, havi emlékeztető, címletszámláló, átvezetés automatikus felismerése két számla között, más pénznemű tétel a felosztásban.

## 6. Műszaki terv

### 6.1 Adatmodell: DB v5 → v6, migráció kell

**Új tranzakciótípus nem kell.** A korrekció `EXPENSE` vagy `INCOME` tétel, `categoryId = NULL` és kitöltött `balanceCheckId` értékkel. Az egyenleg képlete és a havi összesítés így változtatás nélkül helyesen számol vele.

Korrekció az a tétel, amelyre igaz: `balanceCheckId IS NOT NULL AND categoryId IS NULL AND type IN ('INCOME', 'EXPENSE')`. Amint kategóriát kap, magától rendes tétel lesz.

Új tábla és oszlop:

```sql
CREATE TABLE balance_checks (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  accountId INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  date INTEGER NOT NULL,           -- az egyeztetés napja
  expectedMinor INTEGER NOT NULL,  -- nyilvántartott egyenleg aznap
  actualMinor INTEGER NOT NULL,    -- a beírt összeg
  createdAt INTEGER NOT NULL
);
-- index: accountId
ALTER TABLE transactions ADD COLUMN balanceCheckId INTEGER DEFAULT NULL
  REFERENCES balance_checks(id) ON DELETE SET NULL;
-- index: balanceCheckId
```

A végleges SQL-nek szó szerint egyeznie kell a Room által generált `6.json` sémával.

A `CASCADE` oka, hogy egy tétel nélküli, csak „egyezik” jelzésű számla továbbra is törölhető legyen. Ha egy ilyen számla pénzneme megváltozik, az egyeztetéseit törölni kell, mert az összegeik értelmüket vesztik.

Az átvezetés a meglévő váltás (`EXCHANGE` + `exchange_details`, 1-es árfolyam) `balanceCheckId`-val. Az első változatban csak azonos pénznemű számlák között.

### 6.2 Számítás

- `ACCOUNT_BALANCE_SQL` nem változik.
- Új `AccountDao.balanceAsOf(accountId, date)`: ugyanaz a képlet `date <= :date` szűréssel. A bejövő váltásnál a dátum a hozzá tartozó `transactions` soré, ezért ott join kell.
- Új `domain/reconcile/ReconcileCalculator.kt` (Android nélkül):
  - `difference = actual − expected`
  - `remaining = difference − Σ(tételek előjeles hatása a számlára)`; bevétel és bejövő átvezetés plusz, kiadás és kimenő átvezetés mínusz
  - negatív maradék: kiadás, pozitív: bevétel, 0: nincs korrekció.

### 6.3 Érintett fájlok

| Rész | Fájlok (`app/src/main/java/io/github/omii623/garaslog/` alatt) | Változás |
|---|---|---|
| Séma | `data/local/entity/Entities.kt`, `data/local/CashDatabase.kt`, `app/schemas/…/6.json` | `BalanceCheckEntity`, `balanceCheckId`, `MIGRATION_5_6` |
| Lekérdezések | `data/local/dao/AccountDao.kt`, `TransactionDao.kt`, **új** `BalanceCheckDao.kt` | adott napi egyenleg, utolsó egyeztetés; a listaelemben `balanceCheckId`; a kimutatás csoportosításában külön korrekció-csoport |
| Üzleti logika | **új** `data/repository/ReconcileRepository.kt`, **új** `domain/reconcile/` | `save`, `undo`, `resolveAdjustment` – mind egy-egy DB-tranzakció |
| Szerkesztés | `TransactionDao.updateIncomeOrExpenseKeepingMeta` | a `balanceCheckId` maradjon meg; különben egy szerkesztés leválasztja a tételt |
| Új képernyők | **új** `ui/reconcile/`: `ReconcileScreen`, `ReconcileSettleScreen`, `ReconcileItemSheet`, `ReconcileViewModel`; 2. lépés: `ReconcileAllScreen`, `ReconcileAllViewModel` | a `CategoryGrid`, `SubcategoryChips`, `DateField` újrahasznosítva |
| Belépés | `ui/account/AccountDetailScreen.kt` + ViewModel; 2. lépés: `AccountsScreen.kt`, `ui/home/HomeScreen.kt` + ViewModel | gomb, „Utoljára egyeztetve”, üzenet visszavonással |
| Navigáció | `ui/navigation/Routes.kt`, `CashNavHost.kt`, `ui/AppViewModelProvider.kt`, `di/AppContainer.kt` | új útvonalak. `Routes.openRow` a korrekciót a rendező képernyőre viszi, nem a tranzakció-űrlapra. |
| Listák | `ui/components/TransactionRow.kt`, `TransactionRowMapper.kt` | mérleg ikon és „Korrekció” cím a „Kategória nélkül” helyett |
| Kimutatás | `domain/report/ReportCalculator.kt`, `ui/reports/*` | `ADJUSTMENT_GROUP_ID = -3`, „Korrekció” szelet |
| Dátum | `ui/components/DateField.kt` | opcionális legkésőbbi nap |
| Mentés, CSV | `data/backup/BackupManager.kt`, `CsvExport.kt` | lásd 6.4 |

### 6.4 Mentés és visszaállítás

- **A fájlformátum nem változik** (`format: 1` sima, `format: 2` jelszavas), csak a `dbVersion` lesz 6.
- `BackupManager.TABLES`: a `balance_checks` az `accounts` után, a `transactions` elé kerül.
- **Régi mentés új appban:** visszaállítható. A hiányzó táblát a kód üresnek veszi, a hiányzó `balanceCheckId` NULL lesz. Ezért kell az oszlopnak null értékűnek lennie.
- **Új mentés 2.1.0-ban:** a meglévő ellenőrzés érthető „újabb verzió” hibával elutasítja. A verzióemelés ezért mindenképp kell: nélküle a régi app csendben elhagyná az egyeztetéseket.
- CSV: a típus marad „Kiadás” vagy „Bevétel”, a kategória oszlopban „Korrekció” áll.
- „Összes adat törlése”: nincs teendő, a `clearAllTables()` az új táblát is üríti.

### 6.5 Feliratok

Az appnak két nyelve van: magyar (`values`) és angol (`values-en`). Mindkettő kell.

| Kulcs | Magyar | Angol |
|---|---|---|
| `chk_action` | Egyenleg egyeztetése | Check balance |
| `chk_title` | Egyeztetés | Balance check |
| `chk_last` | Utoljára egyeztetve: %1$s | Last checked: %1$s |
| `chk_today` | Ma egyeztetve | Checked today |
| `chk_question` | Mennyi van rajta valójában? | How much is really there? |
| `chk_recorded` / `chk_actual` | Nyilvántartva / Valójában | Recorded / Actual |
| `chk_difference` | Eltérés | Difference |
| `chk_less` / `chk_more` | Ennyivel kevesebb van / Ennyivel több van | This much less / This much more |
| `chk_match` / `chk_match_hint` | Pontosan egyezik / Nem kerül be új tétel, csak feljegyezzük, hogy ma egyeztettél. | Exact match / Nothing is added, we just note that you checked today. |
| `chk_match_save` | Kész, egyezik | Done, it matches |
| `chk_save_adjustment` | Rögzítés korrekcióként | Save as adjustment |
| `chk_adjustment_hint` | A korrekció beleszámít a havi kiadásba (többletnél: bevételbe) | The adjustment counts towards monthly spending (surplus: income) |
| `chk_explain_less` / `chk_explain_more` / `chk_explain` | Megadom, mire ment el / Megadom, honnan jött / Megadom, mi volt | Say where it went / Say where it came from / Say what it was |
| `chk_remaining` | Még megmagyarázatlan | Still unexplained |
| `chk_add_item` | Tétel hozzáadása | Add item |
| `chk_rest_hint` | A maradék korrekcióként kerül be. Később is megadhatod, mi volt. | The rest is saved as an adjustment. You can explain it later. |
| `chk_done` / `chk_undo` | Rendben, a számla egyezik. / Visszavonás | All set, the account matches. / Undo |
| `chk_undo_failed` / `chk_undo_retry` | Nem sikerült visszavonni. / Újra | Could not undo. / Retry |
| `tx_adjustment` | Korrekció | Adjustment |
| `chk_pending` (plurals) | %1$d tétel jóváhagyásra vár ezen a számlán | %1$d item(s) awaiting approval on this account |
| `chk_future` (plurals) | %1$d jövőbeli tétel nem számít bele | %1$d future item(s) not included |
| `chk_later_check` | Van későbbi egyeztetés is (%1$s). Az akkori egyenleg is elmozdul. | There is a later check (%1$s). That balance will shift too. |
| `chk_changed` | Az egyenleg közben megváltozott. Nézd át újra. | The balance has changed. Please review it. |
| `chk_hidden` | Az összegek el vannak rejtve. A szem ikonnal csak ezen a képernyőn jelennek meg. | Amounts are hidden. The eye icon shows them on this screen only. |
| `chk_transfer` | Átvezetés | Transfer |
| `chk_all_title` / `chk_all_hint` | Számlák egyeztetése / Csak azt írd be, amelyik eltér. Az üresen hagyott változatlan. | Check accounts / Only fill in the ones that differ. Blank means unchanged. |
| `chk_all_same` / `chk_all_save` | Mindet ugyanoda? / Mind rögzítése | Same for all? / Save all |

### 6.6 Tesztek

- **Unit – `ReconcileCalculator`:** hiány, többlet, nulla, negatív egyenleg, vegyes tételek, túllépés és előjelváltás, 0 és 2 tizedes, túlcsordulás.
- **DAO:** adott napi egyenleg jövőbeli tétellel és bejövő váltással; a korrekció benne van a havi összegben és a kimutatás saját csoportjában, a keretekben nincs; az átvezetés egyikben sem.
- **Repository:** mentés után az adott napi egyenleg pontosan a beírt összeg; visszavonás után minden az eredeti; közben változó egyenlegnél nincs mentés; utólagos rendezésnél az egyenleg nem mozdul.
- **Migráció:** 5 → 6 és a teljes 1 → 6 lánc.
- **Mentés:** a két meglévő fixture változatlanul visszaáll; oda-vissza mentés egyeztetéssel; `dbVersion: 6` elutasítása 5-ös maximumnál. A 2.1.0-s mentésből új fixture készül.
- **ViewModel:** üres és 0 megkülönböztetése, „±” gomb, rejtett mód, dupla mentés, jövőbeli dátum tiltása.
- **Roborazzi:** a fő képernyők világos és sötét témában, plusz nagy betűméret.
- **Maestro:** számla → egyeztetés → korrekció → visszavonás.

### 6.7 Lépések

Egy PR, több logikus commit:
1. séma v6, migráció, adott napi egyenleg, mentés és CSV, tesztekkel;
2. `ReconcileCalculator` és `ReconcileRepository`, tesztekkel;
3. korrekció megjelenítése a listákban és a kimutatásban;
4. egy számla képernyői, belépés a számla oldaláról, visszavonás;
5. több számlás lista, főoldali belépés;
6. képernyőkép- és Maestro-tesztek, README.

Legnagyobb kockázat az 1. pont, mert a meglévő adatokat és a mentéseket érinti. Ezért külön commit, és előbb a tesztjei készülnek el.

## 7. Döntések (2026-12-26)

1. ~~Beleszámítson-e a korrekció a havi kiadásba?~~ **Eldöntve: igen** (3.4).
2. ~~Az első kiadásban benne legyen-e a több számlás lista a főoldali gombbal?~~ **Eldöntve: igen** (5. pont).
