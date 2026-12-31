package com.example.bridge

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast
import com.example.service.TtsForegroundService
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class NovelTtsBridge(
    private val context: Context,
    private val getService: () -> TtsForegroundService?,
    private val getWebView: () -> WebView?
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        activeBridge = this
    }

    var onUtteranceEvent: ((event: String, utteranceId: String) -> Unit)? = null
    var onTranslationStatusChange: ((status: String, lang: String) -> Unit)? = null

    fun attachServiceListener() {
        activeBridge = this
        val service = getService() ?: TtsForegroundService.instance ?: return
        service.onUtteranceEvent = { event, utteranceId ->
            val cleanId = utteranceId.removePrefix("web_utt_")
            val js = "if (window.__android_tts_callback) { window.__android_tts_callback(${JSONObject.quote(event)}, ${JSONObject.quote(cleanId)}); }"
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                getWebView()?.evaluateJavascript(js, null)
            } else {
                mainHandler.post {
                    getWebView()?.evaluateJavascript(js, null)
                }
            }
        }
    }

    fun onNextFromNotification() {
        mainHandler.post {
            getWebView()?.evaluateJavascript("""
                (function() {
                    if (window.__android_tts_next && typeof window.__android_tts_next === 'function') {
                        return window.__android_tts_next();
                    }
                    return false;
                })();
            """.trimIndent(), null)
        }
    }

    fun onNextChapterFromService() {
        mainHandler.post {
            getWebView()?.evaluateJavascript("""
                (function() {
                    if (window.__novel_auto_next_chapter_or_page && typeof window.__novel_auto_next_chapter_or_page === 'function') {
                        return window.__novel_auto_next_chapter_or_page();
                    }
                    return false;
                })();
            """.trimIndent(), null)
        }
    }

    fun onPrevFromNotification() {
        mainHandler.post {
            getWebView()?.evaluateJavascript("""
                (function() {
                    if (window.__android_tts_prev && typeof window.__android_tts_prev === 'function') {
                        return window.__android_tts_prev();
                    }
                    return false;
                })();
            """.trimIndent(), null)
        }
    }

    fun simulateNativeTouchOnWebView() {
        mainHandler.post {
            val wv = getWebView() ?: return@post
            try {
                val now = SystemClock.uptimeMillis()
                val x = (wv.width.takeIf { it > 0 } ?: 400) / 2f
                val y = (wv.height.takeIf { it > 0 } ?: 600) / 2f
                val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
                val up = MotionEvent.obtain(now, now + 16, MotionEvent.ACTION_UP, x, y, 0)
                wv.dispatchTouchEvent(down)
                wv.dispatchTouchEvent(up)
                down.recycle()
                up.recycle()
            } catch (e: Exception) {
                // Safe ignore
            }
        }
    }

    fun onResumeFromNotification(nativeAlreadyPlaying: Boolean = false) {
        simulateNativeTouchOnWebView()
        mainHandler.post {
            getWebView()?.evaluateJavascript("""
                (function() {
                    if (window.__android_tts_resume && typeof window.__android_tts_resume === 'function') {
                        return window.__android_tts_resume($nativeAlreadyPlaying);
                    }
                    return false;
                })();
            """.trimIndent(), null)
        }
    }

    fun onPauseFromNotification() {
        mainHandler.post {
            getWebView()?.evaluateJavascript("""
                (function() {
                    try {
                        sessionStorage.removeItem('__novel_auto_play_next');
                        if (window.__android_tts_pause && typeof window.__android_tts_pause === 'function') {
                            return window.__android_tts_pause();
                        }
                    } catch(e){}
                    return false;
                })();
            """.trimIndent(), null)
        }
    }

    fun onStopFromNotification() {
        mainHandler.post {
            getWebView()?.evaluateJavascript("""
                (function() {
                    try {
                        window.__user_explicit_pause = true;
                        sessionStorage.removeItem('__novel_auto_play_next');
                        if (window.__android_tts_pause && typeof window.__android_tts_pause === 'function') {
                            window.__android_tts_pause();
                        }
                        if (window.speechSynthesis && typeof window.speechSynthesis.cancel === 'function') {
                            window.speechSynthesis.cancel();
                        }
                    } catch(e){}
                })();
            """.trimIndent(), null)
        }
    }

    fun onKeepWebAudioAlive() {
        mainHandler.post {
            val wv = getWebView() ?: return@post
            try {
                wv.resumeTimers()
            } catch (e: Exception) {}
        }
    }

    @JavascriptInterface
    fun onWebAudioStarted(title: String?, text: String?, engineName: String?) {
        mainHandler.post {
            attachServiceListener()
            val service = getService() ?: TtsForegroundService.instance
            service?.onWebAudioStarted(
                title ?: "กำลังอ่านนิยาย",
                text ?: "",
                engineName ?: "Google / Microsoft TTS"
            )
        }
    }

    @JavascriptInterface
    fun onWebAudioPaused() {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.onWebAudioPaused()
        }
    }

    @JavascriptInterface
    fun onWebAudioEnded() {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.onWebAudioEnded()
        }
    }

    var onScrollDirectionChange: ((Boolean) -> Unit)? = null

    @JavascriptInterface
    fun onScrollDirection(isDown: Boolean) {
        mainHandler.post {
            onScrollDirectionChange?.invoke(isDown)
        }
    }

    @JavascriptInterface
    fun onTranslationStatus(status: String?, lang: String?) {
        val s = status ?: ""
        val l = lang ?: ""
        mainHandler.post {
            onTranslationStatusChange?.invoke(s, l)
        }
    }

    fun translatePage(targetLang: String = "th", force: Boolean = false, sourceLang: String = "auto") {
        val cleanSource = sourceLang.ifBlank { "auto" }
        mainHandler.post {
            val js = """
                (function() {
                    if (typeof window.__chrome_translate_to === 'function') {
                        window.__chrome_translate_to(${JSONObject.quote(targetLang)}, $force, ${JSONObject.quote(cleanSource)});
                    }
                })();
            """.trimIndent()
            getWebView()?.evaluateJavascript(js, null)
        }
    }

    fun restoreOriginal() {
        mainHandler.post {
            val wv = getWebView()
            val current = wv?.url
            if (!current.isNullOrBlank()) {
                try {
                    val cookieManager = android.webkit.CookieManager.getInstance()
                    val uri = android.net.Uri.parse(current)
                    val host = uri.host ?: ""
                    cookieManager.setCookie(current, "googtrans=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/")
                    cookieManager.setCookie(current, "googtrans=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/; domain=$host")
                    cookieManager.setCookie(current, "googtrans=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/; domain=.$host")
                    cookieManager.flush()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            val js = """
                (function() {
                    try {
                        if (typeof window.__chrome_translate_restore === 'function') {
                            return window.__chrome_translate_restore();
                        }
                    } catch(e){}
                    return false;
                })();
            """.trimIndent()
            wv?.evaluateJavascript(js) { result ->
                val restored = result?.trim()?.removeSurrounding("\"")?.toBooleanStrictOrNull() == true
                if (!restored) {
                    // If in-place restore could not find cached snapshot, fallback to reload while preserving scroll
                    wv.evaluateJavascript("""
                        (function() {
                            try {
                                sessionStorage.setItem('__novel_saved_scroll', window.scrollY || 0);
                            } catch(e){}
                        })();
                    """.trimIndent()) {
                        wv.reload()
                    }
                }
            }
        }
    }

    @JavascriptInterface
    fun speakFromWeb(text: String?, title: String?, utteranceId: String?) {
        if (text.isNullOrBlank()) return
        val uttId = utteranceId ?: "0"
        mainHandler.post {
            attachServiceListener()
            val service = getService() ?: TtsForegroundService.instance
            service?.speakFromWeb(text, title ?: "อ่านนิยายเว็บ", uttId)
        }
    }

    @JavascriptInterface
    fun speak(text: String?, title: String?) {
        if (text.isNullOrBlank()) return
        mainHandler.post {
            attachServiceListener()
            val service = getService() ?: TtsForegroundService.instance
            service?.playSingleText(text, title ?: "อ่านนิยาย")
        }
    }

    @JavascriptInterface
    fun speakParagraphs(paragraphsJson: String?, title: String?, startIndex: Int) {
        if (paragraphsJson.isNullOrBlank()) return
        try {
            val jsonArray = JSONArray(paragraphsJson)
            val list = mutableListOf<String>()
            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.optString(i)
                if (item.isNotBlank()) list.add(item)
            }
            mainHandler.post {
                attachServiceListener()
                val service = getService() ?: TtsForegroundService.instance
                service?.playPlaylist(list, title ?: "อ่านนิยาย", startIndex)
            }
        } catch (e: Exception) {
            mainHandler.post {
                attachServiceListener()
                val service = getService() ?: TtsForegroundService.instance
                service?.playSingleText(paragraphsJson, title ?: "อ่านนิยาย")
            }
        }
    }

    @JavascriptInterface
    fun pauseFromWeb() {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.pauseFromWeb()
        }
    }

    @JavascriptInterface
    fun stopFromWeb() {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.stopFromWeb()
        }
    }

    @JavascriptInterface
    fun pause() {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.pause()
        }
    }

    @JavascriptInterface
    fun resume() {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.resume()
        }
    }

    @JavascriptInterface
    fun resumeFromWeb() {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.resumeFromWeb()
        }
    }

    @JavascriptInterface
    fun stop() {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.stop()
        }
    }

    @JavascriptInterface
    fun setRate(rate: Float) {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.setSpeechRate(rate)
        }
    }

    @JavascriptInterface
    fun setPitch(pitch: Float) {
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.setSpeechPitch(pitch)
        }
    }

    @JavascriptInterface
    fun setVoice(voiceName: String?) {
        if (voiceName.isNullOrBlank()) return
        mainHandler.post {
            val service = getService() ?: TtsForegroundService.instance
            service?.setVoice(voiceName)
        }
    }

    @JavascriptInterface
    fun getAvailableVoicesJson(): String {
        val service = getService() ?: TtsForegroundService.instance
        var voices = service?.playbackState?.value?.availableVoices ?: emptyList()
        if (voices.isEmpty()) {
            voices = service?.getTtsVoices() ?: emptyList()
        }
        val jsonArray = JSONArray()
        if (voices.isNotEmpty()) {
            for (v in voices) {
                val obj = JSONObject().apply {
                    put("name", v.name)
                    put("locale", v.locale)
                    put("quality", v.quality)
                }
                jsonArray.put(obj)
            }
        } else {
            val defaultThai = JSONObject().apply {
                put("name", "th-th-x-default")
                put("locale", "th_TH")
                put("quality", "Thai Voice (Auto Sync)")
            }
            jsonArray.put(defaultThai)
        }
        return jsonArray.toString()
    }

    @JavascriptInterface
    fun isAppBridgeActive(): Boolean = true

    var onDownloadConfirmationRequested: ((fileName: String, mimeType: String, tempFilePath: String, fileSizeBytes: Long) -> Unit)? = null
    var onDownloadStateChange: ((isActive: Boolean, fileName: String, message: String, bytesDone: Long, totalBytes: Long) -> Unit)? = null

    private fun emitDownloadState(
        isActive: Boolean,
        fileName: String,
        message: String = "",
        bytesDone: Long = 0L,
        totalBytes: Long = -1L
    ) {
        mainHandler.post {
            onDownloadStateChange?.invoke(isActive, fileName, message, bytesDone, totalBytes)
        }
    }

    @JavascriptInterface
    fun notifyDownloadProgress(fileName: String?, bytesDone: Double, totalBytes: Double) {
        val safeName = sanitizeFileName(fileName)
        val done = bytesDone.toLong().coerceAtLeast(0L)
        val total = if (totalBytes > 0) totalBytes.toLong() else -1L
        emitDownloadState(true, safeName, "กำลังดาวน์โหลด...", done, total)
    }

    @JavascriptInterface
    fun notifyDownloadError(fileName: String?, error: String?) {
        val safeName = sanitizeFileName(fileName)
        emitDownloadState(false, safeName, "", 0L, -1L)
        mainHandler.post {
            val detail = error?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""
            Toast.makeText(context, "ดาวน์โหลดไม่สำเร็จ ($safeName)$detail", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyStreamWithProgress(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        totalBytes: Long,
        fileName: String,
        message: String
    ) {
        val buffer = ByteArray(64 * 1024)
        var bytesCopied = 0L
        var lastEmitMs = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            bytesCopied += read
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastEmitMs >= 120L) {
                lastEmitMs = now
                emitDownloadState(true, fileName, message, bytesCopied, totalBytes)
            }
        }
        output.flush()
        emitDownloadState(true, fileName, message, bytesCopied, totalBytes.coerceAtLeast(bytesCopied))
    }

    private fun getPendingDownloadsDir(): File {
        return File(context.cacheDir, "pending_downloads").apply {
            if (!exists()) mkdirs()
        }
    }

    private fun sanitizeFileName(rawName: String?): String {
        val fallback = "novel_${System.currentTimeMillis()}.txt"
        val cleaned = (rawName?.ifBlank { null } ?: fallback)
            .replace("[/\\\\:*?\"<>|\\x00-\\x1F]".toRegex(), "_")
            .replace("..", "_")
            .trim(' ', '.')
        return cleaned.ifBlank { fallback }
    }

    private fun inferMimeType(fileName: String, mimeType: String?): String {
        return mimeType?.ifBlank { null } ?: when {
            fileName.endsWith(".json", ignoreCase = true) -> "application/json"
            fileName.endsWith(".txt", ignoreCase = true) -> "text/plain"
            fileName.endsWith(".epub", ignoreCase = true) -> "application/epub+zip"
            fileName.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
            fileName.endsWith(".zip", ignoreCase = true) -> "application/zip"
            fileName.endsWith(".nvp", ignoreCase = true) -> "application/octet-stream"
            else -> "application/octet-stream"
        }
    }

    private fun saveBytesToDownloads(bytes: ByteArray, cleanMime: String, safeName: String) {
        val totalSize = bytes.size.toLong()
        emitDownloadState(true, safeName, "กำลังบันทึกไฟล์...", 0L, totalSize)
        var savedToPublic = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(MediaStore.MediaColumns.MIME_TYPE, cleanMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        bytes.inputStream().use { input ->
                            copyStreamWithProgress(input, os, totalSize, safeName, "กำลังบันทึกไฟล์...")
                        }
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                    savedToPublic = true
                }
            } catch (eMedia: Exception) {
                Log.w("NovelTtsBridge", "MediaStore save failed, falling back to app dir: ${eMedia.message}")
            }
        } else {
            try {
                val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadDir.exists()) downloadDir.mkdirs()
                val targetFile = File(downloadDir, safeName)
                FileOutputStream(targetFile).use { fos ->
                    bytes.inputStream().use { input ->
                        copyStreamWithProgress(input, fos, totalSize, safeName, "กำลังบันทึกไฟล์...")
                    }
                }
                savedToPublic = true
            } catch (eLegacy: Exception) {
                Log.w("NovelTtsBridge", "Public download save failed, falling back to app dir: ${eLegacy.message}")
            }
        }

        // Fallback to app-specific download dir only if public Downloads save failed
        // (avoids creating duplicate files shown twice in DownloadsSheet)
        if (!savedToPublic) {
            val appDownloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            if (!appDownloadDir.exists()) appDownloadDir.mkdirs()
            val appTarget = File(appDownloadDir, safeName)
            FileOutputStream(appTarget).use { fos ->
                bytes.inputStream().use { input ->
                    copyStreamWithProgress(input, fos, totalSize, safeName, "กำลังบันทึกไฟล์...")
                }
            }
        }

        com.example.data.download.DownloadHelper.refreshDownloads(context)

        emitDownloadState(false, safeName, "", totalSize, totalSize)
        mainHandler.post {
            Toast.makeText(context, "ดาวน์โหลดไฟล์สำเร็จ: $safeName", Toast.LENGTH_SHORT).show()
        }
    }

    fun commitPendingFile(tempFilePath: String, cleanMime: String, cleanFileName: String) {
        val safeName = sanitizeFileName(cleanFileName)
        Thread {
            val tempFile = File(tempFilePath)
            val totalSize = if (tempFile.exists()) tempFile.length() else -1L
            emitDownloadState(true, safeName, "กำลังบันทึกไฟล์...", 0L, totalSize)
            mainHandler.post {
                Toast.makeText(context, "กำลังดาวน์โหลด: $safeName", Toast.LENGTH_SHORT).show()
            }
            try {
                val pendingDir = getPendingDownloadsDir().canonicalFile
                if (!tempFile.exists() || tempFile.canonicalFile.parentFile != pendingDir) {
                    emitDownloadState(false, safeName, "", 0L, -1L)
                    mainHandler.post {
                        Toast.makeText(context, "ไม่พบไฟล์ชั่วคราว กรุณากดดาวน์โหลดใหม่อีกครั้ง", Toast.LENGTH_SHORT).show()
                    }
                    return@Thread
                }
                var savedToPublic = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                            put(MediaStore.MediaColumns.MIME_TYPE, cleanMime)
                            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        if (uri != null) {
                            context.contentResolver.openOutputStream(uri)?.use { os ->
                                tempFile.inputStream().use { input ->
                                    copyStreamWithProgress(input, os, totalSize, safeName, "กำลังบันทึกไฟล์...")
                                }
                            }
                            values.clear()
                            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                            context.contentResolver.update(uri, values, null, null)
                            savedToPublic = true
                        }
                    } catch (eMedia: Exception) {
                        Log.w("NovelTtsBridge", "MediaStore commit failed, falling back to app dir: ${eMedia.message}")
                    }
                } else {
                    try {
                        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        if (!downloadDir.exists()) downloadDir.mkdirs()
                        val targetFile = File(downloadDir, safeName)
                        tempFile.inputStream().use { input ->
                            FileOutputStream(targetFile).use { fos ->
                                copyStreamWithProgress(input, fos, totalSize, safeName, "กำลังบันทึกไฟล์...")
                            }
                        }
                        savedToPublic = true
                    } catch (eLegacy: Exception) {
                        Log.w("NovelTtsBridge", "Public commit failed, falling back to app dir: ${eLegacy.message}")
                    }
                }

                if (!savedToPublic) {
                    val appDownloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                    if (!appDownloadDir.exists()) appDownloadDir.mkdirs()
                    val appTarget = File(appDownloadDir, safeName)
                    tempFile.inputStream().use { input ->
                        FileOutputStream(appTarget).use { fos ->
                            copyStreamWithProgress(input, fos, totalSize, safeName, "กำลังบันทึกไฟล์...")
                        }
                    }
                }

                com.example.data.download.DownloadHelper.refreshDownloads(context)
                emitDownloadState(false, safeName, "", totalSize, totalSize)
                mainHandler.post {
                    Toast.makeText(context, "ดาวน์โหลดไฟล์สำเร็จ: $safeName", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e("NovelTtsBridge", "Commit pending file error", e)
                emitDownloadState(false, safeName, "", 0L, -1L)
                mainHandler.post {
                    Toast.makeText(context, "เกิดข้อผิดพลาดในการบันทึกไฟล์: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            } finally {
                try {
                    if (tempFile.exists()) tempFile.delete()
                } catch (_: Exception) {}
            }
        }.start()
    }

    fun discardPendingFile(tempFilePath: String?) {
        if (tempFilePath.isNullOrBlank()) return
        Thread {
            try {
                val pendingDir = getPendingDownloadsDir().canonicalFile
                val tempFile = File(tempFilePath)
                if (tempFile.exists() && tempFile.canonicalFile.parentFile == pendingDir) {
                    tempFile.delete()
                }
            } catch (_: Exception) {}
        }.start()
    }

    fun saveBase64FileInternal(base64Data: String, cleanMime: String, cleanFileName: String) {
        val safeName = sanitizeFileName(cleanFileName)
        val pureLen = if (base64Data.contains(",")) base64Data.length - base64Data.indexOf(',') - 1 else base64Data.length
        val estBytes = ((pureLen.toLong() * 3L) / 4L).coerceAtLeast(0L)
        emitDownloadState(true, safeName, "กำลังบันทึกไฟล์...", 0L, estBytes)
        Thread {
            try {
                val pureBase64 = if (base64Data.contains(",")) {
                    base64Data.substringAfter(",")
                } else {
                    base64Data
                }
                val bytes = Base64.decode(pureBase64, Base64.DEFAULT)
                saveBytesToDownloads(bytes, cleanMime, safeName)
            } catch (e: Exception) {
                Log.e("NovelTtsBridge", "Error saving base64 file", e)
                emitDownloadState(false, safeName, "", 0L, -1L)
                mainHandler.post {
                    Toast.makeText(context, "เกิดข้อผิดพลาดในการบันทึกไฟล์: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    @JavascriptInterface
    fun saveConfirmedBase64File(base64Data: String?, mimeType: String?, fileName: String?) {
        if (base64Data.isNullOrBlank()) return
        val cleanFileName = sanitizeFileName(fileName)
        val cleanMime = inferMimeType(cleanFileName, mimeType)
        saveBase64FileInternal(base64Data, cleanMime, cleanFileName)
    }

    @JavascriptInterface
    fun saveBase64File(base64Data: String?, mimeType: String?, fileName: String?) {
        if (base64Data.isNullOrBlank()) return
        val cleanFileName = sanitizeFileName(fileName)
        val cleanMime = inferMimeType(cleanFileName, mimeType)

        if (onDownloadConfirmationRequested == null) {
            saveBase64FileInternal(base64Data, cleanMime, cleanFileName)
            return
        }

        val pureLen = if (base64Data.contains(",")) base64Data.length - base64Data.indexOf(',') - 1 else base64Data.length
        val estBytes = ((pureLen.toLong() * 3L) / 4L).coerceAtLeast(0L)
        // Notify immediately so users know the file is being prepared before the confirmation dialog appears
        emitDownloadState(true, cleanFileName, "กำลังเตรียมไฟล์ดาวน์โหลด...", 0L, estBytes)

        // Decode off the main thread into a temp cache file so large files never sit in Compose UI state RAM
        Thread {
            try {
                val pendingDir = getPendingDownloadsDir()
                // Clean up stale staged files older than 15 minutes
                val cutoff = System.currentTimeMillis() - 15 * 60 * 1000L
                pendingDir.listFiles()?.forEach { oldFile ->
                    if (oldFile.isFile && oldFile.lastModified() < cutoff) {
                        oldFile.delete()
                    }
                }

                val pureBase64 = if (base64Data.contains(",")) {
                    base64Data.substringAfter(",")
                } else {
                    base64Data
                }
                val bytes = Base64.decode(pureBase64, Base64.DEFAULT)
                val tempFile = File(pendingDir, "pending_${System.currentTimeMillis()}_$cleanFileName")
                FileOutputStream(tempFile).use { fos ->
                    bytes.inputStream().use { input ->
                        copyStreamWithProgress(input, fos, bytes.size.toLong(), cleanFileName, "กำลังเตรียมไฟล์ดาวน์โหลด...")
                    }
                }
                val fileSize = tempFile.length()

                mainHandler.post {
                    onDownloadStateChange?.invoke(false, cleanFileName, "", fileSize, fileSize)
                    val callback = onDownloadConfirmationRequested
                    if (callback != null) {
                        callback.invoke(cleanFileName, cleanMime, tempFile.absolutePath, fileSize)
                    } else {
                        commitPendingFile(tempFile.absolutePath, cleanMime, cleanFileName)
                    }
                }
            } catch (e: Exception) {
                Log.e("NovelTtsBridge", "Error staging base64 download", e)
                emitDownloadState(false, cleanFileName, "", 0L, -1L)
                mainHandler.post {
                    Toast.makeText(context, "ไม่สามารถเตรียมไฟล์ดาวน์โหลดได้: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    companion object {
        const val JS_INTERFACE_NAME = "AndroidTtsBridge"

        @Volatile
        var activeBridge: NovelTtsBridge? = null
            private set

        fun notifyNextFromService() {
            activeBridge?.onNextFromNotification()
        }

        fun notifyNextChapterFromService() {
            activeBridge?.onNextChapterFromService()
        }

        fun notifyPrevFromService() {
            activeBridge?.onPrevFromNotification()
        }

        fun notifyPlayResumeFromService(nativeAlreadyPlaying: Boolean = false) {
            activeBridge?.onResumeFromNotification(nativeAlreadyPlaying)
        }

        fun notifyPauseFromService() {
            activeBridge?.onPauseFromNotification()
        }

        fun notifyStopFromService() {
            activeBridge?.onStopFromNotification()
        }

        fun keepWebAudioAliveFromService() {
            activeBridge?.onKeepWebAudioAlive()
        }

        /**
         * Comprehensive Web Speech API (SpeechSynthesis & SpeechSynthesisUtterance) Polyfill Script
         * Injected into the WebView to provide full standard getVoices(), speak(), pause(), cancel(),
         * and bidirectional callback support (onstart, onend, onerror) so automatic continuous paragraph
         * progression on web novel readers works seamlessly.
         * Split into parts to ensure each string literal stays safely under JVM UTF8 string limit (65535 bytes).
         */
        private const val INJECTION_PART_1 = """
            (function() {
                try {
                    if (window.__novel_tts_bridge_installed) {
                        if (typeof window.__android_tts_sync_ready === 'function') {
                            window.__android_tts_sync_ready();
                        }
                        return;
                    }
                    window.__novel_tts_bridge_installed = true;
                    console.log("[NovelAI Android Bridge] Initializing Full Web Speech & TTS Bridge v3");

                    // 0. Background Throttling & Visibility Polyfill (Crucial when screen is off)
                    try {
                        Object.defineProperty(document, 'hidden', {
                            get: function() { return false; },
                            configurable: true
                        });
                        Object.defineProperty(document, 'visibilityState', {
                            get: function() { return 'visible'; },
                            configurable: true
                        });
                        Object.defineProperty(document, 'webkitHidden', {
                            get: function() { return false; },
                            configurable: true
                        });
                        Object.defineProperty(document, 'webkitVisibilityState', {
                            get: function() { return 'visible'; },
                            configurable: true
                        });

                        window.addEventListener('visibilitychange', function(e) {
                            e.stopImmediatePropagation();
                        }, true);
                        document.addEventListener('visibilitychange', function(e) {
                            e.stopImmediatePropagation();
                        }, true);
                    } catch(vErr) {
                        console.warn("Visibility polyfill error", vErr);
                    }

                    // Helper to simulate a single clean click (overridden safely below if needed)

                    // 1. Prepare speech synthesis voices polyfill
                    let cachedVoices = [];
                    function updateVoicesFromBridge() {
                        if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.getAvailableVoicesJson === 'function') {
                            try {
                                const raw = window.AndroidTtsBridge.getAvailableVoicesJson();
                                const parsed = JSON.parse(raw || "[]");
                                if (Array.isArray(parsed) && parsed.length > 0) {
                                    cachedVoices = parsed.map(v => ({
                                        voiceURI: v.name || "th-th-default",
                                        name: v.name || "Thai Voice",
                                        lang: v.locale || "th-TH",
                                        localService: true,
                                        default: (v.locale || '').toLowerCase().includes('th')
                                    }));
                                }
                            } catch(e) {
                                console.warn("[Bridge] Voice parse error", e);
                            }
                        }
                        if (!cachedVoices || cachedVoices.length === 0) {
                            cachedVoices = [
                                { voiceURI: "th-th-native", name: "Thai (Default Google TTS)", lang: "th-TH", localService: true, default: true },
                                { voiceURI: "en-us-native", name: "English (US)", lang: "en-US", localService: true, default: false }
                            ];
                        }
                    }
                    updateVoicesFromBridge();

                    // 2. Ensure SpeechSynthesisUtterance constructor
                    if (typeof window.SpeechSynthesisUtterance === 'undefined') {
                        window.SpeechSynthesisUtterance = function(text) {
                            this.text = text || '';
                            this.lang = 'th-TH';
                            this.voice = null;
                            this.volume = 1.0;
                            this.rate = 1.0;
                            this.pitch = 1.0;
                            this.onstart = null;
                            this.onend = null;
                            this.onerror = null;
                            this.onpause = null;
                            this.onresume = null;
                        };
                    }

                    // 3. Utterance & Sentence History Tracking Map
                    window.__android_tts_utterances = window.__android_tts_utterances || {};
                    window.__android_tts_history = window.__android_tts_history || [];
                    let uttCounter = 0;
                    let lastUtteranceEndTime = 0;
                    let autoNextChapterDebounceTimer = null;

                    function dispatchUtteranceEvent(utt, eventType, charIndex) {
                        if (!utt) return;
                        try {
                            let evt = null;
                            if (typeof SpeechSynthesisEvent === 'function') {
                                try {
                                    evt = new SpeechSynthesisEvent(eventType, {
                                        utterance: utt,
                                        charIndex: charIndex || (utt.text ? utt.text.length : 0),
                                        elapsedTime: 1,
                                        name: eventType
                                    });
                                } catch(e) {}
                            }
                            if (!evt) {
                                try {
                                    evt = new CustomEvent(eventType, {
                                        detail: { utterance: utt, charIndex: charIndex || 0 }
                                    });
                                } catch(e) {
                                    evt = { type: eventType };
                                }
                                evt.utterance = utt;
                                evt.charIndex = charIndex || (utt.text ? utt.text.length : 0);
                                evt.elapsedTime = 1;
                                evt.name = eventType;
                            }
                            try { Object.defineProperty(evt, 'target', { value: utt, writable: true, configurable: true }); } catch(e) { evt.target = utt; }
                            try { Object.defineProperty(evt, 'currentTarget', { value: utt, writable: true, configurable: true }); } catch(e) { evt.currentTarget = utt; }

                            // 1. Dispatch to addEventListener listeners on utterance
                            if (typeof utt.dispatchEvent === 'function') {
                                try { utt.dispatchEvent(evt); } catch(e) {}
                            }
                            // 2. Dispatch to on<event> property on utterance (e.g. utt.onend, utt.onstart)
                            const handlerName = 'on' + eventType;
                            if (typeof utt[handlerName] === 'function') {
                                try { utt[handlerName].call(utt, evt); } catch(e) {}
                            }
                            // 3. Dispatch to window.speechSynthesis if listeners exist
                            if (window.speechSynthesis) {
                                if (typeof window.speechSynthesis[handlerName] === 'function') {
                                    try { window.speechSynthesis[handlerName].call(window.speechSynthesis, evt); } catch(e) {}
                                }
                                if (typeof window.speechSynthesis.dispatchEvent === 'function') {
                                    try { window.speechSynthesis.dispatchEvent(evt); } catch(e) {}
                                }
                            }
                        } catch(err) {
                            console.warn("[Bridge] dispatchUtteranceEvent error", err);
                        }
                    }

                    // Global Android -> JS Event Dispatcher
                    window.__android_tts_callback = function(event, utteranceId) {
                        try {
                            let utt = window.__android_tts_utterances[utteranceId];
                            let activeKey = utteranceId;
                            if (!utt) {
                                if (window.__android_active_utterance_id && window.__android_tts_utterances[window.__android_active_utterance_id]) {
                                    activeKey = window.__android_active_utterance_id;
                                    utt = window.__android_tts_utterances[activeKey];
                                } else {
                                    const keys = Object.keys(window.__android_tts_utterances);
                                    if (keys.length > 0) {
                                        activeKey = keys[0];
                                        utt = window.__android_tts_utterances[activeKey];
                                    }
                                }
                            }

                            if (event === 'onstart') {
                                window.__android_active_utterance_id = activeKey;
                                if (autoNextChapterDebounceTimer) {
                                    clearTimeout(autoNextChapterDebounceTimer);
                                    autoNextChapterDebounceTimer = null;
                                }
                                if (window.speechSynthesis) {
                                    window.speechSynthesis.speaking = true;
                                    window.speechSynthesis.paused = false;
                                }
                                if (utt) {
                                    dispatchUtteranceEvent(utt, 'start');
                                }
                            } else if (event === 'ondone') {
                                lastUtteranceEndTime = Date.now();
                                if (activeKey) {
                                    delete window.__android_tts_utterances[activeKey];
                                }
                                if (window.__android_active_utterance_id === activeKey) {
                                    window.__android_active_utterance_id = null;
                                }
                                if (window.speechSynthesis) {
                                    window.speechSynthesis.speaking = (window.__android_speech_queue && window.__android_speech_queue.length > 0);
                                    window.speechSynthesis.paused = false;
                                }
                                if (utt) {
                                    dispatchUtteranceEvent(utt, 'end');
                                }

                                // If speech queue has pending utterances, process next
                                if (typeof window.__android_process_next_queue === 'function') {
                                    window.__android_process_next_queue();
                                }

                                // Check if this was the last paragraph/sentence of the chapter or page
                                if (Object.keys(window.__android_tts_utterances).length === 0 && (!window.__android_speech_queue || window.__android_speech_queue.length === 0)) {
                                    if (autoNextChapterDebounceTimer) clearTimeout(autoNextChapterDebounceTimer);
                                    autoNextChapterDebounceTimer = setTimeout(function() {
                                        // If after 2.0s no new sentence was queued, check if reader has reached the end of the chapter/page
                                        if (!window.__android_active_utterance_id && Object.keys(window.__android_tts_utterances).length === 0) {
                                            const activeSentenceSelectors = [
                                                '.reading', '.tts-reading', '.active-sentence', '.highlight-reading',
                                                '.highlight', '[data-reading="true"]', '.current-read', '.reading-active',
                                                '.active-para', '.speech-highlight', '.speaking', '.tts-active',
                                                'span.active', 'p.active', '.text-reading', '.current-sentence'
                                            ];
                                            let currentEl = null;
                                            for (let sel of activeSentenceSelectors) {
                                                currentEl = document.querySelector(sel);
                                                if (currentEl) break;
                                            }

                                            // If last element in container or near bottom, trigger auto next chapter/page
                                            let isAtEnd = false;
                                            if (currentEl) {
                                                const container = currentEl.closest('.chapter-content, #chapter-content, .novel-content, #novel-content, .reading-content, article, main, body');
                                                if (container) {
                                                    const allParas = container.querySelectorAll('p, .sentence, span, .text-line');
                                                    if (allParas.length > 0 && allParas[allParas.length - 1] === currentEl) {
                                                        isAtEnd = true;
                                                    }
                                                }
                                            }

                                            if (isAtEnd) {
                                                console.log("[NovelAI Bridge] Detected end of chapter/page paragraphs. Flipping to next chapter automatically.");
                                                window.__novel_auto_next_chapter_or_page();
                                            }
                                        }
                                    }, 2000);
                                }
                            } else if (event === 'onpause') {
                                isProcessingQueue = false;
                                if (window.speechSynthesis) {
                                    window.speechSynthesis.paused = true;
                                    window.speechSynthesis.speaking = true;
                                }
                                if (utt && typeof utt.onpause === 'function') {
                                    utt.onpause({ type: 'pause', utterance: utt });
                                }
                                if (utt) {
                                    dispatchUtteranceEvent(utt, 'pause');
                                }
                            } else if (event === 'onerror') {
                                isProcessingQueue = false;
                                if (activeKey) {
                                    delete window.__android_tts_utterances[activeKey];
                                }
                                if (window.__android_active_utterance_id === activeKey) {
                                    window.__android_active_utterance_id = null;
                                }
                                if (window.speechSynthesis && Object.keys(window.__android_tts_utterances).length === 0) {
                                    window.speechSynthesis.speaking = false;
                                    window.speechSynthesis.paused = false;
                                }
                                if (utt) {
                                    dispatchUtteranceEvent(utt, 'error');
                                }
                            }
                        } catch(cbErr) {
                            console.error("[TTS Callback Error]", cbErr);
                        }
                    };

                    // 4. Universal Auto Next Chapter / Next Page Hopper Function
                    window.__novel_auto_next_chapter_or_page = function() {
                        try {
                            console.log("[NovelAI Bridge] Triggering Auto Next Chapter / Page");
                            try { sessionStorage.setItem('__novel_auto_play_next', 'true'); } catch(e){}

                            // Direct SPA Reader Functions
                            if (window.reader && typeof window.reader.nextChapter === 'function') {
                                try { window.reader.nextChapter(); return 'reader_nextChapter'; } catch(e){}
                            }
                            if (window.reader && typeof window.reader.nextPage === 'function') {
                                try { window.reader.nextPage(); return 'reader_nextPage'; } catch(e){}
                            }
                            if (typeof window.readNextChapter === 'function') {
                                try { window.readNextChapter(); return 'readNextChapter'; } catch(e){}
                            }
                            if (typeof window.nextChapter === 'function') {
                                try { window.nextChapter(); return 'nextChapter'; } catch(e){}
                            }
                            if (typeof window.goToNextChapter === 'function') {
                                try { window.goToNextChapter(); return 'goToNextChapter'; } catch(e){}
                            }

                            // Dedicated Next Chapter / Next Page Selectors
                            const specificSelectors = [
                                'a.btn-next', 'a.next-chapter', 'a#next-chapter', 'a.chapter-next',
                                'a[rel="next"]', 'link[rel="next"]', '.btn-next-chapter', '#btn-next-chapter',
                                '.page-next', '.btn-page-next', '#next-page-btn', '.next-page',
                                '[data-action="next-chapter"]', '[data-action="next-page"]',
                                '.reader-next-chapter', '.tts-next-chapter', '#next-chapter-link',
                                'a[title*="ตอนถัดไป"]', 'a[title*="ตอนต่อไป"]', 'a[title*="บทถัดไป"]',
                                'button[title*="ตอนถัดไป"]', 'button[title*="ตอนต่อไป"]', 'button[title*="บทถัดไป"]',
                                'a:has(.fa-angle-right)', 'a:has(.fa-chevron-right)', 'a:has(.fa-arrow-right)',
                                'button:has(.fa-angle-right)', 'button:has(.fa-chevron-right)', 'button:has(.fa-arrow-right)'
                            ];

                            for (let sel of specificSelectors) {
                                let el = document.querySelector(sel);
                                if (el) {
                                    simulateFullClick(el);
                                    return 'clicked_selector_' + sel;
                                }
                            }

                            // Search all links and buttons by Thai/English/Asian keywords
                            const nextKeywords = [
                                'ตอนต่อไป', 'ตอนถัดไป', 'บทต่อไป', 'บทถัดไป', 'หน้าต่อไป', 'หน้าถัดไป',
                                'next chapter', 'next-chapter', 'next page', '下一章', '下一页', '下一頁', '다음 화', '다음'
                            ];

                            const allClickables = document.querySelectorAll('a, button, [role="button"], span.btn, div.btn');
                            for (let el of allClickables) {
                                const txt = (el.innerText || el.textContent || '').trim().toLowerCase();
                                const title = (el.getAttribute('title') || '').toLowerCase();
                                const aria = (el.getAttribute('aria-label') || '').toLowerCase();
                                const fullStr = txt + ' ' + title + ' ' + aria;

                                for (let kw of nextKeywords) {
                                    if (fullStr.includes(kw) && !fullStr.includes('ก่อน') && !fullStr.includes('previous') && !fullStr.includes('prev')) {
                                        simulateFullClick(el);
                                        return 'clicked_text_keyword_' + kw;
                                    }
                                }
                            }

                            // Dispatches Keyboard ArrowRight / PageDown event (turns page on SPA web readers)
                            ['ArrowRight', 'PageDown'].forEach(key => {
                                const code = key === 'ArrowRight' ? 39 : 34;
                                ['keydown', 'keyup'].forEach(type => {
                                    const event = new KeyboardEvent(type, {
                                        key: key,
                                        code: key,
                                        keyCode: code,
                                        which: code,
                                        bubbles: true,
                                        cancelable: true
                                    });
                                    document.dispatchEvent(event);
                                    window.dispatchEvent(event);
                                });
                            });

                            // Simulate tap on right edge of reader / viewport
                            const readerContainer = document.querySelector('.reader-container, .novel-content, #reader, #chapter-content, .chapter-body, .reading-area, body');
                            if (readerContainer) {
                                const rect = readerContainer.getBoundingClientRect();
                                const clickX = rect.right - (rect.width * 0.1);
                                const clickY = rect.top + (rect.height * 0.5);
                                ['pointerdown', 'mousedown', 'pointerup', 'mouseup', 'click'].forEach(type => {
                                    const clickEvt = new MouseEvent(type, {
                                        bubbles: true,
                                        cancelable: true,
                                        view: window,
                                        clientX: clickX,
                                        clientY: clickY,
                                        screenX: clickX,
                                        screenY: clickY
                                    });
                                    readerContainer.dispatchEvent(clickEvt);
                                });
                            }

                            return 'dispatched_navigation_triggers';
                        } catch(e) {
                            console.error("Auto next chapter error", e);
                            return 'error: ' + e.message;
                        }
                    };

                    // 5. SPA Reader MutationObserver for dynamic page turns without page reload
                    try {
                        let lastObservedTitle = document.title;
                        let lastObservedText = '';
                        let spaObserverDebounce = null;
                        const spaObserver = new MutationObserver(function() {
                            if (sessionStorage.getItem('__novel_auto_play_next') !== 'true') return;
                            if (spaObserverDebounce) clearTimeout(spaObserverDebounce);
                            spaObserverDebounce = setTimeout(function() {
                                const currentTitle = document.title;
                                const mainContent = document.querySelector('.chapter-content, #chapter-content, .novel-content, #novel-content, .reading-content, .content, article, main, .entry-content');
                                const textSample = mainContent ? (mainContent.innerText || '').substring(0, 150) : '';

                                if ((currentTitle && currentTitle !== lastObservedTitle) || (textSample && textSample !== lastObservedText)) {
                                    lastObservedTitle = currentTitle;
                                    lastObservedText = textSample;
                                    console.log("[NovelAI Bridge] SPA Reader content updated! Starting auto-play for next chapter.");
                                    const playBtn = document.querySelector('.btn-read, .btn-play, #btn-tts, #read-novel, [data-action="auto-read"], .tts-play, #play-button, .reader-play, .audio-play, .play-btn, .btn-read-play, .tts-btn, #tts-play, button[title*="อ่าน"], button[title*="Play"], [aria-label*="Play"], [aria-label*="อ่าน"], [title*="เล่น"], [title*="Play"], button:has(.fa-play), .fa-play, [data-action="read"], .btn-start-read');
                                    if (playBtn) {
                                        sessionStorage.removeItem('__novel_auto_play_next');
                                        simulateFullClick(playBtn);
                                    } else if (window.reader && typeof window.reader.play === 'function') {
                                        sessionStorage.removeItem('__novel_auto_play_next');
                                        window.reader.play();
                                    } else if (typeof window.readNovel === 'function') {
                                        sessionStorage.removeItem('__novel_auto_play_next');
                                        window.readNovel();
                                    }
                                }
                            }, 150);
                        });
                        spaObserver.observe(document.body || document.documentElement, { childList: true, subtree: true });
                    } catch(obsErr) {
                        console.warn("SPA observer error", obsErr);
                    }

                    // 4. Complete SpeechSynthesis Mock / Wrapper with Queue
                    window.__android_speech_queue = window.__android_speech_queue || [];
                    let isProcessingQueue = false;

                    window.__android_process_next_queue = function() {
                        if (!window.__android_speech_queue || window.__android_speech_queue.length === 0) {
                            isProcessingQueue = false;
                            if (window.speechSynthesis) {
                                window.speechSynthesis.speaking = false;
                                window.speechSynthesis.pending = false;
                            }
                            return;
                        }

                        const item = window.__android_speech_queue.shift();
                        isProcessingQueue = true;
                        if (window.speechSynthesis) {
                            window.speechSynthesis.speaking = true;
                            window.speechSynthesis.pending = (window.__android_speech_queue.length > 0);
                        }
                        window.__android_active_utterance_id = item.id;
                        window.__android_tts_utterances[item.id] = item.utterance;

                        if (item.utterance.rate && window.AndroidTtsBridge && window.AndroidTtsBridge.setRate) {
                            window.AndroidTtsBridge.setRate(item.utterance.rate);
                        }
                        if (item.utterance.pitch && window.AndroidTtsBridge && window.AndroidTtsBridge.setPitch) {
                            window.AndroidTtsBridge.setPitch(item.utterance.pitch);
                        }
                        if (item.utterance.voice && item.utterance.voice.name && window.AndroidTtsBridge && window.AndroidTtsBridge.setVoice) {
                            window.AndroidTtsBridge.setVoice(item.utterance.voice.name);
                        }

                        if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.speakFromWeb === 'function') {
                            window.AndroidTtsBridge.speakFromWeb(item.text, document.title || "อ่านนิยาย", item.id);
                        } else if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.speak === 'function') {
                            window.AndroidTtsBridge.speak(item.text, document.title || "อ่านนิยาย");
                        }
                    };

                    const synth = {
                        speaking: false,
                        paused: false,
                        pending: false,
                        onvoiceschanged: null,
                        getVoices: function() {
                            updateVoicesFromBridge();
                            return cachedVoices;
                        },
                        speak: function(utterance) {
                            try {
                                if (!utterance) return;

                                // Clear any pending HTML5 audio debounce timers
                                if (webAudioPauseDebounceTimer) {
                                    clearTimeout(webAudioPauseDebounceTimer);
                                    webAudioPauseDebounceTimer = null;
                                }
                                if (webAudioDebounceTimer) {
                                    clearTimeout(webAudioDebounceTimer);
                                    webAudioDebounceTimer = null;
                                }
                                if (webAudioGraceTimer) {
                                    clearTimeout(webAudioGraceTimer);
                                    webAudioGraceTimer = null;
                                }
                                if (window.__cancel_stop_timer) {
                                    clearTimeout(window.__cancel_stop_timer);
                                    window.__cancel_stop_timer = null;
                                }

                                // If any HTML5 audio stream (Google/Edge TTS) was playing, pause it and reset
                                if (window.__active_html5_audio) {
                                    try { window.__active_html5_audio.pause(); } catch(e) {}
                                    window.__active_html5_audio = null;
                                }
                                window.__is_online_tts_active = false;
                                synth.paused = false;

                                const text = (typeof utterance === 'string') ? utterance : (utterance.text || '');
                                if (!text || text.trim().length === 0) {
                                    setTimeout(() => dispatchUtteranceEvent(utterance, 'end'), 10);
                                    return;
                                }

                                const id = "utt_" + (++uttCounter);
                                window.__android_tts_utterances[id] = utterance;

                                // Keep history of up to 500 lines for infinite previous rewinds
                                if (!window.__android_tts_history) window.__android_tts_history = [];
                                window.__android_tts_history.push({ id: id, utterance: utterance, text: text });
                                if (window.__android_tts_history.length > 500) {
                                    window.__android_tts_history.shift();
                                }

                                window.__android_speech_queue.push({ id: id, utterance: utterance, text: text });
                                synth.pending = (window.__android_speech_queue.length > 1);
                                synth.speaking = true;

                                if (!isProcessingQueue) {
                                    window.__android_process_next_queue();
                                }
                            } catch(err) {
                                console.error("[Bridge speak error]", err);
                                if (utterance) dispatchUtteranceEvent(utterance, 'error');
                            }
                        },
                        cancel: function() {
                            try {
                                window.__android_speech_queue.length = 0;
                                isProcessingQueue = false;
                                if (window.__android_active_utterance_id) {
                                    window.__last_active_utterance_id = window.__android_active_utterance_id;
                                }
                                // Keep only last active utterance so stale entries do not accumulate
                                if (window.__android_tts_utterances) {
                                    const keepId = window.__last_active_utterance_id;
                                    const keepUtt = keepId ? window.__android_tts_utterances[keepId] : null;
                                    window.__android_tts_utterances = {};
                                    if (keepId && keepUtt) {
                                        window.__android_tts_utterances[keepId] = keepUtt;
                                    }
                                }
                                window.__android_active_utterance_id = null;
                                synth.speaking = false;
                                synth.paused = false;
                                synth.pending = false;

                                if (window.__cancel_stop_timer) {
                                    clearTimeout(window.__cancel_stop_timer);
                                    window.__cancel_stop_timer = null;
                                }

                                if (window.__is_online_tts_active || window.__active_html5_audio) {
                                    return;
                                }
                                // If no new utterance is queued in this event cycle, user pressed Pause/Stop in Web UI!
                                window.__cancel_stop_timer = setTimeout(function() {
                                    if (!synth.speaking && (!window.__android_speech_queue || window.__android_speech_queue.length === 0)) {
                                        if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.pauseFromWeb === 'function') {
                                            window.AndroidTtsBridge.pauseFromWeb();
                                        }
                                    }
                                }, 50);
                            } catch(e) {}
                        },
                        pause: function() {
                            try {
                                synth.paused = true;
                                synth.speaking = true;
                                isProcessingQueue = false;
                                if (window.__android_active_utterance_id) {
                                    window.__last_active_utterance_id = window.__android_active_utterance_id;
                                }
                                if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.pauseFromWeb === 'function') {
                                    window.AndroidTtsBridge.pauseFromWeb();
                                }
                            } catch(e) {}
                        },
                        resume: function() {
                            try {
                                synth.paused = false;
                                synth.speaking = true;
                                isProcessingQueue = false;
                                const activeId = window.__android_active_utterance_id || window.__last_active_utterance_id;
                                if (!window.__suppress_resume_bridge) {
                                    if (window.__android_speech_queue && window.__android_speech_queue.length > 0) {
                                        window.__android_process_next_queue();
                                    } else if (activeId) {
                                        const utt = (window.__android_tts_utterances || {})[activeId];
                                        if (utt) {
                                            dispatchUtteranceEvent(utt, 'resume');
                                        }
                                    }
                                    if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.resumeFromWeb === 'function') {
                                        window.AndroidTtsBridge.resumeFromWeb();
                                    } else if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.resume === 'function') {
                                        window.AndroidTtsBridge.resume();
                                    }
                                } else if (activeId) {
                                    const utt = (window.__android_tts_utterances || {})[activeId];
                                    if (utt) {
                                        dispatchUtteranceEvent(utt, 'resume');
                                    }
                                }
                            } catch(e) {}
                        }
                    };

                    // Overwrite window.speechSynthesis and hook prototype
                    try {
                        Object.defineProperty(window, 'speechSynthesis', {
                            value: synth,
                            writable: true,
                            configurable: true
                        });
                    } catch(e) {
                        try { window.speechSynthesis = synth; } catch(err){}
                    }

                    try {
                        if (window.SpeechSynthesis && window.SpeechSynthesis.prototype) {
                            window.SpeechSynthesis.prototype.speak = function(u) { return synth.speak(u); };
                            window.SpeechSynthesis.prototype.pause = function() { return synth.pause(); };
                            window.SpeechSynthesis.prototype.resume = function() { return synth.resume(); };
                            window.SpeechSynthesis.prototype.cancel = function() { return synth.cancel(); };
                            window.SpeechSynthesis.prototype.getVoices = function() { return synth.getVoices(); };
                            try {
                                Object.defineProperty(window.SpeechSynthesis.prototype, 'speaking', {
                                    get: function() { return synth.speaking; },
                                    configurable: true
                                });
                                Object.defineProperty(window.SpeechSynthesis.prototype, 'paused', {
                                    get: function() { return synth.paused; },
                                    configurable: true
                                });
                                Object.defineProperty(window.SpeechSynthesis.prototype, 'pending', {
                                    get: function() { return synth.pending; },
                                    configurable: true
                                });
                            } catch(propErr){}
                        }
                    } catch(protoErr) {
                        console.warn("[Bridge] SpeechSynthesis prototype hook error", protoErr);
                    }

                    // Dispatch onvoiceschanged
                    function triggerVoicesChanged() {
                        try {
                            updateVoicesFromBridge();
                            if (window.speechSynthesis && typeof window.speechSynthesis.onvoiceschanged === 'function') {
                                window.speechSynthesis.onvoiceschanged();
                            }
                            window.dispatchEvent(new Event('voiceschanged'));
                        } catch(e) {}
                    }

                    window.__android_tts_sync_ready = function() {
                        triggerVoicesChanged();
                    };

                    triggerVoicesChanged();
                    setTimeout(triggerVoicesChanged, 50);
                    setTimeout(triggerVoicesChanged, 300);

                    // 5. HTML5 Audio & Online TTS Engines (Google / Microsoft) Interception & Tracking
                    function getAudioEngineName(audio) {
                        try {
                            const src = (audio && audio.src) ? audio.src.toLowerCase() : '';
                            if (src.includes('google') || src.includes('translate_tts')) return 'Google TTS';
                            if (src.includes('microsoft') || src.includes('edge') || src.includes('azure') || src.includes('speech.platform')) return 'Microsoft TTS';
                            const activeEngineEl = document.querySelector('.engine-select .active, [data-engine].active, #tts-engine option:checked, select[name*="engine"] option:checked, .voice-engine .selected, .tts-type .active');
                            if (activeEngineEl) {
                                const txt = (activeEngineEl.textContent || activeEngineEl.value || '').trim();
                                if (txt) return txt;
                            }
                        } catch(e) {}
                        return 'Google / Microsoft TTS';
                    }

                    function getNovelReadingText() {
                        try {
                            const activePara = document.querySelector('.reading, .tts-reading, .active-sentence, .highlight-reading, .highlight, [data-reading="true"], .current-read, .reading-active');
                            if (activePara) {
                                const t = (activePara.innerText || activePara.textContent || '').trim();
                                if (t) return t.substring(0, 100);
                            }
                            if (navigator.mediaSession && navigator.mediaSession.metadata && navigator.mediaSession.metadata.title) {
                                return navigator.mediaSession.metadata.title;
                            }
                        } catch(e) {}
                        return (document.title || 'อ่านนิยาย').substring(0, 80);
                    }

                    let webAudioDebounceTimer = null;
                    let webAudioPauseDebounceTimer = null;
                    let webAudioGraceTimer = null;

                    function clearWebAudioTimers() {
                        if (webAudioPauseDebounceTimer) {
                            clearTimeout(webAudioPauseDebounceTimer);
                            webAudioPauseDebounceTimer = null;
                        }
                        if (webAudioGraceTimer) {
                            clearTimeout(webAudioGraceTimer);
                            webAudioGraceTimer = null;
                        }
                        if (webAudioDebounceTimer) {
                            clearTimeout(webAudioDebounceTimer);
                            webAudioDebounceTimer = null;
                        }
                    }

                    function notifyAudioPlaying(audio) {
                        try {
                            window.__active_html5_audio = audio;
                            window.__is_online_tts_active = true;
                            clearWebAudioTimers();

                            // Cancel any web speech synthesis queue if HTML5 audio is playing to prevent duplicate audio
                            if (window.speechSynthesis && window.speechSynthesis.speaking) {
                                window.__android_speech_queue = [];
                                isProcessingQueue = false;
                            }

                            // Immediately inform Android service to update notification icon to || without delay
                            const engine = getAudioEngineName(audio);
                            const title = (document.querySelector('h1, .chapter-title, #chapter-title, .title') || {}).innerText || document.title || "อ่านนิยายเว็บ";
                            const text = getNovelReadingText();
                            if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.onWebAudioStarted === 'function') {
                                window.AndroidTtsBridge.onWebAudioStarted(title.trim(), text, engine);
                            }
                        } catch(e) {}
                    }
        """

        private const val INJECTION_PART_2 = """
                    function notifyAudioPaused(audio) {
                        try {
                            if (window.speechSynthesis && window.speechSynthesis.speaking && !window.__is_online_tts_active) return;
                            if (webAudioPauseDebounceTimer) clearTimeout(webAudioPauseDebounceTimer);
                            if (webAudioGraceTimer) clearTimeout(webAudioGraceTimer);
                            webAudioPauseDebounceTimer = setTimeout(function() {
                                try {
                                    if (window.__active_html5_audio && !window.__active_html5_audio.paused) return;
                                    let anyPlaying = false;
                                    document.querySelectorAll('audio').forEach(function(a) {
                                        if (!a.paused) anyPlaying = true;
                                    });
                                    if (anyPlaying) return;
                                    // Give 5.5s grace period between chunked audio clips so notification icon doesn't flicker
                                    webAudioGraceTimer = setTimeout(function() {
                                        webAudioGraceTimer = null;
                                        let stillPlaying = false;
                                        document.querySelectorAll('audio').forEach(function(a) {
                                            if (!a.paused) stillPlaying = true;
                                        });
                                        if (stillPlaying) return;
                                        window.__is_online_tts_active = false;
                                        if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.onWebAudioPaused === 'function') {
                                            window.AndroidTtsBridge.onWebAudioPaused();
                                        }
                                    }, 5500);
                                } catch(e) {}
                            }, 300);
                        } catch(e) {}
                    }

                    function notifyAudioEnded() {
                        try {
                            if (window.speechSynthesis && window.speechSynthesis.speaking && !window.__is_online_tts_active) return;
                            if (webAudioPauseDebounceTimer) clearTimeout(webAudioPauseDebounceTimer);
                            if (webAudioGraceTimer) clearTimeout(webAudioGraceTimer);
                            webAudioPauseDebounceTimer = setTimeout(function() {
                                try {
                                    if (window.__active_html5_audio && !window.__active_html5_audio.paused) return;
                                    let anyPlaying = false;
                                    document.querySelectorAll('audio').forEach(function(a) {
                                        if (!a.paused) anyPlaying = true;
                                    });
                                    if (anyPlaying) return;
                                    // Grace period of 6s for online TTS to load next chunk/sentence
                                    webAudioGraceTimer = setTimeout(function() {
                                        webAudioGraceTimer = null;
                                        let stillPlaying = false;
                                        document.querySelectorAll('audio').forEach(function(a) {
                                            if (!a.paused) stillPlaying = true;
                                        });
                                        if (stillPlaying) return;
                                        window.__is_online_tts_active = false;
                                        if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.onWebAudioEnded === 'function') {
                                            window.AndroidTtsBridge.onWebAudioEnded();
                                        }
                                    }, 6000);
                                } catch(e) {}
                            }, 300);
                        } catch(e) {}
                    }

                    // Deep Interception of HTMLMediaElement prototype play/pause to capture every dynamic Audio instance
                    try {
                        const origMediaPlay = HTMLMediaElement.prototype.play;
                        HTMLMediaElement.prototype.play = function() {
                            try {
                                notifyAudioPlaying(this);
                            } catch(e) {}
                            return origMediaPlay.apply(this, arguments);
                        };

                        const origMediaPause = HTMLMediaElement.prototype.pause;
                        HTMLMediaElement.prototype.pause = function() {
                            try {
                                notifyAudioPaused(this);
                            } catch(e) {}
                            return origMediaPause.apply(this, arguments);
                        };
                    } catch(e) {}

                    // Safe, non-intrusive event capture on window
                    try {
                        window.addEventListener('play', function(e) {
                            const target = e.target;
                            if (target && (target.tagName === 'AUDIO' || target instanceof HTMLMediaElement)) {
                                notifyAudioPlaying(target);
                            }
                        }, true);

                        window.addEventListener('pause', function(e) {
                            const target = e.target;
                            if (target && (target.tagName === 'AUDIO' || target instanceof HTMLMediaElement)) {
                                notifyAudioPaused(target);
                            }
                        }, true);

                        window.addEventListener('ended', function(e) {
                            const target = e.target;
                            if (target && (target.tagName === 'AUDIO' || target instanceof HTMLMediaElement)) {
                                notifyAudioEnded();
                            }
                        }, true);
                    } catch(e) {}

                    window.__mediaSessionHandlers = window.__mediaSessionHandlers || {};
                    try {
                        if (navigator.mediaSession) {
                            const origSetActionHandler = navigator.mediaSession.setActionHandler.bind(navigator.mediaSession);
                            navigator.mediaSession.setActionHandler = function(action, handler) {
                                window.__mediaSessionHandlers[action] = handler;
                                return origSetActionHandler(action, handler);
                            };
                        }
                    } catch(e) {}

                    function simulateFullClick(el) {
                        if (!el) return false;
                        try {
                            const target = (typeof el.closest === 'function') ? (el.closest('button, [role="button"], a, div[onclick]') || el) : el;
                            if (typeof target.focus === 'function') {
                                try { target.focus(); } catch(e) {}
                            }
                            if (typeof target.click === 'function') {
                                target.click();
                            } else {
                                target.dispatchEvent(new MouseEvent('click', {
                                    bubbles: true,
                                    cancelable: true,
                                    view: window,
                                    buttons: 1
                                }));
                            }
                            // If element is a link with href, navigate explicitly if default click didn't change location
                            if (target.tagName === 'A' && target.href && !target.href.startsWith('javascript:void') && !target.href.startsWith('#')) {
                                setTimeout(function() {
                                    if (location.href !== target.href) {
                                        window.location.href = target.href;
                                    }
                                }, 50);
                            }
                            return true;
                        } catch(e) {
                            try {
                                if (typeof el.click === 'function') el.click();
                                if (el.tagName === 'A' && el.href) window.location.href = el.href;
                                return true;
                            } catch(err) {}
                        }
                        return false;
                    }

                    // 6. Unified Notification Control Actions for all engines (Device, Google, Microsoft)
                    window.__android_tts_resume = function(nativeAlreadyPlaying) {
                        const prevSuppress = !!window.__suppress_resume_bridge;
                        if (nativeAlreadyPlaying) {
                            window.__suppress_resume_bridge = true;
                        }
                        try {
                            // 1. Direct explicit API on window.reader or global handleResume
                            if (window.reader && typeof window.reader.resume === 'function') {
                                try { window.reader.resume(); } catch(e){}
                            } else if (typeof window.handleResume === 'function') {
                                try { window.handleResume(); } catch(e){}
                            } else if (window.__mediaSessionHandlers && typeof window.__mediaSessionHandlers['play'] === 'function') {
                                try { window.__mediaSessionHandlers['play'](); } catch(e){}
                            }

                            // 2. Direct HTML5 audio resume fallback (Online TTS only — never wake stray <audio> while Device TTS is active)
                            if (!nativeAlreadyPlaying && (window.__is_online_tts_active || window.__active_html5_audio)) {
                                if (window.__active_html5_audio && window.__active_html5_audio.paused) {
                                    window.__active_html5_audio.play().catch(() => {});
                                }
                                document.querySelectorAll('audio').forEach(a => {
                                    if (a.paused && a.src) {
                                        a.play().catch(() => {});
                                    }
                                });
                            }

                            // 3. Resume SpeechSynthesis state & process queue (Device TTS only)
                            if (!window.__is_online_tts_active && !window.__active_html5_audio) {
                                if (window.speechSynthesis) {
                                    window.speechSynthesis.paused = false;
                                    window.speechSynthesis.speaking = true;
                                }
                                const resumeUttId = window.__android_active_utterance_id || window.__last_active_utterance_id;
                                if (!nativeAlreadyPlaying && window.__android_speech_queue && window.__android_speech_queue.length > 0) {
                                    isProcessingQueue = false;
                                    window.__android_process_next_queue();
                                } else if (resumeUttId) {
                                    const utt = (window.__android_tts_utterances || {})[resumeUttId];
                                    if (utt) {
                                        dispatchUtteranceEvent(utt, 'resume');
                                    }
                                }
                            }

                            return true;
                        } catch(e) {
                            console.error("Resume error", e);
                            return false;
                        } finally {
                            window.__suppress_resume_bridge = prevSuppress;
                        }
                    };

                    window.__android_tts_pause = function() {
                        try {
                            clearWebAudioTimers();

                            // 1. Direct explicit API on window.reader or global handlePause
                            if (window.reader && typeof window.reader.pause === 'function') {
                                try { window.reader.pause(); } catch(e){}
                            }
                            if (typeof window.handlePause === 'function') {
                                try { window.handlePause(); } catch(e){}
                            }
                            if (window.__mediaSessionHandlers && typeof window.__mediaSessionHandlers['pause'] === 'function') {
                                try { window.__mediaSessionHandlers['pause'](); } catch(e){}
                            }

                            // 2. Pause all HTML5 Audio directly (Online TTS)
                            if (window.__active_html5_audio && !window.__active_html5_audio.paused) {
                                window.__active_html5_audio.pause();
                            }
                            document.querySelectorAll('audio').forEach(a => {
                                if (!a.paused) {
                                    a.pause();
                                }
                            });

                            // 3. Pause SpeechSynthesis & release queue lock (Device TTS)
                            isProcessingQueue = false;
                            if (window.speechSynthesis) {
                                window.speechSynthesis.paused = true;
                                window.speechSynthesis.speaking = true;
                            }
                            if (window.__android_active_utterance_id) {
                                const utt = (window.__android_tts_utterances || {})[window.__android_active_utterance_id];
                                if (utt) {
                                    dispatchUtteranceEvent(utt, 'pause');
                                }
                            }

                            // 4. Fallback DOM button if window.reader is not present
                            if (!window.reader || typeof window.reader.pause !== 'function') {
                                const pauseBtn = document.querySelector('.tts-pause, [data-action="pause"], #pause-button, .reader-pause.active, .audio-pause, .pause-btn, [aria-label*="Pause" i], [title*="หยุด" i], [aria-label*="หยุด" i], .fa-pause, .btn-pause, .tts-play.active, .btn-play.active');
                                if (pauseBtn) {
                                    simulateFullClick(pauseBtn);
                                }
                            }
                            return true;
                        } catch(e) {
                            console.error("Pause error", e);
                            return false;
                        }
                    };

                    // Move to Next Sentence / Paragraph in the web TTS reader (NEVER hop chapter from notification button)
                    window.__android_tts_next = function() {
                        try {
                            // 1. Check direct JS methods on window for line/sentence skip
                            if (window.reader && typeof window.reader.nextParagraph === 'function') {
                                try { window.reader.nextParagraph(); return 'reader_nextParagraph'; } catch(e){}
                            }
                            if (window.reader && typeof window.reader.nextLine === 'function') {
                                try { window.reader.nextLine(); return 'reader_nextLine'; } catch(e){}
                            }
                            if (typeof window.readNextSentence === 'function') {
                                try { window.readNextSentence(); return 'readNextSentence'; } catch(e){}
                            }
                            if (typeof window.nextSentence === 'function') {
                                try { window.nextSentence(); return 'nextSentence'; } catch(e){}
                            }

                            // 2. Next paragraph/line/sentence controls on web TTS reader UI
                            const nextParaSelectors = [
                                '.tts-next', '.btn-next-para', '[data-action="next-para"]', '.reader-next',
                                '.next-sentence', '.next-para', '[title*="ถัดไป" i]:not([title*="ตอน" i]):not([title*="บท" i])',
                                '[aria-label*="Next" i]:not([aria-label*="Chapter" i])', '[aria-label*="ถัดไป" i]:not([aria-label*="ตอน" i])',
                                '.btn-next-sentence', '.btn-next-line', '#next-sentence-btn', '.audio-next',
                                '.novel-next-para', '.tts-btn-next', '#tts-next', '#btn-next-sentence',
                                '[data-cmd*="next-sentence" i]', '[data-role*="next-para" i]', '[class*="next-line" i]',
                                '[class*="next-sentence" i]', '.fa-step-forward', 'button:has(.fa-step-forward)',
                                'button:has(.fa-forward)'
                            ];
                            for (let s of nextParaSelectors) {
                                let el = document.querySelector(s);
                                if (el && el.offsetParent !== null) {
                                    simulateFullClick(el);
                                    return 'clicked_next_para_' + s;
                                }
                            }
                            for (let s of nextParaSelectors) {
                                let el = document.querySelector(s);
                                if (el) {
                                    simulateFullClick(el);
                                    return 'clicked_next_para_' + s;
                                }
                            }

                            // 3. Web Novel Reader Active Sentence / Element Navigation: Find next sentence/paragraph element in DOM and click it
                            const activeSentenceSelectors = [
                                '.reading', '.tts-reading', '.active-sentence', '.highlight-reading',
                                '.highlight', '[data-reading="true"]', '.current-read', '.reading-active',
                                '.active-para', '.speech-highlight', '.speaking', '.tts-active',
                                'span.active', 'p.active', '.text-reading', '.current-sentence'
                            ];
                            let currentReadingEl = null;
                            for (let sel of activeSentenceSelectors) {
                                currentReadingEl = document.querySelector(sel);
                                if (currentReadingEl) break;
                            }

                            if (currentReadingEl) {
                                let nextEl = currentReadingEl.nextElementSibling;
                                while (nextEl && nextEl.tagName !== 'P' && nextEl.tagName !== 'DIV' && nextEl.tagName !== 'SPAN' && !nextEl.classList.contains('sentence') && !nextEl.classList.contains('text-line')) {
                                    nextEl = nextEl.nextElementSibling;
                                }
                                if (!nextEl && currentReadingEl.parentElement) {
                                    let parentNext = currentReadingEl.parentElement.nextElementSibling;
                                    if (parentNext) {
                                        nextEl = parentNext.querySelector('p, .sentence, span, .text-line') || parentNext;
                                    }
                                }
                                if (nextEl) {
                                    try {
                                        currentReadingEl.classList.remove('reading', 'tts-reading', 'active-sentence', 'highlight', 'current-read', 'reading-active', 'active');
                                        nextEl.classList.add('reading', 'active-sentence');
                                    } catch(e){}
                                    simulateFullClick(nextEl);
                                    nextEl.scrollIntoView({ behavior: 'smooth', block: 'center' });
                                    return 'clicked_next_dom_element';
                                }
                            }

                            // 4. If speech utterance active, finish it to trigger onend and jump to next sentence naturally
                            if (window.__android_active_utterance_id) {
                                const activeId = window.__android_active_utterance_id;
                                const currUtt = (window.__android_tts_utterances || {})[activeId];
                                if (currUtt) {
                                    delete window.__android_tts_utterances[activeId];
                                    window.__android_active_utterance_id = null;
                                    dispatchUtteranceEvent(currUtt, 'end');
                                    return 'advanced_speech_utterance';
                                }
                            }

                            // 5. If playing HTML5 Audio, advance 10 seconds or trigger ended
                            if (window.__active_html5_audio && !isNaN(window.__active_html5_audio.duration)) {
                                try {
                                    window.__active_html5_audio.currentTime = Math.min(window.__active_html5_audio.duration - 0.5, window.__active_html5_audio.currentTime + 10);
                                    return 'forwarded_audio';
                                } catch(e){}
                            }

                            // Scroll slightly down to follow reading
                            window.scrollBy({ top: window.innerHeight * 0.35, behavior: 'smooth' });
                            return 'scrolled_down';
                        } catch(e) {
                            console.error("Next sentence error", e);
                            return false;
                        }
                    };

                    // Move to Previous Sentence / Paragraph in the web TTS reader (NEVER hop chapter from notification button)
                    window.__android_tts_prev = function() {
                        try {
                            // 1. Check direct JS methods on window for previous line/sentence
                            if (window.reader && typeof window.reader.prevParagraph === 'function') {
                                try { window.reader.prevParagraph(); return 'reader_prevParagraph'; } catch(e){}
                            }
                            if (window.reader && typeof window.reader.prevLine === 'function') {
                                try { window.reader.prevLine(); return 'reader_prevLine'; } catch(e){}
                            }
                            if (typeof window.readPrevSentence === 'function') {
                                try { window.readPrevSentence(); return 'readPrevSentence'; } catch(e){}
                            }
                            if (typeof window.prevSentence === 'function') {
                                try { window.prevSentence(); return 'prevSentence'; } catch(e){}
                            }

                            // 2. Previous paragraph/sentence controls on web novel readers
                            const prevParaSelectors = [
                                '.tts-prev', '.btn-prev-para', '[data-action="prev-para"]', '.reader-prev',
                                '.prev-sentence', '.prev-para', '[title*="ย้อน" i]:not([title*="ตอน" i])',
                                '[title*="ก่อน" i]:not([title*="ตอน" i]):not([title*="บท" i])',
                                '[aria-label*="ย้อน" i]:not([aria-label*="ตอน" i])',
                                '[aria-label*="ก่อน" i]:not([aria-label*="ตอน" i])',
                                '[aria-label*="Previous" i]:not([aria-label*="Chapter" i])',
                                '.btn-prev-sentence', '.btn-prev-speech', '#btn-prev-tts', '.tts-backward',
                                '[data-action="prev-sentence"]', '.btn-prev-line', '#prev-sentence-btn',
                                '.audio-prev', '.novel-prev-para', '.tts-btn-prev', '#tts-prev',
                                '#btn-prev-sentence', '[data-cmd*="prev-sentence" i]', '[data-role*="prev-para" i]',
                                '[class*="prev-line" i]', '[class*="prev-sentence" i]',
                                '.fa-step-backward', 'button:has(.fa-step-backward)', '.fa-backward', 'button:has(.fa-backward)'
                            ];
                            for (let s of prevParaSelectors) {
                                let el = document.querySelector(s);
                                if (el && el.offsetParent !== null) {
                                    simulateFullClick(el);
                                    return 'clicked_prev_para_' + s;
                                }
                            }
                            for (let s of prevParaSelectors) {
                                let el = document.querySelector(s);
                                if (el) {
                                    simulateFullClick(el);
                                    return 'clicked_prev_para_' + s;
                                }
                            }

                            // 3. Web Novel Reader Active Sentence / Element Navigation: Find previous element in DOM
                            const activeSentenceSelectors = [
                                '.reading', '.tts-reading', '.active-sentence', '.highlight-reading',
                                '.highlight', '[data-reading="true"]', '.current-read', '.reading-active',
                                '.active-para', '.speech-highlight', '.speaking', '.tts-active',
                                'span.active', 'p.active', '.text-reading', '.current-sentence'
                            ];
                            let currentReadingEl = null;
                            for (let sel of activeSentenceSelectors) {
                                currentReadingEl = document.querySelector(sel);
                                if (currentReadingEl) break;
                            }

                            if (currentReadingEl) {
                                let prevEl = currentReadingEl.previousElementSibling;
                                while (prevEl && prevEl.tagName !== 'P' && prevEl.tagName !== 'DIV' && prevEl.tagName !== 'SPAN' && !prevEl.classList.contains('sentence') && !prevEl.classList.contains('text-line')) {
                                    prevEl = prevEl.previousElementSibling;
                                }
                                if (!prevEl && currentReadingEl.parentElement) {
                                    let parentPrev = currentReadingEl.parentElement.previousElementSibling;
                                    if (parentPrev) {
                                        prevEl = parentPrev.querySelector('p, .sentence, span, .text-line') || parentPrev;
                                    }
                                }
                                if (prevEl) {
                                    try {
                                        currentReadingEl.classList.remove('reading', 'tts-reading', 'active-sentence', 'highlight', 'current-read', 'reading-active', 'active');
                                        prevEl.classList.add('reading', 'active-sentence');
                                    } catch(e){}
                                    simulateFullClick(prevEl);
                                    prevEl.scrollIntoView({ behavior: 'smooth', block: 'center' });
                                    return 'clicked_prev_dom_element';
                                }
                            }

                            // 4. If playing HTML5 Audio, rewind 10s or restart current audio clip
                            if (window.__active_html5_audio) {
                                try {
                                    if (window.__active_html5_audio.currentTime > 3) {
                                        window.__active_html5_audio.currentTime = 0;
                                        return 'restarted_audio';
                                    } else {
                                        window.__active_html5_audio.currentTime = Math.max(0, window.__active_html5_audio.currentTime - 10);
                                        return 'rewound_audio';
                                    }
                                } catch(e){}
                            }

                            // Scroll slightly up
                            window.scrollBy({ top: -window.innerHeight * 0.35, behavior: 'smooth' });
                            return 'scrolled_up';
                        } catch(e) {
                            console.error("Prev sentence error", e);
                            return false;
                        }
                    };

                    // 7. Expose convenient novel reader helper functions
                    window.readWithAndroidTts = function(text, title) {
                        if (window.AndroidTtsBridge) {
                            window.AndroidTtsBridge.speak(text, title || document.title);
                        }
                    };

                    window.readNovelPlaylist = function(paragraphs, title, startIndex) {
                        if (!window.AndroidTtsBridge) return;
                        if (Array.isArray(paragraphs)) {
                            window.AndroidTtsBridge.speakParagraphs(JSON.stringify(paragraphs), title || document.title, startIndex || 0);
                        } else {
                            window.AndroidTtsBridge.speak(paragraphs, title || document.title);
                        }
                    };

                    // 6. Universal Client-Side Download Interceptor (.txt / Blob / Data URLs)
                    try {
                        document.addEventListener('click', function(e) {
                            var target = e.target;
                            while (target && target !== document.body && target.tagName !== 'A') {
                                target = target.parentElement;
                            }
                            if (target && target.tagName === 'A') {
                                var href = target.href || '';
                                var downloadAttr = target.getAttribute('download');
                                if (downloadAttr !== null || href.startsWith('blob:') || href.startsWith('data:')) {
                                    if (href.startsWith('blob:') || href.startsWith('data:')) {
                                        e.preventDefault();
                                        e.stopPropagation();
                                        var fname = downloadAttr || ('novel_' + Date.now() + '.txt');
                                        fetch(href)
                                            .then(function(res) { return res.blob(); })
                                            .then(function(blob) {
                                                var reader = new FileReader();
                                                reader.onloadend = function() {
                                                    if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.saveBase64File === 'function') {
                                                        var finalName = fname;
                                                        if ((!downloadAttr || downloadAttr === '') && blob && blob.type) {
                                                            var mime = blob.type.toLowerCase();
                                                            if (mime.includes('json')) finalName = 'novel_' + Date.now() + '.json';
                                                            else if (mime.includes('epub')) finalName = 'novel_' + Date.now() + '.epub';
                                                            else if (mime.includes('pdf')) finalName = 'novel_' + Date.now() + '.pdf';
                                                        }
                                                        window.AndroidTtsBridge.saveBase64File(reader.result, (blob && blob.type) || 'text/plain', finalName);
                                                    }
                                                };
                                                reader.readAsDataURL(blob);
                                            })
                                            .catch(function(err) {
                                                console.error("[Download Blob Error]", err);
                                            });
                                    }
                                }
                            }
                        }, true);

                        if (typeof window.saveAs === 'undefined') {
                            window.saveAs = function(blob, filename) {
                                var reader = new FileReader();
                                reader.onloadend = function() {
                                    if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.saveBase64File === 'function') {
                                        window.AndroidTtsBridge.saveBase64File(reader.result, (blob && blob.type) || 'text/plain', filename || ('novel_' + Date.now() + '.txt'));
                                    }
                                };
                                reader.readAsDataURL(blob);
                            };
                        }
                    } catch(dlErr) {
                        console.error("[Download Interceptor Error]", dlErr);
                    }

                    console.log("[NovelAI Android Bridge] Bidirectional Web Speech & Download Polyfill successfully installed.");
                } catch(globalErr) {
                    console.error("[NovelAI Bridge Fatal]", globalErr);
                }
            })();
        """

        val INJECTION_SCRIPT = INJECTION_PART_1 + INJECTION_PART_2

        /**
         * Google Chrome-style Webpage Translation Injection Engine
         * - Detects source language (<html lang> + Unicode script heuristic)
         * - Keeps Google Translate Element alive so Original <-> Target toggling is instant
         * - Reports 'translated' only after DOM actually switches to translated-ltr/rtl
         * - Restores original text non-destructively (never wipes SPA/React event listeners via innerHTML)
         */
        const val TRANSLATE_INJECTION_SCRIPT = """
            (function() {
                if (window.__chrome_translate_installed) {
                    if (typeof window.__chrome_detect_lang === 'function') {
                        window.__chrome_detect_lang();
                    }
                    return;
                }
                window.__chrome_translate_installed = true;

                try {
                    // 1. Hide Google Translate legacy banners, tooltips, and highlights cleanly
                    var style = document.createElement('style');
                    style.id = 'chrome-translate-style';
                    style.innerHTML = `
                        .goog-te-banner-frame { display: none !important; }
                        .goog-te-banner-frame.skiptranslate { display: none !important; }
                        .goog-te-gadget { display: none !important; font-size: 0px !important; }
                        .goog-te-gadget span { display: none !important; }
                        .goog-tooltip { display: none !important; }
                        .goog-tooltip:hover { display: none !important; }
                        .goog-text-highlight { background-color: transparent !important; box-shadow: none !important; }
                        body { top: 0px !important; position: static !important; }
                        #goog-gt-tt { display: none !important; }
                        #google_translate_element { display: none !important; }
                        .skiptranslate iframe { display: none !important; }
                        font[style*="vertical-align"] { vertical-align: inherit !important; }
                    `;
                    (document.head || document.documentElement).appendChild(style);

                    function reportStatus(status, value) {
                        try {
                            if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.onTranslationStatus === 'function') {
                                window.AndroidTtsBridge.onTranslationStatus(status, value || '');
                            }
                        } catch(e) {}
                    }

                    function ensureTranslateElement() {
                        if (!document.getElementById('google_translate_element')) {
                            var div = document.createElement('div');
                            div.id = 'google_translate_element';
                            div.style.display = 'none';
                            (document.body || document.documentElement).appendChild(div);
                        }
                    }

                    function clearGoogTransCookies() {
                        var host = location.hostname || '';
                        var domains = [host, '.' + host, ''];
                        var parts = host.split('.');
                        while (parts.length > 1) {
                            domains.push('.' + parts.join('.'));
                            parts.shift();
                        }
                        var paths = ['/', location.pathname || '/', ''];
                        domains.forEach(function(d) {
                            paths.forEach(function(p) {
                                document.cookie = 'googtrans=; expires=Thu, 01 Jan 1970 00:00:00 UTC;' +
                                    (d ? ' domain=' + d + ';' : '') +
                                    (p ? ' path=' + p + ';' : '');
                            });
                        });
                    }

                    function setGoogTransCookies(sourceLang, targetLang) {
                        var src = sourceLang || 'auto';
                        var host = location.hostname || '';
                        document.cookie = "googtrans=/" + src + "/" + targetLang + "; path=/;";
                        if (host) {
                            document.cookie = "googtrans=/" + src + "/" + targetLang + "; path=/; domain=" + host;
                            document.cookie = "googtrans=/" + src + "/" + targetLang + "; path=/; domain=." + host;
                        }
                    }

                    // 2. Source language detection (mirrors Chrome's page language chip)
                    window.__chrome_detect_lang = function() {
                        try {
                            if (document.documentElement.classList.contains('translated-ltr') ||
                                document.documentElement.classList.contains('translated-rtl')) {
                                return;
                            }
                            var detected = '';
                            var text = (document.body && document.body.innerText) ? document.body.innerText.slice(0, 2200) : '';
                            var thCount = (text.match(/[\u0E00-\u0E7F]/g) || []).length;
                            var jpCount = (text.match(/[\u3040-\u30FF]/g) || []).length;
                            var koCount = (text.match(/[\uAC00-\uD7AF]/g) || []).length;
                            var cjkCount = (text.match(/[\u4E00-\u9FFF]/g) || []).length;
                            var ruCount = (text.match(/[\u0400-\u04FF]/g) || []).length;
                            var latinCount = (text.match(/[A-Za-z]/g) || []).length;

                            if (thCount >= 25 && thCount > latinCount * 0.4) {
                                detected = 'th';
                            } else if (jpCount >= 12) {
                                detected = 'ja';
                            } else if (koCount >= 12) {
                                detected = 'ko';
                            } else if (cjkCount >= 18) {
                                detected = 'zh-CN';
                            } else if (ruCount >= 20) {
                                detected = 'ru';
                            } else {
                                var htmlLang = (document.documentElement.getAttribute('lang') || '').toLowerCase();
                                if (htmlLang) {
                                    if (htmlLang.indexOf('zh-tw') === 0 || htmlLang.indexOf('zh-hant') === 0) detected = 'zh-TW';
                                    else if (htmlLang.indexOf('zh') === 0) detected = 'zh-CN';
                                    else if (htmlLang.indexOf('ja') === 0) detected = 'ja';
                                    else if (htmlLang.indexOf('ko') === 0) detected = 'ko';
                                    else if (htmlLang.indexOf('th') === 0) detected = 'th';
                                    else if (htmlLang.indexOf('vi') === 0) detected = 'vi';
                                    else if (htmlLang.indexOf('fr') === 0) detected = 'fr';
                                    else if (htmlLang.indexOf('de') === 0) detected = 'de';
                                    else if (htmlLang.indexOf('es') === 0) detected = 'es';
                                    else if (htmlLang.indexOf('ru') === 0) detected = 'ru';
                                    else if (htmlLang.indexOf('en') === 0) detected = 'en';
                                }
                                if (!detected && latinCount >= 30) {
                                    detected = 'en';
                                }
                            }
                            if (detected) {
                                window.__chrome_source_lang = detected;
                                reportStatus('detected', detected);
                            }
                        } catch(e) {}
                    };

                    // 3. Init Google Translate widget once per page
                    window.googleTranslateElementInit = function() {
                        try {
                            new google.translate.TranslateElement({
                                pageLanguage: 'auto',
                                autoDisplay: false,
                                multilanguagePage: true
                            }, 'google_translate_element');
                        } catch(e) {
                            console.error('Google Translate Init Error', e);
                        }
                    };

                    function loadGoogleTranslateScript() {
                        ensureTranslateElement();
                        if (!document.getElementById('google-translate-script')) {
                            var script = document.createElement('script');
                            script.id = 'google-translate-script';
                            script.src = 'https://translate.google.com/translate_a/element.js?cb=googleTranslateElementInit';
                            script.async = true;
                            (document.head || document.documentElement).appendChild(script);
                        }
                    }

                    window.__chrome_translate_interval = null;
                    window.__chrome_translate_wait_timer = null;
                    window.__chrome_restore_timer = null;

                    function clearTranslateTimers() {
                        if (window.__chrome_translate_interval) {
                            clearInterval(window.__chrome_translate_interval);
                            window.__chrome_translate_interval = null;
                        }
                        if (window.__chrome_translate_wait_timer) {
                            clearInterval(window.__chrome_translate_wait_timer);
                            window.__chrome_translate_wait_timer = null;
                        }
                        if (window.__chrome_restore_timer) {
                            clearTimeout(window.__chrome_restore_timer);
                            window.__chrome_restore_timer = null;
                        }
                    }

                    function triggerCombo(select, langValue) {
                        if (!select) return;
                        select.value = langValue;
                        select.dispatchEvent(new Event('change', { bubbles: true }));
                        select.dispatchEvent(new Event('input', { bubbles: true }));
                        if (typeof select.onchange === 'function') {
                            try { select.onchange(); } catch(e) {}
                        }
                    }

                    function waitForTranslatedClass(targetLang) {
                        var ticks = 0;
                        if (window.__chrome_translate_wait_timer) {
                            clearInterval(window.__chrome_translate_wait_timer);
                        }
                        window.__chrome_translate_wait_timer = setInterval(function() {
                            ticks++;
                            var isDone = document.documentElement.classList.contains('translated-ltr') ||
                                         document.documentElement.classList.contains('translated-rtl');
                            if (isDone || ticks >= 25) { // Up to ~3.75s max wait after triggering combo
                                clearInterval(window.__chrome_translate_wait_timer);
                                window.__chrome_translate_wait_timer = null;
                                reportStatus('translated', targetLang);
                            }
                        }, 150);
                    }

                    // 4. Trigger Translation
                    window.__chrome_translate_to = function(targetLang, force, sourceLang) {
                        try {
                            targetLang = targetLang || 'th';
                            sourceLang = sourceLang || 'auto';
                            clearTranslateTimers();
                            ensureTranslateElement();
                            loadGoogleTranslateScript();
                            reportStatus('translating', targetLang);
                            setGoogTransCookies(sourceLang, targetLang);

                            function applyToSelect(select) {
                                if (force || (sourceLang !== 'auto' && select.value === targetLang)) {
                                    // Reset to original briefly so Google re-evaluates with new source/dynamic text
                                    triggerCombo(select, '');
                                    setTimeout(function() {
                                        setGoogTransCookies(sourceLang, targetLang);
                                        triggerCombo(select, targetLang);
                                        waitForTranslatedClass(targetLang);
                                    }, 160);
                                } else {
                                    triggerCombo(select, targetLang);
                                    waitForTranslatedClass(targetLang);
                                }
                            }

                            var select = document.querySelector('.goog-te-combo');
                            if (select) {
                                applyToSelect(select);
                                return;
                            }

                            // Poll up to 10.5 seconds for Google Translate widget to finish initializing
                            var attempts = 0;
                            window.__chrome_translate_interval = setInterval(function() {
                                attempts++;
                                var sel = document.querySelector('.goog-te-combo');
                                if (sel) {
                                    clearInterval(window.__chrome_translate_interval);
                                    window.__chrome_translate_interval = null;
                                    applyToSelect(sel);
                                } else if (attempts >= 70) {
                                    clearInterval(window.__chrome_translate_interval);
                                    window.__chrome_translate_interval = null;
                                    reportStatus('error', 'timeout');
                                }
                            }, 150);
                        } catch(e) {
                            console.error("Translate error", e);
                            reportStatus('error', e.message);
                        }
                    };

                    // 5. Non-destructive Restore Original (preserves SPA/React event listeners & audio!)
                    window.__chrome_translate_restore = function() {
                        try {
                            clearTranslateTimers();
                            clearGoogTransCookies();

                            var restoredViaWidget = false;

                            // Try Google Translate's own internal "Show original" button inside its hidden iframe
                            try {
                                var iframes = document.querySelectorAll('iframe.goog-te-banner-frame, .skiptranslate iframe');
                                for (var i = 0; i < iframes.length; i++) {
                                    var frame = iframes[i];
                                    var doc = frame.contentDocument || (frame.contentWindow ? frame.contentWindow.document : null);
                                    if (!doc) continue;
                                    var restoreBtn = doc.querySelector('[id$=".restore"], button[id*="restore"], a[id*="restore"]');
                                    if (restoreBtn) {
                                        restoreBtn.click();
                                        restoredViaWidget = true;
                                        break;
                                    }
                                }
                            } catch(e) {}

                            // Also reset .goog-te-combo cleanly so future translations work immediately
                            var select = document.querySelector('.goog-te-combo');
                            if (select) {
                                var origOption = select.querySelector('option[value=""]') || select.options[0];
                                if (origOption) {
                                    triggerCombo(select, origOption.value);
                                    restoredViaWidget = true;
                                }
                            }

                            // Verify shortly after: if page is still stuck in translated-ltr/rtl, reload cleanly with saved scroll
                            window.__chrome_restore_timer = setTimeout(function() {
                                var stillTranslated = document.documentElement.classList.contains('translated-ltr') ||
                                                      document.documentElement.classList.contains('translated-rtl');
                                if (stillTranslated) {
                                    try {
                                        var y = window.scrollY || window.pageYOffset || 0;
                                        if (y > 0) sessionStorage.setItem('__novel_saved_scroll', String(y));
                                    } catch(e) {}
                                    clearGoogTransCookies();
                                    location.reload();
                                } else {
                                    document.body.style.top = '0px';
                                    document.body.style.position = '';
                                    reportStatus('original', '');
                                }
                            }, restoredViaWidget ? 450 : 120);

                            return restoredViaWidget;
                        } catch(e) {
                            console.error("Restore error", e);
                            reportStatus('original', '');
                            return false;
                        }
                    };

                    // Detect page language & preload Google Translate silently in background
                    window.__chrome_detect_lang();
                    loadGoogleTranslateScript();
                } catch(err) {
                    console.error("Translate engine setup error", err);
                }
            })();
        """
    }
}
