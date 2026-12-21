# PIN-kódos és biometrikus belépés – terv

Állapot: tervezet, a felhasználó még nem hagyta jóvá. Alap: `origin/develop` @ 1ab179b.

Mockupok: [light/](light/), [dark/](dark/), áttekintő lapok: [osszes-light.png](osszes-light.png) és [osszes-dark.png](osszes-dark.png).
Forrás: `gen_mockups.py` SVG-t ír, a `render.sh` a FigCraft CLI-vel `.figcraft` és PNG fájlt készít belőle.

## 1. Kiindulási állapot

- **Beállítások:** `SettingsScreen.kt` szakaszokra bontva (`Section` + `SwitchRow` / `DropdownRow` / `LinkRow` a `SettingsRows.kt`-ban). A szakaszok: MEGJELENÉS, PÉNZNEM, ÉRTESÍTÉSEK, FUNKCIÓK, ADATOK. Biztonsági beállítás még nincs.
- **Tárolás:** `SettingsRepository`, egyetlen Preferences DataStore (`settings`). A `snapshot()`/`restore()` bekerül a JSON-mentésbe, a `settings.preferences_pb` pedig az Auto Backupba (`backup_rules.xml`, `data_extraction_rules.xml`) is.
- **Összegek elrejtése:** a beállításban megadott alapérték (`hideAmountsDefault`) mellett van egy futás közbeni felülírás (a főoldali szem ikon). Az új indításkor a `MainActivity.onCreate` visszaállítja az alapértéket. Ez **adatvédelmi függöny a válla fölött néző ellen**, nem hozzáférés-védelem.
- **MainActivity:** `AppCompatActivity` (a nyelvváltás miatt), `enableEdgeToEdge`, egyetlen `setContent { CashAppTheme { CashApp() } }`. Nincs `FLAG_SECURE`, és életciklus-figyelés sincs.
- **Navigáció:** egyetlen `NavHost` (`CashNavHost.kt`), string route-okkal. Az értesítésre koppintva a Ismétlődő oldal nyílik meg.
- **Függőségek:** a `androidx.biometric` és a `security-crypto` még nincs a projektben. minSdk 26, targetSdk 37.

## 2. Döntések (javaslat)

### 2.1 PIN tárolása
- **4–8 számjegy.** A beíráskor nincs „OK” gomb: amint a beírt jegyek száma eléri a tárolt PIN hosszát, az app ellenőriz. Ezért a PIN hossza nem titok, cserébe gyorsabb a feloldás. A beállításkor van „Tovább” gomb, mert ott a hossz még nem ismert.
- **Hash:** `PBKDF2WithHmacSHA256` (API 26-tól van a platformon, külön függőség nem kell), 16 bájtos véletlen só, és nagyjából 200–300 ms-ra kalibrált iterációszám. Az iterációszámot is eltároljuk, hogy később emelni lehessen.
- **Kulcs a Keystore-ban (pepper):** a PBKDF2 eredményét még egy `HmacSHA256` kulccsal is átvezetjük. Ez a kulcs az Android Keystore-ban van, nem exportálható, és ahol lehet, StrongBox védi. Indoklás: egy 4 jegyű PIN-nek csak 10⁴ változata van, így a kiszivárgott hash-t a sóval és a lassítással együtt is másodpercek alatt fel lehetne törni. A Keystore-kulcs nélkül viszont a fájl magában használhatatlan.
- A pepper-kulcs **nem kér felhasználói hitelesítést** (`setUserAuthenticationRequired(false)`). Ha kérne, a telefon képernyőzárának kikapcsolása vagy egy új ujjlenyomat felvétele törölné, és ezzel a PIN ellenőrizhetetlenné válna. Ha a kulcs mégis elvész (gyári visszaállítás nélküli Keystore-hiba, ritka gyártói hiba), a PIN nem ellenőrizhető: ilyenkor az app az elfelejtett PIN útját kínálja fel (2.3).
- Összehasonlítás állandó idő alatt (`MessageDigest.isEqual`).
- **Argon2 helyett PBKDF2:** az Argon2 natív könyvtárat igényelne (pl. argon2kt), több ABI-val és nagyobb APK-val. A Keystore-pepper mellett ez nem adna érdemi védelmet.
- **Hely:** külön DataStore (`security`), ez kerül bele: `pinHash`, `salt`, `iterations`, `pinLength`, `failedAttempts`, `lockoutUntil`, `biometricEnabled`, `autoLockTimeout`, `scrambledKeypad`. Ez a fájl **nem kerül** az Auto Backupba és az eszközök közötti átvitelbe: a mostani szabályok csak a felsorolt fájlokat mentik (include-lista), így a `security` fájl magától kimarad, de egy megjegyzés rögzíti, hogy szándékosan. A JSON-mentésbe sem kerül bele (lásd 2.8).

### 2.2 Hibás próbálkozások
- 5 hibás PIN után 30 s várakozás. Utána minden további hiba duplázza a várakozást (1 perc, 2 perc, …), legfeljebb 15 percig. Sikeres feloldáskor a számláló nullázódik.
- A számláló és a várakozás vége tartósan tárolódik, így az app újraindítása nem nullázza őket. A számláló **az ellenőrzés előtt** nő, a siker után nullázódik. Így az sem kerüli meg a limitet, aki a hibás próbálkozás pillanatában kilövi az appot.
- A várakozás végét kétféleképpen tároljuk: faliórában (`currentTimeMillis`), valamint `elapsedRealtime` + rendszerindítás-számláló (`Settings.Global.BOOT_COUNT`, API 24+) párosként. Ugyanazon a rendszerindításon belül az `elapsedRealtime` dönt, így az óra visszaállítása nem rövidíti a várakozást. Újraindítás után az `elapsedRealtime` nullázódik, ezért ilyenkor a várakozás teljes hosszában újraindul.
- **Az adatokat nem töröljük** sok hibás próbálkozás után sem: az adatok csak a telefonon vannak, egy gyerek a telefonnal így mindent eltüntethetne.
- A várakozás alatt a billentyűzet le van tiltva. A biometria közben is használható, mert a rendszer saját zárolással védi a biometrikus próbálkozásokat (mockup: 06). A sikeres biometrikus feloldás is nullázza a számlálót.

### 2.3 Elfelejtett PIN
- **Javaslat:** ha a telefonon be van állítva képernyőzár, azzal (minta, PIN vagy jelszó) lehet új PIN-t beállítani, és az adatok megmaradnak (mockup: 08). API 30-tól ez a `BiometricPrompt` + `DEVICE_CREDENTIAL`, API 26–29-en a `KeyguardManager.createConfirmDeviceCredentialIntent`.
- Ha nincs képernyőzár: „Összes adat törlése” (a meglévő, kétlépéses megerősítéssel), majd a legutóbbi JSON-mentés visszaállítása. A törlés a zárat is kikapcsolja. Ehhez a mostani törlés (`SettingsRepository.clear()` + adatbázis) kiegészül: a `security` DataStore is ürül, és a Keystore-kulcsok (pepper, biometria) is törlődnek.
- Következmény: aki ismeri a telefon képernyőzárát, az appba is bejut. Ez szándékos: az app zára a telefon kölcsönadása és a kíváncsi szemek ellen véd, nem a telefon gazdája ellen. → **nyitott kérdés (K1)**.

### 2.4 Biometria
- `androidx.biometric:biometric` (stabil), `BiometricPrompt`.
- **`BIOMETRIC_STRONG` + `CryptoObject`:** a feloldáshoz egy Keystore-beli AES-kulcs kell, amelynek a beállításai `setUserAuthenticationRequired(true)` és `setInvalidatedByBiometricEnrollment(true)`. Ha valaki új ujjlenyomatot vagy arcot vesz fel a telefonon, a kulcs érvénytelenné válik (`KeyPermanentlyInvalidatedException`). Ugyanez történik, ha a telefonról lekerül a képernyőzár. Ilyenkor a biometria kikapcsol, az app egyszer PIN-t kér, és figyelmeztet: „Új ujjlenyomatot adtak a telefonhoz, ezért a biometrikus feloldást újra be kell kapcsolnod.”
- A **WEAK** (sok telefon kamerás arcfelismerése) azért nem javasolt, mert ott nincs `CryptoObject` és nincs jelzés a felvett biometria változásáról. → **nyitott kérdés (K2)**.
- A biometria csak akkor kapcsolható be, ha már van PIN, mert a PIN a tartalék. A prompt negatív gombja: „PIN-kód használata” (mockup: 07).
- Ha nincs hardver, vagy nincs felvett biometria (`BiometricManager.canAuthenticate(BIOMETRIC_STRONG)` ≠ `SUCCESS`), a kapcsoló letiltva jelenik meg, magyarázó szöveggel („Nincs beállítva ujjlenyomat a telefonon”). A NONE_ENROLLED esetben egy gomb a rendszer beállításaihoz visz (`ACTION_BIOMETRIC_ENROLL`, API 30+).
- A zárolóképernyő megjelenésekor a biometrikus ablak magától feljön, ha be van kapcsolva. A billentyűzet ujjlenyomat-gombjával újra megnyitható.
- Az eszköz-PIN nem tartalék a feloldáshoz, csak az elfelejtett PIN visszaállításához (2.3). Így a két út elkülönül.

### 2.5 Mikor zároljon
- **Hidegindításkor** mindig. Ide tartozik az is, ha a rendszer a háttérben leállította a folyamatot (process death), és a felhasználó a legutóbbi appokból tér vissza: ilyenkor a `savedInstanceState` visszaállítja a képernyőt, de a zár megjelenik.
- **Háttérből visszatéréskor** a beállított idő után: *Azonnal / 1 perc / 5 perc* (alapértelmezés: 1 perc). A háttérbe kerülés idejét a `ProcessLifecycleOwner` `onStop`-ja jegyzi fel (`elapsedRealtime`), az `onStart` pedig összeveti. A `ProcessLifecycleOwner` kb. 700 ms késéssel jelzi az `onStop`-ot. Az „Azonnal” beállítás ezért gyakorlatilag „<1 másodperc” lesz, ami elfogadható. Forgatás és nyelvváltás nem zárol, mert ezek az Activityt hozzák újra létre, a folyamat életciklusát nem.
- Képernyő kikapcsolása → `onStop` → ugyanaz a szabály.
- Rendszerablakok (fájlválasztó a mentéshez, biometrikus prompt, engedélykérés) idejére egy „rövid kivétel” jelző szól, hogy ne zároljon vissza azonnal.
- **Hol jelenik meg a zár:** nem navigációs célpont, hanem a `CashApp` fölötti teljes képernyős réteg. Így a mögötte lévő back stack (például egy félig kitöltött űrlap) megmarad, és az értesítésből érkező navigáció a feloldás után folytatódik. Amíg zárolva van, a mögötte lévő tartalom nem is kompozícionálódik (nem kerül az akadálymentesítési fába). A Vissza gomb a zárolóképernyőn `moveTaskToBack(true)`.
- Az állapot egy alkalmazás-szintű `AppLockManager`-ben van, az `AppContainer` hozza létre: `StateFlow<LockState>` (Unlocked / Locked / LockedOut(until)).

### 2.6 Képernyőképek: engedve (döntés)
- **A képernyőkép és a képernyőfelvétel engedett marad:** nincs `FLAG_SECURE`, és nincs erre szolgáló kapcsoló sem. (A felhasználó döntése, 2026-12-21.)
- Bekapcsolt zár mellett API 33+ esetén `setRecentsScreenshotEnabled(false)`: a legutóbbi appok nézetben nem látszik a tartalom, de a képernyőkép ettől még működik. API 26–32-n a legutóbbi appok nézet a tartalmat mutatja; ez elfogadott korlát.
- Előny: a Maestro-flow-k és a kézi képernyőképek változatlanul működnek.

### 2.7 Viszony az összegek elrejtéséhez
- A két funkció független. Az elrejtés a nyitott app előtt véd (válla fölött), a zár a megnyitás ellen.
- Feloldás után az elrejtés az eddigi szabály szerint működik. Javaslat: a háttérből visszatérő zároláskor az ideiglenes (szem ikonos) felülírás is nullázódjon, mintha új indítás volna. → **nyitott kérdés (K4)**.
- A beállítások között a két sor külön szakaszban marad (az elrejtés a MEGJELENÉS alatt, a zár a BIZTONSÁG alatt).

### 2.8 Mentés, Auto Backup, titkosítás
- A `security` DataStore kimarad mindenféle mentésből. A Keystore-kulcsok úgysem kerülnek át másik eszközre, így egy átvitt hash ott használhatatlan lenne, és a PIN kizárná a felhasználót.
- **Visszaállítás után** (új telefon, JSON import) a zár kikapcsolt állapotban indul. Ha a mentett beállításokban az áll, hogy a zár be volt kapcsolva (csak egy bool, a PIN nélkül), az első indításkor egy kártya felajánlja a PIN beállítását. → **nyitott kérdés (K5)**.
- **Fontos korlát:** a zár a felületet védi, nem a fájlokat. A Room adatbázis titkosítatlan, és az Auto Backup a Google-fiókba menti (ott a Google titkosítja, és ha a telefonon van képernyőzár, végpontok közötti titkosítással). A JSON/CSV export is titkosítatlan.
- **Adatbázis-titkosítás (SQLCipher):** külön feladat legyen, nem ennek a része. Indok: plusz natív függőség (~4–7 MB), migrálás a meglévő adatbázisról, és a kulcskezelés (Keystore-ban tárolt kulcs → Auto Backupból visszaállítva olvashatatlan lenne). A zár ehhez nem előfeltétel, és ugyanez fordítva is igaz. → **nyitott kérdés (K6)**: ezt is meg kell oldani, vagy az Auto Backup kikapcsolhatósága (egy beállítással) elég?

### 2.9 minSdk 26 korlátai
| Funkció | API | Mit jelent nálunk |
|---|---|---|
| PBKDF2WithHmacSHA256 | 26+ | rendben |
| Keystore HMAC/AES kulcs, `setInvalidatedByBiometricEnrollment` | 24+ | rendben |
| StrongBox | 28+ | csak ha van; különben TEE |
| BiometricPrompt (rendszer) | 28+ | 26–27-en az androidx a FingerprintManagerre esik vissza: csak ujjlenyomat, régi stílusú ablak |
| `DEVICE_CREDENTIAL` a BiometricPromptban (önállóan / STRONG-gal) | 30+ | 26–29-en a `KeyguardManager` intentje kell az elfelejtett PIN-hez |
| `ACTION_BIOMETRIC_ENROLL` | 30+ | régebbin a rendszer biztonsági beállításait nyitjuk meg |
| `setRecentsScreenshotEnabled` | 33+ | régebbin a legutóbbi appok nézet a tartalmat mutatja (FLAG_SECURE nincs, lásd 2.6) |

### 2.10 Kevert számbillentyűzet (döntés: beállítási pont)
- Új kapcsoló a BIZTONSÁG szakaszban: **Kevert számbillentyűzet** („A számjegyek minden alkalommal máshol”). Alapból ki van kapcsolva, és csak bekapcsolt zárnál látszik.
- Bekapcsolva a 0–9 gombok sorrendje `SecureRandom`-mal keveredik, valahányszor a billentyűzet megjelenik, és minden hibás próbálkozás után is. Beírás közben, jegyenként nem keveredik, mert úgy szinte használhatatlan lenne. A biometria és a törlés gomb a helyén marad, a betűk (ABC…) eltűnnek (mockup: 10).
- Minden PIN-bekérésre érvényes: a zárolóképernyőre, az újrahitelesítésre (2.11), a PIN módosítására és kikapcsolására, valamint az új PIN megadására.
- Tesztelhetőség: a keverő egy `Random`-ot kap paraméterként, így a Roborazzi-kép determinisztikus. A gombok `testTag`-je a számjegyhez kötött (`pin_key_7`), nem a pozícióhoz, ezért a Maestro-flow-k a kevert elrendezést is kezelik.

### 2.11 Újrahitelesítés érzékeny műveletek előtt (döntés)
- Bekapcsolt zár mellett az app akkor is PIN-t vagy biometriát kér, ha éppen fel van oldva:
  - a **JSON mentés** és a **CSV export** előtt;
  - az **„Összes adat törlése”** előtt, a meglévő kétlépéses megerősítés előtt.
- Ez egy teljes képernyős „Megerősítés” oldal (mockup: 11): ugyanaz a `PinPad` és biometria, mint a zárolóképernyőn. A felső sáv nyila megszakítja a műveletet. Elfelejtett PIN link itt nincs.
- A hibás próbálkozások **ugyanabba a számlálóba** mennek, mint a zárolóképernyőn (2.2), így ezen az úton sem lehet korlátlanul próbálgatni. A várakozás itt is érvényes.
- Minden művelethez külön kell megerősítés, türelmi idő nincs. (Egymás után két export két megerősítést kér.)
- Kikapcsolt zárnál nincs PIN, tehát nincs mit kérni: a művelet úgy fut, mint ma → **nyitott kérdés (K10)**.
- A **visszaállítás mentésből** szintén minden adatot lecserél → **nyitott kérdés (K8)**: kérjen-e ott is megerősítést.

### 2.12 Titkosított export és import (döntés)
- A JSON mentés előtt egy párbeszédablak kér jelszót, kétszer (mockup: 12). Van egy **„Jelszó nélkül (nem titkosított)”** jelölőnégyzet is: bejelölve a mezők letiltódnak, és egy narancs figyelmeztetés jelenik meg (mockup: 13). Alapértelmezés: titkosított. Az app a választást nem jegyzi meg, minden mentésnél újra kérdez → **nyitott kérdés (K11)**.
- A titkosítás **független a zártól**: kikapcsolt zárnál is működik.
- **Jelszó:** legalább 8 karakter, felső korlát nincs, láthatóvá tehető (szem ikon). Az app sehol nem tárolja: `CharArray`-ként kezeli, és használat után kinullázza. Elfelejtett jelszó esetén a mentés nem állítható vissza; ezt a párbeszédablak ki is mondja.
- **Kriptográfia:** csak platformszolgáltatás, külön függőség nélkül.
  - kulcs: `PBKDF2WithHmacSHA256`, 16 bájtos véletlen só, 600 000 iteráció (OWASP-ajánlás), 256 bit;
  - titkosítás: `AES/GCM/NoPadding`, 12 bájtos véletlen IV, 128 bites hitelesítő tag;
  - a JSON-t titkosítás előtt `Deflater`-rel tömörítjük, így a titkosított fájl kisebb lesz a mostaninál.
- **Fájlformátum:** továbbra is JSON és `.json` kiterjesztés, de egy borítékban:
  `{"app":"GarasLog","format":2,"enc":{"kdf":"PBKDF2WithHmacSHA256","iter":600000,"salt":"…","cipher":"AES-256-GCM","iv":"…","zip":"deflate"},"data":"…base64…"}`.
  A fejléc (app, format, enc) az AES-GCM hitelesített adata (AAD), így módosítani sem lehet észrevétlenül. A `format: 2` miatt egy régebbi app „ismeretlen mentésformátum” hibát ad rá, nem „sérült” hibát. Az iterációszám a fájlban van, így később emelhető.
- **Import:** az app a fájl beolvasása után nézi meg, van-e `enc` mező.
  - ha nincs: a mostani út, a régi és a jelszó nélküli mentések változatlanul visszaállíthatók;
  - ha van: egy jelszókérő párbeszédablak jelenik meg (mockup: 14). Hibás jelszó esetén a GCM-ellenőrzés elbukik, és a hibaüzenet „Hibás jelszó, vagy a fájl sérült.” (a kettő nem különböztethető meg). Az újrapróbálkozás nincs korlátozva, mert a fájl úgyis offline is próbálgatható; ezt az erős jelszó és a 600 000 iteráció ellensúlyozza.
  - Siker után a mostani megerősítő ablak („Visszaállítás? …”) következik, az összesítővel.
- A kulcsszármaztatás régi telefonon 1–3 másodperc is lehet: `Dispatchers.Default`-on fut, közben a „Folyamatban…” jelzés látszik.
- **CSV export:** a CSV-t táblázatkezelőben nyitják meg, egy saját formátumú titkosítás ezt használhatatlanná tenné → **nyitott kérdés (K9)**. Javaslat: jelszó megadása esetén AES-256-tal titkosított ZIP-be kerül (`zip4j`, Apache-2.0, tisztán Java), jelszó nélkül pedig marad a mai sima CSV. Az AES-ZIP 7-Zip/WinRAR-ral nyílik, a Windows beépített tömörítője viszont nem kezeli.
- Az Android Auto Backupot ez nem érinti (az továbbra is a nyers adatbázist menti, lásd 2.8 és K6).

### 2.13 Alternatívák, amelyeket elvetettem
- **Csak a telefon képernyőzára (DEVICE_CREDENTIAL) saját PIN nélkül:** a legegyszerűbb, és nem kell titkot tárolni. Csakhogy 26–29-en kényelmetlen, és a feladat külön app-PIN-t kér. Későbbi opció lehet: „Feloldás a telefon zárával”.
- **EncryptedSharedPreferences (security-crypto):** elavult, a Jetpack már nem javasolja. A saját Keystore-HMAC egyszerűbb.
- **Navigációs célpontként megvalósított zár:** a back stack elveszne, és a mélylinkeket is külön kellene kezelni.

## 3. Felület

### Beállítások → új „BIZTONSÁG” szakasz (mockup: 01)
A MEGJELENÉS után, a PÉNZNEM előtt. Külön képernyő azért nem kell, mert öt sor elfér, és így minden egy helyen van.
1. **Alkalmazászár** – kapcsoló, alcím: „PIN-kód indításkor és visszatéréskor”. Bekapcsoláskor megnyílik a PIN beállítása. Kikapcsoláskor az app előbb a jelenlegi PIN-t kéri (vagy biometriát), majd megerősítést.
2. **PIN-kód módosítása** › – jelenlegi PIN → új → megerősítés (3 lépés, mockup: 09).
3. **Feloldás biometriával** – kapcsoló, alcím: „Ujjlenyomat vagy arc”. Ha nem elérhető: letiltva, és az alcím megmondja, miért. Bekapcsoláskor egy biometrikus prompt bizonyítja, hogy működik.
4. **Automatikus zárolás** – legördülő: Azonnal / 1 perc / 5 perc.
5. **Kevert számbillentyűzet** – kapcsoló, alapból ki (2.10).

A 2–5. sor csak bekapcsolt zárnál jelenik meg (kikapcsolt zárnál a szakasz egyetlen sor).

### PIN beállítása (mockup: 02, 03)
- Teljes képernyős útvonal (`pin_setup?mode=create|change|disable`), felső sávval és lépésjelzővel.
- 1. lépés: új PIN, a „Tovább” 4 jegy alatt tiltva. 2. lépés: ismétlés. Ha nem egyezik: piros pöttyök, rezgés, és „A két PIN-kód nem egyezik. Kezdd újra.”, majd vissza az 1. lépésre.
- Gyenge PIN (1111, 1234, 0000 és hasonlók): figyelmeztetés, de nem tiltás → **nyitott kérdés (K3)**.
- Saját számbillentyűzet (nem a rendszeré): ugyanaz a komponens, mint a zárolóképernyőn. Nincs gépelési előzmény, és a jegyek nem látszanak.

### Zárolóképernyő (mockup: 04–08)
- Lakat, „GarasLog”, „Add meg a PIN-kódot”, annyi pötty, amennyi jegyből a PIN áll, alatta billentyűzet. Bal alul a biometria gomb (ha be van kapcsolva), jobb alul a törlés. Legalul: „Elfelejtetted a PIN-kódot?”.
- **Hibás PIN** (05): piros pöttyök és rezgés, „Hibás PIN-kód. Még N próbálkozás.”, ez 3 hiba után jelenik meg.
- **Várakozás** (06): narancs doboz visszaszámlálással, a billentyűzet halvány és letiltott, a biometria gomb aktív.
- **Biometria** (07): a rendszer ablaka, negatív gombja „PIN-kód használata”.
- **Elfelejtett PIN** (08): párbeszédablak, „Képernyőzár” gombbal. Ha nincs képernyőzár, a szöveg a törlést és a visszaállítást ajánlja, gombja „Adatok törlése…” (a meglévő kétlépéses megerősítéssel).
- **Kevert billentyűzet** (10): a számjegyek véletlen sorrendben, a betűk nélkül.
- Akadálymentesítés: a pöttyök `contentDescription`-je „2 / 4 számjegy megadva”, a billentyűk min. 64 dp-sek, a hibák `liveRegion`-nel olvasódnak fel.

### Megerősítés, titkosított export és import (mockup: 11–14)
- **Megerősítés** (11): „← Megerősítés”, „Add meg a PIN-kódot”, alatta a művelet neve („A mentés fájlba írásához szükséges”), billentyűzet biometria gombbal.
- **Mentés titkosítása** (12): „Jelszó” és „Jelszó újra” mező, jelölőnégyzet, „Legalább 8 karakter. Ha elfelejted, a mentés nem állítható vissza.”, valamint „Mégse” / „Mentés…”. A „Mentés…” nyitja meg a fájlválasztót, és csak akkor aktív, ha a két jelszó egyezik és elég hosszú.
- **Jelszó nélkül** (13): a mezők letiltva, alattuk narancs figyelmeztetés: „A fájlt bárki elolvashatja, aki hozzáfér (pl. felhő, e-mail).”
- **Titkosított mentés megnyitása** (14): a fájl neve, a jelszómező és hiba esetén a hibaszöveg, valamint „Mégse” / „Megnyitás”.
- Sorrend exportnál: megerősítés (ha be van kapcsolva a zár) → jelszó-párbeszédablak → fájlválasztó → titkosítás és írás.

## 4. Megvalósítás kis PR-ekben

1. **Biztonsági alapréteg** (UI nélkül): `PinHasher` (PBKDF2 + Keystore-HMAC egy `PepperProvider` interfész mögött), `SecurityRepository` (külön DataStore), `LockoutPolicy` (tiszta Kotlin, injektált órával), a backup-szabályok frissítése (a `security` kizárása). Unit tesztek.
2. **AppLockManager + zárolóképernyő PIN-nel:** életciklus-figyelés (`lifecycle-process`), `LockScreen` composable és `PinPad` komponens, réteg a `CashApp` fölött, Vissza = háttérbe. Roborazzi-képek az állapotokról (alap, hiba, várakozás; világos és sötét).
3. **Beállítások – BIZTONSÁG szakasz + PIN beállítása/módosítása/kikapcsolása:** `pin_setup` útvonal, `SettingsViewModel` bővítése, szövegek (`values`, `values-en`). Roborazzi a beállítások képernyőről.
4. **Biometria:** `androidx.biometric` függőség, `BiometricAuthenticator` interfész (valós + hamis), CryptoObject-kulcs, a felvett biometria változásának kezelése, a kapcsoló letiltott állapotai.
5. **Automatikus zárolás időkorlátja** (beállítássor) és a legutóbbi appok nézet elrejtése API 33+ esetén.
6. **Elfelejtett PIN:** visszaállítás a telefon képernyőzárával (API 30+ / KeyguardManager), illetve a „törlés és visszaállítás” út.
7. **Kevert számbillentyűzet:** beállítássor és a `PinPad` keverése (injektált `Random`), Roborazzi kevert és normál állapotban.
8. **Újrahitelesítés:** `ReauthGate` (a zárral közös számlálóval), a „Megerősítés” oldal, bekötve a JSON-mentés, a CSV export és az „Összes adat törlése” elé.
9. **Titkosított export/import:** `BackupCrypto` (PBKDF2 + AES-GCM + deflate, tiszta Kotlin/JCA), borítékformátum (`format: 2`), jelszó-párbeszédablakok, import-felismerés. **A zártól független, ezért akár elsőként is mehet.** A CSV-ZIP a K9 döntésétől függően külön PR.
10. *(Opcionális)* Visszaállítás utáni kártya („A mentésben a zár be volt kapcsolva – beállítod?”), README-frissítés (adatvédelmi rész).

Minden PR-nek zöld CI-vel (ktlint, detekt, lint, Roborazzi, Kover) kell átmennie. A szövegek magyarul és angolul is elkészülnek.

## 5. Tesztelési terv

- **Unit (JVM):**
  - `PinHasher`: ugyanazzal a sóval determinisztikus, más sóval más eredményt ad, és tárolt iterációszámmal is ellenőriz;
  - `LockoutPolicy`: a határok (4/5/6. hiba), duplázás és plafon, visszaállított óra, nullázás;
  - `AppLockManager`: hamis órával és életciklussal az „Azonnal / 1 / 5 perc” szabály, forgatás, rendszerablak-kivétel;
  - `SecurityRepository`: a DataStore-t ideiglenes fájllal teszteljük.
- **Robolectric:** a Keystore nem fut JVM-en, ezért a `PepperProvider` hamis változata kerül be. A valós Keystore-osztályt műszeres teszt fedi le.
- **Műszeres teszt (emulátoron):** valós Keystore-HMAC és CryptoObject-kulcs; ujjlenyomat szimulálása: `adb -e emu finger touch 1`.
- **Compose UI tesztek:**
  - `PinPad`: a beírás, a törlés és a pöttyök száma;
  - `LockScreen`: a hibás PIN, majd a várakozás és a visszaszámlálás `mainClock`-kal;
  - beállítás → megerősítés → nem egyezik.
- **`BackupCrypto` (JVM unit):**
  - oda-vissza titkosítás;
  - hibás jelszó → hiba;
  - módosított fejléc (AAD) vagy `data` → hiba;
  - a fájlban tárolt iterációszám érvényesül;
  - a jelszó-`CharArray` használat után nullázva.
- **Mentés-regresszió:** egy titkosított tesztfájl (fixture) ismert tesztjelszóval, valamint egy régi, sima mentés. Mindkettőnek vissza kell állnia.
- **Újrahitelesítés:** a hibás próbálkozás a közös számlálót növeli; megszakításkor nem fut le a művelet; kikapcsolt zárnál nincs megerősítés.
- **Kevert billentyűzet:** rögzített `Random` mellett determinisztikus; mind a 10 jegy pontosan egyszer szerepel; hibás PIN után újrakeveredik.
- **Roborazzi:** a mockupok 14 állapota világos és sötét témában.
- **Maestro:** zár be → app újraindítás → PIN → főoldal. A biometriát a Maestro nem tudja, az kézi és műszeres teszt.
- **Kézi ellenőrzőlista:** API 26 (FingerprintManager-ág), API 29 (KeyguardManager), API 33+ (recents), új ujjlenyomat felvétele bekapcsolt biometria mellett, a telefon képernyőzárának kikapcsolása, óra visszaállítása várakozás közben, újraindítás várakozás közben, az app kilövése hibás PIN után (a számláló nem nullázódhat), háttérben leállított folyamat (`adb shell am kill`) → visszatérés, értesítésre koppintás zárolt állapotban, „Összes adat törlése” után a zár és a kulcsok eltűnése.

## 6. Nyitott kérdések

- **K1 – Elfelejtett PIN:** visszaállítható legyen a telefon képernyőzárával (javaslat), vagy szigorúbb legyen, és csak a törlés + mentés-visszaállítás működjön?
- **K2 – Biometria szintje:** csak `BIOMETRIC_STRONG` (javaslat, a felvett biometria változását észleli), vagy `WEAK` is (több telefonon működne az arcfelismerés)?
- **K3 – PIN hossza és erőssége:** 4–8 jegy, a gyenge PIN-ekre csak figyelmeztetés (javaslat)? Vagy fix 6 jegy?
- **K4 – Összegek elrejtése:** a háttérből visszatérő zároláskor nullázódjon a szem ikonnal váltott állapot (javaslat: igen)?
- **K5 – Visszaállítás után:** ajánlja fel az app a PIN beállítását, ha a mentés szerint be volt kapcsolva a zár (javaslat: igen, egy kártyával)?
- **K6 – Adatbázis-titkosítás / Auto Backup:** külön feladat legyen (javaslat), és kerüljön-e a beállításokba egy „Google-fiókba mentés” kapcsoló?
- **K7 – Alapértelmezett időkorlát:** 1 perc (javaslat) vagy azonnal?
- **K8 – Visszaállítás mentésből:** kérjen-e megerősítést (PIN/biometria) az import is, hiszen minden adatot lecserél (javaslat: igen)?
- **K9 – CSV jelszóval:** titkosított ZIP (`zip4j`, javaslat), vagy a CSV maradjon mindig sima, figyelmeztetéssel?
- **K10 – Megerősítés kikapcsolt zárnál:** ilyenkor ne kérjen semmit (javaslat), vagy kérje a telefon képernyőzárát, ha van?
- **K11 – Export alapértelmezése:** minden alkalommal titkosított legyen az alapérték (javaslat), vagy az app jegyezze meg a legutóbbi választást?

### Megvalósítási alapértékek (2026-12-21)
A felhasználó elindította a megvalósítást, mielőtt a K-kérdésekre válaszolt volna. Ezért a K1–K8, a K10 és a K11 a fenti javaslatok szerint készül; ezek később módosíthatók. A **K9-es CSV-ZIP elmarad**, amíg nincs döntés róla, mert új függőséget hozna: a CSV addig sima marad, de az export előtt van megerősítés.

## 7. Bevett gyakorlatok más appoknál – tájékoztatásul

Kutatás: 2026-12-21. A 3. és a 6. pont a felhasználó döntése alapján bekerült a tervbe (2.11, 2.10), a többi nem része a tervnek. Ha valamelyik kell, külön döntés kell róla.

1. **Az Android saját App Lock funkciója (Android 17 QPR3, várhatóan 2027 Q1):** bármely app zárolható a telefon biometriájával vagy képernyőzárával. Régebbi Androidra nem kerül vissza, és az appnak nem kell hozzá semmit tennie. A saját zárunk ettől még kell, mert minSdk 26. Az app leírásában viszont meg lehetne említeni.
2. **Kötelező, alapból bekapcsolt zár** (pl. Monzo: nem is kapcsolható ki). Nálunk a zár választható marad.
3. **Újrahitelesítés érzékeny műveletek előtt:** PIN vagy biometria kell az export, a mentés, az „Összes adat törlése” és a zár kikapcsolása előtt, akkor is, ha az app éppen fel van oldva. → **Beépítve** (2.11): az exportnál és az adattörlésnél.
4. **Újraindítás után csak PIN, biometria nem** (pl. Bitwarden: „Lock with master password on restart”, alapból be): hidegindításkor a biometria nem elég.
5. **Kijelentkezés vagy törlés sok hibás próbálkozás után** (pl. Bitwarden: 5 hibás PIN után kijelentkeztet). Nálunk szándékosan nincs törlés (2.2), mert az adatok csak a telefonon vannak.
6. **Véletlen sorrendű (kevert) billentyűzet** a PIN-hez: a válla fölött néző és a kijelzőn maradó ujjnyomok ellen (pl. GrapheneOS, egyes AppLock appok). → **Beépítve** (2.10), beállítási pontként.
7. **Képernyőkép tiltása a zárral együtt** (pl. a YNAB Androidon a zár bekapcsolásakor letiltja). Nálunk a döntés: engedett (2.6).
8. **Értesítések tartalmának elrejtése a lezárt telefonon** (`VISIBILITY_PRIVATE` + `setPublicVersion`). Nálunk az értesítés csak a darabszámot írja ki, összeget nem, így most nem sürgős.
9. **Biometria kriptográfiai kötéssel és kifejezett megerősítéssel** (OWASP MASTG-BEST-0036 / 0038): a `CryptoObject` benne van a tervben (2.4). A `setConfirmationRequired(true)` (a passzív arcfelismerés után is kell egy koppintás) nincs benne.
10. **A feloldás egy kulcsot nyisson ki, ne csak egy jelzőt állítson át** (OWASP MASVS-AUTH elv): a legerősebb változatban a PIN vagy a biometria az adatbázis titkosítókulcsát oldja fel. Ez a K6-os kérdéssel (SQLCipher) függ össze.
11. **Hamis vagy kényszer-PIN** (más PIN más, „üres” nézetet nyit): jelszókezelőkből és kriptotárcákból ismert minta. Pénzügyi naplóknál forrással nem találtam rá.
12. **Zárolás előtérbeli tétlenség után is** (nem csak háttérből visszatéréskor), illetve egy „Zárolás most” gomb. Ezt is csak ötletként írom ide, forrással nem ellenőriztem.

Források:
- [OWASP MASTG – Local Authentication](https://github.com/OWASP/owasp-mastg/blob/v1.5.0/Document/0x05f-Testing-Local-Authentication.md)
- [MASWE-0044](https://mas.owasp.org/MASWE/MASVS-AUTH/MASWE-0044/)
- [Bitwarden – Unlock with PIN](https://bitwarden.com/help/unlock-with-pin.md), [Bitwarden – Client App Settings](https://bitwarden.com/help/app-settings/)
- [Monzo App Lock FAQ](https://monzo.com/help/account-security/AppLockFAQS)
- [YNAB App Lock](https://support.ynab.com/en_us/how-to-enable-and-disable-touch-id-face-id-and-app-lock-SyjrFNtR5.md)
- [Daylio PIN/ujjlenyomat](https://daylio.helpscoutdocs.com/article/44-using-pin-code-or-fingerprint)
- [Android 17 App Lock – Privacy Guides](https://www.privacyguides.org/news/2026/08/18/android-will-allow-you-to-lock-any-app-behind-your-fingerprint-or-pin/), [régebbi Androidra nem jön – Android Authority](https://androidauthority.com/android-native-app-lock-older-versions-3737530)
- [Kevert PIN-billentyűzet – GrapheneOS fórum](https://discuss.grapheneos.org/d/28258-is-there-a-way-to-make-android-device-lock-use-scrambled-pin-layout-setting)
