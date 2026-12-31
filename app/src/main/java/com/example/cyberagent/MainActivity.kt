package com.example.cyberagent

import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.speech.RecognizerIntent
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class MainActivity : Activity() {
    private lateinit var log: TextView
    private lateinit var commandInput: EditText
    private lateinit var keyInput: EditText
    private lateinit var productInput: EditText
    private lateinit var versionInput: EditText
    private val worker = Executors.newSingleThreadExecutor()
    private val speechCode = 401
    private val pdfCode = 402
    private val ports = listOf(21,22,23,53,80,81,443,445,554,8000,8080,8443,37777,34567)
    private val results = mutableListOf<JSONObject>()
    private val cveResults = mutableListOf<JSONObject>()
    private val prefs by lazy { getSharedPreferences("agent", Context.MODE_PRIVATE) }
    private val alias = "CyberAgentApiKey"
    private var pendingPdf: ByteArray? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20,18,20,14) }
        root.addView(TextView(this).apply { text = "🛡 CyberAgentAI"; textSize = 27f; gravity = Gravity.CENTER; setPadding(0,8,0,4) })
        root.addView(TextView(this).apply { text = "Network • CCTV • CVE • AI • PDF"; textSize = 13f; gravity = Gravity.CENTER })
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0,10,0,8) }
        keyInput = EditText(this).apply { hint = "OpenAI API key (optional, for AI explanations)"; inputType = 129; textSize = 13f }
        content.addView(keyInput)
        val keyRow = row(content)
        keyRow.addView(btn("حفظ مفتاح AI") { saveKey() }, weight())
        keyRow.addView(btn("مسح المفتاح") { prefs.edit().remove("key").remove("iv").apply(); keyInput.setText(""); append("تم حذف المفتاح.") }, weight())
        content.addView(section("فحص الشبكة المحلية"))
        val scanRow = row(content)
        scanRow.addView(btn("اكتشاف الأجهزة والمنافذ") { scanNetwork(true) }, weight())
        scanRow.addView(btn("اكتشاف سريع") { scanNetwork(false) }, weight())
        content.addView(section("تحليل الثغرات CVE — NVD"))
        productInput = EditText(this).apply { hint = "الشركة + المنتج / الموديل (مثال: Dahua DH-XVR)"; textSize = 14f }
        versionInput = EditText(this).apply { hint = "إصدار Firmware / البرنامج (إن وجد)"; textSize = 14f }
        content.addView(productInput); content.addView(versionInput)
        content.addView(btn("ابحث عن الثغرات المعروفة لهذا المنتج") { searchCves() }, LinearLayout.LayoutParams(-1,-2))
        content.addView(TextView(this).apply { text = "تنبيه: نتائج NVD مرشحات أولية. لا تُعد الثغرة مؤكدة إلا بعد مطابقة المنتج والإصدار والشروط."; textSize = 12f; setPadding(4,4,4,8) })
        content.addView(section("التحليل الذكي والتقارير"))
        commandInput = EditText(this).apply { hint = "اسأل AI عن نتائج الفحص..."; textSize = 15f }
        content.addView(commandInput)
        val aiRow = row(content)
        aiRow.addView(btn("تحليل AI") { val k = readKey(); if (k == null) append("أدخل مفتاح OpenAI اختيارياً لتفعيل التحليل السحابي. الفحص المحلي وCVE يعملان بدونه.") else askAi(commandInput.text.toString(), k) }, weight())
        aiRow.addView(btn("🎙 صوت") { startVoice() }, weight())
        val reportRow = row(content)
        reportRow.addView(btn("تصدير PDF") { exportPdf() }, weight())
        reportRow.addView(btn("حفظ JSON") { saveJsonReport() }, weight())
        reportRow.addView(btn("التقارير") { listReports() }, weight())
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        val outputScroll = ScrollView(this).apply { setBackgroundColor(0xFFF1F4F8.toInt()) }
        log = TextView(this).apply { textSize = 13f; setTextIsSelectable(true); setPadding(12,12,12,12); text = "جاهز. ابدأ بفحص شبكتك المحلية، ثم أدخل اسم المنتج وإصدار البرنامج للبحث في NVD." }
        outputScroll.addView(log)
        root.addView(outputScroll, LinearLayout.LayoutParams(-1,0,1.2f))
        setContentView(root)
        keyInput.setText(if (prefs.contains("key")) "••••••••••••••••" else "")
    }

    private fun weight() = LinearLayout.LayoutParams(0,-2,1f)
    private fun row(parent: LinearLayout): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; parent.addView(this) }
    private fun btn(label: String, action: () -> Unit): Button = Button(this).apply { text = label; textSize = 12f; setOnClickListener { action() } }
    private fun section(label: String) = TextView(this).apply { text = label; textSize = 17f; setPadding(4,14,4,4); setTypeface(null, android.graphics.Typeface.BOLD) }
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
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
            val encrypted = cipher.doFinal(raw.toByteArray(Charsets.UTF_8))
            prefs.edit().putString("key", android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP))
                .putString("iv", android.util.Base64.encodeToString(cipher.iv, android.util.Base64.NO_WRAP)).apply()
            keyInput.setText("••••••••••••••••"); append("تم حفظ المفتاح مشفراً في Android Keystore.")
        } catch (e: Exception) { append("تعذر حفظ المفتاح: ${e.message}") }
    }
    private fun readKey(): String? {
        return try {
            val data = prefs.getString("key", null) ?: return null
            val ivText = prefs.getString("iv", null) ?: return null
            val iv = android.util.Base64.decode(ivText, android.util.Base64.NO_WRAP)
            val enc = android.util.Base64.decode(data, android.util.Base64.NO_WRAP)
            Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, getSecretKey(), GCMParameterSpec(128, iv)); String(doFinal(enc), Charsets.UTF_8) }
        } catch (_: Exception) { null }
    }

    private fun startVoice() {
        try { startActivityForResult(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar"); putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث إلى المساعد")
        }, speechCode) } catch (_: Exception) { append("خدمة التعرف على الصوت غير متاحة.") }
    }
    @Deprecated("Compatibility") override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == speechCode && resultCode == RESULT_OK) {
            val s = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            commandInput.setText(s); val k = readKey(); if (k != null) askAi(s,k) else append("تم تحويل الصوت إلى نص. أضف مفتاح AI لتحليل السؤال.")
        } else if (requestCode == pdfCode && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val bytes = pendingPdf ?: return
            try { contentResolver.openOutputStream(uri)?.use { it.write(bytes) }; append("تم تصدير تقرير PDF بنجاح.") }
            catch (e: Exception) { append("تعذر كتابة PDF: ${e.message}") }
            pendingPdf = null
        }
    }

    private fun localPrefix(): String? = try {
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION") val ip = wm.connectionInfo.ipAddress
        if (ip == 0) null else "${ip and 255}.${(ip shr 8) and 255}.${(ip shr 16) and 255}"
    } catch (_: Exception) { null }

    private fun scanNetwork(withPorts: Boolean) {
        append("بدأ الفحص المصرح به للشبكة المحلية. لا يجري استغلال أي خدمة.")
        worker.execute {
            val prefix = localPrefix()
            if (prefix == null) { append("تعذر تحديد عنوان Wi‑Fi. اتصل بالشبكة ثم أعد المحاولة."); return@execute }
            val scanPorts = if (withPorts) ports else listOf(80,443,554,8000,8080,37777,34567)
            val pool = Executors.newFixedThreadPool(40)
            try {
                val tasks = (1..254).map { n -> java.util.concurrent.Callable<JSONObject?> {
                    val ip = "$prefix.$n"; val open = mutableListOf<Int>()
                    for (port in scanPorts) try { Socket().use { it.connect(InetSocketAddress(ip,port),350); synchronized(open) { open.add(port) } } } catch (_: Exception) { }
                    if (open.isEmpty()) null else {
                        val device = JSONObject().put("ip",ip).put("ports",JSONArray(open.sorted())).put("type",classify(open)).put("risk",risk(open))
                        val webPort = listOf(80,8080,8000,81).firstOrNull { it in open }
                        if (webPort != null) fingerprint(device,ip,webPort)
                        device
                    }
                } }
                val futures = pool.invokeAll(tasks,50,TimeUnit.SECONDS)
                val found = futures.mapNotNull { f -> try { if (f.isCancelled) null else f.get() } catch (_: Exception) { null } }.sortedBy { it.optString("ip").substringAfterLast('.').toIntOrNull() ?: 0 }
                synchronized(results) { results.clear(); results.addAll(found) }
                synchronized(cveResults) { cveResults.clear() }
                if (found.isEmpty()) append("انتهى الفحص ولم تُكتشف منافذ مستجيبة ضمن قائمة TCP. قد تمنع الشبكة الاستجابة؛ هذا لا يعني خلوها من الأجهزة.")
                else append("اكتمل الفحص: ${found.size} جهاز/عنوان مستجيب.\n" + found.joinToString("\n") { d ->
                    val ps = d.getJSONArray("ports"); val p = (0 until ps.length()).joinToString(",") { ps.getInt(it).toString() }
                    "${d.optString("ip")} | ${d.optString("type")} | TCP $p | ${d.optString("risk")} | ${d.optString("httpServer", "")}" }
                    + "\n\nمهم: المنافذ المفتوحة أو بصمة الشركة لا تثبت وجود ثغرة. أدخل المنتج والإصدار في قسم CVE للتحقق من المرشحات.")
            } catch (e: Exception) { append("خطأ أثناء الفحص: ${e.message}") }
            finally { pool.shutdownNow() }
        }
    }
    private fun fingerprint(device: JSONObject, ip: String, port: Int) {
        try {
            val c = (URL("http://$ip:$port/").openConnection() as HttpURLConnection).apply { connectTimeout=900; readTimeout=900; instanceFollowRedirects=false; requestMethod="GET" }
            c.connect(); val server = c.getHeaderField("Server") ?: ""; val title = try { c.inputStream.bufferedReader().use { it.readText().take(12000) }.let { Regex("(?i)<title[^>]*>(.*?)</title>").find(it)?.groupValues?.get(1)?.trim().orEmpty() } } catch (_: Exception) { "" }
            if (server.isNotBlank()) device.put("httpServer",server.take(120))
            if (title.isNotBlank()) device.put("webTitle",title.take(120))
            c.disconnect()
        } catch (_: Exception) { }
    }
    private fun classify(p: List<Int>): String = when {
        37777 in p -> "Dahua XVR/NVR محتمل"
        34567 in p -> "XMEye DVR/NVR محتمل"
        554 in p -> "RTSP كاميرا/مسجل محتمل"
        8000 in p -> "خدمة ويب/جهاز مراقبة محتمل (تحقق من البصمة)"
        80 in p || 443 in p || 8080 in p -> "واجهة ويب لجهاز شبكي"
        22 in p -> "جهاز بخدمة SSH"
        else -> "جهاز شبكي غير محدد"
    }
    private fun risk(p: List<Int>): String = when {
        23 in p -> "مرتفع الأولوية: Telnet مفتوح؛ راجع تعطيله"
        21 in p -> "مراجعة: FTP مفتوح؛ تحقق من التشفير"
        445 in p -> "مراجعة: SMB متاح؛ تحقق من الإصدار والجدار الناري"
        554 in p || 37777 in p || 34567 in p -> "مراجعة حماية خدمة كاميرا/مسجل"
        else -> "راجع الحاجة للخدمات المفتوحة والتحديثات"
    }

    private fun searchCves() {
        val product = productInput.text.toString().trim(); val version = versionInput.text.toString().trim()
        if (product.length < 3) { append("أدخل اسم الشركة والمنتج أو الموديل أولاً."); return }
        append("جارٍ البحث في قاعدة NVD الرسمية عن: $product ${version}")
        worker.execute {
            try {
                val q = URLEncoder.encode((product + if (version.isNotBlank()) " $version" else "").take(180), "UTF-8")
                val url = URL("https://services.nvd.nist.gov/rest/json/cves/2.0?keywordSearch=$q&resultsPerPage=30")
                val conn = (url.openConnection() as HttpURLConnection).apply { connectTimeout=15000; readTimeout=25000; setRequestProperty("User-Agent","CyberAgentAI-Android/2.0") }
                val code = conn.responseCode
                if (code !in 200..299) { append("تعذر الوصول إلى NVD (HTTP $code). أعد المحاولة لاحقاً."); conn.disconnect(); return@execute }
                val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }); conn.disconnect()
                val arr = root.optJSONArray("vulnerabilities") ?: JSONArray(); val parsed = mutableListOf<JSONObject>()
                for (i in 0 until arr.length()) {
                    val cve = arr.getJSONObject(i).optJSONObject("cve") ?: continue
                    val id = cve.optString("id")
                    val descs = cve.optJSONArray("descriptions") ?: JSONArray()
                    var desc = "No description"; for (j in 0 until descs.length()) { val d=descs.getJSONObject(j); if (d.optString("lang")=="en") { desc=d.optString("value"); break } }
                    val metrics = cve.optJSONObject("metrics") ?: JSONObject(); var score = -1.0; var severity = "غير محدد"
                    val metricArray = metrics.optJSONArray("cvssMetricV31") ?: metrics.optJSONArray("cvssMetricV30") ?: metrics.optJSONArray("cvssMetricV2")
                    if (metricArray != null && metricArray.length()>0) {
                        val cvss = metricArray.getJSONObject(0).optJSONObject("cvssData")
                        if (cvss != null) { score=cvss.optDouble("baseScore",-1.0); severity=cvss.optString("baseSeverity",if(score>=9) "CRITICAL" else if(score>=7) "HIGH" else if(score>=4) "MEDIUM" else "LOW") }
                    }
                    val cpeMatches = JSONArray()
                    collectCpeMatches(cve.optJSONArray("configurations"), cpeMatches)
                    parsed.add(JSONObject().put("id",id).put("description",desc).put("score",score).put("severity",severity).put("published",cve.optString("published")).put("cpeMatches",cpeMatches).put("url","https://nvd.nist.gov/vuln/detail/$id"))
                }
                synchronized(cveResults) { cveResults.clear(); cveResults.addAll(parsed) }
                val display = parsed.take(20).joinToString("\n\n") { item ->
                    val cpes = item.optJSONArray("cpeMatches") ?: JSONArray()
                    val cpeText = (0 until cpes.length()).joinToString("; ") { n -> cpes.optJSONObject(n)?.optString("criteria", "").orEmpty() + " [startIncl=" + cpes.optJSONObject(n)?.optString("versionStartIncluding", "") + ", startExcl=" + cpes.optJSONObject(n)?.optString("versionStartExcluding", "") + ", endIncl=" + cpes.optJSONObject(n)?.optString("versionEndIncluding", "") + ", endExcl=" + cpes.optJSONObject(n)?.optString("versionEndExcluding", "") + "]" }
                    "${item.optString("id")} | ${item.optString("severity")} | CVSS ${if(item.optDouble("score")<0) "N/A" else item.optDouble("score")}\n${item.optString("description").take(430)}\nCPE: ${cpeText.ifBlank { "لا توجد بيانات CPE في الاستجابة" }}\n${item.optString("url")}"
                }
                append("نتائج NVD: ${parsed.size} سجل مطابق للكلمات المفتاحية.\n" + if(parsed.isEmpty()) "لم تظهر نتائج. جرّب اسم الشركة والموديل أو رقم إصدار آخر." else display + "\n\nتنبيه: بحث الكلمات المفتاحية لا يثبت انطباق CVE على جهازك. راجع CPE والإصدارات المتأثرة في صفحة كل CVE.")
            } catch (e: Exception) { append("فشل بحث CVE: ${e.localizedMessage ?: e.javaClass.simpleName}") }
        }
    }

    private fun collectCpeMatches(configs: JSONArray?, out: JSONArray) {
        if (configs == null) return
        fun walk(value: JSONObject) {
            val matches = value.optJSONArray("cpeMatch")
            if (matches != null) for (i in 0 until matches.length()) {
                val m = matches.optJSONObject(i) ?: continue
                out.put(JSONObject().put("criteria",m.optString("criteria")).put("vulnerable",m.optBoolean("vulnerable")).put("versionStartIncluding",m.optString("versionStartIncluding")).put("versionStartExcluding",m.optString("versionStartExcluding")).put("versionEndIncluding",m.optString("versionEndIncluding")).put("versionEndExcluding",m.optString("versionEndExcluding")))
            }
            val nodes = value.optJSONArray("nodes")
            if (nodes != null) for (i in 0 until nodes.length()) nodes.optJSONObject(i)?.let { walk(it) }
        }
        for (i in 0 until configs.length()) configs.optJSONObject(i)?.let { walk(it) }
    }

    private fun reportText(): String {
        val dev = synchronized(results) { results.map { JSONObject(it.toString()) } }
        val cves = synchronized(cveResults) { cveResults.map { JSONObject(it.toString()) } }
        return buildString {
            append("CyberAgentAI - Network & CCTV Security Assessment\n")
            append("Generated: ${Date()}\nScope: Current local Wi-Fi IPv4 network\n")
            append("\nDISCLAIMER\nThis is a preliminary defensive assessment. Open ports and keyword CVE matches are not proof of exploitable vulnerabilities. Verify exact product, CPE, firmware version and vendor advisories.\n")
            append("\nNETWORK DEVICES (${dev.size})\n")
            dev.forEach { d -> append("${d.optString("ip")} | ${d.optString("type")} | TCP ${d.optJSONArray("ports")?.toString()} | ${d.optString("risk")} | Server ${d.optString("httpServer")} | Title ${d.optString("webTitle")}\n") }
            append("\nNVD CVE KEYWORD MATCHES (${cves.size})\n")
            cves.forEach { c ->
                append("${c.optString("id")} | ${c.optString("severity")} | CVSS ${c.optDouble("score")}\n${c.optString("description")}\n")
                val cm=c.optJSONArray("cpeMatches") ?: JSONArray()
                for (i in 0 until cm.length()) append("CPE: ${cm.optJSONObject(i)?.optString("criteria")} | startIncl ${cm.optJSONObject(i)?.optString("versionStartIncluding")} | startExcl ${cm.optJSONObject(i)?.optString("versionStartExcluding")} | endIncl ${cm.optJSONObject(i)?.optString("versionEndIncluding")} | endExcl ${cm.optJSONObject(i)?.optString("versionEndExcluding")}\n")
                append("${c.optString("url")}\n\n")
            }
            append("\nRecommended actions\n1. Update device firmware from the vendor's official support page.\n2. Disable unused services and restrict management access to trusted LAN hosts.\n3. Use unique strong passwords and MFA where supported.\n4. Do not expose camera/NVR administration ports directly to the Internet.\n5. Confirm CVE applicability against exact model, firmware and CPE.\n")
        }
    }
    private fun saveJsonReport() {
        try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(Date())
            val obj = JSONObject().put("generated",Date().toString()).put("devices",JSONArray(synchronized(results){results.map{JSONObject(it.toString())}})).put("cveMatches",JSONArray(synchronized(cveResults){cveResults.map{JSONObject(it.toString())}})).put("assessment",reportText())
            openFileOutput("CyberAgentAI_$stamp.json",Context.MODE_PRIVATE).use { it.write(obj.toString(2).toByteArray(Charsets.UTF_8)) }
            append("تم حفظ تقرير JSON داخل مساحة التطبيق.")
        } catch(e:Exception) { append("تعذر حفظ JSON: ${e.message}") }
    }
    private fun exportPdf() {
        try {
            val doc = PdfDocument(); val pageWidth=595; val pageHeight=842; val margin=38f; val paint=Paint().apply { textSize=10.5f; isAntiAlias=true }
            val lines = reportText().lines().flatMap { line -> if(line.length<=92) listOf(line) else line.chunked(92) }
            var pageNum=1; var page=doc.startPage(PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNum).create()); var canvas=page.canvas; var y=48f
            fun header() { paint.textSize=15f; paint.isFakeBoldText=true; canvas.drawText("CyberAgentAI Security Report",margin,y,paint); paint.isFakeBoldText=false; paint.textSize=10.5f; y+=26f }
            header()
            for (line in lines) {
                if (y>pageHeight-42) { doc.finishPage(page); pageNum++; page=doc.startPage(PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNum).create()); canvas=page.canvas; y=48f; header() }
                canvas.drawText(line.replace('\t',' '),margin,y,paint); y+=15f
            }
            doc.finishPage(page); val file=java.io.File(cacheDir,"CyberAgentAI_report.pdf"); file.outputStream().use { doc.writeTo(it) }; doc.close()
            pendingPdf=file.readBytes()
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type="application/pdf"; putExtra(Intent.EXTRA_TITLE,"CyberAgentAI_Security_Report.pdf") },pdfCode)
        } catch(e:Exception) { append("تعذر إنشاء PDF: ${e.message}") }
    }
    private fun listReports() { val files=fileList().filter{it.endsWith(".json")}.sortedDescending(); append(if(files.isEmpty()) "لا توجد تقارير JSON محفوظة." else "التقارير المحفوظة:\n"+files.joinToString("\n")) }

    private fun askAi(prompt: String, key: String) {
        val combined = "User question: $prompt\n\nCurrent assessment:\n${reportText().take(16000)}"
        append("جارٍ تحليل نتائج الفحص بواسطة AI...")
        worker.execute {
            try {
                val conn=(URL("https://api.openai.com/v1/chat/completions").openConnection() as HttpURLConnection).apply { requestMethod="POST"; connectTimeout=15000; readTimeout=45000; doOutput=true; setRequestProperty("Authorization","Bearer $key"); setRequestProperty("Content-Type","application/json") }
                val system="You are a defensive network and CCTV security analyst. Answer in Arabic. Separate confirmed observations from hypotheses. CVE keyword matches are candidates only; require exact vendor, product, CPE and affected firmware range before claiming applicability. Never propose exploitation, credential guessing, disruption or unauthorized access. Provide remediation steps."
                val body=JSONObject().put("model","gpt-4o-mini").put("messages",JSONArray().put(JSONObject().put("role","system").put("content",system)).put(JSONObject().put("role","user").put("content",combined)))
                conn.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
                val code=conn.responseCode; val stream=if(code in 200..299) conn.inputStream else conn.errorStream; val response=stream.bufferedReader().use{it.readText()}
                if(code in 200..299) append("تحليل AI:\n"+JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")) else append("خطأ OpenAI HTTP $code. تحقق من المفتاح والرصيد.")
                conn.disconnect()
            } catch(e:Exception) { append("تعذر تحليل AI: ${e.message}") }
        }
    }
    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }
}
