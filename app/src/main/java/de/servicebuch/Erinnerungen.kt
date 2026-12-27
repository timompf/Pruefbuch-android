package de.servicebuch

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

/** Erinnerungen an eigene Notdienste (27.12.2026): Das Programm übergibt nach jedem Abgleich die fertige Liste [{zeit (ms), titel, text}]; sie ersetzt die bisherige.
 *  Die App merkt sie sich und lässt sich von Android zur nächsten wecken – auch wenn sie geschlossen ist und nach einem Neustart des Handys.
 *  Ungenauer Wecker (setAndAllowWhileIdle): braucht keine Sonderberechtigung, die Meldung kann sich im Ruhezustand des Handys etwas verspäten. */
object Erinnerungen {
    private const val KANAL = "notdienst"
    private const val ABLAGE = "erinnerungen"
    /** Kommt der Wecker später (Handy war aus), stimmt „morgen“ nicht mehr: dann entfällt die Meldung, der Dienst steht in „Mein Bereich“ */
    private const val SPAETESTENS = 12L * 3600 * 1000

    private fun ablage(c: Context) = c.getSharedPreferences(ABLAGE, Context.MODE_PRIVATE)
    private fun liste(c: Context): List<JSONObject> = try {
        val a = JSONArray(ablage(c).getString("liste", "[]")); (0 until a.length()).map { a.getJSONObject(it) }.sortedBy { it.getLong("zeit") }
    } catch (_: Exception) { emptyList() }
    private fun merken(c: Context, l: List<JSONObject>) { ablage(c).edit().putString("liste", JSONArray(l).toString()).apply() }

    @Synchronized fun planen(c: Context, json: String) {
        val neu = try {
            val a = JSONArray(json)
            (0 until minOf(a.length(), 100)).map { a.getJSONObject(it) }.map { JSONObject().put("zeit", it.getLong("zeit")).put("titel", it.optString("titel").take(80)).put("text", it.optString("text").take(200)) }
        } catch (_: Exception) { return }      // unlesbar: die bisherige Liste bleibt
        merken(c, neu); wecken(c)
    }

    /** Fällige Meldungen zeigen und den Wecker auf die nächste stellen */
    @Synchronized fun wecken(c: Context) {
        val jetzt = System.currentTimeMillis(); val (faellig, kommend) = liste(c).partition { it.getLong("zeit") <= jetzt }
        if (faellig.isNotEmpty()) merken(c, kommend)
        faellig.filter { jetzt - it.getLong("zeit") <= SPAETESTENS }.forEach { melden(c, it) }
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(c, 0, Intent(c, ErinnerungsEmpfaenger::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (kommend.isEmpty()) am.cancel(pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, kommend.first().getLong("zeit"), pi)
    }

    private fun kanal(c: Context): NotificationManager {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(KANAL, "Notdienst", NotificationManager.IMPORTANCE_HIGH).apply { description = "Erinnerung an eigene Notdienste" })
        return nm
    }
    fun berechtigt(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    /** Zeigt Android die Meldungen? (Berechtigung ab Android 13, dazu die Schalter in den Einstellungen des Handys) */
    fun erlaubt(c: Context): Boolean { val nm = kanal(c); return berechtigt(c) && nm.areNotificationsEnabled() && nm.getNotificationChannel(KANAL)?.importance != NotificationManager.IMPORTANCE_NONE }

    private fun melden(c: Context, e: JSONObject) {
        if (!erlaubt(c)) return
        val auf = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, KANAL).setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(e.getString("titel")).setContentText(e.getString("text"))
            .setStyle(Notification.BigTextStyle().bigText(e.getString("text"))).setCategory(Notification.CATEGORY_REMINDER).setContentIntent(auf).setAutoCancel(true).build()
        try { kanal(c).notify((e.getLong("zeit") / 60000).toInt(), n) } catch (_: SecurityException) { /* Berechtigung gerade entzogen */ }
    }
}

/** Wecker der App, dazu Neustart des Handys und Update der App (beide löschen gestellte Wecker) */
class ErinnerungsEmpfaenger : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { try { Erinnerungen.wecken(c.applicationContext) } catch (_: Exception) { /* nächster Abgleich plant neu */ } }
}
