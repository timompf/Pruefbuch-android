import org.gradle.api.tasks.Copy

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.chaquo.python")
}

// Version aus server.py (eine Quelle für Server, Oberfläche und App): 1.4.0 → versionCode 10400
// Hauptprogramm (Repository Pruefbuch-Host): Umgebungsvariable SB_QUELLE, sonst Ordner host/ in diesem Repository (GitHub Actions klont ihn
// nach dem Stand aus HOST_REF), sonst der Ordner über diesem Projekt (frühere gemeinsame Ablage)
val sbQuelle: File = System.getenv("SB_QUELLE")?.let { File(it) }
    ?: rootProject.file("host").takeIf { File(it, "server.py").exists() }
    ?: rootProject.projectDir.parentFile
// Signaturschlüssel nur aus der Umgebung (auf GitHub aus den Repository-Secrets). Im Repository liegt kein Schlüssel und kein Kennwort.
val sbKeystore: String? = System.getenv("SB_KEYSTORE")?.takeIf { it.isNotBlank() && File(it).exists() }
val sbVersion: String = Regex("""VERSION = "([0-9.]+)"""").find(File(sbQuelle, "server.py").readText())?.groupValues?.get(1) ?: "0.0.0"
val sbCode: Int = sbVersion.split(".").map { it.toIntOrNull() ?: 0 }.let { (it.getOrElse(0) { 0 }) * 10000 + (it.getOrElse(1) { 0 }) * 100 + it.getOrElse(2) { 0 } }

android {
    namespace = "de.servicebuch"
    compileSdk = 36
    defaultConfig {
        applicationId = "de.servicebuch"
        minSdk = 26          // Android 8.0
        targetSdk = 36
        versionCode = sbCode
        versionName = sbVersion
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    signingConfigs {
        // Fester Schlüssel, damit jede neue APK die installierte App ohne Datenverlust aktualisiert: nur aus der Umgebung
        // (SB_KEYSTORE, SB_KEYSTORE_PW, SB_KEY_ALIAS, SB_KEY_PW; auf GitHub aus den Repository-Secrets). Fehlen sie (lokaler Bau, Pull Request
        // aus einem Fork), wird mit dem Debug-Schlüssel des Rechners signiert – eine solche APK taugt nicht als Update der verteilten App.
        if (sbKeystore != null) create("sb") {
            storeFile = file(sbKeystore)
            storePassword = System.getenv("SB_KEYSTORE_PW") ?: ""
            keyAlias = System.getenv("SB_KEY_ALIAS") ?: ""
            keyPassword = System.getenv("SB_KEY_PW") ?: ""
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("sb") ?: signingConfigs.getByName("debug")
        }
        debug { signingConfigs.findByName("sb")?.let { signingConfig = it } }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

chaquopy {
    sourceSets {
        getByName("main") {
            // Servicebuch (Server, Module) und Oberfläche werden beim Bauen unverändert aus dem Programmordner kopiert (eine Quelle für Server, Browser und App)
            srcDir(layout.buildDirectory.dir("sbPython").get().asFile)
        }
    }
    defaultConfig {
        version = "3.11"
        buildPython("python3.11")   // gleiche Version zum Vorübersetzen (.pyc, schnellerer Start)
        pip {
            install("cryptography")  // AES-256-GCM für die verschlüsselten Daten des Geräts (lib/tresor.py); der Server selbst braucht keine Zusatzpakete
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.biometric:biometric:1.1.0")      // Entsperren per Fingerabdruck oder Gesicht (Biometrie.kt)
}

// Hauptprogramm (sbQuelle): geraet.py, server.py, lib/*.py und web/ → build/sbPython
val kopieren = tasks.register<Copy>("sbPythonKopieren") {
    from(sbQuelle) { include("geraet.py", "server.py") }
    from(File(sbQuelle, "lib")) { include("*.py") }          // Module des Servers liegen in der App neben server.py
    from(File(sbQuelle, "web")) { into("web") }
    doLast { check(File(destinationDir, "server.py").exists() && File(destinationDir, "kopplung.py").exists() && File(destinationDir, "web/index.html").exists()) { "server.py, lib/ bzw. web/ wurden nicht kopiert (Quelle: $sbQuelle)" } }
    into(layout.buildDirectory.dir("sbPython"))
}
tasks.named("preBuild") { dependsOn(kopieren) }
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("PythonSources") }.configureEach { dependsOn(kopieren) }
