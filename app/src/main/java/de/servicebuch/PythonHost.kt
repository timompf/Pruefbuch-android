package de.servicebuch

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File

/** Startet den eingebetteten Geräte-Dienst (einmal je Prozess): liefert die Oberfläche lokal aus und reicht /api/ an den Servicebuch-Server weiter. */
object PythonHost {
    @Volatile private var port = 0
    private val lock = Any()

    fun init(ctx: Context) {
        if (!Python.isStarted()) Python.start(AndroidPlatform(ctx.applicationContext))
    }

    /** Lokaler Port des Dienstes (fest, damit der Speicher der Oberfläche erhalten bleibt); 0 = der Dienst ließ sich nicht starten. */
    fun port(ctx: Context): Int = synchronized(lock) {
        if (port == 0) {
            init(ctx)
            port = Python.getInstance().getModule("android_main").callAttr("start", ordner(ctx)).toInt()
        }
        port
    }

    private fun ordner(ctx: Context) = File(ctx.applicationContext.filesDir, "data").absolutePath
    /** Geladene neue Version, frisch geprüft: Pfad der APK oder "" (siehe Aktualisierung.kt) */
    fun apkBereit(ctx: Context, version: String, still: Boolean): String { init(ctx); return Python.getInstance().getModule("android_main").callAttr("apk_bereit", ordner(ctx), version, still).toString() }
    fun apkAbgebrochen(ctx: Context, text: String) { init(ctx); Python.getInstance().getModule("android_main").callAttr("apk_abgebrochen", ordner(ctx), text) }

    /** Abgleich im Hintergrund (Hintergrund.kt): nur mit laufendem Dienst, gestartet wird er dafür nicht */
    fun hintergrund(): String = if (port == 0) "aus" else Python.getInstance().getModule("android_main").callAttr("hintergrund").toString()
    fun hintergrundStopp() { if (port != 0) Python.getInstance().getModule("android_main").callAttr("hintergrund_stopp") }
    fun appStand(offen: Boolean) { if (port != 0) Python.getInstance().getModule("android_main").callAttr("app_stand", offen) }

    /** Zugangswert für die Oberfläche (seit 1.5.2): nur wer ihn kennt, erreicht /api/ und /geraet/ des Dienstes – andere Apps auf dem Handy nicht. */
    fun token(ctx: Context): String = synchronized(lock) {
        init(ctx)
        Python.getInstance().getModule("android_main").callAttr("lokal_token").toString()
    }
}
