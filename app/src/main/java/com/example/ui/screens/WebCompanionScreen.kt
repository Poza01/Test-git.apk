package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import org.json.JSONObject
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.bridge.NovelTtsBridge
import com.example.data.NovelPreferences
import com.example.data.download.DownloadHelper
import com.example.service.TtsForegroundService
import com.example.ui.components.ChromeContextMenuDialog
import com.example.ui.components.ChromeTranslateBar
import com.example.ui.components.ChromeTranslateSettingsDialog
import com.example.ui.components.DownloadsSheet
import com.example.ui.components.WebContextMenuData
import com.example.ui.components.shortLanguageName
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurface
import kotlinx.coroutines.delay

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebCompanionScreen(
    service: TtsForegroundService?,
    isBottomNavVisible: Boolean = false,
    onToggleBottomNav: () -> Unit = {},
    onNavigateToBackgroundSettings: () -> Unit = {},
    onNavigateToVoiceSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { NovelPreferences(context) }

    var currentUrl by remember { mutableStateOf(prefs.webUrl) }
    var inputUrl by remember { mutableStateOf(prefs.webUrl) }
    var pageTitle by remember { mutableStateOf("กำลังโหลดหน้าเว็บนิยาย...") }
    var pageProgress by remember { mutableFloatStateOf(0f) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }

    var isTranslateBarVisible by remember { mutableStateOf(prefs.showTranslateBar) }
    var isTranslated by remember { mutableStateOf(false) }
    var isTranslating by remember { mutableStateOf(false) }
    var targetLang by remember { mutableStateOf(prefs.targetLanguage) }
    var detectedSourceLang by remember { mutableStateOf("") }
    var manualSourceLang by remember { mutableStateOf("auto") }
    var isAutoTranslate by remember { mutableStateOf(prefs.isAutoTranslate) }
    var offerToTranslate by remember { mutableStateOf(prefs.offerToTranslate) }
    var alwaysTranslateLangs by remember { mutableStateOf(prefs.alwaysTranslateLangs) }
    var neverTranslateLangs by remember { mutableStateOf(prefs.neverTranslateLangs) }
    var neverTranslateSites by remember { mutableStateOf(prefs.neverTranslateSites) }

    var showChromeMenu by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var showTranslateSettingsDialog by remember { mutableStateOf(false) }
    var showNotifLayoutEditor by remember { mutableStateOf(false) }
    var pendingDownload by remember { mutableStateOf<ChromePendingDownload?>(null) }
    var activeDownloadFileName by remember { mutableStateOf<String?>(null) }
    var activeDownloadMessage by remember { mutableStateOf("กำลังดาวน์โหลด...") }
    var activeDownloadBytesDone by remember { mutableStateOf(0L) }
    var activeDownloadTotalBytes by remember { mutableStateOf(-1L) }
    var activeDownloadId by remember { mutableStateOf<Long?>(null) }
    var contextMenuData by remember { mutableStateOf<WebContextMenuData?>(null) }

    val currentHost = remember(currentUrl) {
        extractCleanHost(currentUrl)
    }

    LaunchedEffect(Unit) {
        DownloadHelper.init(context)
        try {
            val serviceIntent = Intent(context, TtsForegroundService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    // File Chooser Launcher supporting .json, .txt, epub, and all types for Web Import / Library Restore
    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback
        filePathCallback = null
        if (callback == null) return@rememberLauncherForActivityResult

        val dataIntent = result.data
        if (result.resultCode == android.app.Activity.RESULT_OK && dataIntent != null) {
            val clipData = dataIntent.clipData
            val dataUri = dataIntent.data
            val results: Array<Uri>? = when {
                clipData != null && clipData.itemCount > 0 -> {
                    Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
                }
                dataUri != null -> arrayOf(dataUri)
                else -> null
            }
            callback.onReceiveValue(results)
        } else {
            callback.onReceiveValue(null)
        }
    }

    val currentService by rememberUpdatedState(service)
    val bridge = remember {
        NovelTtsBridge(
            context = context,
            getService = { currentService ?: TtsForegroundService.instance },
            getWebView = { webViewInstance }
        )
    }

    // Safety timeout: Reset translating spinner after 15 seconds if no callback received
    LaunchedEffect(isTranslating) {
        if (isTranslating) {
            delay(15000)
            if (isTranslating) {
                isTranslating = false
            }
        }
    }

    // Safety timeout: Hide active download banner after 60 seconds if a download never reports completion
    LaunchedEffect(activeDownloadFileName) {
        if (activeDownloadFileName != null) {
            delay(60000)
            activeDownloadFileName = null
            activeDownloadBytesDone = 0L
            activeDownloadTotalBytes = -1L
            activeDownloadId = null
        }
    }

    // Poll DownloadManager for real-time MB & percentage progress on HTTP downloads
    LaunchedEffect(activeDownloadId) {
        val dlId = activeDownloadId ?: return@LaunchedEffect
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return@LaunchedEffect
        while (activeDownloadId == dlId) {
            try {
                val cursor = dm.query(DownloadManager.Query().setFilterById(dlId))
                cursor?.use { c ->
                    if (c.moveToFirst()) {
                        val bytesIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                        val totalIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                        val statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
                        val downloaded = if (bytesIdx >= 0) c.getLong(bytesIdx) else 0L
                        val total = if (totalIdx >= 0) c.getLong(totalIdx) else -1L
                        val status = if (statusIdx >= 0) c.getInt(statusIdx) else DownloadManager.STATUS_RUNNING
                        if (downloaded >= 0L) activeDownloadBytesDone = downloaded
                        if (total > 0L) activeDownloadTotalBytes = total
                        if (status == DownloadManager.STATUS_SUCCESSFUL || status == DownloadManager.STATUS_FAILED) {
                            activeDownloadId = null
                            activeDownloadFileName = null
                            activeDownloadBytesDone = 0L
                            activeDownloadTotalBytes = -1L
                            return@LaunchedEffect
                        }
                    }
                }
            } catch (_: Exception) {}
            delay(400)
        }
    }

    LaunchedEffect(service, webViewInstance) {
        bridge.attachServiceListener()
        webViewInstance?.evaluateJavascript("""
            (function() {
                if (window.__android_tts_sync_ready) {
                    window.__android_tts_sync_ready();
                }
            })();
        """.trimIndent(), null)

        bridge.onDownloadConfirmationRequested = { cleanFileName, cleanMime, tempFilePath, fileSizeBytes ->
            // Discard any previous staged temp file if a new download dialog replaces it
            pendingDownload?.tempFilePath?.let { oldPath ->
                if (oldPath != tempFilePath) bridge.discardPendingFile(oldPath)
            }
            val isDuplicate = DownloadHelper.doesFileExist(context, cleanFileName)
            pendingDownload = ChromePendingDownload(
                url = "",
                userAgent = null,
                contentDisposition = null,
                mimetype = cleanMime,
                fileName = cleanFileName,
                contentLength = fileSizeBytes,
                isDuplicate = isDuplicate,
                isBlob = false,
                tempFilePath = tempFilePath
            )
        }

        bridge.onDownloadStateChange = { isActive, fileName, message, bytesDone, totalBytes ->
            if (isActive) {
                activeDownloadFileName = fileName
                activeDownloadMessage = message.ifBlank { "กำลังดาวน์โหลด..." }
                activeDownloadBytesDone = bytesDone
                activeDownloadTotalBytes = totalBytes
            } else if (activeDownloadFileName == null || activeDownloadFileName == fileName) {
                activeDownloadFileName = null
                activeDownloadBytesDone = 0L
                activeDownloadTotalBytes = -1L
            }
        }

        bridge.onTranslationStatusChange = { status, value ->
            when (status) {
                "detected" -> {
                    if (value.isNotBlank()) {
                        detectedSourceLang = value
                        val host = extractCleanHost(currentUrl)
                        val isSiteBlocked = host.isNotBlank() && host in neverTranslateSites
                        val isLangBlocked = value in neverTranslateLangs
                        val shouldAlwaysTranslate = (value in alwaysTranslateLangs || isAutoTranslate) &&
                            !value.equals(targetLang, ignoreCase = true)
                        if (offerToTranslate && !isSiteBlocked && !isLangBlocked && shouldAlwaysTranslate &&
                            !isTranslated && !isTranslating
                        ) {
                            isTranslating = true
                            bridge.translatePage(targetLang, sourceLang = manualSourceLang)
                        }
                    }
                }
                "translating" -> {
                    isTranslating = true
                }
                "translated" -> {
                    isTranslating = false
                    isTranslated = true
                }
                "original" -> {
                    isTranslating = false
                    isTranslated = false
                }
                "error" -> {
                    isTranslating = false
                    Toast.makeText(context, "แปลภาษาไม่สำเร็จ กรุณาลองใหม่อีกครั้ง", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        val downloadCompleteReceiver = object : BroadcastReceiver() {
            override fun onReceive(recvContext: Context?, intent: Intent?) {
                if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val finishedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (finishedId != -1L && finishedId == activeDownloadId) {
                    val finishedName = activeDownloadFileName ?: "ไฟล์"
                    activeDownloadId = null
                    activeDownloadFileName = null
                    DownloadHelper.refreshDownloads(context)
                    Toast.makeText(context, "ดาวน์โหลดไฟล์สำเร็จ: $finishedName", Toast.LENGTH_SHORT).show()
                }
            }
        }
        try {
            ContextCompat.registerReceiver(
                context,
                downloadCompleteReceiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Exception) {}

        onDispose {
            try {
                context.unregisterReceiver(downloadCompleteReceiver)
            } catch (_: Exception) {}
            bridge.onDownloadConfirmationRequested = null
            bridge.onDownloadStateChange = null
            bridge.onTranslationStatusChange = null
            bridge.discardPendingFile(pendingDownload?.tempFilePath)
            filePathCallback?.onReceiveValue(null)
            filePathCallback = null
        }
    }

    // Handle back button for sheet dismissal, menu dismissal or web navigation history
    BackHandler(enabled = showDownloadsSheet || showChromeMenu || canGoBack) {
        if (showDownloadsSheet) {
            showDownloadsSheet = false
        } else if (showChromeMenu) {
            showChromeMenu = false
        } else if (canGoBack) {
            webViewInstance?.goBack()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F0F))
            .testTag("web_companion_screen")
    ) {
        // Top Omnibox & Web Navigation Bar (Google Chrome Style)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkSurface)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { webViewInstance?.goBack() },
                    enabled = canGoBack,
                    modifier = Modifier.size(36.dp).testTag("web_back_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "ย้อนกลับ",
                        tint = if (canGoBack) Color.White else Color(0xFF555555),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        val homeUrl = "https://plaaniyaythai-ai.ai.studio/"
                        inputUrl = homeUrl
                        currentUrl = homeUrl
                        prefs.webUrl = homeUrl
                        webViewInstance?.loadUrl(homeUrl)
                    },
                    modifier = Modifier.size(36.dp).testTag("web_home_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = "หน้าแรกเว็บนิยาย",
                        tint = AmberPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // URL Text Box
                OutlinedTextField(
                    value = inputUrl,
                    onValueChange = { inputUrl = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = Color.White
                    ),
                    leadingIcon = {
                        val isHttps = currentUrl.startsWith("https://", ignoreCase = true)
                        Icon(
                            imageVector = if (isHttps) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = if (isHttps) "HTTPS" else "HTTP ไม่ปลอดภัย",
                            tint = if (isHttps) Color(0xFF10B981) else AmberPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    trailingIcon = {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = AmberPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            IconButton(
                                onClick = { webViewInstance?.reload() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "รีโหลด",
                                    tint = Color(0xFF9CA3AF),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AmberPrimary,
                        unfocusedBorderColor = DarkBorder,
                        focusedContainerColor = Color(0xFF121212),
                        unfocusedContainerColor = Color(0xFF121212)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            var target = inputUrl.trim()
                            if (target.isBlank()) return@KeyboardActions
                            if (!target.startsWith("http://", ignoreCase = true) &&
                                !target.startsWith("https://", ignoreCase = true)
                            ) {
                                target = "https://$target"
                            }
                            inputUrl = target
                            currentUrl = target
                            prefs.webUrl = target
                            webViewInstance?.loadUrl(target)
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("web_url_input")
                )

                Spacer(modifier = Modifier.width(4.dp))

                // Chrome 3-Dots Menu Button (⋮)
                Box {
                    IconButton(
                        onClick = { showChromeMenu = !showChromeMenu },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("chrome_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "เมนูเพิ่มเติมแบบ Chrome",
                            tint = if (isTranslated) Color(0xFF8AB4F8) else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Chrome Dropdown Submenu
                    DropdownMenu(
                        expanded = showChromeMenu,
                        onDismissRequest = { showChromeMenu = false },
                        modifier = Modifier
                            .background(Color(0xFF202124))
                            .border(1.dp, Color(0xFF3C4043), RoundedCornerShape(14.dp))
                            .widthIn(min = 250.dp, max = 300.dp)
                            .testTag("chrome_overflow_menu")
                    ) {
                        // 1. Top Quick Action Bar (Chrome style icon row: Forward, Refresh, Home, External)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    showChromeMenu = false
                                    webViewInstance?.goForward()
                                },
                                enabled = canGoForward,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowForward,
                                    contentDescription = "ไปข้างหน้า",
                                    tint = if (canGoForward) Color.White else Color(0xFF555555),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    showChromeMenu = false
                                    webViewInstance?.reload()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "รีโหลด",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    showChromeMenu = false
                                    val homeUrl = "https://plaaniyaythai-ai.ai.studio/"
                                    inputUrl = homeUrl
                                    currentUrl = homeUrl
                                    prefs.webUrl = homeUrl
                                    webViewInstance?.loadUrl(homeUrl)
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = "หน้าแรกนิยาย",
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    showChromeMenu = false
                                    showDownloadsSheet = true
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DownloadDone,
                                    contentDescription = "ดาวน์โหลด",
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    showChromeMenu = false
                                    try {
                                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl))
                                        context.startActivity(browserIntent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "ไม่สามารถเปิดเบราว์เซอร์ได้", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "เปิดในเบราว์เซอร์",
                                    tint = Color(0xFF9CA3AF),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = Color(0xFF3C4043), thickness = 1.dp)

                        // 2. แปลภาษา (Google Translate) - Chrome "Translate..."
                        val targetLabel = shortLanguageName(targetLang)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = if (isTranslating) "กำลังแปลภาษา..." else if (isTranslated) "แสดงต้นฉบับ (คืนค่า)" else "แปลภาษา (Google Translate)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isTranslated) Color(0xFF8AB4F8) else Color.White
                                    )
                                    Text(
                                        text = if (isTranslated) "หน้าเว็บแปลเป็น${targetLabel}แล้ว (แตะเพื่อดูต้นฉบับ)" else "แปลเนื้อหาหน้าเว็บเป็นภาษา${targetLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = "แปลภาษา",
                                    tint = if (isTranslated) Color(0xFF8AB4F8) else Color(0xFF9AA0A6),
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                if (isTranslating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = Color(0xFF8AB4F8),
                                        strokeWidth = 2.dp
                                    )
                                } else if (isTranslated) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF8AB4F8).copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "$targetLabel ✓",
                                            color = Color(0xFF8AB4F8),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            },
                            onClick = {
                                showChromeMenu = false
                                if (isTranslated) {
                                    isTranslated = false
                                    isTranslating = false
                                    isAutoTranslate = false
                                    prefs.isAutoTranslate = false
                                    bridge.restoreOriginal()
                                    Toast.makeText(context, "กลับสู่เนื้อหาต้นฉบับแล้ว", Toast.LENGTH_SHORT).show()
                                } else {
                                    isTranslating = true
                                    isTranslateBarVisible = true
                                    prefs.showTranslateBar = true
                                    bridge.translatePage(targetLang)
                                }
                            },
                            modifier = Modifier.testTag("chrome_menu_translate")
                        )

                        // 3. แถบเครื่องมือสลับภาษา (Chrome Translate Bar)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = if (isTranslateBarVisible) "ซ่อนแถบเลือกภาษา" else "แสดงแถบเลือกภาษา",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "เลือกภาษาอื่น (อังกฤษ จีน ญี่ปุ่น ฯลฯ)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = "แถบเลือกภาษา",
                                    tint = Color(0xFF60A5FA),
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                Switch(
                                    checked = isTranslateBarVisible,
                                    onCheckedChange = { checked ->
                                        isTranslateBarVisible = checked
                                        prefs.showTranslateBar = checked
                                        showChromeMenu = false
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF0284C7),
                                        uncheckedThumbColor = Color(0xFF9CA3AF),
                                        uncheckedTrackColor = Color(0xFF3C4043)
                                    ),
                                    modifier = Modifier.size(width = 36.dp, height = 24.dp)
                                )
                            },
                            onClick = {
                                isTranslateBarVisible = !isTranslateBarVisible
                                prefs.showTranslateBar = isTranslateBarVisible
                                showChromeMenu = false
                            }
                        )

                        // 4. การตั้งค่าการแปลภาษา (Chrome Translation Settings)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = "การตั้งค่าการแปลภาษา",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "ภาษาเป้าหมาย, แปลอัตโนมัติ และเว็บยกเว้น",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "การตั้งค่าการแปลภาษา",
                                    tint = Color(0xFF8AB4F8),
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = {
                                showChromeMenu = false
                                showTranslateSettingsDialog = true
                            },
                            modifier = Modifier.testTag("chrome_menu_translate_settings")
                        )

                        HorizontalDivider(color = Color(0xFF3C4043), thickness = 1.dp)

                        // 5. แสดง/ซ่อน แถบเมนูด้านล่าง 3 ปุ่ม
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = if (isBottomNavVisible) "ซ่อนแถบ 3 เมนูล่าง" else "แสดงแถบ 3 เมนูล่าง",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "แถบเมนูนำทางด้านล่างจอ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isBottomNavVisible) Icons.Default.MenuOpen else Icons.Default.Menu,
                                    contentDescription = "แถบ 3 เมนูล่าง",
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                Switch(
                                    checked = isBottomNavVisible,
                                    onCheckedChange = {
                                        onToggleBottomNav()
                                        showChromeMenu = false
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = AmberPrimary,
                                        uncheckedThumbColor = Color(0xFF9CA3AF),
                                        uncheckedTrackColor = Color(0xFF3C4043)
                                    ),
                                    modifier = Modifier.size(width = 36.dp, height = 24.dp)
                                )
                            },
                            onClick = {
                                onToggleBottomNav()
                                showChromeMenu = false
                            },
                            modifier = Modifier.testTag("chrome_menu_toggle_bottom_nav")
                        )

                        HorizontalDivider(color = Color(0xFF3C4043), thickness = 1.dp)

                        // 6. ดาวน์โหลด (Google Chrome Downloads)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = "ดาวน์โหลด",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "ดูและจัดการไฟล์ที่ดาวน์โหลดไว้",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.DownloadDone,
                                    contentDescription = "ดาวน์โหลด",
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = {
                                showChromeMenu = false
                                showDownloadsSheet = true
                            },
                            modifier = Modifier.testTag("chrome_menu_downloads")
                        )

                        // 7. ตั้งค่าเสียงอ่าน (TTS Voice Settings)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = "ตั้งค่าเสียงอ่าน (TTS)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "เลือกเสียง ความเร็ว และระดับเสียง",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.RecordVoiceOver,
                                    contentDescription = "ตั้งค่าเสียง",
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = {
                                showChromeMenu = false
                                onNavigateToVoiceSettings()
                            },
                            modifier = Modifier.testTag("chrome_menu_voice_settings")
                        )

                        // ปรับแต่งปุ่มแจ้งเตือน (Notification Button Layout Editor)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = "ปรับแต่งปุ่มแจ้งเตือน",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "ลากย้าย เพิ่ม หรือเอาปุ่มออกได้อิสระ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "ปรับแต่งปุ่มแจ้งเตือน",
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = {
                                showChromeMenu = false
                                showNotifLayoutEditor = true
                            },
                            modifier = Modifier.testTag("chrome_menu_notif_layout")
                        )

                        // 7. ล็อกแอพทำงานพื้นหลัง (HyperOS / Android Guide)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = "วิธีล็อกแอพไม่ให้ดับ",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "คู่มือตั้งค่า HyperOS / Xiaomi / Android",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.BatteryAlert,
                                    contentDescription = "ล็อกแอพไม่ให้ดับ",
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = {
                                showChromeMenu = false
                                onNavigateToBackgroundSettings()
                            },
                            modifier = Modifier.testTag("chrome_menu_background_guide")
                        )
                    }
                }
            }

            // Progress bar
            if (isLoading) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { pageProgress },
                    color = AmberPrimary,
                    trackColor = Color(0xFF222222),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }
        }

        // Main In-App WebView
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AndroidView(
                factory = { ctx ->
                    object : WebView(ctx) {
                        override fun onWindowVisibilityChanged(visibility: Int) {
                            // Always report VISIBLE to Chromium so online TTS audio streams,
                            // chunk downloads (fetch/XHR), and JS timers are NEVER suspended when screen is off or minimized
                            super.onWindowVisibilityChanged(android.view.View.VISIBLE)
                        }

                        override fun onVisibilityChanged(changedView: android.view.View, visibility: Int) {
                            super.onVisibilityChanged(changedView, android.view.View.VISIBLE)
                        }

                        override fun pauseTimers() {
                            // Prevent Android/system from pausing JS timers when app enters background
                            super.resumeTimers()
                        }

                        override fun onPause() {
                            // Keep HTML5 Audio and network streams active in background
                        }
                    }.apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )

                        // Direct Chromium Hardware Acceleration without double-buffering overhead
                        setLayerType(android.view.View.LAYER_TYPE_NONE, null)
                        isVerticalScrollBarEnabled = false
                        isHorizontalScrollBarEnabled = false
                        isScrollbarFadingEnabled = true
                        overScrollMode = android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS

                        // Enable cookies and 3rd party cookies for SPA/Auth sites
                        val webViewInstanceRef = this
                        android.webkit.CookieManager.getInstance().apply {
                            setAcceptCookie(true)
                            setAcceptThirdPartyCookies(webViewInstanceRef, true)
                        }

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            allowFileAccess = true
                            allowContentAccess = true
                            javaScriptCanOpenWindowsAutomatically = false
                            setSupportMultipleWindows(false)
                            cacheMode = WebSettings.LOAD_DEFAULT
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            userAgentString = "$userAgentString NovelAI-AndroidBridge/1.0"
                            // Performance & RAM optimizations for budget/midrange SoCs
                            setRenderPriority(WebSettings.RenderPriority.HIGH)
                            setEnableSmoothTransition(true)
                            offscreenPreRaster = false
                        }

                        // Prevent background throttling of timers in WebView
                        resumeTimers()

                        // Attach the Native TTS JavaScript Bridge
                        addJavascriptInterface(bridge, NovelTtsBridge.JS_INTERFACE_NAME)

                        // Track last touch point for accurate JS link-text lookup on long press
                        var lastTouchX = 0f
                        var lastTouchY = 0f
                        setOnTouchListener { _, event ->
                            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                                lastTouchX = event.x
                                lastTouchY = event.y
                            }
                            false
                        }

                        // Chrome-style long-press context menu for links, images, email, and phone numbers
                        setOnLongClickListener { view ->
                            val wv = view as? WebView ?: return@setOnLongClickListener false
                            val hit = wv.hitTestResult
                            val hitType = hit.type
                            val hitExtra = hit.extra?.trim()?.takeIf { it.isNotEmpty() }

                            when (hitType) {
                                WebView.HitTestResult.EMAIL_TYPE -> {
                                    if (hitExtra == null) return@setOnLongClickListener false
                                    wv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    contextMenuData = WebContextMenuData(
                                        linkUrl = if (hitExtra.startsWith("mailto:", ignoreCase = true)) hitExtra else "mailto:$hitExtra",
                                        hitType = hitType
                                    )
                                    true
                                }

                                WebView.HitTestResult.PHONE_TYPE -> {
                                    if (hitExtra == null) return@setOnLongClickListener false
                                    wv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    contextMenuData = WebContextMenuData(
                                        linkUrl = if (hitExtra.startsWith("tel:", ignoreCase = true)) hitExtra else "tel:$hitExtra",
                                        hitType = hitType
                                    )
                                    true
                                }

                                WebView.HitTestResult.IMAGE_TYPE -> {
                                    if (hitExtra == null) return@setOnLongClickListener false
                                    wv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    val cssX = (lastTouchX / resources.displayMetrics.density).toInt()
                                    val cssY = (lastTouchY / resources.displayMetrics.density).toInt()
                                    wv.evaluateJavascript(
                                        """
                                        (function() {
                                            try {
                                                var el = document.elementFromPoint($cssX, $cssY);
                                                var img = el ? el.closest('img') : null;
                                                var a = el ? el.closest('a[href]') : null;
                                                return JSON.stringify({
                                                    alt: (img && img.alt) ? img.alt.trim() : '',
                                                    href: (a && a.href) ? a.href : '',
                                                    text: (a && a.innerText) ? a.innerText.trim().slice(0, 120) : ''
                                                });
                                            } catch(e) { return '{}'; }
                                        })();
                                        """.trimIndent()
                                    ) { raw ->
                                        val parsed = parseLongPressJson(raw)
                                        val alt = parsed.optString("alt").takeIf { it.isNotBlank() }
                                        val anchorHref = parsed.optString("href").takeIf { it.isNotBlank() }
                                        val anchorText = parsed.optString("text").takeIf { it.isNotBlank() }
                                        contextMenuData = WebContextMenuData(
                                            linkUrl = anchorHref,
                                            imageUrl = hitExtra,
                                            linkText = anchorText ?: alt,
                                            hitType = hitType
                                        )
                                    }
                                    true
                                }

                                WebView.HitTestResult.SRC_ANCHOR_TYPE,
                                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                                    wv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    val cssX = (lastTouchX / resources.displayMetrics.density).toInt()
                                    val cssY = (lastTouchY / resources.displayMetrics.density).toInt()
                                    val msgHandler = Handler(Looper.getMainLooper()) { msg ->
                                        val bundle = msg.data
                                        val hrefUrl = bundle.getString("url")?.trim()?.takeIf { it.isNotEmpty() }
                                        val imgSrc = bundle.getString("src")?.trim()?.takeIf { it.isNotEmpty() }
                                        val hrefTitle = bundle.getString("title")?.trim()?.takeIf { it.isNotEmpty() }

                                        wv.evaluateJavascript(
                                            """
                                            (function() {
                                                try {
                                                    var el = document.elementFromPoint($cssX, $cssY);
                                                    var a = el ? el.closest('a[href]') : null;
                                                    var img = el ? el.closest('img') : null;
                                                    var txt = '';
                                                    if (a) {
                                                        txt = (a.innerText || a.textContent || '').replace(/\s+/g, ' ').trim();
                                                    }
                                                    if (!txt && img && img.alt) {
                                                        txt = img.alt.trim();
                                                    }
                                                    return JSON.stringify({
                                                        href: (a && a.href) ? a.href : '',
                                                        src: (img && (img.currentSrc || img.src)) ? (img.currentSrc || img.src) : '',
                                                        text: txt.slice(0, 120)
                                                    });
                                                } catch(e) { return '{}'; }
                                            })();
                                            """.trimIndent()
                                        ) { raw ->
                                            val parsed = parseLongPressJson(raw)
                                            val jsHref = parsed.optString("href").takeIf { it.isNotBlank() }
                                            val jsSrc = parsed.optString("src").takeIf { it.isNotBlank() }
                                            val jsText = parsed.optString("text").takeIf { it.isNotBlank() }

                                            val resolvedLink = hrefUrl
                                                ?: jsHref
                                                ?: if (hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE) hitExtra else null
                                            val resolvedImage = imgSrc
                                                ?: jsSrc
                                                ?: if (hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) hitExtra else null
                                            val resolvedText = hrefTitle ?: jsText

                                            if (resolvedLink != null || resolvedImage != null) {
                                                contextMenuData = WebContextMenuData(
                                                    linkUrl = resolvedLink,
                                                    imageUrl = resolvedImage,
                                                    linkText = resolvedText,
                                                    hitType = hitType
                                                )
                                            }
                                        }
                                        true
                                    }
                                    val msg = Message.obtain(msgHandler)
                                    wv.requestFocusNodeHref(msg)
                                    true
                                }

                                else -> false
                            }
                        }

                        // Native File Download Listener (.txt, .epub, .pdf, attachments, blob/data)
                        // Shows Google Chrome-style confirmation dialog (asking before download and handling duplicate files)
                        setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                            try {
                                if (url.startsWith("blob:") || url.startsWith("data:")) {
                                    var suggestedName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                                    try {
                                        suggestedName = java.net.URLDecoder.decode(suggestedName, "UTF-8")
                                    } catch (_: Exception) {}
                                    if (!suggestedName.contains(".") || suggestedName.endsWith(".bin", ignoreCase = true)) {
                                        val inferredExt = when {
                                            mimetype?.contains("json", ignoreCase = true) == true -> ".json"
                                            mimetype?.contains("epub", ignoreCase = true) == true -> ".epub"
                                            mimetype?.contains("pdf", ignoreCase = true) == true -> ".pdf"
                                            else -> ".txt"
                                        }
                                        suggestedName = "novel_${System.currentTimeMillis()}$inferredExt"
                                    }
                                    val isDuplicate = DownloadHelper.doesFileExist(ctx, suggestedName)
                                    pendingDownload = ChromePendingDownload(
                                        url = url,
                                        userAgent = userAgent,
                                        contentDisposition = contentDisposition,
                                        mimetype = mimetype,
                                        fileName = suggestedName,
                                        contentLength = contentLength,
                                        isDuplicate = isDuplicate,
                                        isBlob = true
                                    )
                                    return@setDownloadListener
                                }

                                var cleanFileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                                try {
                                    cleanFileName = java.net.URLDecoder.decode(cleanFileName, "UTF-8")
                                } catch (_: Exception) {}

                                val isDuplicate = DownloadHelper.doesFileExist(ctx, cleanFileName)
                                pendingDownload = ChromePendingDownload(
                                    url = url,
                                    userAgent = userAgent,
                                    contentDisposition = contentDisposition,
                                    mimetype = mimetype,
                                    fileName = cleanFileName,
                                    contentLength = contentLength,
                                    isDuplicate = isDuplicate,
                                    isBlob = false
                                )
                            } catch (e: Exception) {
                                e.printStackTrace()
                                Toast.makeText(ctx, "เกิดข้อผิดพลาดในการดาวน์โหลด: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                isLoading = true
                                isTranslated = false
                                isTranslating = false
                                detectedSourceLang = ""
                                manualSourceLang = "auto"
                                if (url != null) {
                                    inputUrl = url
                                    currentUrl = url
                                    if (url.startsWith("http://", ignoreCase = true) ||
                                        url.startsWith("https://", ignoreCase = true)
                                    ) {
                                        prefs.webUrl = url
                                    }
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true

                                // Early injection for Web Speech & Chrome Translate
                                view?.evaluateJavascript(NovelTtsBridge.INJECTION_SCRIPT, null)
                                view?.evaluateJavascript(NovelTtsBridge.TRANSLATE_INJECTION_SCRIPT, null)
                                view?.evaluateJavascript("if (window.__android_tts_sync_ready) window.__android_tts_sync_ready();", null)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                                pageTitle = view?.title ?: "เว็บแปลนิยาย"
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true

                                // Re-inject bridge and translation hooks
                                view?.evaluateJavascript(NovelTtsBridge.INJECTION_SCRIPT, null)
                                view?.evaluateJavascript(NovelTtsBridge.TRANSLATE_INJECTION_SCRIPT, null)
                                view?.evaluateJavascript("if (window.__android_tts_sync_ready) window.__android_tts_sync_ready();", null)

                                // Restore scroll position if page was reloaded as fallback
                                view?.evaluateJavascript("""
                                    (function() {
                                        try {
                                            var saved = sessionStorage.getItem('__novel_saved_scroll');
                                            if (saved) {
                                                sessionStorage.removeItem('__novel_saved_scroll');
                                                var y = parseInt(saved, 10);
                                                if (!isNaN(y) && y > 0) {
                                                    window.scrollTo(0, y);
                                                    setTimeout(function() { window.scrollTo(0, y); }, 150);
                                                }
                                            }
                                        } catch(e){}
                                    })();
                                """.trimIndent(), null)

                                // Trigger auto-translation only when enabled and site/language are not excluded
                                val finishedHost = extractCleanHost(url ?: currentUrl)
                                if (prefs.offerToTranslate && (finishedHost.isBlank() || finishedHost !in prefs.neverTranslateSites) && prefs.isAutoTranslate) {
                                    view?.postDelayed({
                                        val latestHost = extractCleanHost(currentUrl)
                                        if (prefs.offerToTranslate && prefs.isAutoTranslate && (latestHost.isBlank() || latestHost !in prefs.neverTranslateSites)) {
                                            bridge.translatePage(prefs.targetLanguage)
                                        }
                                    }, 600)
                                }

                                // Auto-continue reading next/prev chapter ONLY when triggered by explicit auto chapter hopper within last 15 seconds
                                val autoPlayScript = """
                                    (function() {
                                        try {
                                            var autoPlayVal = sessionStorage.getItem('__novel_auto_play_next');
                                            if (!autoPlayVal) return;

                                            // If timestamp is provided, ensure it was initiated within the last 15 seconds
                                            var ts = parseInt(autoPlayVal, 10);
                                            if (!isNaN(ts)) {
                                                var now = Date.now();
                                                if (now - ts > 15000 || now < ts - 1000) {
                                                    sessionStorage.removeItem('__novel_auto_play_next');
                                                    return;
                                                }
                                            }

                                            function tryClickPlay() {
                                                var currentVal = sessionStorage.getItem('__novel_auto_play_next');
                                                if (!currentVal) return true;

                                                const playSelectors = [
                                                    '.btn-read', '.btn-play', '#btn-tts', '#read-novel', '[data-action="auto-read"]',
                                                    '.tts-play', '#play-button', '.reader-play', '.audio-play', '.play-btn', '.btn-read-play',
                                                    '.tts-btn', '#tts-play', 'button[title*="อ่าน"]', 'button[title*="Play"]',
                                                    '[aria-label*="Play"]', '[aria-label*="อ่าน"]', '[title*="เล่น"]', '[title*="Play"]',
                                                    'button:has(.fa-play)', '.fa-play', '[data-action="read"]', '.btn-start-read'
                                                ];
                                                function simulateClick(el) {
                                                    if (!el) return;
                                                    try {
                                                        ['mouseover', 'mouseenter', 'mousedown', 'mouseup', 'click'].forEach(function(evtType) {
                                                            var evt = new MouseEvent(evtType, { bubbles: true, cancelable: true, view: window, buttons: 1 });
                                                            el.dispatchEvent(evt);
                                                        });
                                                        if (typeof el.click === 'function') el.click();
                                                    } catch(e) {
                                                        try { el.click(); } catch(err){}
                                                    }
                                                }

                                                for (let sel of playSelectors) {
                                                    let btn = document.querySelector(sel);
                                                    if (btn) {
                                                        sessionStorage.removeItem('__novel_auto_play_next');
                                                        simulateClick(btn);
                                                        return true;
                                                    }
                                                }
                                                // If reader has a global start function
                                                if (window.reader && typeof window.reader.play === 'function') {
                                                    sessionStorage.removeItem('__novel_auto_play_next');
                                                    window.reader.play();
                                                    return true;
                                                }
                                                if (typeof window.readNovel === 'function') {
                                                    sessionStorage.removeItem('__novel_auto_play_next');
                                                    window.readNovel();
                                                    return true;
                                                }
                                                if (typeof window.startTts === 'function') {
                                                    sessionStorage.removeItem('__novel_auto_play_next');
                                                    window.startTts();
                                                    return true;
                                                }
                                                return false;
                                            }

                                            // Attempt immediately
                                            if (tryClickPlay()) return;

                                            // If not found yet (e.g. dynamic rendering in background), poll every 500ms up to 12 times (6 seconds)
                                            if (window.__novel_auto_play_timer) clearInterval(window.__novel_auto_play_timer);
                                            var count = 0;
                                            window.__novel_auto_play_timer = setInterval(function() {
                                                count++;
                                                if (tryClickPlay() || count > 12) {
                                                    clearInterval(window.__novel_auto_play_timer);
                                                    window.__novel_auto_play_timer = null;
                                                }
                                            }, 500);
                                        } catch(e) {}
                                    })();
                                """.trimIndent()

                                view?.postDelayed({ view.evaluateJavascript(autoPlayScript, null) }, 600)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: android.webkit.WebResourceError?
                            ) {
                                super.onReceivedError(view, request, error)
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    Toast.makeText(
                                        ctx,
                                        "โหลดหน้าเว็บไม่สำเร็จ กรุณาตรวจสอบอินเทอร์เน็ต",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: android.webkit.SslErrorHandler?,
                                error: android.net.http.SslError?
                            ) {
                                handler?.cancel()
                                isLoading = false
                                Toast.makeText(
                                    ctx,
                                    "ไม่สามารถยืนยันความปลอดภัย SSL ของเว็บไซต์นี้ได้",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val reqUri = request?.url ?: return false
                                val reqUrl = reqUri.toString()
                                val scheme = reqUri.scheme?.lowercase(Locale.ROOT) ?: ""

                                // Forward non-HTTP(S) links (mailto:, tel:, intent://, line://, etc.) to external apps
                                if (scheme.isNotBlank() && scheme != "http" && scheme != "https" && scheme != "about" && scheme != "blob" && scheme != "data") {
                                    return try {
                                        val externalIntent = if (scheme == "intent") {
                                            Intent.parseUri(reqUrl, Intent.URI_INTENT_SCHEME).apply {
                                                addCategory(Intent.CATEGORY_BROWSABLE)
                                                component = null
                                                selector = null
                                            }
                                        } else {
                                            Intent(Intent.ACTION_VIEW, reqUri)
                                        }
                                        externalIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        ctx.startActivity(externalIntent)
                                        true
                                    } catch (e: Exception) {
                                        if (scheme == "intent") {
                                            try {
                                                val fallbackUrl = Intent.parseUri(reqUrl, Intent.URI_INTENT_SCHEME)
                                                    .getStringExtra("browser_fallback_url")
                                                if (!fallbackUrl.isNullOrBlank() &&
                                                    (fallbackUrl.startsWith("http://", ignoreCase = true) ||
                                                        fallbackUrl.startsWith("https://", ignoreCase = true))
                                                ) {
                                                    view?.loadUrl(fallbackUrl)
                                                    return true
                                                }
                                            } catch (_: Exception) {}
                                        }
                                        Toast.makeText(ctx, "ไม่พบแอปที่รองรับลิงก์นี้", Toast.LENGTH_SHORT).show()
                                        true
                                    }
                                }

                                val reqPath = reqUri.path?.lowercase(Locale.ROOT) ?: reqUrl.substringBefore("?").substringBefore("#").lowercase(Locale.ROOT)
                                // Intercept file download links that end with known extensions (ignoring query/fragment)
                                val downloadExtensions = listOf(".txt", ".epub", ".pdf", ".zip", ".rar", ".nvp")
                                if (downloadExtensions.any { reqPath.endsWith(it) }) {
                                    var cleanFileName = URLUtil.guessFileName(reqUrl, null, null)
                                    try {
                                        cleanFileName = java.net.URLDecoder.decode(cleanFileName, "UTF-8")
                                    } catch (_: Exception) {}
                                    cleanFileName = DownloadHelper.sanitizeFileName(cleanFileName)
                                    val isDuplicate = DownloadHelper.doesFileExist(ctx, cleanFileName)
                                    pendingDownload = ChromePendingDownload(
                                        url = reqUrl,
                                        userAgent = null,
                                        contentDisposition = null,
                                        mimetype = null,
                                        fileName = cleanFileName,
                                        contentLength = 0L,
                                        isDuplicate = isDuplicate,
                                        isBlob = false
                                    )
                                    return true
                                }
                                return false // Keep navigation inside webview
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onPermissionRequest(request: PermissionRequest?) {
                                try {
                                    val allowed = request?.resources?.filter {
                                        it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                                    }?.toTypedArray()
                                    if (!allowed.isNullOrEmpty()) {
                                        request.grant(allowed)
                                    } else {
                                        request?.deny()
                                    }
                                } catch (e: Exception) {
                                    request?.deny()
                                }
                            }

                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress / 100f
                                if (newProgress >= 100) isLoading = false
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) {
                                    pageTitle = title
                                }
                            }

                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                return true
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallbackParam: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                // Cancel any pending previous callback to avoid hanging webview state
                                filePathCallback?.onReceiveValue(null)
                                filePathCallback = filePathCallbackParam

                                try {
                                    val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type = "*/*"
                                    }

                                    // If accept types include json, text, or multiple types, ensure intent handles them properly
                                    val acceptTypes = fileChooserParams?.acceptTypes?.filter { it.isNotBlank() }
                                    if (!acceptTypes.isNullOrEmpty()) {
                                        if (acceptTypes.size == 1) {
                                            val type = acceptTypes[0]
                                            intent.type = when {
                                                type.equals(".json", ignoreCase = true) -> "application/json"
                                                type.equals(".txt", ignoreCase = true) -> "text/plain"
                                                type.startsWith(".") -> "*/*"
                                                else -> type
                                            }
                                        } else {
                                            intent.type = "*/*"
                                            val mimeArray = acceptTypes.map { type ->
                                                when {
                                                    type.equals(".json", ignoreCase = true) -> "application/json"
                                                    type.equals(".txt", ignoreCase = true) -> "text/plain"
                                                    else -> type
                                                }
                                            }.toTypedArray()
                                            intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeArray)
                                        }
                                    } else if (intent.type.isNullOrBlank()) {
                                        intent.type = "*/*"
                                    }

                                    if (fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                                        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                                    }

                                    val chooserTitle = fileChooserParams?.title ?: "เลือกไฟล์นำเข้า (.json, .txt, ไฟล์นิยาย)..."
                                    val chooserIntent = Intent.createChooser(intent, chooserTitle)
                                    fileChooserLauncher.launch(chooserIntent)
                                    return true
                                } catch (e: Exception) {
                                    filePathCallback?.onReceiveValue(null)
                                    filePathCallback = null
                                    Toast.makeText(ctx, "ไม่สามารถเปิดตัวเลือกไฟล์ได้: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                    return false
                                }
                            }
                        }

                        loadUrl(currentUrl)
                        webViewInstance = this
                    }
                },
                update = { view ->
                    webViewInstance = view
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("novel_webview")
            )

            // Floating Chrome-style "กำลังดาวน์โหลด..." banner so users always know a download is running
            androidx.compose.animation.AnimatedVisibility(
                visible = activeDownloadFileName != null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF28282D),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF8AB4F8).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .testTag("active_download_banner")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = Color(0xFF8AB4F8),
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            val hasTotal = activeDownloadTotalBytes > 0L
                            val progressFraction = if (hasTotal) {
                                (activeDownloadBytesDone.toFloat() / activeDownloadTotalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                -1f
                            }
                            val sizeProgressLabel = when {
                                hasTotal && activeDownloadBytesDone >= 0L -> {
                                    val pct = (progressFraction * 100f).toInt().coerceIn(0, 100)
                                    val doneText = formatChromeDownloadSize(activeDownloadBytesDone).ifBlank { "0 B" }
                                    val totalText = formatChromeDownloadSize(activeDownloadTotalBytes)
                                    "$doneText / $totalText ($pct%)"
                                }
                                activeDownloadBytesDone > 0L -> formatChromeDownloadSize(activeDownloadBytesDone)
                                else -> ""
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = activeDownloadMessage,
                                        color = Color(0xFF8AB4F8),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    if (sizeProgressLabel.isNotBlank()) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = sizeProgressLabel,
                                            color = Color(0xFFE8EAED),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                                activeDownloadFileName?.let { name ->
                                    Text(
                                        text = name,
                                        color = Color(0xFF9AA0A6),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    activeDownloadFileName = null
                                    activeDownloadBytesDone = 0L
                                    activeDownloadTotalBytes = -1L
                                    activeDownloadId = null
                                },
                                modifier = Modifier.testTag("dismiss_download_banner")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "ปิดแถบสถานะดาวน์โหลด",
                                    tint = Color(0xFF9AA0A6),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (activeDownloadTotalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = {
                                    (activeDownloadBytesDone.toFloat() / activeDownloadTotalBytes.toFloat()).coerceIn(0f, 1f)
                                },
                                color = Color(0xFF8AB4F8),
                                trackColor = Color(0xFF3C4043),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                            )
                        } else {
                            LinearProgressIndicator(
                                color = Color(0xFF8AB4F8),
                                trackColor = Color(0xFF3C4043),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom-anchored Google Chrome-style Translation Strip
        val activeSourceLang = if (manualSourceLang != "auto") manualSourceLang else detectedSourceLang
        val isSiteExcluded = currentHost.isNotBlank() && currentHost in neverTranslateSites
        val isAlwaysTranslateSource = if (activeSourceLang.isNotBlank() && activeSourceLang != "auto") {
            activeSourceLang in alwaysTranslateLangs
        } else {
            isAutoTranslate
        }
        val isNeverTranslateSource = activeSourceLang.isNotBlank() && activeSourceLang in neverTranslateLangs

        ChromeTranslateBar(
            isVisible = isTranslateBarVisible,
            isTranslated = isTranslated,
            isTranslating = isTranslating,
            targetLang = targetLang,
            sourceLang = detectedSourceLang,
            manualSourceLang = manualSourceLang,
            isAlwaysTranslateSource = isAlwaysTranslateSource,
            isNeverTranslateSource = isNeverTranslateSource,
            currentHost = currentHost,
            isSiteExcluded = isSiteExcluded,
            onTranslateTo = { lang ->
                targetLang = lang
                prefs.targetLanguage = lang
                isTranslating = true
                bridge.translatePage(lang, sourceLang = manualSourceLang)
            },
            onSelectSourceLang = { src ->
                manualSourceLang = src
                isTranslating = true
                bridge.translatePage(targetLang, force = true, sourceLang = src)
                val label = if (src == "auto") "ตรวจจับอัตโนมัติ" else shortLanguageName(src)
                Toast.makeText(context, "กำลังแปลจากภาษา$label", Toast.LENGTH_SHORT).show()
            },
            onReTranslate = {
                isTranslating = true
                bridge.translatePage(targetLang, force = true, sourceLang = manualSourceLang)
            },
            onRestoreOriginal = {
                isTranslated = false
                isTranslating = false
                isAutoTranslate = false
                prefs.isAutoTranslate = false
                bridge.restoreOriginal()
                Toast.makeText(context, "กลับสู่เนื้อหาต้นฉบับแล้ว", Toast.LENGTH_SHORT).show()
            },
            onToggleAlwaysTranslateSource = {
                if (activeSourceLang.isNotBlank() && activeSourceLang != "auto") {
                    val label = shortLanguageName(activeSourceLang)
                    if (activeSourceLang in alwaysTranslateLangs) {
                        val updated = alwaysTranslateLangs - activeSourceLang
                        alwaysTranslateLangs = updated
                        prefs.alwaysTranslateLangs = updated
                        Toast.makeText(context, "ยกเลิกการแปลภาษา${label}อัตโนมัติแล้ว", Toast.LENGTH_SHORT).show()
                    } else {
                        val updatedAlways = alwaysTranslateLangs + activeSourceLang
                        alwaysTranslateLangs = updatedAlways
                        prefs.alwaysTranslateLangs = updatedAlways
                        val updatedNever = neverTranslateLangs - activeSourceLang
                        neverTranslateLangs = updatedNever
                        prefs.neverTranslateLangs = updatedNever
                        isTranslating = true
                        bridge.translatePage(targetLang, sourceLang = manualSourceLang)
                        Toast.makeText(context, "จะแปลหน้าเว็บภาษา${label}อัตโนมัติเสมอ", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val nextAuto = !isAutoTranslate
                    isAutoTranslate = nextAuto
                    prefs.isAutoTranslate = nextAuto
                    if (nextAuto) {
                        isTranslating = true
                        bridge.translatePage(targetLang, sourceLang = manualSourceLang)
                    } else {
                        isTranslated = false
                        isTranslating = false
                        bridge.restoreOriginal()
                        Toast.makeText(context, "ปิดการแปลอัตโนมัติแล้ว", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onNeverTranslateSource = {
                if (activeSourceLang.isNotBlank() && activeSourceLang != "auto") {
                    val label = shortLanguageName(activeSourceLang)
                    if (activeSourceLang in neverTranslateLangs) {
                        val updated = neverTranslateLangs - activeSourceLang
                        neverTranslateLangs = updated
                        prefs.neverTranslateLangs = updated
                        Toast.makeText(context, "กลับมาเสนอแปลภาษา${label}แล้ว", Toast.LENGTH_SHORT).show()
                    } else {
                        val updatedNever = neverTranslateLangs + activeSourceLang
                        neverTranslateLangs = updatedNever
                        prefs.neverTranslateLangs = updatedNever
                        val updatedAlways = alwaysTranslateLangs - activeSourceLang
                        alwaysTranslateLangs = updatedAlways
                        prefs.alwaysTranslateLangs = updatedAlways
                        isTranslated = false
                        isTranslating = false
                        bridge.restoreOriginal()
                        isTranslateBarVisible = false
                        prefs.showTranslateBar = false
                        Toast.makeText(context, "จะไม่เสนอแปลหน้าเว็บภาษา${label}อีก", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onToggleNeverTranslateSite = {
                if (currentHost.isNotBlank()) {
                    if (currentHost in neverTranslateSites) {
                        val updated = neverTranslateSites - currentHost
                        neverTranslateSites = updated
                        prefs.neverTranslateSites = updated
                        Toast.makeText(context, "กลับมาแปล $currentHost ได้แล้ว", Toast.LENGTH_SHORT).show()
                    } else {
                        val updated = neverTranslateSites + currentHost
                        neverTranslateSites = updated
                        prefs.neverTranslateSites = updated
                        isTranslated = false
                        isTranslating = false
                        bridge.restoreOriginal()
                        isTranslateBarVisible = false
                        prefs.showTranslateBar = false
                        Toast.makeText(context, "จะไม่แปลเว็บไซต์ $currentHost อัตโนมัติ", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onOpenSettings = {
                showTranslateSettingsDialog = true
            },
            onCloseBar = {
                isTranslateBarVisible = false
                prefs.showTranslateBar = false
            }
        )
    }

    if (showTranslateSettingsDialog) {
        ChromeTranslateSettingsDialog(
            offerToTranslate = offerToTranslate,
            targetLang = targetLang,
            alwaysTranslateLangs = alwaysTranslateLangs,
            neverTranslateLangs = neverTranslateLangs,
            neverTranslateSites = neverTranslateSites,
            onOfferToTranslateChange = { enabled ->
                offerToTranslate = enabled
                prefs.offerToTranslate = enabled
                if (!enabled) {
                    isTranslateBarVisible = false
                    prefs.showTranslateBar = false
                }
            },
            onTargetLangChange = { code ->
                targetLang = code
                prefs.targetLanguage = code
                if (isTranslated) {
                    isTranslating = true
                    bridge.translatePage(code, force = true, sourceLang = manualSourceLang)
                }
            },
            onAddAlwaysTranslateLang = { code ->
                val updatedAlways = alwaysTranslateLangs + code
                alwaysTranslateLangs = updatedAlways
                prefs.alwaysTranslateLangs = updatedAlways
                val updatedNever = neverTranslateLangs - code
                neverTranslateLangs = updatedNever
                prefs.neverTranslateLangs = updatedNever
            },
            onRemoveAlwaysTranslateLang = { code ->
                val updated = alwaysTranslateLangs - code
                alwaysTranslateLangs = updated
                prefs.alwaysTranslateLangs = updated
            },
            onAddNeverTranslateLang = { code ->
                val updatedNever = neverTranslateLangs + code
                neverTranslateLangs = updatedNever
                prefs.neverTranslateLangs = updatedNever
                val updatedAlways = alwaysTranslateLangs - code
                alwaysTranslateLangs = updatedAlways
                prefs.alwaysTranslateLangs = updatedAlways
            },
            onRemoveNeverTranslateLang = { code ->
                val updated = neverTranslateLangs - code
                neverTranslateLangs = updated
                prefs.neverTranslateLangs = updated
            },
            onRemoveNeverTranslateSite = { host ->
                val updated = neverTranslateSites - host
                neverTranslateSites = updated
                prefs.neverTranslateSites = updated
            },
            onDismiss = { showTranslateSettingsDialog = false }
        )
    }

    if (showNotifLayoutEditor) {
        com.example.ui.components.NotificationLayoutEditorDialog(
            initialConfig = prefs.getNotificationLayoutConfig(),
            onSave = { updated ->
                prefs.saveNotificationLayoutConfig(updated)
                service?.refreshNotification()
                showNotifLayoutEditor = false
                Toast.makeText(context, "บันทึกและอัปเดตแถบแจ้งเตือนแล้ว", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showNotifLayoutEditor = false }
        )
    }

    if (showDownloadsSheet) {
        DownloadsSheet(
            onDismiss = { showDownloadsSheet = false },
            onOpenInNovelReader = { text, title ->
                service?.playSingleText(text, title)
            }
        )
    }

    // Google Chrome Style Download Confirmation Dialog
    if (pendingDownload != null) {
        val pending = pendingDownload!!
        val sizeFormatted = formatChromeDownloadSize(pending.contentLength)
        val sizeSuffix = if (sizeFormatted.isNotBlank()) " ($sizeFormatted)" else ""

        AlertDialog(
            onDismissRequest = {
                bridge.discardPendingFile(pending.tempFilePath)
                pendingDownload = null
            },
            containerColor = Color(0xFF28282D),
            shape = RoundedCornerShape(26.dp),
            title = {
                Text(
                    text = if (pending.isDuplicate) "ดาวน์โหลดไฟล์อีกครั้งไหม" else "ต้องการดาวน์โหลดไฟล์ไหม",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color.White
                    )
                )
            },
            text = {
                Text(
                    text = buildAnnotatedString {
                        append("คุณต้องการดาวน์โหลด ")
                        withStyle(
                            style = SpanStyle(
                                color = Color(0xFFD0BCFF),
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(pending.fileName)
                        }
                        if (sizeSuffix.isNotBlank()) {
                            append(sizeSuffix)
                        }
                        if (pending.isDuplicate) {
                            append(" อีกครั้งใช่ไหม")
                        } else {
                            append(" ใช่ไหม")
                        }
                    },
                    fontSize = 14.sp,
                    color = Color(0xFFE6E1E5),
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val p = pending
                        pendingDownload = null
                        if (!p.tempFilePath.isNullOrBlank()) {
                            activeDownloadFileName = p.fileName
                            activeDownloadMessage = "กำลังบันทึกไฟล์..."
                            activeDownloadBytesDone = 0L
                            activeDownloadTotalBytes = p.contentLength.takeIf { it > 0L } ?: -1L
                            bridge.commitPendingFile(
                                p.tempFilePath,
                                p.mimetype ?: "application/octet-stream",
                                p.fileName
                            )
                        } else if (p.isBlob) {
                            activeDownloadFileName = p.fileName
                            activeDownloadMessage = "กำลังดาวน์โหลด..."
                            activeDownloadBytesDone = 0L
                            activeDownloadTotalBytes = p.contentLength.takeIf { it > 0L } ?: -1L
                            Toast.makeText(context, "กำลังดาวน์โหลด: ${p.fileName}", Toast.LENGTH_SHORT).show()
                            val quotedUrl = JSONObject.quote(p.url)
                            val quotedMime = JSONObject.quote(p.mimetype ?: "text/plain")
                            val quotedName = JSONObject.quote(p.fileName)
                            val hintTotal = if (p.contentLength > 0L) p.contentLength else -1L
                            webViewInstance?.evaluateJavascript("""
                                (function() {
                                    var fallbackTotal = $hintTotal;
                                    fetch($quotedUrl)
                                        .then(function(r) {
                                            if (!r.ok) throw new Error('HTTP ' + r.status);
                                            var headerLen = parseInt(r.headers.get('content-length') || '0', 10);
                                            var total = (headerLen > 0) ? headerLen : fallbackTotal;
                                            if (r.body && typeof r.body.getReader === 'function') {
                                                var readerStream = r.body.getReader();
                                                var chunks = [];
                                                var received = 0;
                                                var lastReport = 0;
                                                function pump() {
                                                    return readerStream.read().then(function(res) {
                                                        if (res.done) {
                                                            return new Blob(chunks, { type: r.headers.get('content-type') || $quotedMime });
                                                        }
                                                        if (res.value) {
                                                            chunks.push(res.value);
                                                            received += res.value.byteLength;
                                                            var now = Date.now();
                                                            if (now - lastReport >= 140) {
                                                                lastReport = now;
                                                                if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.notifyDownloadProgress === 'function') {
                                                                    window.AndroidTtsBridge.notifyDownloadProgress($quotedName, received, total);
                                                                }
                                                            }
                                                        }
                                                        return pump();
                                                    });
                                                }
                                                return pump();
                                            }
                                            return r.blob();
                                        })
                                        .then(function(blob) {
                                            if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.notifyDownloadProgress === 'function') {
                                                window.AndroidTtsBridge.notifyDownloadProgress($quotedName, blob.size, blob.size);
                                            }
                                            var reader = new FileReader();
                                            reader.onerror = function() {
                                                if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.notifyDownloadError === 'function') {
                                                    window.AndroidTtsBridge.notifyDownloadError($quotedName, 'อ่านข้อมูลไฟล์ไม่สำเร็จ');
                                                }
                                            };
                                            reader.onloadend = function() {
                                                if (reader.result && window.AndroidTtsBridge && typeof window.AndroidTtsBridge.saveConfirmedBase64File === 'function') {
                                                    window.AndroidTtsBridge.saveConfirmedBase64File(
                                                        reader.result,
                                                        blob.type || $quotedMime,
                                                        $quotedName
                                                    );
                                                } else if (!reader.result && window.AndroidTtsBridge && typeof window.AndroidTtsBridge.notifyDownloadError === 'function') {
                                                    window.AndroidTtsBridge.notifyDownloadError($quotedName, 'ไม่พบข้อมูลไฟล์');
                                                }
                                            };
                                            reader.readAsDataURL(blob);
                                        })
                                        .catch(function(err) {
                                            console.error(err);
                                            if (window.AndroidTtsBridge && typeof window.AndroidTtsBridge.notifyDownloadError === 'function') {
                                                window.AndroidTtsBridge.notifyDownloadError($quotedName, err && err.message ? err.message : '');
                                            }
                                        });
                                })();
                            """.trimIndent(), null)
                        } else {
                            activeDownloadFileName = p.fileName
                            activeDownloadMessage = "กำลังดาวน์โหลด..."
                            activeDownloadBytesDone = 0L
                            activeDownloadTotalBytes = p.contentLength.takeIf { it > 0L } ?: -1L
                            val started = DownloadHelper.downloadFromWeb(
                                context = context,
                                url = p.url,
                                userAgent = p.userAgent,
                                contentDisposition = p.contentDisposition,
                                mimetype = p.mimetype,
                                preferredFileName = p.fileName,
                                onDownloadEnqueued = { downloadId, fileName ->
                                    activeDownloadId = downloadId
                                    activeDownloadFileName = fileName
                                    activeDownloadMessage = "กำลังดาวน์โหลด..."
                                }
                            )
                            if (!started) {
                                activeDownloadFileName = null
                                activeDownloadBytesDone = 0L
                                activeDownloadTotalBytes = -1L
                                activeDownloadId = null
                            }
                        }
                    }
                ) {
                    Text(
                        text = if (pending.isDuplicate) "ดาวน์โหลดอีกครั้ง" else "ดาวน์โหลด",
                        color = Color(0xFFD0BCFF),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        bridge.discardPendingFile(pending.tempFilePath)
                        pendingDownload = null
                    }
                ) {
                    Text(
                        text = "ยกเลิก",
                        color = Color(0xFFD0BCFF),
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.sp
                    )
                }
            }
        )
    }

    // Google Chrome Style Long-Press Context Menu
    contextMenuData?.let { menuData ->
        ChromeContextMenuDialog(
            data = menuData,
            onDismiss = { contextMenuData = null },
            onOpenLinkHere = { url ->
                if (url.startsWith("http://", ignoreCase = true) ||
                    url.startsWith("https://", ignoreCase = true)
                ) {
                    webViewInstance?.loadUrl(url)
                } else {
                    openExternalUrl(context, url)
                }
            },
            onOpenExternal = { url ->
                openExternalUrl(context, url)
            },
            onCopyText = { text, toastMessage ->
                try {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Copied from web", text))
                    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "ไม่สามารถคัดลอกได้", Toast.LENGTH_SHORT).show()
                }
            },
            onDownloadUrl = { url, isImage ->
                var guessedName = URLUtil.guessFileName(url, null, if (isImage) "image/*" else null)
                try {
                    guessedName = java.net.URLDecoder.decode(guessedName, "UTF-8")
                } catch (_: Exception) {}
                if (isImage && (!guessedName.contains(".") || guessedName.endsWith(".bin", ignoreCase = true))) {
                    guessedName = "image_${System.currentTimeMillis()}.jpg"
                }
                val cleanName = DownloadHelper.sanitizeFileName(guessedName)
                val isDuplicate = DownloadHelper.doesFileExist(context, cleanName)
                pendingDownload = ChromePendingDownload(
                    url = url,
                    userAgent = webViewInstance?.settings?.userAgentString,
                    contentDisposition = null,
                    mimetype = if (isImage) "image/*" else null,
                    fileName = cleanName,
                    contentLength = 0L,
                    isDuplicate = isDuplicate,
                    isBlob = false
                )
            },
            onSaveDataImage = { dataUrl ->
                val header = dataUrl.substringBefore(",")
                val mime = header.substringAfter("data:").substringBefore(";").ifBlank { "image/png" }
                val ext = when {
                    mime.contains("jpeg", ignoreCase = true) || mime.contains("jpg", ignoreCase = true) -> "jpg"
                    mime.contains("webp", ignoreCase = true) -> "webp"
                    mime.contains("gif", ignoreCase = true) -> "gif"
                    else -> "png"
                }
                bridge.saveBase64File(dataUrl, mime, "image_${System.currentTimeMillis()}.$ext")
            },
            onShareUrl = { shareValue ->
                try {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareValue)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "แชร์"))
                } catch (e: Exception) {
                    Toast.makeText(context, "ไม่สามารถเปิดเมนูแชร์ได้", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

private fun parseLongPressJson(raw: String?): JSONObject {
    if (raw.isNullOrBlank() || raw == "null") return JSONObject()
    return try {
        val unquoted = org.json.JSONTokener(raw).nextValue()
        when (unquoted) {
            is String -> JSONObject(unquoted)
            is JSONObject -> unquoted
            else -> JSONObject()
        }
    } catch (_: Exception) {
        JSONObject()
    }
}

private fun openExternalUrl(context: Context, url: String) {
    try {
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: ""
        val intent = if (scheme == "intent") {
            Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                component = null
                selector = null
            }
        } else {
            Intent(Intent.ACTION_VIEW, uri)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "ไม่พบแอปที่รองรับลิงก์นี้", Toast.LENGTH_SHORT).show()
    }
}

data class ChromePendingDownload(
    val url: String = "",
    val userAgent: String? = null,
    val contentDisposition: String? = null,
    val mimetype: String? = null,
    val fileName: String,
    val contentLength: Long = 0L,
    val isDuplicate: Boolean,
    val isBlob: Boolean = false,
    val tempFilePath: String? = null
)

private fun extractCleanHost(url: String): String {
    return try {
        Uri.parse(url).host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: ""
    } catch (_: Exception) {
        ""
    }
}

private fun formatChromeDownloadSize(bytes: Long): String {
    if (bytes <= 0) return ""
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024 * 1024 * 1024 -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}

