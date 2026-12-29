package de.servicebuch

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/** Neue Versionen installieren (29.12.2026). Das Hauptprogramm (lib/geraetupdate.py) lädt die APK und prüft Unterschrift und Prüfsumme – unmittelbar vor der Übergabe noch einmal.
 *  Hier geht sie nur an den Installationsdienst von Android. Der nimmt sie allein mit derselben App-Signatur und gleicher oder höherer Versionsnummer an.
 *  Ohne Rückfrage geht das ab Android 12, sobald der Benutzer „Unbekannte Apps installieren“ einmal erlaubt hat: Dann installiert die App, wenn sie eine halbe Stunde
 *  nicht benutzt wurde. Sonst nur über den Knopf; Android fragt dabei nach. */
object Aktualisierung {
    private const val STILL_NACH = 30L * 60 * 1000
    const val ERGEBNIS = "de.servicebuch.UPDATE_ERGEBNIS"
    const val STILL = "de.servicebuch.UPDATE_STILL"
    /** Die Oberfläche, solange sie zu sehen ist */
    @Volatile var sichtbar: MainActivity? = null

    fun erlaubt(c: Context) = c.packageManager.canRequestPackageInstalls()
    fun stand(c: Context): String = JSONObject().put("erlaubt", erlaubt(c)).put("still", Build.VERSION.SDK_INT >= 31).toString()

    private fun wecker(c: Context) = PendingIntent.getBroadcast(c, 2, Intent(c, UpdateEmpfaenger::class.java).setAction(STILL), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun vorn(a: MainActivity) { sichtbar = a; (a.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(wecker(a)) }
    fun hinten(a: MainActivity) {
        if (sichtbar === a) sichtbar = null
        if (Build.VERSION.SDK_INT >= 31 && erlaubt(a))
            (a.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + STILL_NACH, wecker(a))
    }

    /** still: ohne Zutun des Benutzers – nur, wenn „automatisch“ eingestellt und die App nicht zu sehen ist. Nicht im UI-Thread aufrufen. */
    @Synchronized fun installieren(c: Context, still: Boolean) {
        if (still && (sichtbar != null || Build.VERSION.SDK_INT < 31 || !erlaubt(c))) return
        val pfad = PythonHost.apkBereit(c, c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "", still)
        if (pfad.isEmpty()) { if (!still) melden("Die neue Version liegt nicht mehr bereit. Bitte noch einmal prüfen."); return }
        val pi = c.packageManager.packageInstaller
        try {
            pi.mySessions.forEach { try { pi.abandonSession(it.sessionId) } catch (_: Exception) {} }
            val datei = File(pfad)
            val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            p.setAppPackageName(c.packageName); p.setSize(datei.length())
            if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            pi.openSession(pi.createSession(p)).use { s ->
                s.openWrite("servicebuch.apk", 0, datei.length()).use { aus -> datei.inputStream().use { it.copyTo(aus, 1 shl 16) }; s.fsync(aus) }
                // Veränderlich, weil Android das Ergebnis einträgt; das Ziel ist fest und von außen nicht erreichbar
                val ziel = Intent(c, UpdateEmpfaenger::class.java).setAction(ERGEBNIS).setPackage(c.packageName)
                val art = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                s.commit(PendingIntent.getBroadcast(c, 3, ziel, art).intentSender)
            }
        } catch (e: Exception) { abgebrochen(c, e.message ?: e.javaClass.simpleName) }
    }

    /** Antwort von Android. Bei Erfolg kommt nichts mehr: Die App wurde beendet, die neue Version stellt das Ergebnis beim Start fest. */
    fun ergebnis(c: Context, i: Intent) {
        when (val st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> {}
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val frage = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                val a = sichtbar
                if (a != null && frage != null) a.runOnUiThread { try { a.startActivity(frage) } catch (e: Exception) { thread { abgebrochen(c, "") } } }
                else {   // niemand da, der antworten könnte
                    try { c.packageManager.packageInstaller.abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)) } catch (_: Exception) {}
                    abgebrochen(c, "")
                }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> abgebrochen(c, "")
            else -> abgebrochen(c, (i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Fehler $st"))
        }
    }

    private fun abgebrochen(c: Context, text: String) { try { PythonHost.apkAbgebrochen(c, text) } catch (_: Exception) {}; melden(text) }
    private fun melden(text: String) { sichtbar?.updateMelden(text) }
}

/** Ergebnis der Installation und Wecker für die Installation ohne Benutzer; von anderen Apps nicht erreichbar (exported=false) */
class UpdateEmpfaenger : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext; val fertig = goAsync()
        thread {
            try { if (i.action == Aktualisierung.STILL) Aktualisierung.installieren(app, true) else if (i.action == Aktualisierung.ERGEBNIS) Aktualisierung.ergebnis(app, i) }
            catch (_: Exception) { /* nächster Versuch beim nächsten Mal */ } finally { fertig.finish() }
        }
    }
}
