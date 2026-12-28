plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.kover)
    alias(libs.plugins.detekt)
}

/** Elérhető-e a git a PATH-on (ha nincs, el sem indítjuk: az indítási hibát a configuration cache sem tűri). */
val gitAvailable: Boolean = providers.environmentVariable("PATH").getOrElse("")
    .split(File.pathSeparator)
    .map { it.trim().trim('"') } // Windowson a PATH elemei idézőjelben is lehetnek
    .filter { it.isNotBlank() }
    .any { dir -> File(dir, "git").isFile || File(dir, "git.exe").isFile }

/** Egy git parancs kimenete (hiba esetén, vagy ha nincs git, üres szöveg). */
fun git(vararg args: String): String = if (!gitAvailable) {
    ""
} else {
    providers.exec {
        commandLine("git", *args)
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim() }.getOrElse("")
}

/**
 * Verziószám a kiadási címkékből (vX.Y.Z), kézzel nem kell átírni.
 * - Kiadott build (a HEAD-en pontosan egy kiadási címke van, nincs módosítás): „1.5.0”.
 * - Minden más: „1.5.0-dev.3+abc1234”, ahol 3 a címke óta készült commitok száma, és a végére
 *   „.modositott” kerül, ha a munkakönyvtárban el nem mentett (nem commitolt) változás van.
 * A kiadási címkék a master összefésülő commitjain vannak, ezeket a develop nem tartalmazza, ezért
 * nem `git describe`-ot használunk: a legmagasabb címkét vesszük, a commitokat pedig `címke..HEAD`-ként számoljuk.
 * versionCode = major·10000 + minor·100 + patch (1.5.0 → 10500), így kiadásról kiadásra nő.
 */
data class AppVersion(val name: String, val code: Int, val known: Boolean = true)

val appVersion: AppVersion = run {
    val hash = git("rev-parse", "--short", "HEAD")
    if (hash.isBlank()) return@run AppVersion("0.0.0-dev", 1, known = false) // nincs git vagy nem git munkakönyvtár

    val tagPattern = Regex("""v(\d+)\.(\d+)\.(\d+)""")
    fun versionTags(vararg args: String): List<Pair<String, List<Int>>> = git("tag", *args, "--list", "v*").lines()
        .map { it.trim() }
        .mapNotNull { tag -> tagPattern.matchEntire(tag)?.groupValues?.drop(1)?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == 3 }?.let { tag to it } }
    val byVersion = compareBy<Pair<String, List<Int>>>({ it.second[0] }, { it.second[1] }, { it.second[2] })

    // Egy régebbi kiadás kicsekkolásakor a saját címkéje számít, egyébként a legújabb.
    val exactTag = versionTags("--points-at", "HEAD").maxWithOrNull(byVersion)
    val (tag, parts) = exactTag ?: versionTags().maxWithOrNull(byVersion)
        ?: return@run AppVersion("0.0.0-dev.0+$hash", 1, known = false)
    val (major, minor, patch) = parts
    check(minor < 100 && patch < 100) { "A versionCode képlete legfeljebb 99-es minor/patch számot kezel ($tag)." }

    val dirty = git("status", "--porcelain", "--untracked-files=no").isNotBlank()
    val base = "$major.$minor.$patch"
    val name = if (exactTag != null && !dirty) {
        base
    } else {
        val commits = git("rev-list", "--count", "$tag..HEAD").ifBlank { "0" }
        "$base-dev.$commits+$hash" + if (dirty) ".modositott" else ""
    }
    AppVersion(name, major * 10000 + minor * 100 + patch)
}

android {
    namespace = "io.github.omii623.garaslog"
    compileSdk {
        // 37.1: a Compose 1.13 (BOM 2026.12) könyvtárai legalább ezt kérik (checkAarMetadata).
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.omii623.garaslog"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersion.code
        versionName = appVersion.name

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        // A rendszer „Alkalmazás nyelve” beállításához (Android 13+) – a locales_config.xml-ből.
        generateLocaleConfig = true
    }

    buildTypes {
        release {
            // R8: kódzsugorítás, obfuszkálás és erőforrás-zsugorítás (keepRules/rules.keep).
            optimization {
                enable = true
            }
            isShrinkResources = true
        }
    }
    lint {
        // Nincs baseline: minden lint figyelmeztetés hiba, így a CI elbukik rajta.
        warningsAsErrors = true
        // Újabb verziók jelzése: ezt a Dependabot intézi (.github/dependabot.yml), ne bukjon el tőle a build.
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }
    buildFeatures {
        compose = true
    }
    sourceSets {
        // A migrációs tesztek (MigrationTestHelper) az exportált séma JSON-okból dolgoznak.
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }
    testOptions {
        // Képernyőkép-tesztek (Robolectric + Roborazzi): a JVM-en is elérhetők az app erőforrásai.
        unitTests.isIncludeAndroidResources = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// `./gradlew :app:verzio` – kiírja a buildből számolt verziót (a CI a futás összefoglalójába is beírja).
tasks.register("verzio") {
    group = "help"
    description = "Kiírja az app versionName és versionCode értékét."
    val name = appVersion.name
    val code = appVersion.code
    doLast {
        println("versionName=$name")
        println("versionCode=$code")
    }
}

// Release build nem készülhet ismeretlen verzióval: a versionCode 1 lenne, és az APK nem telepíthető a meglévő fölé.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    val versionKnown = appVersion.known // helyi másolat: a doFirst ne hivatkozzon a build scriptre (configuration cache)
    doFirst {
        if (!versionKnown) {
            throw GradleException(
                "Nem állapítható meg a verzió (nincs git, vagy nincs vX.Y.Z címke). Release buildhez kell a git és a címkék: git fetch --tags",
            )
        }
    }
}

ktlint {
    // A ktlint verziója (a pluginé külön); a szabályok az .editorconfig-ban.
    version.set("1.8.0")
    filter {
        exclude { it.file.path.contains("/build/") || it.file.path.contains("\\build\\") }
    }
}

kover {
    // Lefedettség a unit tesztekből: a CI összefoglalójában jelenik meg, és alsó határa van (koverVerifyDebug).
    reports {
        verify {
            rule("Sorlefedettség alsó határa") {
                // A bevezetéskor (2026-12) mért érték ~12%. Ne csökkenjen: ha új tesztek emelik, ezt is emeld.
                minBound(11)
            }
        }
        filters {
            excludes {
                // Generált kód: Room DAO-implementációk, BuildConfig, Compose-segédosztályok.
                classes("*_Impl", "*_Impl\$*", "*.BuildConfig", "*ComposableSingletons*")
                annotatedBy("androidx.compose.ui.tooling.preview.Preview")
            }
        }
    }
}

detekt {
    // Statikus elemzés (hibagyanús minták, bonyolultság, coroutine-hibák). A CodeQL a Kotlin 2.5-öt még nem
    // tudja, ezért ez a Kotlin-kód elemzője. A korábbi találatok a baseline-ban vannak: csak az új bukik el.
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    // Változatonként külön fájl: baseline-debug.xml, baseline-debugUnitTest.xml, baseline-debugAndroidTest.xml
    baseline = rootProject.file("config/detekt/baseline.xml")
}

roborazzi {
    // A referencia képek verziókövetve; újrarögzítés: ./gradlew :app:recordRoborazziDebug
    outputDir.set(file("src/test/screenshots"))
}

room {
    // A séma JSON-ok verziókövetve: ezekből készülnek majd a migrációs tesztek.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // Az alkalmazászár: a folyamat előtérbe/háttérbe kerülése (ProcessLifecycleOwner).
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    // Csak az alkalmazásonkénti nyelvváltáshoz (AppCompatDelegate.setApplicationLocales).
    implementation(libs.androidx.appcompat)
    // Biometrikus feloldás (BiometricPrompt, BiometricManager).
    implementation(libs.androidx.biometric)
    // Napi háttérfeladat: esedékes ismétlődő tételek + értesítés.
    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    // Képernyőkép-tesztek emulátor nélkül: Robolectric rajzol, a Roborazzi összeveti a mentett képekkel.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // valódi org.json a unit tesztekhez (az android.jar-ban csak üres csonk van)
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.work.testing)

    // Műszeres tesztek (migráció, DAO, mentés)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    constraints {
        // A room-testing (séma JSON beolvasás) legalább 1.8.1-et igényel; az app futási classpath-ja
        // 1.7.3-at hozna, és a teszt APK-nak ahhoz kell igazodnia → AbstractMethodError.
        implementation(libs.kotlinx.serialization.core)
        // A coroutines-test és az app futási classpath-ja ugyanazt a coroutines verziót kapja: más könyvtárak
        // régebbit hoznának, és a teszt APK ahhoz igazodna → NoSuchMethodError (runBlockingK).
        implementation(libs.kotlinx.coroutines.android)
    }
}
