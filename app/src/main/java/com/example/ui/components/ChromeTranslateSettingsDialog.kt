package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val SettingsSurface = Color(0xFF202124)
private val SettingsDialogBg = Color(0xFF28282D)
private val SettingsBlue = Color(0xFF8AB4F8)
private val SettingsText = Color(0xFFE8EAED)
private val SettingsMuted = Color(0xFF9AA0A6)
private val SettingsDivider = Color(0xFF3C4043)

private enum class SettingsPickerMode {
    TARGET,
    ADD_ALWAYS,
    ADD_NEVER
}

@Composable
fun ChromeTranslateSettingsDialog(
    offerToTranslate: Boolean,
    targetLang: String,
    alwaysTranslateLangs: Set<String>,
    neverTranslateLangs: Set<String>,
    neverTranslateSites: Set<String>,
    onOfferToTranslateChange: (Boolean) -> Unit,
    onTargetLangChange: (String) -> Unit,
    onAddAlwaysTranslateLang: (String) -> Unit,
    onRemoveAlwaysTranslateLang: (String) -> Unit,
    onAddNeverTranslateLang: (String) -> Unit,
    onRemoveNeverTranslateLang: (String) -> Unit,
    onRemoveNeverTranslateSite: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pickerMode by remember { mutableStateOf<SettingsPickerMode?>(null) }

    val targetLangInfo = remember(targetLang) {
        SupportedLanguages.find { it.code == targetLang } ?: SupportedLanguages.first()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SettingsSurface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
                .padding(vertical = 24.dp)
                .testTag("chrome_translate_settings_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("translate_settings_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "กลับ",
                            tint = SettingsText
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "การตั้งค่าการแปลภาษา",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        fontSize = 18.sp
                    )
                }

                HorizontalDivider(color = SettingsDivider, thickness = 1.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 16.dp)
                ) {
                    // 1. Master toggle: Use Google Translate
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOfferToTranslateChange(!offerToTranslate) }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .testTag("setting_offer_to_translate")
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ใช้ Google แปลภาษา",
                                color = SettingsText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "เสนอให้แปลหน้าเว็บที่เป็นภาษาอื่นอัตโนมัติ",
                                color = SettingsMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = offerToTranslate,
                            onCheckedChange = onOfferToTranslateChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SettingsSurface,
                                checkedTrackColor = SettingsBlue,
                                uncheckedThumbColor = SettingsMuted,
                                uncheckedTrackColor = Color(0xFF3C4043)
                            )
                        )
                    }

                    HorizontalDivider(color = SettingsDivider, thickness = 1.dp)

                    // 2. Target language: Translate into this language
                    SettingsSectionHeader("แปลเป็นภาษานี้")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickerMode = SettingsPickerMode.TARGET }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .testTag("setting_target_language")
                    ) {
                        Text(text = targetLangInfo.flag, fontSize = 20.sp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = targetLangInfo.name,
                                color = SettingsText,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "แตะเพื่อเปลี่ยนภาษาเป้าหมายเริ่มต้น",
                                color = SettingsMuted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    HorizontalDivider(color = SettingsDivider, thickness = 1.dp)

                    // 3. Always translate these languages
                    SettingsSectionHeader("แปลภาษาเหล่านี้โดยอัตโนมัติ")
                    if (alwaysTranslateLangs.isEmpty()) {
                        SettingsEmptyHint("ยังไม่มีภาษาที่ตั้งให้แปลทันที")
                    } else {
                        alwaysTranslateLangs.sorted().forEach { code ->
                            val info = SupportedLanguages.find { it.code == code }
                            LanguageRuleRow(
                                flag = info?.flag ?: "🌐",
                                name = info?.name ?: code,
                                removeContentDescription = "ลบ ${info?.name ?: code}",
                                testTag = "remove_always_lang_$code",
                                onRemove = { onRemoveAlwaysTranslateLang(code) }
                            )
                        }
                    }
                    AddLanguageRow(
                        label = "เพิ่มภาษา",
                        testTag = "add_always_translate_lang",
                        onClick = { pickerMode = SettingsPickerMode.ADD_ALWAYS }
                    )

                    HorizontalDivider(color = SettingsDivider, thickness = 1.dp)

                    // 4. Don't offer to translate these languages
                    SettingsSectionHeader("ไม่ต้องเสนอให้แปลภาษาเหล่านี้")
                    if (neverTranslateLangs.isEmpty()) {
                        SettingsEmptyHint("ยังไม่มีภาษาที่ปิดการเสนอแปล")
                    } else {
                        neverTranslateLangs.sorted().forEach { code ->
                            val info = SupportedLanguages.find { it.code == code }
                            LanguageRuleRow(
                                flag = info?.flag ?: "🌐",
                                name = info?.name ?: code,
                                removeContentDescription = "ลบ ${info?.name ?: code}",
                                testTag = "remove_never_lang_$code",
                                onRemove = { onRemoveNeverTranslateLang(code) }
                            )
                        }
                    }
                    AddLanguageRow(
                        label = "เพิ่มภาษา",
                        testTag = "add_never_translate_lang",
                        onClick = { pickerMode = SettingsPickerMode.ADD_NEVER }
                    )

                    HorizontalDivider(color = SettingsDivider, thickness = 1.dp)

                    // 5. Never translate these sites
                    SettingsSectionHeader("เว็บไซต์ที่ไม่ต้องแปล")
                    if (neverTranslateSites.isEmpty()) {
                        SettingsEmptyHint("ยังไม่มีเว็บไซต์ที่ยกเว้น (กดได้จากเมนู 3 จุดบนแถบแปล)")
                    } else {
                        neverTranslateSites.sorted().forEach { host ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Public,
                                    contentDescription = null,
                                    tint = SettingsMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = host,
                                    color = SettingsText,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveNeverTranslateSite(host) },
                                    modifier = Modifier.testTag("remove_never_site_$host")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "ลบ $host",
                                        tint = SettingsMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pickerMode?.let { mode ->
        val title = when (mode) {
            SettingsPickerMode.TARGET -> "แปลเป็นภาษานี้"
            SettingsPickerMode.ADD_ALWAYS -> "เพิ่มภาษาที่จะแปลอัตโนมัติ"
            SettingsPickerMode.ADD_NEVER -> "เพิ่มภาษาที่ไม่ต้องเสนอแปล"
        }
        val availableLanguages = remember(mode, alwaysTranslateLangs, neverTranslateLangs, targetLang) {
            when (mode) {
                SettingsPickerMode.TARGET -> SupportedLanguages
                SettingsPickerMode.ADD_ALWAYS -> SupportedLanguages.filter {
                    it.code !in alwaysTranslateLangs && it.code != targetLang
                }
                SettingsPickerMode.ADD_NEVER -> SupportedLanguages.filter {
                    it.code !in neverTranslateLangs
                }
            }
        }
        SettingsLanguagePickerDialog(
            title = title,
            languages = availableLanguages,
            selectedCode = if (mode == SettingsPickerMode.TARGET) targetLang else null,
            onDismiss = { pickerMode = null },
            onSelect = { code ->
                pickerMode = null
                when (mode) {
                    SettingsPickerMode.TARGET -> onTargetLangChange(code)
                    SettingsPickerMode.ADD_ALWAYS -> onAddAlwaysTranslateLang(code)
                    SettingsPickerMode.ADD_NEVER -> onAddNeverTranslateLang(code)
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        color = SettingsBlue,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsEmptyHint(text: String) {
    Text(
        text = text,
        color = SettingsMuted,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
    )
}

@Composable
private fun LanguageRuleRow(
    flag: String,
    name: String,
    removeContentDescription: String,
    testTag: String,
    onRemove: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Text(text = flag, fontSize = 18.sp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = name,
            color = SettingsText,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onRemove,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = removeContentDescription,
                tint = SettingsMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AddLanguageRow(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = null,
            tint = SettingsBlue,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = SettingsBlue,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SettingsLanguagePickerDialog(
    title: String,
    languages: List<TranslateLanguage>,
    selectedCode: String?,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SettingsDialogBg,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .padding(vertical = 32.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = SettingsBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = title,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "ปิด",
                            tint = SettingsMuted
                        )
                    }
                }
                HorizontalDivider(color = SettingsDivider, thickness = 1.dp)

                if (languages.isEmpty()) {
                    Text(
                        text = "เพิ่มครบทุกภาษาแล้ว",
                        color = SettingsMuted,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .padding(vertical = 6.dp)
                    ) {
                        items(languages, key = { it.code }) { lang ->
                            val isSelected = lang.code == selectedCode
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .clickable { onSelect(lang.code) }
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                            ) {
                                Text(text = lang.flag, fontSize = 18.sp)
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = lang.name,
                                    color = if (isSelected) SettingsBlue else SettingsText,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 15.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "เลือกอยู่",
                                        tint = SettingsBlue,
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
}
