package com.aegis.shield.link

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import com.aegis.shield.data.GuardEvent
import com.aegis.shield.data.Prefs
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.Copy
import com.aegis.shield.util.Fa
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Serverless child -> parent channel: a clear Persian SMS that anyone can read, with one signed
 * line at the end that the grag app on the parent phone checks.
 * The signed line is:  #G2|type|CATEGORY|blocked|time|child|app|mac
 */
object ParentLink {
    private const val TAG = "#G2|"

    private fun clean(s: String, n: Int): String =
        s.replace("|", "/").replace("\n", " ").replace("#", "").trim().take(n)

    private fun mac(secret: String, body: String): String {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return m.doFinal(body.toByteArray(Charsets.UTF_8)).take(6).joinToString("") { "%02x".format(it) }
    }

    private fun sign(secret: String, type: String, cat: String, blocked: Boolean, ts: Long, who: String, app: String): String {
        val body = listOf("G2", type, cat, if (blocked) "1" else "0", ts.toString(), who, app).joinToString("|")
        return "#" + body + "|" + mac(secret, body)
    }

    /** A danger alert. [evidence] is the short suspicious phrase (empty for categories that never quote text). */
    fun encodeAlert(
        secret: String, child: String, cat: Category, evidence: String, reason: String,
        app: String, blocked: Boolean, ts: Long
    ): String {
        val who = clean(child, 20)
        val where = clean(app, 22)
        val sb = StringBuilder()
        sb.append(if (cat.severity >= 4) "🚨 هشدار فوری گراگ" else "⚠️ هشدار گراگ").append('\n')
        sb.append("فرزند: ").append(who).append('\n')
        sb.append("خطر: ").append(cat.fa).append('\n')
        sb.append("کجا: ").append(where).append("، ").append(Fa.time(ts)).append('\n')
        val seen = clean(evidence, 80)
        if (seen.isNotEmpty()) sb.append("دیده شد: «").append(seen).append("»\n")
        else if (reason.isNotBlank()) sb.append("دلیل: ").append(clean(reason, 70)).append('\n')
        if (cat != Category.TAMPER && cat != Category.APPWATCH) {
            sb.append("اقدام: ").append(if (blocked) "صفحه مسدود شد" else "به فرزند هشدار داده شد").append('\n')
        }
        sb.append("چه کنید: ").append(Copy.parentAdvice(cat)).append('\n')
        sb.append(sign(secret, "A", cat.name, blocked, ts, who, where))
        return sb.toString()
    }

    fun encodeReport(secret: String, child: String, report: String, ts: Long): String {
        val who = clean(child, 20)
        val sb = StringBuilder()
        sb.append("🌙 گزارش شبانه‌ی گراگ\n")
        sb.append("فرزند: ").append(who).append('\n')
        for (part in report.split("؛")) {
            val t = clean(part, 90)
            if (t.isNotEmpty()) sb.append("• ").append(t).append('\n')
        }
        sb.append(sign(secret, "R", Category.REPORT.name, false, ts, who, "گزارش"))
        return sb.toString()
    }

    fun encodeHello(secret: String, child: String, ts: Long): String {
        val who = clean(child, 20)
        return "🔗 گراگ: گوشی «" + who + "» به شما وصل شد. از این پس هشدارهای ایمنی او به همین شماره پیامک می‌شود.\n" +
            sign(secret, "H", Category.LINKED.name, false, ts, who, "اتصال")
    }

    /** Reads a message. Returns null when it is not ours or the signature is wrong. */
    fun decode(secrets: Set<String>, sms: String): GuardEvent? {
        val i = sms.lastIndexOf(TAG)
        if (i < 0) return null
        val tail = sms.substring(i + 1).trim()
        val j = tail.lastIndexOf('|')
        if (j < 0) return null
        val body = tail.substring(0, j)
        val tag = tail.substring(j + 1).trim()
        if (secrets.none { mac(it, body) == tag }) return null
        val p = body.split("|")
        if (p.size < 7) return null
        val type = p[1]
        val cat = if (type == "H") Category.LINKED.name else p[2]
        val ts = p[4].toLongOrNull() ?: System.currentTimeMillis()
        val readable = sms.substring(0, i)
        var detail = ""
        if (type == "R") {
            detail = readable.lines().filter { it.startsWith("•") }.joinToString("؛") { it.removePrefix("•").trim() }
        } else {
            for (line in readable.lines()) {
                if (line.startsWith("دیده شد:")) {
                    detail = line.removePrefix("دیده شد:").trim().trim('«', '»')
                } else if (line.startsWith("دلیل:") && detail.isEmpty()) {
                    detail = line.removePrefix("دلیل:").trim()
                }
            }
        }
        return GuardEvent(ts, p[5], cat, detail, p[6], p[3] == "1")
    }

    @Suppress("DEPRECATION")
    private fun legacySms(): SmsManager = SmsManager.getDefault()

    fun send(ctx: Context, phone: String, text: String): Boolean {
        if (phone.isBlank()) return false
        if (ctx.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            Prefs.get(ctx).enqueueSms(phone, text)
            return false
        }
        return try {
            val sm = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else legacySms()
            sm.sendMultipartTextMessage(phone, null, sm.divideMessage(text), null, null)
            true
        } catch (e: Exception) {
            Prefs.get(ctx).enqueueSms(phone, text)
            false
        }
    }

    /** Sends whatever could not go out earlier (no signal, no SIM). */
    fun flushOutbox(ctx: Context) {
        val items = Prefs.get(ctx).takeOutbox()
        for (item in items) send(ctx, item.first, item.second)
    }
}
