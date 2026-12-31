package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PublicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val ChromeBarSurface = Color(0xFF202124)
private val ChromeMenuSurface = Color(0xFF28282D)
private val ChromeBlue = Color(0xFF8AB4F8)
private val ChromeTextPrimary = Color(0xFFE8EAED)
private val ChromeTextMuted = Color(0xFF9AA0A6)
private val ChromeDivider = Color(0xFF3C4043)

data class TranslateLanguage(val code: String, val name: String, val flag: String) {
    val shortName: String
        get() = when (code) {
            "zh-CN" -> "จีน (ย่อ)"
            "zh-TW" -> "จีน (เต็ม)"
            else -> name.substringBefore(" ")
        }
}

val SupportedLanguages = listOf(
    TranslateLanguage("th", "ไทย (Thai)", "🇹🇭"),
    TranslateLanguage("en", "อังกฤษ (English)", "🇺🇸"),
    TranslateLanguage("zh-CN", "จีนตัวย่อ (Simplified Chinese)", "🇨🇳"),
    TranslateLanguage("zh-TW", "จีนตัวเต็ม (Traditional Chinese)", "🇹🇼"),
    TranslateLanguage("ja", "ญี่ปุ่น (Japanese)", "🇯🇵"),
    TranslateLanguage("ko", "เกาหลี (Korean)", "🇰🇷"),
    TranslateLanguage("vi", "เวียดนาม (Vietnamese)", "🇻🇳"),
    TranslateLanguage("fr", "ฝรั่งเศส (French)", "🇫🇷"),
    TranslateLanguage("de", "เยอรมัน (German)", "🇩🇪"),
    TranslateLanguage("es", "สเปน (Spanish)", "🇪🇸"),
    TranslateLanguage("ru", "รัสเซีย (Russian)", "🇷🇺")
)

fun shortLanguageName(code: String): String {
    if (code.isBlank() || code.equals("auto", ignoreCase = true)) return "ต้นฉบับ"
    val normalized = code.lowercase()
    return SupportedLanguages.firstOrNull {
        val lc = it.code.lowercase()
        lc == normalized || (normalized.startsWith(lc.substringBefore("-")) && lc != "zh-tw")
    }?.shortName ?: "ต้นฉบับ"
}

@Composable
fun ChromeTranslateBar(
    isVisible: Boolean,
    isTranslated: Boolean,
    isTranslating: Boolean,
    targetLang: String,
    sourceLang: String = "",
    manualSourceLang: String = "auto",
    isAlwaysTranslateSource: Boolean = false,
    isNeverTranslateSource: Boolean = false,
    currentHost: String = "",
    isSiteExcluded: Boolean = false,
    onTranslateTo: (String) -> Unit,
    onSelectSourceLang: (String) -> Unit = {},
    onReTranslate: () -> Unit = { onTranslateTo(targetLang) },
    onRestoreOriginal: () -> Unit,
    onToggleAlwaysTranslateSource: () -> Unit = {},
    onNeverTranslateSource: () -> Unit = {},
    onToggleNeverTranslateSite: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onCloseBar: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    var showTargetLangPicker by remember { mutableStateOf(false) }
    var showSourceLangPicker by remember { mutableStateOf(false) }

    val activeSourceCode = if (manualSourceLang.isNotBlank() && manualSourceLang != "auto") {
        manualSourceLang
    } else {
        sourceLang
    }

    val currentTarget = SupportedLanguages.find { it.code == targetLang } ?: SupportedLanguages.first()
    val sourceLabel = remember(activeSourceCode, targetLang) {
        val detected = shortLanguageName(activeSourceCode)
        if (detected != "ต้นฉบับ" && !activeSourceCode.equals(targetLang, ignoreCase = true)) {
            detected
        } else {
            "ต้นฉบับ"
        }
    }

    val isTargetActive = isTranslated || isTranslating
    val isOriginalActive = !isTargetActive

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically(animationSpec = tween(220)) { it } + fadeIn(tween(180)),
        exit = slideOutVertically(animationSpec = tween(180)) { it } + fadeOut(tween(140)),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chrome_translate_bar"),
            color = ChromeBarSurface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top hairline divider or animated Chrome blue progress bar while translating
                if (isTranslating) {
                    LinearProgressIndicator(
                        color = ChromeBlue,
                        trackColor = ChromeDivider,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                } else {
                    HorizontalDivider(color = ChromeDivider, thickness = 1.dp)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(start = 12.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Chrome Google Translate icon
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = "Google Translate",
                        tint = ChromeBlue,
                        modifier = Modifier.size(22.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    // Two underlined Google Chrome tabs: [ Source / Original ] [ Target ]
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChromeTranslateTab(
                            label = sourceLabel,
                            selected = isOriginalActive,
                            testTag = "tab_translate_original",
                            onClick = {
                                if (!isOriginalActive) {
                                    onRestoreOriginal()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        ChromeTranslateTab(
                            label = currentTarget.shortName,
                            selected = isTargetActive,
                            testTag = "tab_translate_target",
                            onClick = {
                                onTranslateTo(targetLang)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // More options (Google Chrome 3-dot translate menu)
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("translate_options_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "ตัวเลือกการแปล",
                                tint = ChromeTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.background(ChromeMenuSurface)
                        ) {
                            // 1. More languages (target)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "เลือกภาษาอื่น...",
                                        color = ChromeTextPrimary,
                                        fontSize = 14.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Language,
                                        contentDescription = null,
                                        tint = ChromeBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    showTargetLangPicker = true
                                },
                                modifier = Modifier.testTag("translate_more_languages")
                            )

                            // 2. Always translate pages in [source]
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (sourceLabel != "ต้นฉบับ") {
                                            "แปลหน้าเว็บภาษา${sourceLabel}เสมอ"
                                        } else {
                                            "แปลหน้าเว็บอัตโนมัติเสมอ"
                                        },
                                        color = ChromeTextPrimary,
                                        fontSize = 14.sp
                                    )
                                },
                                leadingIcon = {
                                    if (isAlwaysTranslateSource) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "เปิดอยู่",
                                            tint = ChromeBlue,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.size(20.dp))
                                    }
                                },
                                onClick = {
                                    showMenu = false
                                    onToggleAlwaysTranslateSource()
                                },
                                modifier = Modifier.testTag("translate_always_toggle")
                            )

                            // 3. Never translate pages in [source]
                            if (activeSourceCode.isNotBlank() && activeSourceCode != "auto") {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isNeverTranslateSource) {
                                                "กลับมาเสนอแปลภาษา${sourceLabel}"
                                            } else {
                                                "ไม่ต้องแปลหน้าเว็บภาษา${sourceLabel}"
                                            },
                                            color = ChromeTextPrimary,
                                            fontSize = 14.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Block,
                                            contentDescription = null,
                                            tint = ChromeTextMuted,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onNeverTranslateSource()
                                    },
                                    modifier = Modifier.testTag("translate_never_lang")
                                )
                            }

                            // 4. Never translate this site
                            if (currentHost.isNotBlank()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isSiteExcluded) {
                                                "กลับมาแปลเว็บไซต์นี้"
                                            } else {
                                                "ไม่ต้องแปลเว็บไซต์นี้"
                                            },
                                            color = ChromeTextPrimary,
                                            fontSize = 14.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.PublicOff,
                                            contentDescription = null,
                                            tint = ChromeTextMuted,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onToggleNeverTranslateSite()
                                    },
                                    modifier = Modifier.testTag("translate_never_site")
                                )
                            }

                            // 5. Page is not in [source]? (manual source language override)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (sourceLabel != "ต้นฉบับ") {
                                            "หน้านี้ไม่ใช่ภาษา${sourceLabel}?"
                                        } else {
                                            "เลือกภาษาต้นฉบับของหน้านี้..."
                                        },
                                        color = ChromeTextPrimary,
                                        fontSize = 14.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.HelpOutline,
                                        contentDescription = null,
                                        tint = ChromeBlue,
                                        modifier = Modifier.size(19.dp)
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    showSourceLangPicker = true
                                },
                                modifier = Modifier.testTag("translate_wrong_source_lang")
                            )

                            if (isTranslated) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "แปลซ้ำอีกครั้ง",
                                            color = ChromeTextPrimary,
                                            fontSize = 14.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            tint = ChromeTextMuted,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onReTranslate()
                                    },
                                    modifier = Modifier.testTag("translate_retranslate")
                                )
                            }

                            HorizontalDivider(color = ChromeDivider, thickness = 1.dp)

                            // Open full Chrome-style Translation Settings
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "การตั้งค่าการแปลภาษา...",
                                        color = ChromeTextPrimary,
                                        fontSize = 14.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = null,
                                        tint = ChromeTextMuted,
                                        modifier = Modifier.size(19.dp)
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenSettings()
                                },
                                modifier = Modifier.testTag("translate_open_settings")
                            )
                        }
                    }

                    // Close X button (48dp touch target by default)
                    IconButton(
                        onClick = onCloseBar,
                        modifier = Modifier.testTag("translate_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "ปิดแถบแปลภาษา",
                            tint = ChromeTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    // Target Language Picker Dialog ("เลือกภาษาอื่น...")
    if (showTargetLangPicker) {
        ChromeLanguagePickerDialog(
            title = "ภาษาที่ต้องการแปล",
            languages = SupportedLanguages,
            includeAuto = false,
            selectedCode = targetLang,
            onDismiss = { showTargetLangPicker = false },
            onSelectLanguage = { code ->
                showTargetLangPicker = false
                onTranslateTo(code)
            }
        )
    }

    // Source Language Picker Dialog ("หน้านี้ไม่ใช่ภาษา [X]?")
    if (showSourceLangPicker) {
        ChromeLanguagePickerDialog(
            title = "หน้านี้เป็นภาษาอะไร?",
            languages = SupportedLanguages,
            includeAuto = true,
            selectedCode = manualSourceLang,
            onDismiss = { showSourceLangPicker = false },
            onSelectLanguage = { code ->
                showSourceLangPicker = false
                onSelectSourceLang(code)
            }
        )
    }
}

@Composable
private fun ChromeTranslateTab(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val indicatorHeight by animateDpAsState(
        targetValue = if (selected) 3.dp else 0.dp,
        animationSpec = tween(160),
        label = "translate_tab_indicator"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) ChromeBlue else ChromeTextMuted,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.7f)
                .height(indicatorHeight)
                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                .background(ChromeBlue)
        )
    }
}

@Composable
private fun ChromeLanguagePickerDialog(
    title: String,
    languages: List<TranslateLanguage>,
    includeAuto: Boolean,
    selectedCode: String,
    onDismiss: () -> Unit,
    onSelectLanguage: (String) -> Unit
) {
    val displayList = remember(languages, includeAuto) {
        if (includeAuto) {
            listOf(TranslateLanguage("auto", "ตรวจจับอัตโนมัติ (Auto-detect)", "🌐")) + languages
        } else {
            languages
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
                .fillMaxWidth(0.88f)
                .padding(vertical = 32.dp)
                .testTag("chrome_language_picker_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "ปิด",
                            tint = ChromeTextMuted
                        )
                    }
                }

                HorizontalDivider(color = ChromeDivider, thickness = 1.dp)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .padding(vertical = 6.dp)
                ) {
                    items(displayList, key = { it.code }) { lang ->
                        val isSelected = lang.code.equals(selectedCode, ignoreCase = true)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clickable { onSelectLanguage(lang.code) }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                .testTag("lang_option_${lang.code}")
                        ) {
                            Text(text = lang.flag, fontSize = 18.sp)
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = lang.name,
                                color = if (isSelected) ChromeBlue else ChromeTextPrimary,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "เลือกอยู่",
                                    tint = ChromeBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
