package com.example.data.download

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLDecoder

object DownloadHelper {
    private const val TAG = "DownloadHelper"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _downloadsFlow = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloadsFlow = _downloadsFlow.asStateFlow()

    private var isReceiverRegistered = false

    private val downloadCompleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                context?.let { ctx ->
                    refreshDownloads(ctx)
                }
            }
        }
    }

    fun init(context: Context) {
        if (!isReceiverRegistered) {
            try {
                val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.applicationContext.registerReceiver(
                        downloadCompleteReceiver,
                        filter,
                        Context.RECEIVER_EXPORTED
                    )
                } else {
                    context.applicationContext.registerReceiver(downloadCompleteReceiver, filter)
                }
                isReceiverRegistered = true
            } catch (e: Exception) {
                Log.w(TAG, "Error registering download complete receiver: ${e.message}")
            }
        }
        refreshDownloads(context)
    }

    fun sanitizeFileName(rawName: String?): String {
        val fallback = "download_${System.currentTimeMillis()}"
        val cleaned = (rawName?.ifBlank { null } ?: fallback)
            .replace("[/\\\\:*?\"<>|\\x00-\\x1F]".toRegex(), "_")
            .replace("..", "_")
            .trim(' ', '.')
        return cleaned.ifBlank { fallback }
    }

    fun refreshDownloads(context: Context) {
        val appContext = context.applicationContext
        ioScope.launch {
            refreshDownloadsNow(appContext)
        }
    }

    private fun refreshDownloadsNow(context: Context) {
        val files = mutableListOf<DownloadItem>()
        val seenPaths = mutableSetOf<String>()
        val seenKeys = mutableSetOf<String>()

        try {
            // 1. Public Downloads folder first (prefer public copy so user sees the real shared file)
            val publicDownloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (publicDownloadDir != null && publicDownloadDir.exists()) {
                publicDownloadDir.listFiles()?.forEach { file ->
                    if (file.isFile && seenPaths.add(file.absolutePath)) {
                        val key = "${file.name.lowercase()}|${file.length()}"
                        if (seenKeys.add(key)) {
                            files.add(DownloadItem(fileName = file.name, file = file))
                        }
                    }
                }
            }

            // 2. App-specific download folder (skip exact duplicates already listed from public Downloads)
            val appDownloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (appDownloadDir != null && appDownloadDir.exists()) {
                appDownloadDir.listFiles()?.forEach { file ->
                    if (file.isFile && seenPaths.add(file.absolutePath)) {
                        val key = "${file.name.lowercase()}|${file.length()}"
                        if (seenKeys.add(key)) {
                            files.add(DownloadItem(fileName = file.name, file = file))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error scanning downloads: ${e.message}")
        }

        // Sort by newest first
        val sortedList = files.sortedByDescending { it.lastModified }
        _downloadsFlow.value = sortedList
    }

    fun downloadFromWeb(
        context: Context,
        url: String,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimetype: String? = null,
        preferredFileName: String? = null,
        onDownloadStarted: ((fileName: String) -> Unit)? = null,
        onDownloadEnqueued: ((downloadId: Long, fileName: String) -> Unit)? = null
    ): Boolean {
        try {
            var guessedName = preferredFileName?.takeIf { it.isNotBlank() }
                ?: URLUtil.guessFileName(url, contentDisposition, mimetype)
            try {
                guessedName = URLDecoder.decode(guessedName, "UTF-8")
            } catch (_: Exception) {}
            val cleanFileName = sanitizeFileName(guessedName)

            // Target destination: Public Downloads on Android 10+ (no storage permission needed with DownloadManager),
            // fallback to app-specific Download dir on older Android or if public dir fails.
            val appDownloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: context.filesDir
            if (!appDownloadDir.exists()) {
                appDownloadDir.mkdirs()
            }
            val appTargetFile = File(appDownloadDir, cleanFileName)
            val uri = Uri.parse(url)

            val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            if (downloadManager != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                val request = DownloadManager.Request(uri).apply {
                    setTitle(cleanFileName)
                    setDescription("กำลังดาวน์โหลดจากเว็บไซต์...")
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, cleanFileName)
                    } else {
                        if (appTargetFile.exists()) {
                            appTargetFile.delete()
                        }
                        setDestinationUri(Uri.fromFile(appTargetFile))
                    }
                    setMimeType(mimetype ?: DownloadItem.getMimeType(appTargetFile))

                    // Cookie forwarding
                    val cookies = CookieManager.getInstance().getCookie(url)
                    if (!cookies.isNullOrBlank()) {
                        addRequestHeader("Cookie", cookies)
                    }
                    if (!userAgent.isNullOrBlank()) {
                        addRequestHeader("User-Agent", userAgent)
                    }
                }

                val enqueuedId = try {
                    downloadManager.enqueue(request)
                } catch (ePublic: Exception) {
                    Log.w(TAG, "Public DownloadManager destination failed, falling back to app dir: ${ePublic.message}")
                    if (appTargetFile.exists()) {
                        appTargetFile.delete()
                    }
                    val fallbackRequest = DownloadManager.Request(uri).apply {
                        setTitle(cleanFileName)
                        setDescription("กำลังดาวน์โหลดจากเว็บไซต์...")
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationUri(Uri.fromFile(appTargetFile))
                        setMimeType(mimetype ?: DownloadItem.getMimeType(appTargetFile))
                        val cookies = CookieManager.getInstance().getCookie(url)
                        if (!cookies.isNullOrBlank()) addRequestHeader("Cookie", cookies)
                        if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                    }
                    downloadManager.enqueue(fallbackRequest)
                }
                onDownloadStarted?.invoke(cleanFileName)
                onDownloadEnqueued?.invoke(enqueuedId, cleanFileName)
                Toast.makeText(context, "กำลังดาวน์โหลด: $cleanFileName", Toast.LENGTH_SHORT).show()
                refreshDownloads(context)
                return true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting download: ${e.message}", e)
            Toast.makeText(context, "ไม่สามารถเริ่มดาวน์โหลดได้: ${e.message}", Toast.LENGTH_LONG).show()
        }
        return false
    }

    fun openFile(
        context: Context,
        item: DownloadItem
    ) {
        try {
            if (!item.file.exists()) {
                Toast.makeText(context, "ไม่พบไฟล์ (อาจถูกลบไปแล้ว)", Toast.LENGTH_SHORT).show()
                refreshDownloads(context)
                return
            }

            // Standard Open with Android system app / chooser via FileProvider (Google Chrome style)
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                item.file
            )

            val mime = item.mimeType.ifBlank { "*/*" }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(Intent.createChooser(intent, "เปิดไฟล์: ${item.fileName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) {
            Log.e(TAG, "Error opening file: ${e.message}", e)
            Toast.makeText(context, "ไม่พบแอปที่รองรับการเปิดไฟล์นี้", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFile(context: Context, item: DownloadItem) {
        try {
            if (!item.file.exists()) {
                Toast.makeText(context, "ไม่พบไฟล์", Toast.LENGTH_SHORT).show()
                return
            }

            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                item.file
            )

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, item.fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            context.startActivity(Intent.createChooser(intent, "แชร์ไฟล์").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) {
            Log.e(TAG, "Error sharing file: ${e.message}", e)
            Toast.makeText(context, "ไม่สามารถแชร์ไฟล์ได้: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteCompanionDuplicate(context: Context, deletedName: String, deletedSize: Long, originalPath: String) {
        try {
            val dirs = listOfNotNull(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            )
            dirs.forEach { dir ->
                val candidate = File(dir, deletedName)
                if (candidate.exists() && candidate.absolutePath != originalPath && candidate.length() == deletedSize) {
                    candidate.delete()
                }
            }
        } catch (_: Exception) {}
    }

    suspend fun deleteFile(context: Context, item: DownloadItem): Boolean = withContext(Dispatchers.IO) {
        try {
            if (item.file.exists()) {
                val size = item.file.length()
                val name = item.file.name
                val path = item.file.absolutePath
                val deleted = item.file.delete()
                if (deleted) {
                    deleteCompanionDuplicate(context, name, size, path)
                }
                refreshDownloadsNow(context)
                return@withContext deleted
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting file: ${e.message}", e)
        }
        return@withContext false
    }

    fun doesFileExist(context: Context, fileName: String): Boolean {
        val safeName = sanitizeFileName(fileName)
        try {
            val appDownloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: context.filesDir
            val fileInApp = File(appDownloadDir, safeName)
            if (fileInApp.exists()) return true

            val publicDownloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (publicDownloadDir != null && File(publicDownloadDir, safeName).exists()) {
                return true
            }
        } catch (_: Exception) {}
        return false
    }

    suspend fun renameFile(context: Context, item: DownloadItem, newNameWithExt: String): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!item.file.exists()) return@withContext false
            val parentDir = item.file.parentFile ?: return@withContext false
            val safeName = sanitizeFileName(newNameWithExt)
            val newFile = File(parentDir, safeName)
            if (newFile.canonicalFile.parentFile != parentDir.canonicalFile) {
                return@withContext false
            }
            if (newFile.exists() && newFile.absolutePath != item.file.absolutePath) {
                return@withContext false
            }
            val oldName = item.file.name
            val oldSize = item.file.length()
            val oldPath = item.file.absolutePath
            val renamed = item.file.renameTo(newFile)
            if (renamed) {
                // Also rename exact duplicate in companion folder if present
                try {
                    val dirs = listOfNotNull(
                        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    )
                    dirs.forEach { dir ->
                        val companion = File(dir, oldName)
                        if (companion.exists() && companion.absolutePath != oldPath && companion.length() == oldSize) {
                            companion.renameTo(File(dir, safeName))
                        }
                    }
                } catch (_: Exception) {}
                refreshDownloadsNow(context)
            }
            return@withContext renamed
        } catch (e: Exception) {
            Log.e(TAG, "Error renaming file: ${e.message}", e)
            return@withContext false
        }
    }

    suspend fun deleteMultipleFiles(context: Context, items: List<DownloadItem>): Int = withContext(Dispatchers.IO) {
        var count = 0
        try {
            items.forEach { item ->
                if (item.file.exists()) {
                    val size = item.file.length()
                    val name = item.file.name
                    val path = item.file.absolutePath
                    if (item.file.delete()) {
                        deleteCompanionDuplicate(context, name, size, path)
                        count++
                    }
                }
            }
            if (count > 0) {
                refreshDownloadsNow(context)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error batch deleting files: ${e.message}", e)
        }
        return@withContext count
    }

    suspend fun readFileContent(file: File): String = withContext(Dispatchers.IO) {
        try {
            if (file.exists() && file.canRead()) {
                return@withContext file.readText()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading file content: ${e.message}", e)
        }
        return@withContext ""
    }
}
