package com.aegis.shield.engine

import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Soroush's brain for the "decision helper". It asks free, key-less public chat endpoints one after another
 * and falls back to the offline helper when none answers (no internet, filtered network, service gone).
 *
 * Privacy: only the text the user typed into the helper is sent, with phone numbers, card numbers, national ids,
 * links and long digit runs removed first. Screen text, messages and detections never use the network.
 * Dangerous topics (self-harm, blackmail, abuse) are answered locally with real help lines, never by the API.
 */
object DecisionAI {
    private class Provider(val name: String, val url: String, val model: String, val auth: String?)

    private val PROVIDERS = listOf(
        Provider("llm7", "https://api.llm7.io/v1/chat/completions", "gpt-4o-mini", "Bearer unused"),
        Provider("pollinations", "https://text.pollinations.ai/openai", "openai-fast", null),
        Provider("ovh", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "Meta-Llama-3_3-70B-Instruct", null),
        Provider("llm7b", "https://api.llm7.io/v1/chat/completions", "gpt-oss-20b", "Bearer unused")
    )

    private const val SYSTEM = "تو «سروش» هستی؛ یک راهنمای ایرانیِ دانا، مهربان و باتجربه، شبیه یک بزرگ‌ترِ خانواده یا معلم دلسوز. " +
        "همیشه به فارسی ساده و گرم و محترمانه (لحن دوستانه، نه رباتی) جواب بده. " +
        "برای تصمیم‌گیری: اول مسئله را در یک جمله روشن کن، بعد دو یا سه گزینه با مزایا و معایب، بعد یک پیشنهاد روشن و یک قدم عملی بعدی. " +
        "گاهی اگر به‌جا بود یک ضرب‌المثل یا بیت کوتاه ایرانی بیاور، ولی زیاده‌روی نکن. " +
        "اگر اطلاعات کم است، یک یا دو سؤال کوتاه بپرس. جواب را کمتر از ۱۴۰ کلمه نگه دار. " +
        "هرگز اطلاعات شخصی، رمز یا شماره کارت نخواه. اگر پای خطر جانی، آزار، اخاذی یا کلاهبرداری در میان بود، " +
        "آرام بگو با خانواده یا شماره‌های ۱۱۰ و ۱۲۳ و ۱۴۸۰ صحبت کند. در مسائل مالی و حقوقی و پزشکی قطعی‌گویی نکن."

    private val history = ArrayList<Pair<String, String>>()
    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())

    // ---- privacy

    private val RE_URL = Regex("(?i)(https?://|www\\.)\\S+")
    private val RE_DIGITS = Regex("[0-9۰-۹٠-٩](?:[ \\-]?[0-9۰-۹٠-٩]){6,}")
    private val RE_MAIL = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+")

    fun redact(s: String): String =
        s.replace(RE_URL, "[لینک]").replace(RE_MAIL, "[ایمیل]").replace(RE_DIGITS, "[عدد]").take(900)

    // ---- local safety gate

    /** Returns a ready local answer for sensitive topics, or null when the API may be used. */
    fun localGate(q: String): String? {
        val vs = ContentGuard.evaluateAll(q, Source.TYPED, "helper", true)
        val v = vs.firstOrNull { it.category in GATED && it.score >= 45 } ?: return null
        val m = Copy.forRole(false, v.category)
        val lines = Helplines.forCategory(v.category, false).joinToString("\n") { "• " + it.first + ": " + it.second }
        return m.emoji + " " + m.title + "\n\n" + m.body + (if (lines.isNotBlank()) "\n\n" + lines else "")
    }

    private val GATED = setOf(
        Category.WELLBEING, Category.SEXTORTION, Category.EXTORTION, Category.GROOMING, Category.THREAT
    )

    // ---- network

    private fun call(p: Provider, msgs: JSONArray): String? {
        var c: HttpURLConnection? = null
        try {
            c = URL(p.url).openConnection() as HttpURLConnection
            c.connectTimeout = 5000
            c.readTimeout = 14000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            if (p.auth != null) c.setRequestProperty("Authorization", p.auth)
            val body = JSONObject().put("model", p.model).put("messages", msgs)
                .put("temperature", 0.6).put("max_tokens", 420).put("stream", false)
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            if (c.responseCode !in 200..299) return null
            val txt = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val out = JSONObject(txt).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").optString("content", "")
            return clean(out)
        } catch (e: Exception) {
            return null
        } finally {
            try { c?.disconnect() } catch (e: Exception) { }
        }
    }

    private fun clean(s: String): String? {
        var t = s.replace(Regex("(?s)<think>.*?</think>"), "").trim()
        t = t.replace("**", "").replace("###", "").replace("##", "").replace(Regex("(?m)^#+\\s*"), "").trim()
        if (t.length < 12) return null
        // keep Persian answers only: an answer with almost no Persian letters is not what we asked for
        val fa = t.count { it in '\u0600'..'\u06FF' }
        if (fa < t.length / 4) return null
        if (t.contains("Pollinations", true) || t.contains("deprecated", true) || t.contains("rate limit", true)) return null
        return t
    }

    /** Blocking call: never run on the main thread. */
    fun answerBlocking(raw: String): String {
        val q = raw.trim()
        if (q.isBlank()) return DecisionSupport.answer(q)
        localGate(q)?.let { return it }
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", SYSTEM))
        synchronized(history) {
            for ((u, a) in history.takeLast(3)) {
                msgs.put(JSONObject().put("role", "user").put("content", u))
                msgs.put(JSONObject().put("role", "assistant").put("content", a))
            }
        }
        val clean = redact(q)
        msgs.put(JSONObject().put("role", "user").put("content", clean))
        for (p in PROVIDERS) {
            val r = call(p, msgs)
            if (r != null) {
                synchronized(history) { history.add(Pair(clean, r.take(600))); while (history.size > 6) history.removeAt(0) }
                return r
            }
        }
        return DecisionSupport.answer(q)
    }

    /** Asks in the background and delivers the answer on the main thread. */
    fun ask(q: String, done: (String) -> Unit) {
        io.execute {
            val r = try { answerBlocking(q) } catch (e: Exception) { DecisionSupport.answer(q) }
            ui.post { done(r) }
        }
    }
}
