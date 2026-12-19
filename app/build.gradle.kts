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

/** Az aktuális git commit rövid hash-e (ha nincs git, „dev”) – a verziószám mellé kerül. */
val gitHash: String = providers.exec {
    commandLine("git", "rev-parse", "--short", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim() }.getOrElse("").ifBlank { "dev" }

android {
    namespace = "com.example.cashapp"
    compileSdk {
        // 37.1: a Compose 1.13 (BOM 2026.12) könyvtárai legalább ezt kérik (checkAarMetadata).
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.example.cashapp"
        minSdk = 26
        targetSdk = 37
        versionCode = 5
        versionName = "1.4.0+$gitHash"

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
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    // Csak az alkalmazásonkénti nyelvváltáshoz (AppCompatDelegate.setApplicationLocales).
    implementation(libs.androidx.appcompat)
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
