package de.servicebuch

import android.app.ActivityManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import org.json.JSONObject
import kotlin.concurrent.thread

/** Abgleich im Hintergrund (30.12.2026): etwa alle 15 Minuten, solange die App geöffnet, aber nicht zu sehen ist (andere App vorn, Bildschirm gesperrt).
 *  Android hält Apps im Hintergrund an und weckt sie für diese Aufgabe. Ist die App geschlossen oder von Android beendet, geschieht nichts: Die Aufgabe streicht sich
 *  dann selbst, ohne den Dienst zu starten. Gespeichert wird nichts, die Aufgabe überdauert auch keinen Neustart des Handys. Was abgeglichen wird, entscheidet das
 *  Hauptprogramm (kopplung.hintergrund_lauf): Daten nur, solange jemand angemeldet ist. */
object Hintergrund {
    private const val AUFGABE = 1
    private const val TAKT = 15L * 60 * 1000        // kleinster Abstand, den Android zulässt
    /** Die Oberfläche ist geöffnet (auch wenn sie nicht zu sehen ist); in einem neu gestarteten Prozess false */
    @Volatile var offen = false
        private set

    private fun plan(c: Context) = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
    fun streichen(c: Context) = plan(c).cancel(AUFGABE)

    private val lock = Any()
    private var zuletzt = 0      // Kennung der zuletzt geöffneten Oberfläche: Android räumt eine alte manchmal erst nach dem Öffnen der neuen ab
    fun geoeffnet(a: MainActivity) {
        zuletzt = System.identityHashCode(a); offen = true
        thread { synchronized(lock) { if (offen) PythonHost.appStand(true) } }
    }
    /** Der kurze Nachlauf lässt eine letzte Eingabe noch auf das Gerät schreiben */
    fun geschlossen(a: MainActivity) {
        if (System.identityHashCode(a) != zuletzt) return
        offen = false; streichen(a)
        thread { Thread.sleep(3000); synchronized(lock) { if (!offen) PythonHost.appStand(false) } }
    }

    /** App nicht mehr zu sehen */
    fun hinten(c: Context) {
        try {
            plan(c).schedule(JobInfo.Builder(AUFGABE, ComponentName(c, HintergrundDienst::class.java))
                .setPeriodic(TAKT).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
        } catch (_: Exception) {}       // ohne Aufgabe gleicht die App wie früher beim Öffnen ab
    }

    /** Für die Oberfläche: Hat der Benutzer dieser App die Arbeit im Hintergrund verboten? */
    fun stand(c: Context): String = JSONObject().put("gesperrt",
        Build.VERSION.SDK_INT >= 28 && (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isBackgroundRestricted).toString()
}

class HintergrundDienst : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        if (!Hintergrund.offen) { Hintergrund.streichen(this); return false }
        if (Aktualisierung.sichtbar != null) return false       // die App ist zu sehen und gleicht selbst ab
        thread {
            val erg = try { PythonHost.hintergrund() } catch (_: Exception) { "fehler" }
            if (erg == "aus") Hintergrund.streichen(this)       // ausgeschaltet oder nicht gekoppelt; beim nächsten Verlassen der App wird neu gefragt
            jobFinished(p, false)
        }
        return true
    }
    /** Android beendet die Aufgabe (Verbindung weg, Zeit um): vor der nächsten Anfrage aufhören, der Rest folgt beim nächsten Mal */
    override fun onStopJob(p: JobParameters): Boolean { thread { try { PythonHost.hintergrundStopp() } catch (_: Exception) {} }; return false }
}
