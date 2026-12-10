package de.servicebuch

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore der App (seit 1.5.2): packt das mit dem Passwort eingepackte Schlüsselpaket des Geräts zusätzlich mit einem nicht
 * exportierbaren AES-Schlüssel ein. Eine Kopie der Datenbank lässt sich dadurch außerhalb dieses Geräts nicht offline angreifen.
 * Aufruf aus Python (lib/tresor.py: ks_ein / ks_aus). Fehler werden dort abgefangen – dann bleibt die Anmeldung über den Server.
 */
object Schluesselbund {
    private const val ALIAS = "sb-geraet-v1"

    private fun schluessel(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    /** Text → Base64(IV 12 Byte + Geheimtext mit Prüfwert) */
    @JvmStatic fun einpacken(text: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, schluessel())
        val ct = c.doFinal(text.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv + ct, Base64.NO_WRAP)
    }

    @JvmStatic fun auspacken(b64: String): String {
        val b = Base64.decode(b64, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, schluessel(), GCMParameterSpec(128, b, 0, 12))
        return String(c.doFinal(b, 12, b.size - 12), Charsets.UTF_8)
    }
}
