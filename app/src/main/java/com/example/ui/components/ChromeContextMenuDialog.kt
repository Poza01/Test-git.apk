package com.example.ui.components

import android.net.Uri
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val ChromeMenuSurface = Color(0xFF28282D)
private val ChromeMenuHeaderBg = Color(0xFF323238)
private val ChromeMenuAccent = Color(0xFFD0BCFF)
private val ChromeMenuText = Color(0xFFE6E1E5)
private val ChromeMenuMuted = Color(0xFF9CA3AF)
private val ChromeMenuDivider = Color(0x1AFFFFFF)

data class WebContextMenuData(
    val linkUrl: String? = null,
    val imageUrl: String? = null,
    val linkText: String? = null,
    val hitType: Int = WebView.HitTestResult.UNKNOWN_TYPE
) {
    val cleanLinkUrl: String?
        get() = linkUrl?.trim()?.takeIf { it.isNotEmpty() }

    val cleanImageUrl: String?
        get() = imageUrl?.trim()?.takeIf { it.isNotEmpty() }

    val cleanLinkText: String?
        get() = linkText?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }

    val hasLink: Boolean
        get() = cleanLinkUrl != null

    val hasImage: Boolean
        get() = cleanImageUrl != null

    val isLinkHttp: Boolean
        get() = isHttpUrl(cleanLinkUrl)

    val isImageHttp: Boolean
        get() = isHttpUrl(cleanImageUrl)

    val isImageData: Boolean
        get() = cleanImageUrl?.startsWith("data:image/", ignoreCase = true) == true

    private fun isHttpUrl(url: String?): Boolean {
        if (url == null) return false
        return url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
    }
}

@Composable
fun ChromeContextMenuDialog(
    data: WebContextMenuData,
    onDismiss: () -> Unit,
    onOpenLinkHere: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
    onCopyText: (text: String, toastMessage: String) -> Unit,
    onDownloadUrl: (url: String, isImage: Boolean) -> Unit,
    onSaveDataImage: (dataUrl: String) -> Unit,
    onShareUrl: (String) -> Unit
) {
    val linkUrl = data.cleanLinkUrl
    val imageUrl = data.cleanImageUrl
    val linkText = data.cleanLinkText

    val isEmail = data.hitType == WebView.HitTestResult.EMAIL_TYPE ||
        linkUrl?.startsWith("mailto:", ignoreCase = true) == true
    val isPhone = data.hitType == WebView.HitTestResult.PHONE_TYPE ||
        linkUrl?.startsWith("tel:", ignoreCase = true) == true

    val headerIcon: ImageVector = when {
        isEmail -> Icons.Default.Email
        isPhone -> Icons.Default.Phone
        data.hasImage && !data.hasLink -> Icons.Default.Image
        else -> Icons.Default.Link
    }

    val headerTitle = remember(linkUrl, imageUrl, linkText, isEmail, isPhone) {
        when {
            linkText != null -> linkText
            isEmail -> linkUrl?.removePrefix("mailto:")?.substringBefore("?") ?: "อีเมล"
            isPhone -> linkUrl?.removePrefix("tel:") ?: "เบอร์โทรศัพท์"
            imageUrl != null && linkUrl == null -> {
                val segment = try {
                    Uri.parse(imageUrl).lastPathSegment
                } catch (_: Exception) {
                    null
                }
                segment?.takeIf { it.isNotBlank() && it.length <= 60 } ?: "รูปภาพ"
            }
            linkUrl != null -> {
                try {
                    val host = Uri.parse(linkUrl).host
                    if (!host.isNullOrBlank()) host else linkUrl
                } catch (_: Exception) {
                    linkUrl
                }
            }
            else -> "ตัวเลือก"
        }
    }

    val headerSubtitle = remember(linkUrl, imageUrl, isEmail, isPhone) {
        when {
            isEmail -> linkUrl ?: ""
            isPhone -> linkUrl ?: ""
            linkUrl != null -> linkUrl
            imageUrl != null && !data.isImageData -> imageUrl
            data.isImageData -> "รูปภาพแบบฝัง (Data Image)"
            else -> ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ChromeMenuSurface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .padding(vertical = 24.dp)
                .testTag("chrome_context_menu_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Header card (Chrome-style target preview)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChromeMenuHeaderBg)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChromeMenuAccent.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = headerIcon,
                            contentDescription = "ประเภทลิงก์",
                            tint = ChromeMenuAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerTitle,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 19.sp
                        )
                        if (headerSubtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = headerSubtitle,
                                color = ChromeMenuMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // --- Link Actions ---
                if (linkUrl != null) {
                    val actionLinkUrl = when {
                        isEmail && !linkUrl.startsWith("mailto:", ignoreCase = true) -> "mailto:$linkUrl"
                        isPhone && !linkUrl.startsWith("tel:", ignoreCase = true) -> "tel:$linkUrl"
                        else -> linkUrl
                    }
                    val copyValue = when {
                        isEmail -> linkUrl.removePrefix("mailto:").substringBefore("?")
                        isPhone -> linkUrl.removePrefix("tel:")
                        else -> linkUrl
                    }

                    if (!isEmail && !isPhone) {
                        ChromeContextMenuItem(
                            icon = Icons.Default.OpenInBrowser,
                            label = "เปิดลิงก์ในหน้านี้",
                            testTag = "ctx_open_link_here",
                            onClick = {
                                onDismiss()
                                onOpenLinkHere(actionLinkUrl)
                            }
                        )
                    }

                    ChromeContextMenuItem(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        label = when {
                            isEmail -> "ส่งอีเมล"
                            isPhone -> "โทรออก"
                            else -> "เปิดในเบราว์เซอร์ภายนอก"
                        },
                        testTag = "ctx_open_external",
                        onClick = {
                            onDismiss()
                            onOpenExternal(actionLinkUrl)
                        }
                    )

                    ChromeContextMenuItem(
                        icon = Icons.Default.ContentCopy,
                        label = when {
                            isEmail -> "คัดลอกที่อยู่อีเมล"
                            isPhone -> "คัดลอกเบอร์โทร"
                            else -> "คัดลอกที่อยู่ลิงก์"
                        },
                        testTag = "ctx_copy_link_url",
                        onClick = {
                            onDismiss()
                            val msg = when {
                                isEmail -> "คัดลอกอีเมลแล้ว"
                                isPhone -> "คัดลอกเบอร์โทรแล้ว"
                                else -> "คัดลอกที่อยู่ลิงก์แล้ว"
                            }
                            onCopyText(copyValue, msg)
                        }
                    )

                    if (linkText != null) {
                        ChromeContextMenuItem(
                            icon = Icons.Default.TextFields,
                            label = "คัดลอกข้อความลิงก์",
                            testTag = "ctx_copy_link_text",
                            onClick = {
                                onDismiss()
                                onCopyText(linkText, "คัดลอกข้อความลิงก์แล้ว")
                            }
                        )
                    }

                    if (data.isLinkHttp) {
                        ChromeContextMenuItem(
                            icon = Icons.Default.Download,
                            label = "ดาวน์โหลดลิงก์",
                            testTag = "ctx_download_link",
                            onClick = {
                                onDismiss()
                                onDownloadUrl(linkUrl, false)
                            }
                        )
                    }

                    ChromeContextMenuItem(
                        icon = Icons.Default.Share,
                        label = "แชร์ลิงก์",
                        testTag = "ctx_share_link",
                        onClick = {
                            onDismiss()
                            onShareUrl(copyValue)
                        }
                    )
                }

                // --- Divider when both link and image are present ---
                if (linkUrl != null && imageUrl != null) {
                    HorizontalDivider(
                        color = ChromeMenuDivider,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                // --- Image Actions ---
                if (imageUrl != null) {
                    if (data.isImageHttp) {
                        ChromeContextMenuItem(
                            icon = Icons.Default.Download,
                            label = "บันทึกรูปภาพ",
                            testTag = "ctx_download_image",
                            onClick = {
                                onDismiss()
                                onDownloadUrl(imageUrl, true)
                            }
                        )
                        ChromeContextMenuItem(
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            label = "เปิดรูปภาพในเบราว์เซอร์",
                            testTag = "ctx_open_image_external",
                            onClick = {
                                onDismiss()
                                onOpenExternal(imageUrl)
                            }
                        )
                        ChromeContextMenuItem(
                            icon = Icons.Default.ContentCopy,
                            label = "คัดลอกลิงก์รูปภาพ",
                            testTag = "ctx_copy_image_url",
                            onClick = {
                                onDismiss()
                                onCopyText(imageUrl, "คัดลอกลิงก์รูปภาพแล้ว")
                            }
                        )
                        ChromeContextMenuItem(
                            icon = Icons.Default.Share,
                            label = "แชร์ลิงก์รูปภาพ",
                            testTag = "ctx_share_image_url",
                            onClick = {
                                onDismiss()
                                onShareUrl(imageUrl)
                            }
                        )
                    } else if (data.isImageData) {
                        ChromeContextMenuItem(
                            icon = Icons.Default.Download,
                            label = "บันทึกรูปภาพ",
                            testTag = "ctx_save_data_image",
                            onClick = {
                                onDismiss()
                                onSaveDataImage(imageUrl)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ChromeContextMenuItem(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = ChromeMenuAccent,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = ChromeMenuText,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
