package de.servicebuch

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.concurrent.thread

/** Zeigt die unveränderte Oberfläche (web/index.html) vom Geräte-Dienst auf diesem Gerät. Navigation ist auf 127.0.0.1 beschränkt. */
class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var rahmen: FrameLayout
    private var randAn = false                                     // Seitenmenü per Wischen vom linken Rand (randSetzen)
    private var chooser: ValueCallback<Array<Uri>>? = null
    private var fotoUri: Uri? = null                               // Ziel der Kameraaufnahme (Foto direkt aus der App)
    private var kameraAnfrage: PermissionRequest? = null           // Kamerabild für den Live-Scan (wartet auf die Berechtigung)
    private var auswahlWartet: WebChromeClient.FileChooserParams? = null   // Foto-Aufnahme wartet auf die Berechtigung „Kamera“
    private var basis = "http://127.0.0.1/"
    /** Nur die Oberfläche des eigenen Gerätedienstes (gleicher Anschluss) wird im Fenster der App geladen – kein anderer Dienst auf diesem Handy. */
    private fun eigeneSeite(u: Uri) = basis != "http://127.0.0.1/" && u.toString().startsWith(basis)
    private var druckView: WebView? = null                         // Referenz halten, bis der Druckauftrag erstellt ist

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Hintergrund.geoeffnet(this)
        // Kundendaten nicht in Bildschirmfotos, Bildschirmaufnahmen und der Übersicht der zuletzt genutzten Apps (seit 1.5.2)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        web = WebView(this)
        rahmen = FrameLayout(this); rahmen.addView(web, FrameLayout.LayoutParams(-1, -1)); setContentView(rahmen)
        // targetSdk 35+: Darstellung bis unter Status-/Navigationsleiste (edge-to-edge) → Inhalt um die Systemleisten einrücken
        ViewCompat.setOnApplyWindowInsetsListener(rahmen) { v, ins ->
            val i = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom); WindowInsetsCompat.CONSUMED
        }
        rahmen.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> randSetzen() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else { isEnabled = false; onBackPressedDispatcher.onBackPressed(); isEnabled = true }
            }
        })
        web.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false   // das Kamerabild des Live-Scans startet ohne weiteren Tipp
            allowFileAccess = false; allowContentAccess = false; mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        web.addJavascriptInterface(Bruecke(), "SBAndroid")   // nur für die lokale Seite (Navigation ist beschränkt)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                if (eigeneSeite(r.url)) return false
                // Telefonnummern, Mail-Adressen und Kartenverweise (Knopf „Karte“ an der Anschrift, geo:) öffnen die passende App;
                // andere fremde Adressen werden nicht geladen. Ohne passende App geschieht nichts.
                if (r.url.scheme == "tel" || r.url.scheme == "mailto" || r.url.scheme == "geo") try { startActivity(Intent(Intent.ACTION_VIEW, r.url)) } catch (_: Exception) {}
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            // Live-Scan: Nur die lokale Seite bekommt das Kamerabild, und nur mit der Berechtigung „Kamera“ (wird beim ersten Scan erfragt).
            override fun onPermissionRequest(rq: PermissionRequest) {
                runOnUiThread {
                    val video = rq.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                    if (!video || rq.origin?.host != "127.0.0.1") { rq.deny(); return@runOnUiThread }
                    if (kameraErlaubt()) rq.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                    else { kameraAnfrage?.deny(); kameraAnfrage = rq; requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 82) }
                }
            }
            override fun onPermissionRequestCanceled(rq: PermissionRequest) { if (kameraAnfrage == rq) kameraAnfrage = null }
            override fun onShowFileChooser(w: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                chooser?.onReceiveValue(null); chooser = cb; fotoUri = null
                // Die App führt die Berechtigung „Kamera“ (Live-Scan). Damit verlangt Android sie auch für die Foto-Aufnahme – also zuerst erfragen.
                if (p.isCaptureEnabled && !kameraErlaubt()) { auswahlWartet = p; requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 83); return true }
                auswahlStarten(p); return true
            }
        }
        thread {   // Start des Dienstes nicht im UI-Thread
            val port = try { PythonHost.port(this) } catch (e: Exception) { 0 }
            val lk = if (port > 0) try { PythonHost.token(this) } catch (e: Exception) { "" } else ""
            runOnUiThread {
                if (port > 0) { basis = "http://127.0.0.1:$port/"; web.loadUrl(basis + "#lk=" + lk) }
                else web.loadData("<html><body style=\"font-family:sans-serif;padding:24px\"><h2>BMA Servicebuch</h2><p>Der Dienst der App konnte nicht starten " +
                    "(der Anschluss 48715 ist auf diesem Ger&auml;t belegt). Bitte die App ganz beenden und neu starten.</p></body></html>", "text/html", "UTF-8")
            }
        }
    }

    override fun onStart() { super.onStart(); Aktualisierung.vorn(this); Hintergrund.streichen(this) }
    override fun onStop() { Aktualisierung.hinten(this); if (!isFinishing) Hintergrund.hinten(this); super.onStop() }
    /** Geschlossen (aus der Übersicht gewischt, bis Android 11 auch „Zurück“ auf der ersten Seite): kein Abgleich mehr. Beendet nur Android die Oberfläche, gilt die App weiter als geöffnet. */
    override fun onDestroy() { if (isFinishing) Hintergrund.geschlossen(this); super.onDestroy() }
    /** Ergebnis an die Oberfläche; leer = nichts installiert, auch kein Fehler */
    fun updateMelden(text: String) { runOnUiThread { web.evaluateJavascript("window.updateErgebnis&&window.updateErgebnis(${org.json.JSONObject.quote(text)})", null) } }

    private fun kameraErlaubt() = checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Dateiauswahl der Seite: mit „capture“ und Kamera-Berechtigung die Kamera, sonst die normale Auswahl. */
    private fun auswahlStarten(p: WebChromeClient.FileChooserParams) {
        if (p.isCaptureEnabled && kameraErlaubt()) {
            try {
                val cv = ContentValues()
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, "Servicebuch_" + System.currentTimeMillis() + ".jpg")
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                val u = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                if (u != null) {
                    fotoUri = u
                    val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                    i.putExtra(MediaStore.EXTRA_OUTPUT, u)
                    i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivityForResult(i, 77); return
                }
            } catch (e: Exception) { fotoWeg() }
        }
        try { startActivityForResult(p.createIntent(), 77) } catch (e: Exception) { chooser?.onReceiveValue(null); chooser = null }
    }

    private fun fotoWeg() { val f = fotoUri; fotoUri = null; if (f != null) try { contentResolver.delete(f, null, null) } catch (_: Exception) {} }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rq: Int, rs: Int, d: Intent?) {
        if (rq == 77) {
            val f = fotoUri
            val erg: Array<Uri>? = if (f != null) { if (rs == Activity.RESULT_OK) { fotoUri = null; arrayOf(f) } else { fotoWeg(); null } }
                                   else WebChromeClient.FileChooserParams.parseResult(rs, d)
            chooser?.onReceiveValue(erg); chooser = null
        } else if (rq == 85) updateMelden("")       // zurück aus „Unbekannte Apps installieren“
        else super.onActivityResult(rq, rs, d)
    }

    override fun onRequestPermissionsResult(rq: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(rq, perms, res)
        val ok = res.isNotEmpty() && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (rq == 82) {   // Kamerabild für den Live-Scan
            val a = kameraAnfrage; kameraAnfrage = null
            if (a != null) { if (ok) a.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) else a.deny() }
        }
        if (rq == 83) { val p = auswahlWartet; auswahlWartet = null; if (p != null) auswahlStarten(p) else { chooser?.onReceiveValue(null); chooser = null } }
        if (rq == 84) meldungenMelden()
        if (rq == 81) web.evaluateJavascript("window.btBerErgebnis&&window.btBerErgebnis(${BtTunnel.berechtigt()})", null)   // Bluetooth („Geräte in der Nähe“)
    }

    private fun meldungenMelden() { web.evaluateJavascript("window.meldungenErgebnis&&window.meldungenErgebnis(${Erinnerungen.erlaubt(this)})", null) }
    private fun bioMelden(x: org.json.JSONObject) { web.evaluateJavascript("window.bioErgebnis&&window.bioErgebnis($x)", null) }

    private fun meldung(text: String) { runOnUiThread { Toast.makeText(this, text, Toast.LENGTH_LONG).show() } }

    /** Linken Rand für das Seitenmenü freihalten: Dort gilt Androids „Zurück“-Geste nicht. Android erlaubt je Rand höchstens 200 dp Höhe –
     *  der Streifen liegt im Daumenbereich; darüber, darunter und am rechten Rand bleibt „Zurück“. Vor Android 10 ohne Wirkung und unnötig. */
    private fun randSetzen() {
        if (rahmen.height == 0) return
        val dp = resources.displayMetrics.density; val hoehe = (200 * dp).toInt().coerceAtMost(rahmen.height)
        val oben = (rahmen.height * 0.6f - hoehe / 2f).toInt().coerceIn(0, rahmen.height - hoehe)
        ViewCompat.setSystemGestureExclusionRects(rahmen, if (randAn) listOf(Rect(0, oben, rahmen.paddingLeft + (48 * dp).toInt(), oben + hoehe)) else emptyList())
    }

    /** Von der Oberfläche aufrufbar (window.SBAndroid) */
    inner class Bruecke {
        /** Protokoll drucken bzw. als PDF speichern (Android-Druckdialog); ersetzt window.print, das die WebView nicht kann. */
        @JavascriptInterface fun drucken(html: String, titel: String?) {
            runOnUiThread {
                val w = WebView(this@MainActivity)
                w.settings.javaScriptEnabled = false; w.settings.allowFileAccess = false
                w.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = true
                    override fun onPageFinished(v: WebView, url: String?) {
                        val name = (titel ?: "Protokoll").replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(80)
                        val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
                        pm.print(name, v.createPrintDocumentAdapter(name), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
                        druckView = null
                    }
                }
                druckView = w
                w.loadDataWithBaseURL(basis, html, "text/html", "UTF-8", null)
            }
        }

        /** Datei (Base64) im Ordner „Downloads“ ablegen; mit oeffnen=true danach mit der passenden App anzeigen (PDF, Bild, Word …). */
        @JavascriptInterface fun speichern(name: String?, base64: String, mime: String?, oeffnen: Boolean) {
            thread {
                try {
                    val sauber = (name ?: "Datei").replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").take(120).ifBlank { "Datei" }
                    val typ = (mime ?: "").substringBefore(';').trim().ifBlank { "application/octet-stream" }
                    if (android.os.Build.VERSION.SDK_INT < 29) {   // Android 8/9: kein gemeinsamer Downloads-Ordner ohne Berechtigung → Ordner der App
                        val f = java.io.File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), sauber)
                        f.writeBytes(Base64.decode(base64, Base64.DEFAULT)); meldung("Gespeichert: ${f.absolutePath}"); return@thread
                    }
                    val v = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, sauber); put(MediaStore.Downloads.MIME_TYPE, typ)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val u = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw IllegalStateException("kein Speicherort")
                    contentResolver.openOutputStream(u)!!.use { it.write(Base64.decode(base64, Base64.DEFAULT)) }
                    if (oeffnen) runOnUiThread {
                        try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, typ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                        catch (e: Exception) { meldung("Gespeichert: Downloads/$sauber (keine App zum Anzeigen gefunden)") }
                    } else meldung("Gespeichert: Downloads/$sauber")
                } catch (e: Exception) { meldung("Speichern fehlgeschlagen: ${e.message}") }
            }
        }

        /** Version der App (Einstellungen › Über) */
        @JavascriptInterface fun version(): String = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (e: Exception) { "" }

        /** Seitenmenü da und geschlossen (wischen.js › randMelden): linken Rand dafür freihalten */
        @JavascriptInterface fun randWischen(an: Boolean) { runOnUiThread { randAn = an; randSetzen() } }

        /** Seit 1.5.1: Bluetooth – in Android gekoppelte Geräte (JSON) für die Auswahl des PCs, Berechtigung „Geräte in der Nähe“ (Android 12+). */
        @JavascriptInterface fun btGeraete(): String = BtTunnel.geraete()
        @JavascriptInterface fun btBerechtigt(): Boolean = BtTunnel.berechtigt()
        /** Berechtigung erfragen; das Ergebnis geht an window.btBerErgebnis(true|false). */
        @JavascriptInterface fun btBerechtigung() {
            runOnUiThread {
                if (android.os.Build.VERSION.SDK_INT >= 31 && !BtTunnel.berechtigt()) requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), 81)
                else web.evaluateJavascript("window.btBerErgebnis&&window.btBerErgebnis(${BtTunnel.berechtigt()})", null)
            }
        }
        /** Entsperren per Fingerabdruck oder Gesicht (25.12.2026, Biometrie.kt); Ergebnisse gehen an window.bioErgebnis({ok, …}). */
        @JavascriptInterface fun bioStand(): String = Biometrie.stand(this@MainActivity)
        @JavascriptInterface fun bioEinrichten(benutzer: String, geheimnis: String) { runOnUiThread { Biometrie.einrichten(this@MainActivity, benutzer, geheimnis, this@MainActivity::bioMelden) } }
        @JavascriptInterface fun bioOeffnen() { runOnUiThread { Biometrie.oeffnen(this@MainActivity, this@MainActivity::bioMelden) } }
        @JavascriptInterface fun bioAus() { Biometrie.aus(this@MainActivity) }
        /** Android-Seite zum Hinterlegen von Fingerabdruck oder Gesicht öffnen. */
        @JavascriptInterface fun bioEinstellungen() {
            val ziele = listOfNotNull(if (android.os.Build.VERSION.SDK_INT >= 30) android.provider.Settings.ACTION_BIOMETRIC_ENROLL else null, android.provider.Settings.ACTION_SECURITY_SETTINGS)
            runOnUiThread { for (z in ziele) try { startActivity(Intent(z)); break } catch (_: Exception) {} }
        }
        /** Erinnerungen an Notdienste (27.12.2026): ganze Liste [{zeit, titel, text}], ersetzt die bisherige */
        @JavascriptInterface fun notdienstPlanen(json: String) = Erinnerungen.planen(applicationContext, json)
        @JavascriptInterface fun meldungenErlaubt(): Boolean = Erinnerungen.erlaubt(this@MainActivity)
        /** Antwort an window.meldungenErgebnis(bool); hat der Benutzer Meldungen abgeschaltet, öffnen sich die Einstellungen des Handys */
        @JavascriptInterface fun meldungenErlauben() {
            runOnUiThread {
                val gefragt = getPreferences(MODE_PRIVATE).getBoolean("meldungen_gefragt", false)
                if (Erinnerungen.erlaubt(this@MainActivity)) meldungenMelden()
                else if (android.os.Build.VERSION.SDK_INT >= 33 && !Erinnerungen.berechtigt(this@MainActivity) && (!gefragt || shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS))) {
                    getPreferences(MODE_PRIVATE).edit().putBoolean("meldungen_gefragt", true).apply(); requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 84)
                } else try { startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)) } catch (_: Exception) {}
            }
        }
        /** Neue Version der App (29.12.2026, Aktualisierung.kt); Ergebnisse gehen an window.updateErgebnis(text) */
        @JavascriptInterface fun updateStand(): String = Aktualisierung.stand(this@MainActivity)
        @JavascriptInterface fun updateErlauben() {
            runOnUiThread {
                @Suppress("DEPRECATION")
                try { startActivityForResult(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")), 85) } catch (_: Exception) { meldung("Bitte in den Einstellungen des Handys „Unbekannte Apps installieren“ für das Servicebuch erlauben.") }
            }
        }
        @JavascriptInterface fun updateInstallieren() { thread { Aktualisierung.installieren(applicationContext, false) } }
        /** Abgleich im Hintergrund (30.12.2026, Hintergrund.kt): {gesperrt}; Seite dieser App in den Einstellungen des Handys (Akku) */
        @JavascriptInterface fun hintergrundStand(): String = Hintergrund.stand(this@MainActivity)
        @JavascriptInterface fun hintergrundEinstellungen() {
            runOnUiThread { try { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Exception) {} }
        }
        /** Bluetooth-Einstellungen von Android öffnen (PC koppeln). */
        @JavascriptInterface fun btEinstellungen() { runOnUiThread { try { startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (_: Exception) {} } }
    }
}
