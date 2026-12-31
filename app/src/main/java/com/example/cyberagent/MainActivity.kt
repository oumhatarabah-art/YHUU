package com.example.cyberagent

import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.speech.RecognizerIntent
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class MainActivity : Activity() {
    private lateinit var log: TextView
    private lateinit var input: EditText
    private lateinit var keyInput: EditText
    private val worker = Executors.newSingleThreadExecutor()
    private val speechCode = 401
    private val ports = listOf(21,22,23,53,80,81,443,554,8000,8080,8443,37777,34567)
    private val results = mutableListOf<JSONObject>()
    private val prefs by lazy { getSharedPreferences("agent", Context.MODE_PRIVATE) }
    private val alias = "CyberAgentApiKey"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22,24,22,16) }
        root.addView(TextView(this).apply { text = "🛡 Cyber Agent AI"; textSize = 25f; gravity = Gravity.CENTER })
        root.addView(TextView(this).apply { text = "فحص دفاعي للشبكة المحلية — لا يعمل في الخلفية"; textSize = 13f; gravity = Gravity.CENTER })
        keyInput = EditText(this).apply { hint = "مفتاح OpenAI API (اختياري)"; inputType = 129; textSize = 13f }
        root.addView(keyInput)
        val keyRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        keyRow.addView(Button(this).apply { text = "حفظ المفتاح"; setOnClickListener { saveKey(); append("تم حفظ المفتاح مشفراً على هذا الجهاز.") } }, LinearLayout.LayoutParams(0,-2,1f))
        keyRow.addView(Button(this).apply { text = "مسح المفتاح"; setOnClickListener { prefs.edit().remove("key").remove("iv").apply(); keyInput.setText(""); append("تم حذف المفتاح المحفوظ.") } }, LinearLayout.LayoutParams(0,-2,1f))
        root.addView(keyRow)
        val commandRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        commandRow.addView(Button(this).apply { text = "إرسال"; setOnClickListener { runCommand(input.text.toString()) } }, LinearLayout.LayoutParams(0,-2,1f))
        commandRow.addView(Button(this).apply { text = "🎙 صوت"; setOnClickListener { startVoice() } }, LinearLayout.LayoutParams(0,-2,1f))
        root.addView(commandRow)
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actionRow.addView(Button(this).apply { text = "اكتشاف + تحليل"; setOnClickListener { scanNetwork() } }, LinearLayout.LayoutParams(0,-2,1f))
        actionRow.addView(Button(this).apply { text = "فحص المنافذ"; setOnClickListener { scanNetwork(true) } }, LinearLayout.LayoutParams(0,-2,1f))
        root.addView(actionRow)
        val reportRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        reportRow.addView(Button(this).apply { text = "حفظ التقرير"; setOnClickListener { saveReport() } }, LinearLayout.LayoutParams(0,-2,1f))
        reportRow.addView(Button(this).apply { text = "التقارير المحفوظة"; setOnClickListener { listReports() } }, LinearLayout.LayoutParams(0,-2,1f))
        root.addView(reportRow)
        input = EditText(this).apply { hint = "اكتب أمرك بالعربية..."; textSize = 16f }
        root.addView(input)
        val scroll = ScrollView(this)
        log = TextView(this).apply { textSize = 14f; text = "جاهز. أمثلة: اكتشف الأجهزة، حلل الكاميرات، افحص المنافذ، احفظ التقرير."; setPadding(4,12,4,12) }
        scroll.addView(log); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        keyInput.setText(if (prefs.contains("key")) "••••••••••••••••" else "")
    }

    private fun append(s: String) { runOnUiThread { log.append("\n\n$s") } }

    private fun getSecretKey(): SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }
    private fun saveKey() {
        val raw = keyInput.text.toString().trim()
        if (raw.isBlank() || raw.startsWith("••")) { append("أدخل مفتاحاً جديداً أولاً."); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
        val encrypted = cipher.doFinal(raw.toByteArray(Charsets.UTF_8))
        prefs.edit().putString("key", android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP))
            .putString("iv", android.util.Base64.encodeToString(cipher.iv, android.util.Base64.NO_WRAP)).apply()
        keyInput.setText("••••••••••••••••")
    }
    private fun readKey(): String? = try {
        val data = prefs.getString("key", null) ?: return null
        val iv = android.util.Base64.decode(prefs.getString("iv", ""), android.util.Base64.NO_WRAP)
        val enc = android.util.Base64.decode(data, android.util.Base64.NO_WRAP)
        Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, getSecretKey(), GCMParameterSpec(128, iv)); String(doFinal(enc), Charsets.UTF_8) }
    } catch (_: Exception) { null }

    private fun startVoice() {
        try { startActivityForResult(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar"); putExtra(RecognizerIntent.EXTRA_PROMPT, "أعط أمرك للوكيل")
        }, speechCode) } catch (_: Exception) { append("خدمة التعرف على الصوت غير متاحة.") }
    }
    @Deprecated("Compatibility") override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == speechCode && resultCode == RESULT_OK) {
            val s = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty(); input.setText(s); runCommand(s)
        }
    }
    private fun runCommand(command: String) {
        val c = command.lowercase(Locale.ROOT)
        when {
            c.contains("اكتشف") || c.contains("الأجهزة") || c.contains("اجهزة") || c.contains("كامير") || c.contains("دهوا") || c.contains("dahua") -> scanNetwork(c.contains("منفذ") || c.contains("كامير") || c.contains("دهوا") || c.contains("dahua"))
            c.contains("منافذ") || c.contains("منفذ") -> scanNetwork(true)
            c.contains("تقرير") -> listReports()
            else -> { val key = readKey(); if (key == null) append("احفظ مفتاح API أولاً لتفعيل التحليل اللغوي، أو استخدم أزرار الفحص.") else askAi(command, key) }
        }
    }
    private fun localPrefix(): String? {
        return try {
            val wm = getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION") val ip = wm.connectionInfo.ipAddress
            if (ip == 0) null else "${ip and 255}.${(ip shr 8) and 255}.${(ip shr 16) and 255}"
        } catch (_: Exception) { null }
    }

    private fun scanNetwork(withPorts: Boolean = true) {
        append("بدأ فحص شبكة Wi‑Fi المحلية /24. افحص فقط شبكة تملكها أو لديك إذن صريح لاختبارها.")
        worker.execute {
            val prefix = localPrefix() ?: run { append("تعذر تحديد شبكة Wi‑Fi؛ تأكد من الاتصال بها."); return@execute }
            val found = mutableListOf<JSONObject>()
            for (n in 1..254) {
                val ip = "$prefix.$n"
                val open = mutableListOf<Int>()
                // TCP probes help discover devices that do not answer ICMP.
                val probes = if (withPorts) ports else listOf(80,443,554,37777)
                for (p in probes) try { Socket().use { it.connect(InetSocketAddress(ip,p),170); open.add(p) } } catch (_: Exception) {}
                val alive = open.isNotEmpty() || try { InetAddress.getByName(ip).isReachable(120) } catch (_: Exception) { false }
                if (alive) found.add(JSONObject().put("ip",ip).put("ports",JSONArray(open)).put("type",classify(open)).put("risk",risk(open)))
            }
            synchronized(results) { results.clear(); results.addAll(found) }
            if (found.isEmpty()) append("لم يتم اكتشاف أجهزة مستجيبة. قد تحجب الأجهزة الفحص أو يمنع Android بعض أساليب الاكتشاف؛ النتيجة لا تثبت خلو الشبكة من الأجهزة.")
            else {
                val summary = found.joinToString("\n") { "${it.getString("ip")} — ${it.getString("type")} — منافذ: ${it.getJSONArray("ports").let { a -> (0 until a.length()).joinToString(",") { i -> a.getInt(i).toString() }.ifBlank { "لا توجد منافذ معروفة مفتوحة" } }} — ${it.getString("risk")}" }
                append("اكتمل الفحص: ${found.size} جهاز مستجيب.\n$summary\n\nتحليل تلقائي: ${found.count { it.getString("type").contains("كاميرا") }} جهاز/خدمة كاميرا محتملة. المنافذ المفتوحة مؤشرات تعريف وليست ثغرات مؤكدة.")
            }
        }
    }
    private fun classify(p: List<Int>): String = when {
        37777 in p -> "Dahua XVR/NVR محتمل (منفذ خدمة Dahua)"
        554 in p -> "كاميرا أو خادم RTSP محتمل"
        34567 in p -> "مسجل/كاميرا من عائلة XMEye محتمل"
        80 in p || 443 in p || 8000 in p || 8080 in p -> "واجهة ويب/جهاز شبكي؛ قد يكون كاميرا أو راوتر"
        22 in p -> "جهاز بخدمة SSH"
        else -> "جهاز شبكي غير محدد"
    }
    private fun risk(p: List<Int>): String = when {
        23 in p -> "تنبيه: Telnet مفتوح — يفضّل تعطيله إن لم تكن تحتاجه"
        21 in p -> "تنبيه: FTP مفتوح — راجع الحاجة والتشفير"
        37777 in p || 554 in p -> "راجع كلمة المرور وتحديث البرنامج الثابت ومنع الوصول من الإنترنت"
        p.isNotEmpty() -> "راجع الخدمات المفتوحة وحدّث الجهاز"
        else -> "لا توجد مؤشرات منافذ ضمن قائمة الفحص"
    }
    private fun saveReport() {
        val snapshot = synchronized(results) { results.map { JSONObject(it.toString()) } }
        if (snapshot.isEmpty()) { append("لا توجد نتائج لحفظها. نفّذ الفحص أولاً."); return }
        try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val report = JSONObject().put("created", Date().toString()).put("scope", "local Wi-Fi IPv4 /24")
                .put("devices", JSONArray(snapshot)).put("note", "النتائج أولية ولا تمثل تدقيق ثغرات شامل")
            openFileOutput("security_report_$stamp.json", Context.MODE_PRIVATE).use { it.write(report.toString(2).toByteArray()) }
            append("تم حفظ التقرير داخل مساحة التطبيق الخاصة: security_report_$stamp.json")
        } catch (e: Exception) { append("تعذر حفظ التقرير: ${e.message}") }
    }
    private fun listReports() {
        val files = fileList().filter { it.startsWith("security_report_") }.sortedDescending()
        append(if (files.isEmpty()) "لا توجد تقارير محفوظة بعد." else "التقارير المحفوظة:\n" + files.joinToString("\n"))
    }
    private fun askAi(prompt: String, key: String) {
        append("يتم تحليل الأمر عبر OpenAI...")
        worker.execute {
            try {
                val conn = (URL("https://api.openai.com/v1/chat/completions").openConnection() as HttpURLConnection).apply {
                    requestMethod="POST"; connectTimeout=15000; readTimeout=30000; doOutput=true
                    setRequestProperty("Authorization","Bearer $key"); setRequestProperty("Content-Type","application/json")
                }
                val sys = "أنت محلل أمن شبكات دفاعي. أجب بالعربية. لا تخمّن الثغرات من المنافذ وحدها. 37777 قد يشير إلى Dahua و554 إلى RTSP لكنهما ليسا إثباتاً. اقترح إجراءات آمنة فقط ولا تخمّن كلمات مرور أو تستغل أو تعطل الأجهزة."
                val body = JSONObject().put("model","gpt-4o-mini").put("messages",JSONArray()
                    .put(JSONObject().put("role","system").put("content",sys)).put(JSONObject().put("role","user").put("content",prompt)))
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code=conn.responseCode; val stream=if(code in 200..299) conn.inputStream else conn.errorStream
                val response=stream.bufferedReader().use { it.readText() }
                if(code in 200..299) append("تحليل الوكيل:\n"+JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"))
                else append("خطأ API ($code). تحقق من المفتاح والرصيد وصلاحيات المشروع.")
                conn.disconnect()
            } catch(e:Exception) { append("تعذر الاتصال: ${e.message}") }
        }
    }
    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }
}
