package com.aegis.shield.link

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import com.aegis.shield.data.GuardEvent
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Serverless parent <-> child channel: short signed SMS messages.
 * Format: VERO1|type|child|category|detail|app|blocked|ts|mac
 * Only metadata travels (category, site/app name, time). Never message text or photos.
 */
object ParentLink {
    private const val MAGIC = "VERO1"

    private fun clean(s: String, n: Int = 60) = s.replace("|", "/").replace("\n", " ").take(n)

    private fun mac(secret: String, body: String): String {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return m.doFinal(body.toByteArray(Charsets.UTF_8)).take(6).joinToString("") { "%02x".format(it) }
    }

    fun encode(
        secret: String, type: String, child: String, category: String,
        detail: String, app: String, blocked: Boolean, ts: Long, maxDetail: Int = 60
    ): String {
        val body = listOf(
            MAGIC, type, clean(child), category, clean(detail, maxDetail), clean(app),
            if (blocked) "1" else "0", ts.toString()
        ).joinToString("|")
        return body + "|" + mac(secret, body)
    }

    fun decode(secrets: Set<String>, sms: String): GuardEvent? {
        val i = sms.lastIndexOf('|')
        if (i < 0) return null
        val body = sms.substring(0, i)
        val tag = sms.substring(i + 1).trim()
        if (secrets.none { mac(it, body) == tag }) return null
        val p = body.split("|")
        if (p.size < 8) return null
        val cat = if (p[1] == "H") "LINKED" else p[3]
        return GuardEvent(p[7].toLongOrNull() ?: System.currentTimeMillis(), p[2], cat, p[4], p[5], p[6] == "1")
    }

    @Suppress("DEPRECATION")
    private fun legacySms(): SmsManager = SmsManager.getDefault()

    fun send(ctx: Context, phone: String, text: String): Boolean {
        if (phone.isBlank()) return false
        if (ctx.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return false
        return try {
            val sm = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else legacySms()
            sm.sendMultipartTextMessage(phone, null, sm.divideMessage(text), null, null)
            true
        } catch (e: Exception) {
            false
        }
    }
}
