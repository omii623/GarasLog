# Maestro felületi tesztek (prototípus)

Végigkattintós felületi tesztek a [Maestro](https://github.com/mobile-dev-inc/Maestro) nyílt forrású
(Apache-2.0) eszközzel. A flow-k a valódi appot vezérlik emulátoron vagy telefonon: koppintanak,
gépelnek, újraindítják az appot, és a képernyőn látható eredményt ellenőrzik.

## Mappák

| Út | Mi van benne |
|---|---|
| `config.yaml` | munkaterület-beállítás: a `flows/` mappa összes flow-ja fut |
| `flows/` | önálló tesztek (mind tiszta adatbázissal indul, `clearState: true`) |
| `common/` | segéd-flow-k (`runFlow`): tiszta indítás, kiadás felvétele paraméterekkel |

## Szelektorok

A flow-k elsősorban `id:` alapján keresnek. Ezek a Compose `testTag`-ek
(`app/src/main/java/io/github/omii623/garaslog/ui/TestTags.kt`): a `CashApp` gyökerében bekapcsolt
`testTagsAsResourceId` miatt resource-id-ként látszanak, így a teszt **nyelvtől független**
(az emulátor angol, a telefon magyar nyelvű is lehet).

Feliratra (`text:`) csak az adatokat keressük: a kezdő számlák és kategóriák nevét
(`DefaultData`, pl. „Bankszámla (HUF)”, „Élelmiszer”), mert ezek nyelvtől függetlenül magyarok.
A lenyíló listák (`DropdownMenu`) külön ablakban (popup) jelennek meg, ahová a `testTagsAsResourceId`
nem ér el: ott is a feliratot használjuk.

Ha egy `testTag`-et átnevezel, a flow-kat is igazítsd.

## Helyi futtatás Windowson (WSL nélkül)

1. Java 17+ kell: az Android Studio JBR-je megfelel (ha a `JAVA_HOME` már be van állítva, az első sor elhagyható).
2. Töltsd le a `maestro.zip`-et a hivatalos GitHub kiadásból
   (`https://github.com/mobile-dev-inc/Maestro/releases`), ellenőrizd a `checksums_sha256.txt` alapján,
   és csomagold ki úgy, hogy a `%USERPROFILE%\.maestro\bin\maestro.bat` létezzen.
3. Indíts egy emulátort (vagy csatlakoztass telefont USB-hibakereséssel), és telepítsd a debug buildet.

```powershell
$env:JAVA_HOME = "<Android Studio mappája>\jbr"   # pl. C:\Program Files\Android\Android Studio\jbr
$env:MAESTRO_CLI_NO_ANALYTICS = "1"
.\gradlew :app:installDebug
& "$env:USERPROFILE\.maestro\bin\maestro.bat" test .maestro
```

Egyetlen flow: `& "$env:USERPROFILE\.maestro\bin\maestro.bat" test .maestro/flows/01_kiadas_felvetele.yaml`.
Hibakereséshez a `& "$env:USERPROFILE\.maestro\bin\maestro.bat" studio` böngészőben mutatja a képernyő elemeit
és azonosítóit. (Ha a `%USERPROFILE%\.maestro\bin` mappát a PATH-hoz adod, elég a `maestro`.)

Figyelem: a `clearState` **törli az app adatait** a készüléken. Saját telefonon, valódi adatokkal ne futtasd.

Mért idő (Medium_Phone emulátor, API 37, Windows): a 3 flow kb. 1,5 perc.

## CI (javaslat, még nincs bekötve)

Ingyenes, Maestro Cloud nélkül: a meglévő `instrumented` job emulátorán, a műszeres tesztek után,
csak az API 34-es futásban. Vázlat a `.github/workflows/ci.yml` `instrumented` jobjába:

```yaml
      - name: Maestro CLI (rögzített verzió, checksum-ellenőrzéssel)
        if: matrix.api-level == 34
        env:
          MAESTRO_VERSION: cli-2.14.0
        run: |
          curl -fsSL -o maestro.zip "https://github.com/mobile-dev-inc/Maestro/releases/download/$MAESTRO_VERSION/maestro.zip"
          curl -fsSL -o maestro.sha256 "https://github.com/mobile-dev-inc/Maestro/releases/download/$MAESTRO_VERSION/checksums_sha256.txt"
          sha256sum -c maestro.sha256
          unzip -q maestro.zip -d "$HOME"
          echo "$HOME/maestro/bin" >> "$GITHUB_PATH"

      # A connectedDebugAndroidTest-tel közös emulátorindításban (script), hogy ne kelljen újra bootolni:
      #   script: |
      #     ./gradlew :app:connectedDebugAndroidTest
      #     ./gradlew :app:installDebug
      #     if [ "${{ matrix.api-level }}" = "34" ]; then maestro test .maestro --format junit --output build/maestro/report.xml --test-output-dir build/maestro; fi
      # env: MAESTRO_CLI_NO_ANALYTICS: 1
```

A `build/maestro/` mappát (JUnit jelentés, hibánál képernyőképek) a tesztjelentéssel együtt érdemes feltölteni.
