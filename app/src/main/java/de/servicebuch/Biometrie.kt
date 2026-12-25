package de.servicebuch

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import org.json.JSONObject
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Entsperren per Fingerabdruck oder Gesicht (25.12.2026). Der Gerätedienst (lib/kopplung.py: bio_einrichten) packt den Schlüssel der Gerätedaten
 * mit einem Zufallsgeheimnis ein und gibt es der App. Hier liegt es nur verschlüsselt: mit einem AES-Schlüssel des Android Keystore, der erst nach
 * erfolgreicher Prüfung am Sensor arbeitet und verfällt, sobald am Handy ein Fingerabdruck oder Gesicht hinzukommt. Nur Sensoren der Klasse 3
 * („stark“) – andere geben keinen Schlüssel frei. Das Passwort des Kontos wird nirgends gespeichert.
 */
object Biometrie {
    private const val ALIAS = "sb-bio-v1"
    private const val ABLAGE = "biometrie"

    private fun ablage(ctx: Context) = ctx.getSharedPreferences(ABLAGE, Context.MODE_PRIVATE)
    private fun keystore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    /** Für die Oberfläche: {moeglich: ja | leer (Sensor da, nichts hinterlegt) | nein, benutzer: Konto, dessen Geheimnis hier liegt} */
    fun stand(ctx: Context): String {
        val m = when (BiometricManager.from(ctx).canAuthenticate(BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> "ja"
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "leer"
            else -> "nein"
        }
        return JSONObject().put("moeglich", m).put("benutzer", ablage(ctx).getString("benutzer", "")).toString()
    }

    fun aus(ctx: Context) {
        ablage(ctx).edit().clear().commit()
        try { keystore().deleteEntry(ALIAS) } catch (_: Exception) {}
    }

    private fun neuerSchluessel(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)              // ohne Zeitfenster: jede Nutzung braucht eine eigene Prüfung am Sensor
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= 30) spec.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec.build()) }.generateKey()
    }

    /** Geheimnis des Kontos ablegen; fertig bekommt {ok} oder {ok: false, grund, text} */
    fun einrichten(a: FragmentActivity, benutzer: String, geheimnis: String, fertig: (JSONObject) -> Unit) {
        aus(a)
        val c = try { Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, neuerSchluessel()) } }
                catch (e: Exception) { fertig(nein("fehler", e.message)); return }
        fragen(a, "Entsperren einrichten", c, fertig) {
            val ct = it.doFinal(geheimnis.toByteArray(Charsets.UTF_8))
            ablage(a).edit().putString("benutzer", benutzer).putString("paket", Base64.encodeToString(it.iv + ct, Base64.NO_WRAP)).commit()
            JSONObject().put("ok", true)
        }
    }

    /** Geheimnis nach der Prüfung am Sensor herausgeben: {ok, benutzer, geheimnis} */
    fun oeffnen(a: FragmentActivity, fertig: (JSONObject) -> Unit) {
        val benutzer = ablage(a).getString("benutzer", "") ?: ""
        val b = try { Base64.decode(ablage(a).getString("paket", "") ?: "", Base64.NO_WRAP) } catch (_: IllegalArgumentException) { ByteArray(0) }
        if (benutzer.isEmpty() || b.size <= 12) { aus(a); fertig(nein("fehler", null)); return }
        val c = try {
            val k = keystore().getKey(ALIAS, null) as? SecretKey
            if (k == null) { aus(a); fertig(nein("geaendert", null)); return }      // Android entfernt den Schlüssel, z. B. wenn die Bildschirmsperre ausgeschaltet wird
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, b, 0, 12)) }
        } catch (e: KeyPermanentlyInvalidatedException) { aus(a); fertig(nein("geaendert", null)); return }
          catch (e: UnrecoverableKeyException) { aus(a); fertig(nein("geaendert", null)); return }
          catch (e: Exception) { fertig(nein("fehler", e.message)); return }
        fragen(a, "Servicebuch entsperren", c, fertig) {
            JSONObject().put("ok", true).put("benutzer", benutzer).put("geheimnis", String(it.doFinal(b, 12, b.size - 12), Charsets.UTF_8))
        }
    }

    private fun nein(grund: String, text: String?) = JSONObject().put("ok", false).put("grund", grund).put("text", text ?: "")

    /** Abfrage von Android zeigen; danach arbeitet der freigegebene Schlüssel in tun. Meldet sich in jedem Fall genau einmal bei fertig. */
    private fun fragen(a: FragmentActivity, titel: String, c: Cipher, fertig: (JSONObject) -> Unit, tun: (Cipher) -> JSONObject) {
        // Im Hintergrund zeigt Android die Abfrage nicht und meldet sich auch nicht zurück
        if (!a.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || a.supportFragmentManager.isStateSaved) { fertig(nein("abbruch", null)); return }
        val prompt = BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) {
                fertig(try { tun(r.cryptoObject!!.cipher!!) } catch (e: Exception) { nein("fehler", e.message) })
            }
            override fun onAuthenticationError(code: Int, text: CharSequence) {
                fertig(nein(when (code) {
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED, BiometricPrompt.ERROR_TIMEOUT -> "abbruch"
                    BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "gesperrt"
                    else -> "fehler"
                }, text.toString()))
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(titel).setNegativeButtonText("Abbrechen")
            .setAllowedAuthenticators(BIOMETRIC_STRONG).setConfirmationRequired(false).build()
        try { prompt.authenticate(info, BiometricPrompt.CryptoObject(c)) } catch (e: Exception) { fertig(nein("fehler", e.message)) }
    }
}
