plugins {
    // Versionen wie in der Android-App des Service Assistant (dort mit GitHub Actions gebaut): AGP 8.13 (Gradle ≥ 8.13), Chaquopy 16.1 (Python 3.8–3.13).
    id("com.android.application") version "8.13.0" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("com.chaquo.python") version "16.1.0" apply false
}
