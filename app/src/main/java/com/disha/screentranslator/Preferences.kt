// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

const val MODEL = "gemini-3.1-flash-lite"
val Context.prefs get() = getSharedPreferences("disha", Context.MODE_PRIVATE)
fun Context.value(name: String, default: String = "") = prefs.getString(name, default) ?: default
fun Context.save(name: String, value: String) = prefs.edit().putString(name, value).apply()
fun Context.number(name: String, default: Int = 0) = prefs.getInt(name, default)
fun Context.save(name: String, value: Int) = prefs.edit().putInt(name, value).apply()
fun Context.tr(en: String, ar: String) = if (resources.configuration.locales[0].language == "ar") ar else en
val Context.target get() = value("target", "ar")
val Context.source get() = value("source", "auto")
val Context.model get() = value("model", MODEL)
val Context.smart get() = number("engine") == 2 || (number("engine") == 0 && number("context") == 1)

object SecureKeyStore {
    private const val ALIAS = "disha.gemini.v1"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey(ALIAS, null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build())
            generateKey()
        }
    }
    @Synchronized fun write(c: Context, token: String) {
        if (token.isBlank()) {
            c.prefs.edit().remove("secret").apply()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        c.save("secret", Base64.encodeToString(cipher.iv + cipher.doFinal(token.toByteArray()), Base64.NO_WRAP))
    }
    @Synchronized fun read(c: Context): String {
        if (c.value("secret").isEmpty()) return ""
        val bytes = Base64.decode(c.value("secret"), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }
}
object Usage {
    @Volatile var session = 0
        private set
    fun today(c: Context) = if (c.value("date") == LocalDate.now().toString()) c.number("requests") else 0
    @Synchronized fun reserve(c: Context) {
        if (c.prefs.getLong("after", 0) > System.currentTimeMillis()) throw ApiProblem(429)
        val count = today(c)
        val limit = c.number("limit")
        if (limit > 0 && count >= limit) throw ApiProblem(-1)
        c.prefs.edit().putString("date", LocalDate.now().toString()).putInt("requests", count + 1).commit()
        session++
    }
}
