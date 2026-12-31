package com.example.data

import android.content.Context
import android.content.SharedPreferences

class NovelPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("novel_ai_tts_prefs", Context.MODE_PRIVATE)

    var webUrl: String
        get() = prefs.getString("key_web_url", "https://plaaniyaythai-ai.ai.studio/") ?: "https://plaaniyaythai-ai.ai.studio/"
        set(value) = prefs.edit().putString("key_web_url", value).apply()

    var defaultRate: Float
        get() = prefs.getFloat("key_default_rate", 1.0f)
        set(value) = prefs.edit().putFloat("key_default_rate", value).apply()

    var defaultPitch: Float
        get() = prefs.getFloat("key_default_pitch", 1.0f)
        set(value) = prefs.edit().putFloat("key_default_pitch", value).apply()

    var selectedVoice: String?
        get() = prefs.getString("key_selected_voice", null)
        set(value) = prefs.edit().putString("key_selected_voice", value).apply()

    var isAutoTranslate: Boolean
        get() = prefs.getBoolean("key_auto_translate", false)
        set(value) = prefs.edit().putBoolean("key_auto_translate", value).apply()

    var targetLanguage: String
        get() = prefs.getString("key_target_language", "th") ?: "th"
        set(value) = prefs.edit().putString("key_target_language", value).apply()

    var showTranslateBar: Boolean
        get() = prefs.getBoolean("key_show_translate_bar", true)
        set(value) = prefs.edit().putBoolean("key_show_translate_bar", value).apply()

    var offerToTranslate: Boolean
        get() = prefs.getBoolean("key_offer_to_translate", true)
        set(value) = prefs.edit().putBoolean("key_offer_to_translate", value).apply()

    var alwaysTranslateLangs: Set<String>
        get() = prefs.getStringSet("key_always_translate_langs", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("key_always_translate_langs", value.toSet()).apply()

    var neverTranslateLangs: Set<String>
        get() = prefs.getStringSet("key_never_translate_langs", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("key_never_translate_langs", value.toSet()).apply()

    var neverTranslateSites: Set<String>
        get() = prefs.getStringSet("key_never_translate_sites", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("key_never_translate_sites", value.toSet()).apply()

    var notificationLayoutItems: String?
        get() = prefs.getString("key_notif_layout_items", null)
        set(value) {
            if (value == null) {
                prefs.edit().remove("key_notif_layout_items").apply()
            } else {
                prefs.edit().putString("key_notif_layout_items", value).apply()
            }
        }

    var notificationButtonSize: String
        get() = prefs.getString("key_notif_button_size", com.example.service.NotificationButtonSize.NORMAL.key)
            ?: com.example.service.NotificationButtonSize.NORMAL.key
        set(value) = prefs.edit().putString("key_notif_button_size", value).apply()

    fun getNotificationLayoutConfig(): com.example.service.NotificationLayoutConfig =
        com.example.service.NotificationLayoutConfig.parse(
            rawItems = notificationLayoutItems,
            rawSize = notificationButtonSize
        )

    fun saveNotificationLayoutConfig(config: com.example.service.NotificationLayoutConfig) {
        prefs.edit()
            .putString("key_notif_layout_items", config.serializeItems())
            .putString("key_notif_button_size", config.buttonSize.key)
            .apply()
    }
}
