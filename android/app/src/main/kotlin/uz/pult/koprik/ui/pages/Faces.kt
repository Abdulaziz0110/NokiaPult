package uz.pult.koprik.ui.pages

import androidx.annotation.DrawableRes
import uz.pult.koprik.R
import uz.pult.koprik.data.CommandBook
import uz.pult.koprik.data.Need
import uz.pult.server.Command

/** Buyruqning belgisi: avval amaliga, keyin guruhiga qarab. */
@DrawableRes
fun iconOf(c: Command): Int = PHONE[c.phone] ?: TOOL[c.tool] ?: AI[c.ai] ?: when {
    c.steps.isNotEmpty() -> R.drawable.ic_zap
    c.ai == "prompt" -> R.drawable.ic_languages
    CommandBook.need(c) == Need.TAXI -> R.drawable.ic_car
    else -> groupIcon(c.group)
}

@DrawableRes
fun groupIcon(group: String): Int = when {
    group.startsWith("Telefon") -> R.drawable.ic_commands
    group.startsWith("Ovoz") -> R.drawable.ic_volume
    group.startsWith("Ekran") -> R.drawable.ic_hand
    group.startsWith("Xabar") -> R.drawable.ic_message
    group.startsWith("Taksi") -> R.drawable.ic_car
    group.startsWith("AI") -> R.drawable.ic_robot
    group.startsWith("Kamera") -> R.drawable.ic_camera
    group.startsWith("Internet") -> R.drawable.ic_globe
    group.startsWith("Eslatma") -> R.drawable.ic_notes
    group.startsWith("Rejim") -> R.drawable.ic_zap
    else -> R.drawable.ic_commands
}

private val PHONE = mapOf(
    "info" to R.drawable.ic_info, "battery" to R.drawable.ic_battery_full, "torch_on" to R.drawable.ic_light, "torch_off" to R.drawable.ic_light_off,
    "ring" to R.drawable.ic_bell_ring, "ring_stop" to R.drawable.ic_bell, "vibrate" to R.drawable.ic_vibrate, "wake" to R.drawable.ic_sun,
    "lock" to R.drawable.ic_lock, "screenshot" to R.drawable.ic_image, "volume_up" to R.drawable.ic_volume, "volume_down" to R.drawable.ic_volume_down,
    "volume_set" to R.drawable.ic_volume, "mute" to R.drawable.ic_volume_off, "media_play_pause" to R.drawable.ic_pause,
    "media_next" to R.drawable.ic_music, "media_prev" to R.drawable.ic_music, "say" to R.drawable.ic_mic, "screen" to R.drawable.ic_screen,
    "screen_image" to R.drawable.ic_image, "tap" to R.drawable.ic_hand, "tap_xy" to R.drawable.ic_hand, "swipe" to R.drawable.ic_move,
    "type" to R.drawable.ic_keyboard, "back" to R.drawable.ic_back, "home" to R.drawable.ic_home, "recents" to R.drawable.ic_panel,
    "notifications" to R.drawable.ic_bell, "quick_settings" to R.drawable.ic_gear, "open_app" to R.drawable.ic_external, "apps" to R.drawable.ic_grid,
    "notif_list" to R.drawable.ic_message, "notif_open" to R.drawable.ic_external, "notif_reply" to R.drawable.ic_reply, "notify" to R.drawable.ic_bell,
    "camera" to R.drawable.ic_camera,
)
private val TOOL = mapOf(
    "weather" to R.drawable.ic_cloud, "currency" to R.drawable.ic_coins, "news" to R.drawable.ic_article, "wiki" to R.drawable.ic_book,
    "calc" to R.drawable.ic_calculator, "note_add" to R.drawable.ic_edit, "note_list" to R.drawable.ic_notes, "note_del" to R.drawable.ic_trash,
    "remind_add" to R.drawable.ic_alarm, "remind_list" to R.drawable.ic_clock, "remind_del" to R.drawable.ic_trash, "where" to R.drawable.ic_pin,
)
private val AI = mapOf(
    "ask" to R.drawable.ic_robot, "reset" to R.drawable.ic_refresh, "agent" to R.drawable.ic_sparkles, "eye_screen" to R.drawable.ic_eye,
    "eye_camera" to R.drawable.ic_eye, "inbox" to R.drawable.ic_message,
)
