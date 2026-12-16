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
import android.provider.SearchManager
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

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(0xFF101418.toInt())
        }

        fun label(text: String, size: Float = 16f): TextView =
            TextView(this).apply {
                this.text = text
                textSize = size
                setTextColor(0xFFFFFFFF.toInt())
                setPadding(0, 10, 0, 10)
            }

        fun button(text: String, action: () -> Unit) {
            root.addView(Button(this).apply {
                this.text = text
                setOnClickListener { action() }
            })
        }

        root.addView(label("GRAG | دستیار روزانه", 23f))
        root.addView(label("پرسش آفلاین، یادآوری، کارهای روزانه و جست‌وجوی آنلاین"))

        query = EditText(this).apply {
            hint = "سؤالت یا عنوان کار را بنویس..."
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFFAAAAAA.toInt())
            setSingleLine(false)
            minLines = 2
        }
        root.addView(query)

        answerView = label("پاسخ دستیار اینجا نمایش داده می‌شود.")
        root.addView(answerView)

        button("پاسخ آفلاین") { answerOffline() }
        button("خواندن پاسخ با صدا") {
            tts?.speak(answerView.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "grag_answer")
        }
        button("ورودی صوتی") { startVoice() }
        button("جست‌وجوی آنلاین در مرورگر") { searchOnline() }

        root.addView(label("کارهای من", 20f))
        button("ثبت کار") { addTask() }
        tasksView = label("")
        root.addView(tasksView)
        refreshTasks()

        root.addView(label("یادآوری", 20f))
        val minutes = EditText(this).apply {
            hint = "چند دقیقه دیگر؟ مثلا 30"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setTextColor(0xFFFFFFFF.toInt())
        }
        root.addView(minutes)
        button("تنظیم یادآوری") {
            val value = minutes.text.toString().toLongOrNull()
            if (value == null || value < 1) {
                answerView.text = "لطفاً تعداد دقیقه معتبر وارد کن."
            } else {
                scheduleReminder(value, query.text.toString().ifBlank { "یادآوری GRAG" })
            }
        }

        button("بستن دستیار") { finish() }
        setContentView(ScrollView(this).apply { addView(root) })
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
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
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
