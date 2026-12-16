package com.aegis.shield.daily

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.speech.tts.TextToSpeech
import android.app.SearchManager
import com.aegis.shield.ui.MascotView
import android.view.Gravity
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DailyAssistantActivity : ComponentActivity() {
    private lateinit var query: EditText
    private lateinit var answerView: TextView
    private lateinit var tasksView: TextView
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private val prefs by lazy { getSharedPreferences("grag_daily", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createChannel()
        tts = TextToSpeech(this) { }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 22)
        }


        fun dp(value: Int): Int =
            (value * resources.displayMetrics.density).toInt()

        fun label(text: String, size: Float = 14f, color: Int = 0xFFF3F6FC.toInt()) =
            TextView(this).apply {
                this.text = text
                textSize = size
                setTextColor(color)
                setPadding(0, dp(6), 0, dp(6))
            }

        fun card(title: String, vararg views: android.view.View): LinearLayout {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(13), dp(16), dp(15))
                background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    intArrayOf(0xFF202849.toInt(), 0xFF141B35.toInt())
                ).apply {
                    cornerRadius = dp(22).toFloat()
                    setStroke(dp(1), 0x557F8DCE)
                }
            }
            box.addView(label(title, 17f, 0xFF45E3C8.toInt()))
            views.forEach { box.addView(it) }
            return box
        }

        fun action(parent: LinearLayout, title: String, run: () -> Unit) {
            val button = TextView(this).apply {
                text = title
                gravity = Gravity.CENTER
                textSize = 14f
                setTextColor(0xFF101426.toInt())
                setPadding(dp(10), dp(13), dp(10), dp(13))
                background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(0xFF45E3C8.toInt(), 0xFF9A8CFF.toInt())
                ).apply { cornerRadius = dp(15).toFloat() }
                setOnClickListener { run() }
            }
            parent.addView(button, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(8)
            })
        }

        fun styledInput(hintText: String, multiline: Boolean = false) =
            EditText(this).apply {
                hint = hintText
                textSize = 14f
                setTextColor(0xFFF3F6FC.toInt())
                setHintTextColor(0xFFA5B1CC.toInt())
                setPadding(dp(13), dp(11), dp(13), dp(11))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF0D142A.toInt())
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), 0x557F8DCE)
                }
                setSingleLine(!multiline)
                if (multiline) minLines = 2
            }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(20), dp(18), dp(26))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF0B1022.toInt(), 0xFF151D3B.toInt(), 0xFF0A1022.toInt())
            )
        }

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(18), dp(16), dp(18))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF34336D.toInt(), 0xFF172D49.toInt(), 0xFF123C46.toInt())
            ).apply {
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), 0x668D9BFF)
            }
        }
        hero.addView(MascotView(this), LinearLayout.LayoutParams(dp(92), dp(92)))
        hero.addView(label("GRAG", 26f, 0xFFFFFFFF.toInt()).apply {
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        hero.addView(label("دستیار هوشمند روزانه", 15f, 0xFFD4DDF5.toInt()).apply {
            gravity = Gravity.CENTER
        })
        hero.addView(label("سؤال بپرس، برنامه‌ریزی کن و کارهایت را مدیریت کن.", 12f, 0xFFA5B1CC.toInt()).apply {
            gravity = Gravity.CENTER
        })
        root.addView(hero)

        query = styledInput("سؤالت یا عنوان کارت را اینجا بنویس...", true)
        answerView = label("سلام! آماده‌ام کمکت کنم.")
        val ask = card("گفت‌وگو با GRAG", query, answerView)
        action(ask, "پاسخ آفلاین") { answerOffline() }
        action(ask, "جست‌وجوی آنلاین") { searchOnline() }
        root.addView(ask, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        val voice = card("دستیار صوتی",
            label("با صدایت با GRAG صحبت کن یا پاسخ را بشنو.", 13f))
        action(voice, "🎙 شروع گفت‌وگو") { startVoice() }
        action(voice, "🔊 خواندن پاسخ") {
            tts?.speak(answerView.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "grag_answer")
        }
        root.addView(voice, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        tasksView = label("هنوز کاری ثبت نشده.")
        val tasks = card("کارهای من", tasksView)
        action(tasks, "＋ ثبت کار جدید") { addTask() }
        root.addView(tasks, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        refreshTasks()

        val minutes = styledInput("چند دقیقه دیگر؟ مثلاً ۳۰").apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val reminder = card("یادآوری",
            label("برای کارها و قرارهایت یادآور تنظیم کن.", 13f), minutes)
        action(reminder, "تنظیم یادآوری") {
            val value = minutes.text.toString().toLongOrNull()
            if (value == null || value < 1) {
                answerView.text = "لطفاً تعداد دقیقه معتبر وارد کن."
            } else {
                scheduleReminder(value, query.text.toString().ifBlank { "یادآوری GRAG" })
            }
        }
        root.addView(reminder, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val close = label("بستن دستیار", 13f, 0xFFA5B1CC.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(12))
            setOnClickListener { finish() }
        }
        root.addView(close)
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(root)
        })

    }

    private fun answerOffline() {
        val q = query.text.toString().trim()
        if (q.isBlank()) {
            answerView.text = "سؤالت را بنویس."
            return
        }

        val result = when {
            q.contains("ساعت") || q.contains("زمان") ->
                "ساعت محلی دستگاه: " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

            q.contains("تاریخ") || q.contains("امروز") ->
                "تاریخ دستگاه: " + SimpleDateFormat("EEEE، yyyy/MM/dd", Locale.getDefault()).format(Date())

            else -> {
                val regex = Regex("""(-?\d+(?:\.\d+)?)\s*([+\-*/])\s*(-?\d+(?:\.\d+)?)""")
                val match = regex.find(q)
                if (match != null) {
                    val a = match.groupValues[1].toDouble()
                    val op = match.groupValues[2]
                    val b = match.groupValues[3].toDouble()
                    when (op) {
                        "+" -> "نتیجه: ${a + b}"
                        "-" -> "نتیجه: ${a - b}"
                        "*" -> "نتیجه: ${a * b}"
                        "/" -> if (b == 0.0) "تقسیم بر صفر ممکن نیست." else "نتیجه: ${a / b}"
                        else -> "این پرسش در حالت آفلاین پشتیبانی نمی‌شود."
                    }
                } else {
                    "در حالت آفلاین می‌توانم ساعت، تاریخ، محاسبات ساده و کارهای ثبت‌شده را مدیریت کنم. برای اطلاعات دیگر از جست‌وجوی آنلاین استفاده کن."
                }
            }
        }
        answerView.text = result
    }

    private fun searchOnline() {
        val q = query.text.toString().trim()
        if (q.isBlank()) {
            answerView.text = "ابتدا عبارت جست‌وجو را بنویس."
            return
        }
        try {
            val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q)
            startActivity(intent)
        } catch (_: Exception) {
            val url = "https://www.google.com/search?q=" +
                java.net.URLEncoder.encode(q, "UTF-8")
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        }
    }

    private fun addTask() {
        val task = query.text.toString().trim()
        if (task.isBlank()) {
            answerView.text = "عنوان کار را ابتدا بنویس."
            return
        }
        val list = try { JSONArray(prefs.getString("tasks", "[]")) } catch (_: Exception) { JSONArray() }
        list.put(task)
        prefs.edit().putString("tasks", list.toString()).apply()
        query.setText("")
        refreshTasks()
        answerView.text = "کار ذخیره شد."
    }

    private fun refreshTasks() {
        val list = try { JSONArray(prefs.getString("tasks", "[]")) } catch (_: Exception) { JSONArray() }
        val text = StringBuilder()
        for (i in 0 until list.length()) text.append("${i + 1}. ${list.optString(i)}\n")
        tasksView.text = if (text.isEmpty()) "هنوز کاری ثبت نشده." else text.toString()
    }

    private fun scheduleReminder(minutes: Long, message: String) {
        val alarm = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, ReminderReceiver::class.java).putExtra("message", message)
        val pending = PendingIntent.getBroadcast(
            this, System.currentTimeMillis().toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarm.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + minutes * 60_000L,
            pending
        )
        answerView.text = "یادآوری برای $minutes دقیقه دیگر تنظیم شد."
    }

    private fun startVoice() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 23)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            answerView.text = "سرویس تشخیص گفتار روی دستگاه در دسترس نیست."
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { answerView.text = "گوش می‌دهم..." }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) { answerView.text = "تشخیص صدا انجام نشد. دوباره امتحان کن." }
                override fun onResults(results: Bundle?) {
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!words.isNullOrEmpty()) {
                        query.setText(words[0])
                        answerOffline()
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            })
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                "grag_reminders", "یادآوری‌های GRAG", NotificationManager.IMPORTANCE_HIGH
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 23 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startVoice()
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}

class ReminderReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val message = intent.getStringExtra("message") ?: "زمان یادآوری است."
        val notification = NotificationCompat.Builder(context, "grag_reminders")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("یادآوری GRAG")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            androidx.core.app.NotificationManagerCompat.from(context).notify(
                System.currentTimeMillis().toInt(), notification
            )
        } catch (_: SecurityException) { }
    }
}
