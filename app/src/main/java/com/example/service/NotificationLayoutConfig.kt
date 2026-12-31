package com.example.service

/**
 * Items that can be freely arranged inside (or removed from) the custom notification player frame.
 */
enum class NotificationItemType(
    val key: String,
    val label: String,
    val description: String
) {
    TEXT("TEXT", "ข้อความ", "ชื่อตอนและข้อความที่กำลังอ่าน"),
    PREV("PREV", "ย้อนกลับ", "ย้อนประโยคก่อนหน้า"),
    PLAY_PAUSE("PLAY_PAUSE", "เล่น / พัก", "เล่นหรือพักเสียง"),
    NEXT("NEXT", "ถัดไป", "ข้ามประโยคถัดไป"),
    STOP("STOP", "หยุด", "หยุดอ่าน");

    companion object {
        fun fromKey(raw: String): NotificationItemType? =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) }
    }
}

enum class NotificationButtonSize(
    val key: String,
    val label: String,
    val buttonDp: Int,
    val playButtonDp: Int,
    val paddingDp: Int
) {
    SMALL("small", "เล็ก", 30, 32, 6),
    NORMAL("normal", "ปกติ", 34, 36, 7),
    LARGE("large", "ใหญ่", 38, 40, 8);

    companion object {
        fun fromKey(raw: String?): NotificationButtonSize =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
    }
}

/**
 * Ordered layout configuration for the compact custom notification bar.
 * Default matches the original notification exactly: [TEXT, PREV, PLAY_PAUSE, NEXT, STOP].
 */
data class NotificationLayoutConfig(
    val items: List<NotificationItemType> = DEFAULT_ITEMS,
    val buttonSize: NotificationButtonSize = NotificationButtonSize.NORMAL
) {
    val showText: Boolean
        get() = NotificationItemType.TEXT in items

    val leftButtons: List<NotificationItemType>
        get() {
            val textIndex = items.indexOf(NotificationItemType.TEXT)
            return if (textIndex >= 0) {
                items.subList(0, textIndex).filter { it != NotificationItemType.TEXT }
            } else {
                items.filter { it != NotificationItemType.TEXT }
            }
        }

    val rightButtons: List<NotificationItemType>
        get() {
            val textIndex = items.indexOf(NotificationItemType.TEXT)
            return if (textIndex >= 0) {
                items.subList(textIndex + 1, items.size).filter { it != NotificationItemType.TEXT }
            } else {
                emptyList()
            }
        }

    val unusedItems: List<NotificationItemType>
        get() = NotificationItemType.entries.filter { it !in items }

    fun serializeItems(): String = items.joinToString(",") { it.key }

    companion object {
        const val MAX_BUTTONS_PER_SIDE = 4
        const val DEFAULT_ITEMS_RAW = "TEXT,PREV,PLAY_PAUSE,NEXT,STOP"

        val DEFAULT_ITEMS: List<NotificationItemType> = listOf(
            NotificationItemType.TEXT,
            NotificationItemType.PREV,
            NotificationItemType.PLAY_PAUSE,
            NotificationItemType.NEXT,
            NotificationItemType.STOP
        )

        val DEFAULT = NotificationLayoutConfig(
            items = DEFAULT_ITEMS,
            buttonSize = NotificationButtonSize.NORMAL
        )

        fun parse(rawItems: String?, rawSize: String?): NotificationLayoutConfig {
            val size = NotificationButtonSize.fromKey(rawSize)
            if (rawItems == null) {
                return NotificationLayoutConfig(DEFAULT_ITEMS, size)
            }
            if (rawItems.isBlank()) {
                return NotificationLayoutConfig(emptyList(), size)
            }
            val parsed = rawItems
                .split(",")
                .mapNotNull { NotificationItemType.fromKey(it) }
                .distinct()
            return NotificationLayoutConfig(parsed, size)
        }
    }
}
