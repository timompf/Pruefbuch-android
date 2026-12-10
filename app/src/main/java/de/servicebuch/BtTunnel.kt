package de.servicebuch

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Bluetooth-Weg zum Server (seit 1.5.1, wie im Service Assistant). Öffnet einen lokalen Port (nur 127.0.0.1); jede Verbindung darauf wird
 * als serielle Bluetooth-Verbindung (RFCOMM) zum gekoppelten PC weitergereicht. Der Abgleich (Python, kopplung.py) spricht darüber dasselbe
 * wie im Netzwerk – Bluetooth transportiert nur die Bytes. Gegenstück am PC: lib/btbruecke.py.
 * Verbindungsaufbau: zuerst über die Dienstkennung (Windows meldet sie an), sonst direkt über den RFCOMM-Kanal (Linux, Standard 22) –
 * seit 1.5.2 nur gesichert (authentifiziert und verschlüsselt; PC und Gerät sind in Android gekoppelt), nie ungesichert. Die Brücke am PC
 * kennzeichnet jede Anfrage, der Server setzt die Grenzen von Bluetooth selbst durch (nur Geräte-Schnittstellen, Dateien bis 100 KB).
 */
object BtTunnel {
    private val DIENST: UUID = UUID.fromString("5b6f1c7e-2d43-4a8f-9c51-0e7a3b9d4f62")   // gleiche Kennung wie lib/btbruecke.py
    @Volatile private var ctx: Context? = null
    private var server: ServerSocket? = null
    private var ziel = ""
    private var kanal = 22
    @Volatile var letzterFehler = ""

    fun init(c: Context) { ctx = c.applicationContext }

    private fun adapter(): BluetoothAdapter? {
        val c = ctx ?: return null
        return (c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    }

    @JvmStatic fun berechtigt(): Boolean {
        val c = ctx ?: return false
        return Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(c, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    /** Gekoppelte Geräte als JSON: {"geraete":[{name, adresse}]} oder {"fehler": "..."}. */
    @SuppressLint("MissingPermission")
    @JvmStatic fun geraete(): String {
        val a = adapter() ?: return JSONObject().put("fehler", "Dieses Gerät hat kein Bluetooth.").toString()
        if (!berechtigt()) return JSONObject().put("fehler", "berechtigung").toString()
        if (!a.isEnabled) return JSONObject().put("fehler", "Bluetooth ist ausgeschaltet.").toString()
        val l = JSONArray()
        try { for (d in a.bondedDevices) l.put(JSONObject().put("name", d.name ?: d.address).put("adresse", d.address)) }
        catch (e: Exception) { return JSONObject().put("fehler", e.message ?: "Bluetooth nicht verfügbar.").toString() }
        return JSONObject().put("geraete", l).toString()
    }

    /** Lokalen Port für den PC mit Bluetooth-Adresse adresse liefern (startet die Weiterleitung bei Bedarf). 0 = nicht möglich. */
    @JvmStatic @Synchronized fun start(adresse: String, k: Int): Int {
        if (adapter()?.isEnabled != true || !berechtigt()) { letzterFehler = "Bluetooth aus oder Berechtigung fehlt"; return 0 }
        val s = server
        if (s != null && !s.isClosed && ziel == adresse && kanal == k) return s.localPort
        stop()
        ziel = adresse; kanal = k
        val neu = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        server = neu
        thread(isDaemon = true, name = "bt-tunnel") {
            while (!neu.isClosed) {
                val tcp = try { neu.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { weiterleiten(tcp) }
            }
        }
        return neu.localPort
    }

    @JvmStatic @Synchronized fun stop() { try { server?.close() } catch (_: Exception) {}; server = null }

    @SuppressLint("MissingPermission")
    private fun verbinden(): BluetoothSocket {
        val a = adapter() ?: throw IllegalStateException("kein Bluetooth")
        try { a.cancelDiscovery() } catch (_: Exception) {}
        val d = a.getRemoteDevice(ziel)
        // 1. über die Dienstkennung (SDP), gesichert
        try { val s = d.createRfcommSocketToServiceRecord(DIENST); s.connect(); return s } catch (_: Exception) {}
        // 2. direkt über den Kanal (kein SDP am PC, z. B. Linux), gesichert
        try {
            val s = d.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(d, kanal) as BluetoothSocket
            s.connect(); return s
        } catch (e: Exception) { letzterFehler = (e.cause ?: e).message ?: e.toString() }
        throw IllegalStateException("Keine Bluetooth-Verbindung zum PC ($letzterFehler)")
    }

    private fun weiterleiten(tcp: Socket) {
        val bt = try { verbinden() } catch (e: Exception) { letzterFehler = e.message ?: e.toString(); try { tcp.close() } catch (_: Exception) {}; return }
        val t = thread(isDaemon = true) { pumpe(bt.inputStream, tcp.getOutputStream()); try { tcp.shutdownOutput() } catch (_: Exception) {} }
        pumpe(tcp.getInputStream(), bt.outputStream)
        try { bt.close() } catch (_: Exception) {}
        t.join(3000)
        try { tcp.close() } catch (_: Exception) {}
    }

    private fun pumpe(i: InputStream, o: OutputStream) {
        val b = ByteArray(16 * 1024)
        try { while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); o.flush() } } catch (_: Exception) {}
    }
}
